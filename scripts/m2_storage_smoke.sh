#!/usr/bin/env bash
set -euo pipefail

exec python3 "$(dirname "$0")/m2_storage_smoke.py"
