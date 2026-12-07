package com.chessplatform.cip.chess;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.game.Game;
import com.github.bhlangonijr.chesslib.move.Move;
import com.github.bhlangonijr.chesslib.move.MoveList;
import com.github.bhlangonijr.chesslib.pgn.PgnIterator;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Service
public class ChessService {

	public String initialFen() {
		return new Board().getFen();
	}

	public ChessSide sideToMove(String fen) {
		Board board = loadBoard(fen);
		return toChessSide(board.getSideToMove());
	}

	public String normalizeFen(String fen) {
		return loadBoard(fen).getFen();
	}

	public String canonicalPositionKey(String fen) {
		Board board = loadBoard(fen);
		return computePositionKey(board);
	}

	public List<ChessMove> legalMoves(String fen) {
		Board board = loadBoard(fen);
		List<Move> legalMoves = board.legalMoves();
		List<ChessMove> result = new ArrayList<>(legalMoves.size());
		for (Move move : legalMoves) {
			result.add(new ChessMove(toUci(move), computeSan(board, legalMoves, move)));
		}
		return result;
	}

	public boolean isMoveLegal(String fen, String moveUci) {
		if (moveUci == null || moveUci.isBlank()) {
			return false;
		}
		Board board = loadBoard(fen);
		String target = moveUci.trim().toLowerCase(Locale.ROOT);
		return findLegalMoveByUci(board, target) != null;
	}

	public AppliedMoveResult applyUciMove(String fen, String moveUci) {
		if (moveUci == null || moveUci.isBlank()) {
			throw new InvalidChessDataException("La jugada UCI no puede estar vacía.");
		}
		Board board = loadBoard(fen);
		String fenBefore = board.getFen();
		String normalizedUci = moveUci.trim().toLowerCase(Locale.ROOT);

		List<Move> legalMoves = board.legalMoves();
		Move legalMove = findLegalMoveByUci(legalMoves, normalizedUci);
		if (legalMove == null) {
			throw new InvalidChessDataException("Jugada ilegal '" + moveUci + "' para la posición actual.");
		}

		String san = computeSan(board, legalMoves, legalMove);
		board.doMove(legalMove);

		return new AppliedMoveResult(
				normalizedUci,
				san,
				fenBefore,
				board.getFen(),
				computePositionKey(board),
				board.isMated(),
				board.isStaleMate()
		);
	}

	public AppliedMoveResult applySanMove(String fen, String moveSan) {
		if (moveSan == null || moveSan.isBlank()) {
			throw new InvalidChessDataException("La jugada SAN no puede estar vacía.");
		}
		Board board = loadBoard(fen);
		String fenBefore = board.getFen();
		List<Move> legalMoves = board.legalMoves();

		String requested = normalizeSanInput(moveSan);
		String requestedNoCheck = stripCheckMarkers(requested);

		Move matchedMove = null;
		String matchedCanonicalSan = null;

		for (Move candidate : legalMoves) {
			String candidateSan = computeSan(board, legalMoves, candidate);
			if (candidateSan.equals(requested)) {
				matchedMove = candidate;
				matchedCanonicalSan = candidateSan;
				break;
			}
		}

		if (matchedMove == null) {
			List<Move> fallbackMatches = new ArrayList<>();
			String fallbackSan = null;
			for (Move candidate : legalMoves) {
				String candidateSan = computeSan(board, legalMoves, candidate);
				if (stripCheckMarkers(candidateSan).equals(requestedNoCheck)) {
					fallbackMatches.add(candidate);
					fallbackSan = candidateSan;
				}
			}
			if (fallbackMatches.size() == 1) {
				matchedMove = fallbackMatches.getFirst();
				matchedCanonicalSan = fallbackSan;
			}
		}

		if (matchedMove == null) {
			throw new InvalidChessDataException("Jugada SAN inválida o ilegal: '" + moveSan + "'.");
		}

		String uci = toUci(matchedMove);
		board.doMove(matchedMove);

		return new AppliedMoveResult(
				uci,
				matchedCanonicalSan,
				fenBefore,
				board.getFen(),
				computePositionKey(board),
				board.isMated(),
				board.isStaleMate()
		);
	}

	public ParsedPgnGame parseSinglePgn(String pgnText) {
		List<ParsedPgnGame> games = parsePgn(pgnText);
		if (games.size() != 1) {
			throw new InvalidChessDataException(
					"Se esperaba exactamente 1 partida PGN, pero se encontraron " + games.size() + "."
			);
		}
		return games.getFirst();
	}

