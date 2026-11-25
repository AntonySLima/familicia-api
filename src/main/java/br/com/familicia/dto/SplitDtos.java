package br.com.familicia.dto;

import br.com.familicia.domain.CommentSentiment;
import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.PayoutStatus;
import br.com.familicia.domain.RefundStatus;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.domain.VoteType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@UtilityClass
public class SplitDtos {

	/**
	 * Criacao de sugestao de rateio (Etapa 1 - OPEN).
	 * Se participantMemberIds for nulo/vazio, o proprio membro que sugeriu ja entra automaticamente.
	 */
	public record CreateSplitRequest(
			Long steamAppId,

			@NotBlank(message = "O titulo do jogo e obrigatorio")
			@Size(max = 200)
			String gameTitle,

			@Size(max = 500)
			@Pattern(regexp = "^$|^https://[^\\s]+$", message = "A URL da capa deve comecar com https://")
			String gameCoverUrl,

			@NotNull(message = "O valor do jogo e obrigatorio")
			@DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
			BigDecimal totalAmount,

			List<UUID> participantMemberIds,

			@Size(max = 500, message = "A descricao deve ter no maximo 500 caracteres")
			String description,

			@Min(value = 5, message = "O prazo minimo de pagamento e de 5 minutos")
			@Max(value = 10080, message = "O prazo maximo de pagamento e de 7 dias (10080 minutos)")
			Integer paymentDeadlineMinutes
	) {
		public CreateSplitRequest(
				Long steamAppId,
				String gameTitle,
				String gameCoverUrl,
				BigDecimal totalAmount,
				List<UUID> participantMemberIds
		) {
			this(steamAppId, gameTitle, gameCoverUrl, totalAmount, participantMemberIds, null, null);
		}

		public CreateSplitRequest(
				Long steamAppId,
				String gameTitle,
				String gameCoverUrl,
				BigDecimal totalAmount,
				List<UUID> participantMemberIds,
				String description
		) {
			this(steamAppId, gameTitle, gameCoverUrl, totalAmount, participantMemberIds, description, null);
		}
	}

	/**
	 * Atualizacao de uma sugestao enquanto ainda esta OPEN.
	 */
	public record UpdateOpenSplitRequest(
			@Size(max = 200)
			String gameTitle,

			@Size(max = 500)
			@Pattern(regexp = "^$|^https://[^\\s]+$", message = "A URL da capa deve comecar com https://")
			String gameCoverUrl,

			@DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
			BigDecimal totalAmount,

			@Size(max = 500, message = "A descricao deve ter no maximo 500 caracteres")
			String description,

			@Min(value = 5, message = "O prazo minimo de pagamento e de 5 minutos")
			@Max(value = 10080, message = "O prazo maximo de pagamento e de 7 dias (10080 minutos)")
			Integer paymentDeadlineMinutes
	) {
		public UpdateOpenSplitRequest(
				String gameTitle,
				String gameCoverUrl,
				BigDecimal totalAmount,
				String description
		) {
			this(gameTitle, gameCoverUrl, totalAmount, description, null);
		}
	}

	/**
	 * Fechamento do rateio (Etapa 2 - OPEN -> AWAITING_PAYMENT).
	 * Define quem vai comprar/receber o Pix (buyerId) e o valor final exato, gerando os codigos Pix.
	 */
	public record CloseSplitRequest(
			UUID buyerId,

			@DecimalMin(value = "0.01", message = "O valor final deve ser maior que zero")
			BigDecimal finalTotalAmount,

			LocalDate purchaseDate,

			@Min(value = 5, message = "O prazo minimo de pagamento e de 5 minutos")
			@Max(value = 10080, message = "O prazo maximo de pagamento e de 7 dias (10080 minutos)")
			Integer paymentDeadlineMinutes
	) {
		public CloseSplitRequest(UUID buyerId, BigDecimal finalTotalAmount, LocalDate purchaseDate) {
			this(buyerId, finalTotalAmount, purchaseDate, null);
		}
	}

