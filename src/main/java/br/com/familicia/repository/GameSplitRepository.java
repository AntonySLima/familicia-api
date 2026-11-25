package br.com.familicia.repository;

import br.com.familicia.domain.GameSplit;
import br.com.familicia.domain.SplitStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GameSplitRepository extends JpaRepository<GameSplit, UUID> {

	@EntityGraph(attributePaths = {"createdBy", "buyer", "participants", "participants.member"})
	List<GameSplit> findAllByOrderByCreatedAtDesc();

	@EntityGraph(attributePaths = {"createdBy", "buyer", "participants", "participants.member"})
	List<GameSplit> findByStatusOrderByCreatedAtDesc(SplitStatus status);

	@EntityGraph(attributePaths = {"createdBy", "buyer", "participants", "participants.member"})
	List<GameSplit> findByStatusAndPaymentDeadlineAtLessThanEqual(SplitStatus status, Instant deadline);

	@EntityGraph(attributePaths = {"createdBy", "buyer", "participants", "participants.member"})
	Optional<GameSplit> findWithDetailsById(UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from GameSplit s where s.id = :id")
	Optional<GameSplit> findForUpdateById(@Param("id") UUID id);

	@EntityGraph(attributePaths = {"createdBy", "buyer", "participants", "participants.member"})
	Optional<GameSplit> findWithDetailsByShareToken(UUID shareToken);
}
