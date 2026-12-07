package com.chessplatform.cip.system;

import java.time.Instant;

public record SystemCapabilitiesResponse(
		String status,
		DatabaseCapabilities database,
		StockfishCapabilities stockfish,
		Instant timestamp
) {
	public record DatabaseCapabilities(boolean connected, String product, String version, String error) {
	}

	public record StockfishCapabilities(boolean available, String name, String configuredPath, String error) {
	}
}