---
name: starlight-surgical-edit
description: Token-economical editing protocol for large files (>500 lines) in Void Alliances: Starlight, preventing re-read loops under a limited context window. Use when touching MapLayers.kt, ActionDrawerPlanet.kt, FleetTroopScreen.kt, VoidAlliancesApp.kt, or any large Kotlin file.
---
# Starlight Surgical Edit Protocol

For models with a limited context window (200k): avoid the "read -> context compacted -> forgot -> re-read" loop on large files.

## 1. Never Read Giant Files Whole
- Never load files longer than **500 lines** in full.
- Locate exact lines via `grep` / symbol search first, then read only narrow windows of **80–150 lines** around the target region.

## 2. Reconnaissance Budget Before First Edit
- Make the first edit no later than after **4–6 targeted reads/searches**.
- Do not accumulate dozens of repeated reads of the same file.

## 3. Anti-Amnesia After Context Compaction
- After context compaction, **do not** re-read skills or previously inspected files in full.
- Rely on the checkpoint and 1–2 targeted `grep` lookups by specific function names.

## 4. Modularity Instead of File Bloat
- Do not keep growing large files.
- Extract new self-contained logic (overlays, filters, calculations, UI subsections) into separate clean `.kt` files nearby and record them in `repo-map.md`.

## 5. Strict Task Scope
- Do not touch `core/` in purely UI tasks.
- Do not touch locked files without explicit `UNLOCK=`.
- Never split `.kt` files into `.chunks`.
