package com.chessplatform.cip.chess;

public class InvalidChessDataException extends RuntimeException {

	public InvalidChessDataException(String message) {
		super(message);
	}

	public InvalidChessDataException(String message, Throwable cause) {
		super(message, cause);
	}
}