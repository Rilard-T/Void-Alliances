#!/usr/bin/env python3
"""
Headless Blender Cycles GPU planet & cloud texture baker for Void Alliances: Starlight.

Usage:
  blender -b --python scripts/bake_planets_blender.py -- \
      --input qa_runs/planet_raw \
      --output qa_runs/planet_baked \
      --preview qa_runs/planet_preview \
      --only aegis,planet_desert_canyon_01,planet_toxic_01,planet_gas_giant_02,planet_gas_giant_03 \
      --clouds

  blender -b --python scripts/bake_planets_blender.py -- \
      --input qa_runs/planet_raw \
      --output qa_runs/planet_baked \
      --preview qa_runs/planet_preview \
      --all
"""

import argparse
import hashlib
import math
import os
import sys
import time
from dataclasses import dataclass
from typing import Dict, List, Optional, Tuple

import bpy
import numpy as np
from mathutils import Euler, Vector


# ---------------------------------------------------------------------------
# Planet catalog (21 raw inputs + 1 procedural Neptune-like ice giant = 22)
# ---------------------------------------------------------------------------

@dataclass(frozen=True)
class PlanetSpec:
    name: str                  # Canonical output stem (e.g. planet_home_aegis)
    raw_file: Optional[str]    # Filename inside --input, or None if procedural
    biome: str                 # home_aegis, home_vespera, home_xylar, oceanic, volcanic, ice, desert, barren, toxic, gas_giant
    projection: str            # "box" (16:9), "equirect" (2:1), or "procedural"
    aliases: Tuple[str, ...] = ()
    is_homeworld: bool = False
    has_vignette_fix: bool = False
    bump_strength: float = 0.25
    noise_scale: float = 28.0
    voronoi_scale: float = 42.0
    voronoi_weight: float = 0.25
    atmo_color: Tuple[float, float, float] = (0.28, 0.56, 0.95)
    light_tint: Tuple[float, float, float] = (1.00, 0.80, 0.45)


PLANET_CATALOG: List[PlanetSpec] = [
    # 3 Faction homeworlds (16:9 Flow -> Box projection)
    PlanetSpec(
        name="planet_home_aegis",
        raw_file="planet_home_aegis.jpg",
        biome="home_aegis",
        projection="box",
        aliases=("aegis", "home_aegis"),
        is_homeworld=True,
        bump_strength=0.22,
        noise_scale=26.0,
        voronoi_scale=38.0,
        voronoi_weight=0.18,
        atmo_color=(0.24, 0.62, 1.00),
        light_tint=(1.00, 0.84, 0.50),
    ),
    PlanetSpec(
        name="planet_home_vespera",
        raw_file="planet_home_vespera.jpg",
        biome="home_vespera",
        projection="box",
        aliases=("vespera", "home_vespera"),
        is_homeworld=True,
        bump_strength=0.24,
        noise_scale=28.0,
        voronoi_scale=44.0,
        voronoi_weight=0.22,
        atmo_color=(0.45, 0.38, 1.00),
        light_tint=(0.72, 0.88, 1.00),
    ),
    PlanetSpec(
        name="planet_home_xylar",
        raw_file="planet_home_xylar.jpg",
        biome="home_xylar",
        projection="box",
        aliases=("xylar", "home_xylar"),
        is_homeworld=True,
        bump_strength=0.30,
        noise_scale=30.0,
        voronoi_scale=46.0,
        voronoi_weight=0.28,
        atmo_color=(0.42, 0.88, 0.25),
        light_tint=(0.82, 1.00, 0.46),
    ),
    # Barren (16:9 Flow -> Box)
    PlanetSpec(
        name="planet_barren_iron_graphite_02",
        raw_file="planet_barren_iron_graphite_02.jpg",
        biome="barren",
        projection="box",
        bump_strength=0.34,
        noise_scale=32.0,
        voronoi_scale=52.0,
        voronoi_weight=0.38,
        atmo_color=(0.35, 0.40, 0.48),
    ),
    PlanetSpec(
        name="planet_barren_iron_rust_01",
        raw_file="planet_barren_iron_rust_01.jpg",
        biome="barren",
        projection="box",
        bump_strength=0.34,
        noise_scale=32.0,
        voronoi_scale=50.0,
        voronoi_weight=0.36,
        atmo_color=(0.62, 0.36, 0.24),
    ),
    PlanetSpec(
        name="planet_barren_lunar_01",
        raw_file="planet_barren_lunar_01.jpg",
        biome="barren",
        projection="box",
        bump_strength=0.36,
        noise_scale=34.0,
        voronoi_scale=56.0,
        voronoi_weight=0.42,
        atmo_color=(0.42, 0.46, 0.52),
    ),
    PlanetSpec(
        name="planet_barren_lunar_02",
        raw_file="planet_barren_lunar_02.jpg",
        biome="barren",
        projection="box",
        bump_strength=0.36,
        noise_scale=34.0,
        voronoi_scale=56.0,
        voronoi_weight=0.42,
        atmo_color=(0.42, 0.46, 0.52),
    ),
    # Ice / Crystal (16:9 Flow -> Box)
    PlanetSpec(
        name="planet_ice_crystal_01",
        raw_file="planet_ice_crystal_01.jpg",
        biome="ice",
        projection="box",
        bump_strength=0.20,
        noise_scale=24.0,
        voronoi_scale=48.0,
        voronoi_weight=0.34,
        atmo_color=(0.48, 0.80, 1.00),
    ),
    PlanetSpec(
        name="planet_ice_crystal_02",
        raw_file="planet_ice_crystal_02.jpg",
        biome="ice",
        projection="box",
        bump_strength=0.22,
        noise_scale=26.0,
        voronoi_scale=52.0,
        voronoi_weight=0.38,
        atmo_color=(0.52, 0.78, 1.00),
    ),
    # Oceanic / Terran (16:9 Flow -> Box)
    PlanetSpec(
        name="planet_oceanic_01",
        raw_file="planet_oceanic_01.jpg",
        biome="oceanic",
        projection="box",
        bump_strength=0.20,
        noise_scale=26.0,
        voronoi_scale=38.0,
        voronoi_weight=0.16,
        atmo_color=(0.24, 0.64, 1.00),
    ),
    PlanetSpec(
        name="planet_oceanic_02",
        raw_file="planet_oceanic_02.jpg",
        biome="oceanic",
        projection="box",
        bump_strength=0.20,
        noise_scale=26.0,
        voronoi_scale=38.0,
        voronoi_weight=0.16,
        atmo_color=(0.24, 0.68, 0.96),
    ),
    # Rocky / Mineral (16:9 Flow -> has deep slate-blue oceans + rocky continents!)
    PlanetSpec(
        name="planet_rocky_mineral_01",
        raw_file="planet_rocky_mineral_01.jpg",
        biome="rocky_mineral",
        projection="box",
        bump_strength=0.26,
        noise_scale=28.0,
        voronoi_scale=44.0,
        voronoi_weight=0.22,
        atmo_color=(0.42, 0.64, 0.88),
    ),
    PlanetSpec(
        name="planet_rocky_mineral_02",
        raw_file="planet_rocky_mineral_02.jpg",
        biome="rocky_mineral",
        projection="box",
        bump_strength=0.26,
        noise_scale=28.0,
        voronoi_scale=44.0,
        voronoi_weight=0.22,
        atmo_color=(0.38, 0.62, 0.88),
    ),
    # Volcanic (16:9 Flow -> Box)
    PlanetSpec(
        name="planet_volcanic_01",
        raw_file="planet_volcanic_01.jpg",
        biome="volcanic",
        projection="box",
        bump_strength=0.34,
        noise_scale=30.0,
        voronoi_scale=44.0,
        voronoi_weight=0.32,
        atmo_color=(0.95, 0.34, 0.12),
    ),
    PlanetSpec(
        name="planet_volcanic_02",
        raw_file="planet_volcanic_02.jpg",
        biome="volcanic",
        projection="box",
        bump_strength=0.34,
        noise_scale=30.0,
        voronoi_scale=44.0,
        voronoi_weight=0.32,
        atmo_color=(0.95, 0.30, 0.10),
    ),
    PlanetSpec(
        name="planet_volcanic_03",
        raw_file="planet_volcanic_03.jpg",
        biome="volcanic",
        projection="box",
        bump_strength=0.34,
        noise_scale=30.0,
        voronoi_scale=44.0,
        voronoi_weight=0.32,
        atmo_color=(0.95, 0.38, 0.14),
    ),
    # 2K 2:1 Equirectangular inputs
    PlanetSpec(
        name="planet_desert_canyon_01",
        raw_file="planter_desert_01.jpeg",
        biome="desert",
        projection="equirect",
        aliases=("desert_canyon_01", "planter_desert_01"),
        has_vignette_fix=True,
        bump_strength=0.30,
        noise_scale=32.0,
        voronoi_scale=48.0,
        voronoi_weight=0.28,
        atmo_color=(0.86, 0.54, 0.30),
    ),
    PlanetSpec(
        name="planet_toxic_01",
        raw_file="planet_toxic_01.jpeg",
        biome="toxic",
        projection="equirect",
        aliases=("toxic_01",),
        has_vignette_fix=True,
        bump_strength=0.32,
        noise_scale=30.0,
        voronoi_scale=50.0,
        voronoi_weight=0.34,
        atmo_color=(0.56, 0.86, 0.18),
    ),
    PlanetSpec(
        name="planet_toxic_02",
        raw_file="planet_toxic_02.jpeg",
        biome="toxic",
        projection="equirect",
        aliases=("toxic_02",),
        has_vignette_fix=True,
        bump_strength=0.32,
        noise_scale=30.0,
        voronoi_scale=50.0,
        voronoi_weight=0.34,
        atmo_color=(0.50, 0.84, 0.22),
    ),
    PlanetSpec(
        name="planet_gas_giant_01",
        raw_file="planet_gas_giant_01.jpeg",
        biome="gas_giant",
        projection="equirect",
        aliases=("gas_giant_01",),
        has_vignette_fix=True,
        bump_strength=0.0,
        atmo_color=(0.86, 0.68, 0.44),
    ),
    PlanetSpec(
        name="planet_gas_giant_02",
        raw_file="planet_gas_giant_02.jpeg",
        biome="gas_giant",
        projection="equirect",
        aliases=("gas_giant_02",),
        has_vignette_fix=True,
        bump_strength=0.0,
        atmo_color=(0.54, 0.68, 0.92),
    ),
    # 22nd planet: procedural Neptune-like sapphire-teal ice giant
    PlanetSpec(
        name="planet_gas_giant_03",
        raw_file=None,
        biome="gas_giant",
        projection="procedural",
        aliases=("gas_giant_03", "neptune"),
        bump_strength=0.0,
        atmo_color=(0.24, 0.68, 1.00),
    ),
]


def resolve_planet_list(only_arg: Optional[str], run_all: bool) -> List[PlanetSpec]:
    if run_all or not only_arg:
        return list(PLANET_CATALOG)
    lookup: Dict[str, PlanetSpec] = {}
    for spec in PLANET_CATALOG:
        lookup[spec.name.lower()] = spec
        for alias in spec.aliases:
            lookup[alias.lower()] = spec
    selected: List[PlanetSpec] = []
    seen = set()
    for token in only_arg.split(","):
        key = token.strip().lower()
        if not key:
            continue
        if key not in lookup:
            raise ValueError(f"Unknown planet '{token}'. Valid names: {[p.name for p in PLANET_CATALOG]}")
        spec = lookup[key]
        if spec.name not in seen:
            selected.append(spec)
            seen.add(spec.name)
    return selected


# ---------------------------------------------------------------------------
# Cycles GPU / Scene utilities
# ---------------------------------------------------------------------------

def configure_cycles(scene: bpy.types.Scene, samples: int = 16, use_denoising: bool = False) -> str:
    scene.render.engine = "CYCLES"
    scene.cycles.samples = samples
    scene.cycles.use_adaptive_sampling = False
    scene.cycles.use_denoising = use_denoising
    scene.cycles.max_bounces = 2
    scene.cycles.diffuse_bounces = 1
    scene.cycles.glossy_bounces = 1
    scene.cycles.transmission_bounces = 0
    scene.cycles.volume_bounces = 0
    scene.cycles.transparent_max_bounces = 2

    prefs = bpy.context.preferences.addons["cycles"].preferences
    chosen_backend = "CPU"
    for backend in ("OPTIX", "CUDA"):
        try:
            prefs.compute_device_type = backend
            prefs.refresh_devices()
            gpu_devices = [d for d in prefs.devices if d.type == backend]
            if gpu_devices:
                for d in prefs.devices:
                    d.use = (d.type == backend)
                scene.cycles.device = "GPU"
                chosen_backend = f"{backend} ({gpu_devices[0].name})"
                break
        except Exception:
            continue

    if chosen_backend == "CPU":
        prefs.compute_device_type = "NONE"
        scene.cycles.device = "CPU"

    if use_denoising:
        scene.cycles.denoiser = "OPTIX" if chosen_backend.startswith("OPTIX") else "OPENIMAGEDENOISE"

    # Keep color management strictly Standard / neutral for accurate texture baking
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
    scene.view_settings.exposure = 0.0
    scene.view_settings.gamma = 1.0
    return chosen_backend


