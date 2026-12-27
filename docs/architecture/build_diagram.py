#!/usr/bin/env python3
"""Builds docs/architecture/architecture.svg from the icons in ./icons.

Run:  python docs/architecture/build_diagram.py
Icons are embedded as data URIs so the SVG is self-contained (GitHub blocks external files inside an <img> SVG).
Edit the layout below and run it again; nothing else needs to change.
"""
import base64
from pathlib import Path
from xml.sax.saxutils import escape

HERE = Path(__file__).resolve().parent
ICONS = HERE / "icons"
OUT = HERE / "architecture.svg"

# Brand colours for the monochrome Simple Icons logos.
BRAND = {
    "angular": "#DD0031", "springboot": "#6DB33F", "postgresql": "#4169E1", "docker": "#2496ED",
    "caddy": "#1F88C0", "nginx": "#009639", "github": "#181717", "githubactions": "#2088FF",
    "terraform": "#844FBA", "openjdk": "#ED8B00", "microsoftazure": "#0078D4",
}

parts = []


def add(s):
    parts.append(s)


def icon(name, x, y, size):
    svg = (ICONS / f"{name}.svg").read_text(encoding="utf-8")
    if name in BRAND:
        svg = svg.replace("<svg ", f'<svg fill="{BRAND[name]}" ', 1)
    uri = base64.b64encode(svg.encode("utf-8")).decode("ascii")
    add(f'<image href="data:image/svg+xml;base64,{uri}" x="{x}" y="{y}" width="{size}" height="{size}"/>')


