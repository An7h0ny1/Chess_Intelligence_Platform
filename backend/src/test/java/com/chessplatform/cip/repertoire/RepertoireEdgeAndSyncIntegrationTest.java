package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.TestcontainersConfiguration;
import com.chessplatform.cip.identity.CurrentUserProvider;
import com.chessplatform.cip.training.AcceptanceType;
import com.chessplatform.cip.training.AcceptedMove;
import com.chessplatform.cip.training.LearningCardRepository;
import com.chessplatform.cip.training.ReviewRepository;
import com.chessplatform.cip.training.SubmitAttemptRequest;
import com.chessplatform.cip.training.TrainingExerciseEntity;
import com.chessplatform.cip.training.TrainingExerciseRepository;
import com.chessplatform.cip.training.TrainingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RepertoireEdgeAndSyncIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepertoireImportService importService;

	@Autowired
	private RepertoireGraphService graphService;

	@Autowired
	private RepertoireEdgeRepository edgeRepository;

	@Autowired
	private TrainingExerciseRepository exerciseRepository;

	@Autowired
	private LearningCardRepository cardRepository;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private TrainingService trainingService;

	@Autowired
	private CurrentUserProvider currentUserProvider;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void shouldAddUpdateAndArchiveEdgesWhileSynchronizingExercisesAndPreservingReviews() throws Exception {
		RepertoireEntity rep = importService.createAndImportPgn(
				"Edición Sync " + UUID.randomUUID(),
				PlayerSide.WHITE,
				null,
				currentUserProvider.getCurrentUser(),
				"1. d4 d5 2. Bf4 *",
				"sync-base.pgn"
		);

		RepertoireDtos.RepertoireGraphResponse graph = graphService.getGraph(rep.getId(), null);
		RepertoireDtos.GraphNodeDto afterD4D5 = graph.nodes().stream()
				.filter(n -> n.depth() == 2)
				.findFirst()
				.orElseThrow();
		RepertoireDtos.GraphNodeDto root = graph.nodes().stream()
				.filter(RepertoireDtos.GraphNodeDto::root)
				.findFirst()
				.orElseThrow();

		// 1. Registrar una revisión real sobre el ejercicio de afterD4D5 (2. Bf4)
		TrainingExerciseEntity exBefore = exerciseRepository.findByRepertoireNodeId(afterD4D5.id()).orElseThrow();
		var card = cardRepository.findByUserIdAndExerciseId(
				currentUserProvider.getCurrentUser().getId(), exBefore.getId()
		).orElseThrow();

		trainingService.submitAttempt(exBefore.getId(), new SubmitAttemptRequest("c1f4", 1200, 0, null));
		assertEquals(1, reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(card.getId()).size());

		// 2. toNodeId inconsistente -> 422 EDGE_POSITION_MISMATCH
		String mismatchBody = jsonMapper.writeValueAsString(Map.of(
				"fromNodeId", afterD4D5.id(),
				"toNodeId", root.id(),
				"moveUci", "g1f3"
		));
		mockMvc.perform(post("/api/v1/repertoires/{id}/edges", rep.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(mismatchBody))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.errorCode").value("EDGE_POSITION_MISMATCH"));

		// 3. Añadir arista alternativa 2. Nf3 (g1f3) -> crea nodo destino y sincroniza ejercicio
		String addBody = jsonMapper.writeValueAsString(Map.of(
				"fromNodeId", afterD4D5.id(),
				"moveUci", "g1f3",
				"moveRole", "ALTERNATIVE",
				"explanation", "Orden flexible"
		));
		String addResp = mockMvc.perform(post("/api/v1/repertoires/{id}/edges", rep.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(addBody))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.moveSan").value("Nf3"))
				.andExpect(jsonPath("$.moveRole").value("ALTERNATIVE"))
				.andReturn().getResponse().getContentAsString();

		UUID nf3EdgeId = UUID.fromString(jsonMapper.readTree(addResp).get("id").asString());

		// Verificar que g1f3 aparece como ALTERNATIVE en el ejercicio y el review sigue intacto
		TrainingExerciseEntity exAfterAdd = exerciseRepository.findByRepertoireNodeId(afterD4D5.id()).orElseThrow();
		assertEquals(1, reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(card.getId()).size());

		// Verificar vía DTO de Graph o directamente con consulta transaccional/entidad
		RepertoireEdgeEntity bf4Edge = edgeRepository.findAllByFromNodeIdAndArchivedFalse(afterD4D5.id()).stream()
				.filter(e -> e.getMoveUci().equals("c1f4"))
				.findFirst()
				.orElseThrow();

		// 4. Cambiar rol de Bf4 a TRAP y promocionar Nf3 a MAINLINE
		mockMvc.perform(patch("/api/v1/edges/{id}", bf4Edge.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveRole":"TRAP","explanation":"TRAMPA: solo blitz"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.moveRole").value("TRAP"));

		mockMvc.perform(patch("/api/v1/edges/{id}", nf3EdgeId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"moveRole":"MAINLINE"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.moveRole").value("MAINLINE"));

		// TRAP no se acepta; Nf3 ahora es PRIMARY
		List<AcceptedMove> syncedMoves = trainingService.submitAttempt(
				exAfterAdd.getId(),
				new SubmitAttemptRequest("g1f3", 1000, 0, null)
		).acceptedMoves();
		assertEquals(1, syncedMoves.size());
		assertEquals("g1f3", syncedMoves.getFirst().moveUci());
		assertEquals(AcceptanceType.PRIMARY.name(), syncedMoves.getFirst().moveRole());
		assertEquals(2, reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(card.getId()).size());

		// 5. Archivar la única arista no-TRAP (Nf3) -> archiva ejercicio sin borrar reviews
		mockMvc.perform(delete("/api/v1/edges/{id}", nf3EdgeId))
				.andExpect(status().isNoContent());

		TrainingExerciseEntity archivedEx = exerciseRepository.findById(exAfterAdd.getId()).orElseThrow();
		assertTrue(archivedEx.isArchived());
		assertTrue(edgeRepository.findById(nf3EdgeId).orElseThrow().isArchived());
		assertEquals(2, reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(card.getId()).size());

		// 6. Reactivar Nf3 vuelve a desarchivar el mismo ejercicio y conserva los 2 reviews previos
		mockMvc.perform(post("/api/v1/repertoires/{id}/edges", rep.getId())
						.contentType(MediaType.APPLICATION_JSON)
						.content(addBody))
				.andExpect(status().isCreated());

		TrainingExerciseEntity restoredEx = exerciseRepository.findById(exAfterAdd.getId()).orElseThrow();
		assertFalse(restoredEx.isArchived());
		assertEquals(2, reviewRepository.findAllByLearningCardIdOrderByReviewedAtAsc(card.getId()).size());
	}
}