package br.com.familicia.service;

import br.com.familicia.domain.Member;
import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.AuthDtos.SteamLoginResult;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.mapper.MemberMapper;
import br.com.familicia.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Orquestra autenticacao (Steam OpenID, dev-login e aceite de convites) e emissao de JWT,
 * mantendo as entidades de dominio fora da camada de controllers.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

	private final SteamOpenIdService steamOpenIdService;
	private final MemberService memberService;
	private final InviteService inviteService;
	private final JwtService jwtService;
	private final MemberMapper memberMapper;

	@Value("${familicia.auth.dev-login-enabled:false}")
	private boolean devLoginEnabled;

	public boolean isDevLoginEnabled() {
		return devLoginEnabled;
	}

	public SteamLoginResult loginWithSteam(Map<String, String> openIdParams, String inviteToken) {
		String steamId = steamOpenIdService.verifyAndExtractSteamId(openIdParams);

		if (inviteToken != null && !inviteToken.isBlank()) {
			Member member = inviteService.consumeInviteAndRegisterMember(
					UUID.fromString(inviteToken.trim()), steamId, null, null
			);
			return new SteamLoginResult(jwtService.generateToken(member), true);
		}

		Member member = memberService.authenticateSteamUser(steamId, null, null);
		return new SteamLoginResult(jwtService.generateToken(member), false);
	}

	public AuthTokenResponse devLogin(DevLoginRequest request) {
		requireDevMode("O login de desenvolvimento (dev-login) esta desabilitado");
		Member member = memberService.authenticateSteamUser(
				request.steamId().trim(),
				request.personaName(),
				request.avatarUrl()
		);
		return toTokenResponse(member);
	}

	public AuthTokenResponse devAcceptInvite(UUID token, DevLoginRequest request) {
		requireDevMode("O aceite de desenvolvimento esta desabilitado");
		Member member = inviteService.consumeInviteAndRegisterMember(
				token,
				request.steamId().trim(),
				request.personaName(),
				request.avatarUrl()
		);
		return toTokenResponse(member);
	}

	public void devReset() {
		requireDevMode("O reset de desenvolvimento (dev-reset) esta desabilitado");
		memberService.resetAllForDev();
	}

	private AuthTokenResponse toTokenResponse(Member member) {
		return new AuthTokenResponse(jwtService.generateToken(member), memberMapper.toResponse(member));
	}

	private void requireDevMode(String message) {
		if (!devLoginEnabled) {
			throw new ForbiddenOperationException(message);
		}
	}
}
