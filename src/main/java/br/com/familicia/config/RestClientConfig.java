package br.com.familicia.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class RestClientConfig {

	@Bean
	public RestClient restClient() {
		HttpClient httpClient = HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NORMAL)
				.connectTimeout(Duration.ofSeconds(10))
				.build();

		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.enableCompression(false);

		return RestClient.builder()
				.requestFactory(requestFactory)
				.defaultHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Familicia/1.0")
				.build();
	}
}
