-- Progress counters are written only by the server, in the same transaction as the answer they come from.
ALTER TABLE player_progress
    ADD COLUMN longest_streak   INT  NOT NULL DEFAULT 0,
    ADD COLUMN last_streak_date DATE,
    ADD COLUMN played_count     INT  NOT NULL DEFAULT 0,
    ADD COLUMN correct_count    INT  NOT NULL DEFAULT 0;

ALTER TABLE player_progress
    ADD CONSTRAINT ck_progress_non_negative CHECK (xp >= 0 AND level >= 1 AND current_streak >= 0
        AND longest_streak >= current_streak AND played_count >= 0 AND correct_count >= 0
        AND correct_count <= played_count);
