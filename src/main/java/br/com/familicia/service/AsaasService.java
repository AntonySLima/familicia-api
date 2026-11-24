package br.com.familicia.service;

import br.com.familicia.domain.PixKeyType;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.util.PixKeyValidator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AsaasService {

	private final RestClient restClient;

	@Value("${familicia.asaas.enabled:false}")
	private boolean enabled;

	@Value("${familicia.asaas.base-url:https://api-sandbox.asaas.com/v3}")
	private String baseUrl;

	@Value("${familicia.asaas.api-key:}")
	private String apiKey;

	@Value("${familicia.asaas.pix-key:}")
	private String pixKey;

	@Value("${familicia.asaas.webhook-token:}")
	private String webhookToken;

	@Value("${familicia.asaas.pix-in-fee:0.99}")
	private BigDecimal pixInFee;

	@Value("${familicia.asaas.pix-out-fee:0.00}")
	private BigDecimal pixOutFee;

	@Value("${familicia.asaas.auto-payout-enabled:true}")
	private boolean autoPayoutEnabled;

	public record AsaasQrCodeResult(String id, String payload) {
	}

	public record AsaasPaymentResult(String id, String status, BigDecimal value, String pixQrCodeId, String externalReference) {
	}

	public record AsaasTransferResult(String id, String status) {
	}

	public record AsaasPixKey(String key, String keyType) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StaticQrCodeResponse(String id, String payload, Boolean allowsMultiplePayments) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PaymentListResponse(List<PaymentNode> data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PaymentNode(String id, String status, BigDecimal value, String pixQrCodeId, String externalReference) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record TransferResponse(String id, String status) {
	}

	public boolean isEnabled() {
		return enabled
				&& apiKey != null && !apiKey.isBlank()
				&& pixKey != null && !pixKey.isBlank();
	}

	public BigDecimal getPixInFee() {
		return pixInFee != null ? pixInFee.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
	}

	public BigDecimal getPixOutFee() {
		return pixOutFee != null ? pixOutFee.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
	}

	public boolean isAutoPayoutEnabled() {
		return autoPayoutEnabled;
	}

	public boolean isWebhookTokenValid(String headerToken) {
		if (webhookToken == null || webhookToken.isBlank() || headerToken == null || headerToken.isBlank()) {
			return false;
		}
		return MessageDigest.isEqual(
				webhookToken.trim().getBytes(StandardCharsets.UTF_8),
				headerToken.trim().getBytes(StandardCharsets.UTF_8)
		);
	}

	public boolean isSameAsAsaasPixKey(String otherPixKey) {
		if (pixKey == null || pixKey.isBlank() || otherPixKey == null || otherPixKey.isBlank()) {
			return false;
		}
		return normalizeForComparison(pixKey).equals(normalizeForComparison(otherPixKey));
	}

	public AsaasPixKey formatPixKeyForAsaasTransfer(PixKeyType type, String normalizedKey) {
		PixKeyType effectiveType = type != null ? type : PixKeyValidator.detectType(normalizedKey);
		String trimmed = normalizedKey != null ? normalizedKey.trim() : "";
		return switch (effectiveType) {
			case CPF -> new AsaasPixKey(trimmed.replaceAll("\\D", ""), "CPF");
			case PHONE -> {
				String digits = trimmed.replaceAll("\\D", "");
				if (digits.startsWith("55") && digits.length() >= 12) {
					digits = digits.substring(2);
				}
				yield new AsaasPixKey(digits, "PHONE");
			}
			case EMAIL -> new AsaasPixKey(trimmed.toLowerCase(Locale.ROOT), "EMAIL");
			case RANDOM -> new AsaasPixKey(trimmed, "EVP");
		};
	}

	private static final ZoneId BRAZIL_ZONE = ZoneId.of("America/Sao_Paulo");
	private static final DateTimeFormatter ASAAS_DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	public AsaasQrCodeResult createStaticSingleUseQrCode(
			BigDecimal value,
			String description,
			String externalReference
	) {
		return createStaticSingleUseQrCode(value, description, externalReference, null);
	}

	public AsaasQrCodeResult createStaticSingleUseQrCode(
			BigDecimal value,
			String description,
			String externalReference,
			Instant expirationAt
	) {
		ensureConfigured();
		String sanitizedDescription = sanitizeAsaasDescription(description, 100);
		String sanitizedRef = externalReference != null
				? externalReference.substring(0, Math.min(100, externalReference.length()))
				: null;

		Map<String, Object> body = new HashMap<>();
		body.put("addressKey", pixKey.trim());
		body.put("description", sanitizedDescription);
		body.put("value", value.setScale(2, RoundingMode.HALF_UP));
		body.put("format", "PAYLOAD");
		body.put("allowsMultiplePayments", false);
		body.put("externalReference", sanitizedRef != null ? sanitizedRef : "");
		if (expirationAt != null) {
			String formattedExpiration = ASAAS_DATETIME_FORMATTER.format(expirationAt.atZone(BRAZIL_ZONE));
			body.put("expirationDate", formattedExpiration);
		}

		try {
			StaticQrCodeResponse response = restClient.post()
					.uri(normalizedBaseUrl() + "/pix/qrCodes/static")
					.header("access_token", apiKey.trim())
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(StaticQrCodeResponse.class);

			if (response == null || response.id() == null || response.payload() == null) {
				throw new BusinessRuleException("Resposta invalida do Asaas ao gerar QR Code Pix");
			}
			return new AsaasQrCodeResult(response.id(), response.payload());
		} catch (RestClientResponseException ex) {
			log.error("Erro Asaas ao criar QR Code Pix ({}): {}", ex.getStatusCode(), ex.getResponseBodyAsString());
			throw new BusinessRuleException("Falha ao gerar cobranca Pix no Asaas: " + ex.getStatusCode());
		} catch (BusinessRuleException ex) {
			throw ex;
		} catch (Exception ex) {
			log.error("Erro de comunicacao com Asaas ao criar QR Code Pix: {}", ex.getMessage());
			throw new BusinessRuleException("Nao foi possivel conectar ao Asaas para gerar o Pix");
		}
	}

	public Optional<AsaasPaymentResult> findReceivedPaymentByQrCodeId(String qrCodeId) {
		if (!isEnabled() || qrCodeId == null || qrCodeId.isBlank()) {
			return Optional.empty();
		}
		try {
			PaymentListResponse response = restClient.get()
					.uri(normalizedBaseUrl() + "/payments?pixQrCodeId=" + qrCodeId.trim())
					.header("access_token", apiKey.trim())
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.body(PaymentListResponse.class);

			if (response == null || response.data() == null) {
				return Optional.empty();
			}

			return response.data().stream()
					.filter(p -> "RECEIVED".equalsIgnoreCase(p.status()) || "CONFIRMED".equalsIgnoreCase(p.status()))
					.map(p -> new AsaasPaymentResult(p.id(), p.status(), p.value(), p.pixQrCodeId(), p.externalReference()))
					.findFirst();
		} catch (Exception ex) {
			log.warn("Falha ao consultar pagamento do QR Code {} no Asaas: {}", qrCodeId, ex.getMessage());
			return Optional.empty();
		}
	}

	public AsaasTransferResult createPixTransfer(
			BigDecimal value,
			PixKeyType pixKeyType,
			String normalizedKey,
			String description
	) {
		ensureConfigured();
		AsaasPixKey formatted = formatPixKeyForAsaasTransfer(pixKeyType, normalizedKey);
		Map<String, Object> body = Map.of(
				"value", value.setScale(2, RoundingMode.HALF_UP),
				"pixAddressKey", formatted.key(),
				"pixAddressKeyType", formatted.keyType(),
				"description", sanitizeAsaasDescription(description, 100)
		);

		try {
			TransferResponse response = restClient.post()
					.uri(normalizedBaseUrl() + "/transfers")
					.header("access_token", apiKey.trim())
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(TransferResponse.class);

			if (response == null || response.id() == null) {
				throw new BusinessRuleException("Resposta invalida do Asaas ao realizar transferencia Pix");
			}
			return new AsaasTransferResult(response.id(), response.status());
		} catch (RestClientResponseException ex) {
			log.error("Erro Asaas ao transferir Pix ({}): {}", ex.getStatusCode(), ex.getResponseBodyAsString());
			throw new BusinessRuleException("Asaas recusou o repasse (" + ex.getStatusCode() + "): " + ex.getResponseBodyAsString());
		} catch (BusinessRuleException ex) {
			throw ex;
		} catch (Exception ex) {
			log.error("Erro de comunicacao com Asaas ao transferir Pix: {}", ex.getMessage());
			throw new BusinessRuleException("Erro ao comunicar com Asaas para repasse: " + ex.getMessage());
		}
	}

	public void deleteStaticQrCode(String qrCodeId) {
		if (!isEnabled() || qrCodeId == null || qrCodeId.isBlank()) {
			return;
		}
		try {
			restClient.delete()
					.uri(normalizedBaseUrl() + "/pix/qrCodes/static/" + qrCodeId.trim())
					.header("access_token", apiKey.trim())
					.accept(MediaType.APPLICATION_JSON)
					.retrieve()
					.toBodilessEntity();
		} catch (Exception ex) {
			log.warn("Nao foi possivel excluir QR Code estatico {} no Asaas: {}", qrCodeId, ex.getMessage());
		}
	}

	public void refundPayment(String asaasPaymentId, BigDecimal value, String description) {
		ensureConfigured();
		if (asaasPaymentId == null || asaasPaymentId.isBlank()) {
			throw new BusinessRuleException("ID do pagamento no Asaas ausente para estorno");
		}
		Map<String, Object> body = new HashMap<>();
		body.put("description", sanitizeAsaasDescription(description, 100));
		if (value != null && value.compareTo(BigDecimal.ZERO) > 0) {
			body.put("value", value.setScale(2, RoundingMode.HALF_UP));
		}

		try {
			restClient.post()
					.uri(normalizedBaseUrl() + "/payments/" + asaasPaymentId.trim() + "/refund")
					.header("access_token", apiKey.trim())
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.toBodilessEntity();
		} catch (RestClientResponseException ex) {
			log.error("Erro Asaas ao estornar pagamento {} ({}): {}", asaasPaymentId, ex.getStatusCode(), ex.getResponseBodyAsString());
			throw new BusinessRuleException("Asaas recusou o estorno (" + ex.getStatusCode() + "): " + ex.getResponseBodyAsString());
		} catch (Exception ex) {
			log.error("Erro de comunicacao com Asaas ao estornar pagamento {}: {}", asaasPaymentId, ex.getMessage());
			throw new BusinessRuleException("Erro ao comunicar com Asaas para estorno: " + ex.getMessage());
		}
	}

	private void ensureConfigured() {
		if (!isEnabled()) {
			throw new BusinessRuleException("Integracao Asaas nao esta habilitada ou configurada no servidor");
		}
	}

	private String normalizedBaseUrl() {
		String trimmed = baseUrl == null ? "https://api-sandbox.asaas.com/v3" : baseUrl.trim();
		return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
	}

	private String normalizeForComparison(String rawKey) {
		String trimmed = rawKey.trim();
		if (trimmed.contains("@")) {
			return trimmed.toLowerCase(Locale.ROOT);
		}
		if (trimmed.matches("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")) {
			return trimmed.toLowerCase(Locale.ROOT);
		}
		String digits = trimmed.replaceAll("\\D", "");
		if (digits.startsWith("55") && digits.length() >= 12) {
			digits = digits.substring(2);
		}
		return digits;
	}

	private String sanitizeAsaasDescription(String input, int maxLength) {
		if (input == null || input.isBlank()) {
			return "Familicia Rateio";
		}
		String cleaned = input.trim().replaceAll("\\s+", " ");
		return cleaned.length() > maxLength ? cleaned.substring(0, maxLength) : cleaned;
	}
}
