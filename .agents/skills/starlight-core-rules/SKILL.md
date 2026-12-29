---
name: starlight-core-rules
description: Simulation determinism, economy resources, server contract stability, serialization compatibility, and GoF:A gameplay invariants for the core module in Void Alliances: Starlight. Use whenever editing files under core/.
---
# Starlight Core & Simulation Rules
Apply these invariants to all changes under `core/`.
## 1. Economy & Resources
- Supported resources are strictly **`MTL`, `GAS`, `CRY`**, and premium currency **`VC`**.
- **Never** add `PWR` or win/victory conditions.
- Resources live on **local planet storages**; research and upgrades deduct from the selected owned planet.
- Enforce building level caps (`BalanceConfig.LevelRules`) without breaking legacy saves.
## 2. Determinism & Serialization
- Simulation must be **100% deterministic from `seed`**. Never use `Math.random()` or unseeded `Random`.
- Every new or modified field on `@Serializable` data classes **must have a safe default value** so older JSON saves deserialize cleanly.
## 3. Server Contract Stability
- Never break public contracts of `ServerTransport`, `GameServer`, or `LocalAuthoritativeServer`.
- Keep `core` cleanly decoupled from Android APIs for a future standalone Kotlin/Ktor backend.
## 4. Gameplay Invariants (GoF:A Style)
- **Flagships (`ShipClass.CARRIER`):** mandatory core of combat fleets and planet capture; each keeps its own identity/name by `flagshipId`. On defeat, emergency-warp with heavy damage requiring costly repair instead of permanent loss.
- **Interceptors (`ShipClass.INTERCEPTOR`):** allowed to investigate non-combat anomalies/signals without a flagship.
- **Cargo (`ShipClass.CARGO`):** excluded from orbital combat patrols and combat fleet counts; remains at destination colony after delivery; empty `0`-cargo transfer allowed from any owned colony with cargo ships.
- **PvE vs PvP:** colony capture is strictly from player actions; automated/PvE raids obey `RookieShield`.
## 5. Testing & Code Hygiene
- Never split `.kt` files into `.chunks`.
- Add focused unit tests in `core` for every new rule, edge case, and legacy JSON compatibility path.
## 6. Galaxy, Stars & V66 World Rules
- **Galaxy:** 24 connected systems (`A1..P24`) with a hyper-network and chokepoints (`WARP_RELAY`, `PIRATE_CITADEL`).
- **Star classes:** 7 `StarClass` values (`G, A, K, M, F, PULSAR, BINARY`) under **Variant A** — star class affects only biome composition and anomaly spawn weights, with **no hidden combat or economic penalties**.
- **Gas giants:** `Biome.GAS_GIANT` is strictly non-colonizable and non-capturable (`isColonizable = false`, `isCapturable = false`, 0 slots); it serves as a 3D landmark and source of `GAS_ANOMALY`.
- **Pulsar raid zones:** `StarClass.PULSAR` systems (`Vela X-1`, `Cygni-PSR`) are raid-only zones with 2–3 scorched debris bodies (`isPulsarDebris = true`), no living biomes or gas giants, colonization/capture forbidden due to radiation, and increased combat/crystal anomaly spawns.
- **Species & alliances:** 3 species (`AEGIS`, `VESPERA`, `XYLAR`) with origins and soft doctrines of `5–8%`, **not** diplomatic teams; AI alliances are mixed (inter-species); **`PIRATES` are strictly outside alliances** (`PIRATES_FORBIDDEN`).
- **Commander level & anti-P2W:** XP is earned from construction, trophy repair, technologies, contracts, combat, and reconnaissance; **`VC` speed-ups grant no extra XP**; level governs colony, Flagship, and auto-route limits; colonization is resource-free but capped by the Commander level limit.
- **Tactical recon & logistics:** open view of all 24 systems plus hidden enemy/pirate telemetry (`PlanetIntelReport`, `ScoutFreshness`: `NONE/FRESH/AGING/STALE`); auto-routes are strictly two-way **`A ↔ B`** (no multi-point chains) with `reservePercent` (`0..50`) and safe auto-reverse with `PAUSE_TARGET_CAPTURED` when the target is lost.
- **Save schema:** `CURRENT_SAVE_SCHEMA_VERSION = 2`; all new `@Serializable` fields must have safe defaults.
