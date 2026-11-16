package br.com.familicia.service;

import br.com.familicia.domain.GameSplit;
import br.com.familicia.domain.Member;
import br.com.familicia.domain.ParticipantStatus;
import br.com.familicia.domain.SplitParticipant;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.dto.SplitDtos.CloseSplitRequest;
import br.com.familicia.dto.SplitDtos.CreateSplitRequest;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import br.com.familicia.dto.SplitDtos.UpdateOpenSplitRequest;
import br.com.familicia.dto.SplitDtos.UpdateParticipantStatusRequest;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.exception.ResourceNotFoundException;
import br.com.familicia.mapper.SplitMapper;
import br.com.familicia.repository.GameSplitRepository;
import br.com.familicia.repository.SplitParticipantRepository;
import br.com.familicia.security.AuthenticatedMember;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SplitService {

	private final GameSplitRepository gameSplitRepository;
	private final SplitParticipantRepository splitParticipantRepository;
	private final MemberService memberService;
	private final SteamApiService steamApiService;
	private final PixPayloadGenerator pixPayloadGenerator;
	private final SplitMapper splitMapper;

	/**
	 * Lista todos os rateios/sugestoes da familia do usuario logado, com filtros opcionais por status e membro participante.
	 */
	@Transactional(readOnly = true)
	public List<SplitResponse> listSplits(AuthenticatedMember actor, SplitStatus status, UUID participantMemberId) {
		UUID actorFamilyId = null;
		if (actor != null) {
			Member actorMember = memberService.findEntityById(actor.id());
			actorFamilyId = memberService.ensureFamilyForMember(actorMember).getId();
		}
		final UUID targetFamilyId = actorFamilyId;

		List<GameSplit> splits = (status != null)
				? gameSplitRepository.findByStatusOrderByCreatedAtDesc(status)
				: gameSplitRepository.findAllByOrderByCreatedAtDesc();

		return splits.stream()
				.filter(split -> targetFamilyId == null
						|| (split.getCreatedBy().getFamily() != null
						&& split.getCreatedBy().getFamily().getId().equals(targetFamilyId)))
				.filter(split -> participantMemberId == null || split.getParticipants().stream()
						.anyMatch(p -> p.getMember().getId().equals(participantMemberId)))
				.map(this::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public SplitResponse getSplitById(UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		return toResponse(split);
	}

	@Transactional(readOnly = true)
	public SplitResponse getPublicSplitByShareToken(UUID shareToken) {
		GameSplit split = gameSplitRepository.findWithDetailsByShareToken(shareToken)
				.orElseThrow(() -> new ResourceNotFoundException("Rateio nao encontrado para o link informado"));
		return toResponse(split);
	}

	/**
	 * Etapa 1: Cria uma sugestao de jogo (status = OPEN).
	 * Qualquer membro ativo da familia pode sugerir.
	 */
	@Transactional
	public SplitResponse createSuggestion(AuthenticatedMember actor, CreateSplitRequest request) {
		Member creator = memberService.findEntityById(actor.id());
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
		return toResponse(saved);
	}

	/**
	 * Atualiza titulo, capa ou valor estimado enquanto a sugestao ainda esta OPEN.
	 */
	@Transactional
	public SplitResponse updateOpenSplit(AuthenticatedMember actor, UUID splitId, UpdateOpenSplitRequest request) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);

		if (request.gameTitle() != null && !request.gameTitle().isBlank()) {
			split.setGameTitle(request.gameTitle().trim());
		}
		if (request.gameCoverUrl() != null) {
			split.setGameCoverUrl(request.gameCoverUrl());
		}
		if (request.totalAmount() != null) {
			split.setTotalAmount(request.totalAmount().setScale(2, RoundingMode.HALF_UP));
			recalculateEstimatedShares(split, null);
		}

		return toResponse(gameSplitRepository.save(split));
	}

	/**
	 * Etapa 1: Membro logado clica em "To dentro" (join) em uma sugestao OPEN.
	 * As cotas estimadas de todos os participantes sao recalculadas dinamicamente.
	 */
	@Transactional
	public SplitResponse joinSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		ensureStatusIsOpen(split);

		boolean alreadyJoined = split.getParticipants().stream()
				.anyMatch(p -> p.getMember().getId().equals(actor.id()));
		if (alreadyJoined) {
			throw new BusinessRuleException("Voce ja esta participando deste rateio");
		}

		Member member = memberService.findEntityById(actor.id());
		if (!member.isActive()) {
			throw new ForbiddenOperationException("Membro inativo nao pode entrar em rateios");
		}
		ensureMemberHasNoPendingPixPayments(member.getId());

		SplitParticipant newParticipant = SplitParticipant.builder()
				.member(member)
				.amountOwed(BigDecimal.ZERO)
				.status(ParticipantStatus.JOINED)
				.build();
		split.addParticipant(newParticipant);

		recalculateEstimatedShares(split, null);
		return toResponse(gameSplitRepository.save(split));
	}

	/**
	 * Etapa 1: Membro logado sai (leave) de uma sugestao OPEN.
	 * As cotas estimadas dos membros restantes sao recalculadas dinamicamente.
	 */
	@Transactional
	public SplitResponse leaveSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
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
		return toResponse(gameSplitRepository.save(split));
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

		// Calcula as cotas definitivas ajustando centavos na cota do comprador (ou do primeiro participante)
		recalculateEstimatedShares(split, buyer.getId());

		Instant now = Instant.now();
		List<SplitParticipant> participants = split.getParticipants();
		for (int i = 0; i < participants.size(); i++) {
			SplitParticipant p = participants.get(i);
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
						memberService.resolveDecryptedPixKey(buyer),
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

		boolean allPaid = participants.stream().allMatch(p -> p.getStatus() == ParticipantStatus.PAID);
		split.setStatus(allPaid ? SplitStatus.COMPLETED : SplitStatus.AWAITING_PAYMENT);

		return toResponse(gameSplitRepository.save(split));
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

		return toResponse(gameSplitRepository.save(split));
	}

	@Transactional
	public void deleteSplit(AuthenticatedMember actor, UUID splitId) {
		GameSplit split = findSplitWithDetails(splitId);
		boolean isCreator = split.getCreatedBy().getId().equals(actor.id());
		boolean isBuyer = split.getBuyer() != null && split.getBuyer().getId().equals(actor.id());

		if (!actor.isAdmin() && !isCreator && !isBuyer) {
			throw new ForbiddenOperationException(
					"Apenas quem criou a sugestao, o comprador ou o administrador pode remover este rateio"
			);
		}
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

	private GameSplit findSplitWithDetails(UUID splitId) {
		return gameSplitRepository.findWithDetailsById(splitId)
				.orElseThrow(() -> new ResourceNotFoundException("Rateio nao encontrado com id: " + splitId));
	}

	private SplitResponse toResponse(GameSplit split) {
		BigDecimal totalPaid = split.getParticipants().stream()
				.filter(p -> p.getStatus() == ParticipantStatus.PAID)
				.map(SplitParticipant::getAmountOwed)
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		BigDecimal totalPending = split.getTotalAmount().subtract(totalPaid).max(BigDecimal.ZERO);
		String coverUrl = steamApiService.resolveGameCoverUrl(split.getSteamAppId(), split.getGameCoverUrl());

		return splitMapper.toResponse(split, coverUrl, totalPaid, totalPending);
	}
}
