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

TEST_LOG="/tmp/starlight-verify-test.log"
COMPILE_LOG="/tmp/starlight-verify-compile.log"

echo "==> Running offline unit tests..."
if "$GRADLE_CMD" clean test --offline --console=plain >"$TEST_LOG" 2>&1; then
  TEST_SUMMARY=$(grep -E '[0-9]+ tests completed' "$TEST_LOG" | tail -n 1 || true)
  if [ -n "$TEST_SUMMARY" ]; then
    echo "    BUILD SUCCESSFUL ($TEST_SUMMARY) — log: $TEST_LOG"
  else
    echo "    BUILD SUCCESSFUL — log: $TEST_LOG"
  fi
else
  echo "ERROR: Offline unit tests failed. Last 40 lines of $TEST_LOG:"
  tail -n 40 "$TEST_LOG" || true
  exit 1
fi

echo "==> Running offline Android Kotlin compilation (no assembleDebug)..."
if "$GRADLE_CMD" -p androidApp compileDebugKotlin --offline --console=plain >"$COMPILE_LOG" 2>&1; then
  echo "    BUILD SUCCESSFUL — log: $COMPILE_LOG"
else
  echo "ERROR: Android Kotlin compilation failed. Last 40 lines of $COMPILE_LOG:"
  tail -n 40 "$COMPILE_LOG" || true
  exit 1
fi

echo "==> All Starlight offline checks PASSED."
