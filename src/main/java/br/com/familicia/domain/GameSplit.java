package br.com.familicia.domain;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "game_splits")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GameSplit {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "created_by_id", nullable = false)
	private Member createdBy;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "buyer_id")
	private Member buyer;

	@Column(name = "share_token", nullable = false, unique = true)
	private UUID shareToken;

	@Column(name = "steam_app_id")
	private Long steamAppId;

	@Column(name = "game_title", nullable = false, length = 200)
	private String gameTitle;

	@Column(name = "game_cover_url", length = 500)
	private String gameCoverUrl;

	@Column(name = "description", length = 500)
	private String description;

	@Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal totalAmount;

	@Column(name = "purchase_date")
	private LocalDate purchaseDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 30)
	@Builder.Default
	private SplitStatus status = SplitStatus.OPEN;

	@Column(name = "asaas_managed")
	@Builder.Default
	@Getter(AccessLevel.NONE)
	private Boolean asaasManaged = false;

	@Column(name = "pix_fee_total", precision = 12, scale = 2)
	private BigDecimal pixFeeTotal;

	@Column(name = "payout_amount", precision = 12, scale = 2)
	private BigDecimal payoutAmount;

	@Enumerated(EnumType.STRING)
	@Column(name = "payout_status", length = 20)
	@Builder.Default
	@Getter(AccessLevel.NONE)
	private PayoutStatus payoutStatus = PayoutStatus.NOT_APPLICABLE;

	@Column(name = "asaas_transfer_id", length = 100)
	private String asaasTransferId;

	@Column(name = "payout_completed_at")
	private Instant payoutCompletedAt;

	@Column(name = "payout_error_message", length = 500)
	private String payoutErrorMessage;

	@Column(name = "payment_deadline_minutes")
	@Builder.Default
	@Getter(AccessLevel.NONE)
	private Integer paymentDeadlineMinutes = 60;

	@Column(name = "closed_at")
	private Instant closedAt;

	@Column(name = "payment_deadline_at")
	private Instant paymentDeadlineAt;

	@Column(name = "expired_at")
	private Instant expiredAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@OneToMany(mappedBy = "gameSplit", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("createdAt ASC")
	@Builder.Default
	private List<SplitParticipant> participants = new ArrayList<>();

	@PrePersist
	void prePersist() {
		if (shareToken == null) {
			shareToken = UUID.randomUUID();
		}
		if (createdAt == null) {
			createdAt = Instant.now();
		}
		if (status == null) {
			status = SplitStatus.OPEN;
		}
		if (asaasManaged == null) {
			asaasManaged = false;
		}
		if (payoutStatus == null) {
			payoutStatus = PayoutStatus.NOT_APPLICABLE;
		}
		if (paymentDeadlineMinutes == null || paymentDeadlineMinutes < 5) {
			paymentDeadlineMinutes = 60;
		}
	}

	public boolean isAsaasManaged() {
		return Boolean.TRUE.equals(asaasManaged);
	}

	public PayoutStatus getPayoutStatus() {
		return payoutStatus != null ? payoutStatus : PayoutStatus.NOT_APPLICABLE;
	}

	public Integer getPaymentDeadlineMinutes() {
		return (paymentDeadlineMinutes != null && paymentDeadlineMinutes >= 5) ? paymentDeadlineMinutes : 60;
	}

	public void addParticipant(SplitParticipant participant) {
		participants.add(participant);
		participant.setGameSplit(this);
	}

	public void removeParticipant(SplitParticipant participant) {
		participants.remove(participant);
		participant.setGameSplit(null);
	}
}
