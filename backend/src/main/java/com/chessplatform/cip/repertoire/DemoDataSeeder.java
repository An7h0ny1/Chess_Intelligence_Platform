package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.AppUserRepository;
import com.chessplatform.cip.training.TrainingSetupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Component
public class DemoDataSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
	private static final String DEMO_REPERTOIRE_NAME = "Londres mini";

	private final AppUserRepository userRepository;
	private final RepertoireRepository repertoireRepository;
	private final RepertoireImportService importService;
	private final TrainingSetupService trainingSetupService;
	private final Clock clock;

	public DemoDataSeeder(
			AppUserRepository userRepository,
			RepertoireRepository repertoireRepository,
			RepertoireImportService importService,
			TrainingSetupService trainingSetupService,
			Clock clock) {
		this.userRepository = userRepository;
		this.repertoireRepository = repertoireRepository;
		this.importService = importService;
		this.trainingSetupService = trainingSetupService;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		AppUserEntity demoUser = seedDemoUser();
		RepertoireEntity londres = seedDefaultRepertoire(demoUser);
		trainingSetupService.generateExercisesAndEnrollUser(londres, demoUser);
	}

	private AppUserEntity seedDemoUser() {
		return userRepository.findFirstByDemoTrue()
				.orElseGet(() -> {
					AppUserEntity created = userRepository.save(new AppUserEntity(
							UUID.randomUUID(),
							"demo",
							true,
							Instant.now(clock)
					));
					log.info("Usuario demo creado.");
					return created;
				});
	}

	private RepertoireEntity seedDefaultRepertoire(AppUserEntity demoUser) {
		return repertoireRepository.findByName(DEMO_REPERTOIRE_NAME)
				.orElseGet(() -> {
					try {
						String pgn = new ClassPathResource("repertoires/londres-mini.pgn")
								.getContentAsString(StandardCharsets.UTF_8);
						RepertoireEntity created = importService.createAndImportPgn(
								DEMO_REPERTOIRE_NAME,
								PlayerSide.WHITE,
								"Repertorio base del Sistema Londres sembrado desde PGN.",
								demoUser,
								pgn,
								"londres-mini.pgn",
								false
						);
						log.info("Repertorio '{}' sembrado desde PGN correctamente.", created.getName());
						return created;
					} catch (Exception ex) {
						throw new IllegalStateException("No se pudo sembrar repertoires/londres-mini.pgn", ex);
					}
				});
	}
}