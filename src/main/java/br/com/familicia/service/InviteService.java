package br.com.familicia.service;

import br.com.familicia.domain.FamilyInvite;
import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import br.com.familicia.domain.SteamFamily;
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
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador da Familia pode listar convites");
		}
		Member actorMember = memberRepository.findById(actor.id())
				.orElseThrow(() -> new ResourceNotFoundException("Membro nao encontrado"));
		if (actorMember.getFamily() == null) {
			throw new ForbiddenOperationException("Administrador sem Familia Steam associada");
		}
		return familyInviteRepository.findByCreatedByFamilyIdOrderByCreatedAtDesc(actorMember.getFamily().getId())
				.stream()
				.map(inviteMapper::toResponse)
				.toList();
	}

	@Transactional
	public void deleteInvite(AuthenticatedMember actor, UUID inviteId) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador pode remover convites");
		}
		Member actorMember = memberRepository.findById(actor.id())
				.orElseThrow(() -> new ResourceNotFoundException("Membro nao encontrado"));
		FamilyInvite invite = familyInviteRepository.findById(inviteId)
				.orElseThrow(() -> new ResourceNotFoundException("Convite nao encontrado"));
		SteamFamily actorFamily = actorMember.getFamily();
		SteamFamily inviteFamily = invite.getCreatedBy() != null ? invite.getCreatedBy().getFamily() : null;
		if (actorFamily == null || inviteFamily == null || !actorFamily.getId().equals(inviteFamily.getId())) {
			throw new ForbiddenOperationException("Voce nao tem permissao para remover convites de outra familia");
		}
		familyInviteRepository.delete(invite);
	}

	@Transactional(readOnly = true)
	public PublicInviteInfoResponse getPublicInviteInfo(UUID token) {
		FamilyInvite invite = familyInviteRepository.findByToken(token)
				.orElseThrow(() -> new ResourceNotFoundException("Link de convite invalido ou removido"));

		SteamFamily inviteFamily = invite.getCreatedBy() != null ? invite.getCreatedBy().getFamily() : null;
		long activeCount = inviteFamily != null
				? memberRepository.countByFamilyIdAndActiveTrue(inviteFamily.getId())
				: 0L;
		return inviteMapper.toPublicInfoResponse(invite, activeCount, maxActiveMembers);
	}

	/**
	 * Consome um convite de uso unico ao autenticar pela Steam.
	 * Apenas 1 pessoa pode se cadastrar com este token.
	 */
	@Transactional
	public Member consumeInviteAndRegisterMember(UUID token, String steamId, String fallbackName, String fallbackAvatar) {
		FamilyInvite invite = familyInviteRepository.findForUpdateByToken(token)
				.orElseThrow(() -> new BusinessRuleException("Link de convite invalido ou expirado"));

		SteamFamily inviteFamily = invite.getCreatedBy() != null ? invite.getCreatedBy().getFamily() : null;
		if (inviteFamily == null) {
			throw new BusinessRuleException("Convite sem Familia Steam associada");
		}

		Optional<SteamApiService.SteamPlayerSummary> summaryOpt = steamApiService.fetchPlayerSummary(steamId);
		String resolvedName = summaryOpt.map(SteamApiService.SteamPlayerSummary::personaName)
				.orElse(fallbackName != null && !fallbackName.isBlank() ? fallbackName : "Steam #" + steamId);
		String resolvedAvatar = summaryOpt.map(SteamApiService.SteamPlayerSummary::avatarUrl)
				.orElse(fallbackAvatar);

		// Se a pessoa ja faz parte da familia, apenas atualiza os dados e retorna (ou se foi quem usou o convite)
		Optional<Member> existingOpt = memberRepository.findBySteamId(steamId);
		if (existingOpt.isPresent()) {
			Member existing = existingOpt.get();
			if (existing.getFamily() == null || !existing.getFamily().getId().equals(inviteFamily.getId())) {
				throw new BusinessRuleException("Este SteamID ja pertence a outra Familia Steam");
			}
			if (!existing.isActive()) {
				long activeCount = memberRepository.countByFamilyIdAndActiveTrue(inviteFamily.getId());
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

		long activeCount = memberRepository.countByFamilyIdAndActiveTrue(inviteFamily.getId());
		if (activeCount >= maxActiveMembers) {
			throw new BusinessRuleException(
					"A Familia Steam ja atingiu o limite maximo de " + maxActiveMembers + " membros ativos"
			);
		}

		Member newMember = Member.builder()
				.family(inviteFamily)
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
