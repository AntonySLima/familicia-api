package br.com.familicia.util;

import br.com.familicia.domain.PixKeyType;
import br.com.familicia.exception.BusinessRuleException;
import lombok.experimental.UtilityClass;

import java.util.Locale;
import java.util.regex.Pattern;

@UtilityClass
public class PixKeyValidator {

	private static final Pattern CPF_FORMAT_PATTERN = Pattern.compile("^(\\d{11}|\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2})$");
	private static final Pattern PHONE_ALLOWED_CHARS_PATTERN = Pattern.compile("^[0-9+()\\s-]+$");
	private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
	private static final Pattern RANDOM_EVP_PATTERN = Pattern.compile(
			"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
	);

	/**
	 * Valida se o conteudo preenchido corresponde exatamente ao tipo de chave Pix selecionado
	 * e retorna a chave normalizada conforme o padrao EMVCo / Banco Central.
	 */
	public static String validateAndNormalize(PixKeyType type, String rawKey) {
		if (type == null) {
			throw new BusinessRuleException("Selecione o tipo da chave Pix (CPF, Celular, E-mail ou Chave Aleatoria)");
		}
		if (rawKey == null || rawKey.isBlank()) {
			throw new BusinessRuleException("A chave Pix nao pode ser vazia");
		}

		String trimmed = rawKey.trim();
		return switch (type) {
			case CPF -> validateAndNormalizeCpf(trimmed);
			case PHONE -> validateAndNormalizePhone(trimmed);
			case EMAIL -> validateAndNormalizeEmail(trimmed);
			case RANDOM -> validateAndNormalizeRandom(trimmed);
		};
	}

	public static PixKeyType detectType(String rawKey) {
		if (rawKey == null || rawKey.isBlank()) {
			return PixKeyType.EMAIL;
		}
		String trimmed = rawKey.trim();
		if (RANDOM_EVP_PATTERN.matcher(trimmed).matches()) {
			return PixKeyType.RANDOM;
		}
		if (EMAIL_PATTERN.matcher(trimmed).matches()) {
			return PixKeyType.EMAIL;
		}
		if (trimmed.startsWith("+55")) {
			return PixKeyType.PHONE;
		}
		String digits = trimmed.replaceAll("\\D", "");
		if (digits.length() == 11 && isValidCpfDigits(digits) && !trimmed.startsWith("(")) {
			return PixKeyType.CPF;
		}
		return PixKeyType.PHONE;
	}

	public static String maskPixKey(PixKeyType type, String normalizedKey) {
		if (normalizedKey == null || normalizedKey.isBlank()) {
			return null;
		}
		PixKeyType resolvedType = type != null ? type : detectType(normalizedKey);
		return switch (resolvedType) {
			case CPF -> {
				String digits = normalizedKey.replaceAll("\\D", "");
				if (digits.length() == 11) {
					yield "•••." + digits.substring(3, 6) + "." + digits.substring(6, 9) + "-••";
				}
				yield "•••.•••.•••-••";
			}
			case PHONE -> {
				String digits = normalizedKey.replaceAll("\\D", "");
				if (digits.length() >= 4) {
					yield "+55 (••) •••••-" + digits.substring(digits.length() - 4);
				}
				yield "+55 (••) •••••-••••";
			}
			case EMAIL -> {
				int atIndex = normalizedKey.indexOf('@');
				if (atIndex > 0) {
					String local = normalizedKey.substring(0, atIndex);
					String domain = normalizedKey.substring(atIndex);
					String visiblePrefix = local.substring(0, Math.min(2, local.length()));
					yield visiblePrefix + "••••" + domain;
				}
				yield "••••@••••";
			}
			case RANDOM -> {
				if (normalizedKey.length() >= 4) {
					yield "••••••••-••••-••••-••••-••••••••" + normalizedKey.substring(normalizedKey.length() - 4);
				}
				yield "••••••••-••••-••••-••••-••••••••••••";
			}
		};
	}

	private static String validateAndNormalizeCpf(String input) {
		if (!CPF_FORMAT_PATTERN.matcher(input).matches()) {
			throw new BusinessRuleException(
					"O conteudo informado nao e um CPF valido. Digite os 11 digitos do CPF (ex: 123.456.789-01)."
			);
		}
		String digits = input.replaceAll("\\D", "");
		if (!isValidCpfDigits(digits)) {
			throw new BusinessRuleException(
					"CPF invalido: os digitos verificadores nao conferem."
			);
		}
		return digits;
	}

	public static boolean isValidCpfDigits(String digits) {
		if (digits == null || !digits.matches("^\\d{11}$")) {
			return false;
		}
		// Rejeita CPFs com todos os digitos iguais (ex: 00000000000, 11111111111)
		boolean allSame = true;
		for (int i = 1; i < 11; i++) {
			if (digits.charAt(i) != digits.charAt(0)) {
				allSame = false;
				break;
			}
		}
		if (allSame) {
			return false;
		}

		int sum1 = 0;
		for (int i = 0; i < 9; i++) {
			sum1 += (digits.charAt(i) - '0') * (10 - i);
		}
		int check1 = (sum1 * 10) % 11;
		if (check1 == 10) {
			check1 = 0;
		}
		if (check1 != (digits.charAt(9) - '0')) {
			return false;
		}

		int sum2 = 0;
		for (int i = 0; i < 10; i++) {
			sum2 += (digits.charAt(i) - '0') * (11 - i);
		}
		int check2 = (sum2 * 10) % 11;
		if (check2 == 10) {
			check2 = 0;
		}
		return check2 == (digits.charAt(10) - '0');
	}

	private static String validateAndNormalizePhone(String input) {
		if (!PHONE_ALLOWED_CHARS_PATTERN.matcher(input).matches()) {
			throw new BusinessRuleException(
					"O conteudo informado nao e um celular valido. Informe DDD + numero de 9 digitos (ex: (11) 99999-9999)."
			);
		}
		String digits = input.replaceAll("\\D", "");
		if (digits.startsWith("55") && digits.length() == 13) {
			digits = digits.substring(2);
		}
		if (digits.length() != 11) {
			throw new BusinessRuleException(
					"Celular invalido para chave Pix: informe o DDD (2 digitos) + 9 digitos do celular (ex: (11) 99999-9999)."
			);
		}
		int ddd = Integer.parseInt(digits.substring(0, 2));
		if (ddd < 11 || ddd > 99 || digits.charAt(2) != '9') {
			throw new BusinessRuleException(
					"Celular invalido: o DDD deve ser valido (11 a 99) e o numero deve iniciar com o digito 9."
			);
		}
		return "+55" + digits;
	}

	private static String validateAndNormalizeEmail(String input) {
		String normalized = input.toLowerCase(Locale.ROOT);
		if (normalized.length() > 77 || !EMAIL_PATTERN.matcher(normalized).matches()) {
			throw new BusinessRuleException(
					"O conteudo informado nao e um e-mail valido para chave Pix (ex: seuemail@dominio.com)."
			);
		}
		return normalized;
	}

	private static String validateAndNormalizeRandom(String input) {
		String normalized = input.toLowerCase(Locale.ROOT);
		if (!RANDOM_EVP_PATTERN.matcher(normalized).matches()) {
			throw new BusinessRuleException(
					"Chave aleatoria (EVP) invalida. Deve conter 36 caracteres no formato UUID (ex: 123e4567-e89b-12d3-a456-426614174000)."
			);
		}
		return normalized;
	}
}
