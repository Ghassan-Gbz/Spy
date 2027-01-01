#!/usr/bin/env bash
# Read GitHub Actions job annotations (works around unreachable log storage).
# Usage: ./scripts/show-run-annotations.sh [run-id]
set -euo pipefail

REPO="${GH_REPO:-Ghassan-Gbz/Spy}"
RUN="${1:-}"

if [ -z "$RUN" ]; then
  RUN=$(gh run list --repo "$REPO" --workflow "Build GBZ Spy Camera APK" --limit 1 --json databaseId --jq '.[0].databaseId')
fi
echo "### run $RUN"

JOBS=$(gh api "repos/$REPO/actions/runs/$RUN/jobs" --jq '.jobs[] | .id')
for job in $JOBS; do
  echo "== job $job steps:"
  gh api "repos/$REPO/actions/runs/$RUN/jobs" --jq ".jobs[] | select(.id==$job) | .steps[] | \"  \(.number) \(.name) -> \(.conclusion // .status)\""
  echo "== annotations (errors/warnings):"
  gh api "repos/$REPO/check-runs/$job/annotations" --jq '.[] | select(.annotation_level != "notice") | "--- [\(.annotation_level)] \(.title // "")\n\(.message)"' \
    | grep -vE '^\s*at (org\.gradle|java\.|jdk\.|kotlin\.|com\.android|org\.jetbrains)' \
    | grep -vE '^\s*\.\.\. [0-9]+ more' \
    | head -150 || true
done
