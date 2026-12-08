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
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Component
public class DemoDataSeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

	private final AppUserRepository userRepository;
	private final RepertoireRepository repertoireRepository;
	private final RepertoireImportService importService;
	private final JsonMapper jsonMapper;
	private final Clock clock;
	private final TrainingSetupService trainingSetupService;

	public DemoDataSeeder(
			AppUserRepository userRepository,
			RepertoireRepository repertoireRepository,
			RepertoireImportService importService,
			JsonMapper jsonMapper,
			Clock clock,
			TrainingSetupService trainingSetupService) {
		this.userRepository = userRepository;
		this.repertoireRepository = repertoireRepository;
		this.importService = importService;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
		this.trainingSetupService = trainingSetupService;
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
					AppUserEntity demoUser = new AppUserEntity(
							UUID.randomUUID(),
							"demo",
							true,
							Instant.now(clock)
					);
					return userRepository.save(demoUser);
				});
	}

	private RepertoireEntity seedDefaultRepertoire(AppUserEntity demoUser) {
		ClassPathResource resource = new ClassPathResource("repertoires/londres-mini.json");
		RepertoireDefinition definition;
		try (InputStream is = resource.getInputStream()) {
			definition = jsonMapper.readValue(is, RepertoireDefinition.class);
		} catch (Exception ex) {
			throw new IllegalStateException("No se pudo leer repertoires/londres-mini.json", ex);
		}

		return repertoireRepository.findByName(definition.name())
				.orElseGet(() -> {
					RepertoireEntity created = importService.importRepertoire(definition, demoUser);
					log.info("Repertorio '{}' sembrado correctamente.", created.getName());
					return created;
				});
	}
}