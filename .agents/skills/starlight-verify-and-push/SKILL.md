---
name: starlight-verify-and-push
description: Final verification, invariant audit, Git worktree-safe fast-forward push, and concise reporting for Void Alliances: Starlight. Use before every commit and push in this repository.
---
# Starlight Verify, Commit & Push
Follow this checklist strictly before finishing any task in **Void Alliances: Starlight**.
## 1. Pre-Edit Git Sync
1. Run `git fetch origin` and `git log -n 5 --oneline origin/main`.
2. If local `main` is locked by another worktree, create a temporary branch from `origin/main` (`git checkout -b tmp/<task> origin/main`) and push fast-forward at the end (`git push origin HEAD:main`).
## 2. Scope & Invariant Audit
Before running builds, verify your diff (`git status`, `git diff`):
- **Minimal diff:** touch only files required by the task; no unrelated refactors.
- **Forbidden:** never run local `assembleDebug` (APKs build only in GitHub Actions); never split `.kt` files into `.chunks`; never add `Math.random()` in simulation; never introduce `PWR` or victory conditions; never add 3D combat/cockpits or ship cosmetics.
- **Skills folder:** do not edit files under `.agents/skills/` unless explicitly requested.
- **Docs:** update `PROJECT_STATUS.md` (keep `<= 75` lines: current state + last 2–3 passes, rotating older entries into `CHANGELOG.md`) and `repo-map.md` only if package/file structure changed.
## 3. Mandatory Offline Checks
Run `bash .agents/skills/starlight-verify-and-push/scripts/verify.sh` (incremental `gradle test --offline` + `gradle -p androidApp compileDebugKotlin --offline` by default; pass `--clean` if you suspect a cache issue) or manually run both `gradle test --offline` and `gradle -p androidApp compileDebugKotlin --offline`. Both must finish with `BUILD SUCCESSFUL` and `0 FAILED` after the final code edit.
## 4. Commit, Push & Concise Report
1. Stage only intended repository files.
2. Commit with a clear conventional message (`feat(...)`, `fix(...)`, `ui(...)`).
3. Push fast-forward to `origin/main` (`git push origin HEAD:main`).
4. Keep the final report brief and factual: new commit hash, modified files, and exact PASSED/FAILED + `compileDebugKotlin` results.
