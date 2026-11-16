package br.com.familicia.service;

import br.com.familicia.domain.FamilyInvite;
import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import br.com.familicia.dto.InviteDtos.InviteResponse;
import br.com.familicia.dto.InviteDtos.PublicInviteInfoResponse;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.exception.ResourceNotFoundException;
import br.com.familicia.mapper.InviteMapper;
import br.com.familicia.repository.FamilyInviteRepository;
import br.com.familicia.repository.MemberRepository;
import br.com.familicia.security.AuthenticatedMember;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class InviteService {

	private final FamilyInviteRepository familyInviteRepository;
	private final MemberRepository memberRepository;
	private final SteamApiService steamApiService;
	private final InviteMapper inviteMapper;

	@Value("${familicia.family.max-active-members:6}")
	private int maxActiveMembers;

	@Transactional
	public InviteResponse createSingleUseInvite(AuthenticatedMember actor) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador da Familia pode gerar links de convite");
		}

		Member creator = memberRepository.findById(actor.id())
				.orElseThrow(() -> new ResourceNotFoundException("Membro nao encontrado"));

		long activeCount = creator.getFamily() != null
				? memberRepository.countByFamilyIdAndActiveTrue(creator.getFamily().getId())
				: memberRepository.countByActiveTrue();
		if (activeCount >= maxActiveMembers) {
			throw new BusinessRuleException(
					"A Familia Steam ja atingiu o limite maximo de " + maxActiveMembers + " membros ativos"
			);
		}

		FamilyInvite invite = FamilyInvite.builder()
				.createdBy(creator)
				.token(UUID.randomUUID())
				.build();

		return inviteMapper.toResponse(familyInviteRepository.save(invite));
	}

	@Transactional(readOnly = true)
	public List<InviteResponse> listInvites(AuthenticatedMember actor) {
		UUID familyId = null;
		if (actor != null) {
			Optional<Member> actorOpt = memberRepository.findById(actor.id());
			if (actorOpt.isPresent() && actorOpt.get().getFamily() != null) {
				familyId = actorOpt.get().getFamily().getId();
			}
		}
		final UUID targetFamilyId = familyId;
		return familyInviteRepository.findAllByOrderByCreatedAtDesc()
				.stream()
				.filter(inv -> targetFamilyId == null
						|| (inv.getCreatedBy() != null
						&& inv.getCreatedBy().getFamily() != null
						&& inv.getCreatedBy().getFamily().getId().equals(targetFamilyId)))
				.map(inviteMapper::toResponse)
				.toList();
	}

	@Transactional
	public void deleteInvite(AuthenticatedMember actor, UUID inviteId) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador pode remover convites");
		}
		FamilyInvite invite = familyInviteRepository.findById(inviteId)
				.orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado"));
		familyInviteRepository.delete(invite);
	}

	@Transactional(readOnly = true)
	public PublicInviteInfoResponse getPublicInviteInfo(UUID token) {
		FamilyInvite invite = familyInviteRepository.findByToken(token)
				.orElseThrow(() -> new ResourceNotFoundException("Link de convite invalido ou removido"));

		long activeCount = memberRepository.countByActiveTrue();
		return inviteMapper.toPublicInfoResponse(invite, activeCount, maxActiveMembers);
	}

	/**
	 * Consome um convite de uso unico ao autenticar pela Steam.
	 * Apenas 1 pessoa pode se cadastrar com este token.
	 */
	@Transactional
	public Member consumeInviteAndRegisterMember(UUID token, String steamId, String fallbackName, String fallbackAvatar) {
		FamilyInvite invite = familyInviteRepository.findByToken(token)
				.orElseThrow(() -> new BusinessRuleException("Link de convite invalido ou expirado"));

		Optional<SteamApiService.SteamPlayerSummary> summaryOpt = steamApiService.fetchPlayerSummary(steamId);
		String resolvedName = summaryOpt.map(SteamApiService.SteamPlayerSummary::personaName)
				.orElse(fallbackName != null && !fallbackName.isBlank() ? fallbackName : "Steam #" + steamId);
		String resolvedAvatar = summaryOpt.map(SteamApiService.SteamPlayerSummary::avatarUrl)
				.orElse(fallbackAvatar);

		// Se a pessoa ja faz parte da familia, apenas atualiza os dados e retorna (ou se foi quem usou o convite)
		Optional<Member> existingOpt = memberRepository.findBySteamId(steamId);
		if (existingOpt.isPresent()) {
			Member existing = existingOpt.get();
			if (!existing.isActive()) {
				long activeCount = memberRepository.countByActiveTrue();
				if (activeCount >= maxActiveMembers) {
					throw new BusinessRuleException("A Familia Steam ja esta cheia (" + maxActiveMembers + "/6)");
				}
				existing.setActive(true);
			}
			existing.setPersonaName(resolvedName);
			if (resolvedAvatar != null && !resolvedAvatar.isBlank()) {
				existing.setAvatarUrl(resolvedAvatar);
			}
			if (!invite.isUsed()) {
				invite.setUsedBy(existing);
				invite.setUsedAt(Instant.now());
				familyInviteRepository.save(invite);
			}
			return memberRepository.save(existing);
		}

		// Se nao faz parte da familia, valida que o convite ainda nao foi usado por outra pessoa
		if (invite.isUsed()) {
			throw new BusinessRuleException(
					"Este link de convite unico ja foi utilizado por "
							+ (invite.getUsedBy() != null ? invite.getUsedBy().getPersonaName() : "outro membro")
							+ " e nao pode ser reutilizado."
			);
		}

		long activeCount = memberRepository.countByActiveTrue();
		if (activeCount >= maxActiveMembers) {
			throw new BusinessRuleException(
					"A Familia Steam ja atingiu o limite maximo de " + maxActiveMembers + " membros ativos"
			);
		}

		Member newMember = Member.builder()
				.family(invite.getCreatedBy().getFamily())
				.steamId(steamId)
				.personaName(resolvedName)
				.avatarUrl(resolvedAvatar)
				.role(MemberRole.MEMBER)
				.active(true)
				.build();

		Member savedMember = memberRepository.save(newMember);

		invite.setUsedBy(savedMember);
		invite.setUsedAt(Instant.now());
		familyInviteRepository.save(invite);

		return savedMember;
	}
}
