CREATE TABLE challenge (
    id           UUID PRIMARY KEY,
    title        VARCHAR(200) NOT NULL,
    category     VARCHAR(40)  NOT NULL,
    difficulty   VARCHAR(10)  NOT NULL,
    type         VARCHAR(30)  NOT NULL,
    status       VARCHAR(10)  NOT NULL,
    author_id    UUID REFERENCES player (id) ON DELETE SET NULL,
    reviewer_id  UUID REFERENCES player (id) ON DELETE SET NULL,
    content      JSONB        NOT NULL,
    seed_key     VARCHAR(100),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    CONSTRAINT ck_challenge_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT ck_challenge_status CHECK (status IN ('DRAFT', 'REVIEWED', 'PUBLISHED', 'RETIRED'))
);

-- Searchable columns stay relational; only type-specific content lives in JSONB.
CREATE INDEX idx_challenge_status ON challenge (status);
CREATE INDEX idx_challenge_category ON challenge (category);
CREATE UNIQUE INDEX uq_challenge_seed_key ON challenge (seed_key) WHERE seed_key IS NOT NULL;
