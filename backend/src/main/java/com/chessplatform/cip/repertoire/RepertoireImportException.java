package com.chessplatform.cip.repertoire;

import java.util.List;

public class RepertoireImportException extends RuntimeException {

	private final String errorCode;
	private final List<String> errors;

	public RepertoireImportException(String errorCode, String message, List<String> errors) {
		super(message);
		this.errorCode = errorCode;
		this.errors = errors;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public List<String> getErrors() {
		return errors;
	}
}