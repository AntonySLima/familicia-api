package br.com.familicia.mapper;

import br.com.familicia.domain.FamilyInvite;
import br.com.familicia.dto.InviteDtos.InviteResponse;
import br.com.familicia.dto.InviteDtos.PublicInviteInfoResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring", uses = MemberMapper.class)
public interface InviteMapper {

	@Mapping(target = "used", expression = "java(invite.isUsed())")
	InviteResponse toResponse(FamilyInvite invite);

	List<InviteResponse> toResponseList(List<FamilyInvite> invites);

	@Mapping(target = "token", source = "invite.token")
	@Mapping(target = "used", expression = "java(invite.isUsed())")
	@Mapping(target = "inviterName", source = "invite.createdBy.personaName")
	@Mapping(target = "inviterAvatarUrl", source = "invite.createdBy.avatarUrl")
	@Mapping(target = "usedByName", source = "invite.usedBy.personaName")
	@Mapping(target = "usedAt", source = "invite.usedAt")
	@Mapping(target = "activeFamilyMembers", source = "activeFamilyMembers")
	@Mapping(target = "maxFamilyMembers", source = "maxFamilyMembers")
	PublicInviteInfoResponse toPublicInfoResponse(
			FamilyInvite invite,
			long activeFamilyMembers,
			int maxFamilyMembers
	);
}
