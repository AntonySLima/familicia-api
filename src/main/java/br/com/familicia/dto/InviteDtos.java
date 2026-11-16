package br.com.familicia.dto;

import lombok.experimental.UtilityClass;

import java.time.Instant;
import java.util.UUID;

@UtilityClass
public class InviteDtos {

	public record InviteResponse(
			UUID id,
			UUID token,
			boolean used,
			Instant createdAt,
			Instant usedAt,
			MemberDtos.MemberSummaryResponse createdBy,
			MemberDtos.MemberSummaryResponse usedBy
	) {
	}

	public record PublicInviteInfoResponse(
			UUID token,
			boolean used,
			String inviterName,
			String inviterAvatarUrl,
			String usedByName,
			Instant usedAt,
			long activeFamilyMembers,
			int maxFamilyMembers
	) {
	}
}
