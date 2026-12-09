package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.chess.AppliedMoveResult;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.chess.InvalidChessDataException;
import com.chessplatform.cip.chess.PgnMoveNode;
import com.chessplatform.cip.chess.PgnParseException;
import com.chessplatform.cip.chess.PgnTree;
import com.chessplatform.cip.chess.PgnTreeReader;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import com.chessplatform.cip.training.ExerciseSynchronizer;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RepertoireImportService {

	private final RepertoireRepository repertoireRepository;
	private final PositionRepository positionRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final RepertoireImportRepository importRepository;
	private final RepertoireImportAuditService auditService;
	private final CurrentUserProvider currentUserProvider;
	private final ChessService chessService;
	private final PgnTreeReader pgnTreeReader;
	private final Clock clock;
	private final ExerciseSynchronizer exerciseSynchronizer;

	public RepertoireImportService(
			RepertoireRepository repertoireRepository,
			PositionRepository positionRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			RepertoireImportRepository importRepository,
			RepertoireImportAuditService auditService,
			CurrentUserProvider currentUserProvider,
			ChessService chessService,
			PgnTreeReader pgnTreeReader,
			Clock clock,
			ExerciseSynchronizer exerciseSynchronizer) {
		this.repertoireRepository = repertoireRepository;
		this.positionRepository = positionRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.importRepository = importRepository;
		this.auditService = auditService;
		this.currentUserProvider = currentUserProvider;
		this.chessService = chessService;
		this.pgnTreeReader = pgnTreeReader;
		this.clock = clock;
		this.exerciseSynchronizer = exerciseSynchronizer;
	}

	@Transactional
	public RepertoireDtos.ImportReportResponse importPgnIntoRepertoire(
			UUID repertoireId, String pgnText, ImportMode mode, boolean overwriteText, String filename) {
		return importPgnIntoRepertoireInternal(repertoireId, pgnText, mode, overwriteText, filename, true);
	}

	private RepertoireDtos.ImportReportResponse importPgnIntoRepertoireInternal(
			UUID repertoireId,
			String pgnText,
			ImportMode mode,
			boolean overwriteText,
			String filename,
			boolean syncExercises) {

		ImportMode effectiveMode = mode != null ? mode : ImportMode.MERGE;
		AppUserEntity currentUser = currentUserProvider.getCurrentUser();

		RepertoireEntity repertoire = repertoireRepository.findById(repertoireId)
				.orElseThrow(() -> new ResourceNotFoundException("Repertorio no encontrado: " + repertoireId));

		if (!isEditableBy(repertoire, currentUser)) {
			throw new RepertoireImportException(
					"REPERTOIRE_NOT_EDITABLE",
					"Este repertorio oficial o de otro usuario no es editable.",
					List.of("Repertorio '" + repertoire.getName() + "' de solo lectura.")
			);
		}

		PgnTree tree;
		try {
			tree = pgnTreeReader.read(pgnText);
		} catch (PgnParseException ex) {
			auditService.recordFailure(repertoireId, filename, effectiveMode, List.of(ex.getMessage()));
			throw new RepertoireImportException(ex.getErrorCode(), ex.getMessage(), List.of(ex.getMessage()));
		}

		Instant now = Instant.now(clock);
		Map<String, RepertoireNodeEntity> nodesByKey = new HashMap<>();
		for (RepertoireNodeEntity existing : nodeRepository.findAllByRepertoireId(repertoireId)) {
			nodesByKey.put(existing.getPositionKey(), existing);
		}

		String startFen = chessService.initialFen();
		String startKey = chessService.canonicalPositionKey(startFen);

		ImportCounter counter = new ImportCounter();
		RepertoireNodeEntity rootNode = getOrCreateNode(
				repertoire, startKey, startFen, true, nodesByKey, now, counter
		);

		Set<UUID> touchedEdgeIds = new HashSet<>();
		Set<UUID> initialAncestors = new HashSet<>();
		initialAncestors.add(rootNode.getId());

		try {
			traverseBranches(
					repertoire,
					rootNode,
					startFen,
					tree.rootMoves(),
					initialAncestors,
					nodesByKey,
					touchedEdgeIds,
					overwriteText,
					now,
					counter
			);
		} catch (RepertoireImportException ex) {
			auditService.recordFailure(repertoireId, filename, effectiveMode, ex.getErrors());
			throw ex;
		}

		int edgesArchived = 0;
		if (effectiveMode == ImportMode.REPLACE) {
			for (RepertoireEdgeEntity edge : edgeRepository.findAllByFromNodeRepertoireId(repertoireId)) {
				if (!edge.isArchived() && !touchedEdgeIds.contains(edge.getId())) {
					edge.setArchived(true);
					edgeRepository.save(edge);
					edgesArchived++;
				}
			}
		}

		repertoire.incrementContentVersion();
		repertoireRepository.save(repertoire);

		RepertoireImportEntity audit = importRepository.save(new RepertoireImportEntity(
				UUID.randomUUID(),
				repertoire,
				filename,
				effectiveMode,
				ImportStatus.SUCCESS,
				counter.nodesCreated,
				counter.edgesCreated,
				List.copyOf(counter.warnings),
				List.of(),
				now
		));

		if (syncExercises) {
			exerciseSynchronizer.synchronizeRepertoire(repertoire, currentUser);
		}

		return new RepertoireDtos.ImportReportResponse(
				audit.getId(),
				repertoire.getId(),
				effectiveMode,
				ImportStatus.SUCCESS,
				repertoire.getContentVersion(),
				counter.nodesCreated,
				counter.edgesCreated,
				edgesArchived,
				List.copyOf(counter.warnings)
		);
	}

	@Transactional
	public RepertoireEntity createAndImportPgn(
			String name, PlayerSide playerSide, String description, AppUserEntity ownerUser,
			String pgnText, String filename) {
		return createAndImportPgn(name, playerSide, description, ownerUser, pgnText, filename, true);
	}

	@Transactional
	public RepertoireEntity createAndImportPgn(
			String name, PlayerSide playerSide, String description, AppUserEntity ownerUser,
			String pgnText, String filename, boolean enrollImmediately) {

		Instant now = Instant.now(clock);
		RepertoireEntity repertoire = repertoireRepository.saveAndFlush(
				new RepertoireEntity(
						UUID.randomUUID(), name, description, playerSide, ownerUser,
						null, 0, false, now));

		importPgnIntoRepertoireInternal(
				repertoire.getId(), pgnText, ImportMode.MERGE, true, filename, enrollImmediately);
		return repertoire;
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
		ImportCounter ignoredCounter = new ImportCounter();
		RepertoireNodeEntity rootNode = getOrCreateNode(
				repertoire, startKey, startFen, true, nodesByKey, now, ignoredCounter
		);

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
						now,
						ignoredCounter
				);

				Set<String> outgoing = outgoingMovesByNodeId.computeIfAbsent(
						currentNode.getId(),
						ignored -> new HashSet<>()
				);
				if (!outgoing.contains(applied.moveUci())) {
					MoveRole role = outgoing.isEmpty() ? MoveRole.MAINLINE : MoveRole.ALTERNATIVE;
					edgeRepository.save(
							new RepertoireEdgeEntity(
									UUID.randomUUID(),
									currentNode,
									nextNode,
									applied.moveUci(),
									applied.moveSan(),
									role,
									outgoing.size(),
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

	private void traverseBranches(
			RepertoireEntity repertoire,
			RepertoireNodeEntity parentNode,
			String parentFen,
			List<PgnMoveNode> branches,
			Set<UUID> branchAncestors,
			Map<String, RepertoireNodeEntity> nodesByKey,
			Set<UUID> touchedEdgeIds,
			boolean overwriteText,
			Instant now,
			ImportCounter counter) {

		for (int idx = 0; idx < branches.size(); idx++) {
			PgnMoveNode pgnNode = branches.get(idx);

			AppliedMoveResult applied;
			try {
				applied = chessService.applySanMove(parentFen, pgnNode.san());
			} catch (InvalidChessDataException ex) {
				int moveNum = (pgnNode.plyNumber() + 1) / 2;
				String errMsg = String.format(
						"%s, jugada %d (%s): ilegal en la posición %s",
						pgnNode.variationPath(),
						moveNum,
						pgnNode.san(),
						parentFen
				);
				throw new RepertoireImportException(
						"ILLEGAL_MOVE_IN_IMPORT",
						errMsg,
						List.of(errMsg)
				);
			}

			RepertoireNodeEntity targetNode = getOrCreateNode(
					repertoire,
					applied.positionKeyAfter(),
					applied.fenAfter(),
					false,
					nodesByKey,
					now,
					counter
			);

			// Detección de ciclos (regla 5.5 C): la jugada vuelve a un ancestro en esta misma rama
			if (branchAncestors.contains(targetNode.getId())) {
				int moveNum = (pgnNode.plyNumber() + 1) / 2;
				counter.warnings.add(String.format(
						"REPETITION_CYCLE: %s, jugada %d (%s) repite una posición previa; arista omitida.",
						pgnNode.variationPath(),
						moveNum,
						applied.moveSan()
				));
				continue;
			}

			if (pgnNode.commentAfter() != null) {
				if (targetNode.getExplanation() == null || overwriteText) {
					targetNode.setExplanation(pgnNode.commentAfter());
					nodeRepository.save(targetNode);
				}
			}

			MoveRole role = resolveMoveRole(pgnNode.commentBefore(), idx);
			RepertoireEdgeEntity edge = edgeRepository.findByFromNodeIdAndMoveUci(parentNode.getId(), applied.moveUci())
					.orElse(null);

			if (edge == null) {
				edge = edgeRepository.save(new RepertoireEdgeEntity(
						UUID.randomUUID(),
						parentNode,
						targetNode,
						applied.moveUci(),
						applied.moveSan(),
						role,
						idx,
						pgnNode.nags(),
						false,
						pgnNode.commentBefore()
				));
				counter.edgesCreated++;
			} else {
				String newExplanation = edge.getExplanation();
				if (pgnNode.commentBefore() != null && (newExplanation == null || overwriteText)) {
					newExplanation = pgnNode.commentBefore();
				}
				List<String> newNags = pgnNode.nags().isEmpty() ? edge.getNags() : pgnNode.nags();
				if (edge.isArchived() || overwriteText) {
					edge.updateMetadata(role, idx, newNags, newExplanation);
				} else {
					edge.updateMetadata(edge.getMoveRole(), edge.getPriority(), newNags, newExplanation);
				}
				edge = edgeRepository.save(edge);
			}
			touchedEdgeIds.add(edge.getId());

			if (!pgnNode.children().isEmpty()) {
				Set<UUID> nextAncestors = new HashSet<>(branchAncestors);
				nextAncestors.add(targetNode.getId());

				traverseBranches(
						repertoire,
						targetNode,
						applied.fenAfter(),
						pgnNode.children(),
						nextAncestors,
						nodesByKey,
						touchedEdgeIds,
						overwriteText,
						now,
						counter
				);
			}
		}
	}

	private MoveRole resolveMoveRole(String commentBefore, int indexInParent) {
		if (commentBefore != null && commentBefore.toUpperCase(Locale.ROOT).startsWith("TRAMPA:")) {
			return MoveRole.TRAP;
		}
		return indexInParent == 0 ? MoveRole.MAINLINE : MoveRole.ALTERNATIVE;
	}

	private boolean isEditableBy(RepertoireEntity repertoire, AppUserEntity user) {
		return repertoire.getOwnerUser() != null && repertoire.getOwnerUser().getId().equals(user.getId());
	}

	private RepertoireNodeEntity getOrCreateNode(
			RepertoireEntity repertoire,
			String positionKey,
			String canonicalFen,
			boolean isRoot,
			Map<String, RepertoireNodeEntity> cache,
			Instant now,
			ImportCounter counter) {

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
		counter.nodesCreated++;
		return created;
	}

	private static final class ImportCounter {
		int nodesCreated = 0;
		int edgesCreated = 0;
		final List<String> warnings = new ArrayList<>();
	}
}