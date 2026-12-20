CREATE TABLE player (
    id            UUID PRIMARY KEY,
    username      VARCHAR(30)  NOT NULL,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'PLAYER',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Case-insensitive uniqueness for both login identifiers.
CREATE UNIQUE INDEX uq_player_username ON player (lower(username));
CREATE UNIQUE INDEX uq_player_email ON player (lower(email));

CREATE TABLE player_progress (
    player_id      UUID PRIMARY KEY REFERENCES player (id) ON DELETE CASCADE,
    xp             INT NOT NULL DEFAULT 0,
    level          INT NOT NULL DEFAULT 1,
    current_streak INT NOT NULL DEFAULT 0
);

-- Only the SHA-256 hash of a refresh token is stored, never the token itself.
CREATE TABLE refresh_token (
    id         UUID PRIMARY KEY,
    player_id  UUID         NOT NULL REFERENCES player (id) ON DELETE CASCADE,
    token_hash VARCHAR(64)  NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ  NOT NULL,
    revoked    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_token_player ON refresh_token (player_id);
