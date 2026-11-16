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

	public record SteamGameSearchResponse(
			Long appId,
			String title,
			String coverUrl,
			BigDecimal currentPrice,
			String currency
	) {
	}
}
