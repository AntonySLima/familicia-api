package br.com.familicia.service;

import br.com.familicia.domain.PixKeyType;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class AsaasServiceTest {

	private AsaasService createService(String pixKey, String webhookToken) {
		AsaasService service = new AsaasService(RestClient.builder().build());
		ReflectionTestUtils.setField(service, "enabled", true);
		ReflectionTestUtils.setField(service, "apiKey", "test-api-key");
		ReflectionTestUtils.setField(service, "pixKey", pixKey);
		ReflectionTestUtils.setField(service, "webhookToken", webhookToken);
		return service;
	}

	@Test
	void shouldFormatPixKeysForAsaasTransfer() {
		AsaasService service = createService("owner@email.com", "secret");

		AsaasService.AsaasPixKey cpf = service.formatPixKeyForAsaasTransfer(PixKeyType.CPF, "123.456.789-01");
		assertThat(cpf.key()).isEqualTo("12345678901");
		assertThat(cpf.keyType()).isEqualTo("CPF");

		AsaasService.AsaasPixKey phone = service.formatPixKeyForAsaasTransfer(PixKeyType.PHONE, "+5511999998888");
		assertThat(phone.key()).isEqualTo("11999998888");
		assertThat(phone.keyType()).isEqualTo("PHONE");

		AsaasService.AsaasPixKey email = service.formatPixKeyForAsaasTransfer(PixKeyType.EMAIL, "Amigo@Email.com");
		assertThat(email.key()).isEqualTo("amigo@email.com");
		assertThat(email.keyType()).isEqualTo("EMAIL");

		AsaasService.AsaasPixKey evp = service.formatPixKeyForAsaasTransfer(
				PixKeyType.RANDOM,
				"123e4567-e89b-12d3-a456-426614174000"
		);
		assertThat(evp.key()).isEqualTo("123e4567-e89b-12d3-a456-426614174000");
		assertThat(evp.keyType()).isEqualTo("EVP");
	}

	@Test
	void shouldDetectSamePixKeyRegardlessOfFormatting() {
		AsaasService phoneOwner = createService("+5511988887777", "secret");
		assertThat(phoneOwner.isSameAsAsaasPixKey("11988887777")).isTrue();
		assertThat(phoneOwner.isSameAsAsaasPixKey("(11) 98888-7777")).isTrue();
		assertThat(phoneOwner.isSameAsAsaasPixKey("11911112222")).isFalse();

		AsaasService emailOwner = createService("Dono@Familicia.com", "secret");
		assertThat(emailOwner.isSameAsAsaasPixKey("  dono@familicia.com ")).isTrue();
	}

	@Test
	void shouldValidateWebhookTokenInConstantTime() {
		AsaasService service = createService("owner@email.com", "meu-segredo-123");
		assertThat(service.isWebhookTokenValid("meu-segredo-123")).isTrue();
		assertThat(service.isWebhookTokenValid("errado")).isFalse();
		assertThat(service.isWebhookTokenValid("")).isFalse();
		assertThat(service.isWebhookTokenValid(null)).isFalse();
	}
}
