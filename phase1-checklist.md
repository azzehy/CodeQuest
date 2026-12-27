# Phase 1 Checklist: Core Game

**Scope:** one challenge type to start (multiple choice and code output, both with precomputed answers). Loop: register, play today's challenge, get scored, see the leaderboard. Redis, WebSockets and the code sandbox come later.

Order: M0 -> M1 -> M2 -> M3 -> M4 -> M5 -> M6 (about 6-8 weeks part-time)

## M0: Foundations (about 3-4 days)
- [x] Create repo with `backend/` (Spring Boot, Java 21) and `frontend/` (Angular)
- [x] `docker-compose.yml` for Postgres and backend (plus frontend)
- [x] Flyway migrations and a health endpoint
- [x] OpenAPI/Swagger
- [x] GitHub Actions workflow: build and test both apps on each PR (written, not yet run on GitHub)
- [x] Module boundaries: package-per-module, ArchUnit cycle check (stricter API-only rules to add once modules have code)

**Done when:** `docker compose up` gives a running API and an empty Angular page, and CI is green.

## M1: Auth and players (about 4 days)
- [x] `player` and `player_progress` tables
- [x] Register and login with Spring Security and JWT (BCrypt, expiry/refresh handling)
- [x] `GET /me`
- [x] Role field (`PLAYER` / `ADMIN`)
- [x] Angular login and register pages, auth interceptor, route guard

**Done when:** register, log in and see a protected profile page. Tests cover duplicate usernames and bad credentials.

## M2: Challenge model and admin content (about 1-1.5 weeks)
- [x] `challenge` table: normal columns for `category`, `difficulty`, `type`, `status` (DRAFT/REVIEWED/PUBLISHED/RETIRED), `author_id`, `created_at`; type-specific content in `jsonb`
- [x] Content JSON schemas for `MULTIPLE_CHOICE` and `CODE_OUTPUT` (snippet, language, language version, options, correct answer, explanation)
- [x] `ChallengeValidator` interface and registry keyed by type
- [x] `MultipleChoiceValidator` and `CodeOutputValidator` (normalized string match)
- [x] Admin CRUD and status-transition endpoints; reviewer must differ from author
- [x] Angular admin UI with challenge form and syntax-highlighted preview
- [x] Seed 30 verified challenges (grow towards 100)

**Done when:** an admin can author, review and publish a challenge. Validator unit tests cover whitespace and case edge cases.

## M3: Daily event and gameplay (about 1 week)
- [x] `daily_event` and `daily_event_challenge` tables
- [x] Scheduled job publishes next day's event at 00:00 UTC (idempotent; fallback to random published challenge)
- [x] `GET /daily` returns the challenge without the answer or any leaking field
- [x] `POST /daily/start` creates a `game_session`, records `started_at`; unique constraint: one session per player per event
- [x] `POST /daily/answer`: server-side validation, reject after time limit, reject second attempts, write `player_answer`
- [x] Angular game screen with countdown timer, result screen, explanation
- [x] Seed set grown to 100 by end of this milestone

**Done when:** a player plays the daily challenge once, cannot replay it, and cannot read the answer from the network response. Integration tests cover both.

## M4: Scoring, XP and streaks (about 4-5 days)
- [x] `ScoringService` as pure functions: base points by difficulty, optional speed bonus from server timestamps
- [x] Update XP, level and `current_streak` in the same transaction as the answer; streak breaks when a UTC day is missed
- [x] `GET /me/stats`
- [x] Angular dashboard shows XP, level, streak

**Done when:** table-driven tests cover streak edge cases around midnight UTC, and the client can never supply a score.

## M5: Leaderboard (about 3-4 days)
- [x] Daily and all-time leaderboard queries on Postgres with indexes
- [x] `GET /leaderboard?scope=daily|all-time` with pagination and the player's own rank
- [x] Angular leaderboard page
- [x] No Redis yet; add only if queries are measurably slow

**Done when:** the leaderboard is correct after concurrent submissions, tested on a seeded dataset.

## M6: Hardening and release (about 1 week)
- [x] Rate limiting on auth and answer endpoints
- [x] CORS, security headers, input validation
- [x] Structured logging and basic metrics endpoint
- [x] CI job: build images and run end-to-end smoke test (register, play, check leaderboard)
- [x] Deploy to a single VPS or cloud container service (Azure VM via Terraform, Caddy HTTPS, deploy workflow)
- [x] README: setup, architecture, module boundaries
- [ ] Invite 5-10 friends and collect feedback

**Done when:** a stranger can sign up, play the daily challenge and appear on the leaderboard in production.

## Rules throughout
- Never send the correct answer to the client before submission.
- All scoring, timing and streak logic is server-side.
- Every state transition (publish, answer, streak update) has a test.
- Content quality stays ahead of feature work.
