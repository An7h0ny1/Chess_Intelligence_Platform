package com.chessplatform.cip.training;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/training")
public class TrainingController {

	private final TrainingService trainingService;

	public TrainingController(TrainingService trainingService) {
		this.trainingService = trainingService;
	}

	@GetMapping("/queue")
	public TrainingQueueResponse getQueue() {
		return trainingService.getDueQueue();
	}

	@PostMapping("/exercises/{exerciseId}/attempt")
	public AttemptResponse submitAttempt(
			@PathVariable UUID exerciseId,
			@Valid @RequestBody SubmitAttemptRequest request) {
		return trainingService.submitAttempt(exerciseId, request);
	}

    @PostMapping("/queue/pull-upcoming")
	public TrainingQueueResponse pullUpcoming() {
		return trainingService.pullUpcomingCards(5);
	}

	@PostMapping("/exercises/{exerciseId}/accepted-moves")
	@ResponseStatus(HttpStatus.CREATED)
	public List<AcceptedMove> addAcceptedMove(
			@PathVariable UUID exerciseId,
			@Valid @RequestBody AddAcceptedMoveRequest request) {
		return trainingService.addAcceptedMove(exerciseId, request);
	}
}