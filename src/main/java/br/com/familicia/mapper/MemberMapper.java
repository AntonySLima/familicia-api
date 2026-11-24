package br.com.familicia.mapper;

import br.com.familicia.domain.Member;
import br.com.familicia.dto.MemberDtos.MemberResponse;
import br.com.familicia.dto.MemberDtos.MemberSummaryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface MemberMapper {

	@Mapping(target = "familyId", source = "family.id")
	@Mapping(target = "familyName", source = "family.name", defaultValue = "Família Steam")
	@Mapping(target = "familyAvatarUrl", source = "family.avatarUrl")
	@Mapping(target = "maskedPixKey", ignore = true)
	@Mapping(target = "pixConfigured", expression = "java(member.hasPixConfigured())")
	@Mapping(target = "steamApiKeyConfigured", expression = "java(member.hasSteamApiKeyConfigured())")
	MemberResponse toResponse(Member member);

	List<MemberResponse> toResponseList(List<Member> members);

	@Mapping(target = "pixConfigured", expression = "java(member.hasPixConfigured())")
	MemberSummaryResponse toSummaryResponse(Member member);
}
