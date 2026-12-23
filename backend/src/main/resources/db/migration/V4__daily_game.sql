-- One event per calendar day (UTC). The challenge(s) of an event live in a separate table so a day
-- can hold several challenges later; for now every event has exactly one, at position 0.
CREATE TABLE daily_event (
    id         UUID PRIMARY KEY,
    event_date DATE        NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE daily_event_challenge (
    event_id     UUID NOT NULL REFERENCES daily_event (id) ON DELETE CASCADE,
    challenge_id UUID NOT NULL REFERENCES challenge (id),
    position     INT  NOT NULL,
    PRIMARY KEY (event_id, position)
);

CREATE INDEX idx_daily_event_challenge_challenge ON daily_event_challenge (challenge_id);

-- A player's attempt at an event. expires_at is fixed by the server at start time.
CREATE TABLE game_session (
    id           UUID PRIMARY KEY,
    player_id    UUID        NOT NULL REFERENCES player (id) ON DELETE CASCADE,
    event_id     UUID        NOT NULL REFERENCES daily_event (id),
    challenge_id UUID        NOT NULL REFERENCES challenge (id),
    started_at   TIMESTAMPTZ NOT NULL,
    expires_at   TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    score        INT         NOT NULL DEFAULT 0,
    CONSTRAINT uq_game_session_player_event UNIQUE (player_id, event_id)
);

-- At most one answer per session: the unique constraint is what rejects second attempts under races.
CREATE TABLE player_answer (
    id               UUID PRIMARY KEY,
    session_id       UUID        NOT NULL UNIQUE REFERENCES game_session (id) ON DELETE CASCADE,
    submitted_answer TEXT,
    correct          BOOLEAN     NOT NULL,
    timed_out        BOOLEAN     NOT NULL DEFAULT FALSE,
    points           INT         NOT NULL DEFAULT 0,
    submitted_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_game_session_player ON game_session (player_id, started_at DESC);
