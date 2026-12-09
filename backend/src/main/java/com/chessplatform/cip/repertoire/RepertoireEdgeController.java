package com.chessplatform.cip.repertoire;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class RepertoireEdgeController {

	private final RepertoireEdgeService edgeService;

	public RepertoireEdgeController(RepertoireEdgeService edgeService) {
		this.edgeService = edgeService;
	}

	@PostMapping("/repertoires/{id}/edges")
	@ResponseStatus(HttpStatus.CREATED)
	public RepertoireDtos.GraphEdgeDto addEdge(
			@PathVariable UUID id,
			@Valid @RequestBody RepertoireDtos.CreateEdgeRequest request) {
		return edgeService.addEdge(id, request);
	}

	@PatchMapping("/edges/{id}")
	public RepertoireDtos.GraphEdgeDto updateEdge(
			@PathVariable UUID id,
			@RequestBody RepertoireDtos.UpdateEdgeRequest request) {
		return edgeService.updateEdge(id, request);
	}

	@DeleteMapping("/edges/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void archiveEdge(@PathVariable UUID id) {
		edgeService.archiveEdge(id);
	}
}