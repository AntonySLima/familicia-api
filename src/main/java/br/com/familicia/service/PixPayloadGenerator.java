package br.com.familicia.service;

import br.com.familicia.util.Crc16Util;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.Locale;

@Service
public class PixPayloadGenerator {

	private static final String PAYLOAD_FORMAT_INDICATOR = "01";
	private static final String MERCHANT_ACCOUNT_GUI = "br.gov.bcb.pix";
	private static final String MERCHANT_CATEGORY_CODE = "0000";
	private static final String TRANSACTION_CURRENCY_BRL = "986";
	private static final String COUNTRY_CODE_BR = "BR";
	private static final String DEFAULT_TX_ID = "***";

	/**
	 * Gera o codigo Pix Copia e Cola (BR Code estatico EMVCo) com checksum CRC16-CCITT.
	 */
	public String generatePayload(
			String pixKey,
			String merchantName,
			String merchantCity,
			BigDecimal amount,
			String txId
	) {
		if (pixKey == null || pixKey.isBlank()) {
			throw new IllegalArgumentException("Chave Pix nao pode ser vazia");
		}
		if (merchantName == null || merchantName.isBlank()) {
			throw new IllegalArgumentException("Nome do recebedor Pix nao pode ser vazio");
		}
		if (merchantCity == null || merchantCity.isBlank()) {
			throw new IllegalArgumentException("Cidade do recebedor Pix nao pode ser vazia");
		}

		String sanitizedKey = pixKey.trim();
		String sanitizedName = sanitizeText(merchantName, 25);
		String sanitizedCity = sanitizeText(merchantCity, 15);
		String sanitizedTxId = sanitizeTxId(txId);

		StringBuilder sb = new StringBuilder();

		// 00 - Payload Format Indicator
		sb.append(formatTlv("00", PAYLOAD_FORMAT_INDICATOR));

		// 26 - Merchant Account Information (GUI + Chave Pix)
		String merchantAccountInfo = formatTlv("00", MERCHANT_ACCOUNT_GUI)
				+ formatTlv("01", sanitizedKey);
		sb.append(formatTlv("26", merchantAccountInfo));

		// 52 - Merchant Category Code
		sb.append(formatTlv("52", MERCHANT_CATEGORY_CODE));

		// 53 - Transaction Currency (986 = BRL)
		sb.append(formatTlv("53", TRANSACTION_CURRENCY_BRL));

		// 54 - Transaction Amount (opcional no BR Code, mas obrigatorio nas cotas do rateio)
		if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
			String formattedAmount = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
			sb.append(formatTlv("54", formattedAmount));
		}

		// 58 - Country Code
		sb.append(formatTlv("58", COUNTRY_CODE_BR));

		// 59 - Merchant Name (max 25 chars sem acentos)
		sb.append(formatTlv("59", sanitizedName));

		// 60 - Merchant City (max 15 chars sem acentos)
		sb.append(formatTlv("60", sanitizedCity));

		// 62 - Additional Data Field Template (subcampo 05 = Reference Label / TxID)
		String additionalData = formatTlv("05", sanitizedTxId);
		sb.append(formatTlv("62", additionalData));

		// 63 - CRC16 (ID "63" + tamanho "04" + 4 hex chars)
		sb.append("6304");
		String crc16 = Crc16Util.calculateCrc16(sb.toString());
		sb.append(crc16);

		return sb.toString();
	}

	private String formatTlv(String id, String value) {
		return String.format("%s%02d%s", id, value.length(), value);
	}

	public static String sanitizeText(String input, int maxLength) {
		if (input == null) {
			return "";
		}
		String normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
				.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
				.replaceAll("[^a-zA-Z0-9 ]", " ")
				.replaceAll("\\s+", " ")
				.trim()
				.toUpperCase(Locale.ROOT);

		if (normalized.isEmpty()) {
			normalized = "FAMILICIA";
		}
		return normalized.length() > maxLength
				? normalized.substring(0, maxLength).trim()
				: normalized;
	}

	public static String sanitizeTxId(String txId) {
		if (txId == null || txId.isBlank()) {
			return DEFAULT_TX_ID;
		}
		String alphanumeric = Normalizer.normalize(txId.trim(), Normalizer.Form.NFD)
				.replaceAll("[^a-zA-Z0-9]", "");
		if (alphanumeric.isEmpty()) {
			return DEFAULT_TX_ID;
		}
		return alphanumeric.length() > 25
				? alphanumeric.substring(0, 25)
				: alphanumeric;
	}
}
