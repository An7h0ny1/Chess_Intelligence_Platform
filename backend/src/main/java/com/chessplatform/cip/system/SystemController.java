package com.chessplatform.cip.system;

import com.chessplatform.cip.analysis.engine.EngineCapabilities;
import com.chessplatform.cip.analysis.engine.EngineService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1/system")
public class SystemController {

	private final JdbcTemplate jdbcTemplate;
	private final EngineService engineService;
	private final Clock clock;

	public SystemController(JdbcTemplate jdbcTemplate, EngineService engineService, Clock clock) {
		this.jdbcTemplate = jdbcTemplate;
		this.engineService = engineService;
		this.clock = clock;
	}

	@GetMapping("/capabilities")
	public SystemCapabilitiesResponse getCapabilities() {
		SystemCapabilitiesResponse.DatabaseCapabilities db = checkDatabase();
		EngineCapabilities sf = engineService.probeCapabilities();

		SystemCapabilitiesResponse.StockfishCapabilities sfResponse =
				new SystemCapabilitiesResponse.StockfishCapabilities(
						sf.available(),
						sf.engineName(),
						sf.configuredPath(),
						sf.error()
				);

		String overallStatus = (db.connected() && sfResponse.available()) ? "UP" : "DEGRADED";
		return new SystemCapabilitiesResponse(overallStatus, db, sfResponse, Instant.now(clock));
	}

	private SystemCapabilitiesResponse.DatabaseCapabilities checkDatabase() {
		try {
			String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
			return new SystemCapabilitiesResponse.DatabaseCapabilities(true, "PostgreSQL", version, null);
		} catch (Exception ex) {
			return new SystemCapabilitiesResponse.DatabaseCapabilities(false, "PostgreSQL", null, ex.getMessage());
		}
	}
}