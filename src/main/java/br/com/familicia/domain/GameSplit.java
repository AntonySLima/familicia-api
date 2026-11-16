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

	@Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
	private BigDecimal totalAmount;

	@Column(name = "purchase_date")
	private LocalDate purchaseDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 30)
	@Builder.Default
	private SplitStatus status = SplitStatus.OPEN;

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
