---
name: starlight-repo-hygiene
description: Read-only tech-debt audit and safe repository hygiene for Void Alliances: Starlight (dead code, docs paths, branches/worktrees, debt markers, status-file limits). Use for repository audits and cleanup checks.
---
# Starlight Repo Hygiene & Tech-Debt Audit

## 1. Read-Only Audit by Default
- When an audit is requested, do **not** modify files, run Gradle, or execute mutating `git` commands.
- Deliver a structured report with ready-to-run safe commands.

## 2. Dead Code Verification
- Before marking any file unused, verify references across the whole repo with `git grep` (`core/` and `androidApp/`).
- Include hidden entry points: `DevMenuDialog.kt`, `VoidAlliancesApp.kt`, `HudMetrics.kt`, `GalaxyMapDemo.kt`.

## 3. `repo-map.md` Sync
- Verify that every listed path actually exists, including test subpackages `combat/`, `fleet/`, `server/`, `progression/`.

## 4. Exact Tech-Debt Marker Search
- Use strictly case-sensitive word-boundary search:
  `git grep -n -E '\b(TODO|FIXME|HACK)\b'`
- Case-insensitive `todo` is forbidden: it produces false positives on `.toDouble()`.

## 5. Branch & Worktree Audit
- Classify local/remote branches (`tmp/*`, `wip/*`, `freebuff/*`, `feat/*`) by `ahead/behind` relative to `origin/main`.
- Branches with unique unmerged commits (`ahead > 0`) must **never** be proposed for deletion without an explicit warning and a diff summary.

## 6. Docs & Release Hygiene
- Check `PROJECT_STATUS.md` limits: `<= 75` lines and `<= 10 240` bytes; rotate older entries into `CHANGELOG.md`.
- Flag dangling `UNLOCK=` references.
- Verify the `enableDevMenu` status before a release build.
