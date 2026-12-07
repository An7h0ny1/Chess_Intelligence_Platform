package com.chessplatform.cip.chess;

public enum ChessSide {
	WHITE,
	BLACK;

	public ChessSide opposite() {
		return this == WHITE ? BLACK : WHITE;
	}
}