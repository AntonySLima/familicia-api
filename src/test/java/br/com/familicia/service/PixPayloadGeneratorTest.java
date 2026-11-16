package br.com.familicia.service;

import br.com.familicia.util.Crc16Util;
import br.com.familicia.util.CryptoUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PixPayloadGeneratorTest {

	private final PixPayloadGenerator generator = new PixPayloadGenerator();

	@Test
	void shouldCalculateStandardCrc16Ccitt() {
		// Vetor classico "123456789" para CRC-16/CCITT-FALSE (poly=0x1021, init=0xFFFF) = 29B1
		String crc = Crc16Util.calculateCrc16("123456789");
		assertThat(crc).isEqualTo("29B1");
	}

	@Test
	void shouldGenerateValidEmvBrCodeWithSanitizedFieldsAndValidCrc() {
		String payload = generator.generatePayload(
				"joao.silva@email.com",
				"João da Silva Gonçalves",
				"São Paulo",
				new BigDecimal("33.33"),
				"FML001"
		);

		assertThat(payload)
				.startsWith("000201")
				.contains("0014br.gov.bcb.pix0120joao.silva@email.com")
				.contains("52040000")
				.contains("5303986")
				.contains("540533.33")
				.contains("5802BR")
				.contains("5923JOAO DA SILVA GONCALVES")
				.contains("6009SAO PAULO")
				.contains("62100506FML001")
				.contains("6304");

		String withoutCrcValue = payload.substring(0, payload.length() - 4);
		String expectedCrc = Crc16Util.calculateCrc16(withoutCrcValue);
		assertThat(payload).endsWith(expectedCrc);
	}

	@Test
	void shouldEncryptAndDecryptSteamApiKeyWithAesGcm() {
		CryptoUtil cryptoUtil = new CryptoUtil("test-secret-key-for-aes-256-gcm-encryption");
		String originalKey = "A1B2C3D4E5F60718293A4B5C6D7E8F9A";

		String cipher1 = cryptoUtil.encrypt(originalKey);
		String cipher2 = cryptoUtil.encrypt(originalKey);

		assertThat(cipher1).isNotBlank().isNotEqualTo(originalKey).isNotEqualTo(cipher2);
		assertThat(cryptoUtil.decrypt(cipher1)).isEqualTo(originalKey);
		assertThat(cryptoUtil.decrypt(cipher2)).isEqualTo(originalKey);
		assertThat(CryptoUtil.maskKey(originalKey)).isEqualTo("••••••••8F9A");
	}
}
