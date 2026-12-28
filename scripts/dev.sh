#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
BACKEND_DIR="$PROJECT_ROOT/backend/flow-backend"
WEB_DIR="$PROJECT_ROOT/web"

echo ""
echo "========================================"
echo " FLOW DEVELOPMENT"
echo "========================================"
echo ""

# Safe local development defaults (mirrors scripts/dev.ps1).
export DB_URL="${DB_URL:-jdbc:postgresql://127.0.0.1:5433/flow}"
export DB_USERNAME="${DB_USERNAME:-postgres}"
export DB_PASSWORD="${DB_PASSWORD:-change-me}"
export JPA_DDL_AUTO="${JPA_DDL_AUTO:-validate}"
export JWT_SECRET="${JWT_SECRET:-FLOW-LOCAL-DEV-JWT-SECRET-CHANGE-ME-32-BYTES}"
export FLOW_CORS_ALLOWED_ORIGINS="${FLOW_CORS_ALLOWED_ORIGINS:-http://localhost:5500,http://127.0.0.1:5500,http://localhost:5173,http://127.0.0.1:5173,http://localhost:3000,http://127.0.0.1:3000,http://localhost:8080,http://127.0.0.1:8080}"
export FLOW_WEBSOCKET_ALLOWED_ORIGINS="${FLOW_WEBSOCKET_ALLOWED_ORIGINS:-http://localhost:5500,http://127.0.0.1:5500,http://localhost:5173,http://127.0.0.1:5173,http://localhost:3000,http://127.0.0.1:3000,http://localhost:8080,http://127.0.0.1:8080}"
export FLOW_BOOTSTRAP_ADMIN_USERNAME="${FLOW_BOOTSTRAP_ADMIN_USERNAME:-admin}"
export FLOW_BOOTSTRAP_ADMIN_PASSWORD="${FLOW_BOOTSTRAP_ADMIN_PASSWORD:-TestPassword-ChangeMe-123!}"
export FLOW_POSTGRES_PORT="${FLOW_POSTGRES_PORT:-5433}"

BACKEND_PID=""
WEB_PID=""

cleanup() {
    echo ""
    echo "Stopping FLOW development processes..."
    if [[ -n "$WEB_PID" ]] && kill -0 "$WEB_PID" 2>/dev/null; then
        kill "$WEB_PID" 2>/dev/null || true
    fi
    if [[ -n "$BACKEND_PID" ]] && kill -0 "$BACKEND_PID" 2>/dev/null; then
        kill "$BACKEND_PID" 2>/dev/null || true
    fi
}

trap cleanup INT TERM EXIT

echo "[1/4] Starting PostgreSQL..."
(cd "$PROJECT_ROOT" && docker compose up -d postgres)
echo "PostgreSQL started on localhost:5433."
echo ""

echo "[2/4] Starting Spring Boot backend..."
(
    cd "$BACKEND_DIR"
    chmod +x gradlew
    exec ./gradlew bootRun --no-daemon
) &
BACKEND_PID=$!
echo "Backend process started (PID: $BACKEND_PID)."
echo ""

echo "[3/4] Starting web server (Vite)..."
(
    cd "$WEB_DIR"
    if [[ ! -d "node_modules" ]]; then
        npm install
    fi
    exec npm run dev -- --port 5173
) &
WEB_PID=$!
echo "Web server process started (PID: $WEB_PID)."
echo ""

echo "[4/4] Waiting for backend..."
MAX_ATTEMPTS=60
ATTEMPT=0
READY=false

while [[ "$ATTEMPT" -lt "$MAX_ATTEMPTS" ]]; do
    if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
        echo ""
        echo "Backend process exited unexpectedly." >&2
        exit 1
    fi
    if curl -fsS "http://localhost:8080/api/health" >/dev/null 2>&1; then
        READY=true
        break
    fi
    printf "."
    ATTEMPT=$((ATTEMPT + 1))
    sleep 1
done

if [[ "$READY" != "true" ]]; then
    echo ""
    echo "Backend did not become ready within ${MAX_ATTEMPTS}s." >&2
    exit 1
fi

echo ""
echo "========================================"
echo " FLOW READY"
echo "========================================"
echo ""
echo "Backend : http://localhost:8080"
echo "Web     : http://localhost:5173"
echo "Postgres: localhost:5433"
echo ""
echo "Bootstrap admin: ${FLOW_BOOTSTRAP_ADMIN_USERNAME} / ${FLOW_BOOTSTRAP_ADMIN_PASSWORD}"
echo ""
echo "Press Ctrl+C to stop backend & web."
echo ""

wait "$BACKEND_PID" "$WEB_PID"
