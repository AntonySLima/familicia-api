package br.com.familicia.controller;

import br.com.familicia.service.AsaasService;
import br.com.familicia.service.SplitService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/webhooks/asaas")
@RequiredArgsConstructor
@Slf4j
public class AsaasWebhookController {

	private final AsaasService asaasService;
	private final SplitService splitService;

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AsaasWebhookPayload(String event, AsaasWebhookPayment payment) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AsaasWebhookPayment(
			String id,
			String status,
			BigDecimal value,
			String pixQrCodeId,
			String externalReference
	) {
	}

	@PostMapping
	public ResponseEntity<Map<String, Object>> receiveWebhook(
			@RequestHeader(value = "asaas-access-token", required = false) String accessToken,
			@RequestBody(required = false) AsaasWebhookPayload payload
	) {
		if (!asaasService.isWebhookTokenValid(accessToken)) {
			log.warn("Webhook Asaas rejeitado: token ausente ou invalido");
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("received", false));
		}

		if (payload == null || payload.event() == null || payload.payment() == null) {
			return ResponseEntity.ok(Map.of("received", true));
		}

		String event = payload.event().trim();
		if ("PAYMENT_RECEIVED".equalsIgnoreCase(event) || "PAYMENT_CONFIRMED".equalsIgnoreCase(event)) {
			AsaasWebhookPayment p = payload.payment();
			splitService.handleAsaasPaymentReceived(
					p.id(),
					p.pixQrCodeId(),
					p.externalReference(),
					p.value(),
					p.status()
			);
		}

		return ResponseEntity.ok(Map.of("received", true));
	}
}
