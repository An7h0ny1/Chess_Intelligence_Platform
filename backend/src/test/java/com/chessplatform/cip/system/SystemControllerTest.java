package com.chessplatform.cip.system;

import com.chessplatform.cip.analysis.engine.EngineCapabilities;
import com.chessplatform.cip.analysis.engine.EngineService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SystemController.class)
class SystemControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private EngineService engineService;

	@MockitoBean
	private Clock clock;

	@Test
	void shouldReturnUpWhenDatabaseAndStockfishAreAvailable() throws Exception {
		when(clock.instant()).thenReturn(Instant.parse("2026-12-06T12:00:00Z"));
		when(clock.getZone()).thenReturn(ZoneOffset.UTC);
		when(jdbcTemplate.queryForObject("SELECT version()", String.class))
				.thenReturn("PostgreSQL 18.7");
		when(engineService.probeCapabilities())
				.thenReturn(new EngineCapabilities(true, "Stockfish 19", "/usr/local/bin/stockfish", null));

		mockMvc.perform(get("/api/v1/system/capabilities"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.database.connected").value(true))
				.andExpect(jsonPath("$.stockfish.available").value(true))
				.andExpect(jsonPath("$.stockfish.name").value("Stockfish 19"));
	}
}