package br.com.familicia.controller;

import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Endpoints exclusivos para ambiente de desenvolvimento/testes.
 * Registrado apenas quando {@code familicia.auth.dev-login-enabled=true}.
 */
@RestController
@RequestMapping("/api")
@ConditionalOnProperty(name = "familicia.auth.dev-login-enabled", havingValue = "true")
@RequiredArgsConstructor
public class DevAuthController {

	private final AuthService authService;

	@PostMapping("/auth/dev-login")
	public ResponseEntity<AuthTokenResponse> devLogin(@Valid @RequestBody DevLoginRequest request) {
		return ResponseEntity.ok(authService.devLogin(request));
	}

	@PostMapping("/auth/dev-reset")
	public ResponseEntity<Map<String, String>> devReset() {
		authService.devReset();
		return ResponseEntity.ok(Map.of("message", "Banco e Admin resetados com sucesso"));
	}

	/**
	 * Permite aceitar um convite de uso unico no modo de desenvolvimento (sem navegador Steam).
	 */
	@PostMapping("/public/invites/{token}/dev-accept")
	public ResponseEntity<AuthTokenResponse> devAcceptInvite(
			@PathVariable UUID token,
			@Valid @RequestBody DevLoginRequest request
	) {
		return ResponseEntity.ok(authService.devAcceptInvite(token, request));
	}
}
