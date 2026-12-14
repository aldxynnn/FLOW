#!/usr/bin/env bash
set -euo pipefail

# Runs the FLOW v2.2.0 k6 telemetry & operations board load test suite.
# Usage:
#   BASE_URL=http://localhost:8080 FLOW_LOAD_PROFILE=standard ./scripts/load-test/run-load-test.sh

BASE_URL="${BASE_URL:-http://localhost:8080}"
FLOW_LOAD_PROFILE="${FLOW_LOAD_PROFILE:-standard}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if ! command -v k6 >/dev/null 2>&1; then
  echo "Error: k6 is not installed or not in PATH." >&2
  echo "Install k6: https://grafana.com/docs/k6/latest/set-up/install-k6/" >&2
  exit 1
fi

echo "Running FLOW k6 load test..."
echo "  Target:  ${BASE_URL}"
echo "  Profile: ${FLOW_LOAD_PROFILE} (smoke=10 VUs, standard=200-300 VUs, stress=500 VUs)"

BASE_URL="${BASE_URL}" FLOW_LOAD_PROFILE="${FLOW_LOAD_PROFILE}" k6 run "${SCRIPT_DIR}/telemetry-stress.js"
