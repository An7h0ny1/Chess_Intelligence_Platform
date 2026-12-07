package com.chessplatform.cip.analysis.engine;

public record EngineCapabilities(
		boolean available,
		String engineName,
		String configuredPath,
		String error
) {
}