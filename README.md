# CodeQuest (working title)

Daily programming-challenge game. See [idea.md](idea.md) for the concept and
[phase1-checklist.md](phase1-checklist.md) for the plan.

## Layout
- `backend/`: Spring Boot 4 (Java 21) modular monolith. Modules: `player`, `challenge`, `scoring`, `daily`, `leaderboard`, `admin`.
- `frontend/`: Angular 21.
- `docker-compose.yml`: Postgres, backend, frontend.

## Run everything
```
docker compose up --build
```
Frontend http://localhost:4200, API http://localhost:8081 (host port 8081 to avoid clashing with Jenkins on 8080; set `BACKEND_PORT` to change), Swagger UI http://localhost:8081/swagger-ui.html, health http://localhost:8081/actuator/health.

## Develop
Backend (needs Java 21 and Docker for tests):
```
docker compose up -d db
cd backend && ./mvnw spring-boot:run
./mvnw verify
```
Frontend (needs Node 22+):
```
cd frontend && npm ci && npm start
npm test -- --no-watch
```
`npm start` proxies `/api` to `localhost:8080`.
