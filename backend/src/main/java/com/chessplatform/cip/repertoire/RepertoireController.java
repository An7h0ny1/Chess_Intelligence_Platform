package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.shared.web.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/repertoires")
public class RepertoireController {

	private final RepertoireRepository repertoireRepository;
	private final RepertoireNodeRepository nodeRepository;
	private final RepertoireEdgeRepository edgeRepository;
	private final RepertoireImportService importService;
	private final CurrentUserProvider currentUserProvider;
	private final Clock clock;
	private final RepertoireGraphService graphService;

	public RepertoireController(
			RepertoireRepository repertoireRepository,
			RepertoireNodeRepository nodeRepository,
			RepertoireEdgeRepository edgeRepository,
			RepertoireImportService importService,
			CurrentUserProvider currentUserProvider,
			Clock clock,
			RepertoireGraphService graphService) {
		this.repertoireRepository = repertoireRepository;
		this.nodeRepository = nodeRepository;
		this.edgeRepository = edgeRepository;
		this.importService = importService;
		this.currentUserProvider = currentUserProvider;
		this.clock = clock;
		this.graphService = graphService;
	}

	@PostMapping
	public RepertoireDtos.RepertoireSummary createRepertoire(
			@Valid @RequestBody RepertoireDtos.CreateRepertoireRequest request) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		RepertoireEntity created = repertoireRepository.save(new RepertoireEntity(
				UUID.randomUUID(),
				request.name().trim(),
				request.description(),
				request.playerSide(),
				user,
				null,
				1,
				false,
				Instant.now(clock)
		));
		return toSummary(created, user);
	}

	@GetMapping
	public List<RepertoireDtos.RepertoireSummary> listRepertoires() {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		return repertoireRepository.findAllByArchivedFalseOrderByCreatedAtAsc().stream()
				.map(r -> toSummary(r, user))
				.toList();
	}

	@GetMapping("/{id}")
	public RepertoireDtos.RepertoireSummary getRepertoire(@PathVariable UUID id) {
		AppUserEntity user = currentUserProvider.getCurrentUser();
		RepertoireEntity rep = repertoireRepository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Repertorio no encontrado: " + id));
		return toSummary(rep, user);
	}

	@PostMapping(path = "/{id}/import-pgn", consumes = MediaType.APPLICATION_JSON_VALUE)
	public RepertoireDtos.ImportReportResponse importPgnJson(
			@PathVariable UUID id,
			@Valid @RequestBody RepertoireDtos.ImportPgnRequest request) {
		return importService.importPgnIntoRepertoire(
				id,
				request.pgn(),
				request.mode(),
				Boolean.TRUE.equals(request.overwriteText()),
				request.filename()
		);
	}

	@PostMapping(path = "/{id}/import-pgn", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public RepertoireDtos.ImportReportResponse importPgnFile(
			@PathVariable UUID id,
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "mode", defaultValue = "MERGE") ImportMode mode,
			@RequestParam(value = "overwriteText", defaultValue = "false") boolean overwriteText) throws IOException {
		String pgnText = new String(file.getBytes(), StandardCharsets.UTF_8);
		return importService.importPgnIntoRepertoire(
				id,
				pgnText,
				mode,
				overwriteText,
				file.getOriginalFilename()
		);
	}

	private RepertoireDtos.RepertoireSummary toSummary(RepertoireEntity rep, AppUserEntity user) {
		boolean editable = rep.getOwnerUser() != null && rep.getOwnerUser().getId().equals(user.getId());
		return new RepertoireDtos.RepertoireSummary(
				rep.getId(),
				rep.getName(),
				rep.getDescription(),
				rep.getPlayerSide(),
				rep.getContentVersion(),
				editable,
				nodeRepository.countByRepertoireId(rep.getId()),
				edgeRepository.countByFromNodeRepertoireIdAndArchivedFalse(rep.getId()),
				rep.getCreatedAt()
		);
	}

	@GetMapping("/{id}/graph")
	public RepertoireDtos.RepertoireGraphResponse getGraph(
			@PathVariable UUID id,
			@RequestParam(value = "maxDepth", required = false) Integer maxDepth) {
		if (maxDepth != null && maxDepth < 0) {
			throw new IllegalArgumentException("maxDepth no puede ser negativo.");
		}
		return graphService.getGraph(id, maxDepth);
	}
}