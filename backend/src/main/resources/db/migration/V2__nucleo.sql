-- 1. Tabla maestra de posiciones compartidas
CREATE TABLE position (
    id UUID PRIMARY KEY,
    position_key VARCHAR(120) NOT NULL UNIQUE,
    canonical_fen TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

INSERT INTO position (id, position_key, canonical_fen, created_at)
SELECT DISTINCT ON (rn.position_key)
    gen_random_uuid(),
    rn.position_key,
    rn.canonical_fen,
    NOW()
FROM repertoire_node rn
ORDER BY rn.position_key, rn.id;

-- 2. Evolución de repertoire (dueño / curso / versión / archivado)
ALTER TABLE repertoire
    ADD COLUMN description TEXT,
    ADD COLUMN owner_user_id UUID REFERENCES app_user(id),
    ADD COLUMN course_id UUID,
    ADD COLUMN content_version INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN is_archived BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE repertoire
SET owner_user_id = (
    SELECT id FROM app_user WHERE is_demo = TRUE ORDER BY created_at ASC LIMIT 1
)
WHERE owner_user_id IS NULL AND course_id IS NULL;

ALTER TABLE repertoire
    ADD CONSTRAINT chk_repertoire_owner_or_course
    CHECK (owner_user_id IS NOT NULL OR course_id IS NOT NULL);

-- 3. Evolución de repertoire_node enlazando position_id e is_root
ALTER TABLE repertoire_node
    ADD COLUMN position_id UUID REFERENCES position(id),
    ADD COLUMN title VARCHAR(200),
    ADD COLUMN explanation TEXT,
    ADD COLUMN learning_objective TEXT,
    ADD COLUMN is_root BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE repertoire_node rn
SET position_id = p.id
FROM position p
WHERE p.position_key = rn.position_key;

UPDATE repertoire_node
SET is_root = TRUE
WHERE position_key = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -';

ALTER TABLE repertoire_node
    ALTER COLUMN position_id SET NOT NULL;

ALTER TABLE repertoire_node
    ADD CONSTRAINT uq_repertoire_node_repertoire_position UNIQUE (repertoire_id, position_id);

CREATE UNIQUE INDEX uq_repertoire_one_root
    ON repertoire_node (repertoire_id)
    WHERE is_root = TRUE;

-- 4. Evolución de repertoire_edge (admite TRAP, priority, nags JSONB, is_archived)
DO $$
DECLARE
    c_name TEXT;
BEGIN
    SELECT con.conname INTO c_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    WHERE rel.relname = 'repertoire_edge'
      AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) LIKE '%move_role%';
    IF c_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE repertoire_edge DROP CONSTRAINT %I', c_name);
    END IF;
END $$;

ALTER TABLE repertoire_edge
    ADD CONSTRAINT chk_repertoire_edge_role
    CHECK (move_role IN ('MAINLINE', 'ALTERNATIVE', 'TRAP'));

ALTER TABLE repertoire_edge
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN nags JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN is_archived BOOLEAN NOT NULL DEFAULT FALSE;

-- 5. Tabla normalizada exercise_accepted_move + evolución de training_exercise
CREATE TABLE exercise_accepted_move (
    id UUID PRIMARY KEY,
    exercise_id UUID NOT NULL REFERENCES training_exercise(id),
    move_uci VARCHAR(5) NOT NULL,
    move_san VARCHAR(16) NOT NULL,
    acceptance_type VARCHAR(20) NOT NULL CHECK (acceptance_type IN ('PRIMARY', 'ALTERNATIVE', 'ENGINE_EQUAL')),
    explanation TEXT,
    CONSTRAINT uq_exercise_accepted_move UNIQUE (exercise_id, move_uci)
);

INSERT INTO exercise_accepted_move (id, exercise_id, move_uci, move_san, acceptance_type, explanation)
SELECT
    gen_random_uuid(),
    te.id,
    elem->>'moveUci',
    COALESCE(elem->>'moveSan', elem->>'moveUci'),
    CASE
        WHEN elem->>'moveRole' = 'MAINLINE' THEN 'PRIMARY'
        ELSE 'ALTERNATIVE'
    END,
    elem->>'explanation'
FROM training_exercise te
CROSS JOIN LATERAL jsonb_array_elements(te.accepted_moves) AS elem
ON CONFLICT (exercise_id, move_uci) DO NOTHING;

ALTER TABLE training_exercise
    ADD COLUMN position_id UUID REFERENCES position(id),
    ADD COLUMN source_type VARCHAR(30) NOT NULL DEFAULT 'REPERTOIRE'
        CHECK (source_type IN ('REPERTOIRE', 'CONCEPTUAL', 'GAME_REMEDIATION')),
    ADD COLUMN exercise_type VARCHAR(40) NOT NULL DEFAULT 'FIND_REPERTOIRE_MOVE'
        CHECK (exercise_type IN ('FIND_REPERTOIRE_MOVE')),
    ADD COLUMN difficulty INTEGER NOT NULL DEFAULT 1
        CHECK (difficulty BETWEEN 1 AND 5);

UPDATE training_exercise te
SET position_id = rn.position_id
FROM repertoire_node rn
WHERE rn.id = te.repertoire_node_id;

ALTER TABLE training_exercise
    ALTER COLUMN position_id SET NOT NULL;

ALTER TABLE training_exercise
    DROP COLUMN accepted_moves;

-- 6. Tabla de auditoría de importaciones PGN
CREATE TABLE repertoire_import (
    id UUID PRIMARY KEY,
    repertoire_id UUID NOT NULL REFERENCES repertoire(id),
    filename VARCHAR(255),
    mode VARCHAR(20) NOT NULL CHECK (mode IN ('MERGE', 'REPLACE')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    nodes_created INTEGER NOT NULL DEFAULT 0,
    edges_created INTEGER NOT NULL DEFAULT 0,
    warnings JSONB NOT NULL DEFAULT '[]'::jsonb,
    errors JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL
);

-- 7. Verificación de integridad de backfill
DO $$
DECLARE
    null_nodes INTEGER;
    null_exercises INTEGER;
    ex_count INTEGER;
    ex_with_moves INTEGER;
BEGIN
    SELECT COUNT(*) INTO null_nodes FROM repertoire_node WHERE position_id IS NULL;
    IF null_nodes > 0 THEN
        RAISE EXCEPTION 'Migración V2 abortada: % nodos sin position_id', null_nodes;
    END IF;

    SELECT COUNT(*) INTO null_exercises FROM training_exercise WHERE position_id IS NULL;
    IF null_exercises > 0 THEN
        RAISE EXCEPTION 'Migración V2 abortada: % ejercicios sin position_id', null_exercises;
    END IF;

    SELECT COUNT(*) INTO ex_count FROM training_exercise;
    SELECT COUNT(DISTINCT exercise_id) INTO ex_with_moves FROM exercise_accepted_move;
    IF ex_count <> ex_with_moves THEN
        RAISE EXCEPTION 'Migración V2 abortada: ejercicios (%) != ejercicios con movimientos aceptados (%)', ex_count, ex_with_moves;
    END IF;
END $$;