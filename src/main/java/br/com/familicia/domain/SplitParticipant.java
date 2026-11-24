package br.com.familicia.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
		name = "split_participants",
		uniqueConstraints = @UniqueConstraint(
				name = "uk_split_participant_member",
				columnNames = {"game_split_id", "member_id"}
		)
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SplitParticipant {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "game_split_id", nullable = false)
	private GameSplit gameSplit;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(name = "amount_owed", nullable = false, precision = 12, scale = 2)
	private BigDecimal amountOwed;

	@Column(name = "pix_payload", columnDefinition = "TEXT")
	private String pixPayload;

	@Column(name = "tx_id", length = 25)
	private String txId;

	@Column(name = "asaas_qr_code_id", length = 100)
	private String asaasQrCodeId;

	@Column(name = "asaas_payment_id", length = 100)
	private String asaasPaymentId;

	@Column(name = "pix_fee_share", precision = 12, scale = 2)
	private BigDecimal pixFeeShare;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	@Builder.Default
	private ParticipantStatus status = ParticipantStatus.JOINED;

	@Column(name = "paid_at")
	private Instant paidAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "refund_status", length = 20)
	@Builder.Default
	@Getter(AccessLevel.NONE)
	private RefundStatus refundStatus = RefundStatus.NOT_APPLICABLE;

	@Column(name = "refunded_at")
	private Instant refundedAt;

	@Column(name = "refund_error_message", length = 500)
	private String refundErrorMessage;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void prePersist() {
		if (createdAt == null) {
			createdAt = Instant.now();
		}
		if (status == null) {
			status = ParticipantStatus.JOINED;
		}
		if (refundStatus == null) {
			refundStatus = RefundStatus.NOT_APPLICABLE;
		}
	}

	public RefundStatus getRefundStatus() {
		return refundStatus != null ? refundStatus : RefundStatus.NOT_APPLICABLE;
	}
}
