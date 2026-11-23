package br.com.familicia.service;

import br.com.familicia.domain.Member;
import br.com.familicia.dto.SteamDtos.SteamPresenceResponse;
import br.com.familicia.repository.MemberRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Consulta o status atual (online/offline/jogando) dos membros da familia na Steam.
 * <p>
 * Estrategia:
 * 1. Steam Web API (ISteamUser/GetPlayerSummaries) em lote, quando houver API Key configurada;
 * 2. Fallback para o XML publico da Steam Community (/profiles/{id}/?xml=1), sem API Key.
 * <p>
 * O resultado e mantido em cache por familia durante alguns segundos para evitar excesso de chamadas.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SteamPresenceService {

	private static final String PLAYER_SUMMARIES_URL = "https://api.steampowered.com/ISteamUser/GetPlayerSummaries/v2/";
	private static final String COMMUNITY_PROFILE_XML_TEMPLATE = "https://steamcommunity.com/profiles/%s/?xml=1";
	private static final String STORE_APP_URL_TEMPLATE = "https://store.steampowered.com/app/%d/";
	private static final Duration CACHE_TTL = Duration.ofSeconds(30);
	private static final Pattern STEAM_ID64_PATTERN = Pattern.compile("^\\d{17}$");
	private static final Pattern APP_ID_IN_LINK_PATTERN = Pattern.compile("/app/(\\d+)");
	/** AppIDs reais da Steam sao bem menores que isso; IDs maiores sao atalhos de jogos fora da Steam. */
	private static final long MAX_REAL_STEAM_APP_ID = 100_000_000L;

	public static final String STATUS_IN_GAME = "IN_GAME";
	public static final String STATUS_ONLINE = "ONLINE";
	public static final String STATUS_BUSY = "BUSY";
	public static final String STATUS_AWAY = "AWAY";
	public static final String STATUS_SNOOZE = "SNOOZE";
	public static final String STATUS_OFFLINE = "OFFLINE";
	public static final String STATUS_UNKNOWN = "UNKNOWN";

	private final RestClient restClient;
	private final SteamApiService steamApiService;
	private final MemberRepository memberRepository;

	private final Map<UUID, CachedPresence> cacheByFamily = new ConcurrentHashMap<>();

	private record CachedPresence(Instant fetchedAt, List<SteamPresenceResponse> data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SummariesEnvelope(SummariesInner response) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SummariesInner(List<SummaryNode> players) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SummaryNode(
			String steamid,
			Integer personastate,
			String gameid,
			String gameextrainfo,
			Long lastlogoff
	) {
	}

	/**
	 * Retorna o status na Steam de todos os membros da familia do usuario autenticado.
	 */
	public List<SteamPresenceResponse> getFamilyPresence(String requesterSteamId) {
		Optional<Member> requesterOpt = memberRepository.findBySteamId(requesterSteamId);
		if (requesterOpt.isEmpty() || requesterOpt.get().getFamily() == null) {
			return Collections.emptyList();
		}
		UUID familyId = requesterOpt.get().getFamily().getId();

		CachedPresence cached = cacheByFamily.get(familyId);
		if (cached != null && cached.fetchedAt().plus(CACHE_TTL).isAfter(Instant.now())) {
			return cached.data();
		}

		List<Member> members = memberRepository.findByFamilyIdOrderByCreatedAtAsc(familyId);
		List<String> validSteamIds = members.stream()
				.map(Member::getSteamId)
				.filter(id -> id != null && STEAM_ID64_PATTERN.matcher(id).matches())
				.distinct()
				.toList();

		Map<String, SteamPresenceResponse> bySteamId = new HashMap<>();
		Optional<String> apiKeyOpt = steamApiService.resolveSteamApiKey(requesterSteamId);
		if (apiKeyOpt.isPresent() && !validSteamIds.isEmpty()) {
			try {
				bySteamId.putAll(fetchViaWebApi(apiKeyOpt.get(), validSteamIds));
			} catch (Exception ex) {
				log.warn("Falha ao consultar status dos membros na Steam Web API: {}", ex.getMessage());
			}
		}

		List<SteamPresenceResponse> result = members.parallelStream()
				.map(member -> {
					SteamPresenceResponse presence = bySteamId.get(member.getSteamId());
					if (presence == null && member.getSteamId() != null
							&& STEAM_ID64_PATTERN.matcher(member.getSteamId()).matches()) {
						presence = fetchViaCommunityXml(member.getSteamId()).orElse(null);
					}
					if (presence == null) {
						presence = buildPresence(member.getSteamId(), STATUS_UNKNOWN, null, null, null);
					}
					return withMemberId(presence, member.getId());
				})
				.toList();

		cacheByFamily.put(familyId, new CachedPresence(Instant.now(), result));
		return result;
	}

	private Map<String, SteamPresenceResponse> fetchViaWebApi(String apiKey, List<String> steamIds) {
		URI uri = UriComponentsBuilder.fromUriString(PLAYER_SUMMARIES_URL)
				.queryParam("key", apiKey)
				.queryParam("steamids", String.join(",", steamIds))
				.build()
				.toUri();

		SummariesEnvelope root = restClient.get()
				.uri(uri)
				.retrieve()
				.body(SummariesEnvelope.class);

		Map<String, SteamPresenceResponse> result = new HashMap<>();
		if (root == null || root.response() == null || root.response().players() == null) {
			return result;
		}
		for (SummaryNode node : root.response().players()) {
			if (node.steamid() == null) {
				continue;
			}
			result.put(node.steamid(), mapWebApiNode(node));
		}
		return result;
	}

	SteamPresenceResponse mapWebApiNode(SummaryNode node) {
		boolean inGame = (node.gameid() != null && !node.gameid().isBlank())
				|| (node.gameextrainfo() != null && !node.gameextrainfo().isBlank());
		if (inGame) {
			Long appId = parseAppId(node.gameid());
			String gameName = (node.gameextrainfo() != null && !node.gameextrainfo().isBlank())
					? node.gameextrainfo().trim()
					: "Jogo fora da Steam";
			return buildPresence(node.steamid(), STATUS_IN_GAME, appId, gameName, node.lastlogoff());
		}

		int state = node.personastate() != null ? node.personastate() : 0;
		String status = switch (state) {
			case 0 -> STATUS_OFFLINE;
			case 2 -> STATUS_BUSY;
			case 3 -> STATUS_AWAY;
			case 4 -> STATUS_SNOOZE;
			default -> STATUS_ONLINE; // 1 = Online, 5 = Quer trocar, 6 = Quer jogar
		};
		return buildPresence(node.steamid(), status, null, null, node.lastlogoff());
	}

	private Optional<SteamPresenceResponse> fetchViaCommunityXml(String steamId) {
		try {
			String xml = restClient.get()
					.uri(URI.create(String.format(COMMUNITY_PROFILE_XML_TEMPLATE, steamId)))
					.retrieve()
					.body(String.class);
			return parseCommunityXml(steamId, xml);
		} catch (Exception ex) {
			log.debug("Falha ao consultar status via XML da Steam Community ({}): {}", steamId, ex.getMessage());
			return Optional.empty();
		}
	}

	Optional<SteamPresenceResponse> parseCommunityXml(String steamId, String xml) {
		if (xml == null || xml.isBlank() || xml.contains("<error>")) {
			return Optional.empty();
		}
		String onlineState = SteamApiService.extractXmlTagValue(xml, "onlineState");
		if (onlineState == null || onlineState.isBlank()) {
			return Optional.empty();
		}
		String normalizedState = onlineState.trim().toLowerCase(Locale.ROOT);
		String stateMessage = Optional.ofNullable(SteamApiService.extractXmlTagValue(xml, "stateMessage")).orElse("");

		if ("in-game".equals(normalizedState)) {
			String gameName = SteamApiService.extractXmlTagValue(xml, "gameName");
			if (gameName == null || gameName.isBlank()) {
				// Ex.: "In-Game<br/>Counter-Strike 2"
				String[] parts = stateMessage.split("(?i)<br\\s*/?>");
				gameName = parts.length > 1 ? parts[parts.length - 1].trim() : null;
			}
			gameName = (gameName == null || gameName.isBlank())
					? "Jogo fora da Steam"
					: SteamApiService.unescapeHtml(gameName.trim());

			Long appId = null;
			String gameLink = SteamApiService.extractXmlTagValue(xml, "gameLink");
			if (gameLink != null) {
				Matcher m = APP_ID_IN_LINK_PATTERN.matcher(gameLink);
				if (m.find()) {
					appId = parseAppId(m.group(1));
				}
			}
			return Optional.of(buildPresence(steamId, STATUS_IN_GAME, appId, gameName, null));
		}

		if ("online".equals(normalizedState)) {
			String msg = stateMessage.toLowerCase(Locale.ROOT);
			String status = msg.contains("away") ? STATUS_AWAY
					: msg.contains("snooze") ? STATUS_SNOOZE
					: msg.contains("busy") ? STATUS_BUSY
					: STATUS_ONLINE;
			return Optional.of(buildPresence(steamId, status, null, null, null));
		}

		return Optional.of(buildPresence(steamId, STATUS_OFFLINE, null, null, null));
	}

	private SteamPresenceResponse buildPresence(String steamId, String status, Long appId, String gameName, Long lastLogoff) {
		String coverUrl = null;
		String storeUrl = null;
		if (appId != null) {
			storeUrl = String.format(STORE_APP_URL_TEMPLATE, appId);
			try {
				coverUrl = steamApiService.resolveGameCoverUrl(appId, null);
			} catch (Exception ex) {
				log.debug("Nao foi possivel resolver capa do app {}: {}", appId, ex.getMessage());
			}
		}
		return new SteamPresenceResponse(
				null,
				steamId,
				status,
				statusLabel(status),
				appId,
				gameName,
				coverUrl,
				storeUrl,
				lastLogoff
		);
	}

	private static SteamPresenceResponse withMemberId(SteamPresenceResponse p, UUID memberId) {
		return new SteamPresenceResponse(
				memberId != null ? memberId.toString() : null,
				p.steamId(),
				p.status(),
				p.statusLabel(),
				p.gameAppId(),
				p.gameName(),
				p.gameCoverUrl(),
				p.gameStoreUrl(),
				p.lastLogoffEpochSeconds()
		);
	}

	static String statusLabel(String status) {
		return switch (status) {
			case STATUS_IN_GAME -> "Jogando";
			case STATUS_ONLINE -> "Online";
			case STATUS_BUSY -> "Ocupado";
			case STATUS_AWAY -> "Ausente";
			case STATUS_SNOOZE -> "Soneca";
			case STATUS_OFFLINE -> "Offline";
			default -> "Status indisponível";
		};
	}

	private static Long parseAppId(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			long value = Long.parseLong(raw.trim());
			return (value > 0 && value < MAX_REAL_STEAM_APP_ID) ? value : null;
		} catch (NumberFormatException ex) {
			return null;
		}
	}
}
