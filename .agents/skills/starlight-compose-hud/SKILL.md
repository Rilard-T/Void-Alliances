---
name: starlight-compose-hud
description: Jetpack Compose UI, Figma Starlight HUD theme, unified interactive buttons with tactile feedback, modal/drawer bounds, sensorLandscape 800x360 layout, and Russian localization rules for androidApp in Void Alliances: Starlight. Use whenever editing files under androidApp/.
---
# Starlight Compose HUD Rules
Apply these standards to all UI work under `androidApp/`.
## 1. Unified Figma Starlight Theme (`VisorStyle.kt`)
Always use `StarlightVisorPalette` / `VisorColors` tokens — never re-introduce race-based UI palettes (`AEGIS / VESPERA / KRYOS` theme switching is removed):
- Backgrounds: `BgDeep` (`#060B14`), `Scrim` (`#040810` @ ~78% alpha), `Surface` (`#0B1422`), `SurfaceElevated` (`#0F1C2E`)
- Borders: `BorderSubtle` (`#1C324A`), `BorderActive` (`#38BDF8`)
- Accents: `AccentPrimary` (`#38BDF8`), `AccentHighlight` (`#22D3EE`), `AccentSoftFill` (`#102A42`)
- Text: `TextPrimary` (`#E6F1FC`), `TextSecondary` (`#7C95B0`)
- Semantics: `Warning` (`#F59E0B`), `Danger` (`#EF4444`), `RivalAccent` (`#818CF8`)
## 2. Unified Interactive Components & Tactile Feedback (Mandatory)
Never build ad-hoc colored buttons (random green, blue, yellow boxes or plain borderless text actions) and never attach bare `.clickable { ... }` without visible press feedback. Use only shared primitives in `VisorStyle.kt`:
- **`VisorPrimaryButton`:** single primary CTA per panel/card (`AccentPrimary` / `AccentHighlight` fill, high-contrast dark label).
- **`VisorSecondaryButton`:** secondary actions (`SurfaceElevated` `#0F1C2E` fill, `1.dp` border, `TextPrimary` label).
- **`VisorChip` / `VisorTab`:** selectors (colonies, tabs, filters) with unmistakable `Selected` vs `Unselected` styling (cyan highlight + border/indicator).
- **`VisorDangerButton`:** destructive actions only (demolish, abandon/cancel), muted dark-red fill with `Danger` (`#EF4444`) border, placed at the bottom of the panel.
- **Press & Haptic Feedback:** every button and chip must animate press state (`MutableInteractionSource` + `collectIsPressedAsState()` -> subtle press scale ~`0.96f`, cyan border/fill flash, shape-clipped ripple, and light `LocalHapticFeedback`).
- **Disabled State:** clearly dimmed (~35% alpha, muted border, no press feedback).
## 3. Panel Craft (Figma Style, No Placeholder Look)
- Translucent dark panel shells (`#0B1422`) with `BorderSubtle` outlines and thin top/corner cyan accents.
- Group stats, resource costs, and counters inside recessed dark wells (`#060B14`) with vector icons beside numbers.
- Show real visual progress bars for active builds, research, and repairs.
## 4. Modal Layer, Drawer Bounds & Z-Order (`VoidAlliancesApp.kt`)
- Render all overlays/modals inside the single top-layer container (`zIndex(40f)`) with click-blocking `VisorModalBackdrop` (`Scrim` 78%) strictly above top HUD, side panels, `ActiveOperationsHud`, and bottom nav.
- Collapse `ActiveOperationsHud` when any modal is open (`forceCollapse = modalOpen`).
- Do not wrap modals in separate Compose `Dialog(...)`; handle back navigation via `BackHandler`.
- Use `VisorModalHeader` (`[ X ]` top-right). Never overlay a floating `ЗАКРЫТЬ` button on top of scrollable lists.
- **Right `ActionDrawer`:** constrain strictly inside the safe vertical bounds between the top HUD bar and bottom navigation bar so it never clips `MTL/GAS/CRY/VC` or hides bottom navigation. Hide 3D base slot callouts while the drawer is open, and avoid rendering an empty black frame during open/close transitions.
- **Toasts / Errors:** render in a styled capsule with background outside `ActiveOperationsHud` (never raw red text floating over space).
## 5. Bottom Navigation & Map HUD
- Keep `ГАЛАКТИКА / СИСТЕМА / БАЗА` strictly centered in the 3-slot `BoxWithConstraints` so contextual buttons never shift navigation.
- On the system map (`MapLayers.kt`), use compact icon badges rather than wide text pills that collide near the star.
- Player/allied fleets (including `CARGO`) must never be tinted red (`Danger`) during any flight phase.
## 6. `sensorLandscape` (`800x360`) & Font Scale (`1.3f`)
- Keep headers, colony selectors, and primary footers fixed outside; put scrollable content inside `LazyColumn(Modifier.weight(1f))`.
- Prefer clean single-column or tabbed layouts inside drawers rather than cramped two-column grids.
- Ensure adequate vertical padding, `lineHeight`, and `heightIn` for `fontScale = 1.3f`; add `@Preview` configs (`800x360` default and `1.3f`) for new or reworked screens.
## 7. Strict UI Boundaries & Russian Localization
- **No 3D combat or cockpits.** Keep 3D models for planets, stars, and ships; battle visualization is strictly 2D tactical/holographic (`HOLO-TABLE` / `GROUND ASSAULT`).
- **Cosmetics:** planets and stars only in `CosmeticScreen` (no ship cosmetics).
- **Russian UI & Consistency:** never leak raw enum names, English building codes (`EMPTY SITE`, `MINE`, `SYARD`, `DEF/ECO/TECH/AUTO`, `LAST BATTLE // REPLAY`), or technical IDs (`CARGO`, `contract.id`, `BATTLE_ANOMALY_...`). Always use `MTL / GAS / CRY`, `ШТАБ` (not `HQ`), and one consistent Russian flagship class name.
