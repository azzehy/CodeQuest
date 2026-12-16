-- Baseline migration. Real tables arrive with M1 (players) and M2 (challenges).
CREATE TABLE app_metadata (
    key   VARCHAR(100) PRIMARY KEY,
    value VARCHAR(500) NOT NULL
);

INSERT INTO app_metadata (key, value) VALUES ('schema_baseline', 'm0');
