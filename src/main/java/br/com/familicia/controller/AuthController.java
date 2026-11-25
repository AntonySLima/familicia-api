package br.com.familicia.controller;

import br.com.familicia.dto.AuthDtos.SteamLoginResult;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.security.JwtAuthenticationFilter;
import br.com.familicia.service.AuthService;
import br.com.familicia.service.SteamOpenIdService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

	private final SteamOpenIdService steamOpenIdService;
	private final AuthService authService;

	@Value("${familicia.steam.frontend-redirect-url:/login}")
	private String frontendRedirectUrl;

	@Value("${familicia.jwt.expiration-hours:168}")
	private long jwtExpirationHours;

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
	public ResponseEntity<Void> handleSteamCallback(
			@RequestParam Map<String, String> queryParams,
			HttpServletRequest request
	) {
		String targetBase = (frontendRedirectUrl != null && !frontendRedirectUrl.isBlank())
				? frontendRedirectUrl.trim()
				: "/login";

		try {
			SteamLoginResult result = authService.loginWithSteam(queryParams, queryParams.get("inviteToken"));

			ResponseCookie authCookie = ResponseCookie.from(JwtAuthenticationFilter.JWT_COOKIE_NAME, result.token())
					.httpOnly(true)
					.secure(isSecureRequest(request))
					.path("/")
					.sameSite("Lax")
					.maxAge(Duration.ofHours(jwtExpirationHours))
					.build();

			UriComponentsBuilder redirectBuilder = UriComponentsBuilder.fromUriString(targetBase);
			if (result.joinedViaInvite()) {
				redirectBuilder.queryParam("joined", "true");
			}

			return ResponseEntity.status(HttpStatus.FOUND)
					.header(HttpHeaders.SET_COOKIE, authCookie.toString())
					.header(HttpHeaders.LOCATION, redirectBuilder.build().toUriString())
					.build();
		} catch (Exception ex) {
			log.warn("Falha na autenticacao OpenID da Steam: {}", ex.getMessage());
			String errorCode = mapSteamCallbackErrorCode(ex);
			URI errorRedirectUri = UriComponentsBuilder.fromUriString(targetBase)
					.queryParam("error", errorCode)
					.build()
					.encode()
					.toUri();
			return ResponseEntity.status(HttpStatus.FOUND)
					.header(HttpHeaders.LOCATION, errorRedirectUri.toString())
					.build();
		}
	}

	@PostMapping("/logout")
	public ResponseEntity<Void> logout(HttpServletRequest request) {
		ResponseCookie clearCookie = ResponseCookie.from(JwtAuthenticationFilter.JWT_COOKIE_NAME, "")
				.httpOnly(true)
				.secure(isSecureRequest(request))
				.path("/")
				.sameSite("Lax")
				.maxAge(0)
				.build();
		return ResponseEntity.noContent()
				.header(HttpHeaders.SET_COOKIE, clearCookie.toString())
				.build();
	}

	private boolean isSecureRequest(HttpServletRequest request) {
		if (request.isSecure()) {
			return true;
		}
		String forwardedProto = request.getHeader("X-Forwarded-Proto");
		return forwardedProto != null && "https".equalsIgnoreCase(forwardedProto.trim());
	}

	private String mapSteamCallbackErrorCode(Exception ex) {
		if (ex instanceof BusinessRuleException) {
			return "steam_invite_or_rule_error";
		}
		if (ex instanceof IllegalArgumentException) {
			return "invalid_steam_callback";
		}
		return "steam_auth_failed";
	}
}
