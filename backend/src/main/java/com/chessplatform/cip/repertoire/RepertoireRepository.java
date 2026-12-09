package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepertoireRepository extends JpaRepository<RepertoireEntity, UUID> {
	Optional<RepertoireEntity> findByName(String name);
	Optional<RepertoireEntity> findFirstByPlayerSideAndArchivedFalse(PlayerSide playerSide);
	List<RepertoireEntity> findAllByArchivedFalseOrderByCreatedAtAsc();
}