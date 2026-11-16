package br.com.familicia.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "members")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.EAGER)
	@JoinColumn(name = "family_id")
	private SteamFamily family;

	@Column(name = "steam_id", nullable = false, unique = true, length = 32)
	private String steamId;

	@Column(name = "persona_name", nullable = false, length = 100)
	private String personaName;

	@Column(name = "avatar_url", length = 500)
	private String avatarUrl;

	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false, length = 20)
	@Builder.Default
	private MemberRole role = MemberRole.MEMBER;

	@Enumerated(EnumType.STRING)
	@Column(name = "pix_key_type", length = 20)
	private PixKeyType pixKeyType;

	@Column(name = "pix_key", length = 500)
	private String pixKey;

	@Column(name = "masked_pix_key", length = 80)
	private String maskedPixKey;

	@Column(name = "pix_merchant_name", length = 25)
	private String pixMerchantName;

	@Column(name = "pix_merchant_city", length = 15)
	private String pixMerchantCity;

	@Column(name = "encrypted_steam_api_key", length = 500)
	private String encryptedSteamApiKey;

	@Column(name = "masked_steam_api_key", length = 32)
	private String maskedSteamApiKey;

	@Column(name = "active", nullable = false)
	@Builder.Default
	private boolean active = true;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void prePersist() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
		if (role == null) {
			role = MemberRole.MEMBER;
		}
	}

	public boolean hasPixConfigured() {
		return pixKey != null && !pixKey.isBlank();
	}

	public boolean hasSteamApiKeyConfigured() {
		return encryptedSteamApiKey != null && !encryptedSteamApiKey.isBlank();
	}
}
