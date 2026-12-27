#!/usr/bin/env python3
"""Mechanical regression lock checker for Void Alliances: Starlight.

Checks git diff against the base ref/commit for:
1. Edits to files listed in `.agents/locked_files.txt` (unless unlocked via UNLOCK=<name>).
2. Re-introduction of `VisorSideBrackets` or `ContentScale.FillBounds` on `hud_modal_*` / `hud_btn_action_*`.
3. Edits inside paired `// @LOCKED(id=...)` ... `// @END-LOCKED` regions (unless UNLOCK=<id>).
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

LOCKED_LIST_PATH = Path(".agents/locked_files.txt")
PROJECT_STATUS_PATH = Path("PROJECT_STATUS.md")
MAX_PROJECT_STATUS_LINES = 75
MAX_PROJECT_STATUS_BYTES = 10_240
LOCK_START_RE = re.compile(r"//\s*@LOCKED\(id=([^)\s]+)\)")
LOCK_END_RE = re.compile(r"//\s*@END-LOCKED\b")
HUNK_RE = re.compile(r"^@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@")
UNLOCK_MSG_RE = re.compile(r"UNLOCK=([^\s,;]+)")


def run_git(args: list[str], check: bool = True) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        ["git", *args],
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=check,
    )


def ref_exists(ref: str) -> bool:
    return run_git(["rev-parse", "--verify", "--quiet", ref], check=False).returncode == 0


def resolve_diff_mode(explicit_base: str | None) -> tuple[str | None, list[str]]:
    """Returns (base_ref, git_diff_args). If base_ref is None, nothing to check."""
    if explicit_base:
        if not ref_exists(explicit_base):
            raise RuntimeError(f"Base ref '{explicit_base}' does not exist.")
        dirty = bool(run_git(["diff", "--name-only", explicit_base], check=False).stdout.strip())
        if dirty:
            return explicit_base, [explicit_base]
        return explicit_base, [f"{explicit_base}..HEAD"]

    dirty_head = bool(run_git(["diff", "--name-only", "HEAD"], check=False).stdout.strip())
    if dirty_head:
        return "HEAD", ["HEAD"]

    gh_base = os.environ.get("GITHUB_BASE_REF", "").strip()
    if gh_base:
        candidate = f"origin/{gh_base}"
        if ref_exists(candidate):
            return candidate, [f"{candidate}..HEAD"]
        if ref_exists(gh_base):
            return gh_base, [f"{gh_base}..HEAD"]

    if ref_exists("HEAD~1"):
        return "HEAD~1", ["HEAD~1..HEAD"]

    return None, []


def collect_unlocks(diff_against_working_tree: bool) -> set[str]:
    unlocks: set[str] = set()
    env_raw = os.environ.get("UNLOCK", "").strip()
    if env_raw:
        for token in re.split(r"[\s,;]+", env_raw):
            if token:
                unlocks.add(token)

    if not diff_against_working_tree:
        msg_res = run_git(["log", "-1", "--pretty=%B"], check=False)
        if msg_res.returncode == 0:
            for m in UNLOCK_MSG_RE.finditer(msg_res.stdout):
                unlocks.add(m.group(1))
    return unlocks


def load_locked_files() -> list[str]:
    if not LOCKED_LIST_PATH.is_file():
        return []
    entries: list[str] = []
    for raw in LOCKED_LIST_PATH.read_text(encoding="utf-8", errors="replace").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        entries.append(line.replace("\\", "/"))
    return entries


def parse_locked_blocks(lines: list[str], path: str) -> list[tuple[str, int, int]]:
    blocks: list[tuple[str, int, int]] = []
    stack: list[tuple[str, int]] = []
    for idx, line in enumerate(lines, start=1):
        m_start = LOCK_START_RE.search(line)
        if m_start:
            stack.append((m_start.group(1), idx))
            continue
        if LOCK_END_RE.search(line):
            if not stack:
                raise RuntimeError(f"{path}:{idx}: stray // @END-LOCKED without matching // @LOCKED(id=...)")
            lock_id, start_line = stack.pop()
            blocks.append((lock_id, start_line, idx))
    if stack:
        lock_id, start_line = stack[-1]
        raise RuntimeError(f"{path}:{start_line}: unclosed // @LOCKED(id={lock_id}) without // @END-LOCKED")
    return blocks


def is_comment_line(line: str) -> bool:
    stripped = line.lstrip()
    return stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("/*")


def read_target_lines(path: str, against_working_tree: bool) -> list[str]:
    if against_working_tree:
        p = Path(path)
        if not p.is_file():
            return []
        return p.read_text(encoding="utf-8", errors="replace").splitlines()
    res = run_git(["show", f"HEAD:{path}"], check=False)
    if res.returncode != 0:
        return []
    return res.stdout.splitlines()


def read_base_lines(base_ref: str, path: str) -> list[str]:
    res = run_git(["show", f"{base_ref}:{path}"], check=False)
    if res.returncode != 0:
        return []
    return res.stdout.splitlines()


def parse_diff(diff_args: list[str]) -> tuple[list[str], dict[str, list[tuple[int, int]]], dict[str, list[str]]]:
    """Returns (changed_files, hunks_by_file, added_lines_by_file)."""
    names_res = run_git(["diff", "--name-only", "--no-renames", *diff_args])
    changed_files = [line.strip().replace("\\", "/") for line in names_res.stdout.splitlines() if line.strip()]

    patch_res = run_git(["diff", "-U0", "--no-renames", *diff_args])
    hunks_by_file: dict[str, list[tuple[int, int]]] = {}
    added_lines_by_file: dict[str, list[str]] = {}
    current_file: str | None = None

    for line in patch_res.stdout.splitlines():
        if line.startswith("diff --git "):
            current_file = None
            continue
        if line.startswith("+++ b/"):
            current_file = line[6:].strip().replace("\\", "/")
            hunks_by_file.setdefault(current_file, [])
            added_lines_by_file.setdefault(current_file, [])
            continue
        if line.startswith("+++ /dev/null"):
            current_file = None
            continue
        if current_file is None:
            continue
        m_hunk = HUNK_RE.match(line)
        if m_hunk:
            old_start = int(m_hunk.group(1))
            old_count = int(m_hunk.group(2)) if m_hunk.group(2) is not None else 1
            hunks_by_file[current_file].append((old_start, old_count))
            continue
        if line.startswith("+") and not line.startswith("+++"):
            added_lines_by_file[current_file].append(line[1:])

    return changed_files, hunks_by_file, added_lines_by_file


def hunk_overlaps_block(old_start: int, old_count: int, block_start: int, block_end: int) -> bool:
    if old_count == 0:
        # Pure insertion occurs immediately after old_start.
        return block_start <= old_start < block_end
    old_end = old_start + old_count - 1
    return not (old_end < block_start or old_start > block_end)


def check_project_status_limits() -> list[str]:
    if not PROJECT_STATUS_PATH.is_file():
        return []
    raw = PROJECT_STATUS_PATH.read_bytes()
    lines = raw.decode("utf-8", errors="replace").splitlines()
    violations: list[str] = []
    if len(lines) > MAX_PROJECT_STATUS_LINES:
        violations.append(
            f"LOCK VIOLATION: PROJECT_STATUS.md has {len(lines)} lines (limit {MAX_PROJECT_STATUS_LINES}). "
            "Rotate older passes into CHANGELOG.md and keep only current state + last 2-3 passes."
        )
    if len(raw) > MAX_PROJECT_STATUS_BYTES:
        violations.append(
            f"LOCK VIOLATION: PROJECT_STATUS.md has {len(raw)} bytes (limit {MAX_PROJECT_STATUS_BYTES}). "
            "Rotate older passes into CHANGELOG.md and keep only current state + last 2-3 passes."
        )
    return violations


TEXT_CHECK_EXTENSIONS = {".kt", ".kts", ".py", ".md", ".yml", ".yaml", ".json", ".txt", ".xml"}


def check_text_encodings(changed_files: list[str]) -> list[str]:
    """Fail on UTF-8 BOM, invalid UTF-8, or replacement chars in changed text files."""
    violations: list[str] = []
    for changed in changed_files:
        if Path(changed).suffix.lower() not in TEXT_CHECK_EXTENSIONS:
            continue
        path = Path(changed)
        if not path.is_file():
            continue  # deleted file
        raw_bytes = path.read_bytes()
        if raw_bytes.startswith(b"\xef\xbb\xbf"):
            violations.append(f"ENCODING VIOLATION: {changed} starts with a UTF-8 BOM.")
            continue
        try:
            text = raw_bytes.decode("utf-8")
        except UnicodeDecodeError:
            violations.append(f"ENCODING VIOLATION: {changed} is not valid UTF-8.")
            continue
        if "\ufffd" in text:
            violations.append(f"ENCODING VIOLATION: {changed} contains replacement characters (U+FFFD).")
    return violations


def main() -> int:
    parser = argparse.ArgumentParser(description="Verify Void Alliances regression locks.")
    parser.add_argument("--base", help="Base git ref to diff against (e.g. origin/main).")
    args = parser.parse_args()

    status_violations = check_project_status_limits()
    if status_violations:
        print("REGRESSION LOCK CHECK FAILED:", file=sys.stderr)
        for v in status_violations:
            print(f"  - {v}", file=sys.stderr)
        return 1

    try:
        base_ref, diff_args = resolve_diff_mode(args.base)
    except RuntimeError as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    if base_ref is None:
        print("OK: no parent commit or working tree diff found (shallow single commit); skipping lock diff.")
        return 0

    against_working_tree = diff_args == ["HEAD"] or (args.base is not None and ".." not in diff_args[0])
    unlocks = collect_unlocks(against_working_tree)
    locked_files = load_locked_files()
    changed_files, hunks_by_file, added_lines_by_file = parse_diff(diff_args)

    enc_violations = check_text_encodings(changed_files)
    if enc_violations:
        print("ENCODING CHECK FAILED:", file=sys.stderr)
        for v in enc_violations:
            print(f"  - {v}", file=sys.stderr)
        return 1

    violations: list[str] = []

    # 1. Locked files check
    for changed in changed_files:
        basename = Path(changed).name
        for entry in locked_files:
            if changed == entry or basename == entry:
                if basename not in unlocks and entry not in unlocks and changed not in unlocks:
                    violations.append(
                        f"LOCKED FILE modified without UNLOCK={basename}: {changed}"
                    )

    # 2. Forbidden Kotlin patterns
    for changed in changed_files:
        if not changed.endswith(".kt"):
            continue
        added = added_lines_by_file.get(changed, [])
        non_comment_added = [ln for ln in added if not is_comment_line(ln)]

        if any("VisorSideBrackets" in ln for ln in non_comment_added):
            violations.append(
                f"FORBIDDEN REGRESSION in {changed}: `VisorSideBrackets` must not be re-introduced."
            )

        if any(
            token in ln
            for ln in non_comment_added
            for token in ("ContentScale.FillBounds", "hud_modal_", "hud_btn_action_")
        ):
            file_lines = read_target_lines(changed, against_working_tree)
            for idx, ln in enumerate(file_lines):
                if is_comment_line(ln) or "ContentScale.FillBounds" not in ln:
                    continue
                win_start = max(0, idx - 10)
                win_end = min(len(file_lines), idx + 11)
                window = [
                    w for w in file_lines[win_start:win_end] if not is_comment_line(w)
                ]
                joined = "\n".join(window)
                if "hud_modal_" in joined or "hud_btn_action_" in joined:
                    violations.append(
                        f"FORBIDDEN SCALING in {changed}:{idx + 1}: `ContentScale.FillBounds` near `hud_modal_*` / `hud_btn_action_*`."
                    )

    # 3. Inline @LOCKED(id=...) blocks
    for changed in changed_files:
        if not changed.endswith(".kt"):
            continue
        base_lines = read_base_lines(base_ref, changed)
        if base_lines:
            try:
                base_blocks = parse_locked_blocks(base_lines, f"{base_ref}:{changed}")
            except RuntimeError as exc:
                violations.append(str(exc))
                base_blocks = []

            for old_start, old_count in hunks_by_file.get(changed, []):
                for lock_id, b_start, b_end in base_blocks:
                    if hunk_overlaps_block(old_start, old_count, b_start, b_end):
                        if lock_id not in unlocks:
                            violations.append(
                                f"LOCKED SECTION `{lock_id}` ({changed}:{b_start}-{b_end}) modified without UNLOCK={lock_id}."
                            )

        target_lines = read_target_lines(changed, against_working_tree)
        if target_lines:
            try:
                parse_locked_blocks(target_lines, changed)
            except RuntimeError as exc:
                violations.append(str(exc))

    if violations:
        print("REGRESSION LOCK CHECK FAILED:", file=sys.stderr)
        for v in violations:
            print(f"  - {v}", file=sys.stderr)
        return 1

    print(
        f"OK: regression locks passed ({len(changed_files)} changed file(s) checked against {base_ref})."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
