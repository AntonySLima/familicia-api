package br.com.familicia.mapper;

import br.com.familicia.domain.GameSplit;
import br.com.familicia.domain.SplitParticipant;
import br.com.familicia.dto.SplitDtos.ParticipantResponse;
import br.com.familicia.dto.SplitDtos.SplitResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = "spring", uses = MemberMapper.class)
public interface SplitMapper {

	ParticipantResponse toParticipantResponse(SplitParticipant participant);

	List<ParticipantResponse> toParticipantResponseList(List<SplitParticipant> participants);

	@Mapping(target = "id", source = "split.id")
	@Mapping(target = "shareToken", source = "split.shareToken")
	@Mapping(target = "steamAppId", source = "split.steamAppId")
	@Mapping(target = "gameTitle", source = "split.gameTitle")
	@Mapping(target = "gameCoverUrl", source = "resolvedCoverUrl")
	@Mapping(target = "totalAmount", source = "split.totalAmount")
	@Mapping(target = "totalPaid", source = "totalPaid")
	@Mapping(target = "totalPending", source = "totalPending")
	@Mapping(target = "status", source = "split.status")
	@Mapping(target = "purchaseDate", source = "split.purchaseDate")
	@Mapping(target = "createdAt", source = "split.createdAt")
	@Mapping(target = "createdBy", source = "split.createdBy")
	@Mapping(target = "buyer", source = "split.buyer")
	@Mapping(target = "participants", source = "split.participants")
	SplitResponse toResponse(
			GameSplit split,
			String resolvedCoverUrl,
			BigDecimal totalPaid,
			BigDecimal totalPending
	);
}
