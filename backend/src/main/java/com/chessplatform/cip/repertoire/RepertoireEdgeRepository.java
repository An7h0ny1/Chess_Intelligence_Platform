package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RepertoireEdgeRepository extends JpaRepository<RepertoireEdgeEntity, UUID> {
	List<RepertoireEdgeEntity> findAllByFromNodeIdAndArchivedFalse(UUID fromNodeId);
	List<RepertoireEdgeEntity> findAllByFromNodeRepertoireId(UUID repertoireId);
	Optional<RepertoireEdgeEntity> findByFromNodeIdAndMoveUci(UUID fromNodeId, String moveUci);
	long countByFromNodeRepertoireId(UUID repertoireId);
	long countByFromNodeRepertoireIdAndArchivedFalse(UUID repertoireId);
}