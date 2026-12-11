#!/usr/bin/env bash
# Loads the sample corpus, checks the two sample submissions and prints their similarity.
# Usage: scripts/demo.sh [base-url]   (default http://localhost:8080)
set -euo pipefail

BASE="${1:-http://localhost:8080}"
DIR="$(cd "$(dirname "$0")/.." && pwd)/samples"

upload() { # file check addToCorpus
  curl -sf -F "file=@$1" -F "check=$2" -F "addToCorpus=$3" "$BASE/api/documents" \
    | sed -E 's/.*"id":([0-9]+).*/\1/'
}

wait_done() {
  for _ in $(seq 1 120); do
    status=$(curl -sf "$BASE/api/documents/$1" | sed -E 's/.*"status":"([A-Z]+)".*/\1/')
    if [[ "$status" == "DONE" || "$status" == "FAILED" ]]; then echo "$status"; return; fi
    sleep 0.5
  done
  echo "TIMEOUT"
}

echo "Adding the sample corpus..."
for f in "$DIR"/corpus/*.txt; do
  id=$(upload "$f" false true)
  echo "  #$id $(basename "$f"): $(wait_done "$id")"
done

echo "Checking the sample submissions..."
for f in "$DIR"/submissions/*.txt; do
  id=$(upload "$f" true true)
  wait_done "$id" > /dev/null
  pct=$(curl -sf "$BASE/api/documents/$id/report" | sed -E 's/.*"similarityPercent":([0-9.]+).*/\1/')
  printf "  #%s %s: %.1f%% similar  (report: http://localhost:3000/?report=%s)\n" "$id" "$(basename "$f")" "$pct" "$id"
done
