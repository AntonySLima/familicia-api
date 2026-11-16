package br.com.familicia.repository;

import br.com.familicia.domain.SteamFamily;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SteamFamilyRepository extends JpaRepository<SteamFamily, UUID> {
}
