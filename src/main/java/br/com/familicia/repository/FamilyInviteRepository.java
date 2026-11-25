package br.com.familicia.repository;

import br.com.familicia.domain.FamilyInvite;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FamilyInviteRepository extends JpaRepository<FamilyInvite, UUID> {

	@EntityGraph(attributePaths = {"createdBy", "usedBy"})
	List<FamilyInvite> findAllByOrderByCreatedAtDesc();

	@EntityGraph(attributePaths = {"createdBy", "usedBy"})
	List<FamilyInvite> findByCreatedByFamilyIdOrderByCreatedAtDesc(UUID familyId);

	@EntityGraph(attributePaths = {"createdBy", "usedBy"})
	Optional<FamilyInvite> findByToken(UUID token);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select i from FamilyInvite i where i.token = :token")
	Optional<FamilyInvite> findForUpdateByToken(@Param("token") UUID token);
}
