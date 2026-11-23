package br.com.familicia.dto;

import lombok.experimental.UtilityClass;

import java.math.BigDecimal;

@UtilityClass
public class SteamDtos {

	public record SteamFriendResponse(
			String steamId,
			String personaName,
			String avatarUrl,
			String profileUrl,
			boolean alreadyInFamily
	) {
	}

	/**
	 * Status atual de um membro na Steam.
	 * status: IN_GAME, ONLINE, AWAY, BUSY, SNOOZE, OFFLINE ou UNKNOWN (perfil privado / indisponivel).
	 */
	public record SteamPresenceResponse(
			String memberId,
			String steamId,
			String status,
			String statusLabel,
			Long gameAppId,
			String gameName,
			String gameCoverUrl,
			String gameStoreUrl,
			Long lastLogoffEpochSeconds
	) {
	}

	public record SteamGameSearchResponse(
			Long appId,
			String title,
			String coverUrl,
			BigDecimal currentPrice,
			String currency
	) {
	}
}
