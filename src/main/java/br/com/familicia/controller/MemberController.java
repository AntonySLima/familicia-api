package br.com.familicia.controller;

import br.com.familicia.dto.MemberDtos.AddMemberByProfileRequest;
import br.com.familicia.dto.MemberDtos.CreateMemberRequest;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.PixConfigRequest;
import br.com.familicia.dto.MemberDtos.SteamApiKeyRequest;
import br.com.familicia.dto.MemberDtos.UpdateFamilyAvatarRequest;
import br.com.familicia.dto.MemberDtos.UpdateFamilyNameRequest;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.service.MemberService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MemberController {

	private final MemberService memberService;

	@GetMapping("/me")
	public ResponseEntity<MemberResponse> getMe(@AuthenticationPrincipal AuthenticatedMember principal) {
		return ResponseEntity.ok(memberService.getMemberById(principal.id()));
	}

	@PutMapping("/me/pix-config")
	public ResponseEntity<MemberResponse> updateMyPixConfig(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody PixConfigRequest request
	) {
		return ResponseEntity.ok(memberService.updatePixConfig(principal.id(), request));
	}

	@PutMapping("/me/steam-api-key")
	public ResponseEntity<MemberResponse> updateMySteamApiKey(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody SteamApiKeyRequest request
	) {
		return ResponseEntity.ok(memberService.updateSteamApiKey(principal.id(), request));
	}

	@PutMapping("/family/name")
	public ResponseEntity<MemberResponse> updateFamilyName(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody UpdateFamilyNameRequest request
	) {
		return ResponseEntity.ok(memberService.updateFamilyName(principal, request.name()));
	}

	@PutMapping("/family/avatar")
	public ResponseEntity<MemberResponse> updateFamilyAvatar(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody UpdateFamilyAvatarRequest request
	) {
		return ResponseEntity.ok(memberService.updateFamilyAvatar(principal, request.avatarUrl()));
	}

	@GetMapping("/members")
	public ResponseEntity<List<MemberResponse>> listMembers(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@RequestParam(required = false) UUID familyId
	) {
		return ResponseEntity.ok(memberService.listAllMembers(principal, familyId));
	}

	@PostMapping("/members")
	public ResponseEntity<MemberResponse> addMember(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody CreateMemberRequest request
	) {
		MemberResponse created = memberService.addFamilyMember(principal, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@PostMapping("/members/by-profile")
	public ResponseEntity<MemberResponse> addMemberByProfile(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody AddMemberByProfileRequest request
	) {
		MemberResponse created = memberService.addFamilyMemberByProfile(principal, request.profileUrl());
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@PatchMapping("/members/{id}/toggle")
	public ResponseEntity<MemberResponse> toggleMember(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(memberService.toggleMemberActive(principal, id));
	}

	@DeleteMapping("/members/{id}")
	public ResponseEntity<Void> deleteMember(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		memberService.deleteFamilyMember(principal, id);
		return ResponseEntity.noContent().build();
	}
}
