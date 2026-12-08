package com.chessplatform.cip.training;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
}