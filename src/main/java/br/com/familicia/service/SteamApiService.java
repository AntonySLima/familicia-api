package br.com.familicia.service;

import br.com.familicia.domain.Member;
import br.com.familicia.dto.SteamDtos.SteamFriendResponse;
import br.com.familicia.dto.SteamDtos.SteamGameSearchResponse;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.repository.MemberRepository;
import br.com.familicia.util.CryptoUtil;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SteamApiService {

	private static final String STEAM_API_BASE = "https://api.steampowered.com";
	private static final String STEAM_COMMUNITY_BASE = "https://steamcommunity.com";
	private static final String STEAM_STORE_SEARCH_URL = "https://store.steampowered.com/api/storesearch/";
	private static final String STEAM_APP_DETAILS_URL = "https://store.steampowered.com/api/appdetails";
	private static final String STEAM_HEADER_IMAGE_TEMPLATE = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/%d/header.jpg";
	private static final Pattern HASHED_STEAM_ASSET_PATTERN = Pattern.compile("/steam/apps/\\d+/[0-9a-fA-F]{40}/");
	private static final Pattern HEADER_IMAGE_JSON_PATTERN = Pattern.compile("\"header_image\"\\s*:\\s*\"([^\"]+)\"");

	private final Map<Long, String> appHeaderCache = new java.util.concurrent.ConcurrentHashMap<>();

	private static final Set<String> DEV_DEMO_STEAM_IDS = Set.of(
			"76561198000000001",
			"76561198000000002",
			"76561198000000003"
	);

	private static final Pattern STEAM_PROFILES_URL_PATTERN = Pattern.compile(
			"(?:https?://)?(?:www\\.)?steamcommunity\\.com/profiles/(\\d{17})(?:/.*)?",
			Pattern.CASE_INSENSITIVE
	);
	private static final Pattern STEAM_ID_VANITY_URL_PATTERN = Pattern.compile(
			"(?:https?://)?(?:www\\.)?steamcommunity\\.com/id/([^/?#\\s]+)(?:/.*)?",
			Pattern.CASE_INSENSITIVE
	);
	private static final Pattern STEAM_ID64_PATTERN = Pattern.compile("^\\d{17}$");
	private static final Pattern STEAM_VANITY_SLUG_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{2,64}$");
	private static final int MAX_STEAM_IMAGE_BYTES = 5 * 1024 * 1024;
	private static final Set<String> ALLOWED_IMAGE_SUBTYPES = Set.of("jpeg", "jpg", "png", "webp", "gif");
	private static final Set<String> ALLOWED_STEAM_IMAGE_HOSTS = Set.of(
			"shared.akamai.steamstatic.com",
			"cdn.akamai.steamstatic.com",
			"steamcdn-a.akamaihd.net",
			"shared.fastly.steamstatic.com",
			"cdn.cloudflare.steamstatic.com",
			"avatars.steamstatic.com",
			"steamstatic.com"
	);
	private static final Pattern FRIEND_BLOCK_STEAMID_PATTERN = Pattern.compile("data-steamid=\"(\\d{17})\"");
	private static final Pattern FRIEND_BLOCK_HREF_PATTERN = Pattern.compile("class=\"selectable_overlay\"[^>]*href=\"([^\"]+)\"");
	private static final Pattern FRIEND_BLOCK_IMG_PATTERN = Pattern.compile("<div class=\"player_avatar[^\"]*\">\\s*<img src=\"([^\"]+)\"");
	private static final Pattern FRIEND_BLOCK_NAME_PATTERN = Pattern.compile("<div class=\"friend_block_content\">\\s*([\\s\\S]*?)\\s*<br");

	private final RestClient restClient;
	private final MemberRepository memberRepository;
	private final CryptoUtil cryptoUtil;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	@org.springframework.beans.factory.annotation.Qualifier("noRedirectRestClient")
	private RestClient noRedirectRestClient;

	@Value("${familicia.steam.api-key:}")
	private String fallbackSteamApiKey;

	public record SteamPlayerSummary(String steamId, String personaName, String avatarUrl, String profileUrl) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record FriendListEnvelope(FriendsListInner friendslist) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record FriendsListInner(List<FriendEntry> friends) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record FriendEntry(String steamid, String relationship) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlayerSummariesEnvelope(PlayerSummariesInner response) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlayerSummariesInner(List<PlayerSummaryNode> players) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlayerSummaryNode(String steamid, String personaname, String avatarfull, String avatar, String profileurl) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StoreSearchEnvelope(List<StoreSearchItem> items) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StoreSearchItem(
			Long id,
			String name,
			StorePrice price,
			@com.fasterxml.jackson.annotation.JsonProperty("tiny_image") String tinyImage
	) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StorePrice(String currency, Long initial, Long finalPrice) {
		@com.fasterxml.jackson.annotation.JsonProperty("final")
		public Long finalPrice() {
			return finalPrice;
		}
	}

	/**
	 * Resolve a chave da Steam Web API descriptografando a chave salva no banco (se houver)
	 * ou usando a variavel de ambiente STEAM_API_KEY como fallback.
	 */
	public Optional<String> resolveSteamApiKey(String requesterSteamId) {
		if (requesterSteamId != null && !requesterSteamId.isBlank()) {
			Optional<Member> requesterOpt = memberRepository.findBySteamId(requesterSteamId);
			if (requesterOpt.isPresent()) {
				Member requester = requesterOpt.get();
				if (requester.hasSteamApiKeyConfigured()) {
					return Optional.ofNullable(cryptoUtil.decrypt(requester.getEncryptedSteamApiKey()));
				}
				if (requester.getFamily() != null) {
					Optional<Member> familyMemberWithKey = memberRepository
							.findByFamilyIdOrderByCreatedAtAsc(requester.getFamily().getId())
							.stream()
							.filter(Member::hasSteamApiKeyConfigured)
							.findFirst();
					if (familyMemberWithKey.isPresent()) {
						return Optional.ofNullable(cryptoUtil.decrypt(familyMemberWithKey.get().getEncryptedSteamApiKey()));
					}
				}
			}
		}

		if (fallbackSteamApiKey != null && !fallbackSteamApiKey.isBlank()) {
			return Optional.of(fallbackSteamApiKey.trim());
		}

		return Optional.empty();
	}

	/**
	 * Busca resumo do perfil na Steam.
	 * Prioriza o endpoint XML publico da Steam Community (nao exige API Key) e usa a Steam Web API como fallback.
	 */
	public Optional<SteamPlayerSummary> fetchPlayerSummary(String steamId) {
		if (steamId == null || steamId.isBlank() || DEV_DEMO_STEAM_IDS.contains(steamId.trim())) {
			return Optional.empty();
		}

		Optional<SteamPlayerSummary> xmlSummary = fetchPlayerSummaryFromCommunityXml(
				STEAM_COMMUNITY_BASE + "/profiles/" + steamId.trim() + "/?xml=1"
		);
		if (xmlSummary.isPresent()) {
			return xmlSummary;
		}

		Optional<String> apiKeyOpt = resolveSteamApiKey(steamId);
		if (apiKeyOpt.isEmpty()) {
			return Optional.empty();
		}
		try {
			Map<String, SteamPlayerSummary> map = fetchPlayerSummaries(apiKeyOpt.get(), List.of(steamId));
			return Optional.ofNullable(map.get(steamId));
		} catch (Exception ex) {
			log.warn("Falha ao consultar resumo do jogador {} na Steam API: {}", steamId, ex.getMessage());
			return Optional.empty();
		}
	}

	/**
	 * Resolve um perfil da Steam a partir do link completo do perfil (/id/... ou /profiles/...),
	 * customURL ou SteamID64 usando o XML publico da Steam Community (sem precisar de chave de API).
	 */
	public SteamPlayerSummary resolveProfileFromUrlOrId(String rawInput) {
		String baseProfileUrl = normalizeToCommunityProfileUrl(rawInput);
		String xmlUrl = baseProfileUrl + "/?xml=1";

		Optional<SteamPlayerSummary> summaryOpt = fetchPlayerSummaryFromCommunityXml(xmlUrl);
		if (summaryOpt.isPresent()) {
			return summaryOpt.get();
		}

		// Se o input for um SteamID64 e houver API Key configurada, tenta fallback pela API
		String trimmed = rawInput != null ? rawInput.trim() : "";
		Matcher idMatcher = STEAM_PROFILES_URL_PATTERN.matcher(trimmed);
		String candidateSteamId = idMatcher.matches() ? idMatcher.group(1) : (STEAM_ID64_PATTERN.matcher(trimmed).matches() ? trimmed : null);
		if (candidateSteamId != null) {
			Optional<String> keyOpt = resolveSteamApiKey(null);
			if (keyOpt.isPresent()) {
				Map<String, SteamPlayerSummary> map = fetchPlayerSummaries(keyOpt.get(), List.of(candidateSteamId));
				if (map.containsKey(candidateSteamId)) {
					return map.get(candidateSteamId);
				}
			}
		}

		throw new BusinessRuleException(
				"Nao foi possivel localizar este perfil na Steam. Verifique se o link do perfil (ex: https://steamcommunity.com/id/seu-amigo) ou SteamID esta correto."
		);
	}

	/**
	 * Lista os amigos de um perfil da Steam (pelo link do perfil informado ou pelo SteamID do usuario logado).
	 * Utiliza primeiro a pagina publica da Steam Community (/friends/?ajax=1, sem exigir API Key)
	 * e faz fallback para a Steam Web API caso haja chave configurada.
	 */
	public List<SteamFriendResponse> getFriendsList(String requesterSteamId, String profileInput) {
		String effectiveInput = (profileInput != null && !profileInput.isBlank())
				? profileInput.trim()
				: requesterSteamId;

		String baseProfileUrl = normalizeToCommunityProfileUrl(effectiveInput);
		Optional<Member> requesterOpt = (requesterSteamId != null && !requesterSteamId.isBlank())
				? memberRepository.findBySteamId(requesterSteamId)
				: Optional.empty();

		Set<String> familySteamIds = (requesterOpt.isPresent() && requesterOpt.get().getFamily() != null)
				? memberRepository.findByFamilyIdOrderByCreatedAtAsc(requesterOpt.get().getFamily().getId()).stream()
						.map(Member::getSteamId)
						.collect(Collectors.toSet())
				: Set.of();

		// 1. Tenta carregar diretamente da lista de amigos publica da Steam Community (sem API Key)
		List<SteamFriendResponse> publicFriends = fetchFriendsFromCommunityAjax(baseProfileUrl, familySteamIds);
		if (!publicFriends.isEmpty()) {
			return publicFriends;
		}

		// 2. Se veio vazio, tenta resolver o perfil para saber se existe e obter o SteamID64
		Optional<SteamPlayerSummary> targetProfileOpt = fetchPlayerSummaryFromCommunityXml(baseProfileUrl + "/?xml=1");
		String targetSteamId = targetProfileOpt.map(SteamPlayerSummary::steamId)
				.orElseGet(() -> effectiveInput != null && STEAM_ID64_PATTERN.matcher(effectiveInput).matches()
						? effectiveInput
						: null);

		// 3. Fallback opcional via Steam Web API (se houver chave configurada e tivermos o SteamID64)
		Optional<String> apiKeyOpt = resolveSteamApiKey(requesterSteamId);
		if (apiKeyOpt.isPresent() && targetSteamId != null) {
			try {
				List<SteamFriendResponse> apiFriends = fetchFriendsViaWebApi(apiKeyOpt.get(), targetSteamId, familySteamIds);
				if (!apiFriends.isEmpty()) {
					return apiFriends;
				}
			} catch (Exception ex) {
				log.debug("Fallback da Steam Web API tambem nao retornou amigos para {}: {}", targetSteamId, ex.getMessage());
			}
		}

		if (targetProfileOpt.isEmpty() && (profileInput != null && !profileInput.isBlank())) {
			throw new BusinessRuleException(
					"Perfil Steam nao encontrado para o link informado. Verifique se o endereco esta correto."
			);
		}

		throw new BusinessRuleException(
				"Nao foi possivel carregar a lista de amigos deste perfil. Certifique-se de que 'Lista de amigos' esta marcada como 'Publica' nas Configuracoes de Privacidade da Steam, ou adicione o amigo diretamente colando o link do perfil dele acima."
		);
	}

	private List<SteamFriendResponse> fetchFriendsViaWebApi(
			String effectiveKey,
			String steamId,
			Set<String> familySteamIds
	) {
		URI friendsUri = UriComponentsBuilder.fromUriString(STEAM_API_BASE + "/ISteamUser/GetFriendList/v1/")
				.queryParam("key", effectiveKey)
				.queryParam("steamid", steamId)
				.queryParam("relationship", "friend")
				.build()
				.toUri();

		FriendListEnvelope root = restClient.get()
				.uri(friendsUri)
				.retrieve()
				.body(FriendListEnvelope.class);

		if (root == null || root.friendslist() == null || root.friendslist().friends() == null) {
			return Collections.emptyList();
		}

		List<String> friendSteamIds = new ArrayList<>();
		for (FriendEntry friendNode : root.friendslist().friends()) {
			if (friendNode.steamid() != null && !friendNode.steamid().isBlank()) {
				friendSteamIds.add(friendNode.steamid());
			}
		}

		if (friendSteamIds.isEmpty()) {
			return Collections.emptyList();
		}

		Map<String, SteamPlayerSummary> summaries = fetchPlayerSummaries(effectiveKey, friendSteamIds);

		return friendSteamIds.stream()
				.map(summaries::get)
				.filter(Objects::nonNull)
				.map(s -> new SteamFriendResponse(
						s.steamId(),
						s.personaName(),
						s.avatarUrl(),
						s.profileUrl(),
						familySteamIds.contains(s.steamId())
				))
				.sorted((a, b) -> a.personaName().compareToIgnoreCase(b.personaName()))
				.toList();
	}

	String normalizeToCommunityProfileUrl(String rawInput) {
		if (rawInput == null || rawInput.isBlank()) {
			throw new BusinessRuleException("Informe o link do perfil Steam ou SteamID");
		}
		String cleaned = rawInput.trim();

		Matcher profilesMatcher = STEAM_PROFILES_URL_PATTERN.matcher(cleaned);
		if (profilesMatcher.matches()) {
			return STEAM_COMMUNITY_BASE + "/profiles/" + profilesMatcher.group(1);
		}

		Matcher vanityMatcher = STEAM_ID_VANITY_URL_PATTERN.matcher(cleaned);
		if (vanityMatcher.matches()) {
			String vanitySlug = vanityMatcher.group(1);
			if (!STEAM_VANITY_SLUG_PATTERN.matcher(vanitySlug).matches()) {
				throw new BusinessRuleException(
						"Formato de link Steam invalido. Use um link como https://steamcommunity.com/id/nome ou https://steamcommunity.com/profiles/7656119..."
				);
			}
			return UriComponentsBuilder.fromUriString(STEAM_COMMUNITY_BASE)
					.pathSegment("id", vanitySlug)
					.build()
					.toUriString();
		}

		// Caso o usuario tenha colado apenas o SteamID64 numerico
		if (STEAM_ID64_PATTERN.matcher(cleaned).matches()) {
			return STEAM_COMMUNITY_BASE + "/profiles/" + cleaned;
		}

		// Caso tenha colado apenas o customURL (ex: "gaben" ou "meu_nick")
		String slug = cleaned.replaceAll("^/+|/+$", "");
		if (!STEAM_VANITY_SLUG_PATTERN.matcher(slug).matches()) {
			throw new BusinessRuleException(
					"Formato de link Steam invalido. Use um link como https://steamcommunity.com/id/nome ou https://steamcommunity.com/profiles/7656119..."
			);
		}
		return UriComponentsBuilder.fromUriString(STEAM_COMMUNITY_BASE)
				.pathSegment("id", slug)
				.build()
				.toUriString();
	}

	private Optional<SteamPlayerSummary> fetchPlayerSummaryFromCommunityXml(String xmlUrl) {
		try {
			String xml = restClient.get()
					.uri(URI.create(xmlUrl))
					.retrieve()
					.body(String.class);
			return parseProfileXml(xml);
		} catch (Exception ex) {
			log.debug("Falha ao buscar XML publico da Steam Community ({}): {}", xmlUrl, ex.getMessage());
			return Optional.empty();
		}
	}

	Optional<SteamPlayerSummary> parseProfileXml(String xml) {
		if (xml == null || xml.isBlank() || xml.contains("<error>")) {
			return Optional.empty();
		}
		String steamId64 = extractXmlTagValue(xml, "steamID64");
		if (steamId64 == null || !STEAM_ID64_PATTERN.matcher(steamId64).matches()) {
			return Optional.empty();
		}

		String personaName = extractXmlTagValue(xml, "steamID");
		if (personaName == null || personaName.isBlank()) {
			personaName = "Steam #" + steamId64;
		} else {
			personaName = unescapeHtml(personaName);
		}

		String avatarFull = extractXmlTagValue(xml, "avatarFull");
		if (avatarFull == null || avatarFull.isBlank()) {
			avatarFull = extractXmlTagValue(xml, "avatarMedium");
		}

		String customUrl = extractXmlTagValue(xml, "customURL");
		String profileUrl = (customUrl != null && !customUrl.isBlank())
				? STEAM_COMMUNITY_BASE + "/id/" + customUrl.trim() + "/"
				: STEAM_COMMUNITY_BASE + "/profiles/" + steamId64 + "/";

		return Optional.of(new SteamPlayerSummary(steamId64, personaName, avatarFull, profileUrl));
	}

	private List<SteamFriendResponse> fetchFriendsFromCommunityAjax(String baseProfileUrl, Set<String> familySteamIds) {
		String ajaxUrl = baseProfileUrl + "/friends/?ajax=1";
		try {
			String html = restClient.get()
					.uri(URI.create(ajaxUrl))
					.retrieve()
					.body(String.class);
			return parseFriendsAjaxHtml(html, familySteamIds);
		} catch (Exception ex) {
			log.debug("Falha ao buscar lista de amigos publica ({}): {}", ajaxUrl, ex.getMessage());
			return Collections.emptyList();
		}
	}

	List<SteamFriendResponse> parseFriendsAjaxHtml(String html, Set<String> familySteamIds) {
		if (html == null || html.isBlank()) {
			return Collections.emptyList();
		}

		Matcher idMatcher = FRIEND_BLOCK_STEAMID_PATTERN.matcher(html);
		List< Integer > starts = new ArrayList<>();
		List<String> steamIds = new ArrayList<>();

		while (idMatcher.find()) {
			starts.add(idMatcher.start());
			steamIds.add(idMatcher.group(1));
		}

		if (steamIds.isEmpty()) {
			return Collections.emptyList();
		}

		Map<String, SteamFriendResponse> uniqueFriends = new LinkedHashMap<>();
		for (int i = 0; i < steamIds.size(); i++) {
			String friendSteamId = steamIds.get(i);
			int chunkStart = starts.get(i);
			int chunkEnd = (i + 1 < starts.size()) ? starts.get(i + 1) : html.length();
			String block = html.substring(chunkStart, chunkEnd);

			String profileUrl = STEAM_COMMUNITY_BASE + "/profiles/" + friendSteamId;
			Matcher hrefMatcher = FRIEND_BLOCK_HREF_PATTERN.matcher(block);
			if (hrefMatcher.find()) {
				profileUrl = hrefMatcher.group(1).trim();
			}

			String avatarUrl = null;
			Matcher imgMatcher = FRIEND_BLOCK_IMG_PATTERN.matcher(block);
			if (imgMatcher.find()) {
				avatarUrl = imgMatcher.group(1).trim().replace("_medium.jpg", "_full.jpg");
			}

			String personaName = "Steam #" + friendSteamId;
			Matcher nameMatcher = FRIEND_BLOCK_NAME_PATTERN.matcher(block);
			if (nameMatcher.find()) {
				String rawName = nameMatcher.group(1)
						.replaceAll("<[^>]+>", "")
						.trim();
				if (!rawName.isBlank()) {
					personaName = unescapeHtml(rawName);
				}
			}

			uniqueFriends.putIfAbsent(
					friendSteamId,
					new SteamFriendResponse(
							friendSteamId,
							personaName,
							avatarUrl,
							profileUrl,
							familySteamIds.contains(friendSteamId)
					)
			);
		}

		return uniqueFriends.values().stream()
				.sorted((a, b) -> a.personaName().compareToIgnoreCase(b.personaName()))
				.toList();
	}

	static String extractXmlTagValue(String xml, String tag) {
		Pattern p = Pattern.compile("<" + tag + ">\\s*(?:<!\\[CDATA\\[([\\s\\S]*?)]]>|([\\s\\S]*?))\\s*</" + tag + ">");
		Matcher m = p.matcher(xml);
		if (!m.find()) {
			return null;
		}
		String cdata = m.group(1);
		String plain = m.group(2);
		String value = cdata != null ? cdata : plain;
		return value != null ? value.trim() : null;
	}

	static String unescapeHtml(String input) {
		if (input == null) {
			return null;
		}
		return input
				.replace("&amp;", "&")
				.replace("&lt;", "<")
				.replace("&gt;", ">")
				.replace("&quot;", "\"")
				.replace("&#39;", "'")
				.replace("&#039;", "'");
	}

	/**
	 * Busca jogos no catalogo brasileiro da loja Steam (nao exige API Key).
	 */
	public List<SteamGameSearchResponse> searchGames(String query) {
		if (query == null || query.isBlank()) {
			return Collections.emptyList();
		}

		URI searchUri = UriComponentsBuilder.fromUriString(STEAM_STORE_SEARCH_URL)
				.queryParam("term", query.trim())
				.queryParam("l", "portuguese")
				.queryParam("cc", "BR")
				.build()
				.encode()
				.toUri();

		StoreSearchEnvelope root = restClient.get()
				.uri(searchUri)
				.retrieve()
				.body(StoreSearchEnvelope.class);

		if (root == null || root.items() == null) {
			return Collections.emptyList();
		}

		List<SteamGameSearchResponse> results = new ArrayList<>();
		for (StoreSearchItem item : root.items()) {
			if (item.id() == null || item.id() <= 0 || item.name() == null || item.name().isBlank()) {
				continue;
			}

			BigDecimal priceBrl = BigDecimal.ZERO;
			String currency = "BRL";
			if (item.price() != null) {
				long finalCents = item.price().finalPrice() != null ? item.price().finalPrice() : 0L;
				priceBrl = BigDecimal.valueOf(finalCents)
						.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
				if (item.price().currency() != null && !item.price().currency().isBlank()) {
					currency = item.price().currency();
				}
			}

			String coverUrl = resolveCoverUrlForSearchItem(item.id(), item.tinyImage());
			results.add(new SteamGameSearchResponse(item.id(), item.name(), coverUrl, priceBrl, currency));
		}

		return results;
	}

	/**
	 * Resolve a URL da imagem de capa do jogo.
	 * Jogos mais recentes da Steam (como Moon Sweepers) usam diretorios com hash SHA-1 por arquivo
	 * (/store_item_assets/steam/apps/{appId}/{hash}/...), onde /steam/apps/{appId}/header.jpg retorna 404.
	 */
	public String resolveGameCoverUrl(Long appId, String currentCoverUrl) {
		if (appId == null || appId <= 0) {
			return currentCoverUrl;
		}
		if (currentCoverUrl != null
				&& !currentCoverUrl.isBlank()
				&& !currentCoverUrl.contains("cdn.akamai.steamstatic.com/steam/apps/")) {
			return currentCoverUrl;
		}
		return fetchAppHeaderImage(appId, currentCoverUrl != null ? currentCoverUrl : String.format(STEAM_HEADER_IMAGE_TEMPLATE, appId));
	}

	String resolveCoverUrlForSearchItem(Long appId, String tinyImage) {
		if (tinyImage != null && !tinyImage.isBlank()) {
			if (HASHED_STEAM_ASSET_PATTERN.matcher(tinyImage).find()) {
				return fetchAppHeaderImage(appId, tinyImage);
			}
			if (tinyImage.contains("capsule_231x87.jpg")) {
				return tinyImage.replace("capsule_231x87.jpg", "header.jpg");
			}
			return tinyImage;
		}
		return String.format(STEAM_HEADER_IMAGE_TEMPLATE, appId);
	}

	private String fetchAppHeaderImage(Long appId, String fallbackUrl) {
		if (appId == null || restClient == null) {
			return fallbackUrl;
		}
		String cached = appHeaderCache.get(appId);
		if (cached != null) {
			return cached;
		}
		try {
			URI detailsUri = UriComponentsBuilder.fromUriString(STEAM_APP_DETAILS_URL)
					.queryParam("appids", appId)
					.queryParam("filters", "basic")
					.build()
					.toUri();
			String json = restClient.get()
					.uri(detailsUri)
					.retrieve()
					.body(String.class);
			if (json != null) {
				Matcher m = HEADER_IMAGE_JSON_PATTERN.matcher(json);
				if (m.find()) {
					String headerUrl = m.group(1).replace("\\/", "/").trim();
					if (!headerUrl.isBlank()) {
						appHeaderCache.put(appId, headerUrl);
						return headerUrl;
					}
				}
			}
		} catch (Exception ex) {
			log.debug("Fallback para tiny_image ao buscar header_image do app {}: {}", appId, ex.getMessage());
		}
		if (fallbackUrl != null && !fallbackUrl.isBlank()) {
			appHeaderCache.put(appId, fallbackUrl);
		}
		return fallbackUrl;
	}

	@Getter
	@AllArgsConstructor
	public static class SteamImageResult {
		private final byte[] bytes;
		private final MediaType contentType;
	}

	/**
	 * Faz proxy seguro de imagens de capa do CDN oficial da Steam para permitir renderizacao em HTML5 Canvas sem bloqueio de CORS.
	 */
	public SteamImageResult fetchSteamImageBytes(String imageUrl) {
		if (imageUrl == null || imageUrl.isBlank()) {
			throw new BusinessRuleException("URL da imagem nao informada");
		}
		URI uri;
		try {
			uri = URI.create(imageUrl.trim());
		} catch (Exception ex) {
			throw new BusinessRuleException("URL da imagem invalida");
		}
		String scheme = uri.getScheme();
		String host = uri.getHost() != null ? uri.getHost().toLowerCase() : "";
		boolean allowedHost = ALLOWED_STEAM_IMAGE_HOSTS.contains(host)
				|| host.endsWith(".steamstatic.com");
		boolean allowedPort = uri.getPort() == -1 || uri.getPort() == 443;
		if (!"https".equalsIgnoreCase(scheme) || !allowedHost || !allowedPort || uri.getUserInfo() != null) {
			throw new BusinessRuleException("Apenas imagens oficiais do CDN da Steam sao permitidas");
		}
		try {
			RestClient imageClient = noRedirectRestClient != null ? noRedirectRestClient : restClient;
			ResponseEntity<byte[]> responseEntity = imageClient.get()
					.uri(uri)
					.retrieve()
					.toEntity(byte[].class);
			byte[] bytes = responseEntity.getBody();
			if (bytes == null || bytes.length == 0) {
				throw new BusinessRuleException("Imagem vazia retornada pela Steam");
			}
			if (bytes.length > MAX_STEAM_IMAGE_BYTES) {
				throw new BusinessRuleException("Imagem retornada pela Steam excede o tamanho maximo permitido");
			}
			MediaType contentType = responseEntity.getHeaders().getContentType();
			String subtype = contentType != null && contentType.getSubtype() != null
					? contentType.getSubtype().toLowerCase()
					: "";
			if (contentType != null
					&& (!"image".equalsIgnoreCase(contentType.getType()) || !ALLOWED_IMAGE_SUBTYPES.contains(subtype))) {
				throw new BusinessRuleException("O recurso retornado pela Steam nao e uma imagem raster valida");
			}
			MediaType safeMediaType = contentType != null
					? new MediaType(contentType.getType(), contentType.getSubtype())
					: MediaType.IMAGE_JPEG;
			return new SteamImageResult(bytes, safeMediaType);
		} catch (BusinessRuleException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new BusinessRuleException("Nao foi possivel carregar a capa da Steam");
		}
	}

	private Map<String, SteamPlayerSummary> fetchPlayerSummaries(String apiKey, List<String> steamIds) {
		Map<String, SteamPlayerSummary> result = new HashMap<>();
		int batchSize = 100;
		for (int i = 0; i < steamIds.size(); i += batchSize) {
			List<String> chunk = steamIds.subList(i, Math.min(i + batchSize, steamIds.size()));
			String joinedIds = String.join(",", chunk);

			URI summaryUri = UriComponentsBuilder.fromUriString(STEAM_API_BASE + "/ISteamUser/GetPlayerSummaries/v2/")
					.queryParam("key", apiKey)
					.queryParam("steamids", joinedIds)
					.build()
					.toUri();

			PlayerSummariesEnvelope root = restClient.get()
					.uri(summaryUri)
					.retrieve()
					.body(PlayerSummariesEnvelope.class);

			if (root != null && root.response() != null && root.response().players() != null) {
				for (PlayerSummaryNode player : root.response().players()) {
					String id = player.steamid();
					String name = player.personaname() != null ? player.personaname() : "Steam User";
					String avatar = player.avatarfull() != null ? player.avatarfull() : player.avatar();
					result.put(id, new SteamPlayerSummary(id, name, avatar, player.profileurl()));
				}
			}
		}
		return result;
	}
}
