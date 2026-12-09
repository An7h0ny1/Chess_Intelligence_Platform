package com.chessplatform.cip.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.chessplatform.cip.analysis.engine.EngineUnavailableException;
import com.chessplatform.cip.chess.InvalidChessDataException;
import com.chessplatform.cip.chess.PgnParseException;
import com.chessplatform.cip.repertoire.RepertoireImportException;

import java.net.URI;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(
			MethodArgumentNotValidException ex,
			HttpHeaders headers,
			HttpStatusCode status,
			WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.UNPROCESSABLE_ENTITY,
				"La solicitud contiene campos inválidos."
		);
		problem.setTitle("Validation Error");
		problem.setType(URI.create("https://cip.local/errors/validation"));
		return createResponseEntity(problem, headers, HttpStatus.UNPROCESSABLE_ENTITY, request);
	}

	@ExceptionHandler(IllegalArgumentException.class)
	public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.UNPROCESSABLE_ENTITY,
				ex.getMessage()
		);
		problem.setTitle("Domain Validation Error");
		problem.setType(URI.create("https://cip.local/errors/domain-validation"));
		return problem;
	}
	@ExceptionHandler(InvalidChessDataException.class)
	public ProblemDetail handleInvalidChessData(InvalidChessDataException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.UNPROCESSABLE_ENTITY,
				ex.getMessage()
		);
		problem.setTitle("Invalid Chess Data");
		problem.setType(URI.create("https://cip.local/errors/invalid-chess-data"));
		if (ex.getMessage() != null && ex.getMessage().startsWith("Jugada ilegal")) {
			problem.setProperty("errorCode", "ILLEGAL_MOVE");
		}
		return problem;
	}

	@ExceptionHandler(PgnParseException.class)
	public ProblemDetail handlePgnParse(PgnParseException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.UNPROCESSABLE_ENTITY,
				ex.getMessage()
		);
		problem.setTitle("Invalid PGN");
		problem.setType(URI.create("https://cip.local/errors/invalid-pgn"));
		problem.setProperty("errorCode", ex.getErrorCode());
		return problem;
	}

	@ExceptionHandler(ResourceNotFoundException.class)
	public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.NOT_FOUND,
				ex.getMessage()
		);
		problem.setTitle("Resource Not Found");
		problem.setType(URI.create("https://cip.local/errors/not-found"));
		return problem;
	}

	@ExceptionHandler(EngineUnavailableException.class)
	public ProblemDetail handleEngineUnavailable(EngineUnavailableException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.SERVICE_UNAVAILABLE,
				ex.getMessage()
		);
		problem.setTitle("Chess Engine Unavailable");
		problem.setType(URI.create("https://cip.local/errors/engine-unavailable"));
		return problem;
	}

	@ExceptionHandler(RepertoireImportException.class)
	public ProblemDetail handleRepertoireImport(RepertoireImportException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.UNPROCESSABLE_ENTITY,
				ex.getMessage()
		);
		problem.setTitle("Repertoire Import Error");
		problem.setType(URI.create("https://cip.local/errors/repertoire-import"));
		problem.setProperty("errorCode", ex.getErrorCode());
		problem.setProperty("errors", ex.getErrors());
		return problem;
	}

	@ExceptionHandler(Exception.class)
	public ProblemDetail handleUnexpected(Exception ex) {
		log.error("Error inesperado no controlado", ex);
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(
				HttpStatus.INTERNAL_SERVER_ERROR,
				"Error interno inesperado."
		);
		problem.setTitle("Internal Server Error");
		problem.setType(URI.create("https://cip.local/errors/internal"));
		return problem;
	}
}