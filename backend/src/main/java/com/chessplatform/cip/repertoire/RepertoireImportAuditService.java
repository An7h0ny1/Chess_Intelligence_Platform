package com.chessplatform.cip.repertoire;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RepertoireImportAuditService {

	private final RepertoireRepository repertoireRepository;
	private final RepertoireImportRepository importRepository;
	private final Clock clock;

	public RepertoireImportAuditService(
			RepertoireRepository repertoireRepository,
			RepertoireImportRepository importRepository,
			Clock clock) {
		this.repertoireRepository = repertoireRepository;
		this.importRepository = importRepository;
		this.clock = clock;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void recordFailure(UUID repertoireId, String filename, ImportMode mode, List<String> errors) {
		RepertoireEntity rep = repertoireRepository.findById(repertoireId).orElse(null);
		if (rep == null) {
			return;
		}
		importRepository.save(new RepertoireImportEntity(
				UUID.randomUUID(),
				rep,
				filename,
				mode,
				ImportStatus.FAILED,
				0,
				0,
				List.of(),
				errors,
				Instant.now(clock)
		));
	}
}