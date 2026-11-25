package br.com.familicia.security;

import br.com.familicia.domain.Member;
import br.com.familicia.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	public static final String JWT_COOKIE_NAME = "familicia_token";

	private final JwtService jwtService;
	private final MemberRepository memberRepository;

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain
	) throws ServletException, IOException {
		String token = resolveToken(request);
		if (token == null || token.isBlank()) {
			filterChain.doFilter(request, response);
			return;
		}

		try {
			AuthenticatedMember parsed = jwtService.parseToken(token);
			if (SecurityContextHolder.getContext().getAuthentication() == null) {
				Member member = memberRepository.findById(parsed.id()).orElse(null);
				if (member != null && member.isActive()) {
					AuthenticatedMember principal = new AuthenticatedMember(
							member.getId(),
							member.getSteamId(),
							member.getPersonaName(),
							member.getRole()
					);
					var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + member.getRole().name()));
					var authentication = new UsernamePasswordAuthenticationToken(
							principal,
							null,
							authorities
					);
					authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
					SecurityContextHolder.getContext().setAuthentication(authentication);
				} else {
					SecurityContextHolder.clearContext();
				}
			}
		} catch (JwtException | IllegalArgumentException ignored) {
			SecurityContextHolder.clearContext();
			// Token invalido ou expirado: segue sem autenticar para que o Spring Security retorne 401
		}

		filterChain.doFilter(request, response);
	}

	private String resolveToken(HttpServletRequest request) {
		String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (authHeader != null && authHeader.startsWith("Bearer ")) {
			return authHeader.substring(7).trim();
		}
		Cookie[] cookies = request.getCookies();
		if (cookies != null) {
			for (Cookie cookie : cookies) {
				if (JWT_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
					return cookie.getValue().trim();
				}
			}
		}
		return null;
	}
}
