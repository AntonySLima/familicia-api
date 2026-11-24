package br.com.familicia.controller;

import br.com.familicia.domain.SplitStatus;
import br.com.familicia.dto.SplitDtos.AddCommentResponse;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateCommentRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.PaymentConfigResponse;
import br.com.familicia.dto.SplitDtos.SplitCommentResponse;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.dto.SplitDtos.UpdateOpenSplitRequest;
import br.com.familicia.dto.SplitDtos.UpdateParticipantStatusRequest;
import br.com.familicia.dto.SplitDtos.VoteSplitRequest;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.service.SplitService;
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
@RequestMapping("/api/splits")
@RequiredArgsConstructor
public class SplitController {

	private final SplitService splitService;

	@GetMapping("/payment-config")
	public ResponseEntity<PaymentConfigResponse> getPaymentConfig() {
		return ResponseEntity.ok(splitService.getPaymentConfig());
	}

	@GetMapping
	public ResponseEntity<List<SplitResponse>> listSplits(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@RequestParam(required = false) SplitStatus status,
			@RequestParam(required = false) UUID memberId
	) {
		return ResponseEntity.ok(splitService.listSplits(principal, status, memberId));
	}

	@PostMapping
	public ResponseEntity<SplitResponse> createSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@Valid @RequestBody CreateSplitRequest request
	) {
		SplitResponse created = splitService.createSuggestion(principal, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@GetMapping("/{id}")
	public ResponseEntity<SplitResponse> getSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.getSplitById(principal, id));
	}

	@PatchMapping("/{id}")
	public ResponseEntity<SplitResponse> updateOpenSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id,
			@Valid @RequestBody UpdateOpenSplitRequest request
	) {
		return ResponseEntity.ok(splitService.updateOpenSplit(principal, id, request));
	}

	@PostMapping("/{id}/join")
	public ResponseEntity<SplitResponse> joinSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.joinSplit(principal, id));
	}

	@DeleteMapping("/{id}/leave")
	public ResponseEntity<SplitResponse> leaveSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.leaveSplit(principal, id));
	}

	@PostMapping("/{id}/close")
	public ResponseEntity<SplitResponse> closeSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id,
			@Valid @RequestBody(required = false) CloseSplitRequest request
	) {
		return ResponseEntity.ok(splitService.closeSplit(principal, id, request));
	}

	@PatchMapping("/{splitId}/participants/{participantId}/status")
	public ResponseEntity<SplitResponse> updateParticipantStatus(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID splitId,
			@PathVariable UUID participantId,
			@Valid @RequestBody UpdateParticipantStatusRequest request
	) {
		return ResponseEntity.ok(
				splitService.updateParticipantPaymentStatus(principal, splitId, participantId, request)
		);
	}

	@PostMapping("/{splitId}/participants/{participantId}/sync-payment")
	public ResponseEntity<SplitResponse> syncParticipantPayment(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID splitId,
			@PathVariable UUID participantId
	) {
		return ResponseEntity.ok(splitService.syncParticipantPayment(principal, splitId, participantId));
	}

	@PostMapping("/{id}/retry-payout")
	public ResponseEntity<SplitResponse> retryPayout(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.retryConsolidatedPayout(principal, id));
	}

	@PostMapping("/{id}/check-expiration")
	public ResponseEntity<SplitResponse> checkExpiration(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.checkSplitExpiration(principal, id));
	}

	@PostMapping("/{splitId}/participants/{participantId}/retry-refund")
	public ResponseEntity<SplitResponse> retryRefund(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID splitId,
			@PathVariable UUID participantId
	) {
		return ResponseEntity.ok(splitService.retryParticipantRefund(principal, splitId, participantId));
	}

	@PutMapping("/{id}/vote")
	public ResponseEntity<SplitResponse> voteOnSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id,
			@Valid @RequestBody VoteSplitRequest request
	) {
		return ResponseEntity.ok(splitService.voteOnSplit(principal, id, request));
	}

	@DeleteMapping("/{id}/vote")
	public ResponseEntity<SplitResponse> removeVote(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.removeVote(principal, id));
	}

	@GetMapping("/{id}/comments")
	public ResponseEntity<List<SplitCommentResponse>> listComments(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		return ResponseEntity.ok(splitService.listComments(principal, id));
	}

	@PostMapping("/{id}/comments")
	public ResponseEntity<AddCommentResponse> addComment(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id,
			@Valid @RequestBody CreateCommentRequest request
	) {
		return ResponseEntity.status(HttpStatus.CREATED).body(splitService.addComment(principal, id, request));
	}

	@DeleteMapping("/{splitId}/comments/{commentId}")
	public ResponseEntity<Void> deleteComment(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID splitId,
			@PathVariable UUID commentId
	) {
		splitService.deleteComment(principal, splitId, commentId);
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> deleteSplit(
			@AuthenticationPrincipal AuthenticatedMember principal,
			@PathVariable UUID id
	) {
		splitService.deleteSplit(principal, id);
		return ResponseEntity.noContent().build();
	}
}
