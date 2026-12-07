package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepertoireNodeRepository extends JpaRepository<RepertoireNodeEntity, UUID> {
	Optional<RepertoireNodeEntity> findByRepertoireIdAndPositionKey(UUID repertoireId, String positionKey);
	List<RepertoireNodeEntity> findAllByRepertoireId(UUID repertoireId);
	long countByRepertoireId(UUID repertoireId);
}