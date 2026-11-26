package br.com.familicia.config;

import br.com.familicia.security.JwtAuthenticationFilter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

	private static final Set<String> SAFE_HTTP_METHODS = Set.of("GET", "HEAD", "TRACE", "OPTIONS");

	private final JwtAuthenticationFilter jwtAuthenticationFilter;
	private final ObjectMapper objectMapper;

	@Value("${familicia.cors.allowed-origins:http://localhost:5173,http://localhost:3000}")
	private String allowedOrigins;

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.csrf(csrf -> csrf
						.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
						.csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
						.requireCsrfProtectionMatcher(csrfProtectionMatcher())
				)
				.cors(cors -> cors.configurationSource(corsConfigurationSource()))
				.headers(headers -> headers
						.contentTypeOptions(Customizer.withDefaults())
						.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
						.referrerPolicy(referrer -> referrer
								.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
						.contentSecurityPolicy(csp -> csp.policyDirectives(
								"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
										+ "img-src 'self' data: blob: https:; font-src 'self' data:; "
										+ "connect-src 'self'; frame-ancestors 'self'; object-src 'none'; base-uri 'self'"
						))
						.addHeaderWriter(new StaticHeadersWriter(
								"Permissions-Policy",
								"camera=(), microphone=(), geolocation=(), payment=()"
						))
				)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.exceptionHandling(ex -> ex
						.authenticationEntryPoint((request, response, authException) ->
								writeProblemDetail(response, HttpStatus.UNAUTHORIZED, "Nao autenticado", "Token JWT ausente ou invalido")
						)
						.accessDeniedHandler((request, response, accessDeniedException) ->
								writeProblemDetail(response, HttpStatus.FORBIDDEN, "Acesso negado", "Voce nao tem permissao para executar esta operacao")
						)
				)
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/api/auth/**", "/api/public/**", "/api/webhooks/**").permitAll()
						.requestMatchers(HttpMethod.GET,
								"/", "/index.html", "/favicon.ico", "/assets/**", "/error",
								"/login", "/resumo", "/orcamento", "/admin", "/familia",
								"/familia/*", "/cobranca/*", "/convite/*"
						).permitAll()
						.requestMatchers("/api/**").authenticated()
						.anyRequest().authenticated()
				)
				.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}

	private void writeProblemDetail(
			HttpServletResponse response,
			HttpStatus status,
			String title,
			String detail
	) throws IOException {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
		pd.setTitle(title);
		pd.setProperty("timestamp", Instant.now());
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter().write(objectMapper.writeValueAsString(pd));
	}

	private RequestMatcher csrfProtectionMatcher() {
		return request -> {
			if (SAFE_HTTP_METHODS.contains(request.getMethod())) {
				return false;
			}
			String path = request.getRequestURI();
			if (path != null && (path.startsWith("/api/webhooks/")
					|| path.startsWith("/api/auth/")
					|| path.startsWith("/api/public/"))) {
				return false;
			}
			boolean hasAuthCookie = hasJwtCookie(request);
			String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
			boolean hasBearerHeader = authHeader != null && authHeader.startsWith("Bearer ");
			// Exige CSRF quando houver cookie de autenticacao (mesmo que tambem exista header)
			// ou quando nao houver Bearer token explicito.
			return hasAuthCookie || !hasBearerHeader;
		};
	}

	private boolean hasJwtCookie(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return false;
		}
		for (Cookie cookie : cookies) {
			if (JwtAuthenticationFilter.JWT_COOKIE_NAME.equals(cookie.getName())
					&& cookie.getValue() != null
					&& !cookie.getValue().isBlank()) {
				return true;
			}
		}
		return false;
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		List<String> origins = Arrays.stream(allowedOrigins.split(","))
				.map(String::trim)
				.filter(s -> !s.isEmpty())
				.toList();
		config.setAllowedOrigins(origins);
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of(
				HttpHeaders.AUTHORIZATION,
				HttpHeaders.CONTENT_TYPE,
				HttpHeaders.ACCEPT,
				HttpHeaders.ORIGIN,
				"X-Requested-With",
				"X-XSRF-TOKEN"
		));
		config.setAllowCredentials(true);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	private static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
		private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
		private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

		@Override
		public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
			this.xor.handle(request, response, csrfToken);
			csrfToken.get();
		}

		@Override
		public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
			String headerValue = request.getHeader(csrfToken.getHeaderName());
			return (StringUtils.hasText(headerValue) ? this.plain : this.xor)
					.resolveCsrfTokenValue(request, csrfToken);
		}
	}
}
