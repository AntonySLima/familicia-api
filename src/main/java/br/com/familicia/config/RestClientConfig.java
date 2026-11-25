package br.com.familicia.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

	@Bean
	@Primary
	public RestClient restClient() {
		return buildRestClient(HttpClient.Redirect.NORMAL);
	}

	@Bean("noRedirectRestClient")
	public RestClient noRedirectRestClient() {
		return buildRestClient(HttpClient.Redirect.NEVER);
	}

	private RestClient buildRestClient(HttpClient.Redirect redirectPolicy) {
		HttpClient httpClient = HttpClient.newBuilder()
				.followRedirects(redirectPolicy)
				.connectTimeout(Duration.ofSeconds(10))
				.build();

		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(15));
		requestFactory.enableCompression(false);

		return RestClient.builder()
				.requestFactory(requestFactory)
				.defaultHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Familicia/1.0")
				.build();
	}
}
