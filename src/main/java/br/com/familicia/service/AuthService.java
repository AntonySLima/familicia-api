package br.com.familicia.service;

import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import br.com.familicia.dto.AuthDtos.AdminLoginRequest;
import br.com.familicia.dto.AuthDtos.AuthTokenResponse;
import br.com.familicia.dto.AuthDtos.DevLoginRequest;
import br.com.familicia.dto.AuthDtos.SteamLoginResult;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.mapper.MemberMapper;
import br.com.familicia.repository.MemberRepository;
import br.com.familicia.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
	private final MemberRepository memberRepository;
	private final InviteService inviteService;
	private final JwtService jwtService;
	private final MemberMapper memberMapper;

	@Value("${familicia.auth.dev-login-enabled:false}")
	private boolean devLoginEnabled;

	@Value("${familicia.auth.dev-login-open:false}")
	private boolean devLoginOpen;

	@Value("${familicia.auth.admin-login-enabled:true}")
	private boolean adminLoginEnabled;

	@Value("${familicia.auth.dev-admin-username:admin}")
	private String devAdminUsername;

	@Value("${familicia.auth.dev-admin-password:familicia}")
	private String devAdminPassword;

	@Value("${familicia.steam.admin-steam-id:}")
	private String configuredAdminSteamId;

	public boolean isDevLoginEnabled() {
		return devLoginEnabled;
	}

	public boolean isAdminLoginEnabled() {
		return adminLoginEnabled && devAdminPassword != null && !devAdminPassword.isBlank();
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
		if (!devLoginOpen) {
			throw new ForbiddenOperationException("Use o login de administrador com usuario e senha");
		}
		Member member = memberService.authenticateSteamUser(
				request.steamId().trim(),
				request.personaName(),
				request.avatarUrl()
		);
		return toTokenResponse(member);
	}

	public AuthTokenResponse adminLogin(AdminLoginRequest request) {
		if (!isAdminLoginEnabled()) {
			throw new ForbiddenOperationException("O login de administrador sem Steam esta desabilitado");
		}

		boolean usernameOk = constantTimeEquals(devAdminUsername, request.username());
		boolean passwordOk = constantTimeEquals(devAdminPassword, request.password());
		if (!usernameOk || !passwordOk) {
			throw new ForbiddenOperationException("Usuario ou senha de administrador invalidos");
		}

		String targetSteamId;
		String targetName = (request.personaName() != null && !request.personaName().isBlank())
				? request.personaName().trim()
				: null;

		if (request.steamId() != null && !request.steamId().isBlank()) {
			targetSteamId = request.steamId().trim();
		} else if (configuredAdminSteamId != null && !configuredAdminSteamId.isBlank()) {
			targetSteamId = configuredAdminSteamId.trim();
		} else {
			Member existingAdmin = memberRepository.findAllByOrderByCreatedAtAsc().stream()
					.filter(m -> m.getRole() == MemberRole.ADMIN)
					.findFirst()
					.orElse(null);
			if (existingAdmin != null) {
				targetSteamId = existingAdmin.getSteamId();
				if (targetName == null) {
					targetName = existingAdmin.getPersonaName();
				}
			} else {
				targetSteamId = "76561198000000001";
				if (targetName == null) {
					targetName = "AdminSteam";
				}
			}
		}

		Member member = memberService.authenticateSteamUser(targetSteamId, targetName, null);
		return toTokenResponse(member);
	}

	private boolean constantTimeEquals(String expected, String actual) {
		if (expected == null || actual == null) {
			return false;
		}
		return MessageDigest.isEqual(
				expected.trim().getBytes(StandardCharsets.UTF_8),
				actual.trim().getBytes(StandardCharsets.UTF_8)
		);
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
