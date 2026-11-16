package br.com.familicia.dto;

import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.SplitStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
			String gameCoverUrl,

			@NotNull(message = "O valor do jogo e obrigatorio")
			@DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
			BigDecimal totalAmount,

			List<UUID> participantMemberIds
	) {
	}

	/**
	 * Atualizacao de uma sugestao enquanto ainda esta OPEN.
	 */
	public record UpdateOpenSplitRequest(
			@Size(max = 200)
			String gameTitle,

			@Size(max = 500)
			String gameCoverUrl,

			@DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
			BigDecimal totalAmount
	) {
	}

	/**
	 * Fechamento do rateio (Etapa 2 - OPEN -> AWAITING_PAYMENT).
	 * Define quem vai comprar/receber o Pix (buyerId) e o valor final exato, gerando os codigos Pix.
	 */
	public record CloseSplitRequest(
			UUID buyerId,

			@DecimalMin(value = "0.01", message = "O valor final deve ser maior que zero")
			BigDecimal finalTotalAmount,

			LocalDate purchaseDate
	) {
	}

	/**
	 * Alteracao manual do status de pagamento de um participante (PAID <-> PENDING).
	 */
	public record UpdateParticipantStatusRequest(
			@NotNull(message = "O novo status e obrigatorio")
			ParticipantStatus status
	) {
	}

	public record ParticipantResponse(
			UUID id,
			MemberDtos.MemberSummaryResponse member,
			BigDecimal amountOwed,
			String pixPayload,
			String txId,
			ParticipantStatus status,
			Instant paidAt
	) {
	}

	public record SplitResponse(
			UUID id,
			UUID shareToken,
			Long steamAppId,
			String gameTitle,
			String gameCoverUrl,
			BigDecimal totalAmount,
			BigDecimal totalPaid,
			BigDecimal totalPending,
			SplitStatus status,
			LocalDate purchaseDate,
			Instant createdAt,
			MemberDtos.MemberSummaryResponse createdBy,
			MemberDtos.MemberSummaryResponse buyer,
			List<ParticipantResponse> participants
	) {
	}
}
