package br.com.familicia.service;

import br.com.familicia.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class SteamOpenIdService {

	private static final String STEAM_OPENID_LOGIN_URL = "https://steamcommunity.com/openid/login";
	private static final String OPENID_NS = "http://specs.openid.net/auth/2.0";
	private static final String OPENID_IDENTIFIER_SELECT = "http://specs.openid.net/auth/2.0/identifier_select";
	private static final Pattern CLAIMED_ID_PATTERN = Pattern.compile("^https?://steamcommunity\\.com/openid/id/(\\d{17})$");

	private final RestClient restClient;

	@Value("${familicia.steam.realm:http://localhost:8080}")
	private String realm;

	@Value("${familicia.steam.callback-url:http://localhost:8080/api/auth/steam/callback}")
	private String callbackUrl;

	public URI buildAuthenticationUrl() {
		return buildAuthenticationUrl(null);
	}

	/**
	 * Monta a URL de redirecionamento para o login OpenID 2.0 da Steam,
	 * preservando opcionalmente um inviteToken de uso unico no return_to.
	 */
	public URI buildAuthenticationUrl(String inviteToken) {
		String returnTo = callbackUrl;
		if (inviteToken != null && !inviteToken.isBlank()) {
			returnTo = UriComponentsBuilder.fromUriString(callbackUrl)
					.queryParam("inviteToken", inviteToken.trim())
					.build()
					.toUriString();
		}

		return UriComponentsBuilder.fromUriString(STEAM_OPENID_LOGIN_URL)
				.queryParam("openid.ns", OPENID_NS)
				.queryParam("openid.mode", "checkid_setup")
				.queryParam("openid.return_to", returnTo)
				.queryParam("openid.realm", realm)
				.queryParam("openid.identity", OPENID_IDENTIFIER_SELECT)
				.queryParam("openid.claimed_id", OPENID_IDENTIFIER_SELECT)
				.build()
				.encode()
				.toUri();
	}

	/**
	 * Valida a resposta OpenID 2.0 junto ao servidor da Steam e extrai o SteamID64.
	 */
	public String verifyAndExtractSteamId(Map<String, String> queryParams) {
		String opEndpoint = queryParams.get("openid.op_endpoint");
		if (!STEAM_OPENID_LOGIN_URL.equals(opEndpoint)) {
			throw new BusinessRuleException("Parametro openid.op_endpoint invalido");
		}

		String returnTo = queryParams.get("openid.return_to");
		if (!isValidReturnTo(returnTo)) {
			throw new BusinessRuleException("Parametro openid.return_to invalido");
		}

		String claimedId = queryParams.get("openid.claimed_id");
		if (claimedId == null || claimedId.isBlank()) {
			throw new BusinessRuleException("Parametro openid.claimed_id ausente no retorno da Steam");
		}

		String identity = queryParams.get("openid.identity");
		if (!claimedId.equals(identity)) {
			throw new BusinessRuleException("Parametro openid.identity nao corresponde ao openid.claimed_id");
		}

		Matcher matcher = CLAIMED_ID_PATTERN.matcher(claimedId.trim());
		if (!matcher.matches()) {
			throw new BusinessRuleException("Formato de openid.claimed_id invalido: " + claimedId);
		}
		String steamId64 = matcher.group(1);

		MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
		for (Map.Entry<String, String> entry : queryParams.entrySet()) {
			if (entry.getKey().startsWith("openid.")) {
				formData.add(entry.getKey(), entry.getValue());
			}
		}
		formData.set("openid.mode", "check_authentication");

		String responseBody = restClient.post()
				.uri(STEAM_OPENID_LOGIN_URL)
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(formData)
				.retrieve()
				.body(String.class);

		if (responseBody == null || !responseBody.contains("is_valid:true")) {
			throw new BusinessRuleException("Assinatura OpenID 2.0 rejeitada pela Steam");
		}

		return steamId64;
	}

	private boolean isValidReturnTo(String returnTo) {
		if (returnTo == null || returnTo.isBlank()) {
			return false;
		}
		try {
			URI expected = URI.create(callbackUrl);
			URI actual = URI.create(returnTo.trim());
			return expected.getScheme() != null
					&& expected.getScheme().equalsIgnoreCase(actual.getScheme())
					&& expected.getHost() != null
					&& expected.getHost().equalsIgnoreCase(actual.getHost())
					&& expected.getPort() == actual.getPort()
					&& expected.getPath() != null
					&& expected.getPath().equals(actual.getPath());
		} catch (Exception ex) {
			return false;
		}
	}
}
