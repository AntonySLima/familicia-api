package br.com.familicia.security;

import br.com.familicia.domain.MemberRole;

import java.util.UUID;

public record AuthenticatedMember(
		UUID id,
		String steamId,
		String personaName,
		MemberRole role
) {
	public boolean isAdmin() {
		return role == MemberRole.ADMIN;
	}
}