	public List<ParsedPgnGame> parsePgn(String pgnText) {
		if (pgnText == null || pgnText.isBlank()) {
			throw new InvalidChessDataException("El texto PGN no puede estar vacío.");
		}

		List<String> lines = Arrays.asList(pgnText.trim().split("\\R"));
		List<ParsedPgnGame> parsedGames = new ArrayList<>();

		try (PgnIterator iterator = new PgnIterator(lines)) {
			for (Game game : iterator) {
				if (game == null || game.getHalfMoves() == null || game.getHalfMoves().isEmpty()) {
					continue;
				}
				parsedGames.add(replayAndValidateGame(game));
			}
		} catch (InvalidChessDataException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new InvalidChessDataException("No se pudo procesar el archivo PGN: " + ex.getMessage(), ex);
		}

		if (parsedGames.isEmpty()) {
			throw new InvalidChessDataException("El PGN no contiene ninguna partida válida con movimientos.");
		}
		return parsedGames;
	}

	private ParsedPgnGame replayAndValidateGame(Game game) {
		Board board = new Board();
		if (game.getFen() != null && !game.getFen().isBlank()) {
			loadBoardInto(board, game.getFen());
		}
		String startFen = board.getFen();

		MoveList halfMoves = game.getHalfMoves();
		List<ParsedPgnMove> moves = new ArrayList<>(halfMoves.size());

		int ply = 0;
		for (Move rawMove : halfMoves) {
			ply++;
			String fenBefore = board.getFen();
			String positionKeyBefore = computePositionKey(board);
			ChessSide sideToMove = toChessSide(board.getSideToMove());

			List<Move> legalMoves = board.legalMoves();
			String uci = toUci(rawMove);
			Move legalMove = findLegalMoveByUci(legalMoves, uci);
			if (legalMove == null) {
				throw new InvalidChessDataException(
						"El PGN contiene una jugada ilegal en el ply " + ply + ": " + uci
				);
			}

			String san = computeSan(board, legalMoves, legalMove);
			board.doMove(legalMove);

			moves.add(new ParsedPgnMove(
					ply,
					sideToMove,
					uci,
					san,
					fenBefore,
					positionKeyBefore,
					board.getFen(),
					computePositionKey(board),
					board.isMated(),
					board.isStaleMate()
			));
		}

		String white = game.getWhitePlayer() != null && game.getWhitePlayer().getName() != null
				? game.getWhitePlayer().getName()
				: "Unknown";
		String black = game.getBlackPlayer() != null && game.getBlackPlayer().getName() != null
				? game.getBlackPlayer().getName()
				: "Unknown";
		String result = game.getResult() != null ? game.getResult().getDescription() : "*";

		return new ParsedPgnGame(white, black, result, startFen, List.copyOf(moves));
	}

	private Board loadBoard(String fen) {
		if (fen == null || fen.isBlank()) {
			throw new InvalidChessDataException("El FEN no puede estar vacío.");
		}
		Board board = new Board();
		loadBoardInto(board, fen);
		return board;
	}

	private void loadBoardInto(Board board, String fen) {
		try {
			board.loadFromFen(fen.trim());
		} catch (RuntimeException ex) {
			throw new InvalidChessDataException("FEN inválido: " + fen, ex);
		}
	}

	private Move findLegalMoveByUci(Board board, String uciLower) {
		return findLegalMoveByUci(board.legalMoves(), uciLower);
	}

	private Move findLegalMoveByUci(List<Move> legalMoves, String uciLower) {
		for (Move candidate : legalMoves) {
			if (toUci(candidate).equals(uciLower)) {
				return candidate;
			}
		}
		return null;
	}

	private String toUci(Move move) {
		return move.toString().toLowerCase(Locale.ROOT);
	}

	private String computeSan(Board board, List<Move> legalMoves, Move move) {
		char[][] grid = parseBoardGrid(board.getFen());
		String uci = toUci(move);
		String from = uci.substring(0, 2);
		String to = uci.substring(2, 4);
		String promo = uci.length() == 5 ? uci.substring(4, 5) : "";

		char piece = pieceAt(grid, from);
		char pieceUpper = Character.toUpperCase(piece);

		StringBuilder san = new StringBuilder();

		if (pieceUpper == 'K' && Math.abs(from.charAt(0) - to.charAt(0)) == 2) {
			san.append(to.charAt(0) > from.charAt(0) ? "O-O" : "O-O-O");
		} else {
			boolean isPawn = (pieceUpper == 'P');
			boolean targetOccupied = pieceAt(grid, to) != '.';
			boolean isCapture = targetOccupied || (isPawn && from.charAt(0) != to.charAt(0));

			if (isPawn) {
				if (isCapture) {
					san.append(from.charAt(0)).append('x');
				}
			} else {
				san.append(pieceUpper);
				san.append(computeDisambiguation(grid, legalMoves, uci, from, to, piece));
				if (isCapture) {
					san.append('x');
				}
			}

			san.append(to);

			if (!promo.isEmpty()) {
				san.append('=').append(promo.toUpperCase(Locale.ROOT));
			}
		}

		board.doMove(move);
		if (board.isMated()) {
			san.append('#');
		} else if (board.isKingAttacked()) {
			san.append('+');
		}
		board.undoMove();

		return san.toString();
	}

