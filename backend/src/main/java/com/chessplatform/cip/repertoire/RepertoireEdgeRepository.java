package com.chessplatform.cip.repertoire;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RepertoireEdgeRepository extends JpaRepository<RepertoireEdgeEntity, UUID> {
	List<RepertoireEdgeEntity> findAllByFromNodeId(UUID fromNodeId);
	long countByFromNodeRepertoireId(UUID repertoireId);
}