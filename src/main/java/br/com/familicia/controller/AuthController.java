package br.com.familicia.controller;

import br.com.familicia.dto.AuthDtos.AdminLoginRequest;
import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.AuthDtos.SteamLoginResult;
import br.com.familicia.service.AuthService;
import br.com.familicia.service.SteamOpenIdService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final SteamOpenIdService steamOpenIdService;
	private final AuthService authService;

	@Value("${familicia.steam.frontend-redirect-url:/login}")
	private String frontendRedirectUrl;

	@GetMapping("/config")
	public ResponseEntity<Map<String, Boolean>> getAuthConfig() {
		return ResponseEntity.ok(Map.of(
				"devLoginEnabled", authService.isDevLoginEnabled(),
				"adminLoginEnabled", authService.isAdminLoginEnabled()
		));
	}

	@GetMapping("/steam/login")
	public ResponseEntity<Void> redirectToSteamLogin(
			@RequestParam(name = "inviteToken", required = false) String inviteToken
	) {
		URI steamLoginUri = steamOpenIdService.buildAuthenticationUrl(inviteToken);
		return ResponseEntity.status(HttpStatus.FOUND)
				.location(steamLoginUri)
				.build();
	}

	@GetMapping("/steam/callback")
	public ResponseEntity<Void> handleSteamCallback(@RequestParam Map<String, String> queryParams) {
		String targetBase = (frontendRedirectUrl != null && !frontendRedirectUrl.isBlank())
				? frontendRedirectUrl.trim()
				: "/login";

		try {
			SteamLoginResult result = authService.loginWithSteam(queryParams, queryParams.get("inviteToken"));

			UriComponentsBuilder redirectBuilder = UriComponentsBuilder.fromUriString(targetBase)
					.queryParam("token", result.token());
			if (result.joinedViaInvite()) {
				redirectBuilder.queryParam("joined", "true");
			}

			return ResponseEntity.status(HttpStatus.FOUND)
					.header(HttpHeaders.LOCATION, redirectBuilder.build().toUriString())
					.build();
		} catch (Exception ex) {
			URI errorRedirectUri = UriComponentsBuilder.fromUriString(targetBase)
					.queryParam("error", ex.getMessage())
					.build()
					.encode()
					.toUri();
			return ResponseEntity.status(HttpStatus.FOUND)
					.header(HttpHeaders.LOCATION, errorRedirectUri.toString())
					.build();
		}
	}

	@PostMapping("/dev-login")
	public ResponseEntity<AuthTokenResponse> devLogin(@Valid @RequestBody DevLoginRequest request) {
		return ResponseEntity.ok(authService.devLogin(request));
	}

	@PostMapping("/admin-login")
	public ResponseEntity<AuthTokenResponse> adminLogin(@Valid @RequestBody AdminLoginRequest request) {
		return ResponseEntity.ok(authService.adminLogin(request));
	}

	@PostMapping("/dev-reset")
	public ResponseEntity<Map<String, String>> devReset() {
		authService.devReset();
		return ResponseEntity.ok(Map.of("message", "Banco e Admin resetados com sucesso"));
	}
}
