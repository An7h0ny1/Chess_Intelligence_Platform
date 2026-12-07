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

@Service
public class UciEngineService implements EngineService {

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
			ProcessBuilder pb = new ProcessBuilder(path);
			pb.redirectErrorStream(true);
			process = pb.start();

			Process activeProcess = process;
			CompletableFuture<String> probeFuture = CompletableFuture.supplyAsync(() -> {
				try (BufferedWriter writer = new BufferedWriter(
						new OutputStreamWriter(activeProcess.getOutputStream(), StandardCharsets.UTF_8));
					 BufferedReader reader = new BufferedReader(
							 new InputStreamReader(activeProcess.getInputStream(), StandardCharsets.UTF_8))) {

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

					boolean readyOk = false;
					while ((line = reader.readLine()) != null) {
						if ("readyok".equals(line.trim())) {
							readyOk = true;
							break;
						}
					}
					if (!readyOk) {
						throw new IllegalStateException("El motor no respondió 'readyok'");
					}

					writer.write("quit\n");
					writer.flush();
					return engineName != null ? engineName : "Unknown UCI Engine";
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
			if (process != null && process.isAlive()) {
				process.destroyForcibly();
			}
		}
	}
}