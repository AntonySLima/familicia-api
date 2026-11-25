package br.com.familicia.security;

import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

	private final SecretKey signingKey;
	private final long expirationHours;

	public JwtService(
			@Value("${familicia.jwt.secret}") String secret,
			@Value("${familicia.jwt.expiration-hours:168}") long expirationHours
	) {
		this.signingKey = buildSecretKey(secret);
		this.expirationHours = expirationHours;
	}

	private SecretKey buildSecretKey(String secret) {
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("familicia.jwt.secret nao pode ser vazio");
		}
		String trimmed = secret.trim();
		byte[] keyBytes;
		try {
			byte[] decoded = Decoders.BASE64.decode(trimmed);
			keyBytes = decoded.length >= 32 ? decoded : trimmed.getBytes(StandardCharsets.UTF_8);
		} catch (DecodingException | IllegalArgumentException ex) {
			keyBytes = trimmed.getBytes(StandardCharsets.UTF_8);
		}
		if (keyBytes.length < 32) {
			throw new IllegalStateException(
					"familicia.jwt.secret deve possuir ao menos 32 bytes (256 bits) para HMAC-SHA256"
			);
		}
		return Keys.hmacShaKeyFor(keyBytes);
	}

	public String generateToken(Member member) {
		Instant now = Instant.now();
		Instant expiry = now.plus(expirationHours, ChronoUnit.HOURS);

		return Jwts.builder()
				.subject(member.getId().toString())
				.claim("steamId", member.getSteamId())
				.claim("personaName", member.getPersonaName())
				.claim("role", member.getRole().name())
				.issuedAt(Date.from(now))
				.expiration(Date.from(expiry))
				.signWith(signingKey)
				.compact();
	}

	public AuthenticatedMember parseToken(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(signingKey)
				.build()
				.parseSignedClaims(token)
				.getPayload();

		UUID memberId = UUID.fromString(claims.getSubject());
		String steamId = claims.get("steamId", String.class);
		String personaName = claims.get("personaName", String.class);
		String roleStr = claims.get("role", String.class);
		MemberRole role = roleStr != null ? MemberRole.valueOf(roleStr) : MemberRole.MEMBER;

		return new AuthenticatedMember(memberId, steamId, personaName, role);
	}
}
