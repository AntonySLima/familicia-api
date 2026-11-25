package br.com.familicia.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CryptoUtilTest {

	@Test
	void shouldRejectShortOrBlankSecrets() {
		assertThatThrownBy(() -> new CryptoUtil(null))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32 caracteres");

		assertThatThrownBy(() -> new CryptoUtil("   "))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32 caracteres");

		assertThatThrownBy(() -> new CryptoUtil("segredo-curto-demais"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32 caracteres");
	}

	@Test
	void shouldEncryptAndDecryptWithValidSecret() {
		CryptoUtil cryptoUtil = new CryptoUtil("segredo-criptografico-valido-com-32-chars");
		String encrypted = cryptoUtil.encrypt("minha-chave-pix-secreta");

		assertThat(encrypted).startsWith(CryptoUtil.ENC_V1_PREFIX);
		assertThat(cryptoUtil.decrypt(encrypted)).isEqualTo("minha-chave-pix-secreta");
	}
}
