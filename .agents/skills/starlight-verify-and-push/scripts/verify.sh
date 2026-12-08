#!/usr/bin/env bash
set -euo pipefail
echo "==> Checking diff for forbidden Math.random() calls..."
if git diff --unified=0 -- '*.kt' | grep -E '^\+.*Math\.random\(' >/dev/null 2>&1; then
  echo "ERROR: Math.random() detected in Kotlin diff. Use deterministic seed-based RNG."
  exit 1
fi
GRADLE_CMD="gradle"
if ! command -v gradle >/dev/null 2>&1; then
  if [ -x "./gradlew" ]; then
    GRADLE_CMD="./gradlew"
  else
    echo "ERROR: Neither gradle nor ./gradlew found."
    exit 1
  fi
fi
echo "==> Running offline unit tests..."
"$GRADLE_CMD" clean test --offline
echo "==> Running offline Android Kotlin compilation (no assembleDebug)..."
"$GRADLE_CMD" -p androidApp compileDebugKotlin --offline
echo "==> All Starlight offline checks PASSED."
