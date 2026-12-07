package com.chessplatform.cip.analysis.engine;

import com.chessplatform.cip.shared.config.AppProperties;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class UciEngineService implements EngineService {

	private static final Pattern SCORE_CP_PATTERN = Pattern.compile("\\bscore\\s+cp\\s+(-?\\d+)");
	private static final Pattern SCORE_MATE_PATTERN = Pattern.compile("\\bscore\\s+mate\\s+(-?\\d+)");
	private static final Pattern BESTMOVE_PATTERN = Pattern.compile("^bestmove\\s+(\\S+)");

	private final AppProperties properties;

	public UciEngineService(AppProperties properties) {
		this.properties = properties;
	}

	@Override
	public synchronized EngineCapabilities probeCapabilities() {
		String path = properties.stockfish().path();
		long timeoutMs = properties.stockfish().probeTimeoutMs();

		if (path == null || path.isBlank()) {
			return new EngineCapabilities(false, null, path, "STOCKFISH_PATH no configurado");
		}

		Process process = null;
		try {
			process = startProcess(path);
			Process activeProcess = process;
			CompletableFuture<String> probeFuture = CompletableFuture.supplyAsync(() -> {
				try (BufferedWriter writer = new BufferedWriter(
						new OutputStreamWriter(activeProcess.getOutputStream(), StandardCharsets.UTF_8));
					 BufferedReader reader = new BufferedReader(
							 new InputStreamReader(activeProcess.getInputStream(), StandardCharsets.UTF_8))) {

					String engineName = initializeUci(writer, reader);
					writer.write("quit\n");
					writer.flush();
					return engineName;
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});

			String engineName = probeFuture.get(timeoutMs, TimeUnit.MILLISECONDS);
			process.waitFor(1, TimeUnit.SECONDS);
			return new EngineCapabilities(true, engineName, path, null);
		} catch (Exception ex) {
			return new EngineCapabilities(false, null, path, ex.getMessage());
		} finally {
			destroyQuietly(process);
		}
	}

	@Override
	public synchronized EngineEvaluation evaluatePosition(String fen, int movetimeMs) {
		String path = properties.stockfish().path();
		if (path == null || path.isBlank()) {
			throw new EngineUnavailableException("STOCKFISH_PATH no configurado.");
		}

		long timeoutMs = Math.max(properties.stockfish().probeTimeoutMs(), movetimeMs + 4000L);
		Process process = null;

		try {
			process = startProcess(path);
			Process activeProcess = process;
			CompletableFuture<EngineEvaluation> evalFuture = CompletableFuture.supplyAsync(() -> {
				try (BufferedWriter writer = new BufferedWriter(
						new OutputStreamWriter(activeProcess.getOutputStream(), StandardCharsets.UTF_8));
					 BufferedReader reader = new BufferedReader(
							 new InputStreamReader(activeProcess.getInputStream(), StandardCharsets.UTF_8))) {

					initializeUci(writer, reader);

					writer.write("setoption name Threads value " + properties.stockfish().threads() + "\n");
					writer.write("setoption name Hash value " + properties.stockfish().hashMb() + "\n");
					writer.write("isready\n");
					writer.flush();
					waitForLine(reader, "readyok");

					writer.write("position fen " + fen + "\n");
					writer.write("go movetime " + movetimeMs + "\n");
					writer.flush();

					Integer lastExactScoreCp = null;
					Integer lastAnyScoreCp = null;
					String bestMoveUci = null;

					String line;
					while ((line = reader.readLine()) != null) {
						if (line.startsWith("info ") && line.contains(" score ")) {
							Integer parsed = parseScoreCp(line);
							if (parsed != null) {
								lastAnyScoreCp = parsed;
								if (!line.contains(" upperbound") && !line.contains(" lowerbound")) {
									lastExactScoreCp = parsed;
								}
							}
						}
						Matcher bestMatcher = BESTMOVE_PATTERN.matcher(line.trim());
						if (bestMatcher.find()) {
							bestMoveUci = bestMatcher.group(1);
							break;
						}
					}

					writer.write("quit\n");
					writer.flush();

					Integer finalScore = lastExactScoreCp != null ? lastExactScoreCp : lastAnyScoreCp;
					if (bestMoveUci == null || "(none)".equals(bestMoveUci) || finalScore == null) {
						throw new IllegalStateException("Stockfish no devolvió evaluación completa para FEN: " + fen);
					}
					return new EngineEvaluation(bestMoveUci.toLowerCase(), finalScore);
				} catch (Exception e) {
					throw new RuntimeException(e);
				}
			});

			EngineEvaluation result = evalFuture.get(timeoutMs, TimeUnit.MILLISECONDS);
			process.waitFor(1, TimeUnit.SECONDS);
			return result;
		} catch (TimeoutException ex) {
			destroyQuietly(process);
			throw new EngineUnavailableException(
					"Stockfish no respondió en " + timeoutMs + " ms. "
							+ "Causa probable: carga de NNUE en frío o binario incompatible con la arquitectura.", ex);
		} catch (Exception ex) {
			String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
			throw new EngineUnavailableException("Stockfish no disponible: " + msg, ex);
		} finally {
			destroyQuietly(process);
		}
	}

	static Integer parseScoreCp(String infoLine) {
		Matcher cpMatcher = SCORE_CP_PATTERN.matcher(infoLine);
		if (cpMatcher.find()) {
			return Integer.parseInt(cpMatcher.group(1));
		}
		Matcher mateMatcher = SCORE_MATE_PATTERN.matcher(infoLine);
		if (mateMatcher.find()) {
			int mateIn = Integer.parseInt(mateMatcher.group(1));
			if (mateIn > 0) {
				return 10000 - Math.abs(mateIn);
			}
			if (mateIn < 0) {
				return -(10000 - Math.abs(mateIn));
			}
			return 0;
		}
		return null;
	}

	private Process startProcess(String path) throws Exception {
		ProcessBuilder pb = new ProcessBuilder(path);
		pb.redirectErrorStream(true);
		return pb.start();
	}

	private String initializeUci(BufferedWriter writer, BufferedReader reader) throws Exception {
		writer.write("uci\n");
		writer.flush();

		String engineName = null;
		boolean uciOk = false;
		String line;
		while ((line = reader.readLine()) != null) {
			if (line.startsWith("id name ")) {
				engineName = line.substring("id name ".length()).trim();
			}
			if ("uciok".equals(line.trim())) {
				uciOk = true;
				break;
			}
		}
		if (!uciOk) {
			throw new IllegalStateException("El motor no respondió 'uciok'");
		}
		writer.write("isready\n");
		writer.flush();
		waitForLine(reader, "readyok");
		return engineName != null ? engineName : "Unknown UCI Engine";
	}

	private void waitForLine(BufferedReader reader, String expected) throws Exception {
		String line;
		while ((line = reader.readLine()) != null) {
			if (expected.equals(line.trim())) {
				return;
			}
		}
		throw new IllegalStateException("El motor cerró flujo antes de '" + expected + "'");
	}

	private void destroyQuietly(Process process) {
		if (process != null && process.isAlive()) {
			process.destroyForcibly();
		}
	}
}