#!/usr/bin/env bash
set -euo pipefail

CLEAN_MODE=false
for arg in "$@"; do
  case "$arg" in
    --clean)
      CLEAN_MODE=true
      ;;
    *)
      echo "ERROR: Unknown argument: $arg (supported: --clean)"
      exit 1
      ;;
  esac
done

echo "==> Checking diff for forbidden Math.random() calls..."
if git diff --unified=0 -- '*.kt' | grep -E '^\+.*Math\.random\(' >/dev/null 2>&1; then
  echo "ERROR: Math.random() detected in Kotlin diff. Use deterministic seed-based RNG."
  exit 1
fi

echo "==> Checking regression locks (scripts/check_locks.py)..."
if command -v python3 >/dev/null 2>&1 && python3 --version >/dev/null 2>&1; then
  PY_CMD="python3"
elif command -v python >/dev/null 2>&1 && python --version >/dev/null 2>&1; then
  PY_CMD="python"
else
  echo "ERROR: Python 3 not found for scripts/check_locks.py"
  exit 1
fi
"$PY_CMD" scripts/check_locks.py

resolve_gradle() {
  if [ -x "./gradlew" ]; then
    echo "./gradlew"
    return 0
  fi

  local from_path
  from_path=$(command -v gradle 2>/dev/null || true)
  if [ -n "$from_path" ]; then
    echo "$from_path"
    return 0
  fi

  local candidates=()
  if [ -n "${GRADLE_HOME:-}" ]; then
    candidates+=("$GRADLE_HOME/bin/gradle" "$GRADLE_HOME/bin/gradle.bat")
  fi

  candidates+=(
    /c/Gradle/*/bin/gradle
    /c/Gradle/*/bin/gradle.bat
    /c/ProgramData/chocolatey/bin/gradle
    /c/ProgramData/chocolatey/bin/gradle.bat
    "$HOME/scoop/shims/gradle"
    "$HOME/scoop/shims/gradle.bat"
    "$HOME/.sdkman/candidates/gradle/current/bin/gradle"
    /usr/local/bin/gradle
    /opt/gradle/*/bin/gradle
  )

  local c
  for c in "${candidates[@]}"; do
    if [ -x "$c" ] || { [[ "$c" == *.bat ]] && [ -f "$c" ]; }; then
      echo "$c"
      return 0
    fi
  done

  return 1
}

GRADLE_CMD=$(resolve_gradle || true)
if [ -z "$GRADLE_CMD" ]; then
  echo "ERROR: Gradle not found (checked ./gradlew, PATH, GRADLE_HOME, and standard install paths)."
  echo "Hint: Set GRADLE_HOME or add Gradle's bin/ directory to PATH."
  exit 1
fi
echo "==> Using Gradle: $GRADLE_CMD"

TEST_LOG="/tmp/starlight-verify-test.log"
COMPILE_LOG="/tmp/starlight-verify-compile.log"

if [ "$CLEAN_MODE" = true ]; then
  TEST_TASKS=(clean test --offline --console=plain)
  echo "==> Running offline unit tests (clean)..."
else
  TEST_TASKS=(test --offline --console=plain)
  echo "==> Running offline unit tests (incremental)..."
fi

if "$GRADLE_CMD" "${TEST_TASKS[@]}" >"$TEST_LOG" 2>&1; then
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
