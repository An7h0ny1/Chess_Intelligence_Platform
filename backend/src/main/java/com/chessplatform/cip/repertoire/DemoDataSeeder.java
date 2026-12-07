package com.chessplatform.cip.repertoire;

import com.chessplatform.cip.identity.AppUserEntity;
import com.chessplatform.cip.identity.AppUserRepository;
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

	public DemoDataSeeder(
			AppUserRepository userRepository,
			RepertoireRepository repertoireRepository,
			RepertoireImportService importService,
			JsonMapper jsonMapper,
			Clock clock) {
		this.userRepository = userRepository;
		this.repertoireRepository = repertoireRepository;
		this.importService = importService;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		seedDemoUser();
		seedDefaultRepertoire();
	}

	private void seedDemoUser() {
		if (userRepository.findFirstByDemoTrue().isEmpty()) {
			userRepository.save(new AppUserEntity(
					UUID.randomUUID(),
					"demo",
					true,
					Instant.now(clock)
			));
			log.info("Usuario demo creado.");
		}
	}

	private void seedDefaultRepertoire() {
		ClassPathResource resource = new ClassPathResource("repertoires/londres-mini.json");
		RepertoireDefinition definition;
		try (InputStream is = resource.getInputStream()) {
			definition = jsonMapper.readValue(is, RepertoireDefinition.class);
		} catch (Exception ex) {
			throw new IllegalStateException("No se pudo leer repertoires/londres-mini.json", ex);
		}

		if (repertoireRepository.findByName(definition.name()).isEmpty()) {
			RepertoireEntity created = importService.importRepertoire(definition);
			log.info("Repertorio '{}' sembrado correctamente.", created.getName());
		}
	}
}