package com.chessplatform.cip.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cip")
public record AppProperties(StockfishProperties stockfish) {

	public record StockfishProperties(
			String path,
			int threads,
			int hashMb,
			long probeTimeoutMs
	) {
	}
}