package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.chess.InvalidChessDataException;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RepertoireImportService {

	private final RepertoireRepository repertoireRepository;
	private final PositionRepository positionRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ChessService chessService;
	private final Clock clock;

	public RepertoireImportService(
			RepertoireRepository repertoireRepository,
			PositionRepository positionRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			CurrentUserProvider currentUserProvider,
			ChessService chessService,
			Clock clock) {
		this.repertoireRepository = repertoireRepository;
		this.positionRepository = positionRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.currentUserProvider = currentUserProvider;
		this.chessService = chessService;
		this.clock = clock;
	}

	@Transactional
	public RepertoireEntity importRepertoire(RepertoireDefinition definition) {
		return importRepertoire(definition, currentUserProvider.getCurrentUser());
	}

	@Transactional
	public RepertoireEntity importRepertoire(RepertoireDefinition definition, AppUserEntity ownerUser) {
		if (definition.lines() == null || definition.lines().isEmpty()) {
			throw new IllegalArgumentException("El repertorio debe contener al menos una línea.");
		}

		Instant now = Instant.now(clock);
		RepertoireEntity repertoire = repertoireRepository.saveAndFlush(
				new RepertoireEntity(
						UUID.randomUUID(),
						definition.name(),
						null,
						definition.playerSide(),
						ownerUser,
						null,
						1,
						false,
						now
				)
		);

		Map<String, RepertoireNodeEntity> nodesByKey = new HashMap<>();
		Map<UUID, Set<String>> outgoingMovesByNodeId = new HashMap<>();

		String startFen = chessService.initialFen();
		String startKey = chessService.canonicalPositionKey(startFen);
		RepertoireNodeEntity rootNode = getOrCreateNode(repertoire, startKey, startFen, true, nodesByKey, now);

		for (String rawLine : definition.lines()) {
			if (rawLine == null || rawLine.isBlank()) {
				continue;
			}
			RepertoireNodeEntity currentNode = rootNode;
			String currentFen = startFen;

			String[] tokens = rawLine.trim().split("\\s+");
			for (String token : tokens) {
				if (token.endsWith(".") || token.matches("\\d+\\.+")) {
					continue;
				}
				AppliedMoveResult applied;
				try {
					applied = chessService.applySanMove(currentFen, token);
				} catch (InvalidChessDataException ex) {
					throw new InvalidChessDataException(
							"Error al importar repertorio '" + definition.name() + "' en línea '"
									+ rawLine + "', jugada '" + token + "': " + ex.getMessage(),
							ex
					);
				}

				RepertoireNodeEntity nextNode = getOrCreateNode(
						repertoire,
						applied.positionKeyAfter(),
						applied.fenAfter(),
						false,
						nodesByKey,
						now
				);

				Set<String> outgoing = outgoingMovesByNodeId.computeIfAbsent(
						currentNode.getId(),
						ignored -> new HashSet<>()
				);
				if (!outgoing.contains(applied.moveUci())) {
					MoveRole role = outgoing.isEmpty() ? MoveRole.MAINLINE : MoveRole.ALTERNATIVE;
					int priority = outgoing.size();
					edgeRepository.save(
							new RepertoireEdgeEntity(
									UUID.randomUUID(),
									currentNode,
									nextNode,
									applied.moveUci(),
									applied.moveSan(),
									role,
									priority,
									List.of(),
									false,
									null
							)
					);
					outgoing.add(applied.moveUci());
				}

				currentNode = nextNode;
				currentFen = applied.fenAfter();
			}
		}

		return repertoire;
	}

	private RepertoireNodeEntity getOrCreateNode(
			RepertoireEntity repertoire,
			String positionKey,
			String canonicalFen,
			boolean isRoot,
			Map<String, RepertoireNodeEntity> cache,
			Instant now) {
		RepertoireNodeEntity existing = cache.get(positionKey);
		if (existing != null) {
			return existing;
		}
		PositionEntity position = positionRepository.findByPositionKey(positionKey)
				.orElseGet(() -> positionRepository.save(
						new PositionEntity(UUID.randomUUID(), positionKey, canonicalFen, now)
				));

		boolean isUserTurn = chessService.sideToMove(canonicalFen).name()
				.equals(repertoire.getPlayerSide().name());
		RepertoireNodeEntity created = nodeRepository.save(
				new RepertoireNodeEntity(
						UUID.randomUUID(),
						repertoire,
						position,
						positionKey,
						canonicalFen,
						isUserTurn,
						null,
						null,
						null,
						isRoot
				)
		);
		cache.put(positionKey, created);
		return created;
	}
}