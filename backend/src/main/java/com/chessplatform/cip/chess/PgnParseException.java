package com.chessplatform.cip.chess;

public class PgnParseException extends InvalidChessDataException {

	private final String errorCode;

	public PgnParseException(String errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public String getErrorCode() {
		return errorCode;
	}
}