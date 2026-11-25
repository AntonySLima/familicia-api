package br.com.familicia.util;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class CryptoUtil {

	public static final String ENC_V1_PREFIX = "enc:v1:";

	private static final String ALGORITHM = "AES/GCM/NoPadding";
	private static final String KDF_DOMAIN = "familicia-aes256-gcm-v1:";
	private static final int MIN_SECRET_LENGTH = 32;
	private static final int IV_LENGTH_BYTES = 12;
	private static final int TAG_LENGTH_BITS = 128;

	private final SecretKeySpec secretKey;
	private final SecureRandom secureRandom = new SecureRandom();

	public CryptoUtil(@Value("${familicia.crypto.secret}") String secret) {
		if (secret == null || secret.isBlank() || secret.trim().length() < MIN_SECRET_LENGTH) {
			throw new IllegalStateException("familicia.crypto.secret deve ter no minimo 32 caracteres (256 bits)");
		}
		try {
			MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
			byte[] keyBytes = sha256.digest((KDF_DOMAIN + secret.trim()).getBytes(StandardCharsets.UTF_8));
			this.secretKey = new SecretKeySpec(keyBytes, "AES");
		} catch (Exception ex) {
			throw new IllegalStateException("Falha ao inicializar chave de criptografia AES-256", ex);
		}
	}

	public String encrypt(String plainText) {
		if (plainText == null || plainText.isBlank()) {
			return null;
		}
		try {
			byte[] iv = new byte[IV_LENGTH_BYTES];
			secureRandom.nextBytes(iv);

			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
			byte[] cipherBytes = cipher.doFinal(plainText.trim().getBytes(StandardCharsets.UTF_8));

			ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherBytes.length);
			buffer.put(iv);
			buffer.put(cipherBytes);
			return ENC_V1_PREFIX + Base64.getEncoder().encodeToString(buffer.array());
		} catch (Exception ex) {
			throw new IllegalStateException("Erro ao criptografar dado sensivel", ex);
		}
	}

	public String decrypt(String encryptedValue) {
		if (encryptedValue == null || encryptedValue.isBlank()) {
			return null;
		}
		String payload = encryptedValue.startsWith(ENC_V1_PREFIX)
				? encryptedValue.substring(ENC_V1_PREFIX.length())
				: encryptedValue;
		try {
			byte[] decoded = Base64.getDecoder().decode(payload);
			if (decoded.length <= IV_LENGTH_BYTES) {
				throw new IllegalStateException("Payload criptografado invalido");
			}
			ByteBuffer buffer = ByteBuffer.wrap(decoded);

			byte[] iv = new byte[IV_LENGTH_BYTES];
			buffer.get(iv);

			byte[] cipherBytes = new byte[buffer.remaining()];
			buffer.get(cipherBytes);

			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
			byte[] plainBytes = cipher.doFinal(cipherBytes);
			return new String(plainBytes, StandardCharsets.UTF_8);
		} catch (Exception ex) {
			throw new IllegalStateException("Erro ao descriptografar dado sensivel", ex);
		}
	}

	public static String maskKey(String rawKey) {
		if (rawKey == null || rawKey.isBlank()) {
			return null;
		}
		String trimmed = rawKey.trim();
		if (trimmed.length() <= 4) {
			return "••••••••";
		}
		return "••••••••" + trimmed.substring(trimmed.length() - 4).toUpperCase();
	}
}
