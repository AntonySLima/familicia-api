package br.com.familicia.dto;

import br.com.familicia.domain.MemberRole;
import br.com.familicia.domain.PixKeyType;
import br.com.familicia.util.PixKeyValidator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.experimental.UtilityClass;

import java.time.Instant;
import java.util.UUID;

@UtilityClass
public class MemberDtos {

	public record PixConfigRequest(
			PixKeyType pixKeyType,

			@NotBlank(message = "A chave Pix e obrigatoria")
			@Size(max = 150, message = "A chave Pix deve ter no maximo 150 caracteres")
			String pixKey,

			@Size(max = 25, message = "O nome do recebedor deve ter no maximo 25 caracteres")
			String pixMerchantName,

			@Size(max = 15, message = "A cidade do recebedor deve ter no maximo 15 caracteres")
			String pixMerchantCity
	) {
		public PixConfigRequest(String pixKey, String pixMerchantName, String pixMerchantCity) {
			this(PixKeyValidator.detectType(pixKey), pixKey, pixMerchantName, pixMerchantCity);
		}

		public PixConfigRequest(PixKeyType pixKeyType, String pixKey) {
			this(pixKeyType, pixKey, null, null);
		}

		public PixConfigRequest(String pixKey) {
			this(PixKeyValidator.detectType(pixKey), pixKey, null, null);
		}
	}

	public record SteamApiKeyRequest(
			@NotBlank(message = "A chave da Steam Web API e obrigatoria")
			@Size(min = 16, max = 128, message = "A chave da Steam Web API parece invalida")
			String steamApiKey
	) {
	}

	public record CreateMemberRequest(
			@NotBlank(message = "O steamId e obrigatorio")
			@Size(max = 32)
			String steamId,

			@NotBlank(message = "O nome de exibicao e obrigatorio")
			@Size(max = 100)
			String personaName,

			@Size(max = 500)
			@Pattern(regexp = "^$|^https://[^\\s]+$", message = "A URL do avatar deve comecar com https://")
			String avatarUrl
	) {
	}

	public record UpdateFamilyNameRequest(
			@NotBlank(message = "O nome da familia e obrigatorio")
			@Size(min = 3, max = 60, message = "O nome da familia deve ter entre 3 e 60 caracteres")
			String name
	) {
	}

	public record UpdateFamilyAvatarRequest(
			@Size(max = 60000, message = "A imagem da familia e muito grande (limite ~45KB apos compressao)")
			String avatarUrl
	) {
	}

	public record AddMemberByProfileRequest(
			@NotBlank(message = "Informe o link do perfil Steam ou SteamID")
			@Size(max = 300, message = "O link do perfil deve ter no maximo 300 caracteres")
			String profileUrl
	) {
	}

	public record MemberResponse(
			UUID id,
			UUID familyId,
			String familyName,
			String familyAvatarUrl,
			String steamId,
			String personaName,
			String avatarUrl,
			MemberRole role,
			PixKeyType pixKeyType,
			String maskedPixKey,
			String pixMerchantName,
			String pixMerchantCity,
			boolean pixConfigured,
			boolean steamApiKeyConfigured,
			String maskedSteamApiKey,
			boolean active,
			Instant createdAt
	) {
	}

	public record MemberSummaryResponse(
			UUID id,
			String steamId,
			String personaName,
			String avatarUrl,
			boolean pixConfigured
	) {
	}
}
