#!/usr/bin/env python3
"""End-to-end smoke test against a running stack: register, play the daily game, check progress and the leaderboard.

Usage: python scripts/smoke_test.py [app_url] [backend_url]
  app_url      the site as users reach it, through the nginx proxy (default http://localhost:4200)
  backend_url  the backend directly, only for operator endpoints nginx does not expose (default http://localhost:8081)
Admin credentials come from ADMIN_USERNAME / ADMIN_PASSWORD (defaults match .env.example). Uses only the standard
library. Run it against a throwaway stack: it creates one player and uses today's daily attempt for that player.
"""
import json
import os
import sys
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timezone

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:4200").rstrip("/")
BACKEND = (sys.argv[2] if len(sys.argv) > 2 else "http://localhost:8081").rstrip("/")
ADMIN_USER = os.environ.get("ADMIN_USERNAME", "admin")
ADMIN_PASSWORD = os.environ.get("ADMIN_PASSWORD", "change-me-local-admin-password")

failures = []


def request(method, path, body=None, token=None, raw=False, base=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request((base or BASE) + path, data=data, method=method)
    if data is not None:
        req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            status, headers, payload = resp.status, resp.headers, resp.read()
    except urllib.error.HTTPError as err:
        status, headers, payload = err.code, err.headers, err.read()
    if raw:
        return status, headers, payload.decode(errors="replace")
    try:
        return status, headers, json.loads(payload) if payload else None
    except ValueError:
        return status, headers, None


def check(name, condition, detail=""):
    print(("PASS  " if condition else "FAIL  ") + name + ("" if condition else f"  ({detail})"))
    if not condition:
        failures.append(name)


def wait_for_backend():
    # /api/ping answers as soon as Tomcat is up, before the startup runners (seed data, today's event, the admin
    # account) have finished. Readiness only turns UP after they are done, so wait for that.
    for _ in range(60):
        try:
            if (request("GET", "/actuator/health/readiness", base=BACKEND)[0] == 200
                    and request("GET", "/api/ping")[0] == 200):
                return
        except (urllib.error.URLError, ConnectionError, TimeoutError):
            pass
        time.sleep(3)
    sys.exit("backend did not become ready within 3 minutes")


def correct_answer(challenge):
    content = challenge["content"]
    if challenge["type"] == "MULTIPLE_CHOICE":
        return str(content["correctIndex"])
    return content["expectedOutput"]


def main():
    wait_for_backend()

    # The app shell and its security headers.
    status, headers, html = request("GET", "/", raw=True)
    check("frontend is served", status == 200 and "<app-root" in html, status)
    check("frontend sends a CSP", "default-src 'self'" in (headers.get("Content-Security-Policy") or ""))
    check("frontend sends nosniff", headers.get("X-Content-Type-Options") == "nosniff")
    status, headers, _ = request("GET", "/api/ping")
    check("API sends nosniff and a request id", headers.get("X-Content-Type-Options") == "nosniff"
          and bool(headers.get("X-Request-Id")))
    check("daily needs a login", request("GET", "/api/daily")[0] == 401)
    check("metrics are not public", request("GET", "/actuator/prometheus", base=BACKEND)[0] == 401)
    check("the proxy does not expose actuator", "application/json" not in
          (request("GET", "/actuator/prometheus", raw=True)[1].get("Content-Type") or ""))

    # Find today's challenge and its answer as the admin; the player API never reveals it.
    status, _, admin = request("POST", "/api/auth/login", {"login": ADMIN_USER, "password": ADMIN_PASSWORD})
    check("admin can log in", status == 200, status)
    admin_token = admin["accessToken"]
    today = datetime.now(timezone.utc).date().isoformat()
    status, _, events = request("GET", f"/api/admin/daily?from={today}&to={today}", token=admin_token)
    check("today's daily event exists", status == 200 and len(events) == 1, events)
    status, _, challenge = request("GET", f"/api/admin/challenges/{events[0]['challengeId']}", token=admin_token)
    answer = correct_answer(challenge)

    # A new player plays.
    name = "smoke_" + uuid.uuid4().hex[:10]
    status, _, auth = request("POST", "/api/auth/register",
                              {"username": name, "email": name + "@example.com", "password": "smoke-test-password"})
    check("player can register", status == 201, status)
    token = auth["accessToken"]

    status, _, view = request("GET", "/api/daily", token=token)
    check("before starting only metadata is shown", status == 200 and view["state"] == "NOT_STARTED"
          and view["challenge"] is None)
    status, _, view = request("POST", "/api/daily/start", token=token)
    check("start reveals the question without the answer", status == 200 and view["state"] == "IN_PROGRESS"
          and "correctIndex" not in json.dumps(view) and "expectedOutput" not in json.dumps(view))
    status, _, view = request("POST", "/api/daily/answer", {"answer": answer}, token=token)
    result = (view or {}).get("result") or {}
    check("the correct answer is accepted and scored", status == 200 and result.get("correct") is True
          and result.get("points", 0) >= 100, view)
    check("a second answer is refused", request("POST", "/api/daily/answer", {"answer": answer}, token=token)[0] == 409)

    # Progress and leaderboards reflect it.
    status, _, stats = request("GET", "/api/me/stats", token=token)
    points = result.get("points", -1)
    check("stats match the score", status == 200 and stats["xp"] == points and stats["played"] == 1
          and stats["correct"] == 1 and stats["currentStreak"] == 1, stats)
    status, _, daily = request("GET", "/api/leaderboard?scope=daily&size=100", token=token)
    check("daily leaderboard lists the player", status == 200 and daily["me"] is not None
          and daily["me"]["score"] == points and any(e["you"] and e["username"] == name for e in daily["entries"]),
          daily)
    status, _, alltime = request("GET", "/api/leaderboard?scope=all-time", token=token)
    check("all-time leaderboard ranks the player", status == 200 and alltime["me"] is not None
          and alltime["me"]["score"] == points, alltime)

    # Operations.
    status, _, metrics = request("GET", "/actuator/prometheus", token=admin_token, raw=True, base=BACKEND)
    check("admin can read metrics with the answer counted", status == 200
          and 'codequest_daily_answers_total{' in metrics and "jvm_memory_used_bytes" in metrics, status)
    check("players cannot read metrics", request("GET", "/actuator/prometheus", token=token, base=BACKEND)[0] == 403)

    # Last, because it can lock this address out for a minute: repeated bad logins get throttled.
    codes = [request("POST", "/api/auth/login", {"login": "nobody", "password": "wrong-password"})[0]
             for _ in range(15)]
    check("repeated bad logins are throttled", 429 in codes and codes[0] == 401, codes)

    print()
    if failures:
        print(f"{len(failures)} check(s) failed: " + ", ".join(failures))
        sys.exit(1)
    print("All smoke checks passed.")


if __name__ == "__main__":
    main()
