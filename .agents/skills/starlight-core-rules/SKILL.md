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
