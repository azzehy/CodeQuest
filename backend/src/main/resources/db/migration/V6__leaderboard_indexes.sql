-- Leaderboards only list players who actually scored, so the indexes are partial and stay small.
-- Column order matches the ORDER BY of the page queries, so a page is an index range scan, not a sort.

-- All-time: highest XP first, player id as the stable tie-break.
CREATE INDEX idx_progress_leaderboard ON player_progress (xp DESC, player_id) WHERE xp > 0;

-- Daily: one event, highest score first, earliest finisher first among equals.
CREATE INDEX idx_game_session_leaderboard ON game_session (event_id, score DESC, completed_at, id)
    WHERE completed_at IS NOT NULL AND score > 0;
