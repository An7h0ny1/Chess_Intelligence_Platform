package com.chessplatform.cip.analysis;

import jakarta.validation.Valid;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/games")
public class GameController {

	private final GameAnalysisService analysisService;

	public GameController(GameAnalysisService analysisService) {
		this.analysisService = analysisService;
	}

	@PostMapping("/import")
	public GameDtos.GameDetailResponse importGame(@Valid @RequestBody ImportGameRequest request) {
		return analysisService.importAndAnalyze(request);
	}

	@GetMapping
	public List<GameDtos.GameSummaryDto> listGames() {
		return analysisService.listGames();
	}

	@GetMapping("/{id}")
	public GameDtos.GameDetailResponse getGame(@PathVariable UUID id) {
		return analysisService.getGame(id);
	}

	@GetMapping("/samples")
	public List<GameDtos.SampleGameDto> getSampleGames() throws IOException {
		return List.of(
				new GameDtos.SampleGameDto(
						"demo-mistake",
						"Ejemplo 1 — Error táctico fuera de repertorio",
						"Las blancas omiten 3. e3 y juegan 3. g4?? perdiendo un peón.",
						"WHITE",
						readResource("demo-games/londres-mistake.pgn")
				),
				new GameDtos.SampleGameDto(
						"demo-alternative",
						"Ejemplo 2 — Alternativa sólida de libro",
						"Las blancas transponen con 3. Nf3 en lugar de 3. e3 sin perder ventaja.",
						"WHITE",
						readResource("demo-games/londres-book-alternative.pgn")
				)
		);
	}

	private String readResource(String path) throws IOException {
		return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
	}
}