# CodeQuest (working title)

Daily programming-challenge game. See [idea.md](idea.md) for the concept and
[phase1-checklist.md](phase1-checklist.md) for the plan.

## Layout
- `backend/`: Spring Boot 4 (Java 21) modular monolith. Modules: `player`, `challenge`, `scoring`, `daily`, `leaderboard`, `admin`.
- `frontend/`: Angular 21.
- `docker-compose.yml`: Postgres, backend, frontend.

## Run everything
```
cp .env.example .env   # PowerShell: Copy-Item .env.example .env
docker compose up --build
```
Frontend http://localhost:4200, API http://localhost:8081 (host port 8081 to avoid clashing with Jenkins on 8080; set `BACKEND_PORT` to change), Swagger UI http://localhost:8081/swagger-ui.html, health http://localhost:8081/actuator/health.

## Develop
Backend (needs Java 21 and Docker for tests). `JWT_SECRET` must be set (32+ characters):
```
docker compose up -d db
cd backend && JWT_SECRET=<32+ chars> ./mvnw spring-boot:run
./mvnw verify
```
Frontend (needs Node 22+):
```
cd frontend && npm ci && npm start
npm test -- --no-watch
```
`npm start` proxies `/api` to `localhost:8080`.

## Auth API (M1)
| Method | Path | Notes |
| --- | --- | --- |
| POST | `/api/auth/register` | `{username, email, password}` returns tokens (201) |
| POST | `/api/auth/login` | `{login, password}`; `login` is username or email |
| POST | `/api/auth/refresh` | `{refreshToken}`; single use, rotates; reuse revokes all sessions |
| POST | `/api/auth/logout` | `{refreshToken}`; idempotent |
| GET | `/api/me` | Bearer access token; returns the profile |

Access tokens are 15-minute HS256 JWTs; refresh tokens last 30 days and only their SHA-256 hash is stored.

## Challenges and admin (M2)
- 30 verified starter challenges load on first start from `backend/src/main/resources/seed/challenges.json` (idempotent, keyed by `key`).
- Regenerate that file with `python scripts/build_seed.py`. The expected output of every code-output challenge is produced by really running the snippet (needs Python, Node.js and a JDK).
- Set `ADMIN_USERNAME`, `ADMIN_EMAIL` and `ADMIN_PASSWORD` to create the first admin. Then sign in and open **Challenges** in the nav.
- Workflow: DRAFT -> REVIEWED -> PUBLISHED -> RETIRED. The reviewer must differ from the author; `ALLOW_SELF_REVIEW=true` relaxes this for solo local use only.
- Admin API (ADMIN role): `GET/POST /api/admin/challenges`, `GET/PUT/DELETE /api/admin/challenges/{id}`, `POST .../{id}/review|send-back|publish|retire|check`.

## Daily game (M3)
- Every UTC day has one event. An admin can schedule a published challenge for a future day (`POST /api/admin/daily`, `GET /api/admin/daily`); otherwise one is picked automatically, preferring challenges not used before. The event is created at 00:00 UTC, at startup, and on first access, so it always exists.
- `GET /api/daily` shows today's state. Before starting it reveals only category, difficulty, type and time limit. `POST /api/daily/start` begins the attempt (the server fixes the deadline and repeating the call never resets it). `POST /api/daily/answer` records the single answer.
- Time limits: 90 s easy, 120 s medium, 180 s hard, plus a 2 s latency allowance (`app.daily.*`). A late or missing answer is recorded as a timeout.
- One attempt per player per day is enforced by database constraints, so simultaneous requests cannot record two answers.
- The seed set now holds 100 challenges (47 code output, 53 multiple choice).

## Scoring, XP and streaks (M4)

Everything is computed on the server from its own clock; the answer request carries only the answer.

- **Points** (correct answers only): base 100 / 200 / 300 for easy / medium / hard, plus a speed bonus of up to 50% of
  the base that shrinks linearly to 0 at the time limit. Wrong answers and timeouts earn 0.
- **XP and level:** XP is the sum of points. Level `n` starts at `100 * (n - 1)^2` XP (100, 400, 900, ...).
- **Streak:** counts consecutive UTC days on which you submitted an answer in time (right or wrong). A timeout does not
  extend it. It stays alive through the end of the next UTC day, then shows as 0 until you play again. The best streak
  is kept separately.
- `GET /api/me/stats` returns `xp, level, xpIntoLevel, xpForNextLevel, currentStreak, longestStreak, played, correct`.
- Progress is updated in the same transaction as the stored answer, under a row lock, so a double submit or a
  concurrent request can never credit an attempt twice.
- The pure rules live in `scoring/ScoringService` and are covered by table-driven tests. The Angular app has a
  `/dashboard` page with level, XP bar, streaks and accuracy.