def clear_scene() -> None:
    bpy.ops.wm.read_factory_settings(use_empty=True)


def create_uv_sphere(name: str = "PlanetSphere", segments: int = 128, rings: int = 64, radius: float = 1.0) -> bpy.types.Object:
    bpy.ops.mesh.primitive_uv_sphere_add(
        segments=segments,
        ring_count=rings,
        radius=radius,
        location=(0.0, 0.0, 0.0),
    )
    obj = bpy.context.active_object
    obj.name = name
    for poly in obj.data.polygons:
        poly.use_smooth = True
    return obj


# ---------------------------------------------------------------------------
# Numpy <-> Blender Image helpers (zero external deps, pure Blender + numpy)
# ---------------------------------------------------------------------------

def image_to_numpy(img: bpy.types.Image) -> np.ndarray:
    """Returns float32 array of shape (H, W, 4) with row 0 at TOP of image (north)."""
    w, h = img.size[0], img.size[1]
    buf = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(buf)
    arr = buf.reshape((h, w, 4))
    # Blender stores row 0 at bottom; flip vertically so row 0 is top (north pole).
    return np.ascontiguousarray(arr[::-1, :, :])


def numpy_to_image(name: str, arr: np.ndarray, is_data: bool = False, has_alpha: bool = True) -> bpy.types.Image:
    """Creates a Blender image from (H, W, 3|4) float32 array (row 0 = top)."""
    h, w, c = arr.shape
    if c == 3:
        rgba = np.ones((h, w, 4), dtype=np.float32)
        rgba[:, :, :3] = arr
    else:
        rgba = arr.astype(np.float32, copy=False)
    # Flip back to Blender bottom-up layout
    flipped = np.ascontiguousarray(rgba[::-1, :, :])
    if name in bpy.data.images:
        bpy.data.images.remove(bpy.data.images[name])
    img = bpy.data.images.new(name, width=w, height=h, alpha=has_alpha, float_buffer=False)
    img.colorspace_settings.name = "Non-Color" if is_data else "sRGB"
    img.pixels.foreach_set(flipped.ravel())
    img.pack()
    return img


def save_numpy_image(arr: np.ndarray, filepath: str, file_format: str = "WEBP", quality: int = 90, has_alpha: bool = False, is_data: bool = False) -> None:
    """Saves a (H, W, 3|4) float32 [0..1] array via Blender's native encoder."""
    os.makedirs(os.path.dirname(filepath), exist_ok=True)
    h, w, c = arr.shape
    clamped = np.clip(arr, 0.0, 1.0)
    tmp_name = f"_tmp_save_{os.path.basename(filepath)}"
    img = numpy_to_image(tmp_name, clamped, is_data=is_data, has_alpha=has_alpha)

    scene = bpy.context.scene
    old_fmt = scene.render.image_settings.file_format
    old_mode = scene.render.image_settings.color_mode
    old_qual = scene.render.image_settings.quality
    old_depth = scene.render.image_settings.color_depth
    old_vt = scene.view_settings.view_transform
    old_look = scene.view_settings.look

    try:
        scene.view_settings.view_transform = "Standard"
        scene.view_settings.look = "None"
        scene.render.image_settings.file_format = file_format
        scene.render.image_settings.color_mode = "RGBA" if has_alpha else "RGB"
        scene.render.image_settings.color_depth = "8"
        if file_format in ("WEBP", "JPEG"):
            scene.render.image_settings.quality = quality
        # Note: save_render applies view transform to float images; using img.save_render
        # on Non-Color data images with Standard view_transform writes raw 8-bit values accurately.
        # For sRGB images stored in sRGB byte buffer, save_render writes exact sRGB bytes.
        img.save_render(filepath, scene=scene)
    finally:
        scene.render.image_settings.file_format = old_fmt
        scene.render.image_settings.color_mode = old_mode
        scene.render.image_settings.quality = old_qual
        scene.render.image_settings.color_depth = old_depth
        scene.view_settings.view_transform = old_vt
        scene.view_settings.look = old_look
        if tmp_name in bpy.data.images:
            bpy.data.images.remove(bpy.data.images[tmp_name])


def resize_bilinear(arr: np.ndarray, new_h: int, new_w: int) -> np.ndarray:
    """Fast vectorized bilinear resize in numpy for (H, W, C) float32 arrays."""
    h, w, c = arr.shape
    if h == new_h and w == new_w:
        return arr.copy()
    y = np.linspace(0.0, h - 1.0, new_h, dtype=np.float32)
    x = np.linspace(0.0, w - 1.0, new_w, dtype=np.float32)
    y0 = np.floor(y).astype(np.int32)
    x0 = np.floor(x).astype(np.int32)
    y1 = np.minimum(y0 + 1, h - 1)
    x1 = np.minimum(x0 + 1, w - 1)
    wy = (y - y0)[:, None, None]
    wx = (x - x0)[None, :, None]
    top = arr[y0][:, x0] * (1.0 - wx) + arr[y0][:, x1] * wx
    bot = arr[y1][:, x0] * (1.0 - wx) + arr[y1][:, x1] * wx
    return (top * (1.0 - wy) + bot * wy).astype(np.float32)


def box_blur_2d(arr: np.ndarray, radius: int, wrap_x: bool = True) -> np.ndarray:
    """Separable box blur for 2D float32 arrays, wrapping horizontally on equirect maps."""
    if radius <= 0:
        return arr
    out = arr.astype(np.float32, copy=True)
    # Horizontal pass
    k = 2 * radius + 1
    if wrap_x:
        padded = np.concatenate([out[:, -radius:], out, out[:, :radius]], axis=1)
    else:
        padded = np.pad(out, ((0, 0), (radius, radius)), mode="edge")
    csum = np.cumsum(np.pad(padded, ((0, 0), (1, 0)), mode="constant"), axis=1)
    out = (csum[:, k:] - csum[:, :-k]) / float(k)
    # Vertical pass
    padded = np.pad(out, ((radius, radius), (0, 0)), mode="edge")
    csum = np.cumsum(np.pad(padded, ((1, 0), (0, 0)), mode="constant"), axis=0)
    out = (csum[k:, :] - csum[:-k, :]) / float(k)
    return out


def dilate_mask(mask: np.ndarray, radius: int) -> np.ndarray:
    """Fast approximate dilation via box blur + threshold/rescale."""
    if radius <= 0:
        return mask
    blurred = box_blur_2d(mask, radius=radius, wrap_x=True)
    return np.clip(blurred * ((2 * radius + 1) * 0.65), 0.0, 1.0)


# ---------------------------------------------------------------------------
# 2:1 Equirectangular preprocessing (vignette fix + seam cross-blend + pole fix)
# ---------------------------------------------------------------------------

def resize_bicubic(arr: np.ndarray, new_h: int, new_w: int) -> np.ndarray:
    """Sharp Catmull-Rom bicubic resize in numpy for (H, W, C) float32 arrays (wraps X seamlessly)."""
    h, w, c = arr.shape
    if h == new_h and w == new_w:
        return arr.copy()

    def catmull_weights(t: np.ndarray):
        t2 = t * t
        t3 = t2 * t
        w0 = -0.5 * t + t2 - 0.5 * t3
        w1 = 1.0 - 2.5 * t2 + 1.5 * t3
        w2 = 0.5 * t + 2.0 * t2 - 1.5 * t3
        w3 = -0.5 * t2 + 0.5 * t3
        return w0, w1, w2, w3

    # Horizontal pass (periodic wrap in X)
    x = (np.arange(new_w, dtype=np.float32) + 0.5) * (w / float(new_w)) - 0.5
    x0 = np.floor(x).astype(np.int32)
    tx = (x - x0)[None, :, None]
    wx0, wx1, wx2, wx3 = catmull_weights(tx)
    ix0 = (x0 - 1) % w
    ix1 = x0 % w
    ix2 = (x0 + 1) % w
    ix3 = (x0 + 2) % w
    tmp = (
        arr[:, ix0, :] * wx0
        + arr[:, ix1, :] * wx1
        + arr[:, ix2, :] * wx2
        + arr[:, ix3, :] * wx3
    )

    # Vertical pass (clamped at poles)
    y = (np.arange(new_h, dtype=np.float32) + 0.5) * (h / float(new_h)) - 0.5
    y0 = np.floor(y).astype(np.int32)
    ty = (y - y0)[:, None, None]
    wy0, wy1, wy2, wy3 = catmull_weights(ty)
    iy0 = np.clip(y0 - 1, 0, h - 1)
    iy1 = np.clip(y0, 0, h - 1)
    iy2 = np.clip(y0 + 1, 0, h - 1)
    iy3 = np.clip(y0 + 2, 0, h - 1)
    out = (
        tmp[iy0, :, :] * wy0
        + tmp[iy1, :, :] * wy1
        + tmp[iy2, :, :] * wy2
        + tmp[iy3, :, :] * wy3
    )
    return np.clip(out, 0.0, 1.0).astype(np.float32)


def unsharp_mask(arr: np.ndarray, amount: float = 0.35, radius: int = 1) -> np.ndarray:
    """Subtle crisp unsharp mask preserving fine craters, coastlines, and lava cracks."""
    out = np.empty_like(arr)
    for ch in range(arr.shape[2]):
        blurred = box_blur_2d(arr[:, :, ch], radius=radius, wrap_x=True)
        out[:, :, ch] = np.clip(arr[:, :, ch] + amount * (arr[:, :, ch] - blurred), 0.0, 1.0)
    return out


