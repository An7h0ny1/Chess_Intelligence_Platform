package com.chessplatform.cip.analysis;

import com.chessplatform.cip.analysis.engine.EngineEvaluation;
import com.chessplatform.cip.analysis.engine.EngineService;
import com.chessplatform.cip.chess.ChessService;
import com.chessplatform.cip.chess.ParsedPgnGame;
import com.chessplatform.cip.chess.ParsedPgnMove;
import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.repertoire.MoveRole;
import com.chessplatform.cip.repertoire.PlayerSide;
import com.chessplatform.cip.repertoire.RepertoireEdgeEntity;
import com.chessplatform.cip.repertoire.RepertoireEdgeRepository;
import com.chessplatform.cip.repertoire.RepertoireEntity;
import com.chessplatform.cip.repertoire.RepertoireNodeEntity;
import com.chessplatform.cip.repertoire.RepertoireNodeRepository;
import com.chessplatform.cip.repertoire.RepertoireRepository;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import com.chessplatform.cip.training.AcceptedMove;
import com.chessplatform.cip.training.LearningCardEntity;
import com.chessplatform.cip.training.TrainingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class GameAnalysisService {

	private static final int ANALYSIS_MOVETIME_MS = 400;

	private final CurrentUserProvider currentUserProvider;
	private final ChessService chessService;
	private final RepertoireRepository repertoireRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final GameRepository gameRepository;
	private final GameDeviationRepository deviationRepository;
	private final EngineService engineService;
	private final TrainingService trainingService;
	private final Clock clock;

	public GameAnalysisService(
			CurrentUserProvider currentUserProvider,
			ChessService chessService,
			RepertoireRepository repertoireRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			GameRepository gameRepository,
			GameDeviationRepository deviationRepository,
			EngineService engineService,
			TrainingService trainingService,
			Clock clock) {
		this.currentUserProvider = currentUserProvider;
		this.chessService = chessService;
		this.repertoireRepository = repertoireRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.gameRepository = gameRepository;
		this.deviationRepository = deviationRepository;
		this.engineService = engineService;
		this.trainingService = trainingService;
		this.clock = clock;
	}

	@Transactional
	public GameDtos.GameDetailResponse importAndAnalyze(ImportGameRequest request) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		String normalizedPgn = normalizePgnText(request.pgn());

		// El hash incluye bando y repertorio (o "default" si no se especifica),
		// para que la misma partida importada contra distintos repertorios
		// cuente como una importación distinta.
		String repScope = request.repertoireId() != null ? request.repertoireId().toString() : "default";
		String importHash = sha256(request.userSide().name() + ":" + repScope + ":" + normalizedPgn);

		Optional<GameEntity> existing = gameRepository.findByUserIdAndImportHash(user.getId(), importHash);
		if (existing.isPresent()) {
			GameEntity game = existing.get();
			GameDtos.DeviationDto deviationDto = deviationRepository.findByGameId(game.getId())
					.map(GameDtos.DeviationDto::from)
					.orElse(null);
			return new GameDtos.GameDetailResponse(
					game.getId(),
					true,
					game.getWhitePlayer(),
					game.getBlackPlayer(),
					game.getResult(),
					game.getUserSide().name(),
					game.getPgnText(),
					game.getCreatedAt(),
					deviationDto
			);
		}

		RepertoireEntity repertoire = resolveRepertoire(request);

		ParsedPgnGame parsedGame = chessService.parseSinglePgn(normalizedPgn);
		DeviationCandidate candidate = findFirstDeviation(repertoire, request.userSide(), parsedGame);

		GameEntity savedGame = gameRepository.save(new GameEntity(
				UUID.randomUUID(),
				user,
				request.userSide(),
				truncate(parsedGame.whitePlayer(), 150),
				truncate(parsedGame.blackPlayer(), 150),
				truncate(parsedGame.result(), 20),
				normalizedPgn,
				importHash,
				Instant.now(clock)
		));

		GameDtos.DeviationDto deviationDto = null;
		if (candidate != null) {
			GameDeviationEntity deviation = evaluateAndRecordDeviation(user, savedGame, candidate);
			deviationDto = GameDtos.DeviationDto.from(deviation);
		}

		return new GameDtos.GameDetailResponse(
				savedGame.getId(),
				false,
				savedGame.getWhitePlayer(),
				savedGame.getBlackPlayer(),
				savedGame.getResult(),
				savedGame.getUserSide().name(),
				savedGame.getPgnText(),
				savedGame.getCreatedAt(),
				deviationDto
		);
	}

	@Transactional(readOnly = true)
	public List<GameDtos.GameSummaryDto> listGames() {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		return gameRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId()).stream()
				.map(game -> {
					Optional<GameDeviationEntity> dev = deviationRepository.findByGameId(game.getId());
					return new GameDtos.GameSummaryDto(
							game.getId(),
							game.getWhitePlayer(),
							game.getBlackPlayer(),
							game.getResult(),
							game.getUserSide().name(),
							game.getCreatedAt(),
							dev.map(GameDeviationEntity::getSeverity).orElse(null),
							dev.map(GameDeviationEntity::getCentipawnLoss).orElse(null),
							dev.map(GameDeviationEntity::getPlayedMoveSan).orElse(null),
							dev.map(GameDeviationEntity::getPlyNumber).orElse(null),
							dev.map(d -> d.getRemediationCard() != null).orElse(false)
					);
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public GameDtos.GameDetailResponse getGame(UUID gameId) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		GameEntity game = gameRepository.findByIdAndUserId(gameId, user.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Partida no encontrada: " + gameId));

		GameDtos.DeviationDto deviationDto = deviationRepository.findByGameId(game.getId())
				.map(GameDtos.DeviationDto::from)
				.orElse(null);

		return new GameDtos.GameDetailResponse(
				game.getId(),
				false,
				game.getWhitePlayer(),
				game.getBlackPlayer(),
				game.getResult(),
				game.getUserSide().name(),
				game.getPgnText(),
				game.getCreatedAt(),
				deviationDto
		);
	}

	static DeviationSeverity classifySeverity(int centipawnLoss) {
		if (centipawnLoss < 30) {
			return DeviationSeverity.BOOK_ALTERNATIVE;
		}
		if (centipawnLoss < 100) {
			return DeviationSeverity.INACCURACY;
		}
		if (centipawnLoss < 250) {
			return DeviationSeverity.MISTAKE;
		}
		return DeviationSeverity.BLUNDER;
	}

	private DeviationCandidate findFirstDeviation(
			RepertoireEntity repertoire,
			PlayerSide userSide,
			ParsedPgnGame parsedGame) {

		for (ParsedPgnMove move : parsedGame.moves()) {
			Optional<RepertoireNodeEntity> nodeOpt = nodeRepository.findByRepertoireIdAndPositionKey(
					repertoire.getId(),
					move.positionKeyBefore()
			);
			if (nodeOpt.isEmpty()) {
				return null; // Salió de libro antes: no hay desviación del usuario
			}

			RepertoireNodeEntity node = nodeOpt.get();
			boolean isUserMove = move.sideToMove().name().equals(userSide.name());
			if (!isUserMove) {
				continue;
			}

			List<RepertoireEdgeEntity> outgoing = edgeRepository.findAllByFromNodeIdAndArchivedFalse(node.getId());
			if (outgoing.isEmpty()) {
				return null;
			}

			boolean inRepertoire = outgoing.stream()
					.anyMatch(edge -> edge.getMoveUci().equalsIgnoreCase(move.moveUci()));
			if (!inRepertoire) {
				return new DeviationCandidate(node, outgoing, move);
			}
		}
		return null;
	}

	private RepertoireEntity resolveRepertoire(ImportGameRequest request) {
		if (request.repertoireId() != null) {
			RepertoireEntity repertoire = repertoireRepository.findById(request.repertoireId())
					.orElseThrow(() -> new ResourceNotFoundException(
							"Repertorio no encontrado: " + request.repertoireId()));
			if (repertoire.getPlayerSide() != request.userSide()) {
				throw new IllegalArgumentException(
						"El repertorio " + request.repertoireId()
								+ " es para el bando " + repertoire.getPlayerSide()
								+ ", pero la partida se importa para " + request.userSide() + "."
				);
			}
			return repertoire;
		}
		return repertoireRepository.findFirstByPlayerSideAndArchivedFalse(request.userSide())
				.orElseThrow(() -> new IllegalArgumentException(
						"No existe repertorio configurado para el bando " + request.userSide() + "."
				));
	}

	private GameDeviationEntity evaluateAndRecordDeviation(
			AppUserEntity user,
			GameEntity game,
			DeviationCandidate candidate) {

		ParsedPgnMove move = candidate.move();
		EngineEvaluation beforeEval = engineService.evaluatePosition(move.fenBefore(), ANALYSIS_MOVETIME_MS);
		int evalBeforeCp = beforeEval.scoreCpFromSideToMove();

		int evalAfterCp;
		if (move.checkmate()) {
			evalAfterCp = 10000;
		} else if (move.stalemate()) {
			evalAfterCp = 0;
		} else {
			EngineEvaluation afterEval = engineService.evaluatePosition(move.fenAfter(), ANALYSIS_MOVETIME_MS);
			evalAfterCp = -afterEval.scoreCpFromSideToMove();
		}

		int centipawnLoss = Math.max(0, evalBeforeCp - evalAfterCp);
		DeviationSeverity severity = classifySeverity(centipawnLoss);

		long priorDeviationsAtNode = deviationRepository.countByGameUserIdAndRepertoireNodeId(
				user.getId(),
				candidate.node().getId()
		);
		boolean needsRemediation = (severity != DeviationSeverity.BOOK_ALTERNATIVE) || (priorDeviationsAtNode >= 1);

		LearningCardEntity remediationCard = null;
		if (needsRemediation) {
			remediationCard = trainingService.prioritizeForGameDiagnostic(user.getId(), candidate.node().getId());
		}

		List<AcceptedMove> expectedMoves = candidate.outgoingEdges().stream()
				.sorted(Comparator
						.comparing((RepertoireEdgeEntity e) -> e.getMoveRole() == MoveRole.MAINLINE ? 0 : 1)
						.thenComparing(RepertoireEdgeEntity::getMoveSan))
				.map(edge -> new AcceptedMove(
						edge.getMoveUci(),
						edge.getMoveSan(),
						edge.getMoveRole().name(),
						edge.getExplanation()
				))
				.toList();

		return deviationRepository.save(new GameDeviationEntity(
				UUID.randomUUID(),
				game,
				move.plyNumber(),
				candidate.node(),
				move.fenBefore(),
				expectedMoves,
				move.moveUci(),
				move.moveSan(),
				beforeEval.bestMoveUci(),
				evalBeforeCp,
				evalAfterCp,
				centipawnLoss,
				severity,
				remediationCard
		));
	}

	private String normalizePgnText(String pgn) {
		return pgn.trim().replace("\r\n", "\n").replace("\r", "\n");
	}

	private String sha256(String text) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 no disponible", ex);
		}
	}

	private String truncate(String value, int maxLen) {
		if (value == null) {
			return "";
		}
		return value.length() <= maxLen ? value : value.substring(0, maxLen);
	}

	private record DeviationCandidate(
			RepertoireNodeEntity node,
			List<RepertoireEdgeEntity> outgoingEdges,
			ParsedPgnMove move
	) {
	}
}