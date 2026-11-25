package br.com.familicia.service;

import br.com.familicia.domain.CommentSentiment;
import br.com.familicia.domain.GameSplit;
import br.com.familicia.domain.Member;
import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.PayoutStatus;
import br.com.familicia.domain.PixKeyType;
import br.com.familicia.domain.RefundStatus;
import br.com.familicia.domain.SplitComment;
import br.com.familicia.domain.SplitParticipant;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.domain.SplitVote;
import br.com.familicia.domain.SteamFamily;
import br.com.familicia.domain.VoteType;
import br.com.familicia.dto.MemberDtos.MemberSummaryResponse;
import br.com.familicia.dto.SplitDtos.AddCommentResponse;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateCommentRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.PaymentConfigResponse;
import br.com.familicia.dto.SplitDtos.PublicMemberSummaryResponse;
import br.com.familicia.dto.SplitDtos.PublicParticipantResponse;
import br.com.familicia.dto.SplitDtos.PublicSplitResponse;
import br.com.familicia.dto.SplitDtos.SplitCommentResponse;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.dto.SplitDtos.SplitVoteSummary;
import br.com.familicia.dto.SplitDtos.UpdateOpenSplitRequest;
import br.com.familicia.dto.SplitDtos.UpdateParticipantStatusRequest;
import br.com.familicia.dto.SplitDtos.VoteSplitRequest;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.exception.ResourceNotFoundException;
import br.com.familicia.mapper.MemberMapper;
import br.com.familicia.mapper.SplitMapper;
import br.com.familicia.repository.GameSplitRepository;
import br.com.familicia.repository.MemberRepository;
import br.com.familicia.repository.SplitCommentRepository;
import br.com.familicia.repository.SplitParticipantRepository;
import br.com.familicia.repository.SplitVoteRepository;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.util.PixKeyValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SplitService {

	private final GameSplitRepository gameSplitRepository;
	private final SplitParticipantRepository splitParticipantRepository;
	private final SplitVoteRepository splitVoteRepository;
	private final SplitCommentRepository splitCommentRepository;
	private final MemberRepository memberRepository;
	private final MemberService memberService;
	private final SteamApiService steamApiService;
	private final PixPayloadGenerator pixPayloadGenerator;
	private final AsaasService asaasService;
	private final SplitMapper splitMapper;
	private final MemberMapper memberMapper;

	public PaymentConfigResponse getPaymentConfig() {
		return new PaymentConfigResponse(
				asaasService.isEnabled(),
				asaasService.getPixInFee(),
				asaasService.getPixOutFee(),
				asaasService.isAutoPayoutEnabled()
		);
	}

	/**
	 * Lista todos os rateios/sugestoes da familia do usuario logado, com filtros opcionais por status e membro participante.
	 */
	@Transactional(readOnly = true)
	public List<SplitResponse> listSplits(AuthenticatedMember actor, SplitStatus status, UUID participantMemberId) {
		if (actor == null) {
			throw new ForbiddenOperationException("Autenticacao obrigatoria para listar rateios");
		}
		UUID actorId = actor.id();
		Member actorMember = memberService.findEntityById(actor.id());
		final UUID targetFamilyId = memberService.ensureFamilyForMember(actorMember).getId();
		final UUID currentActorId = actorId;

		List<GameSplit> splits = (status != null)
				? gameSplitRepository.findByStatusOrderByCreatedAtDesc(status)
				: gameSplitRepository.findAllByOrderByCreatedAtDesc();

		List<GameSplit> filteredSplits = splits.stream()
				.filter(split -> split.getCreatedBy().getFamily() != null
						&& split.getCreatedBy().getFamily().getId().equals(targetFamilyId))
				.filter(split -> participantMemberId == null || split.getParticipants().stream()
						.anyMatch(p -> p.getMember().getId().equals(participantMemberId)))
				.toList();

		if (filteredSplits.isEmpty()) {
			return List.of();
		}

		List<UUID> splitIds = filteredSplits.stream().map(GameSplit::getId).toList();
		Map<UUID, List<SplitVote>> votesBySplitId = splitVoteRepository.findByGameSplitIdIn(splitIds).stream()
				.collect(Collectors.groupingBy(v -> v.getGameSplit().getId()));

		Map<UUID, Long> commentCountsBySplitId = new HashMap<>();
		for (Object[] row : splitCommentRepository.countCommentsBySplitIds(splitIds)) {
			commentCountsBySplitId.put((UUID) row[0], ((Number) row[1]).longValue());
		}

		Map<UUID, Long> activeMembersByFamilyId = new HashMap<>();
		return filteredSplits.stream()
				.map(split -> {
					UUID familyId = memberService.ensureFamilyForMember(split.getCreatedBy()).getId();
					long activeCount = activeMembersByFamilyId.computeIfAbsent(
							familyId,
							memberRepository::countByFamilyIdAndActiveTrue
					);
					List<SplitVote> votes = votesBySplitId.getOrDefault(split.getId(), List.of());
					long commentCount = commentCountsBySplitId.getOrDefault(split.getId(), 0L);
					return toResponse(split, currentActorId, votes, commentCount, activeCount);
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public SplitResponse getSplitById(AuthenticatedMember actor, UUID splitId) {
		if (actor == null) {
			throw new ForbiddenOperationException("Autenticacao obrigatoria para visualizar rateio");
		}
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);
		return toResponse(split, actor.id());
	}

	@Transactional(readOnly = true)
	public PublicSplitResponse getPublicSplitByShareToken(UUID shareToken) {
		GameSplit split = gameSplitRepository.findWithDetailsByShareToken(shareToken)
				.orElseThrow(() -> new ResourceNotFoundException("Rateio nao encontrado para o link informado"));

		BigDecimal totalPaid = split.getParticipants().stream()
				.filter(p -> p.getStatus() == ParticipantStatus.PAID)
				.map(SplitParticipant::getAmountOwed)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal effectiveTotal = split.getTotalAmount()
				.add(split.getPixFeeTotal() != null ? split.getPixFeeTotal() : BigDecimal.ZERO);
		BigDecimal totalPending = effectiveTotal.subtract(totalPaid).max(BigDecimal.ZERO);
		String coverUrl = steamApiService.resolveGameCoverUrl(split.getSteamAppId(), split.getGameCoverUrl());

		PublicMemberSummaryResponse buyer = toPublicMemberSummary(split.getBuyer());
		List<PublicParticipantResponse> participants = split.getParticipants().stream()
				.map(p -> new PublicParticipantResponse(
						p.getId(),
						toPublicMemberSummary(p.getMember()),
						p.getAmountOwed(),
						p.getPixFeeShare(),
						p.getPixPayload(),
						p.getTxId(),
						p.getStatus(),
						p.getPaidAt()
				))
				.toList();

		return new PublicSplitResponse(
				split.getId(),
				split.getShareToken(),
				split.getSteamAppId(),
				split.getGameTitle(),
				coverUrl,
				split.getDescription(),
				split.getTotalAmount(),
				totalPaid,
				totalPending,
				split.getStatus(),
				split.isAsaasManaged(),
				split.getPixFeeTotal(),
				split.getPaymentDeadlineAt(),
				split.getExpiredAt(),
				split.getPurchaseDate(),
				split.getCreatedAt(),
				buyer,
				participants
		);
	}

	private PublicMemberSummaryResponse toPublicMemberSummary(Member member) {
		if (member == null) {
			return null;
		}
		return new PublicMemberSummaryResponse(
				member.getId(),
				member.getPersonaName(),
				member.getAvatarUrl()
		);
	}

	/**
	 * Etapa 1: Cria uma sugestao de jogo (status = OPEN).
	 * Qualquer membro ativo da familia pode sugerir.
	 */
	@Transactional
	public SplitResponse createSuggestion(AuthenticatedMember actor, CreateSplitRequest request) {
		Member creator = memberService.findEntityById(actor.id());
		var creatorFamily = memberService.ensureFamilyForMember(creator);
		boolean isAdminSimulatorPublish = actor.isAdmin()
				&& request.participantMemberIds() != null
				&& !request.participantMemberIds().isEmpty();
		if (!isAdminSimulatorPublish) {
			ensureMemberHasNoPendingPixPayments(creator.getId());
		}

		BigDecimal normalizedTotal = request.totalAmount().setScale(2, RoundingMode.HALF_UP);

		String resolvedCoverUrl = steamApiService.resolveGameCoverUrl(request.steamAppId(), request.gameCoverUrl());

		GameSplit split = GameSplit.builder()
				.createdBy(creator)
				.steamAppId(request.steamAppId())
				.gameTitle(request.gameTitle().trim())
				.gameCoverUrl(resolvedCoverUrl)
				.description(normalizeOptionalDescription(request.description()))
				.paymentDeadlineMinutes(normalizeDeadlineMinutes(request.paymentDeadlineMinutes(), 60))
				.totalAmount(normalizedTotal)
				.status(SplitStatus.OPEN)
				.build();

		Set<UUID> initialMemberIds = new LinkedHashSet<>();
		if (request.participantMemberIds() != null && !request.participantMemberIds().isEmpty()) {
			initialMemberIds.addAll(request.participantMemberIds());
		} else {
			initialMemberIds.add(creator.getId());
		}

		for (UUID memberId : initialMemberIds) {
			Member participantMember = memberService.findEntityById(memberId);
			if (participantMember.getFamily() == null
					|| !participantMember.getFamily().getId().equals(creatorFamily.getId())) {
				throw new ForbiddenOperationException("Todos os participantes devem pertencer a mesma Familia Steam");
			}
			if (!participantMember.isActive()) {
				throw new BusinessRuleException("O membro " + participantMember.getPersonaName() + " nao esta ativo");
			}
			SplitParticipant participant = SplitParticipant.builder()
					.member(participantMember)
					.amountOwed(BigDecimal.ZERO)
					.status(ParticipantStatus.JOINED)
					.build();
			split.addParticipant(participant);
		}

		recalculateEstimatedShares(split, null);
		GameSplit saved = gameSplitRepository.save(split);
		return toResponse(saved, actor.id());
	}

	/**
	 * Atualiza titulo, capa ou valor estimado enquanto a sugestao ainda esta OPEN.
	 */
	@Transactional
	public SplitResponse updateOpenSplit(AuthenticatedMember actor, UUID splitId, UpdateOpenSplitRequest request) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamilyAndActive(actor, split);
		ensureStatusIsOpen(split);
		if (!split.getCreatedBy().getId().equals(actor.id()) && !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas quem criou a sugestao ou o administrador pode edita-la");
		}

		if (request.gameTitle() != null && !request.gameTitle().isBlank()) {
			split.setGameTitle(request.gameTitle().trim());
		}
		if (request.gameCoverUrl() != null) {
			split.setGameCoverUrl(request.gameCoverUrl());
		}
		if (request.description() != null) {
			split.setDescription(normalizeOptionalDescription(request.description()));
		}
		if (request.paymentDeadlineMinutes() != null) {
			split.setPaymentDeadlineMinutes(normalizeDeadlineMinutes(request.paymentDeadlineMinutes(), 60));
		}
		if (request.totalAmount() != null) {
			split.setTotalAmount(request.totalAmount().setScale(2, RoundingMode.HALF_UP));
			recalculateEstimatedShares(split, null);
		}

		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	/**
	 * Etapa 1: Membro logado clica em "To dentro" (join) em uma sugestao OPEN.
	 * As cotas estimadas de todos os participantes sao recalculadas dinamicamente.
	 */
	@Transactional
	public SplitResponse joinSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		Member member = ensureSameFamilyAndActive(actor, split);
		ensureStatusIsOpen(split);

		boolean alreadyJoined = split.getParticipants().stream()
				.anyMatch(p -> p.getMember().getId().equals(actor.id()));
		if (alreadyJoined) {
			throw new BusinessRuleException("Voce ja esta participando deste rateio");
		}

		ensureMemberHasNoPendingPixPayments(member.getId());

		SplitParticipant newParticipant = SplitParticipant.builder()
				.member(member)
				.amountOwed(BigDecimal.ZERO)
				.status(ParticipantStatus.JOINED)
				.build();
		split.addParticipant(newParticipant);

		recalculateEstimatedShares(split, null);
		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	/**
	 * Etapa 1: Membro logado sai (leave) de uma sugestao OPEN.
	 * As cotas estimadas dos membros restantes sao recalculadas dinamicamente.
	 */
	@Transactional
	public SplitResponse leaveSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamilyAndActive(actor, split);
		ensureStatusIsOpen(split);

		SplitParticipant participant = split.getParticipants().stream()
				.filter(p -> p.getMember().getId().equals(actor.id()))
				.findFirst()
				.orElseThrow(() -> new BusinessRuleException("Voce nao esta participando desta sugestao de rateio"));

		if (split.getParticipants().size() <= 1) {
			throw new BusinessRuleException(
					"Nao e possivel deixar o rateio sem nenhum participante. Caso desistam do jogo, cancele/remova a sugestao."
			);
		}

		split.removeParticipant(participant);
		recalculateEstimatedShares(split, null);
		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	/**
	 * Etapa 2: Fecha o rateio (OPEN -> AWAITING_PAYMENT), define quem vai comprar/receber o Pix (buyer),
	 * calcula as cotas definitivas com arredondamento justo e gera os codigos Pix BR Code.
	 * Regra: Apenas quem sugeriu o jogo (createdBy) pode fechar a sugestao.
	 */
	@Transactional
	public SplitResponse closeSplit(AuthenticatedMember actor, UUID splitId, CloseSplitRequest request) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);

		if (!split.getCreatedBy().getId().equals(actor.id())) {
			throw new ForbiddenOperationException(
					"Apenas quem sugeriu o jogo (" + split.getCreatedBy().getPersonaName() + ") pode fechar a sugestao"
			);
		}

		if (split.getParticipants().isEmpty()) {
			throw new BusinessRuleException("Nao e possivel fechar um rateio sem participantes");
		}

		UUID targetBuyerId = (request != null && request.buyerId() != null)
				? request.buyerId()
				: actor.id();

		Member buyer = memberService.findEntityById(targetBuyerId);
		var splitFamily = memberService.ensureFamilyForMember(split.getCreatedBy());
		if (buyer.getFamily() == null || !buyer.getFamily().getId().equals(splitFamily.getId())) {
			throw new ForbiddenOperationException("O comprador selecionado deve pertencer a mesma Familia Steam");
		}
		if (!buyer.isActive()) {
			throw new BusinessRuleException("O comprador selecionado nao esta ativo na familia");
		}
		if (!buyer.hasPixConfigured()) {
			throw new BusinessRuleException(
					"O membro comprador (" + buyer.getPersonaName() + ") precisa configurar sua chave Pix antes de fechar o rateio"
			);
		}

		if (request != null && request.finalTotalAmount() != null) {
			split.setTotalAmount(request.finalTotalAmount().setScale(2, RoundingMode.HALF_UP));
		}

		LocalDate purchaseDate = (request != null && request.purchaseDate() != null)
				? request.purchaseDate()
				: LocalDate.now();

		split.setBuyer(buyer);
		split.setPurchaseDate(purchaseDate);

		int deadlineMinutes = (request != null && request.paymentDeadlineMinutes() != null)
				? normalizeDeadlineMinutes(request.paymentDeadlineMinutes(), 60)
				: normalizeDeadlineMinutes(split.getPaymentDeadlineMinutes(), 60);
		Instant now = Instant.now();
		Instant deadlineAt = now.plus(Duration.ofMinutes(deadlineMinutes));
		split.setPaymentDeadlineMinutes(deadlineMinutes);
		split.setClosedAt(now);
		split.setPaymentDeadlineAt(deadlineAt);
		split.setExpiredAt(null);

		// Calcula as cotas definitivas ajustando centavos na cota do comprador (ou do primeiro participante)
		recalculateEstimatedShares(split, buyer.getId());

		List<SplitParticipant> participants = split.getParticipants();
		long payersCount = participants.stream()
				.filter(p -> !p.getMember().getId().equals(buyer.getId()))
				.count();

		boolean useAsaas = asaasService.isEnabled() && payersCount > 0;
		String decryptedBuyerPixKey = memberService.resolveDecryptedPixKey(buyer);

		if (useAsaas) {
			boolean buyerIsAsaasOwner = asaasService.isSameAsAsaasPixKey(decryptedBuyerPixKey);
			BigDecimal pixInTotal = asaasService.getPixInFee().multiply(BigDecimal.valueOf(payersCount));
			BigDecimal pixOutTotal = buyerIsAsaasOwner ? BigDecimal.ZERO : asaasService.getPixOutFee();
			BigDecimal totalFees = pixInTotal.add(pixOutTotal).setScale(2, RoundingMode.HALF_UP);

			applyDilutedFees(participants, totalFees, buyer.getId());

			BigDecimal payersSum = BigDecimal.ZERO;
			for (SplitParticipant p : participants) {
				p.setRefundStatus(RefundStatus.NOT_APPLICABLE);
				p.setRefundedAt(null);
				p.setRefundErrorMessage(null);
				if (p.getMember().getId().equals(buyer.getId())) {
					p.setStatus(ParticipantStatus.PAID);
					p.setPaidAt(now);
					p.setTxId(null);
					p.setPixPayload(null);
					p.setAsaasQrCodeId(null);
					p.setAsaasPaymentId(null);
				} else {
					String desc = "Familicia - " + split.getGameTitle() + " (" + p.getMember().getPersonaName() + ")";
					AsaasService.AsaasQrCodeResult qrResult = asaasService.createStaticSingleUseQrCode(
							p.getAmountOwed(),
							desc,
							p.getId().toString(),
							deadlineAt
					);
					p.setTxId(null);
					p.setAsaasQrCodeId(qrResult.id());
					p.setAsaasPaymentId(null);
					p.setPixPayload(qrResult.payload());
					p.setStatus(ParticipantStatus.PENDING);
					p.setPaidAt(null);
					payersSum = payersSum.add(p.getAmountOwed());
				}
			}

			BigDecimal netPayout = payersSum.subtract(totalFees).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
			split.setAsaasManaged(true);
			split.setPixFeeTotal(totalFees);
			split.setPayoutAmount(buyerIsAsaasOwner ? BigDecimal.ZERO : netPayout);
			split.setPayoutStatus(buyerIsAsaasOwner ? PayoutStatus.NOT_APPLICABLE : PayoutStatus.PENDING);
			split.setAsaasTransferId(null);
			split.setPayoutCompletedAt(null);
			split.setPayoutErrorMessage(null);
		} else {
			split.setAsaasManaged(false);
			split.setPixFeeTotal(BigDecimal.ZERO);
			split.setPayoutAmount(BigDecimal.ZERO);
			split.setPayoutStatus(PayoutStatus.NOT_APPLICABLE);
			split.setAsaasTransferId(null);
			split.setPayoutCompletedAt(null);
			split.setPayoutErrorMessage(null);

			for (int i = 0; i < participants.size(); i++) {
				SplitParticipant p = participants.get(i);
				p.setPixFeeShare(BigDecimal.ZERO);
				p.setAsaasQrCodeId(null);
				p.setAsaasPaymentId(null);
				if (p.getMember().getId().equals(buyer.getId())) {
					p.setStatus(ParticipantStatus.PAID);
					p.setPaidAt(now);
					p.setTxId(null);
					p.setPixPayload(null);
				} else {
					String txId = buildTxId(split.getId(), i + 1);
					String merchantName = (buyer.getPixMerchantName() != null && !buyer.getPixMerchantName().isBlank())
							? buyer.getPixMerchantName()
							: buyer.getPersonaName();
					String merchantCity = (buyer.getPixMerchantCity() != null && !buyer.getPixMerchantCity().isBlank())
							? buyer.getPixMerchantCity()
							: "SAO PAULO";
					String pixPayload = pixPayloadGenerator.generatePayload(
							decryptedBuyerPixKey,
							merchantName,
							merchantCity,
							p.getAmountOwed(),
							txId
					);
					p.setTxId(txId);
					p.setPixPayload(pixPayload);
					p.setStatus(ParticipantStatus.PENDING);
					p.setPaidAt(null);
				}
			}
		}

		boolean allPaid = participants.stream().allMatch(p -> p.getStatus() == ParticipantStatus.PAID);
		split.setStatus(allPaid ? SplitStatus.COMPLETED : SplitStatus.AWAITING_PAYMENT);

		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	/**
	 * Alterna manualmente o status de pagamento de um participante (PAID <-> PENDING).
	 * Regra: Permitido APENAS para a pessoa que sugeriu o jogo (createdBy).
	 */
	@Transactional
	public SplitResponse updateParticipantPaymentStatus(
			AuthenticatedMember actor,
			UUID splitId,
			UUID participantId,
			UpdateParticipantStatusRequest request
	) {
		GameSplit split = findSplitWithDetails(splitId);
		if (split.getStatus() != SplitStatus.AWAITING_PAYMENT && split.getStatus() != SplitStatus.COMPLETED) {
			throw new BusinessRuleException("So e possivel alterar status de pagamento de rateios ja fechados");
		}

		boolean isCreator = split.getCreatedBy().getId().equals(actor.id());
		if (!isCreator) {
			throw new ForbiddenOperationException(
					"Apenas quem sugeriu o jogo (" + split.getCreatedBy().getPersonaName() + ") pode dar baixa nos pagamentos"
			);
		}

		if (request.status() != ParticipantStatus.PAID && request.status() != ParticipantStatus.PENDING) {
			throw new BusinessRuleException("O status de pagamento deve ser PAID ou PENDING");
		}

		SplitParticipant participant = split.getParticipants().stream()
				.filter(p -> p.getId().equals(participantId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Participante nao encontrado neste rateio"));

		participant.setStatus(request.status());
		participant.setPaidAt(request.status() == ParticipantStatus.PAID ? Instant.now() : null);
		splitParticipantRepository.save(participant);

		boolean allPaid = split.getParticipants().stream()
				.allMatch(p -> p.getStatus() == ParticipantStatus.PAID);
		split.setStatus(allPaid ? SplitStatus.COMPLETED : SplitStatus.AWAITING_PAYMENT);

		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	@Transactional
	public void handleAsaasPaymentReceived(
			String asaasPaymentId,
			String asaasQrCodeId,
			String externalReference,
			BigDecimal paidValue,
			String status
	) {
		if (status == null || (!"RECEIVED".equalsIgnoreCase(status) && !"CONFIRMED".equalsIgnoreCase(status))) {
			return;
		}

		SplitParticipant participant = null;
		if (asaasQrCodeId != null && !asaasQrCodeId.isBlank()) {
			participant = splitParticipantRepository.findByAsaasQrCodeId(asaasQrCodeId.trim()).orElse(null);
		}
		if (participant == null && externalReference != null && !externalReference.isBlank()) {
			try {
				UUID participantId = UUID.fromString(externalReference.trim());
				participant = splitParticipantRepository.findById(participantId).orElse(null);
			} catch (IllegalArgumentException ignored) {
				// externalReference nao e UUID do participante
			}
		}

		if (participant == null) {
			log.warn("Webhook Asaas: participante nao encontrado para qrCodeId={} ref={}", asaasQrCodeId, externalReference);
			return;
		}

		if (paidValue != null && paidValue.compareTo(participant.getAmountOwed()) < 0) {
			log.warn("Webhook Asaas: valor pago ({}) menor que a cota ({}) para participante {}",
					paidValue, participant.getAmountOwed(), participant.getId());
			return;
		}

		UUID splitId = participant.getGameSplit().getId();
		gameSplitRepository.findForUpdateById(splitId)
				.orElseThrow(() -> new ResourceNotFoundException("Rateio nao encontrado com id: " + splitId));
		GameSplit split = findSplitWithDetails(splitId);
		UUID targetParticipantId = participant.getId();
		SplitParticipant managedParticipant = split.getParticipants().stream()
				.filter(p -> p.getId().equals(targetParticipantId))
				.findFirst()
				.orElse(participant);

		if (split.getStatus() == SplitStatus.CANCELLED && split.getExpiredAt() != null) {
			if (asaasPaymentId != null && !asaasPaymentId.isBlank()) {
				managedParticipant.setAsaasPaymentId(asaasPaymentId.trim());
			}
			refundParticipantPayment(
					split,
					managedParticipant,
					asaasPaymentId,
					"Rateio expirado - estorno automatico de pagamento tardio"
			);
			gameSplitRepository.save(split);
			return;
		}

		markParticipantPaidAndTriggerPayoutIfReady(split, managedParticipant, asaasPaymentId);
	}

	@Transactional
	public SplitResponse syncParticipantPayment(AuthenticatedMember actor, UUID splitId, UUID participantId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);

		SplitParticipant participant = split.getParticipants().stream()
				.filter(p -> p.getId().equals(participantId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Participante nao encontrado neste rateio"));

		if (participant.getStatus() == ParticipantStatus.PAID
				|| !split.isAsaasManaged()
				|| participant.getAsaasQrCodeId() == null
				|| participant.getAsaasQrCodeId().isBlank()) {
			return toResponse(split, actor.id());
		}

		asaasService.findReceivedPaymentByQrCodeId(participant.getAsaasQrCodeId())
				.ifPresent(payment -> {
					if (payment.value() == null || payment.value().compareTo(participant.getAmountOwed()) >= 0) {
						markParticipantPaidAndTriggerPayoutIfReady(split, participant, payment.id());
					}
				});

		return toResponse(split, actor.id());
	}

	@Transactional
	public SplitResponse retryConsolidatedPayout(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);

		boolean isCreator = split.getCreatedBy().getId().equals(actor.id());
		boolean isBuyer = split.getBuyer() != null && split.getBuyer().getId().equals(actor.id());
		if (!actor.isAdmin() && !isCreator && !isBuyer) {
			throw new ForbiddenOperationException(
					"Apenas o administrador, quem criou ou o comprador pode reenviar o repasse"
			);
		}

		if (!split.isAsaasManaged() || split.getStatus() != SplitStatus.COMPLETED) {
			throw new BusinessRuleException("O repasse so pode ser reenviado para rateios Asaas ja concluidos");
		}
		if (split.getPayoutStatus() == PayoutStatus.COMPLETED || split.getPayoutStatus() == PayoutStatus.NOT_APPLICABLE) {
			return toResponse(split, actor.id());
		}

		executeConsolidatedPayout(split);
		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	@Transactional
	public int processExpiredSplits() {
		List<GameSplit> overdueSplits = gameSplitRepository.findByStatusAndPaymentDeadlineAtLessThanEqual(
				SplitStatus.AWAITING_PAYMENT,
				Instant.now()
		);
		int count = 0;
		for (GameSplit split : overdueSplits) {
			if (expireSplitIfOverdue(split)) {
				count++;
			}
		}
		return count;
	}

	@Transactional
	public SplitResponse checkSplitExpiration(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);
		expireSplitIfOverdue(split);
		return toResponse(split, actor.id());
	}

	@Transactional
	public SplitResponse retryParticipantRefund(AuthenticatedMember actor, UUID splitId, UUID participantId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);

		boolean isCreator = split.getCreatedBy().getId().equals(actor.id());
		boolean isBuyer = split.getBuyer() != null && split.getBuyer().getId().equals(actor.id());
		if (!actor.isAdmin() && !isCreator && !isBuyer) {
			throw new ForbiddenOperationException(
					"Apenas o administrador, quem criou ou o comprador pode reenviar o estorno"
			);
		}

		SplitParticipant participant = split.getParticipants().stream()
				.filter(p -> p.getId().equals(participantId))
				.findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("Participante nao encontrado neste rateio"));

		if (!split.isAsaasManaged()) {
			throw new BusinessRuleException("Estorno automatico disponivel apenas para rateios gerenciados pelo Asaas");
		}
		if (participant.getRefundStatus() == RefundStatus.COMPLETED) {
			return toResponse(split, actor.id());
		}

		String paymentId = resolveAsaasPaymentId(participant);
		refundParticipantPayment(split, participant, paymentId, "Retentativa de estorno de rateio expirado");
		return toResponse(gameSplitRepository.save(split), actor.id());
	}

	private boolean expireSplitIfOverdue(GameSplit split) {
		if (split.getStatus() != SplitStatus.AWAITING_PAYMENT
				|| split.getPaymentDeadlineAt() == null
				|| split.getPaymentDeadlineAt().isAfter(Instant.now())) {
			return false;
		}

		UUID buyerId = split.getBuyer() != null ? split.getBuyer().getId() : null;

		if (split.isAsaasManaged()) {
			// Checagem final antes de expirar, caso algum webhook tenha atrasado
			for (SplitParticipant p : split.getParticipants()) {
				if (p.getStatus() != ParticipantStatus.PAID
						&& p.getAsaasQrCodeId() != null
						&& !p.getAsaasQrCodeId().isBlank()) {
					asaasService.findReceivedPaymentByQrCodeId(p.getAsaasQrCodeId())
							.ifPresent(payment -> {
								if (payment.value() == null || payment.value().compareTo(p.getAmountOwed()) >= 0) {
									p.setStatus(ParticipantStatus.PAID);
									p.setPaidAt(Instant.now());
									if (payment.id() != null && !payment.id().isBlank()) {
										p.setAsaasPaymentId(payment.id().trim());
									}
									splitParticipantRepository.save(p);
								}
							});
				}
			}

			boolean allPaidNow = split.getParticipants().stream()
					.allMatch(p -> p.getStatus() == ParticipantStatus.PAID);
			if (allPaidNow) {
				split.setStatus(SplitStatus.COMPLETED);
				if (split.getPayoutStatus() == PayoutStatus.PENDING && asaasService.isAutoPayoutEnabled()) {
					executeConsolidatedPayout(split);
				}
				gameSplitRepository.save(split);
				return false;
			}

			for (SplitParticipant p : split.getParticipants()) {
				boolean isBuyer = buyerId != null && p.getMember().getId().equals(buyerId);
				if (isBuyer) {
					continue;
				}
				if (p.getStatus() != ParticipantStatus.PAID) {
					if (p.getAsaasQrCodeId() != null && !p.getAsaasQrCodeId().isBlank()) {
						asaasService.deleteStaticQrCode(p.getAsaasQrCodeId());
					}
				} else if (p.getRefundStatus() != RefundStatus.COMPLETED) {
					String paymentId = resolveAsaasPaymentId(p);
					refundParticipantPayment(
							split,
							p,
							paymentId,
							"Prazo do rateio expirado - estorno automatico"
					);
				}
			}
		}

		split.setStatus(SplitStatus.CANCELLED);
		split.setExpiredAt(Instant.now());
		split.setPayoutStatus(PayoutStatus.NOT_APPLICABLE);
		gameSplitRepository.save(split);
		return true;
	}

	private String resolveAsaasPaymentId(SplitParticipant participant) {
		if (participant.getAsaasPaymentId() != null && !participant.getAsaasPaymentId().isBlank()) {
			return participant.getAsaasPaymentId().trim();
		}
		if (participant.getAsaasQrCodeId() != null && !participant.getAsaasQrCodeId().isBlank()) {
			return asaasService.findReceivedPaymentByQrCodeId(participant.getAsaasQrCodeId())
					.map(AsaasService.AsaasPaymentResult::id)
					.orElse(null);
		}
		return null;
	}

	private void refundParticipantPayment(
			GameSplit split,
			SplitParticipant participant,
			String paymentId,
			String reason
	) {
		if (participant.getRefundStatus() == RefundStatus.COMPLETED) {
			return;
		}
		try {
			if (paymentId == null || paymentId.isBlank()) {
				throw new BusinessRuleException("ID do pagamento no Asaas nao encontrado para estorno");
			}
			participant.setAsaasPaymentId(paymentId.trim());
			asaasService.refundPayment(paymentId.trim(), participant.getAmountOwed(), reason);
			participant.setRefundStatus(RefundStatus.COMPLETED);
			participant.setRefundedAt(Instant.now());
			participant.setRefundErrorMessage(null);
		} catch (Exception ex) {
			log.error("Falha ao estornar cota {} do rateio {}: {}", participant.getId(), split.getId(), ex.getMessage());
			participant.setRefundStatus(RefundStatus.FAILED);
			String msg = (ex instanceof BusinessRuleException && ex.getMessage() != null)
					? ex.getMessage()
					: "Erro ao processar estorno no gateway de pagamento";
			participant.setRefundErrorMessage(msg.length() > 500 ? msg.substring(0, 500) : msg);
		}
		splitParticipantRepository.save(participant);
	}

	private int normalizeDeadlineMinutes(Integer requested, int fallback) {
		int value = requested != null ? requested : fallback;
		if (value < 5) {
			return 5;
		}
		return Math.min(value, 10080);
	}

	private void markParticipantPaidAndTriggerPayoutIfReady(
			GameSplit split,
			SplitParticipant participant,
			String asaasPaymentId
	) {
		if (participant.getStatus() != ParticipantStatus.PAID) {
			participant.setStatus(ParticipantStatus.PAID);
			participant.setPaidAt(Instant.now());
			if (asaasPaymentId != null && !asaasPaymentId.isBlank()) {
				participant.setAsaasPaymentId(asaasPaymentId.trim());
			}
			splitParticipantRepository.save(participant);
		}

		boolean allPaid = split.getParticipants().stream()
				.allMatch(p -> p.getStatus() == ParticipantStatus.PAID);
		if (allPaid) {
			split.setStatus(SplitStatus.COMPLETED);
			if (split.isAsaasManaged()
					&& split.getPayoutStatus() == PayoutStatus.PENDING
					&& asaasService.isAutoPayoutEnabled()) {
				executeConsolidatedPayout(split);
			}
		} else {
			split.setStatus(SplitStatus.AWAITING_PAYMENT);
		}

		gameSplitRepository.save(split);
	}

	private void executeConsolidatedPayout(GameSplit split) {
		if (split.getAsaasTransferId() != null
				|| split.getPayoutAmount() == null
				|| split.getPayoutAmount().compareTo(BigDecimal.ZERO) <= 0
				|| split.getBuyer() == null) {
			split.setPayoutStatus(PayoutStatus.NOT_APPLICABLE);
			return;
		}

		try {
			Member buyer = split.getBuyer();
			String decryptedKey = memberService.resolveDecryptedPixKey(buyer);
			PixKeyType keyType = buyer.getPixKeyType() != null
					? buyer.getPixKeyType()
					: PixKeyValidator.detectType(decryptedKey);

			AsaasService.AsaasTransferResult transfer = asaasService.createPixTransfer(
					split.getPayoutAmount(),
					keyType,
					decryptedKey,
					"Familicia - Repasse " + split.getGameTitle()
			);
			split.setAsaasTransferId(transfer.id());
			split.setPayoutStatus(PayoutStatus.COMPLETED);
			split.setPayoutCompletedAt(Instant.now());
			split.setPayoutErrorMessage(null);
		} catch (Exception ex) {
			log.error("Falha ao executar repasse consolidado do rateio {}: {}", split.getId(), ex.getMessage());
			split.setPayoutStatus(PayoutStatus.FAILED);
			String msg = (ex instanceof BusinessRuleException && ex.getMessage() != null)
					? ex.getMessage()
					: "Erro ao processar repasse Pix no gateway de pagamento";
			split.setPayoutErrorMessage(msg.length() > 500 ? msg.substring(0, 500) : msg);
		}
	}

	private void applyDilutedFees(List<SplitParticipant> participants, BigDecimal totalFees, UUID buyerId) {
		if (participants.isEmpty() || totalFees == null || totalFees.compareTo(BigDecimal.ZERO) <= 0) {
			for (SplitParticipant p : participants) {
				p.setPixFeeShare(BigDecimal.ZERO);
			}
			return;
		}

		int count = participants.size();
		BigDecimal baseFee = totalFees.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
		BigDecimal remainder = totalFees.subtract(baseFee.multiply(BigDecimal.valueOf(count)));

		int adjustmentIndex = 0;
		if (buyerId != null) {
			for (int i = 0; i < participants.size(); i++) {
				if (participants.get(i).getMember().getId().equals(buyerId)) {
					adjustmentIndex = i;
					break;
				}
			}
		}

		for (int i = 0; i < participants.size(); i++) {
			BigDecimal feeShare = (i == adjustmentIndex) ? baseFee.add(remainder) : baseFee;
			SplitParticipant p = participants.get(i);
			p.setPixFeeShare(feeShare);
			p.setAmountOwed(p.getAmountOwed().add(feeShare));
		}
	}

	@Transactional
	public SplitResponse voteOnSplit(AuthenticatedMember actor, UUID splitId, VoteSplitRequest request) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);
		Member voter = ensureSameFamilyAndActive(actor, split);

		if (split.getCreatedBy().getId().equals(voter.getId())) {
			throw new BusinessRuleException("Quem sugeriu o jogo pode comentar, mas nao pode votar na propria sugestao");
		}

		if (request.comment() != null && !request.comment().isBlank()) {
			SplitComment comment = SplitComment.builder()
					.gameSplit(split)
					.member(voter)
					.sentiment(request.voteType() == VoteType.APPROVE ? CommentSentiment.APPROVE : CommentSentiment.REJECT)
					.content(request.comment().trim())
					.build();
			splitCommentRepository.save(comment);
		}

		upsertVoteAndCheckQuorum(split, voter, request.voteType());
		return toResponse(split, actor.id());
	}

	@Transactional
	public SplitResponse removeVote(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);
		Member voter = ensureSameFamilyAndActive(actor, split);

		splitVoteRepository.findByGameSplitIdAndMemberId(splitId, voter.getId())
				.ifPresent(existing -> {
					splitVoteRepository.delete(existing);
					splitVoteRepository.flush();
				});

		return toResponse(split, actor.id());
	}

	@Transactional(readOnly = true)
	public List<SplitCommentResponse> listComments(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamily(actor, split);

		return splitCommentRepository.findByGameSplitIdOrderByCreatedAtAsc(splitId).stream()
				.map(splitMapper::toCommentResponse)
				.toList();
	}

	@Transactional
	public AddCommentResponse addComment(AuthenticatedMember actor, UUID splitId, CreateCommentRequest request) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);
		Member author = ensureSameFamilyAndActive(actor, split);

		CommentSentiment sentiment = request.sentiment() != null ? request.sentiment() : CommentSentiment.NEUTRAL;
		if ((sentiment == CommentSentiment.APPROVE || sentiment == CommentSentiment.REJECT)
				&& split.getCreatedBy().getId().equals(author.getId())) {
			throw new BusinessRuleException("Quem sugeriu o jogo pode comentar, mas nao pode votar na propria sugestao");
		}

		SplitComment comment = SplitComment.builder()
				.gameSplit(split)
				.member(author)
				.sentiment(sentiment)
				.content(request.content().trim())
				.build();
		SplitComment savedComment = splitCommentRepository.save(comment);

		if (sentiment == CommentSentiment.APPROVE || sentiment == CommentSentiment.REJECT) {
			upsertVoteAndCheckQuorum(split, author, sentiment == CommentSentiment.APPROVE ? VoteType.APPROVE : VoteType.REJECT);
		}

		return new AddCommentResponse(
				splitMapper.toCommentResponse(savedComment),
				toResponse(split, actor.id())
		);
	}

	@Transactional
	public void deleteComment(AuthenticatedMember actor, UUID splitId, UUID commentId) {
		SplitComment comment = splitCommentRepository.findWithDetailsById(commentId)
				.orElseThrow(() -> new ResourceNotFoundException("Comentario nao encontrado"));

		if (!comment.getGameSplit().getId().equals(splitId)) {
			throw new ResourceNotFoundException("Comentario nao encontrado nesta sugestao");
		}

		ensureSameFamily(actor, comment.getGameSplit());

		boolean isAuthor = comment.getMember().getId().equals(actor.id());
		if (!isAuthor && !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o autor do comentario ou o administrador pode exclui-lo");
		}

		splitCommentRepository.delete(comment);
	}

	@Transactional
	public void deleteSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureSameFamilyAndActive(actor, split);
		boolean isCreator = split.getCreatedBy().getId().equals(actor.id());
		boolean isBuyer = split.getBuyer() != null && split.getBuyer().getId().equals(actor.id());

		if (!actor.isAdmin() && !isCreator && !isBuyer) {
			throw new ForbiddenOperationException(
					"Apenas quem criou a sugestao, o comprador ou o administrador pode remover este rateio"
			);
		}
		splitCommentRepository.deleteByGameSplitId(split.getId());
		splitVoteRepository.deleteByGameSplitId(split.getId());
		gameSplitRepository.delete(split);
	}

	/**
	 * Divide o valor total entre os participantes usando RoundingMode.HALF_UP (2 casas decimais)
	 * e aplica eventual diferenca de centavos na cota do comprador (ou do primeiro participante),
	 * garantindo que a soma das cotas seja exatamente igual ao totalAmount.
	 */
	private void recalculateEstimatedShares(GameSplit split, UUID preferredAdjustmentMemberId) {
		List<SplitParticipant> participants = split.getParticipants();
		if (participants.isEmpty()) {
			return;
		}

		int count = participants.size();
		BigDecimal total = split.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
		BigDecimal baseShare = total.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
		BigDecimal sumOfBaseShares = baseShare.multiply(BigDecimal.valueOf(count));
		BigDecimal remainder = total.subtract(sumOfBaseShares);

		int adjustmentIndex = 0;
		if (preferredAdjustmentMemberId != null) {
			for (int i = 0; i < participants.size(); i++) {
				if (participants.get(i).getMember().getId().equals(preferredAdjustmentMemberId)) {
					adjustmentIndex = i;
					break;
				}
			}
		}

		for (int i = 0; i < participants.size(); i++) {
			BigDecimal share = (i == adjustmentIndex) ? baseShare.add(remainder) : baseShare;
			participants.get(i).setAmountOwed(share);
		}
	}

	private String buildTxId(UUID splitId, int index) {
		String compactUuid = splitId.toString().replace("-", "").toUpperCase();
		String prefix = compactUuid.substring(0, Math.min(12, compactUuid.length()));
		return String.format("FML%sP%02d", prefix, index);
	}

	private void ensureStatusIsOpen(GameSplit split) {
		if (split.getStatus() != SplitStatus.OPEN) {
			throw new BusinessRuleException(
					"Esta operacao so e permitida enquanto o rateio esta aberto para adesao (status OPEN)"
			);
		}
	}

	private void ensureMemberHasNoPendingPixPayments(UUID memberId) {
		List<GameSplit> awaitingSplits = gameSplitRepository.findByStatusOrderByCreatedAtDesc(SplitStatus.AWAITING_PAYMENT);
		boolean hasPendingDebt = awaitingSplits.stream()
				.anyMatch(s -> s.getParticipants().stream()
						.anyMatch(p -> p.getMember().getId().equals(memberId) && p.getStatus() == ParticipantStatus.PENDING));
		if (hasPendingDebt) {
			throw new BusinessRuleException(
					"Voce possui pagamento(s) Pix pendente(s). Quite suas cotas em aberto antes de sugerir ou entrar em novos rateios."
			);
		}
	}

	private void upsertVoteAndCheckQuorum(GameSplit split, Member voter, VoteType voteType) {
		if (split.getCreatedBy().getId().equals(voter.getId())) {
			throw new BusinessRuleException("Quem sugeriu o jogo pode comentar, mas nao pode votar na propria sugestao");
		}

		SplitVote vote = splitVoteRepository.findByGameSplitIdAndMemberId(split.getId(), voter.getId())
				.orElseGet(() -> SplitVote.builder()
						.gameSplit(split)
						.member(voter)
						.build());
		vote.setVoteType(voteType);
		splitVoteRepository.saveAndFlush(vote);

		List<SplitVote> activeVotes = splitVoteRepository.findByGameSplitIdOrderByUpdatedAtDesc(split.getId()).stream()
				.filter(v -> v.getMember().isActive() && !v.getMember().getId().equals(split.getCreatedBy().getId()))
				.toList();

		long rejectCount = activeVotes.stream()
				.filter(v -> v.getVoteType() == VoteType.REJECT)
				.count();

		UUID familyId = memberService.ensureFamilyForMember(split.getCreatedBy()).getId();
		long activeFamilyMembersCount = memberRepository.countByFamilyIdAndActiveTrue(familyId);
		int eligibleVotersCount = computeEligibleVotersCount(split, activeFamilyMembersCount);
		int rejectionsRequiredToCancel = eligibleVotersCount > 0 ? (eligibleVotersCount / 2) + 1 : 0;

		if (eligibleVotersCount > 0 && rejectCount >= rejectionsRequiredToCancel) {
			split.setStatus(SplitStatus.CANCELLED);
			gameSplitRepository.save(split);
		}
	}

	private Member ensureSameFamily(AuthenticatedMember actor, GameSplit split) {
		Member actorMember = memberService.findEntityById(actor.id());
		SteamFamily actorFamily = memberService.ensureFamilyForMember(actorMember);
		SteamFamily splitFamily = memberService.ensureFamilyForMember(split.getCreatedBy());
		if (!actorFamily.getId().equals(splitFamily.getId())) {
			throw new ForbiddenOperationException("Voce so pode interagir com sugestoes da sua propria Familia Steam");
		}
		return actorMember;
	}

	private Member ensureSameFamilyAndActive(AuthenticatedMember actor, GameSplit split) {
		Member actorMember = ensureSameFamily(actor, split);
		if (!actorMember.isActive()) {
			throw new ForbiddenOperationException("Membro inativo nao pode votar ou comentar");
		}
		return actorMember;
	}

	private int computeEligibleVotersCount(GameSplit split, long activeFamilyMembersCount) {
		long deduction = split.getCreatedBy().isActive() ? 1L : 0L;
		return (int) Math.max(0L, activeFamilyMembersCount - deduction);
	}

	private SplitVoteSummary buildVoteSummary(
			GameSplit split,
			List<SplitVote> votes,
			long commentCount,
			long activeFamilyMembersCount,
			UUID actorId
	) {
		UUID creatorId = split.getCreatedBy().getId();
		List<SplitVote> validVotes = votes.stream()
				.filter(v -> v.getMember().isActive() && !v.getMember().getId().equals(creatorId))
				.toList();

		List<MemberSummaryResponse> approvers = validVotes.stream()
				.filter(v -> v.getVoteType() == VoteType.APPROVE)
				.map(v -> memberMapper.toSummaryResponse(v.getMember()))
				.toList();

		List<MemberSummaryResponse> rejectors = validVotes.stream()
				.filter(v -> v.getVoteType() == VoteType.REJECT)
				.map(v -> memberMapper.toSummaryResponse(v.getMember()))
				.toList();

		VoteType myVote = null;
		if (actorId != null && !actorId.equals(creatorId)) {
			myVote = validVotes.stream()
					.filter(v -> v.getMember().getId().equals(actorId))
					.map(SplitVote::getVoteType)
					.findFirst()
					.orElse(null);
		}

		int eligibleVotersCount = computeEligibleVotersCount(split, activeFamilyMembersCount);
		int rejectionsRequiredToCancel = eligibleVotersCount > 0 ? (eligibleVotersCount / 2) + 1 : 0;

		return new SplitVoteSummary(
				approvers.size(),
				rejectors.size(),
				eligibleVotersCount,
				rejectionsRequiredToCancel,
				myVote,
				(int) commentCount,
				approvers,
				rejectors
		);
	}

	private String normalizeOptionalDescription(String description) {
		if (description == null || description.isBlank()) {
			return null;
		}
		return description.trim();
	}

	private GameSplit findSplitWithDetails(UUID splitId) {
		return gameSplitRepository.findWithDetailsById(splitId)
				.orElseThrow(() -> new ResourceNotFoundException("Rateio nao encontrado com id: " + splitId));
	}

	private SplitResponse toResponse(GameSplit split, UUID actorId) {
		List<SplitVote> votes = splitVoteRepository.findByGameSplitIdOrderByUpdatedAtDesc(split.getId());
		long commentCount = splitCommentRepository.countByGameSplitId(split.getId());
		UUID familyId = memberService.ensureFamilyForMember(split.getCreatedBy()).getId();
		long activeFamilyMembersCount = memberRepository.countByFamilyIdAndActiveTrue(familyId);
		return toResponse(split, actorId, votes, commentCount, activeFamilyMembersCount);
	}

	private SplitResponse toResponse(
			GameSplit split,
			UUID actorId,
			List<SplitVote> votes,
			long commentCount,
			long activeFamilyMembersCount
	) {
		BigDecimal totalPaid = split.getParticipants().stream()
				.filter(p -> p.getStatus() == ParticipantStatus.PAID)
				.map(SplitParticipant::getAmountOwed)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal effectiveTotal = split.getTotalAmount()
				.add(split.getPixFeeTotal() != null ? split.getPixFeeTotal() : BigDecimal.ZERO);
		BigDecimal totalPending = effectiveTotal.subtract(totalPaid).max(BigDecimal.ZERO);
		String coverUrl = steamApiService.resolveGameCoverUrl(split.getSteamAppId(), split.getGameCoverUrl());
		SplitVoteSummary voteSummary = buildVoteSummary(split, votes, commentCount, activeFamilyMembersCount, actorId);

		return splitMapper.toResponse(split, coverUrl, totalPaid, totalPending, voteSummary);
	}
}
