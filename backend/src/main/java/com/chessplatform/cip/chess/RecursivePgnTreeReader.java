package com.chessplatform.cip.chess;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class RecursivePgnTreeReader implements PgnTreeReader {

	private static final String STANDARD_START_FEN_PREFIX =
			"rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -";

	private static final Set<String> RESULT_TOKENS = Set.of("1-0", "0-1", "1/2-1/2", "*");

	private static final Map<String, String> SYMBOLIC_NAGS = Map.of(
			"!", "$1",
			"?", "$2",
			"!!", "$3",
			"??", "$4",
			"!?", "$5",
			"?!", "$6"
	);

	@Override
	public PgnTree read(String pgnText) {
		if (pgnText == null || pgnText.isBlank()) {
			throw new PgnParseException("EMPTY_PGN", "El texto PGN del repertorio no puede estar vacío.");
		}

		HeaderParseResult headerResult = parseHeaders(pgnText);
		validateStandardStart(headerResult.headers());

		String movetext = pgnText.substring(headerResult.movetextStartIndex());
		List<Token> tokens = tokenizeMovetext(movetext);

		TokenCursor cursor = new TokenCursor(tokens);
		MutableNode root = new MutableNode(null, 0, "Línea principal");
		parseSequence(cursor, root, "Línea principal", false);

		if (cursor.hasNext()) {
			Token leftover = cursor.peek();
			if (leftover.type() == TokenType.CLOSE_PAREN) {
				throw new PgnParseException("INVALID_PGN_SYNTAX", "Paréntesis ')' sin apertura previa.");
			}
		}

		if (root.children.isEmpty()) {
			throw new PgnParseException("EMPTY_PGN", "El PGN no contiene jugadas.");
		}

		List<PgnMoveNode> immutableRoots = root.children.stream()
				.map(MutableNode::freeze)
				.toList();

		return new PgnTree(Map.copyOf(headerResult.headers()), immutableRoots);
	}

	private void validateStandardStart(Map<String, String> headers) {
		String setup = headers.get("SetUp");
		String fen = headers.get("FEN");
		if ("1".equals(setup) || (fen != null && !fen.trim().startsWith(STANDARD_START_FEN_PREFIX))) {
			throw new PgnParseException(
					"NON_STANDARD_START",
					"No se soportan repertorios con posición inicial personalizada (cabeceras SetUp/FEN)."
			);
		}
	}

	private HeaderParseResult parseHeaders(String text) {
		Map<String, String> headers = new LinkedHashMap<>();
		int i = 0;
		int len = text.length();

		while (i < len) {
			while (i < len && Character.isWhitespace(text.charAt(i))) {
				i++;
			}
			if (i >= len) {
				break;
			}
			char ch = text.charAt(i);
			if (ch == ';') {
				while (i < len && text.charAt(i) != '\n') {
					i++;
				}
				continue;
			}
			if (ch == '[') {
				int tagEnd = findTagEnd(text, i);
				String rawTag = text.substring(i + 1, tagEnd).trim();
				parseHeaderTag(rawTag, headers);
				i = tagEnd + 1;
				continue;
			}
			break;
		}

		return new HeaderParseResult(headers, i);
	}

	private int findTagEnd(String text, int start) {
		boolean inQuotes = false;
		boolean escaped = false;
		for (int i = start + 1; i < text.length(); i++) {
			char c = text.charAt(i);
			if (escaped) {
				escaped = false;
				continue;
			}
			if (c == '\\' && inQuotes) {
				escaped = true;
				continue;
			}
			if (c == '"') {
				inQuotes = !inQuotes;
				continue;
			}
			if (c == ']' && !inQuotes) {
				return i;
			}
		}
		throw new PgnParseException("INVALID_PGN_SYNTAX", "Cabecera PGN '[' sin cerrar.");
	}

	private void parseHeaderTag(String rawTag, Map<String, String> headers) {
		int firstQuote = rawTag.indexOf('"');
		int lastQuote = rawTag.lastIndexOf('"');
		if (firstQuote <= 0 || lastQuote <= firstQuote) {
			throw new PgnParseException("INVALID_PGN_SYNTAX", "Cabecera PGN malformada: [" + rawTag + "]");
		}
		String key = rawTag.substring(0, firstQuote).trim();
		String value = rawTag.substring(firstQuote + 1, lastQuote)
				.replace("\\\"", "\"")
				.replace("\\\\", "\\");
		headers.put(key, value);
	}

	private List<Token> tokenizeMovetext(String text) {
		List<Token> tokens = new ArrayList<>();
		int i = 0;
		int len = text.length();

		while (i < len) {
			char c = text.charAt(i);

			if (Character.isWhitespace(c)) {
				i++;
				continue;
			}

			if (c == '(') {
				tokens.add(new Token(TokenType.OPEN_PAREN, "("));
				i++;
				continue;
			}

			if (c == ')') {
				tokens.add(new Token(TokenType.CLOSE_PAREN, ")"));
				i++;
				continue;
			}

			if (c == '{') {
				int close = text.indexOf('}', i + 1);
				if (close < 0) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "Comentario '{' sin cerrar.");
				}
				String comment = normalizeComment(text.substring(i + 1, close));
				if (!comment.isEmpty()) {
					tokens.add(new Token(TokenType.COMMENT, comment));
				}
				i = close + 1;
				continue;
			}

			if (c == ';') {
				int end = text.indexOf('\n', i + 1);
				if (end < 0) {
					end = len;
				}
				String comment = normalizeComment(text.substring(i + 1, end));
				if (!comment.isEmpty()) {
					tokens.add(new Token(TokenType.COMMENT, comment));
				}
				i = end;
				continue;
			}

			if (c == '$') {
				int j = i + 1;
				while (j < len && Character.isDigit(text.charAt(j))) {
					j++;
				}
				if (j == i + 1) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "NAG '$' inválido sin número.");
				}
				tokens.add(new Token(TokenType.NAG, text.substring(i, j)));
				i = j;
				continue;
			}

			int start = i;
			while (i < len) {
				char cur = text.charAt(i);
				if (Character.isWhitespace(cur) || cur == '(' || cur == ')' || cur == '{' || cur == '}' || cur == ';' || cur == '$') {
					break;
				}
				i++;
			}

			String word = text.substring(start, i);
			emitWordTokens(word, tokens);
		}

		return tokens;
	}

	private void emitWordTokens(String word, List<Token> tokens) {
		if (RESULT_TOKENS.contains(word)) {
			tokens.add(new Token(TokenType.RESULT, word));
			return;
		}
		if (word.equals("...") || word.matches("\\d+\\.+")) {
			tokens.add(new Token(TokenType.MOVE_NUMBER, word));
			return;
		}
		if (SYMBOLIC_NAGS.containsKey(word)) {
			tokens.add(new Token(TokenType.NAG, SYMBOLIC_NAGS.get(word)));
			return;
		}

		// Separa sufijos NAG pegados a la jugada SAN (ej. "e6!", "Bf4!?", "Qh5+!!")
		int suffixStart = word.length();
		while (suffixStart > 0 && (word.charAt(suffixStart - 1) == '!' || word.charAt(suffixStart - 1) == '?')) {
			suffixStart--;
		}

		if (suffixStart < word.length() && suffixStart > 0) {
			String sanPart = word.substring(0, suffixStart);
			String nagPart = word.substring(suffixStart);
			if (sanPart.matches("\\d+\\.+")) {
				tokens.add(new Token(TokenType.MOVE_NUMBER, sanPart));
			} else {
				tokens.add(new Token(TokenType.MOVE_SAN, sanPart));
			}
			String mapped = SYMBOLIC_NAGS.get(nagPart);
			if (mapped != null) {
				tokens.add(new Token(TokenType.NAG, mapped));
			}
			return;
		}

		tokens.add(new Token(TokenType.MOVE_SAN, word));
	}

	private void parseSequence(
			TokenCursor cursor,
			MutableNode sequenceParent,
			String pathLabel,
			boolean insideVariation) {

		MutableNode currentCursor = sequenceParent;
		MutableNode lastMove = null;
		List<String> pendingBefore = new ArrayList<>();
		boolean sawMoveNumberSinceLastMove = false;
		boolean sawVariationSinceLastMove = false;
		int variationCounter = 0;

		while (cursor.hasNext()) {
			Token token = cursor.peek();

			if (token.type() == TokenType.CLOSE_PAREN) {
				if (!insideVariation) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "Paréntesis ')' inesperado fuera de variante.");
				}
				return;
			}

			if (token.type() == TokenType.RESULT) {
				if (insideVariation) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "Resultado '" + token.value() + "' inesperado dentro de variante.");
				}
				cursor.next();
				return;
			}

			if (token.type() == TokenType.MOVE_NUMBER) {
				cursor.next();
				if (lastMove != null) {
					sawMoveNumberSinceLastMove = true;
				}
				continue;
			}

			if (token.type() == TokenType.COMMENT) {
				cursor.next();
				if (lastMove != null
						&& lastMove.commentAfter == null
						&& !sawMoveNumberSinceLastMove
						&& !sawVariationSinceLastMove) {
					lastMove.commentAfter = token.value();
				} else {
					pendingBefore.add(token.value());
				}
				continue;
			}

			if (token.type() == TokenType.NAG) {
				cursor.next();
				if (lastMove == null) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "NAG '" + token.value() + "' sin jugada previa.");
				}
				lastMove.nags.add(token.value());
				continue;
			}

			if (token.type() == TokenType.OPEN_PAREN) {
				cursor.next();
				if (lastMove == null || lastMove.parent == null) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "Variante '(' sin jugada previa a la que responder.");
				}
				variationCounter++;
				String subPath = insideVariation
						? pathLabel + "." + variationCounter
						: "Variante " + variationCounter;

				parseSequence(cursor, lastMove.parent, subPath, true);

				if (!cursor.hasNext() || cursor.next().type() != TokenType.CLOSE_PAREN) {
					throw new PgnParseException("INVALID_PGN_SYNTAX", "Paréntesis '(' sin cerrar en " + subPath + ".");
				}
				sawVariationSinceLastMove = true;
				continue;
			}

			if (token.type() == TokenType.MOVE_SAN) {
				cursor.next();
				String commentBefore = pendingBefore.isEmpty() ? null : String.join(" ", pendingBefore);
				pendingBefore.clear();

				MutableNode node = new MutableNode(
						token.value(),
						currentCursor.plyNumber + 1,
						pathLabel
				);
				node.parent = currentCursor;
				node.commentBefore = commentBefore;
				currentCursor.children.add(node);

				currentCursor = node;
				lastMove = node;
				sawMoveNumberSinceLastMove = false;
				sawVariationSinceLastMove = false;
			}
		}

		if (insideVariation) {
			throw new PgnParseException("INVALID_PGN_SYNTAX", "Paréntesis '(' sin cerrar en " + pathLabel + ".");
		}
	}

	private String normalizeComment(String raw) {
		return raw.replaceAll("\\s+", " ").trim();
	}

	private record HeaderParseResult(Map<String, String> headers, int movetextStartIndex) {
	}

	private enum TokenType {
		OPEN_PAREN,
		CLOSE_PAREN,
		COMMENT,
		NAG,
		MOVE_NUMBER,
		MOVE_SAN,
		RESULT
	}

	private record Token(TokenType type, String value) {
	}

	private static final class TokenCursor {
		private final List<Token> tokens;
		private int index = 0;

		private TokenCursor(List<Token> tokens) {
			this.tokens = tokens;
		}

		boolean hasNext() {
			return index < tokens.size();
		}

		Token peek() {
			return tokens.get(index);
		}

		Token next() {
			return tokens.get(index++);
		}
	}

	private static final class MutableNode {
		final String san;
		final int plyNumber;
		final String variationPath;
		MutableNode parent;
		String commentBefore;
		String commentAfter;
		final List<String> nags = new ArrayList<>();
		final List<MutableNode> children = new ArrayList<>();

		private MutableNode(String san, int plyNumber, String variationPath) {
			this.san = san;
			this.plyNumber = plyNumber;
			this.variationPath = variationPath;
		}

		PgnMoveNode freeze() {
			return new PgnMoveNode(
					san,
					plyNumber,
					variationPath,
					commentBefore,
					commentAfter,
					List.copyOf(nags),
					children.stream().map(MutableNode::freeze).toList()
			);
		}
	}
}