	/**
	 * Alteracao manual do status de pagamento de um participante (PAID <-> PENDING).
	 */
	public record UpdateParticipantStatusRequest(
			@NotNull(message = "O novo status e obrigatorio")
			ParticipantStatus status
	) {
	}

	public record PaymentConfigResponse(
			boolean asaasEnabled,
			BigDecimal pixInFee,
			BigDecimal pixOutFee,
			boolean autoPayoutEnabled
	) {
	}

	public record ParticipantResponse(
			UUID id,
			MemberDtos.MemberSummaryResponse member,
			BigDecimal amountOwed,
			BigDecimal pixFeeShare,
			String pixPayload,
			String txId,
			String asaasQrCodeId,
			ParticipantStatus status,
			Instant paidAt,
			RefundStatus refundStatus,
			Instant refundedAt,
			String refundErrorMessage
	) {
	}

	public record VoteSplitRequest(
			@NotNull(message = "O tipo de voto e obrigatorio")
			VoteType voteType,

			@Size(max = 500, message = "O comentario deve ter no maximo 500 caracteres")
			String comment
	) {
	}

	public record CreateCommentRequest(
			@NotBlank(message = "O comentario nao pode ficar vazio")
			@Size(max = 500, message = "O comentario deve ter no maximo 500 caracteres")
			String content,

			CommentSentiment sentiment
	) {
	}

	public record SplitVoteSummary(
			int approveCount,
			int rejectCount,
			int eligibleVotersCount,
			int rejectionsRequiredToCancel,
			VoteType myVote,
			int commentCount,
			List<MemberDtos.MemberSummaryResponse> approvers,
			List<MemberDtos.MemberSummaryResponse> rejectors
	) {
	}

	public record SplitCommentResponse(
			UUID id,
			UUID splitId,
			MemberDtos.MemberSummaryResponse member,
			CommentSentiment sentiment,
			String content,
			Instant createdAt
	) {
	}

	public record AddCommentResponse(
			SplitCommentResponse comment,
			SplitResponse split
	) {
	}

	public record SplitResponse(
			UUID id,
			UUID shareToken,
			Long steamAppId,
			String gameTitle,
			String gameCoverUrl,
			String description,
			BigDecimal totalAmount,
			BigDecimal totalPaid,
			BigDecimal totalPending,
			SplitStatus status,
			boolean asaasManaged,
			BigDecimal pixFeeTotal,
			BigDecimal payoutAmount,
			PayoutStatus payoutStatus,
			Instant payoutCompletedAt,
			String payoutErrorMessage,
			Integer paymentDeadlineMinutes,
			Instant closedAt,
			Instant paymentDeadlineAt,
			Instant expiredAt,
			LocalDate purchaseDate,
			Instant createdAt,
			MemberDtos.MemberSummaryResponse createdBy,
			MemberDtos.MemberSummaryResponse buyer,
			List<ParticipantResponse> participants,
			SplitVoteSummary voteSummary
	) {
	}

	public record PublicMemberSummaryResponse(
			UUID id,
			String personaName,
			String avatarUrl
	) {
	}

	public record PublicParticipantResponse(
			UUID id,
			PublicMemberSummaryResponse member,
			BigDecimal amountOwed,
			BigDecimal pixFeeShare,
			String pixPayload,
			String txId,
			ParticipantStatus status,
			Instant paidAt
	) {
	}

	public record PublicSplitResponse(
			UUID id,
			UUID shareToken,
			Long steamAppId,
			String gameTitle,
			String gameCoverUrl,
			String description,
			BigDecimal totalAmount,
			BigDecimal totalPaid,
			BigDecimal totalPending,
			SplitStatus status,
			boolean asaasManaged,
			BigDecimal pixFeeTotal,
			Instant paymentDeadlineAt,
			Instant expiredAt,
			LocalDate purchaseDate,
			Instant createdAt,
			PublicMemberSummaryResponse buyer,
			List<PublicParticipantResponse> participants
	) {
	}
}
