package br.com.familicia.controller;

import br.com.familicia.dto.SteamDtos.SteamFriendResponse;
import br.com.familicia.dto.SteamDtos.SteamGameSearchResponse;
import br.com.familicia.dto.SteamDtos.SteamPresenceResponse;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.service.SteamApiService;
import br.com.familicia.service.SteamApiService.SteamImageResult;
import br.com.familicia.service.SteamPresenceService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/steam")
@Validated
@RequiredArgsConstructor
public class SteamController {

	private final SteamApiService steamApiService;
	private final SteamPresenceService steamPresenceService;

	@GetMapping("/friends")
	public ResponseEntity<List<SteamFriendResponse>> getFriends(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@RequestParam(value = "profileUrl", required = false) String profileUrl
	) {
		return ResponseEntity.ok(steamApiService.getFriendsList(principal.steamId(), profileUrl));
	}

	@GetMapping("/presence")
	public ResponseEntity<List<SteamPresenceResponse>> getFamilyPresence(
			@AuthenticationPrincipal AuthenticatedMember principal
	) {
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noStore())
				.body(steamPresenceService.getFamilyPresence(principal.steamId()));
	}

	@GetMapping("/games")
	public ResponseEntity<List<SteamGameSearchResponse>> searchGames(@RequestParam("q") @NotBlank String query) {
		return ResponseEntity.ok(steamApiService.searchGames(query));
	}

	@GetMapping("/game-cover")
	public ResponseEntity<byte[]> getGameCover(@RequestParam("url") @NotBlank String url) {
		SteamImageResult image = steamApiService.fetchSteamImageBytes(url);
		return ResponseEntity.ok()
				.contentType(image.getContentType())
				.cacheControl(CacheControl.maxAge(6, TimeUnit.HOURS).cachePublic())
				.body(image.getBytes());
	}
}