def text(x, y, s, size=13, weight="400", fill="#1f2328", anchor="start"):
    add(f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{weight}" fill="{fill}" text-anchor="{anchor}">{escape(s)}</text>')


def box(x, y, w, h, stroke, fill="#ffffff", dash=None, rx=8, sw=2):
    d = f' stroke-dasharray="{dash}"' if dash else ""
    add(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="{sw}"{d}/>')


def arrow(d, color="#44546a", label=None, lx=0, ly=0, anchor="middle"):
    add(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="2" marker-end="url(#arr)"/>')
    if label:
        text(lx, ly, label, 11, "600", color, anchor)


W, H = 1500, 900
add(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" '
    f'font-family="Segoe UI, Helvetica, Arial, sans-serif">')
add('<defs><marker id="arr" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto">'
    '<path d="M0,0 L10,5 L0,10 z" fill="#44546a"/></marker></defs>')
add(f'<rect width="{W}" height="{H}" fill="#ffffff"/>')

text(40, 42, "CodeQuest: production architecture", 26, "700")
text(40, 64, "One Azure VM runs the whole stack with Docker Compose; infrastructure is Terraform, updates go through GitHub Actions.",
     13, "400", "#57606a")

# ---- Azure resource group -----------------------------------------------------------------------------------
box(210, 80, 1250, 510, "#0078D4", "#f3f9fd", rx=10)
icon("azure-resource-group", 226, 90, 28)
text(264, 110, "Azure  |  Resource group codequest-rg  |  Denmark East", 14, "700", "#0b4f8a")
icon("azure-budget", 1130, 90, 26)
text(1162, 108, "Cost budget: $20 / month, email alerts", 12, "400", "#44546a")

# public IP and firewall
icon("azure-public-ip", 225, 321, 48)
text(249, 388, "Public IP", 12, "600", anchor="middle")
text(249, 403, "(static)", 10, "400", "#57606a", "middle")
arrow("M275 345 H339")
icon("azure-nsg", 345, 321, 48)
text(369, 388, "Firewall (NSG)", 12, "600", anchor="middle")
text(369, 403, "ports 22, 80, 443", 10, "400", "#57606a", "middle")

# ---- Users and the front door -------------------------------------------------------------------------------
add('<circle cx="95" cy="318" r="22" fill="#e8eef7" stroke="#44546a" stroke-width="2"/>')
add('<path d="M52 388 Q52 352 95 352 Q138 352 138 388 Z" fill="#e8eef7" stroke="#44546a" stroke-width="2"/>')
text(95, 412, "Players and admin", 13, "600", anchor="middle")
text(95, 430, "(web browser)", 12, "400", "#57606a", "middle")
arrow("M146 345 H222", label="HTTPS :443", lx=172, ly=334)

# virtual network, VM, docker
box(430, 130, 1010, 440, "#0078D4", "#ffffff", dash="6 4")
icon("azure-vnet", 444, 138, 26)
text(478, 157, "Virtual network 10.20.0.0/16  |  subnet 10.20.1.0/24", 13, "600", "#0b4f8a")

box(450, 180, 970, 375, "#5b6770", "#ffffff")
icon("azure-vm", 462, 188, 30)
text(500, 209, "Linux VM  |  Standard_B2s (2 vCPU, 4 GB)  |  Ubuntu 24.04  |  key-only SSH", 13, "700")

box(470, 232, 930, 308, "#2496ED", "#f5fafe", dash="6 4")
icon("docker", 482, 240, 26)
text(516, 259, "Docker Compose  |  docker-compose.prod.yml  |  restart: unless-stopped", 13, "600", "#0b5ea8")

CARD_Y, CARD_W, CARD_H = 320, 180, 195
xs = [490, 726, 962, 1198]


def card(x, title, lines, icons_, accent):
    box(x, CARD_Y, CARD_W, CARD_H, accent, "#ffffff", rx=10)
    n = len(icons_)
    size = 64 if n == 1 else 46
    total = n * size + (n - 1) * 12
    start = x + (CARD_W - total) / 2
    for i, name in enumerate(icons_):
        icon(name, start + i * (size + 12), CARD_Y + 16, size)
    text(x + CARD_W / 2, CARD_Y + 100, title, 14, "700", anchor="middle")
    for i, line in enumerate(lines):
        text(x + CARD_W / 2, CARD_Y + 124 + i * 18, line, 11, "400", "#57606a", "middle")


card(xs[0], "Caddy", ["automatic HTTPS", "HSTS, 64 KB body limit", "sets the real client IP"], ["caddy"], "#1F88C0")
card(xs[1], "nginx + Angular 21", ["static web app", "strict CSP headers", "arcade-style UI"], ["nginx", "angular"], "#009639")
card(xs[2], "Spring Boot 4 | Java 21", ["REST API, JWT login", "rate limits, metrics", "Flyway migrations"], ["springboot", "openjdk"], "#6DB33F")
card(xs[3], "PostgreSQL 16", ["volume db-data", "never exposed publicly", "nightly pg_dump (cron)"], ["postgresql"], "#4169E1")

arrow("M395 345 H490")  # drawn after the boxes so it stays visible
mid = CARD_Y + 110
arrow(f"M{xs[0] + CARD_W} {mid} H{xs[1]}", label="/*", lx=(xs[0] + CARD_W + xs[1]) / 2, ly=mid - 8)
arrow(f"M{xs[2] + CARD_W} {mid} H{xs[3]}", label="JDBC", lx=(xs[2] + CARD_W + xs[3]) / 2, ly=mid - 8)
# Caddy sends /api/* straight to the backend, over the top of the web-app card.
arrow(f"M{xs[0] + CARD_W / 2} {CARD_Y} V290 H{xs[2] + CARD_W / 2} V{CARD_Y - 2}",
      label="/api/*", lx=(xs[0] + xs[2] + CARD_W) / 2, ly=283)

# ---- Delivery pipeline --------------------------------------------------------------------------------------
add('<line x1="40" y1="612" x2="1460" y2="612" stroke="#d0d7de" stroke-width="1"/>')
text(40, 636, "DELIVERY PIPELINE", 12, "700", "#57606a")

PY, PH = 665, 138


def step(x, w, title, lines, icons_, accent):
    box(x, PY, w, PH, accent, "#ffffff", rx=10)
    n = len(icons_)
    for i, name in enumerate(icons_):
        icon(name, x + 14 + i * 40, PY + 14, 34)
    text(x + 14, PY + 70, title, 14, "700")
    for i, line in enumerate(lines):
        text(x + 14, PY + 90 + i * 16, line, 11, "400", "#57606a")


step(40, 200, "Terraform (your PC)", ["infra/terraform", "az login with MFA", "terraform plan / apply"], ["terraform"], "#844FBA")
step(300, 200, "GitHub repository", ["main branch", "pull requests, reviews", "deploy key (read-only)"], ["github"], "#181717")
step(560, 260, "GitHub Actions: CI", ["build and test backend + frontend", "build images, end-to-end smoke test", "runs on every push and PR"], ["githubactions"], "#2088FF")
step(880, 260, "GitHub Actions: Deploy", ["manual button (run workflow)", "SSH, git pull, compose up --build", "then checks GET /api/ping"], ["githubactions"], "#2088FF")

arrow(f"M240 {PY + 60} H298", label="git push", lx=269, ly=PY + 50)
arrow(f"M500 {PY + 60} H558", label="triggers", lx=529, ly=PY + 50)
# Terraform creates the Azure resources.
arrow(f"M190 {PY} V640 H280 V593", color="#844FBA", label="terraform apply creates all Azure resources", lx=290, ly=651, anchor="start")
# Deploy connects to the VM over SSH.
arrow(f"M1010 {PY} V558", color="#2088FF", label="SSH :22", lx=1018, ly=600, anchor="start")
# Repo feeds the deploy step (manual).
arrow(f"M400 {PY + PH} V{PY + PH + 28} H1010 V{PY + PH + 2}", color="#57606a", label="workflow file from main",
      lx=700, ly=PY + PH + 22)

text(40, 872, "Icons: Microsoft Azure architecture icons and Simple Icons (CC0). Logos belong to their owners. "
              "Regenerate with: python docs/architecture/build_diagram.py", 10, "400", "#8c959f")

add("</svg>")
OUT.write_text("\n".join(parts), encoding="utf-8")
print(f"wrote {OUT} ({OUT.stat().st_size // 1024} KB)")
