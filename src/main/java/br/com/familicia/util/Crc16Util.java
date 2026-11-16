package br.com.familicia.util;

import lombok.experimental.UtilityClass;

import java.nio.charset.StandardCharsets;

@UtilityClass
public class Crc16Util {

	private static final int POLYNOMIAL = 0x1021;
	private static final int INITIAL_VALUE = 0xFFFF;

	/**
	 * Calcula o checksum CRC16-CCITT (0xFFFF) exigido pelo padrao EMVCo / BR Code do Banco Central.
	 */
	public String calculateCrc16(String payload) {
		int crc = INITIAL_VALUE;
		byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);

		for (byte b : bytes) {
			crc ^= (b & 0xFF) << 8;
			for (int i = 0; i < 8; i++) {
				if ((crc & 0x8000) != 0) {
					crc = ((crc << 1) ^ POLYNOMIAL) & 0xFFFF;
				} else {
					crc = (crc << 1) & 0xFFFF;
				}
			}
		}

		return String.format("%04X", crc & 0xFFFF);
	}
}
