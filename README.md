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

## Leaderboard (M5)

`GET /api/leaderboard?scope=daily|all-time&page=0&size=20` (auth required, `size` 1-100, default scope `daily`).

- **Daily:** today's UTC event, ranked by points. **All-time:** ranked by total XP. Only players with a score above 0
  are listed. Equal scores share a rank (1, 1, 3); ties are listed earliest finisher first (daily) or by player id.
- The response has the page, the `total`, and `me` (your own rank and score, even when you are not on the page; `null`
  if you are not ranked). Rows carry only username, score, level (all-time) and a `you` flag, never email.
- **Performance:** no cache. Pages are index range scans on two partial indexes (`V6`), and a page costs one extra
  count for the first row's rank. On 50,000 players a page ran in under 0.5 ms and a rank count in 3-6 ms. Add a cache
  only if that stops being true.
- The Angular `/leaderboard` page has Today / All time tabs, paging and highlights your row.

## Hardening and operations (M6)

- **Rate limits** (in memory, per process, token bucket; `app.rate-limit.*`): login, register and refresh are limited to
  10 per minute per client IP; daily start and answer to 30 per minute per player. Over the limit the API answers
  `429` with `Retry-After`. The client IP comes from `X-Real-IP`, which the bundled nginx overwrites on every request;
  this is only enabled in `docker-compose.yml` (`TRUST_PROXY_HEADER`). **If you publish the backend port directly,
  remove that setting or clients can spoof their address.** With several backend instances each enforces its own limit.
- **Headers:** API responses carry `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`,
  `Permissions-Policy` and a CSP of `default-src 'none'`. nginx adds a strict CSP and the same headers for the web app
  (no inline scripts; the Angular build has critical-CSS inlining off for that reason). Set `Strict-Transport-Security`
  on whatever terminates TLS in front of this.
- **CORS:** off unless `CORS_ALLOWED_ORIGINS` lists an origin. The bundled UI is same-origin through nginx.
- **Input limits:** bodies over 64 KiB get `413`; bean validation on every request body; error bodies never include
  stack traces or exception messages.
- **Logs:** `docker-compose.yml` turns on one-JSON-line-per-event logs (ECS format). Every request has an id, shown in
  all its log lines and returned as `X-Request-Id`. Only method, path, status and duration are logged, never bodies,
  query strings or tokens.
- **Metrics:** `/actuator/prometheus` and `/actuator/metrics` on the backend port, **admin token only** (nginx does not
  proxy `/actuator`). Business counters: `codequest_daily_answers_total{outcome}` and
  `codequest_rate_limit_rejected_total{rule}`. `/actuator/health` stays public.
- **Smoke test:** `python scripts/smoke_test.py [app_url] [backend_url]` registers a player, plays the daily game with
  the right answer (read via the admin API), checks stats, both leaderboards, headers, metrics access and throttling.
  CI runs it against the full docker compose stack. Use a throwaway stack: it leaves one `smoke_...` player behind.
- **Before a real deployment:** change `JWT_SECRET` and the admin password, set `ALLOW_SELF_REVIEW=false`, disable
  Swagger (`springdoc.api-docs.enabled=false`, `springdoc.swagger-ui.enabled=false`), and put TLS in front.


## Deployment

`docker-compose.prod.yml` runs the whole stack on one server behind Caddy, which handles HTTPS. Step by step for an
Azure VM (student plan, no domain needed): [docs/deploy-azure.md](docs/deploy-azure.md). Production settings live in
`.env.prod.example`; `scripts/backup.sh` makes nightly database dumps.
