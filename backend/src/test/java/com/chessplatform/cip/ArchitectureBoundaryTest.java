package com.chessplatform.cip;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureBoundaryTest {

	@Test
	void onlyChessPackageMayImportChesslib() throws IOException {
		Path baseDir = Path.of("src/main/java/com/chessplatform/cip");
		assertTrue(Files.isDirectory(baseDir), "No se encontró el directorio fuente: " + baseDir);

		Path chessDir = baseDir.resolve("chess");
		List<Path> violations;

		try (Stream<Path> files = Files.walk(baseDir)) {
			violations = files
					.filter(p -> p.toString().endsWith(".java"))
					.filter(p -> !p.startsWith(chessDir))
					.filter(p -> {
						try {
							return Files.readString(p).contains("com.github.bhlangonijr.chesslib");
						} catch (IOException e) {
							throw new RuntimeException(e);
						}
					})
					.toList();
		}

		assertTrue(
				violations.isEmpty(),
				"Solo el paquete 'chess' puede importar Chesslib. Violaciones: " + violations
		);
	}
}