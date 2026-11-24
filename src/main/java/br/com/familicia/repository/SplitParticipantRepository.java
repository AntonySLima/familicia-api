package br.com.familicia.repository;

import br.com.familicia.domain.SplitParticipant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SplitParticipantRepository extends JpaRepository<SplitParticipant, UUID> {

	Optional<SplitParticipant> findByIdAndGameSplitId(UUID id, UUID gameSplitId);

	Optional<SplitParticipant> findByAsaasQrCodeId(String asaasQrCodeId);

	Optional<SplitParticipant> findByAsaasPaymentId(String asaasPaymentId);
}
