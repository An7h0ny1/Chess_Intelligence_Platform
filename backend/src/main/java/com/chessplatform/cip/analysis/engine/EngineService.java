package com.chessplatform.cip.analysis.engine;

public interface EngineService {
	EngineCapabilities probeCapabilities();
	EngineEvaluation evaluatePosition(String fen, int movetimeMs);
}