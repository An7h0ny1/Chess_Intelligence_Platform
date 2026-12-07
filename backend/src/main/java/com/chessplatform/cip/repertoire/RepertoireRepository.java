package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RepertoireRepository extends JpaRepository<RepertoireEntity, UUID> {
	Optional<RepertoireEntity> findByName(String name);
	Optional<RepertoireEntity> findFirstByPlayerSide(PlayerSide playerSide);
}