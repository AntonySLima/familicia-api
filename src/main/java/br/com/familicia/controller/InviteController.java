package br.com.familicia.controller;

import br.com.familicia.dto.InviteDtos.InviteResponse;
import br.com.familicia.dto.InviteDtos.PublicInviteInfoResponse;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.service.InviteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class InviteController {

	private final InviteService inviteService;

	@GetMapping("/invites")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<List<InviteResponse>> listInvites(
			@AuthenticationPrincipal AuthenticatedMember principal
	) {
		return ResponseEntity.ok(inviteService.listInvites(principal));
	}

	@PostMapping("/invites")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<InviteResponse> createInvite(
			@AuthenticationPrincipal AuthenticatedMember principal
	) {
		InviteResponse created = inviteService.createSingleUseInvite(principal);
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@DeleteMapping("/invites/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteInvite(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		inviteService.deleteInvite(principal, id);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/public/invites/{token}")
	public ResponseEntity<PublicInviteInfoResponse> getPublicInviteInfo(@PathVariable UUID token) {
		return ResponseEntity.ok(inviteService.getPublicInviteInfo(token));
	}
}
