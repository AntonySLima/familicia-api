package br.com.familicia.repository;

import br.com.familicia.domain.SplitVote;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SplitVoteRepository extends JpaRepository<SplitVote, UUID> {

	@EntityGraph(attributePaths = {"member"})
	List<SplitVote> findByGameSplitIdOrderByUpdatedAtDesc(UUID gameSplitId);

	@EntityGraph(attributePaths = {"member"})
	List<SplitVote> findByGameSplitIdIn(Collection<UUID> gameSplitIds);

	Optional<SplitVote> findByGameSplitIdAndMemberId(UUID gameSplitId, UUID memberId);

	void deleteByGameSplitId(UUID gameSplitId);

	void deleteByMemberId(UUID memberId);
}
