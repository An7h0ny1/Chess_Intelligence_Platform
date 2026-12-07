package com.chessplatform.cip.analysis;

import com.chessplatform.cip.repertoire.RepertoireNodeEntity;
import com.chessplatform.cip.training.AcceptedMove;
import com.chessplatform.cip.training.LearningCardEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "game_deviation")
public class GameDeviationEntity {

	@Id
	private UUID id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "game_id", nullable = false, unique = true)
	private GameEntity game;

	@Column(name = "ply_number", nullable = false)
	private int plyNumber;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "repertoire_node_id", nullable = false)
	private RepertoireNodeEntity repertoireNode;

	@Column(name = "fen_before", nullable = false, columnDefinition = "text")
	private String fenBefore;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "expected_moves", nullable = false, columnDefinition = "jsonb")
	private List<AcceptedMove> expectedMoves;

	@Column(name = "played_move_uci", nullable = false, length = 5)
	private String playedMoveUci;

	@Column(name = "played_move_san", nullable = false, length = 16)
	private String playedMoveSan;

	@Column(name = "engine_best_uci", nullable = false, length = 5)
	private String engineBestUci;

	@Column(name = "eval_before_cp", nullable = false)
	private int evalBeforeCp;

	@Column(name = "eval_after_cp", nullable = false)
	private int evalAfterCp;

	@Column(name = "centipawn_loss", nullable = false)
	private int centipawnLoss;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private DeviationSeverity severity;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "remediation_card_id")
	private LearningCardEntity remediationCard;

	protected GameDeviationEntity() {
	}

	public GameDeviationEntity(
			UUID id,
			GameEntity game,
			int plyNumber,
			RepertoireNodeEntity repertoireNode,
			String fenBefore,
			List<AcceptedMove> expectedMoves,
			String playedMoveUci,
			String playedMoveSan,
			String engineBestUci,
			int evalBeforeCp,
			int evalAfterCp,
			int centipawnLoss,
			DeviationSeverity severity,
			LearningCardEntity remediationCard) {
		this.id = id;
		this.game = game;
		this.plyNumber = plyNumber;
		this.repertoireNode = repertoireNode;
		this.fenBefore = fenBefore;
		this.expectedMoves = expectedMoves;
		this.playedMoveUci = playedMoveUci;
		this.playedMoveSan = playedMoveSan;
		this.engineBestUci = engineBestUci;
		this.evalBeforeCp = evalBeforeCp;
		this.evalAfterCp = evalAfterCp;
		this.centipawnLoss = centipawnLoss;
		this.severity = severity;
		this.remediationCard = remediationCard;
	}

	public UUID getId() {
		return id;
	}

	public GameEntity getGame() {
		return game;
	}

	public int getPlyNumber() {
		return plyNumber;
	}

	public RepertoireNodeEntity getRepertoireNode() {
		return repertoireNode;
	}

	public String getFenBefore() {
		return fenBefore;
	}

	public List<AcceptedMove> getExpectedMoves() {
		return expectedMoves;
	}

	public String getPlayedMoveUci() {
		return playedMoveUci;
	}

	public String getPlayedMoveSan() {
		return playedMoveSan;
	}

	public String getEngineBestUci() {
		return engineBestUci;
	}

	public int getEvalBeforeCp() {
		return evalBeforeCp;
	}

	public int getEvalAfterCp() {
		return evalAfterCp;
	}

	public int getCentipawnLoss() {
		return centipawnLoss;
	}

	public DeviationSeverity getSeverity() {
		return severity;
	}

	public LearningCardEntity getRemediationCard() {
		return remediationCard;
	}
}