def preprocess_equirect_image(raw_path: str, spec: PlanetSpec, target_w: int = 2048) -> bpy.types.Image:
    """
    Loads any equirectangular planet map (both 16:9 Flow maps and 2:1 2K maps),
    fixes lateral edge vignetting (especially strong on planet_gas_giant_02),
    applies a C1-continuous 4.5% horizontal cross-blend across lon = +-180 deg,
    softens polar pinching on the top/bottom 2.5% rows while keeping real polar
    caps intact, and performs sharp Catmull-Rom bicubic upscaling to target_w x target_w/2.
    """
    src = bpy.data.images.load(raw_path, check_existing=False)
    arr = image_to_numpy(src)[:, :, :3]
    bpy.data.images.remove(src)
    h, w, _ = arr.shape

    # 1. Lateral vignetting correction
    mid_l = int(w * 0.22)
    mid_r = int(w * 0.78)
    blur_r = max(12, int(w * 0.035))
    if spec.biome == "gas_giant":
        for ch in range(3):
            row_ref = np.mean(arr[:, mid_l:mid_r, ch], axis=1, keepdims=True)
            pad = np.pad(arr[:, :, ch], ((0, 0), (blur_r, blur_r)), mode="edge")
            cs = np.cumsum(np.pad(pad, ((0, 0), (1, 0)), mode="constant"), axis=1)
            k = 2 * blur_r + 1
            prof = (cs[:, k:] - cs[:, :-k]) / float(k)
            prof = box_blur_2d(prof, radius=max(4, h // 96), wrap_x=False)
            row_ref_s = box_blur_2d(np.repeat(row_ref, w, axis=1), radius=max(4, h // 96), wrap_x=False)

            xs = np.linspace(0.0, 1.0, w, dtype=np.float32)
            edge_dist = np.minimum(xs, 1.0 - xs)
            edge_w = np.clip((0.24 - edge_dist) / 0.24, 0.0, 1.0)
            edge_w = 0.5 - 0.5 * np.cos(math.pi * edge_w)

            ratio = np.clip(row_ref_s / np.maximum(prof, 0.04), 0.78, 2.35)
            gain = 1.0 + (ratio - 1.0) * edge_w[None, :]
            arr[:, :, ch] = np.clip(arr[:, :, ch] * gain, 0.0, 1.0)
    else:
        lum = 0.2126 * arr[:, :, 0] + 0.7152 * arr[:, :, 1] + 0.0722 * arr[:, :, 2]
        mid_y0, mid_y1 = int(h * 0.15), int(h * 0.85)
        col_lum = np.mean(lum[mid_y0:mid_y1, :], axis=0)
        ref_lum = float(np.mean(col_lum[mid_l:mid_r]))
        pad = np.pad(col_lum, (blur_r, blur_r), mode="edge")
        cs = np.cumsum(np.pad(pad, (1, 0), mode="constant"))
        k = 2 * blur_r + 1
        col_smooth = (cs[k:] - cs[:-k]) / float(k)
        xs = np.linspace(0.0, 1.0, w, dtype=np.float32)
        edge_dist = np.minimum(xs, 1.0 - xs)
        edge_w = np.clip((0.12 - edge_dist) / 0.12, 0.0, 1.0)
        edge_w = 0.5 - 0.5 * np.cos(math.pi * edge_w)
        ratio = np.clip(ref_lum / np.maximum(col_smooth, 0.05), 0.92, 1.30)
        ratio = np.where(ratio > 1.04, ratio, 1.0)
        gain = 1.0 + (ratio - 1.0) * edge_w
        arr = np.clip(arr * gain[None, :, None], 0.0, 1.0)

    # 2. Seamless horizontal cross-blend (4.5% overlap across lon = +-180 deg)
    m = max(16, int(w * 0.045))
    w_out = w - m
    out = np.empty((h, w_out, 3), dtype=np.float32)
    t = (np.arange(m, dtype=np.float32) + 0.5) / float(m)
    alpha = (0.5 - 0.5 * np.cos(math.pi * t))[None, :, None]
    out[:, :m, :] = arr[:, w - m:, :] * (1.0 - alpha) + arr[:, :m, :] * alpha
    out[:, m:, :] = arr[:, m:w_out, :]

    # 3. Sharp Catmull-Rom bicubic resize to clean 2:1 target resolution
    target_h = target_w // 2
    out = resize_bicubic(out, target_h, target_w)
    if w < target_w and spec.biome != "gas_giant":
        # Gentle unsharp mask (0.14) — keeps craters/coasts crisp without oversharpening or haloing
        out = unsharp_mask(out, amount=0.14, radius=1)

    # 4. Gentle polar pinch softening (top & bottom 2.5% rows converge smoothly to pole mean)
    pole_rows = max(6, int(target_h * 0.025))
    for i in range(pole_rows):
        f = 1.0 - (float(i) / float(pole_rows))
        w_pole = f * f * (3.0 - 2.0 * f)
        n_mean = np.mean(out[i, :, :], axis=0, keepdims=True)
        out[i, :, :] = out[i, :, :] * (1.0 - w_pole) + n_mean * w_pole
        s_idx = target_h - 1 - i
        s_mean = np.mean(out[s_idx, :, :], axis=0, keepdims=True)
        out[s_idx, :, :] = out[s_idx, :, :] * (1.0 - w_pole) + s_mean * w_pole

    return numpy_to_image(f"prep_{spec.name}", out, is_data=False, has_alpha=False)


# ---------------------------------------------------------------------------
# Cycles Baking Material Builders
# ---------------------------------------------------------------------------

def build_procedural_ice_giant_nodes(nt: bpy.types.NodeTree) -> Tuple[bpy.types.NodeSocket, bpy.types.NodeSocket]:
    """
    Procedural Neptune-like sapphire-turquoise ice giant (planet_gas_giant_03).
    Pure 3D Object Coordinates -> 0 meridian seam, 0 polar pinch.
    Returns (albedo_color_socket, bump_height_socket_or_None).
    """
    nodes = nt.nodes
    links = nt.links

    tex_coord = nodes.new("ShaderNodeTexCoord")

    # 1. Domain warp for turbulent atmospheric belts
    warp_noise = nodes.new("ShaderNodeTexNoise")
    warp_noise.inputs["Scale"].default_value = 2.6
    warp_noise.inputs["Detail"].default_value = 8.0
    warp_noise.inputs["Roughness"].default_value = 0.58
    warp_noise.inputs["Distortion"].default_value = 0.65
    links.new(tex_coord.outputs["Object"], warp_noise.inputs["Vector"])

    # Separate XYZ to get latitude Z
    sep = nodes.new("ShaderNodeSeparateXYZ")
    links.new(tex_coord.outputs["Object"], sep.inputs["Vector"])

    # Fine zonal turbulence
    fine_mapping = nodes.new("ShaderNodeMapping")
    fine_mapping.inputs["Scale"].default_value = (1.4, 1.4, 7.5)
    links.new(tex_coord.outputs["Object"], fine_mapping.inputs["Vector"])

    fine_noise = nodes.new("ShaderNodeTexNoise")
    fine_noise.inputs["Scale"].default_value = 3.2
    fine_noise.inputs["Detail"].default_value = 10.0
    fine_noise.inputs["Roughness"].default_value = 0.62
    fine_noise.inputs["Distortion"].default_value = 1.2
    links.new(fine_mapping.outputs["Vector"], fine_noise.inputs["Vector"])

    # Combine Z + warp * 0.16 + fine * 0.08
    m_warp = nodes.new("ShaderNodeMath")
    m_warp.operation = "MULTIPLY"
    m_warp.inputs[1].default_value = 0.18
    links.new(warp_noise.outputs["Fac"], m_warp.inputs[0])

    m_fine = nodes.new("ShaderNodeMath")
    m_fine.operation = "MULTIPLY"
    m_fine.inputs[1].default_value = 0.10
    links.new(fine_noise.outputs["Fac"], m_fine.inputs[0])

    add_z1 = nodes.new("ShaderNodeMath")
    add_z1.operation = "ADD"
    links.new(sep.outputs["Z"], add_z1.inputs[0])
    links.new(m_warp.outputs["Value"], add_z1.inputs[1])

    add_z2 = nodes.new("ShaderNodeMath")
    add_z2.operation = "ADD"
    links.new(add_z1.outputs["Value"], add_z2.inputs[0])
    links.new(m_fine.outputs["Value"], add_z2.inputs[1])

    # Sine-banded coordinate mapped to 0..1
    band_freq = nodes.new("ShaderNodeMath")
    band_freq.operation = "MULTIPLY"
    band_freq.inputs[1].default_value = 8.5
    links.new(add_z2.outputs["Value"], band_freq.inputs[0])

    band_sin = nodes.new("ShaderNodeMath")
    band_sin.operation = "SINE"
    links.new(band_freq.outputs["Value"], band_sin.inputs[0])

    band_map = nodes.new("ShaderNodeMapRange")
    band_map.inputs["From Min"].default_value = -1.0
    band_map.inputs["From Max"].default_value = 1.0
    links.new(band_sin.outputs["Value"], band_map.inputs["Value"])

    # Mix banded pattern with subtle latitudinal darkening near poles
    lat_abs = nodes.new("ShaderNodeMath")
    lat_abs.operation = "ABSOLUTE"
    links.new(sep.outputs["Z"], lat_abs.inputs[0])

    band_mix = nodes.new("ShaderNodeMix")
    band_mix.data_type = "FLOAT"
    band_mix.inputs["Factor"].default_value = 0.35
    links.new(band_map.outputs["Result"], band_mix.inputs["A"])
    links.new(fine_noise.outputs["Fac"], band_mix.inputs["B"])

    # Main sapphire-cerulean-turquoise palette
    ramp = nodes.new("ShaderNodeValToRGB")
    elts = ramp.color_ramp.elements
    elts[0].position = 0.08
    elts[0].color = (0.014, 0.048, 0.195, 1.0)   # Deep sapphire belt
    elts[1].position = 0.92
    elts[1].color = (0.145, 0.560, 0.780, 1.0)   # Bright turquoise-cyan zone
    e1 = ramp.color_ramp.elements.new(0.36)
    e1.color = (0.030, 0.135, 0.420, 1.0)        # Royal cobalt
    e2 = ramp.color_ramp.elements.new(0.66)
    e2.color = (0.068, 0.320, 0.640, 1.0)        # Cerulean azure
    links.new(band_mix.outputs["Result"], ramp.inputs["Fac"])

    # 2. Thin bright pale-cyan methane cirrus streaks
    cirrus_map = nodes.new("ShaderNodeMapping")
    cirrus_map.inputs["Scale"].default_value = (1.1, 1.1, 14.0)
    links.new(tex_coord.outputs["Object"], cirrus_map.inputs["Vector"])

    cirrus_noise = nodes.new("ShaderNodeTexNoise")
    cirrus_noise.inputs["Scale"].default_value = 2.8
    cirrus_noise.inputs["Detail"].default_value = 9.0
    cirrus_noise.inputs["Roughness"].default_value = 0.55
    cirrus_noise.inputs["Distortion"].default_value = 0.85
    links.new(cirrus_map.outputs["Vector"], cirrus_noise.inputs["Vector"])

    cirrus_ramp = nodes.new("ShaderNodeValToRGB")
    cirrus_ramp.color_ramp.elements[0].position = 0.67
    cirrus_ramp.color_ramp.elements[0].color = (0.0, 0.0, 0.0, 1.0)
    cirrus_ramp.color_ramp.elements[1].position = 0.84
    cirrus_ramp.color_ramp.elements[1].color = (0.72, 0.72, 0.72, 1.0)
    links.new(cirrus_noise.outputs["Fac"], cirrus_ramp.inputs["Fac"])

    mix_cirrus = nodes.new("ShaderNodeMix")
    mix_cirrus.data_type = "RGBA"
    mix_cirrus.inputs["B"].default_value = (0.62, 0.90, 0.98, 1.0)
    links.new(cirrus_ramp.outputs["Color"], mix_cirrus.inputs["Factor"])
    links.new(ramp.outputs["Color"], mix_cirrus.inputs["A"])

    # 3. Two soft anticyclonic storm ovals (Great Dark Spot + smaller companion vortex)
    def add_storm_oval(in_color_sock, center_vec, scale_vec, storm_col, strength):
        sub = nodes.new("ShaderNodeVectorMath")
        sub.operation = "SUBTRACT"
        sub.inputs[1].default_value = center_vec
        links.new(tex_coord.outputs["Object"], sub.inputs[0])

        mul = nodes.new("ShaderNodeVectorMath")
        mul.operation = "MULTIPLY"
        mul.inputs[1].default_value = scale_vec
        links.new(sub.outputs["Vector"], mul.inputs[0])

        vlen = nodes.new("ShaderNodeVectorMath")
        vlen.operation = "LENGTH"
        links.new(mul.outputs["Vector"], vlen.inputs[0])

        # Perturb oval edge slightly with warp_noise
        n_off = nodes.new("ShaderNodeMath")
        n_off.operation = "MULTIPLY"
        n_off.inputs[1].default_value = 0.14
        links.new(warp_noise.outputs["Fac"], n_off.inputs[0])

        d_pert = nodes.new("ShaderNodeMath")
        d_pert.operation = "ADD"
        links.new(vlen.outputs["Value"], d_pert.inputs[0])
        links.new(n_off.outputs["Value"], d_pert.inputs[1])

        sramp = nodes.new("ShaderNodeValToRGB")
        sramp.color_ramp.elements[0].position = 0.08
        sramp.color_ramp.elements[0].color = (strength, strength, strength, 1.0)
        sramp.color_ramp.elements[1].position = 0.42
        sramp.color_ramp.elements[1].color = (0.0, 0.0, 0.0, 1.0)
        links.new(d_pert.outputs["Value"], sramp.inputs["Fac"])

        smix = nodes.new("ShaderNodeMix")
        smix.data_type = "RGBA"
        smix.inputs["B"].default_value = storm_col
        links.new(sramp.outputs["Color"], smix.inputs["Factor"])
        links.new(in_color_sock, smix.inputs["A"])
        return smix.outputs["Result"]

    # Primary Great Dark Spot (southern mid-latitude, front-facing)
    c_storm1 = add_storm_oval(
        mix_cirrus.outputs["Result"],
        center_vec=(0.76, -0.52, -0.38),
        scale_vec=(1.1, 1.1, 2.3),
        storm_col=(0.008, 0.025, 0.125, 1.0),
        strength=0.82,
    )
    # Pale methane companion cloud beside the dark spot
    c_storm2 = add_storm_oval(
        c_storm1,
        center_vec=(0.74, -0.54, -0.25),
        scale_vec=(1.6, 1.6, 4.0),
        storm_col=(0.70, 0.94, 1.00, 1.0),
        strength=0.58,
    )
    # Secondary soft turquoise oval in northern hemisphere
    c_storm3 = add_storm_oval(
        c_storm2,
        center_vec=(-0.62, 0.68, 0.39),
        scale_vec=(1.5, 1.5, 2.8),
        storm_col=(0.20, 0.66, 0.84, 1.0),
        strength=0.55,
    )

    # Subtle polar hood deepening
    pole_ramp = nodes.new("ShaderNodeValToRGB")
    pole_ramp.color_ramp.elements[0].position = 0.72
    pole_ramp.color_ramp.elements[0].color = (0.0, 0.0, 0.0, 1.0)
    pole_ramp.color_ramp.elements[1].position = 1.00
    pole_ramp.color_ramp.elements[1].color = (0.35, 0.35, 0.35, 1.0)
    links.new(lat_abs.outputs["Value"], pole_ramp.inputs["Fac"])

    pole_mix = nodes.new("ShaderNodeMix")
    pole_mix.data_type = "RGBA"
    pole_mix.inputs["B"].default_value = (0.015, 0.075, 0.240, 1.0)
    links.new(pole_ramp.outputs["Color"], pole_mix.inputs["Factor"])
    links.new(c_storm3, pole_mix.inputs["A"])

    return pole_mix.outputs["Result"], None


def build_bake_material(spec: PlanetSpec, src_image: Optional[bpy.types.Image], bake_target_img: bpy.types.Image, mode: str) -> bpy.types.Material:
    """
    mode == "albedo": outputs crisp albedo to Emission shader for EMIT bake.
    mode == "normal": connects bump/micro-relief to Principled BSDF Normal for NORMAL bake.
    """
    mat_name = f"MatBake_{spec.name}_{mode}"
    if mat_name in bpy.data.materials:
        bpy.data.materials.remove(bpy.data.materials[mat_name])
    mat = bpy.data.materials.new(mat_name)
    mat.use_nodes = True
    nt = mat.node_tree
    nodes = nt.nodes
    links = nt.links
    nodes.clear()

    out_node = nodes.new("ShaderNodeOutputMaterial")
    tex_coord = nodes.new("ShaderNodeTexCoord")

    # Target bake image node (selected & active!)
    bake_node = nodes.new("ShaderNodeTexImage")
    bake_node.image = bake_target_img
    bake_node.select = True
    nodes.active = bake_node

    if spec.projection == "procedural":
        albedo_sock, _ = build_procedural_ice_giant_nodes(nt)
        base_color_sock = albedo_sock
    else:
        img_node = nodes.new("ShaderNodeTexImage")
        img_node.image = src_image
        img_node.interpolation = "Linear"
        img_node.projection = "FLAT"
        img_node.extension = "REPEAT"
        links.new(tex_coord.outputs["UV"], img_node.inputs["Vector"])
        base_color_sock = img_node.outputs["Color"]

    # 3D procedural micro-detail (Noise + Voronoi on Object Coordinates) for solid planets
    if spec.biome != "gas_giant":
        micro_noise = nodes.new("ShaderNodeTexNoise")
        micro_noise.inputs["Scale"].default_value = spec.noise_scale
        micro_noise.inputs["Detail"].default_value = 9.0
        micro_noise.inputs["Roughness"].default_value = 0.62
        links.new(tex_coord.outputs["Object"], micro_noise.inputs["Vector"])

        micro_vor = nodes.new("ShaderNodeTexVoronoi")
        micro_vor.feature = "F1"
        micro_vor.inputs["Scale"].default_value = spec.voronoi_scale
        links.new(tex_coord.outputs["Object"], micro_vor.inputs["Vector"])

        # Combine micro_noise + micro_vor
        micro_mix = nodes.new("ShaderNodeMix")
        micro_mix.data_type = "FLOAT"
        micro_mix.inputs["Factor"].default_value = spec.voronoi_weight
        links.new(micro_noise.outputs["Fac"], micro_mix.inputs["A"])
        links.new(micro_vor.outputs["Distance"], micro_mix.inputs["B"])

        # Subtle micro-albedo texture (0.975..1.025) so close-up BASE view stays natural, never grainy
        micro_albedo_map = nodes.new("ShaderNodeMapRange")
        micro_albedo_map.inputs["From Min"].default_value = 0.2
        micro_albedo_map.inputs["From Max"].default_value = 0.8
        micro_albedo_map.inputs["To Min"].default_value = 0.975
        micro_albedo_map.inputs["To Max"].default_value = 1.025
        links.new(micro_mix.outputs["Result"], micro_albedo_map.inputs["Value"])

        albedo_mul = nodes.new("ShaderNodeMix")
        albedo_mul.data_type = "RGBA"
        albedo_mul.blend_type = "MULTIPLY"
        albedo_mul.inputs["Factor"].default_value = 1.0
        links.new(base_color_sock, albedo_mul.inputs["A"])
        links.new(micro_albedo_map.outputs["Result"], albedo_mul.inputs["B"])
        final_albedo_sock = albedo_mul.outputs["Result"]
    else:
        final_albedo_sock = base_color_sock

    if mode == "albedo":
        emit = nodes.new("ShaderNodeEmission")
        emit.inputs["Strength"].default_value = 1.0
        links.new(final_albedo_sock, emit.inputs["Color"])
        links.new(emit.outputs["Emission"], out_node.inputs["Surface"])
    else:
        bsdf = nodes.new("ShaderNodeBsdfPrincipled")
        links.new(final_albedo_sock, bsdf.inputs["Base Color"])
        if spec.biome != "gas_giant" and spec.bump_strength > 0.0:
            # Macro height from albedo luminance + 3D micro-relief
            rgb2bw = nodes.new("ShaderNodeRGBToBW")
            links.new(base_color_sock, rgb2bw.inputs["Color"])

            height_mix = nodes.new("ShaderNodeMix")
            height_mix.data_type = "FLOAT"
            height_mix.inputs["Factor"].default_value = 0.22
            links.new(rgb2bw.outputs["Val"], height_mix.inputs["A"])
            links.new(micro_mix.outputs["Result"], height_mix.inputs["B"])

            bump = nodes.new("ShaderNodeBump")
            bump.inputs["Strength"].default_value = min(spec.bump_strength * 1.25, 0.52)
            bump.inputs["Distance"].default_value = 0.036
            links.new(height_mix.outputs["Result"], bump.inputs["Height"])
            links.new(bump.outputs["Normal"], bsdf.inputs["Normal"])
        links.new(bsdf.outputs["BSDF"], out_node.inputs["Surface"])

    return mat


def bake_pass(obj: bpy.types.Object, mat: bpy.types.Material, bake_type: str) -> None:
    obj.data.materials.clear()
    obj.data.materials.append(mat)
    bpy.ops.object.select_all(action="DESELECT")
    obj.select_set(True)
    bpy.context.view_layer.objects.active = obj

    scene = bpy.context.scene
    scene.cycles.pixel_filter_type = "BOX"
    scene.cycles.filter_width = 1.0
    scene.render.bake.margin = 8
    scene.render.bake.use_clear = True
    if bake_type == "NORMAL":
        scene.render.bake.normal_space = "TANGENT"
        scene.render.bake.normal_r = "POS_X"
        scene.render.bake.normal_g = "POS_Y"
        scene.render.bake.normal_b = "POS_Z"
        bpy.ops.object.bake(type="NORMAL")
    else:
        bpy.ops.object.bake(type="EMIT")


# ---------------------------------------------------------------------------
# Packed 3-channel RGB Mask generator (R=spec, G=colonized_lights, B=natural_emissive)
# ---------------------------------------------------------------------------

def sphere_coords_grid(h: int, w: int) -> Tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Returns 3D unit-sphere (nx, ny, nz) for equirectangular grid (row 0 = north pole)."""
    v = (np.arange(h, dtype=np.float32) + 0.5) / float(h)
    u = (np.arange(w, dtype=np.float32) + 0.5) / float(w)
    lat = (0.5 - v) * math.pi           # +pi/2 (north) .. -pi/2 (south)
    lon = (u - 0.5) * (2.0 * math.pi)   # -pi .. +pi
    cos_lat = np.cos(lat)[:, None]
    sin_lat = np.sin(lat)[:, None]
    nx = cos_lat * np.cos(lon)[None, :]
    ny = cos_lat * np.sin(lon)[None, :]
    nz = np.broadcast_to(sin_lat, (h, w))
    return nx, ny, nz


def smoothstep(edge0: float, edge1: float, x: np.ndarray) -> np.ndarray:
    t = np.clip((x - edge0) / max(edge1 - edge0, 1e-6), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def value_noise_3d_grid(nx: np.ndarray, ny: np.ndarray, nz: np.ndarray, freq: float, seed: int) -> np.ndarray:
    """Fast vectorized deterministic 3D value noise on unit sphere (0 seams, 0 pole pinch)."""
    px = nx * freq + (seed * 13.37) % 100.0
    py = ny * freq + (seed * 29.71) % 100.0
    pz = nz * freq + (seed * 47.19) % 100.0
    ix = np.floor(px).astype(np.int32)
    iy = np.floor(py).astype(np.int32)
    iz = np.floor(pz).astype(np.int32)
    fx = px - ix
    fy = py - iy
    fz = pz - iz
    fx = fx * fx * (3.0 - 2.0 * fx)
    fy = fy * fy * (3.0 - 2.0 * fy)
    fz = fz * fz * (3.0 - 2.0 * fz)

    s_mul = np.uint32((seed * 1597334677) & 0xFFFFFFFF)

    def h3(x, y, z):
        ux = x.astype(np.uint32)
        uy = y.astype(np.uint32)
        uz = z.astype(np.uint32)
        n = (
            ux * np.uint32(374761393)
            + uy * np.uint32(668265263)
            + uz * np.uint32(2147483647)
            + s_mul
        )
        n = (n ^ (n >> np.uint32(13))) * np.uint32(1274126177)
        return ((n ^ (n >> np.uint32(16))) & np.uint32(0xFFFF)).astype(np.float32) / 65535.0

    c000 = h3(ix, iy, iz)
    c100 = h3(ix + 1, iy, iz)
    c010 = h3(ix, iy + 1, iz)
    c110 = h3(ix + 1, iy + 1, iz)
    c001 = h3(ix, iy, iz + 1)
    c101 = h3(ix + 1, iy, iz + 1)
    c011 = h3(ix, iy + 1, iz + 1)
    c111 = h3(ix + 1, iy + 1, iz + 1)

    c00 = c000 * (1.0 - fx) + c100 * fx
    c10 = c010 * (1.0 - fx) + c110 * fx
    c01 = c001 * (1.0 - fx) + c101 * fx
    c11 = c011 * (1.0 - fx) + c111 * fx
    c0 = c00 * (1.0 - fy) + c10 * fy
    c1 = c01 * (1.0 - fy) + c11 * fy
    return c0 * (1.0 - fz) + c1 * fz


def compute_planet_mask(albedo_aux: np.ndarray, spec: PlanetSpec) -> np.ndarray:
    """
    Computes packed RGB mask (H, W, 3) float32 in [0, 1]:
      R = specular (water / smooth ice / acid pools; 0 on matte land & gas giants)
      G = colonized_emissive (procedural 3D cluster networks on dry land; 0 on gas giants)
      B = natural_emissive (volcanic lava fissures / toxic caldera glow; 0 elsewhere)
    """
    h, w, _ = albedo_aux.shape
    mask = np.zeros((h, w, 3), dtype=np.float32)
    if spec.biome == "gas_giant":
        return mask

    r_ch = albedo_aux[:, :, 0]
    g_ch = albedo_aux[:, :, 1]
    b_ch = albedo_aux[:, :, 2]
    lum = 0.2126 * r_ch + 0.7152 * g_ch + 0.0722 * b_ch
    max_c = np.maximum(np.maximum(r_ch, g_ch), b_ch)
    min_c = np.minimum(np.minimum(r_ch, g_ch), b_ch)
    sat = (max_c - min_c) / np.maximum(max_c, 1e-4)

    # --- Channel R (Specular) & Channel B (Natural Emissive) ---
    spec_r = np.zeros((h, w), dtype=np.float32)
    nat_b = np.zeros((h, w), dtype=np.float32)

    if spec.biome in ("home_aegis", "oceanic", "rocky_mineral"):
        # Deep blue / slate-blue / cyan oceans, excluding bright white polar snow and brown/grey rock
        blue_dom = (b_ch - r_ch)
        cyan_dom = (b_ch - r_ch * 1.10)
        is_water = (
            smoothstep(0.025, 0.095, blue_dom)
            * smoothstep(-0.015, 0.070, cyan_dom)
            * (1.0 - smoothstep(0.44, 0.64, lum))
            * smoothstep(0.11, 0.28, sat)
        )
        # Also catch very dark deep ocean basins where b > r
        deep_ocean = (
            smoothstep(0.015, 0.055, b_ch - r_ch)
            * (1.0 - smoothstep(0.18, 0.30, lum))
            * smoothstep(0.08, 0.20, sat)
        )
        spec_r = np.clip(np.maximum(is_water, deep_ocean), 0.0, 1.0)
        spec_r = smoothstep(0.22, 0.62, box_blur_2d(spec_r, radius=1, wrap_x=True))

    elif spec.biome == "home_vespera":
        # Water / smooth sapphire lakes + moderate glazed crystal sheen
        water = (
            smoothstep(0.03, 0.12, b_ch - r_ch)
            * (1.0 - smoothstep(0.45, 0.65, lum))
            * smoothstep(0.12, 0.30, sat)
        )
        spec_r = smoothstep(0.25, 0.65, box_blur_2d(water, radius=1, wrap_x=True))

    elif spec.biome == "home_xylar":
        # Emerald-teal bio-seas (G & B dominate R) -> glossy specular R; bright green fissures -> subtle nat_b
        teal_dom = ((g_ch + b_ch) * 0.5 - r_ch)
        is_bio_sea = (
            smoothstep(0.04, 0.14, teal_dom)
            * smoothstep(0.03, 0.12, g_ch - r_ch)
            * smoothstep(0.18, 0.42, sat)
        )
        spec_r = smoothstep(0.22, 0.60, box_blur_2d(is_bio_sea, radius=1, wrap_x=True))
        # Subtle glow only in the brightest luminous emerald-lime bio veins/pools
        bright_bio = smoothstep(0.38, 0.62, g_ch) * smoothstep(0.14, 0.28, g_ch - r_ch) * smoothstep(0.32, 0.58, sat)
        nat_b = np.clip(np.power(bright_bio, 1.4) * 0.65, 0.0, 0.75)

    elif spec.biome == "ice":
        # Smooth glazed ice plains (higher luminance, cool blue-white, low roughness)
        ice_glaze = smoothstep(0.45, 0.80, lum) * smoothstep(-0.02, 0.08, b_ch - r_ch * 0.90)
        spec_r = np.clip(ice_glaze * 0.72, 0.0, 0.85)

    elif spec.biome == "toxic":
        if spec.name == "planet_toxic_02":
            # planet_toxic_02 has dry yellow-ochre sulfur calderas (R >= G) — keep MASK R strictly
            # on narrow true-green liquid acid pockets (no broad sulfur crust!) and keep MASK B subtle.
            true_green = np.maximum(0.0, g_ch - r_ch * 0.96)
            spec_r = (
                smoothstep(0.03, 0.11, true_green)
                * smoothstep(0.14, 0.28, g_ch - b_ch)
                * smoothstep(0.38, 0.62, sat)
            )
            spec_r = smoothstep(0.30, 0.68, box_blur_2d(spec_r, radius=1, wrap_x=True)) * 0.75

            # Subtle inner caldera vents / hottest fissures only (no terminator overexposure)
            vent_core = (
                smoothstep(0.28, 0.48, g_ch - b_ch)
                * smoothstep(0.46, 0.72, lum)
                * smoothstep(0.54, 0.78, sat)
            )
            nat_b = np.clip(np.power(vent_core, 2.2) * 0.42, 0.0, 0.45)
        else:
            # Acid pools & calderas (planet_toxic_01): bright lime/yellow-green rims + enclosed dark-olive glossy pools
            yellow_green = (g_ch - b_ch) * smoothstep(0.20, 0.45, sat)
            bright_acid = smoothstep(0.07, 0.18, yellow_green) * smoothstep(0.14, 0.32, g_ch)
            near_acid = dilate_mask(bright_acid, radius=7)
            dark_basin = (1.0 - smoothstep(0.18, 0.34, lum)) * smoothstep(0.03, 0.10, g_ch - b_ch) * near_acid
            spec_r = np.clip(np.maximum(bright_acid, dark_basin * 0.92), 0.0, 1.0)
            spec_r = smoothstep(0.18, 0.55, box_blur_2d(spec_r, radius=1, wrap_x=True))

            acid_core = smoothstep(0.16, 0.32, g_ch - b_ch) * smoothstep(0.28, 0.54, g_ch) * smoothstep(0.38, 0.64, sat)
            nat_b = np.clip(np.power(acid_core, 1.55) * 0.68, 0.0, 0.75)

    elif spec.biome == "volcanic":
        # Strictly molten incandescent lava fissures & caldera cores (no warm basalt crust bleed; R = 0)
        lava_hot = (
            smoothstep(0.22, 0.42, r_ch - b_ch * 1.85)
            * smoothstep(0.38, 0.64, r_ch)
            * smoothstep(0.10, 0.26, r_ch - g_ch * 0.72)
            * smoothstep(0.52, 0.78, sat)
        )
        nat_b = np.clip(np.power(lava_hot, 1.55) * 0.88, 0.0, 0.92)

    # Barren & Desert keep R=0, B=0

    # --- Channel G (Colonized Night Lights) ---
    # Strictly masked away from water/acid (R) and lava/caldera glow (B), with safety margin
    forbidden = np.clip(np.maximum(spec_r, nat_b), 0.0, 1.0)
    forbidden_safe = dilate_mask(forbidden, radius=3)
    land_safe = np.clip(1.0 - forbidden_safe, 0.0, 1.0)

    # Avoid polar ice caps on habitable worlds
    snow_mask = np.zeros((h, w), dtype=np.float32)
    if spec.biome in ("home_aegis", "home_vespera", "oceanic", "rocky_mineral", "desert"):
        snow_mask = smoothstep(0.68, 0.84, lum) * (1.0 - smoothstep(0.08, 0.22, sat))

    nx, ny, nz = sphere_coords_grid(h, w)
    lat_ok = 1.0 - smoothstep(0.76, 0.90, np.abs(nz))
    habitable = land_safe * (1.0 - snow_mask) * lat_ok

    # Deterministic PRNG from planet canonical name
    seed_int = int(hashlib.sha256(spec.name.encode("utf-8")).hexdigest()[:8], 16)
    rng = np.random.default_rng(seed_int)

    # --- Realistic NASA Black Marble-style organic urban sprawl (faction-distinct, NO straight-line triangles!) ---
    # Multi-scale smooth 3D fBm envelopes (for organic continent/region clustering, NOT fine blocks!)
    fbm_macro = (
        0.55 * value_noise_3d_grid(nx, ny, nz, freq=4.5, seed=seed_int + 11)
        + 0.30 * value_noise_3d_grid(nx, ny, nz, freq=9.5, seed=seed_int + 23)
        + 0.15 * value_noise_3d_grid(nx, ny, nz, freq=18.0, seed=seed_int + 37)
    )
    fbm_detail = (
        0.60 * value_noise_3d_grid(nx, ny, nz, freq=14.0, seed=seed_int + 53)
        + 0.40 * value_noise_3d_grid(nx, ny, nz, freq=26.0, seed=seed_int + 71)
    )

    # True 1px high-frequency fine urban grain (real satellite city dust, zero cubic blocks or yellow flakes!)
    px_rand1 = rng.random((h, w), dtype=np.float32)
    px_rand2 = rng.random((h, w), dtype=np.float32)
    fine_dust = np.power(px_rand1, 2.8) * (0.40 + 0.60 * (px_rand2 > 0.38).astype(np.float32))
    pinpoint_dust = np.power(px_rand1, 4.4) * (px_rand2 > 0.42).astype(np.float32)
    soft_dust = box_blur_2d(fine_dust, radius=1, wrap_x=True) * 1.25

    # Coastal & lowland affinity (real civilizations concentrate near bays, coasts, and plains)
    has_oceans = float(np.mean(spec_r > 0.2)) > 0.08
    if has_oceans:
        coast_band = dilate_mask(spec_r, radius=14) * land_safe
        coast_band = box_blur_2d(coast_band, radius=4, wrap_x=True)
    else:
        coast_band = np.zeros((h, w), dtype=np.float32)

    lights = np.zeros((h, w), dtype=np.float32)

    if spec.biome == "home_xylar":
        # XYLAR HIVE: delicate organic bio-hive tendrils & coastal rim filaments (distinct from human cities!)
        r1 = 1.0 - np.abs(value_noise_3d_grid(nx, ny, nz, freq=9.5, seed=seed_int + 101) * 2.0 - 1.0)
        r2 = 1.0 - np.abs(value_noise_3d_grid(nx, ny, nz, freq=18.0, seed=seed_int + 107) * 2.0 - 1.0)
        tendrils = smoothstep(0.85, 0.97, r1) * (0.35 + 0.65 * smoothstep(0.60, 0.94, r2))
        nodes_env = smoothstep(0.70, 0.88, fbm_macro * 0.65 + coast_band * 0.45)
        hive_base = np.clip(tendrils * (0.40 + 0.65 * coast_band) + nodes_env * 0.50, 0.0, 1.0)
        lights = hive_base * (0.20 * soft_dust + 0.85 * fine_dust + 0.18 * tendrils)
        lights = np.clip(lights * 0.92, 0.0, 1.0)

    elif spec.biome == "home_vespera":
        # VESPERA PACT: delicate sparkling coastal arcology ribbons & luminous valley citadels
        belt = smoothstep(0.60, 0.82, fbm_macro * 0.62 + coast_band * 0.46 + fbm_detail * 0.18)
        cores = smoothstep(0.76, 0.92, fbm_macro * 0.55 + fbm_detail * 0.45) * belt
        sprawl = belt * (0.08 * soft_dust + 0.95 * pinpoint_dust) + cores * (0.14 + 0.70 * fine_dust + 0.15 * soft_dust)
        lights = np.clip(sprawl * 0.92, 0.0, 1.0)

    elif spec.biome == "home_aegis":
        # AEGIS UNION: NASA Earth-at-Night metropolitan basins, coastal port agglomerations & inland hubs
        metro_env = smoothstep(0.54, 0.76, fbm_macro * 0.68 + coast_band * 0.42)
        sub_clusters = smoothstep(0.48, 0.80, fbm_detail) * metro_env
        bright_cores = smoothstep(0.72, 0.88, fbm_macro * 0.50 + fbm_detail * 0.50) * metro_env
        sprawl = (
            sub_clusters * (0.14 * soft_dust + 0.95 * fine_dust)
            + bright_cores * (0.28 + 0.55 * fine_dust + 0.20 * soft_dust)
        )
        lights = np.clip(sprawl * 1.05, 0.0, 1.0)

    else:
        # NEUTRAL COLONIZABLE WORLDS: compact, crisp pinpoint clusters (NO dense yellow flakes/blotches!)
        fbm_micro = value_noise_3d_grid(nx, ny, nz, freq=36.0, seed=seed_int + 89)
        if has_oceans:
            region = smoothstep(0.66, 0.84, fbm_macro * 0.68 + coast_band * 0.38)
        else:
            region = smoothstep(0.64, 0.82, fbm_macro * 0.78 + fbm_detail * 0.22)
        pockets = smoothstep(0.58, 0.84, fbm_detail * 0.60 + fbm_micro * 0.40) * region
        cores = smoothstep(0.76, 0.92, fbm_detail * 0.55 + fbm_micro * 0.45) * pockets
        # Crisp 1px pinpoint settlements with ultra-light glow only at tiny cores
        sprawl = pockets * (0.95 * pinpoint_dust + 0.06 * soft_dust) + cores * (0.55 * fine_dust + 0.10 * soft_dust)
        lights = np.clip(sprawl * 0.95, 0.0, 1.0)

    # Strict hard guarantee: (1 - R) * (1 - B) + binary exclusion so ZERO lights enter water/acid/lava
    hard_dry = (
        np.clip(1.0 - spec_r, 0.0, 1.0)
        * np.clip(1.0 - nat_b, 0.0, 1.0)
        * (spec_r < 0.03).astype(np.float32)
        * (nat_b < 0.03).astype(np.float32)
    )
    lights = np.clip(lights * habitable * hard_dry, 0.0, 1.0)

    mask[:, :, 0] = np.clip(spec_r, 0.0, 1.0)
    mask[:, :, 1] = lights
    mask[:, :, 2] = np.clip(nat_b, 0.0, 1.0)
    return mask


# ---------------------------------------------------------------------------
# Seamless 3D Procedural Cloud Baker (2048x1024 RGBA WebP)
# ---------------------------------------------------------------------------

def bake_cloud_map(cloud_name: str, dense: bool, out_path: str, samples: int = 16) -> np.ndarray:
    """
    Bakes a 100% seamless 2048x1024 RGBA cloud map in Cycles using pure 3D Object Coordinates.
    Returns (1024, 2048, 4) float32 array (row 0 = north).
    """
    clear_scene()
    scene = bpy.context.scene
    configure_cycles(scene, samples=samples, use_denoising=False)
    sphere = create_uv_sphere("CloudBakeSphere", segments=128, rings=64, radius=1.0)

    w, h = 2048, 1024
    bake_img = bpy.data.images.new(f"bake_{cloud_name}", width=w, height=h, alpha=False)
    bake_img.colorspace_settings.name = "Non-Color"

    mat = bpy.data.materials.new(f"MatCloud_{cloud_name}")
    mat.use_nodes = True
    nt = mat.node_tree
    nodes = nt.nodes
    links = nt.links
    nodes.clear()

    out_node = nodes.new("ShaderNodeOutputMaterial")
    emit = nodes.new("ShaderNodeEmission")
    emit.inputs["Strength"].default_value = 1.0
    links.new(emit.outputs["Emission"], out_node.inputs["Surface"])

    bake_node = nodes.new("ShaderNodeTexImage")
    bake_node.image = bake_img
    bake_node.select = True
    nodes.active = bake_node

    tex_coord = nodes.new("ShaderNodeTexCoord")

    # Domain warp for cyclonic swirls (stronger for dense clouds)
    warp1 = nodes.new("ShaderNodeTexNoise")
    warp1.inputs["Scale"].default_value = 2.4 if dense else 1.9
    warp1.inputs["Detail"].default_value = 7.0
    warp1.inputs["Roughness"].default_value = 0.58
    warp1.inputs["Distortion"].default_value = 1.6 if dense else 1.1
    links.new(tex_coord.outputs["Object"], warp1.inputs["Vector"])

    # Slightly stretch along Z for zonal trade-wind bands
    z_scale = nodes.new("ShaderNodeMapping")
    z_scale.inputs["Scale"].default_value = (1.15, 1.15, 1.85 if not dense else 1.55)
    links.new(tex_coord.outputs["Object"], z_scale.inputs["Vector"])

    # Mix Object coords with domain warp
    mix_vec = nodes.new("ShaderNodeMix")
    mix_vec.data_type = "VECTOR"
    mix_vec.inputs["Factor"].default_value = 0.34 if dense else 0.26
    links.new(z_scale.outputs["Vector"], mix_vec.inputs["A"])
    links.new(warp1.outputs["Color"], mix_vec.inputs["B"])

    # Primary cloud deck noise
    cloud_main = nodes.new("ShaderNodeTexNoise")
    cloud_main.inputs["Scale"].default_value = 3.2 if dense else 3.8
    cloud_main.inputs["Detail"].default_value = 11.0
    cloud_main.inputs["Roughness"].default_value = 0.64 if dense else 0.58
    cloud_main.inputs["Distortion"].default_value = 1.35 if dense else 0.75
    links.new(mix_vec.outputs["Result"], cloud_main.inputs["Vector"])

    # Wispy cirrus detail noise
    cloud_wisp = nodes.new("ShaderNodeTexNoise")
    cloud_wisp.inputs["Scale"].default_value = 7.5 if dense else 9.0
    cloud_wisp.inputs["Detail"].default_value = 8.0
    cloud_wisp.inputs["Roughness"].default_value = 0.62
    cloud_wisp.inputs["Distortion"].default_value = 0.9
    links.new(mix_vec.outputs["Result"], cloud_wisp.inputs["Vector"])

    # Combine main + wisp
    comb = nodes.new("ShaderNodeMix")
    comb.data_type = "FLOAT"
    comb.inputs["Factor"].default_value = 0.30 if dense else 0.38
    links.new(cloud_main.outputs["Fac"], comb.inputs["A"])
    links.new(cloud_wisp.outputs["Fac"], comb.inputs["B"])

    # Coverage ramp
    ramp = nodes.new("ShaderNodeValToRGB")
    if dense:
        ramp.color_ramp.elements[0].position = 0.34
        ramp.color_ramp.elements[0].color = (0.0, 0.0, 0.0, 1.0)
        ramp.color_ramp.elements[1].position = 0.70
        ramp.color_ramp.elements[1].color = (0.94, 0.94, 0.94, 1.0)
    else:
        ramp.color_ramp.elements[0].position = 0.48
        ramp.color_ramp.elements[0].color = (0.0, 0.0, 0.0, 1.0)
        ramp.color_ramp.elements[1].position = 0.78
        ramp.color_ramp.elements[1].color = (0.90, 0.90, 0.90, 1.0)
    links.new(comb.outputs["Result"], ramp.inputs["Fac"])

    links.new(ramp.outputs["Color"], emit.inputs["Color"])
    bake_pass(sphere, mat, "EMIT")

    raw_alpha = image_to_numpy(bake_img)[:, :, 0]
    rgba = np.ones((h, w, 4), dtype=np.float32)
    # Slight soft shading in cloud RGB (bright white tops, 0.88-1.0)
    shade = 0.88 + 0.12 * raw_alpha
    rgba[:, :, 0] = shade
    rgba[:, :, 1] = shade * 0.99
    rgba[:, :, 2] = np.clip(shade * 1.01, 0.0, 1.0)
    rgba[:, :, 3] = np.clip(raw_alpha, 0.0, 1.0)

    save_numpy_image(rgba, out_path, file_format="WEBP", quality=90, has_alpha=True, is_data=False)
    return rgba


# ---------------------------------------------------------------------------
# Tiny 5x7 bitmap font for contact-sheet labels (zero external font deps)
# ---------------------------------------------------------------------------

FONT_5X7: Dict[str, Tuple[str, ...]] = {
    "A": ("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
    "B": ("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
    "C": ("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
    "D": ("11100", "10010", "10001", "10001", "10001", "10010", "11100"),
    "E": ("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
    "F": ("11111", "10000", "10000", "11110", "10000", "10000", "10000"),
    "G": ("01110", "10001", "10000", "10111", "10001", "10001", "01111"),
    "H": ("10001", "10001", "10001", "11111", "10001", "10001", "10001"),
    "I": ("01110", "00100", "00100", "00100", "00100", "00100", "01110"),
    "J": ("00111", "00010", "00010", "00010", "10010", "10010", "01100"),
    "K": ("10001", "10010", "10100", "11000", "10100", "10010", "10001"),
    "L": ("10000", "10000", "10000", "10000", "10000", "10000", "11111"),
    "M": ("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
    "N": ("10001", "11001", "10101", "10011", "10001", "10001", "10001"),
    "O": ("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    "P": ("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
    "Q": ("01110", "10001", "10001", "10001", "10101", "10010", "01101"),
    "R": ("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
    "S": ("01111", "10000", "10000", "01110", "00001", "00001", "11110"),
    "T": ("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    "U": ("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
    "V": ("10001", "10001", "10001", "10001", "10001", "01010", "00100"),
    "W": ("10001", "10001", "10001", "10101", "10101", "11011", "10001"),
    "X": ("10001", "10001", "01010", "00100", "01010", "10001", "10001"),
    "Y": ("10001", "10001", "01010", "00100", "00100", "00100", "00100"),
    "Z": ("11111", "00001", "00010", "00100", "01000", "10000", "11111"),
    "0": ("01110", "10011", "10101", "10101", "11001", "10001", "01110"),
    "1": ("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    "2": ("01110", "10001", "00001", "00110", "01000", "10000", "11111"),
    "3": ("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    "4": ("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    "5": ("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    "6": ("01110", "10000", "11110", "10001", "10001", "10001", "01110"),
    "7": ("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    "8": ("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    "9": ("01110", "10001", "10001", "01111", "00001", "00001", "01110"),
    "+": ("00000", "00100", "00100", "11111", "00100", "00100", "00000"),
    "-": ("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
    "=": ("00000", "00000", "11111", "00000", "11111", "00000", "00000"),
    "/": ("00001", "00010", "00100", "01000", "10000", "00000", "00000"),
    ":": ("00000", "00100", "00100", "00000", "00100", "00100", "00000"),
    "_": ("00000", "00000", "00000", "00000", "00000", "00000", "11111"),
    "(": ("00010", "00100", "01000", "01000", "01000", "00100", "00010"),
    ")": ("01000", "00100", "00010", "00010", "00010", "00100", "01000"),
    " ": ("00000", "00000", "00000", "00000", "00000", "00000", "00000"),
}


def draw_label(canvas: np.ndarray, text: str, x0: int, y0: int, scale: int = 2, color=(0.95, 0.97, 1.0)) -> None:
    text = text.upper()
    pad = 4
    tw = len(text) * 6 * scale
    th = 7 * scale
    h, w, _ = canvas.shape
    bx0, by0 = max(0, x0 - pad), max(0, y0 - pad)
    bx1, by1 = min(w, x0 + tw + pad), min(h, y0 + th + pad)
    canvas[by0:by1, bx0:bx1, :] *= 0.30
    cx = x0
    for ch in text:
        glyph = FONT_5X7.get(ch, FONT_5X7[" "])
        for ry, row in enumerate(glyph):
            for rx, bit in enumerate(row):
                if bit == "1":
                    px0 = cx + rx * scale
                    py0 = y0 + ry * scale
                    px1 = min(w, px0 + scale)
                    py1 = min(h, py0 + scale)
                    if px0 >= 0 and py0 >= 0 and px0 < w and py0 < h:
                        canvas[py0:py1, px0:px1, 0] = color[0]
                        canvas[py0:py1, px0:px1, 1] = color[1]
                        canvas[py0:py1, px0:px1, 2] = color[2]
        cx += 6 * scale


# ---------------------------------------------------------------------------
# Cycles Preview Renderer (1600x800 contact sheets)
# ---------------------------------------------------------------------------

def render_camera_to_numpy(scene: bpy.types.Scene, width: int, height: int, tmp_path: str) -> np.ndarray:
    scene.render.resolution_x = width
    scene.render.resolution_y = height
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"
    scene.render.filepath = tmp_path
    bpy.ops.render.render(write_still=True)
    img = bpy.data.images.load(tmp_path, check_existing=False)
    arr = image_to_numpy(img)[:, :, :3]
    bpy.data.images.remove(img)
    try:
        os.remove(tmp_path)
    except OSError:
        pass
    return arr


def point_camera_at(cam_obj: bpy.types.Object, location: Tuple[float, float, float], target=(0.0, 0.0, 0.0), up_axis="Z") -> None:
    cam_obj.location = Vector(location)
    direction = Vector(target) - cam_obj.location
    rot_quat = direction.to_track_quat("-Z", "Y")
    cam_obj.rotation_euler = rot_quat.to_euler()


def build_preview_planet_material(
    spec: PlanetSpec,
    albedo_path: str,
    normal_path: str,
    mask_path: str,
    sun_dir: Tuple[float, float, float],
    show_night_effects: bool,
) -> bpy.types.Material:
    mat = bpy.data.materials.new(f"MatPrev_{spec.name}")
    mat.use_nodes = True
    nt = mat.node_tree
    nodes = nt.nodes
    links = nt.links
    nodes.clear()

    out_node = nodes.new("ShaderNodeOutputMaterial")
    bsdf = nodes.new("ShaderNodeBsdfPrincipled")

    tex_coord = nodes.new("ShaderNodeTexCoord")

    # Albedo
    img_alb = bpy.data.images.load(albedo_path, check_existing=False)
    img_alb.colorspace_settings.name = "sRGB"
    n_alb = nodes.new("ShaderNodeTexImage")
    n_alb.image = img_alb
    links.new(tex_coord.outputs["UV"], n_alb.inputs["Vector"])
    links.new(n_alb.outputs["Color"], bsdf.inputs["Base Color"])

    # Normal
    img_nrm = bpy.data.images.load(normal_path, check_existing=False)
    img_nrm.colorspace_settings.name = "Non-Color"
    n_nrm = nodes.new("ShaderNodeTexImage")
    n_nrm.image = img_nrm
    links.new(tex_coord.outputs["UV"], n_nrm.inputs["Vector"])

    nrm_map = nodes.new("ShaderNodeNormalMap")
    nrm_map.space = "TANGENT"
    nrm_map.inputs["Strength"].default_value = 0.0 if spec.biome == "gas_giant" else 1.0
    links.new(n_nrm.outputs["Color"], nrm_map.inputs["Color"])
    links.new(nrm_map.outputs["Normal"], bsdf.inputs["Normal"])

    # Mask (R=spec, G=colonized_lights, B=natural_emissive)
    img_msk = bpy.data.images.load(mask_path, check_existing=False)
    img_msk.colorspace_settings.name = "Non-Color"
    n_msk = nodes.new("ShaderNodeTexImage")
    n_msk.image = img_msk
    links.new(tex_coord.outputs["UV"], n_msk.inputs["Vector"])

    sep = nodes.new("ShaderNodeSeparateColor")
    links.new(n_msk.outputs["Color"], sep.inputs["Color"])

    # Specular / Roughness driven by Mask.R
    rough_map = nodes.new("ShaderNodeMapRange")
    rough_map.inputs["From Min"].default_value = 0.0
    rough_map.inputs["From Max"].default_value = 1.0
    rough_map.inputs["To Min"].default_value = 0.88
    rough_map.inputs["To Max"].default_value = 0.16
    links.new(sep.outputs["Red"], rough_map.inputs["Value"])
    links.new(rough_map.outputs["Result"], bsdf.inputs["Roughness"])

    spec_lvl = nodes.new("ShaderNodeMapRange")
    spec_lvl.inputs["From Min"].default_value = 0.0
    spec_lvl.inputs["From Max"].default_value = 1.0
    spec_lvl.inputs["To Min"].default_value = 0.05
    spec_lvl.inputs["To Max"].default_value = 0.90
    links.new(sep.outputs["Red"], spec_lvl.inputs["Value"])
    if "Specular IOR Level" in bsdf.inputs:
        links.new(spec_lvl.outputs["Result"], bsdf.inputs["Specular IOR Level"])

    if show_night_effects:
        # Compute night-side factor from dot(Normal, sun_dir)
        geom = nodes.new("ShaderNodeNewGeometry")
        sun_vec = Vector(sun_dir).normalized()
        dot_n = nodes.new("ShaderNodeVectorMath")
        dot_n.operation = "DOT_PRODUCT"
        dot_n.inputs[1].default_value = (sun_vec.x, sun_vec.y, sun_vec.z)
        links.new(geom.outputs["Normal"], dot_n.inputs[0])

        # night_mask = smoothstep(0.08, -0.22, dot(N, L))
        night_map = nodes.new("ShaderNodeMapRange")
        night_map.interpolation_type = "SMOOTHSTEP"
        night_map.inputs["From Min"].default_value = -0.22
        night_map.inputs["From Max"].default_value = 0.08
        night_map.inputs["To Min"].default_value = 1.0
        night_map.inputs["To Max"].default_value = 0.0
        links.new(dot_n.outputs["Value"], night_map.inputs["Value"])

        # Colonized night lights (G * night_mask * light_tint)
        g_night = nodes.new("ShaderNodeMath")
        g_night.operation = "MULTIPLY"
        links.new(sep.outputs["Green"], g_night.inputs[0])
        links.new(night_map.outputs["Result"], g_night.inputs[1])

        g_col = nodes.new("ShaderNodeVectorMath")
        g_col.operation = "SCALE"
        g_col.inputs[0].default_value = (spec.light_tint[0] * 3.0, spec.light_tint[1] * 3.0, spec.light_tint[2] * 3.0)
        links.new(g_night.outputs["Value"], g_col.inputs["Scale"])

        # Natural emissive (B * (0.25 + 0.75 * night_mask) * biome_glow_color)
        nat_color = (1.0, 0.30, 0.04) if spec.biome == "volcanic" else (0.55, 1.0, 0.14)
        b_col = nodes.new("ShaderNodeVectorMath")
        b_col.operation = "SCALE"
        b_col.inputs[0].default_value = (nat_color[0] * 2.4, nat_color[1] * 2.4, nat_color[2] * 2.4)
        links.new(sep.outputs["Blue"], b_col.inputs["Scale"])

        # Atmospheric Fresnel rim on sunlit side
        lw = nodes.new("ShaderNodeLayerWeight")
        lw.inputs["Blend"].default_value = 0.22
        rim_pow = nodes.new("ShaderNodeMath")
        rim_pow.operation = "POWER"
        rim_pow.inputs[1].default_value = 3.0
        links.new(lw.outputs["Facing"], rim_pow.inputs[0])

        day_map = nodes.new("ShaderNodeMapRange")
        day_map.interpolation_type = "SMOOTHSTEP"
        day_map.inputs["From Min"].default_value = -0.15
        day_map.inputs["From Max"].default_value = 0.55
        day_map.inputs["To Min"].default_value = 0.08
        day_map.inputs["To Max"].default_value = 0.85
        links.new(dot_n.outputs["Value"], day_map.inputs["Value"])

        rim_fac = nodes.new("ShaderNodeMath")
        rim_fac.operation = "MULTIPLY"
        links.new(rim_pow.outputs["Value"], rim_fac.inputs[0])
        links.new(day_map.outputs["Result"], rim_fac.inputs[1])

        rim_col = nodes.new("ShaderNodeVectorMath")
        rim_col.operation = "SCALE"
        rim_col.inputs[0].default_value = (spec.atmo_color[0] * 0.9, spec.atmo_color[1] * 0.9, spec.atmo_color[2] * 0.9)
        links.new(rim_fac.outputs["Value"], rim_col.inputs["Scale"])

        # Sum G + B + Rim
        add1 = nodes.new("ShaderNodeVectorMath")
        add1.operation = "ADD"
        links.new(g_col.outputs["Vector"], add1.inputs[0])
        links.new(b_col.outputs["Vector"], add1.inputs[1])

        add2 = nodes.new("ShaderNodeVectorMath")
        add2.operation = "ADD"
        links.new(add1.outputs["Vector"], add2.inputs[0])
        links.new(rim_col.outputs["Vector"], add2.inputs[1])

        links.new(add2.outputs["Vector"], bsdf.inputs["Emission Color"])
        bsdf.inputs["Emission Strength"].default_value = 1.0

    links.new(bsdf.outputs["BSDF"], out_node.inputs["Surface"])
    return mat


def render_planet_preview(
    spec: PlanetSpec,
    albedo_path: str,
    normal_path: str,
    mask_path: str,
    albedo_arr: np.ndarray,
    normal_arr: np.ndarray,
    mask_arr: np.ndarray,
    preview_out_path: str,
    samples: int = 32,
) -> None:
    """
    Renders a 1600x800 contact sheet (2x2 quadrants of 800x400):
      TL: Close-up Day + Terminator + Night (BASE view, R spec + G lights + B natural emissive)
      TR: Direct view on Meridian lon = +-180 deg (zero-seam check)
      BL: Direct view on North Pole (zero-pinch check)
      BR: Thumbnails of Albedo, Normal, and Mask channels R / G / B
    """
    clear_scene()
    scene = bpy.context.scene
    configure_cycles(scene, samples=samples, use_denoising=True)

    # Dark space background
    world = bpy.data.worlds.new("SpaceWorld")
    scene.world = world
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs["Color"].default_value = (0.008, 0.014, 0.028, 1.0)
        bg.inputs["Strength"].default_value = 0.25

    sphere = create_uv_sphere("PreviewPlanet", segments=128, rings=64, radius=1.0)

    cam_data = bpy.data.cameras.new("PrevCam")
    cam_data.lens = 50.0
    cam_obj = bpy.data.objects.new("PrevCam", cam_data)
    scene.collection.objects.link(cam_obj)
    scene.camera = cam_obj

    sun_data = bpy.data.lights.new("Sun", type="SUN")
    sun_data.energy = 4.2
    sun_data.angle = math.radians(1.5)
    sun_obj = bpy.data.objects.new("Sun", sun_data)
    scene.collection.objects.link(sun_obj)

    tmp_file = os.path.join(os.path.dirname(preview_out_path), f"_tmp_{spec.name}.png")

    # 1. Top-Left: Close-up Day + Terminator + Night (BASE view)
    # Camera at (0, -3.45, 0.35), Sun from left-front (-0.82, -0.45, 0.35) -> crisp terminator & glint!
    sun_dir_base = (-0.82, -0.45, 0.35)
    sun_obj.rotation_euler = Vector(sun_dir_base).to_track_quat("Z", "Y").to_euler()
    point_camera_at(cam_obj, (0.0, -3.45, 0.35))
    mat_base = build_preview_planet_material(spec, albedo_path, normal_path, mask_path, sun_dir_base, show_night_effects=True)
    sphere.data.materials.clear()
    sphere.data.materials.append(mat_base)
    q_tl = render_camera_to_numpy(scene, 800, 400, tmp_file)

    # 2. Top-Right: Direct view of Meridian lon = +-180 deg (Blender UV sphere seam is along -Y or +Y;
    # specifically in Blender's UV sphere, u=0/1 seam lies along the +Y or -Y meridian at x=0, y<0 or y>0).
    # Let's inspect exact seam vertex direction from the mesh so the camera ALWAYS aims dead-center at the seam!
    uv_layer = sphere.data.uv_layers.active.data
    seam_vecs = []
    for poly in sphere.data.polygons:
        us = [uv_layer[li].uv.x for li in poly.loop_indices]
        if max(us) - min(us) > 0.5:
            for li in poly.loop_indices:
                v = sphere.data.vertices[sphere.data.loops[li].vertex_index].co
                if abs(v.z) < 0.3:
                    seam_vecs.append(v.normalized())
    if seam_vecs:
        seam_dir = sum(seam_vecs, Vector((0.0, 0.0, 0.0))).normalized()
    else:
        seam_dir = Vector((0.0, -1.0, 0.0))

    # Flat front-lit inspection on meridian seam
    if bg:
        bg.inputs["Strength"].default_value = 1.2
    sun_data.energy = 3.2
    sun_obj.rotation_euler = seam_dir.to_track_quat("Z", "Y").to_euler()
    point_camera_at(cam_obj, (seam_dir.x * 3.45, seam_dir.y * 3.45, seam_dir.z * 3.45))
    mat_inspect = build_preview_planet_material(spec, albedo_path, normal_path, mask_path, tuple(seam_dir), show_night_effects=False)
    sphere.data.materials.clear()
    sphere.data.materials.append(mat_inspect)
    q_tr = render_camera_to_numpy(scene, 800, 400, tmp_file)

    # 3. Bottom-Left: Direct view of North Pole (+Z)
    sun_obj.rotation_euler = Vector((0.2, -0.2, 1.0)).normalized().to_track_quat("Z", "Y").to_euler()
    point_camera_at(cam_obj, (0.001, -0.001, 3.45))
    q_bl = render_camera_to_numpy(scene, 800, 400, tmp_file)

    # 4. Bottom-Right: Maps inspector (Albedo, Normal, Mask R / G / B)
    q_br = np.full((400, 800, 3), 0.05, dtype=np.float32)

    # Top row inside BR: Albedo (380x190) + Normal (380x190)
    alb_thumb = resize_bilinear(albedo_arr, 180, 360)
    nrm_thumb = resize_bilinear(normal_arr, 180, 360)
    q_br[12:192, 20:380, :] = alb_thumb
    q_br[12:192, 420:780, :] = nrm_thumb
    draw_label(q_br, "ALBEDO 2K", 26, 18, scale=2)
    draw_label(q_br, "NORMAL 1K", 426, 18, scale=2)

    # Bottom row inside BR: Mask R, G, B (each 240x120)
    r_vis = np.zeros_like(mask_arr)
    r_vis[:, :, 0] = mask_arr[:, :, 0]
    r_vis[:, :, 1] = mask_arr[:, :, 0] * 0.45
    r_vis[:, :, 2] = mask_arr[:, :, 0] * 0.25

    g_vis = np.zeros_like(mask_arr)
    g_vis[:, :, 0] = mask_arr[:, :, 1] * 0.95
    g_vis[:, :, 1] = mask_arr[:, :, 1] * 0.85
    g_vis[:, :, 2] = mask_arr[:, :, 1] * 0.25

    b_vis = np.zeros_like(mask_arr)
    b_vis[:, :, 0] = mask_arr[:, :, 2] * 0.20
    b_vis[:, :, 1] = mask_arr[:, :, 2] * 0.85
    b_vis[:, :, 2] = mask_arr[:, :, 2] * 1.00

    q_br[245:365, 20:260, :] = resize_bilinear(r_vis, 120, 240)
    q_br[245:365, 280:520, :] = resize_bilinear(g_vis, 120, 240)
    q_br[245:365, 540:780, :] = resize_bilinear(b_vis, 120, 240)
    draw_label(q_br, "MASK R: SPEC", 26, 218, scale=2, color=(1.0, 0.55, 0.45))
    draw_label(q_br, "MASK G: LIGHTS", 286, 218, scale=2, color=(1.0, 0.90, 0.40))
    draw_label(q_br, "MASK B: NAT EMIS", 546, 218, scale=2, color=(0.45, 0.90, 1.0))

    # Assemble 1600x800 canvas
    canvas = np.zeros((800, 1600, 3), dtype=np.float32)
    canvas[0:400, 0:800, :] = q_tl
    canvas[0:400, 800:1600, :] = q_tr
    canvas[400:800, 0:800, :] = q_bl
    canvas[400:800, 800:1600, :] = q_br

    # Crisp 2px divider lines
    canvas[399:401, :, :] = 0.28
    canvas[:, 799:801, :] = 0.28

    draw_label(canvas, f"{spec.name} - BASE DAY/NIGHT", 14, 14, scale=2)
    draw_label(canvas, "MERIDIAN LON +-180 SEAM CHECK", 814, 14, scale=2)
    draw_label(canvas, "NORTH POLE PINCH CHECK", 14, 414, scale=2)

    out_fmt = "JPEG" if preview_out_path.lower().endswith((".jpg", ".jpeg")) else "PNG"
    save_numpy_image(canvas, preview_out_path, file_format=out_fmt, quality=92, has_alpha=False, is_data=False)


def render_clouds_preview(
    earthlike_path: str,
    dense_path: str,
    earthlike_arr: np.ndarray,
    dense_arr: np.ndarray,
    preview_out_path: str,
    samples: int = 32,
) -> None:
    """Renders 1600x800 preview of both seamless cloud maps over a dark sphere + equirect thumbnails."""
    clear_scene()
    scene = bpy.context.scene
    configure_cycles(scene, samples=samples, use_denoising=True)

    world = bpy.data.worlds.new("SpaceWorld")
    scene.world = world
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs["Color"].default_value = (0.008, 0.015, 0.032, 1.0)
        bg.inputs["Strength"].default_value = 0.35

    # Dark inner sphere
    base_sphere = create_uv_sphere("DarkCore", segments=96, rings=48, radius=0.985)
    dark_mat = bpy.data.materials.new("DarkSphereMat")
    dark_mat.use_nodes = True
    bsdf = dark_mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (0.015, 0.038, 0.090, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.65
    base_sphere.data.materials.append(dark_mat)

    # Outer cloud shell
    cloud_sphere = create_uv_sphere("CloudShell", segments=128, rings=64, radius=1.01)

    cam_data = bpy.data.cameras.new("CloudCam")
    cam_data.lens = 50.0
    cam_obj = bpy.data.objects.new("CloudCam", cam_data)
    scene.collection.objects.link(cam_obj)
    scene.camera = cam_obj
    point_camera_at(cam_obj, (0.0, -3.35, 0.35))

    sun_data = bpy.data.lights.new("Sun", type="SUN")
    sun_data.energy = 4.5
    sun_obj = bpy.data.objects.new("Sun", sun_data)
    scene.collection.objects.link(sun_obj)
    sun_obj.rotation_euler = Vector((-0.75, -0.55, 0.40)).normalized().to_track_quat("Z", "Y").to_euler()

    def make_cloud_mat(path: str, name: str) -> bpy.types.Material:
        mat = bpy.data.materials.new(name)
        mat.use_nodes = True
        nt = mat.node_tree
        nodes = nt.nodes
        links = nt.links
        nodes.clear()
        out = nodes.new("ShaderNodeOutputMaterial")
        mix = nodes.new("ShaderNodeMixShader")
        transp = nodes.new("ShaderNodeBsdfTransparent")
        diff = nodes.new("ShaderNodeBsdfDiffuse")
        tex = nodes.new("ShaderNodeTexImage")
        tex.image = bpy.data.images.load(path, check_existing=False)
        links.new(tex.outputs["Color"], diff.inputs["Color"])
        links.new(tex.outputs["Alpha"], mix.inputs["Fac"])
        links.new(transp.outputs["BSDF"], mix.inputs[1])
        links.new(diff.outputs["BSDF"], mix.inputs[2])
        links.new(mix.outputs["Shader"], out.inputs["Surface"])
        return mat

    tmp_file = os.path.join(os.path.dirname(preview_out_path), "_tmp_clouds.png")

    cloud_sphere.data.materials.clear()
    cloud_sphere.data.materials.append(make_cloud_mat(earthlike_path, "MatCloudE"))
    r_left = render_camera_to_numpy(scene, 800, 500, tmp_file)

    cloud_sphere.data.materials.clear()
    cloud_sphere.data.materials.append(make_cloud_mat(dense_path, "MatCloudD"))
    r_right = render_camera_to_numpy(scene, 800, 500, tmp_file)

    canvas = np.full((800, 1600, 3), 0.04, dtype=np.float32)
    canvas[0:500, 0:800, :] = r_left
    canvas[0:500, 800:1600, :] = r_right

    # Bottom equirectangular alpha previews (560x280 each)
    e_vis = np.repeat(earthlike_arr[:, :, 3:4], 3, axis=2)
    d_vis = np.repeat(dense_arr[:, :, 3:4], 3, axis=2)
    canvas[510:790, 120:680, :] = resize_bilinear(e_vis, 280, 560)
    canvas[510:790, 920:1480, :] = resize_bilinear(d_vis, 280, 560)
    canvas[:, 799:801, :] = 0.28

    draw_label(canvas, "CLOUDS_EARTHLIKE (2048X1024 RGBA)", 14, 14, scale=2)
    draw_label(canvas, "CLOUDS_DENSE (2048X1024 RGBA)", 814, 14, scale=2)

    out_fmt = "JPEG" if preview_out_path.lower().endswith((".jpg", ".jpeg")) else "PNG"
    save_numpy_image(canvas, preview_out_path, file_format=out_fmt, quality=92, has_alpha=False, is_data=False)


# ---------------------------------------------------------------------------
# Main pipeline per planet
# ---------------------------------------------------------------------------

def bake_single_planet(
    spec: PlanetSpec,
    input_dir: str,
    output_dir: str,
    preview_dir: Optional[str],
    albedo_w: int,
    aux_w: int,
    bake_samples: int,
    preview_samples: int,
    webp_quality: int,
) -> None:
    t0 = time.time()
    albedo_h = albedo_w // 2
    aux_h = aux_w // 2

    print(f"\n=== Baking {spec.name} [biome={spec.biome}, proj={spec.projection}] ===")
    clear_scene()
    scene = bpy.context.scene
    backend = configure_cycles(scene, samples=bake_samples, use_denoising=False)
    print(f"  Cycles backend: {backend}")

    sphere = create_uv_sphere("PlanetBakeSphere", segments=128, rings=64, radius=1.0)

    src_img = None
    if spec.projection != "procedural":
        assert spec.raw_file is not None
        raw_path = os.path.join(input_dir, spec.raw_file)
        if not os.path.isfile(raw_path):
            raise FileNotFoundError(f"Missing raw texture: {raw_path}")
        src_img = preprocess_equirect_image(raw_path, spec, target_w=albedo_w)

    # 1. Bake Albedo (2048x1024)
    alb_bake_img = bpy.data.images.new(f"bake_alb_{spec.name}", width=albedo_w, height=albedo_h, alpha=False)
    alb_bake_img.colorspace_settings.name = "sRGB"
    mat_alb = build_bake_material(spec, src_img, alb_bake_img, mode="albedo")
    bake_pass(sphere, mat_alb, "EMIT")
    albedo_arr = np.clip(image_to_numpy(alb_bake_img)[:, :, :3], 0.0, 1.0)

    # 2. Compute packed RGB Mask (aux_w x aux_h)
    albedo_aux = resize_bilinear(albedo_arr, aux_h, aux_w)
    mask_arr = compute_planet_mask(albedo_aux, spec)

    # 3. Bake Tangent-Space Normal (+Y up OpenGL, aux_w x aux_h)
    if spec.biome == "gas_giant":
        normal_arr = np.zeros((aux_h, aux_w, 3), dtype=np.float32)
        normal_arr[:, :, 0] = 0.5
        normal_arr[:, :, 1] = 0.5
        normal_arr[:, :, 2] = 1.0
    else:
        nrm_bake_img = bpy.data.images.new(f"bake_nrm_{spec.name}", width=aux_w, height=aux_h, alpha=False)
        nrm_bake_img.colorspace_settings.name = "Non-Color"
        mat_nrm = build_bake_material(spec, src_img, nrm_bake_img, mode="normal")
        bake_pass(sphere, mat_nrm, "NORMAL")
        normal_arr = np.clip(image_to_numpy(nrm_bake_img)[:, :, :3], 0.0, 1.0)
        # Flatten normal map smoothly on glossy water/acid pools (mask.R) so oceans stay mirror-smooth!
        if spec.biome in ("home_aegis", "home_vespera", "home_xylar", "oceanic", "rocky_mineral", "toxic"):
            flat_n = np.array([0.5, 0.5, 1.0], dtype=np.float32)[None, None, :]
            w_flat = np.clip(mask_arr[:, :, 0:1] * 1.15, 0.0, 1.0)
            normal_arr = normal_arr * (1.0 - w_flat) + flat_n * w_flat

    # Save WebP outputs
    os.makedirs(output_dir, exist_ok=True)
    albedo_out = os.path.join(output_dir, f"{spec.name}_albedo.webp")
    normal_out = os.path.join(output_dir, f"{spec.name}_normal.webp")
    mask_out = os.path.join(output_dir, f"{spec.name}_mask.webp")

    save_numpy_image(albedo_arr, albedo_out, file_format="WEBP", quality=webp_quality, has_alpha=False, is_data=False)
    save_numpy_image(normal_arr, normal_out, file_format="WEBP", quality=webp_quality, has_alpha=False, is_data=True)
    # Use lossless WebP (quality=100) for packed RGB mask to prevent YUV 4:2:0 cross-channel bleed
    save_numpy_image(mask_arr, mask_out, file_format="WEBP", quality=100, has_alpha=False, is_data=True)

    r_cov = float(np.mean(mask_arr[:, :, 0] > 0.1) * 100.0)
    g_cov = float(np.mean(mask_arr[:, :, 1] > 0.05) * 100.0)
    b_cov = float(np.mean(mask_arr[:, :, 2] > 0.05) * 100.0)
    leak_rg = float(np.max(mask_arr[:, :, 0] * mask_arr[:, :, 1]))
    leak_bg = float(np.max(mask_arr[:, :, 2] * mask_arr[:, :, 1]))
    print(
        f"  Saved WebP: albedo={os.path.getsize(albedo_out)//1024}KB, "
        f"normal={os.path.getsize(normal_out)//1024}KB, mask={os.path.getsize(mask_out)//1024}KB"
    )
    print(
        f"  Mask stats: R(spec)={r_cov:.1f}%, G(lights)={g_cov:.2f}%, B(nat)={b_cov:.2f}% | "
        f"max(R*G)={leak_rg:.4f}, max(B*G)={leak_bg:.4f}"
    )

    # 4. Optional preview contact sheet
    if preview_dir:
        os.makedirs(preview_dir, exist_ok=True)
        prev_out = os.path.join(preview_dir, f"preview_{spec.name}.jpg")
        render_planet_preview(
            spec=spec,
            albedo_path=albedo_out,
            normal_path=normal_out,
            mask_path=mask_out,
            albedo_arr=albedo_arr,
            normal_arr=normal_arr,
            mask_arr=mask_arr,
            preview_out_path=prev_out,
            samples=preview_samples,
        )
        print(f"  Preview saved: {prev_out}")

    print(f"  Done in {time.time() - t0:.1f}s")


def parse_args() -> argparse.Namespace:
    argv = sys.argv
    if "--" in argv:
        argv = argv[argv.index("--") + 1:]
    else:
        argv = []

    p = argparse.ArgumentParser(description="Bake 3D planet & cloud textures in Blender Cycles GPU")
    p.add_argument("--input", default="qa_runs/planet_raw", help="Input directory with raw planet textures")
    p.add_argument("--output", default="qa_runs/planet_baked", help="Output directory for baked WebP maps")
    p.add_argument("--preview", default="qa_runs/planet_preview", help="Output directory for preview PNG contact sheets")
    p.add_argument("--only", default=None, help="Comma-separated planet names or aliases to bake")
    p.add_argument("--all", action="store_true", help="Bake all 22 planets + 2 cloud maps")
    p.add_argument("--clouds", action="store_true", help="Also bake clouds_earthlike.webp and clouds_dense.webp")
    p.add_argument("--no-preview", action="store_true", help="Skip rendering preview contact sheets")
    p.add_argument("--albedo-size", type=int, default=2048, help="Albedo width (height = width/2), default 2048")
    p.add_argument("--aux-size", type=int, default=1024, help="Normal/Mask width (height = width/2), default 1024")
    p.add_argument("--samples", type=int, default=16, help="Cycles bake samples, default 16")
    p.add_argument("--preview-samples", type=int, default=32, help="Cycles preview render samples, default 32")
    p.add_argument("--quality", type=int, default=90, help="WebP quality (88-90), default 90")
    return p.parse_args(argv)


def main() -> None:
    args = parse_args()
    t_total = time.time()

    input_dir = os.path.abspath(args.input)
    output_dir = os.path.abspath(args.output)
    preview_dir = None if args.no_preview else os.path.abspath(args.preview)

    planets = resolve_planet_list(args.only, args.all)

    for spec in planets:
        bake_single_planet(
            spec=spec,
            input_dir=input_dir,
            output_dir=output_dir,
            preview_dir=preview_dir,
            albedo_w=args.albedo_size,
            aux_w=args.aux_size,
            bake_samples=args.samples,
            preview_samples=args.preview_samples,
            webp_quality=args.quality,
        )

    if args.all or args.clouds:
        print("\n=== Baking seamless 3D clouds (2048x1024 RGBA WebP) ===")
        os.makedirs(output_dir, exist_ok=True)
        e_path = os.path.join(output_dir, "clouds_earthlike.webp")
        d_path = os.path.join(output_dir, "clouds_dense.webp")
        e_arr = bake_cloud_map("clouds_earthlike", dense=False, out_path=e_path, samples=args.samples)
        d_arr = bake_cloud_map("clouds_dense", dense=True, out_path=d_path, samples=args.samples)
        print(
            f"  Saved clouds: earthlike={os.path.getsize(e_path)//1024}KB, "
            f"dense={os.path.getsize(d_path)//1024}KB"
        )
        if preview_dir:
            os.makedirs(preview_dir, exist_ok=True)
            c_prev = os.path.join(preview_dir, "preview_clouds.png")
            render_clouds_preview(e_path, d_path, e_arr, d_arr, c_prev, samples=args.preview_samples)
            print(f"  Cloud preview saved: {c_prev}")

    print(f"\nAll done in {time.time() - t_total:.1f}s!")


if __name__ == "__main__":
    main()
