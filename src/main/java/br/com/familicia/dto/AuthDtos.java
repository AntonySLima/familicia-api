package br.com.familicia.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.experimental.UtilityClass;

@UtilityClass
public class AuthDtos {

	public record DevLoginRequest(
			@NotBlank(message = "O steamId e obrigatorio")
			@Size(max = 32)
			String steamId,
			String personaName,
			String avatarUrl
	) {
	}

	public record AdminLoginRequest(
			@NotBlank(message = "O usuario e obrigatorio")
			String username,

			@NotBlank(message = "A senha e obrigatoria")
			String password,

			@Size(max = 32)
			String steamId,

			String personaName
	) {
	}

	public record AuthTokenResponse(
			String token,
			MemberDtos.MemberResponse member
	) {
	}

	/**
	 * Resultado do login via Steam OpenID: token JWT emitido e se o membro entrou por convite.
	 */
	public record SteamLoginResult(
			String token,
			boolean joinedViaInvite
	) {
	}
}
