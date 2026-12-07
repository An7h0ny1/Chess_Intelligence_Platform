CREATE TABLE app_user (
    id UUID PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    is_demo BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE repertoire (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE,
    player_side VARCHAR(10) NOT NULL CHECK (player_side IN ('WHITE', 'BLACK')),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE repertoire_node (
    id UUID PRIMARY KEY,
    repertoire_id UUID NOT NULL REFERENCES repertoire(id),
    position_key VARCHAR(120) NOT NULL,
    canonical_fen TEXT NOT NULL,
    is_user_turn BOOLEAN NOT NULL,
    CONSTRAINT uq_repertoire_node_position UNIQUE (repertoire_id, position_key)
);

CREATE INDEX idx_repertoire_node_lookup
    ON repertoire_node (repertoire_id, position_key);

CREATE TABLE repertoire_edge (
    id UUID PRIMARY KEY,
    from_node_id UUID NOT NULL REFERENCES repertoire_node(id),
    to_node_id UUID NOT NULL REFERENCES repertoire_node(id),
    move_uci VARCHAR(5) NOT NULL,
    move_san VARCHAR(16) NOT NULL,
    move_role VARCHAR(20) NOT NULL CHECK (move_role IN ('MAINLINE', 'ALTERNATIVE')),
    explanation TEXT,
    CONSTRAINT uq_edge_from_move UNIQUE (from_node_id, move_uci),
    CONSTRAINT chk_edge_no_self_loop CHECK (from_node_id <> to_node_id)
);

CREATE TABLE training_exercise (
    id UUID PRIMARY KEY,
    repertoire_node_id UUID NOT NULL UNIQUE REFERENCES repertoire_node(id),
    fen TEXT NOT NULL,
    accepted_moves JSONB NOT NULL,
    explanation TEXT,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE learning_card (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id),
    exercise_id UUID NOT NULL REFERENCES training_exercise(id),
    fsrs_state VARCHAR(20) NOT NULL CHECK (fsrs_state IN ('LEARNING', 'REVIEW', 'RELEARNING')),
    step INTEGER,
    stability DOUBLE PRECISION,
    difficulty DOUBLE PRECISION,
    due_at TIMESTAMPTZ NOT NULL,
    last_review_at TIMESTAMPTZ,
    desired_retention DOUBLE PRECISION NOT NULL DEFAULT 0.90,
    origin_type VARCHAR(30) NOT NULL CHECK (origin_type IN ('REPERTOIRE', 'GAME_DIAGNOSTIC')),
    priority_boost INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_learning_card_user_exercise UNIQUE (user_id, exercise_id)
);

CREATE INDEX idx_learning_card_queue
    ON learning_card (user_id, priority_boost DESC, due_at ASC);

CREATE TABLE review (
    id UUID PRIMARY KEY,
    learning_card_id UUID NOT NULL REFERENCES learning_card(id) ON DELETE RESTRICT,
    rating VARCHAR(10) NOT NULL CHECK (rating IN ('AGAIN', 'HARD', 'GOOD', 'EASY')),
    submitted_move_uci VARCHAR(5) NOT NULL,
    was_accepted BOOLEAN NOT NULL,
    hints_used INTEGER NOT NULL DEFAULT 0,
    duration_ms INTEGER NOT NULL,
    reviewed_at TIMESTAMPTZ NOT NULL,
    fsrs_snapshot JSONB NOT NULL
);

CREATE TABLE game (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES app_user(id),
    user_side VARCHAR(10) NOT NULL CHECK (user_side IN ('WHITE', 'BLACK')),
    white_player VARCHAR(150) NOT NULL,
    black_player VARCHAR(150) NOT NULL,
    result VARCHAR(20) NOT NULL,
    pgn_text TEXT NOT NULL,
    import_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_game_user_hash UNIQUE (user_id, import_hash)
);

CREATE TABLE game_deviation (
    id UUID PRIMARY KEY,
    game_id UUID NOT NULL UNIQUE REFERENCES game(id),
    ply_number INTEGER NOT NULL,
    repertoire_node_id UUID NOT NULL REFERENCES repertoire_node(id),
    fen_before TEXT NOT NULL,
    expected_moves JSONB NOT NULL,
    played_move_uci VARCHAR(5) NOT NULL,
    played_move_san VARCHAR(16) NOT NULL,
    engine_best_uci VARCHAR(5) NOT NULL,
    eval_before_cp INTEGER NOT NULL,
    eval_after_cp INTEGER NOT NULL,
    centipawn_loss INTEGER NOT NULL,
    severity VARCHAR(30) NOT NULL CHECK (severity IN ('BOOK_ALTERNATIVE', 'INACCURACY', 'MISTAKE', 'BLUNDER')),
    remediation_card_id UUID REFERENCES learning_card(id)
);