package br.com.familicia.repository;

import br.com.familicia.domain.FamilyInvite;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FamilyInviteRepository extends JpaRepository<FamilyInvite, UUID> {

	@EntityGraph(attributePaths = {"createdBy", "usedBy"})
	List<FamilyInvite> findAllByOrderByCreatedAtDesc();

	@EntityGraph(attributePaths = {"createdBy", "usedBy"})
	Optional<FamilyInvite> findByToken(UUID token);
}
