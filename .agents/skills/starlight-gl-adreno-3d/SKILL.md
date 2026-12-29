---
name: starlight-gl-adreno-3d
description: Safe OpenGL ES 3.0 / Adreno 3D rendering and allocation-free Compose Canvas rules for Void Alliances: Starlight. Use when editing Shaders.kt, StarSystemRenderer.kt, SystemCameraController.kt, MapLayers.kt, or GalaxyMapAtmosphere.kt.
---
# Starlight GL / Adreno 3D & Canvas Performance

Apply these rules to 3D rendering and high-performance Compose `Canvas` work on Galaxy S23 (Adreno).

## 1. Adreno FP16-Safe GLSL
- Always declare `precision highp float;` in fragment shaders (`STAR_FRAG`, `PULSAR_JET_FRAG`, etc.) to prevent FP16 overflow and banding on Adreno.
- Never call `pow(negative, ...)`: guard bases with `max(x, 0.0001)`.
- Never call `normalize(vec3(0.0))` or divide by zero: check length `> 1e-5` or guard denominators with `max(denom, 0.02)`.
- Clamp `uTime` (for example wrap into `[0, 60]` seconds) to avoid float precision degradation over time.
- Preserve the stable space background (`SPACE_BG_FRAG` from `V65h-1`) and photosphere shoulder roll-off (no blown-out "white pancake" at close zoom).

## 2. Performance: Zero Allocations in the Draw Loop
- Inside `onDrawFrame` and Compose `Canvas`, allow **0 allocations per frame**.
- Pre-cache `Paint`, `Path`, `Brush`, and use primitive arrays (`FloatArray`) instead of `ArrayList<Rect>` or temporary lists.
- Apply strict viewport culling and a label budget with collision culling for dense scenes, including `ДЕМО 300 СИСТЕМ`.

## 3. 3D Scene Visual Constraints
- Pulsar jets are strictly polar (tilt `<= 8°` from the axis, perpendicular to the orbital plane) and must not occlude orbits, ships, or 2D pins.
- `BINARY` star components orbit the barycenter strictly inside the inner orbit with margin.

## 4. Protected Files Protocol
- `StarSystemRenderer.kt`, `SystemCameraController.kt`, and `Shaders.kt` are guarded by `scripts/check_locks.py`.
- Edit them **only** with explicit user permission, referencing `UNLOCK=<files>: <reason>` in the commit message.
