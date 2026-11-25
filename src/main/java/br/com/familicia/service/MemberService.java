package br.com.familicia.service;

import br.com.familicia.domain.GameSplit;
import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import br.com.familicia.domain.PixKeyType;
import br.com.familicia.domain.SplitParticipant;
import br.com.familicia.domain.SplitStatus;
import br.com.familicia.domain.SteamFamily;
import br.com.familicia.dto.MemberDtos.CreateMemberRequest;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.PixConfigRequest;
import br.com.familicia.dto.MemberDtos.SteamApiKeyRequest;
import br.com.familicia.exception.BusinessRuleException;
import br.com.familicia.exception.ForbiddenOperationException;
import br.com.familicia.exception.ResourceNotFoundException;
import br.com.familicia.mapper.MemberMapper;
import br.com.familicia.repository.FamilyInviteRepository;
import br.com.familicia.repository.GameSplitRepository;
import br.com.familicia.repository.MemberRepository;
import br.com.familicia.repository.SplitCommentRepository;
import br.com.familicia.repository.SplitVoteRepository;
import br.com.familicia.repository.SteamFamilyRepository;
import br.com.familicia.security.AuthenticatedMember;
import br.com.familicia.util.CryptoUtil;
import br.com.familicia.util.PixKeyValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MemberService {

	private final MemberRepository memberRepository;
	private final SteamFamilyRepository steamFamilyRepository;
	private final GameSplitRepository gameSplitRepository;
	private final FamilyInviteRepository familyInviteRepository;
	private final SplitVoteRepository splitVoteRepository;
	private final SplitCommentRepository splitCommentRepository;
	private final SteamApiService steamApiService;
	private final CryptoUtil cryptoUtil;
	private final MemberMapper memberMapper;

	@Value("${familicia.steam.admin-steam-id:}")
	private String configuredAdminSteamId;

	@Value("${familicia.auth.dev-login-enabled:false}")
	private boolean devLoginEnabled;

	@Value("${familicia.family.max-active-members:6}")
	private int maxActiveMembers;

	/**
	 * Garante que um membro ja existente no banco possua uma SteamFamily vinculada
	 * (migracao transparente para registros pre-existentes).
	 */
	@Transactional
	public SteamFamily ensureFamilyForMember(Member member) {
		if (member.getFamily() != null) {
			return member.getFamily();
		}

		List<SteamFamily> existingFamilies = steamFamilyRepository.findAll();
		SteamFamily family;
		if (!existingFamilies.isEmpty()) {
			family = existingFamilies.get(0);
		} else {
			Member adminOwner = memberRepository.findAllByOrderByCreatedAtAsc().stream()
					.filter(m -> m.getRole() == MemberRole.ADMIN)
					.findFirst()
					.orElse(member);

			family = steamFamilyRepository.save(
					SteamFamily.builder()
							.name("Família de " + adminOwner.getPersonaName())
							.ownerSteamId(adminOwner.getSteamId())
							.build()
			);
		}

		// Vincula todos os membros legados que ainda estavam sem family_id
		List<Member> orphans = memberRepository.findAllByOrderByCreatedAtAsc().stream()
				.filter(m -> m.getFamily() == null)
				.toList();
		for (Member orphan : orphans) {
			orphan.setFamily(family);
			memberRepository.save(orphan);
		}

		member.setFamily(family);
		return family;
	}

	@Transactional
	public Member authenticateSteamUser(String steamId, String fallbackName, String fallbackAvatar) {
		Optional<SteamApiService.SteamPlayerSummary> summaryOpt = steamApiService.fetchPlayerSummary(steamId);
		String resolvedName = summaryOpt.map(SteamApiService.SteamPlayerSummary::personaName)
				.orElse(fallbackName != null && !fallbackName.isBlank() ? fallbackName : "Steam #" + steamId);
		String resolvedAvatar = summaryOpt.map(SteamApiService.SteamPlayerSummary::avatarUrl)
				.orElse(fallbackAvatar);

		Optional<Member> existingOpt = memberRepository.findBySteamId(steamId);
		if (existingOpt.isPresent()) {
			Member member = existingOpt.get();
			if (!member.isActive()) {
				throw new ForbiddenOperationException(
						"Seu acesso nesta Familia Steam esta desativado. Contate o administrador da familia."
				);
			}
			SteamFamily family = ensureFamilyForMember(member);
			if (summaryOpt.isPresent() || (fallbackName != null && !fallbackName.isBlank())) {
				member.setPersonaName(resolvedName);
				if (member.getRole() == MemberRole.ADMIN && family.getName().startsWith("Família de Steam #")) {
					family.setName("Família de " + resolvedName);
					steamFamilyRepository.save(family);
				}
			}
			if (resolvedAvatar != null && !resolvedAvatar.isBlank()) {
				member.setAvatarUrl(resolvedAvatar);
			}
			if (isConfiguredAdmin(steamId) && member.getRole() != MemberRole.ADMIN) {
				member.setRole(MemberRole.ADMIN);
			}
			return memberRepository.save(member);
		}

		// Qualquer novo usuario que logar com a Steam (e ainda nao estiver na familia de ninguem)
		// cria automaticamente sua propria Familia Steam como ADMIN!
		SteamFamily newFamily = steamFamilyRepository.save(
				SteamFamily.builder()
						.name("Família de " + resolvedName)
						.ownerSteamId(steamId)
						.build()
		);

		Member newAdmin = Member.builder()
				.family(newFamily)
				.steamId(steamId)
				.personaName(resolvedName)
				.avatarUrl(resolvedAvatar)
				.role(MemberRole.ADMIN)
				.active(true)
				.build();

		return memberRepository.save(newAdmin);
	}

	@Transactional
	public void resetAllForDev() {
		if (!devLoginEnabled) {
			throw new ForbiddenOperationException("O reset de desenvolvimento esta desabilitado");
		}
		familyInviteRepository.deleteAll();
		gameSplitRepository.deleteAll();
		memberRepository.deleteAll();
		steamFamilyRepository.deleteAll();
	}

	@Transactional
	public MemberResponse getMemberById(UUID memberId) {
		Member member = findEntityById(memberId);
		SteamFamily family = ensureFamilyForMember(member);
		if ((member.getPersonaName() != null && member.getPersonaName().startsWith("Steam #"))
				|| member.getAvatarUrl() == null
				|| member.getAvatarUrl().isBlank()) {
			steamApiService.fetchPlayerSummary(member.getSteamId()).ifPresent(summary -> {
				member.setPersonaName(summary.personaName());
				if (summary.avatarUrl() != null && !summary.avatarUrl().isBlank()) {
					member.setAvatarUrl(summary.avatarUrl());
				}
				if (member.getRole() == MemberRole.ADMIN && family.getName().startsWith("Família de Steam #")) {
					family.setName("Família de " + summary.personaName());
					steamFamilyRepository.save(family);
				}
				memberRepository.save(member);
			});
		}
		return memberMapper.toResponse(member);
	}

	@Transactional
	public MemberResponse updatePixConfig(UUID memberId, PixConfigRequest request) {
		Member member = findEntityById(memberId);
		ensureFamilyForMember(member);

		PixKeyType keyType = request.pixKeyType() != null
				? request.pixKeyType()
				: PixKeyValidator.detectType(request.pixKey());
		String normalizedKey = PixKeyValidator.validateAndNormalize(keyType, request.pixKey());

		String rawMerchantName = (request.pixMerchantName() != null && !request.pixMerchantName().isBlank())
				? request.pixMerchantName()
				: member.getPersonaName();
		String rawMerchantCity = (request.pixMerchantCity() != null && !request.pixMerchantCity().isBlank())
				? request.pixMerchantCity()
				: "SAO PAULO";

		member.setPixKeyType(keyType);
		member.setPixKey(cryptoUtil.encrypt(normalizedKey));
		member.setMaskedPixKey(null);
		member.setPixMerchantName(PixPayloadGenerator.sanitizeText(rawMerchantName, 25));
		member.setPixMerchantCity(PixPayloadGenerator.sanitizeText(rawMerchantCity, 15));
		return memberMapper.toResponse(memberRepository.save(member));
	}

	public String resolveDecryptedPixKey(Member member) {
		if (member == null || member.getPixKey() == null || member.getPixKey().isBlank()) {
			return null;
		}
		String stored = member.getPixKey();
		if (!stored.startsWith(CryptoUtil.ENC_V1_PREFIX)) {
			return stored;
		}
		return cryptoUtil.decrypt(stored);
	}

	/**
	 * Salva a chave da Steam Web API criptografada com AES-256-GCM e ja atualiza
	 * o nome/avatar do proprio membro consultando a Steam API.
	 */
	@Transactional
	public MemberResponse updateSteamApiKey(UUID memberId, SteamApiKeyRequest request) {
		Member member = findEntityById(memberId);
		ensureFamilyForMember(member);
		String rawKey = request.steamApiKey().trim();
		member.setEncryptedSteamApiKey(cryptoUtil.encrypt(rawKey));
		member.setMaskedSteamApiKey(CryptoUtil.maskKey(rawKey));
		memberRepository.save(member);

		steamApiService.fetchPlayerSummary(member.getSteamId()).ifPresent(summary -> {
			member.setPersonaName(summary.personaName());
			if (summary.avatarUrl() != null && !summary.avatarUrl().isBlank()) {
				member.setAvatarUrl(summary.avatarUrl());
			}
			memberRepository.save(member);
		});

		return memberMapper.toResponse(member);
	}

	@Transactional
	public List<MemberResponse> listAllMembers(AuthenticatedMember actor, UUID requestedFamilyId) {
		if (actor == null) {
			throw new ForbiddenOperationException("Autenticacao obrigatoria para listar membros");
		}

		Member actorMember = findEntityById(actor.id());
		SteamFamily actorFamily = ensureFamilyForMember(actorMember);

		if (requestedFamilyId != null && !actorFamily.getId().equals(requestedFamilyId)) {
			throw new ForbiddenOperationException(
					"Voce nao faz parte desta Familia Steam (" + requestedFamilyId + "). Peca ao administrador dessa familia para adiciona-lo."
			);
		}

		return memberMapper.toResponseList(memberRepository.findByFamilyIdOrderByCreatedAtAsc(actorFamily.getId()));
	}

	@Transactional
	public MemberResponse addFamilyMember(AuthenticatedMember actor, CreateMemberRequest request) {
		requireAdmin(actor);
		Member adminMember = findEntityById(actor.id());
		SteamFamily family = ensureFamilyForMember(adminMember);

		String steamId = request.steamId().trim();
		long activeCount = memberRepository.countByFamilyIdAndActiveTrue(family.getId());
		if (activeCount >= maxActiveMembers) {
			throw new BusinessRuleException(
					"Limite maximo de " + maxActiveMembers + " membros ativos da Familia Steam atingido"
			);
		}

		Optional<Member> existingOpt = memberRepository.findBySteamId(steamId);
		if (existingOpt.isPresent()) {
			Member existing = existingOpt.get();
			SteamFamily existingFamily = ensureFamilyForMember(existing);
			if (existingFamily.getId().equals(family.getId())) {
				throw new BusinessRuleException("Ja existe um membro cadastrado nesta Familia com o SteamID " + steamId);
			}

			// Se o amigo havia feito login antes sozinho (familia solo sem outros membros e sem rateios),
			// transfere-o para a familia do Admin
			long oldFamilyCount = memberRepository.countByFamilyId(existingFamily.getId());
			boolean hasSplits = gameSplitRepository.findAllByOrderByCreatedAtDesc().stream()
					.anyMatch(s -> s.getCreatedBy().getId().equals(existing.getId())
							|| s.getParticipants().stream().anyMatch(p -> p.getMember().getId().equals(existing.getId())));

			if (oldFamilyCount <= 1 && !hasSplits) {
				existing.setFamily(family);
				existing.setRole(MemberRole.MEMBER);
				existing.setActive(true);
				Member saved = memberRepository.save(existing);
				steamFamilyRepository.delete(existingFamily);
				return memberMapper.toResponse(saved);
			}

			throw new BusinessRuleException(
					"Este SteamID (" + steamId + ") ja participa de outra Familia Steam ativa no site"
			);
		}

		String resolvedName = request.personaName().trim();
		String resolvedAvatar = request.avatarUrl();

		if (resolvedAvatar == null || resolvedAvatar.isBlank()) {
			Optional<SteamApiService.SteamPlayerSummary> summaryOpt = steamApiService.fetchPlayerSummary(steamId);
			if (summaryOpt.isPresent()) {
				resolvedName = summaryOpt.get().personaName();
				resolvedAvatar = summaryOpt.get().avatarUrl();
			}
		}

		Member member = Member.builder()
				.family(family)
				.steamId(steamId)
				.personaName(resolvedName)
				.avatarUrl(resolvedAvatar)
				.role(MemberRole.MEMBER)
				.active(true)
				.build();

		return memberMapper.toResponse(memberRepository.save(member));
	}

	/**
	 * Permite ao administrador personalizar o nome da sua Familia Steam.
	 */
	@Transactional
	public MemberResponse updateFamilyName(AuthenticatedMember actor, String rawName) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador da Familia pode alterar o nome da familia");
		}
		String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
		if (name.length() < 3 || name.length() > 60) {
			throw new BusinessRuleException("O nome da familia deve ter entre 3 e 60 caracteres");
		}

		Member adminMember = findEntityById(actor.id());
		SteamFamily family = ensureFamilyForMember(adminMember);
		family.setName(name);
		steamFamilyRepository.save(family);
		return memberMapper.toResponse(adminMember);
	}

	/**
	 * Permite ao administrador personalizar ou remover a foto de perfil da sua Familia Steam.
	 */
	@Transactional
	public MemberResponse updateFamilyAvatar(AuthenticatedMember actor, String rawAvatarUrl) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException(
					"Apenas o administrador da Familia pode alterar a foto de perfil da familia"
			);
		}

		String normalized = (rawAvatarUrl == null || rawAvatarUrl.isBlank()) ? null : rawAvatarUrl.trim();
		if (normalized != null) {
			if (normalized.length() > 60000) {
				throw new BusinessRuleException("A imagem excede o tamanho maximo permitido");
			}
			boolean isHttpsUrl = normalized.startsWith("https://");
			boolean isSafeDataUrl = normalized.matches("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=]+$");
			if (!isHttpsUrl && !isSafeDataUrl) {
				throw new BusinessRuleException(
						"Informe uma URL de imagem valida (https://) ou envie um arquivo PNG, JPG, WEBP ou GIF"
				);
			}
			if (isHttpsUrl) {
				if (normalized.length() > 1000) {
					throw new BusinessRuleException("A URL da imagem deve ter no maximo 1000 caracteres");
				}
				try {
					URI uri = URI.create(normalized);
					if (uri.getHost() == null || uri.getHost().isBlank() || uri.getUserInfo() != null) {
						throw new BusinessRuleException("URL da imagem invalida");
					}
				} catch (IllegalArgumentException ex) {
					throw new BusinessRuleException("URL da imagem invalida");
				}
			}
		}

		Member adminMember = findEntityById(actor.id());
		SteamFamily family = ensureFamilyForMember(adminMember);
		family.setAvatarUrl(normalized);
		steamFamilyRepository.save(family);
		return memberMapper.toResponse(adminMember);
	}

	@Transactional
	public MemberResponse addFamilyMemberByProfile(AuthenticatedMember actor, String profileUrl) {
		requireAdmin(actor);
		SteamApiService.SteamPlayerSummary summary = steamApiService.resolveProfileFromUrlOrId(profileUrl);
		return addFamilyMember(
				actor,
				new CreateMemberRequest(summary.steamId(), summary.personaName(), summary.avatarUrl())
		);
	}

	@Transactional
	public MemberResponse toggleMemberActive(AuthenticatedMember actor, UUID targetMemberId) {
		requireAdmin(actor);
		Member adminMember = findEntityById(actor.id());
		SteamFamily family = ensureFamilyForMember(adminMember);

		Member target = findEntityById(targetMemberId);
		SteamFamily targetFamily = ensureFamilyForMember(target);
		if (!family.getId().equals(targetFamily.getId())) {
			throw new ForbiddenOperationException("Voce so pode gerenciar membros da sua propria Familia Steam");
		}

		if (target.getId().equals(actor.id()) && target.isActive()) {
			throw new BusinessRuleException("O administrador nao pode desativar a propria conta");
		}

		boolean newStatus = !target.isActive();
		if (newStatus) {
			long activeCount = memberRepository.countByFamilyIdAndActiveTrue(family.getId());
			if (activeCount >= maxActiveMembers) {
				throw new BusinessRuleException(
						"Nao e possivel ativar o membro: limite maximo de " + maxActiveMembers + " membros ativos atingido"
				);
			}
		}

		target.setActive(newStatus);
		return memberMapper.toResponse(memberRepository.save(target));
	}

	/**
	 * Exclui definitivamente um membro da familia.
	 * Se o membro ja possuir rateios fechados (AWAITING_PAYMENT / COMPLETED), bloqueia e sugere desativar.
	 * Se estiver apenas em sugestoes abertas (OPEN), remove sua participacao ou a sugestao.
	 */
	@Transactional
	public void deleteFamilyMember(AuthenticatedMember actor, UUID targetMemberId) {
		requireAdmin(actor);
		Member adminMember = findEntityById(actor.id());
		SteamFamily family = ensureFamilyForMember(adminMember);

		Member target = findEntityById(targetMemberId);
		SteamFamily targetFamily = ensureFamilyForMember(target);
		if (!family.getId().equals(targetFamily.getId())) {
			throw new ForbiddenOperationException("Voce so pode excluir membros da sua propria Familia Steam");
		}

		if (target.getId().equals(actor.id())) {
			throw new BusinessRuleException("Voce nao pode excluir a sua propria conta logada");
		}

		List<GameSplit> allSplits = gameSplitRepository.findAllByOrderByCreatedAtDesc();
		for (GameSplit split : allSplits) {
			boolean involvesTarget = split.getCreatedBy().getId().equals(targetMemberId)
					|| (split.getBuyer() != null && split.getBuyer().getId().equals(targetMemberId))
					|| split.getParticipants().stream().anyMatch(p -> p.getMember().getId().equals(targetMemberId));

			if (!involvesTarget) {
				continue;
			}

			if (split.getStatus() != SplitStatus.OPEN) {
				throw new BusinessRuleException(
						"O membro " + target.getPersonaName() + " possui rateios fechados no historico. Desative-o no icone de energia em vez de excluir."
				);
			}
		}

		// Limpa participacoes ou sugestoes OPEN criadas pelo membro excluido
		for (GameSplit split : allSplits) {
			if (split.getStatus() != SplitStatus.OPEN) {
				continue;
			}
			if (split.getCreatedBy().getId().equals(targetMemberId)) {
				splitCommentRepository.deleteByGameSplitId(split.getId());
				splitVoteRepository.deleteByGameSplitId(split.getId());
				gameSplitRepository.delete(split);
				continue;
			}
			Optional<SplitParticipant> partOpt = split.getParticipants().stream()
					.filter(p -> p.getMember().getId().equals(targetMemberId))
					.findFirst();
			if (partOpt.isPresent()) {
				if (split.getParticipants().size() <= 1) {
					splitCommentRepository.deleteByGameSplitId(split.getId());
					splitVoteRepository.deleteByGameSplitId(split.getId());
					gameSplitRepository.delete(split);
				} else {
					split.removeParticipant(partOpt.get());
					gameSplitRepository.save(split);
				}
			}
		}

		splitCommentRepository.deleteByMemberId(targetMemberId);
		splitVoteRepository.deleteByMemberId(targetMemberId);

		// Limpa convites criados ou usados pelo membro excluido
		familyInviteRepository.findAllByOrderByCreatedAtDesc().forEach(invite -> {
			if (invite.getCreatedBy().getId().equals(targetMemberId)) {
				familyInviteRepository.delete(invite);
			} else if (invite.getUsedBy() != null && invite.getUsedBy().getId().equals(targetMemberId)) {
				familyInviteRepository.delete(invite);
			}
		});

		memberRepository.delete(target);
	}

	@Transactional(readOnly = true)
	public Member findEntityById(UUID id) {
		return memberRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Membro nao encontrado com id: " + id));
	}

	private void requireAdmin(AuthenticatedMember actor) {
		if (actor == null || !actor.isAdmin()) {
			throw new ForbiddenOperationException("Apenas o administrador da Familia pode gerenciar membros");
		}
	}

	private boolean isConfiguredAdmin(String steamId) {
		return configuredAdminSteamId != null
				&& !configuredAdminSteamId.isBlank()
				&& configuredAdminSteamId.trim().equals(steamId);
	}
}
