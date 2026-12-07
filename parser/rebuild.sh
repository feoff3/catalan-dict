#!/usr/bin/env bash
# Rebuild the whole dictionary database from scratch (or incrementally - downloads are cached).
#   ./rebuild.sh            parse PDF, fetch missing conjugations, build DB, copy into the Android app
#   ./rebuild.sh --offline  skip downloading (use cached conjugation pages only)
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -d .venv ]; then
  python3 -m venv .venv
  .venv/bin/pip install -q -r requirements.txt
fi
PY=.venv/bin/python

echo "== 1/3 Parsing PDF"
$PY -W ignore scripts/parse_pdf.py

echo "== 2/3 Conjugations (Softcatalà)"
if [ "${1:-}" = "--offline" ]; then
  $PY scripts/fetch_conjugations.py --parse-only
else
  $PY scripts/fetch_conjugations.py
fi

echo "== 3/3 Building SQLite database"
$PY scripts/build_db.py

echo "== Checks"
$PY scripts/check_db.py || echo "(some checks failed - see above)"
