package br.com.familicia.repository;

import br.com.familicia.domain.SplitComment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SplitCommentRepository extends JpaRepository<SplitComment, UUID> {

	@EntityGraph(attributePaths = {"member"})
	List<SplitComment> findByGameSplitIdOrderByCreatedAtAsc(UUID gameSplitId);

	long countByGameSplitId(UUID gameSplitId);

	@Query("select c.gameSplit.id, count(c) from SplitComment c where c.gameSplit.id in :splitIds group by c.gameSplit.id")
	List<Object[]> countCommentsBySplitIds(@Param("splitIds") Collection<UUID> splitIds);

	@EntityGraph(attributePaths = {"member", "gameSplit", "gameSplit.createdBy"})
	Optional<SplitComment> findWithDetailsById(UUID id);

	void deleteByGameSplitId(UUID gameSplitId);

	void deleteByMemberId(UUID memberId);
}
