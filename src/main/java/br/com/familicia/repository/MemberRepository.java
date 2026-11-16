package br.com.familicia.repository;

import br.com.familicia.domain.Member;
import br.com.familicia.domain.MemberRole;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemberRepository extends JpaRepository<Member, UUID> {

	Optional<Member> findBySteamId(String steamId);

	List<Member> findAllByOrderByCreatedAtAsc();

	List<Member> findByFamilyIdOrderByCreatedAtAsc(UUID familyId);

	List<Member> findByActiveTrueOrderByCreatedAtAsc();

	long countByActiveTrue();

	long countByFamilyIdAndActiveTrue(UUID familyId);

	long countByFamilyId(UUID familyId);

	boolean existsByRole(MemberRole role);
}