	private String computeDisambiguation(
			char[][] grid,
			List<Move> legalMoves,
			String currentUci,
			String from,
			String to,
			char piece) {

		boolean anyOtherSameToAndPiece = false;
		boolean sameFileExists = false;
		boolean sameRankExists = false;

		for (Move other : legalMoves) {
			String otherUci = toUci(other);
			if (otherUci.equals(currentUci)) {
				continue;
			}
			String otherFrom = otherUci.substring(0, 2);
			String otherTo = otherUci.substring(2, 4);
			if (!otherTo.equals(to)) {
				continue;
			}
			if (pieceAt(grid, otherFrom) != piece) {
				continue;
			}
			anyOtherSameToAndPiece = true;
			if (otherFrom.charAt(0) == from.charAt(0)) {
				sameFileExists = true;
			}
			if (otherFrom.charAt(1) == from.charAt(1)) {
				sameRankExists = true;
			}
		}

		if (!anyOtherSameToAndPiece) {
			return "";
		}
		if (!sameFileExists) {
			return String.valueOf(from.charAt(0));
		}
		if (!sameRankExists) {
			return String.valueOf(from.charAt(1));
		}
		return from;
	}

	private char[][] parseBoardGrid(String fen) {
		String boardPart = fen.trim().split("\\s+")[0];
		String[] ranks = boardPart.split("/");
		char[][] grid = new char[8][8];
		for (int i = 0; i < 8; i++) {
			int rankIdx = 7 - i;
			int fileIdx = 0;
			String row = ranks[i];
			for (int j = 0; j < row.length(); j++) {
				char c = row.charAt(j);
				if (Character.isDigit(c)) {
					int empty = c - '0';
					for (int k = 0; k < empty; k++) {
						grid[rankIdx][fileIdx++] = '.';
					}
				} else {
					grid[rankIdx][fileIdx++] = c;
				}
			}
		}
		return grid;
	}

	private char pieceAt(char[][] grid, String square) {
		int fileIdx = square.charAt(0) - 'a';
		int rankIdx = square.charAt(1) - '1';
		return grid[rankIdx][fileIdx];
	}

	private String normalizeSanInput(String moveSan) {
		String s = moveSan.trim();
		if (s.startsWith("0-0-0")) {
			s = "O-O-O" + s.substring(5);
		} else if (s.startsWith("0-0")) {
			s = "O-O" + s.substring(3);
		}
		return s;
	}

	private String stripCheckMarkers(String san) {
		int end = san.length();
		while (end > 0 && (san.charAt(end - 1) == '+' || san.charAt(end - 1) == '#')) {
			end--;
		}
		return san.substring(0, end);
	}

	private String computePositionKey(Board board) {
		String[] parts = board.getFen().trim().split("\\s+");
		if (parts.length < 4) {
			throw new InvalidChessDataException("FEN malformado generado internamente: " + board.getFen());
		}

		String epField = parts[3];
		if (!"-".equals(epField)) {
			String epLower = epField.toLowerCase(Locale.ROOT);
			boolean hasLegalEnPassantCapture = hasLegalEnPassantCapture(board, epLower);
			epField = hasLegalEnPassantCapture ? epLower : "-";
		}

		return parts[0] + " " + parts[1] + " " + parts[2] + " " + epField;
	}

	private boolean hasLegalEnPassantCapture(Board board, String epSquareLower) {
		for (Move move : board.legalMoves()) {
			String uci = toUci(move);
			if (uci.length() < 4 || !uci.substring(2, 4).equals(epSquareLower)) {
				continue;
			}
			Square fromSquare = Square.valueOf(uci.substring(0, 2).toUpperCase(Locale.ROOT));
			Piece piece = board.getPiece(fromSquare);
			boolean isPawn = (piece == Piece.WHITE_PAWN || piece == Piece.BLACK_PAWN);
			boolean isDiagonal = uci.charAt(0) != uci.charAt(2);
			if (isPawn && isDiagonal) {
				return true;
			}
		}
		return false;
	}

	private ChessSide toChessSide(Side side) {
		return side == Side.WHITE ? ChessSide.WHITE : ChessSide.BLACK;
	}
}