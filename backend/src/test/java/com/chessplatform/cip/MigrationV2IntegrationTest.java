package com.chessplatform.cip;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class MigrationV2IntegrationTest {

	@Container
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

	@Test
	void shouldMigrateLiveFase1DataToV2WithoutLosingCardsOrReviews() throws Exception {
		// Aplicar solo V1__fase1.sql
		Flyway flywayV1 = Flyway.configure()
				.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
				.locations("classpath:db/migration")
				.target("1")
				.load();
		flywayV1.migrate();

		// Sembrar datos reales de Fase 1 por SQL directo
		try (Connection conn = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
			 Statement st = conn.createStatement()) {

			st.execute("""
				INSERT INTO app_user (id, username, is_demo, created_at)
				VALUES ('00000000-0000-0000-0000-000000000001', 'demo', TRUE, NOW());

				INSERT INTO repertoire (id, name, player_side, created_at)
				VALUES ('00000000-0000-0000-0000-000000000010', 'Londres V1', 'WHITE', NOW());

				INSERT INTO repertoire_node (id, repertoire_id, position_key, canonical_fen, is_user_turn) VALUES
				('00000000-0000-0000-0000-000000000100', '00000000-0000-0000-0000-000000000010',
				 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -',
				 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1', TRUE),
				('00000000-0000-0000-0000-000000000101', '00000000-0000-0000-0000-000000000010',
				 'rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR b KQkq -',
				 'rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR b KQkq d3 0 1', FALSE),
				('00000000-0000-0000-0000-000000000102', '00000000-0000-0000-0000-000000000010',
				 'rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq -',
				 'rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq d6 0 2', TRUE);

				INSERT INTO repertoire_edge (id, from_node_id, to_node_id, move_uci, move_san, move_role) VALUES
				('00000000-0000-0000-0000-000000000200',
				 '00000000-0000-0000-0000-000000000100', '00000000-0000-0000-0000-000000000101',
				 'd2d4', 'd4', 'MAINLINE'),
				('00000000-0000-0000-0000-000000000201',
				 '00000000-0000-0000-0000-000000000101', '00000000-0000-0000-0000-000000000102',
				 'd7d5', 'd5', 'MAINLINE');

				INSERT INTO training_exercise (id, repertoire_node_id, fen, accepted_moves, explanation, is_archived) VALUES
				('00000000-0000-0000-0000-000000000300', '00000000-0000-0000-0000-000000000100',
				 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1',
				 '[{"moveUci":"d2d4","moveSan":"d4","moveRole":"MAINLINE","explanation":"Centro"}]'::jsonb,
				 'Apertura', FALSE),
				('00000000-0000-0000-0000-000000000301', '00000000-0000-0000-0000-000000000102',
				 'rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq d6 0 2',
				 '[{"moveUci":"c1f4","moveSan":"Bf4","moveRole":"MAINLINE","explanation":null},{"moveUci":"g1f3","moveSan":"Nf3","moveRole":"ALTERNATIVE","explanation":null}]'::jsonb,
				 'Desarrollo', FALSE);

				INSERT INTO learning_card (id, user_id, exercise_id, fsrs_state, step, stability, difficulty, due_at, desired_retention, origin_type, priority_boost)
				VALUES ('00000000-0000-0000-0000-000000000400',
				        '00000000-0000-0000-0000-000000000001',
				        '00000000-0000-0000-0000-000000000300',
				        'REVIEW', NULL, 16.5, 3.2, NOW() + INTERVAL '5 days', 0.90, 'REPERTOIRE', 0);

				INSERT INTO review (id, learning_card_id, rating, submitted_move_uci, was_accepted, hints_used, duration_ms, reviewed_at, fsrs_snapshot)
				VALUES ('00000000-0000-0000-0000-000000000500',
				        '00000000-0000-0000-0000-000000000400',
				        'EASY', 'd2d4', TRUE, 0, 1200, NOW(), '{"state":"REVIEW"}'::jsonb);
				""");
		}

		// Migrar a V2__nucleo.sql
		Flyway flywayV2 = Flyway.configure()
				.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
				.locations("classpath:db/migration")
				.target("2")
				.load();
		flywayV2.migrate();

		// Verificar conteos, backfill y tarjetas intactas
		try (Connection conn = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
			 Statement st = conn.createStatement()) {

			assertEquals(3, queryInt(st, "SELECT COUNT(*) FROM position"));
			assertEquals(3, queryInt(st, "SELECT COUNT(*) FROM repertoire_node WHERE position_id IS NOT NULL"));
			assertEquals(1, queryInt(st, "SELECT COUNT(*) FROM repertoire_node WHERE is_root = TRUE"));
			assertEquals(1, queryInt(st, "SELECT COUNT(*) FROM repertoire WHERE owner_user_id = '00000000-0000-0000-0000-000000000001'"));
			assertEquals(3, queryInt(st, "SELECT COUNT(*) FROM exercise_accepted_move"));
			assertEquals(2, queryInt(st, "SELECT COUNT(*) FROM exercise_accepted_move WHERE acceptance_type = 'PRIMARY'"));
			assertEquals(1, queryInt(st, "SELECT COUNT(*) FROM exercise_accepted_move WHERE acceptance_type = 'ALTERNATIVE'"));
			assertEquals(1, queryInt(st, "SELECT COUNT(*) FROM learning_card WHERE fsrs_state = 'REVIEW' AND stability = 16.5"));
			assertEquals(1, queryInt(st, "SELECT COUNT(*) FROM review"));
		}
	}

	private int queryInt(Statement st, String sql) throws Exception {
		try (ResultSet rs = st.executeQuery(sql)) {
			rs.next();
			return rs.getInt(1);
		}
	}
}