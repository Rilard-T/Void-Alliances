#!/usr/bin/env python3
"""Headless Blender (bpy) planet texture baking & auxiliary map pipeline.

Usage:
    blender -b --python tools/bake_planets.py -- [options]

Examples:
    # Pilot bake + 3D preview spheres (equator seam, pole, night side):
    blender -b --python tools/bake_planets.py -- \
        --only planet_home_vespera \
        --preview-dir C:/Temp/planet_test \
        --output-dir C:/Temp/planet_test/out

    # Full batch bake of all 16 approved raw planet maps into ota-assets:
    blender -b --python tools/bake_planets.py -- \
        --input-dir "D:/AI/Void Alliances/Planet Textures (Flow Raw)" \
        --output-dir ota-assets/textures/planets
"""

from __future__ import annotations

import argparse
import math
import os
import struct
import sys
import zlib
from pathlib import Path

import bpy
import numpy as np


DEFAULT_INPUT_DIR = r"D:\AI\Void Alliances\Planet Textures (Flow Raw)"
DEFAULT_OUTPUT_DIR = "ota-assets/textures/planets"


# Mapping from raw JPG stem -> bake specification.
# Kinds:
#   homeworld_ocean : day + water specular + urban land night lights
#   homeworld_xylar : day + sparse turquoise-emerald rift/crater bioluminescence
#   oceanic         : day + water specular + colonized outpost lights
#   rocky           : day + water/basin specular + colonized outpost lights
#   ice_crystal     : day + ice/sea specular + natural crystal fissure glow
#   volcanic        : day + natural molten lava fissure glow
#   barren          : day + colonized outpost lights
PLANET_SPECS: dict[str, dict[str, str]] = {
    "planet_home_aegis": {
        "day": "planet_aegis_homeworld.png",
        "emissive": "planet_aegis_emissive.png",
        "specular": "planet_aegis_specular.png",
        "kind": "homeworld_aegis",
    },
    "planet_home_vespera": {
        "day": "planet_vespera_homeworld.png",
        "emissive": "planet_vespera_emissive.png",
        "specular": "planet_vespera_specular.png",
        "kind": "homeworld_vespera",
    },
    "planet_home_xylar": {
        "day": "planet_xylar_homeworld.png",
        "emissive": "planet_xylar_emissive.png",
        "kind": "homeworld_xylar",
    },
    "planet_oceanic_01": {
        "day": "planet_oceanic_01.png",
        "emissive": "planet_oceanic_01_colonized_emissive.png",
        "specular": "planet_oceanic_01_specular.png",
        "kind": "oceanic",
    },
    "planet_oceanic_02": {
        "day": "planet_oceanic_02.png",
        "emissive": "planet_oceanic_02_colonized_emissive.png",
        "specular": "planet_oceanic_02_specular.png",
        "kind": "oceanic",
    },
    "planet_rocky_mineral_01": {
        "day": "planet_rocky_mineral_01.png",
        "emissive": "planet_rocky_mineral_01_colonized_emissive.png",
        "specular": "planet_rocky_mineral_01_specular.png",
        "kind": "rocky",
    },
    "planet_rocky_mineral_02": {
        "day": "planet_rocky_mineral_02.png",
        "emissive": "planet_rocky_mineral_02_colonized_emissive.png",
        "specular": "planet_rocky_mineral_02_specular.png",
        "kind": "rocky",
    },
    "planet_ice_crystal_01": {
        "day": "planet_ice_crystal_01.png",
        "emissive": "planet_ice_crystal_01_emissive.png",
        "specular": "planet_ice_crystal_01_specular.png",
        "kind": "ice_crystal",
    },
    "planet_ice_crystal_02": {
        "day": "planet_ice_crystal_02.png",
        "emissive": "planet_ice_crystal_02_emissive.png",
        "specular": "planet_ice_crystal_02_specular.png",
        "kind": "ice_crystal",
    },
    "planet_volcanic_01": {
        "day": "planet_volcanic_01.png",
        "emissive": "planet_volcanic_01_emissive.png",
        "kind": "volcanic",
    },
    "planet_volcanic_02": {
        "day": "planet_volcanic_02.png",
        "emissive": "planet_volcanic_02_emissive.png",
        "kind": "volcanic",
    },
    "planet_volcanic_03": {
        "day": "planet_volcanic_03.png",
        "emissive": "planet_volcanic_03_emissive.png",
        "kind": "volcanic",
    },
    "planet_barren_lunar_01": {
        "day": "planet_barren_lunar_01.png",
        "emissive": "planet_barren_lunar_01_colonized_emissive.png",
        "kind": "barren",
    },
    "planet_barren_lunar_02": {
        "day": "planet_barren_lunar_02.png",
        "emissive": "planet_barren_lunar_02_colonized_emissive.png",
        "kind": "barren",
    },
    "planet_barren_iron_rust_01": {
        "day": "planet_barren_iron_rust_01.png",
        "emissive": "planet_barren_iron_rust_01_colonized_emissive.png",
        "kind": "barren",
    },
    "planet_barren_iron_graphite_02": {
        "day": "planet_barren_iron_graphite_02.png",
        "emissive": "planet_barren_iron_graphite_02_colonized_emissive.png",
        "kind": "barren",
    },
}

LEGACY_PRESERVED_FILES = (
    "planet_gas_giant.png",
    "planet_toxic.png",
    "planet_toxic_colonized_emissive.png",
)


def parse_args(argv: list[str]) -> argparse.Namespace:
    if "--" in argv:
        argv = argv[argv.index("--") + 1 :]
    else:
        argv = []

    parser = argparse.ArgumentParser(description="Bake 16 planet textures via headless Blender.")
    parser.add_argument("--input-dir", default=DEFAULT_INPUT_DIR)
    parser.add_argument("--output-dir", default=DEFAULT_OUTPUT_DIR)
    parser.add_argument("--width", type=int, default=1024)
    parser.add_argument("--height", type=int, default=512)
    parser.add_argument(
        "--mode",
        choices=("equirect-seamless", "triplanar"),
        default="equirect-seamless",
        help="Projection strategy before baking to equirectangular UV.",
    )
    parser.add_argument(
        "--box-blend",
        type=float,
        default=0.30,
        help="Box blend factor for --mode triplanar (default 0.30).",
    )
    parser.add_argument(
        "--only",
        default=None,
        help="Comma-separated raw stems to process (e.g. planet_home_vespera).",
    )
    parser.add_argument(
        "--preview-dir",
        default=None,
        help="Optional directory to render 3D preview spheres (equator seam, pole, night).",
    )
    parser.add_argument(
        "--preserve-legacy-biomes",
        action=argparse.BooleanOptionalAction,
        default=True,
        help="Downscale retained legacy biome maps (gas_giant, toxic) to target resolution.",
    )
    return parser.parse_args(argv)


# ---------------------------------------------------------------------------
# Pure-NumPy PNG I/O & signal-processing helpers (no external deps needed)
# ---------------------------------------------------------------------------

def write_png(path: Path, arr: np.ndarray) -> None:
    """Write an RGB (H, W, 3) or grayscale (H, W) float32/uint8 array as compressed PNG."""
    path.parent.mkdir(parents=True, exist_ok=True)
    if arr.dtype != np.uint8:
        arr = np.clip(np.rint(arr * 255.0), 0, 255).astype(np.uint8)

    if arr.ndim == 2:
        h, w = arr.shape
        color_type = 0  # grayscale
        raw_rows = arr
    elif arr.ndim == 3 and arr.shape[2] == 3:
        h, w, _ = arr.shape
        color_type = 2  # RGB
        raw_rows = arr.reshape(h, w * 3)
    else:
        raise ValueError(f"Unsupported PNG array shape: {arr.shape}")

    # PNG Sub filter (filter byte = 1) per row yields significantly smaller files
    # than unfiltered scanlines for smooth planet maps and sparse emissive masks.
    bpp = 1 if color_type == 0 else 3
    filtered = np.empty((h, 1 + raw_rows.shape[1]), dtype=np.uint8)
    filtered[:, 0] = 1
    filtered[:, 1 : 1 + bpp] = raw_rows[:, :bpp]
    filtered[:, 1 + bpp :] = (
        raw_rows[:, bpp:].astype(np.int16) - raw_rows[:, :-bpp].astype(np.int16)
    ).astype(np.uint8)
    compressed = zlib.compress(filtered.tobytes(), level=9)

    def chunk(tag: bytes, payload: bytes) -> bytes:
        body = tag + payload
        return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", w, h, 8, color_type, 0, 0, 0)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", compressed) + chunk(b"IEND", b"")
    path.write_bytes(data)


def load_blender_image_topdown(filepath: Path) -> np.ndarray:
    """Load an image via Blender and return (H, W, 3) float32 sRGB in [0, 1], row 0 = north/top."""
    img = bpy.data.images.load(str(filepath), check_existing=False)
    img.colorspace_settings.name = "sRGB"
    w, h = img.size
    pixels = np.empty(w * h * 4, dtype=np.float32)
    img.pixels.foreach_get(pixels)
    bpy.data.images.remove(img)
    arr = pixels.reshape((h, w, 4))[:, :, :3]
    # Blender stores bottom-to-top; flip vertically so index 0 is North (top).
    return np.ascontiguousarray(arr[::-1, :, :])


def make_blender_image_from_topdown(name: str, arr_topdown: np.ndarray, colorspace: str = "sRGB") -> bpy.types.Image:
    """Create a Blender Image datablock from (H, W, 3) float32 top-down array."""
    h, w, _ = arr_topdown.shape
    img = bpy.data.images.new(name=name, width=w, height=h, alpha=False, float_buffer=False)
    img.colorspace_settings.name = colorspace
    bottom_up = arr_topdown[::-1, :, :]
    rgba = np.ones((h, w, 4), dtype=np.float32)
    rgba[:, :, :3] = np.clip(bottom_up, 0.0, 1.0)
    img.pixels.foreach_set(rgba.ravel())
    img.pack()
    return img


def wrap_blur_x(arr: np.ndarray, radius: int) -> np.ndarray:
    """Separable circular horizontal box blur (wraps across 0/360 longitude)."""
    if radius <= 0:
        return arr
    k = 2 * radius + 1
    padded = np.concatenate([arr[:, -radius:], arr, arr[:, :radius]], axis=1)
    cs = np.cumsum(padded, axis=1, dtype=np.float64)
    zero = np.zeros((arr.shape[0], 1) + arr.shape[2:], dtype=np.float64)
    cs = np.concatenate([zero, cs], axis=1)
    return ((cs[:, k:] - cs[:, :-k]) / float(k)).astype(np.float32)


def clamp_blur_y(arr: np.ndarray, radius: int) -> np.ndarray:
    """Separable vertical box blur with edge clamping at poles."""
    if radius <= 0:
        return arr
    k = 2 * radius + 1
    padded = np.pad(arr, ((radius, radius),) + ((0, 0),) * (arr.ndim - 1), mode="edge")
    cs = np.cumsum(padded, axis=0, dtype=np.float64)
    zero = np.zeros((1,) + arr.shape[1:], dtype=np.float64)
    cs = np.concatenate([zero, cs], axis=0)
    return ((cs[k:] - cs[:-k]) / float(k)).astype(np.float32)


def gaussian_approx_blur(arr: np.ndarray, radius: int, passes: int = 2) -> np.ndarray:
    out = arr.astype(np.float32, copy=True)
    for _ in range(passes):
        out = wrap_blur_x(out, radius)
        out = clamp_blur_y(out, radius)
    return out


def rgb_to_hsv_stats(rgb: np.ndarray) -> tuple[np.ndarray, np.ndarray, np.ndarray]:
    """Return (max_c, min_c, saturation, value) fast vectorized helpers."""
    r = rgb[:, :, 0]
    g = rgb[:, :, 1]
    b = rgb[:, :, 2]
    cmax = np.maximum(np.maximum(r, g), b)
    cmin = np.minimum(np.minimum(r, g), b)
    delta = cmax - cmin
    sat = np.where(cmax > 1e-5, delta / np.maximum(cmax, 1e-5), 0.0)
    return sat.astype(np.float32), cmax.astype(np.float32), delta.astype(np.float32)


def smoothstep(edge0: float, edge1: float, x: np.ndarray | float) -> np.ndarray | float:
    t = np.clip((x - edge0) / max(edge1 - edge0, 1e-6), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


# ---------------------------------------------------------------------------
# Spherical seam heal & pole conditioning
# ---------------------------------------------------------------------------

def condition_equirectangular_seamless(arr: np.ndarray) -> np.ndarray:
    """Eliminate 0/360 meridian seam and polar pinch while preserving equirectangular layout."""
    h, w, _ = arr.shape
    out = arr.astype(np.float32, copy=True)

    # 1. Non-mirrored periodic boundary offset healing across the 0°/360° seam.
    # Spreads the exact edge delta smoothly over ~4% of width on each side using
    # a half-cosine decay, eliminating any vertical seam without mirroring terrain.
    band = max(16, int(round(w * 0.04)))
    edge_delta = out[:, -1, :] - out[:, 0, :]  # shape (H, 3)
    for i in range(band):
        weight = 0.5 * 0.5 * (1.0 + math.cos(math.pi * i / float(band)))
        out[:, i, :] += edge_delta * weight
        out[:, w - 1 - i, :] -= edge_delta * weight

    # Enforce exact equality at col[0] and col[-1]
    edge_avg = 0.5 * (out[:, 0, :] + out[:, -1, :])
    out[:, 0, :] = edge_avg
    out[:, -1, :] = edge_avg

    # 2. Azimuthal pole-cap smoothing (top & bottom ~6% of latitude).
    # Smoothly increases horizontal wrap blur radius as cos(lat) -> 0 and
    # converges to the exact pole ring mean at y=0 and y=h-1.
    pole_rows = max(8, int(round(h * 0.065)))
    for dy in range(pole_rows):
        t = 1.0 - (dy / float(pole_rows))  # 1.0 at pole, 0.0 at boundary
        t_smooth = t * t * (3.0 - 2.0 * t)
        blur_r = max(1, int(round((w * 0.45) * (t_smooth ** 1.7))))

        for row_idx in (dy, h - 1 - dy):
            row_band = out[row_idx : row_idx + 1, :, :]
            blurred_row = wrap_blur_x(row_band, min(blur_r, w // 2 - 1))[0]
            pole_mean = row_band.mean(axis=1, keepdims=True)[0]
            mix_mean = t_smooth ** 3.0
            blended = (1.0 - mix_mean) * blurred_row + mix_mean * pole_mean
            out[row_idx, :, :] = (1.0 - t_smooth) * out[row_idx, :, :] + t_smooth * blended

    return np.clip(out, 0.0, 1.0)


# ---------------------------------------------------------------------------
# Blender headless scene setup & baking
# ---------------------------------------------------------------------------

def reset_blender_scene(width: int, height: int) -> None:
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 1
    scene.cycles.use_denoising = False
    scene.cycles.max_bounces = 1
    scene.cycles.diffuse_bounces = 0
    scene.cycles.glossy_bounces = 0

    # Keep baked albedo faithful to approved sRGB artwork without Filmic/AgX tone curve.
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"
    scene.view_settings.exposure = 0.0
    scene.view_settings.gamma = 1.0

    scene.render.image_settings.file_format = "PNG"
    scene.render.image_settings.color_mode = "RGB"
    scene.render.image_settings.color_depth = "8"
    scene.render.resolution_x = width
    scene.render.resolution_y = height
    scene.render.resolution_percentage = 100


def create_full_uv_sphere(
    name: str = "BakeSphere",
    segments: int = 128,
    rings: int = 64,
    pole_sin_eps: float = 0.0,
) -> bpy.types.Object:
    """Create a unit UV sphere whose UVs cover 100% of [0,1]x[0,1] with no polar UV gaps.

    When pole_sin_eps > 0 (used during Cycles baking), the pole ring keeps a tiny
    non-zero radius so Cycles never discards degenerate zero-area triangles at the
    poles, guaranteeing 100% pixel coverage at row 0 and row H-1.
    """
    mesh = bpy.data.meshes.new(name)
    verts: list[tuple[float, float, float]] = []
    faces: list[tuple[int, int, int, int]] = []
    uvs: list[tuple[float, float]] = []

    for y in range(rings + 1):
        v = y / float(rings)  # 0 = North Pole (+Z), 1 = South Pole (-Z)
        theta = v * math.pi
        sin_t = max(math.sin(theta), pole_sin_eps) if pole_sin_eps > 0.0 else math.sin(theta)
        cos_t = math.cos(theta)
        for x in range(segments + 1):
            u = x / float(segments)
            phi = u * math.pi * 2.0
            vx = sin_t * math.cos(phi)
            vy = sin_t * math.sin(phi)
            vz = cos_t
            verts.append((vx, vy, vz))

    for y in range(rings):
        for x in range(segments):
            a = y * (segments + 1) + x
            b = a + segments + 1
            faces.append((a, a + 1, b + 1, b))
            u0 = x / float(segments)
            u1 = (x + 1) / float(segments)
            v0 = 1.0 - (y / float(rings))
            v1 = 1.0 - ((y + 1) / float(rings))
            uvs.extend(((u0, v0), (u1, v0), (u1, v1), (u0, v1)))

    mesh.from_pydata(verts, [], faces)
    uv_layer = mesh.uv_layers.new(name="UVMap")
    for idx, uv in enumerate(uvs):
        uv_layer.data[idx].uv = uv
    for poly in mesh.polygons:
        poly.use_smooth = True
    mesh.update()

    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    return obj


def bake_sphere_map(
    raw_path: Path,
    width: int,
    height: int,
    mode: str,
    box_blend: float,
) -> np.ndarray:
    """Bake a raw JPG onto a smooth Blender UV sphere into a seamless (H, W, 3) top-down array."""
    reset_blender_scene(width, height)

    sphere = create_full_uv_sphere(segments=128, rings=64, pole_sin_eps=1e-4)

    mat = bpy.data.materials.new(name="PlanetBakeMat")
    if not mat.use_nodes:
        mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    out_node = nodes.new("ShaderNodeOutputMaterial")
    emit_node = nodes.new("ShaderNodeEmission")
    emit_node.inputs["Strength"].default_value = 1.0
    coord_node = nodes.new("ShaderNodeTexCoord")

    if mode == "equirect-seamless":
        raw_arr = load_blender_image_topdown(raw_path)
        conditioned = condition_equirectangular_seamless(raw_arr)
        src_img = make_blender_image_from_topdown("ConditionedSource", conditioned, colorspace="sRGB")

        env_node = nodes.new("ShaderNodeTexEnvironment")
        env_node.image = src_img
        env_node.projection = "EQUIRECTANGULAR"
        env_node.interpolation = "Linear"
        links.new(coord_node.outputs["Object"], env_node.inputs["Vector"])
        links.new(env_node.outputs["Color"], emit_node.inputs["Color"])
    else:
        src_img = bpy.data.images.load(str(raw_path), check_existing=False)
        src_img.colorspace_settings.name = "sRGB"

        tex_node = nodes.new("ShaderNodeTexImage")
        tex_node.image = src_img
        tex_node.projection = "BOX"
        tex_node.projection_blend = float(box_blend)
        tex_node.interpolation = "Linear"
        links.new(coord_node.outputs["Object"], tex_node.inputs["Vector"])
        links.new(tex_node.outputs["Color"], emit_node.inputs["Color"])

    links.new(emit_node.outputs["Emission"], out_node.inputs["Surface"])

    # Bake target node
    target_img = bpy.data.images.new(name="BakeTarget", width=width, height=height, alpha=False, float_buffer=False)
    target_img.colorspace_settings.name = "sRGB"
    bake_node = nodes.new("ShaderNodeTexImage")
    bake_node.image = target_img
    nodes.active = bake_node

    sphere.data.materials.append(mat)
    bpy.ops.object.select_all(action="DESELECT")
    sphere.select_set(True)
    bpy.context.view_layer.objects.active = sphere

    bpy.ops.object.bake(type="EMIT", margin=0, use_clear=True)

    pixels = np.empty(width * height * 4, dtype=np.float32)
    target_img.pixels.foreach_get(pixels)
    baked_bottom_up = pixels.reshape((height, width, 4))[:, :, :3]
    baked_top_down = np.ascontiguousarray(baked_bottom_up[::-1, :, :])

    # Post-bake exact seam closure on the UV boundary (fixes sub-pixel linear wrap).
    edge = 0.5 * (baked_top_down[:, 0, :] + baked_top_down[:, -1, :])
    baked_top_down[:, 0, :] = edge
    baked_top_down[:, -1, :] = edge

    return np.clip(baked_top_down, 0.0, 1.0)


# ---------------------------------------------------------------------------
# Auxiliary map generators (water/specular + night lights / bioluminescence)
# ---------------------------------------------------------------------------

def latitude_grid(height: int, width: int) -> tuple[np.ndarray, np.ndarray]:
    """Return (lat_deg, lat_rad) arrays broadcastable to (H, W)."""
    y = (np.arange(height, dtype=np.float32) + 0.5) / float(height)
    lat_rad = (0.5 - y) * math.pi  # +pi/2 at north pole, -pi/2 at south pole
    lat_deg = np.degrees(lat_rad)[:, None]
    return np.broadcast_to(lat_deg, (height, width)), np.broadcast_to(lat_rad[:, None], (height, width))


def detect_ocean_mask(day: np.ndarray, kind: str) -> np.ndarray:
    """Detect ocean/water/ice-sea mask in [0, 1] from baked sRGB day map."""
    r = day[:, :, 0]
    g = day[:, :, 1]
    b = day[:, :, 2]
    sat, val, _ = rgb_to_hsv_stats(day)
    lat_deg, _ = latitude_grid(day.shape[0], day.shape[1])

    # Polar ice / snow cap suppression
    polar_snow = (val > 0.62) & (sat < 0.28)
    high_lat = np.abs(lat_deg) > 77.0

    if kind == "ice_crystal":
        # Dark frozen oceans & smooth ice flats get specular; rough mountain ridges stay matte.
        deep_ice_sea = (b > r * 1.18) & (val < 0.42) & (sat > 0.22)
        ice_flat = (b >= r * 1.05) & (val > 0.35) & (val < 0.78)
        raw = np.where(deep_ice_sea, 0.90, np.where(ice_flat, 0.32, 0.0)).astype(np.float32)
        raw = np.where(high_lat & (val > 0.65), 0.22, raw)
        return np.clip(gaussian_approx_blur(raw, radius=2, passes=1), 0.0, 1.0)

    if kind in ("homeworld_aegis", "homeworld_vespera", "oceanic", "rocky"):
        if kind == "homeworld_vespera":
            # Vespera has deep teal/cyan oceans and purple-sage continents.
            water = (b > r * 1.08) & (g >= r * 0.96) & (val < 0.52) & (sat > 0.20)
        elif kind == "rocky":
            # Rocky mineral planets have slate-blue shallow seas and dry brown/grey highlands.
            water = (b > r * 1.12) & (val < 0.48) & (sat > 0.16)
        else:
            # Aegis & oceanic worlds: rich blue/cyan seas.
            water = (b > r * 1.14) & (b > 0.08) & (val < 0.65) & (sat > 0.18)

        water = water & (~polar_snow)
        mask = gaussian_approx_blur(water.astype(np.float32), radius=2, passes=2)
        return np.clip(smoothstep(0.28, 0.72, mask), 0.0, 1.0)

    return np.zeros((day.shape[0], day.shape[1]), dtype=np.float32)


def generate_city_lights(
    day: np.ndarray,
    water_mask: np.ndarray,
    seed_name: str,
    density: float,
    palette: str,
) -> np.ndarray:
    """Generate deterministic coastal & lowland urban night lights strictly outside oceans and poles."""
    h, w, _ = day.shape
    sat, val, _ = rgb_to_hsv_stats(day)
    lat_deg, lat_rad = latitude_grid(h, w)

    # Strictly dry land outside polar caps & high snow peaks
    dry_land = (water_mask < 0.22)
    not_snow = ~((val > 0.66) & (sat < 0.26))
    habitable_lat = np.abs(lat_deg) < 64.0
    lat_fade = 1.0 - smoothstep(48.0, 66.0, np.abs(lat_deg))
    land_mask = (dry_land & not_snow & habitable_lat).astype(np.float32) * lat_fade

    # Coastal attractiveness: dilated water minus water highlights fertile shorelines
    coastal_band = np.clip(gaussian_approx_blur(water_mask, radius=8, passes=2) - water_mask, 0.0, 1.0)
    coastal_weight = 0.35 + 1.35 * np.clip(coastal_band * 3.0, 0.0, 1.0)
    # Prefer flatter lowlands over dark sharp mountain shadows
    terrain_weight = smoothstep(0.14, 0.45, val) * (1.0 - 0.55 * smoothstep(0.60, 0.85, val))
    suitability = land_mask * coastal_weight * terrain_weight

    rng = np.random.default_rng(zlib.crc32(seed_name.encode("utf-8")))
    lights = np.zeros((h, w, 3), dtype=np.float32)

    # Place multi-scale city hubs weighted by suitability
    flat_weights = np.clip(suitability, 0.0, None).ravel()
    total_w = float(flat_weights.sum())
    if total_w <= 1e-6:
        return lights
    probs = flat_weights / total_w

    num_hubs = int(round(85 * density))
    chosen = rng.choice(h * w, size=num_hubs, replace=False, p=probs)

    # Coordinate helpers for periodic horizontal distances
    yy, xx = np.mgrid[0:h, 0:w]
    yy = yy.astype(np.float32)
    xx = xx.astype(np.float32)

    core_field = np.zeros((h, w), dtype=np.float32)
    sprawl_field = np.zeros((h, w), dtype=np.float32)

    for idx in chosen:
        cy = int(idx // w)
        cx = int(idx % w)
        cos_lat = max(0.35, math.cos(float(lat_rad[cy, cx])))
        rad_y = float(rng.uniform(3.5, 9.5) * (0.85 + 0.3 * density))
        rad_x = rad_y / cos_lat

        dx = np.abs(xx - float(cx))
        dx = np.minimum(dx, float(w) - dx)
        dy = yy - float(cy)
        dist2 = (dx / rad_x) ** 2 + (dy / rad_y) ** 2

        hub_power = float(rng.uniform(0.65, 1.25))
        core_field += np.exp(-dist2 * 4.5) * hub_power
        sprawl_field += np.exp(-dist2 * 1.1) * hub_power

        # Scatter 4–7 satellite towns around major hubs
        for _ in range(int(rng.integers(4, 8))):
            ox = (cx + int(round(rng.normal(0.0, rad_x * 1.6)))) % w
            oy = int(np.clip(cy + int(round(rng.normal(0.0, rad_y * 1.6))), 0, h - 1))
            if suitability[oy, ox] < 0.12:
                continue
            sr_y = float(rng.uniform(1.6, 3.8))
            sr_x = sr_y / cos_lat
            sdx = np.minimum(np.abs(xx - float(ox)), float(w) - np.abs(xx - float(ox)))
            sdy = yy - float(oy)
            sdist2 = (sdx / sr_x) ** 2 + (sdy / sr_y) ** 2
            sprawl_field += np.exp(-sdist2 * 2.2) * float(rng.uniform(0.4, 0.9))

    # Fine starlight-city speckle (discrete clusters & transit filaments, never uniform noise)
    speckle = rng.random((h, w), dtype=np.float32)
    micro_dots = (speckle > 0.72).astype(np.float32) * (0.35 + 0.65 * rng.random((h, w), dtype=np.float32))
    bright_nodes = (speckle > 0.94).astype(np.float32) * 1.4

    intensity = np.clip(sprawl_field * 0.55, 0.0, 1.4) * micro_dots + np.clip(core_field * 0.65, 0.0, 1.2) * (0.45 + bright_nodes)
    intensity *= smoothstep(0.10, 0.40, suitability)
    intensity = np.clip(intensity, 0.0, 1.0)

    # Zero out tiny sub-threshold noise so night oceans/wilderness compress cleanly to black
    intensity = np.where(intensity < 0.04, 0.0, intensity)

    if palette == "aegis":
        # Cool ivory-white urban cores + subtle cyan civic accents
        warm = np.array([1.00, 0.90, 0.72], dtype=np.float32)
        cyan = np.array([0.45, 0.88, 1.00], dtype=np.float32)
        tint = np.where((core_field > 0.55)[:, :, None], cyan, warm)
        lights = intensity[:, :, None] * tint
    elif palette == "vespera":
        # Golden-amber metropolitan belts + warm cream highlights
        amber = np.array([1.00, 0.74, 0.32], dtype=np.float32)
        cream = np.array([1.00, 0.92, 0.68], dtype=np.float32)
        mix = np.clip(core_field, 0.0, 1.0)[:, :, None]
        lights = intensity[:, :, None] * ((1.0 - mix) * amber + mix * cream)
    else:
        # Neutral colonized outposts: warm golden-white
        outpost = np.array([1.00, 0.80, 0.45], dtype=np.float32)
        lights = intensity[:, :, None] * outpost

    return np.clip(lights, 0.0, 1.0)


def generate_xylar_bioluminescence(day: np.ndarray, seed_name: str) -> np.ndarray:
    """Generate rare turquoise-emerald bioluminescent nodes along Xylar rifts and craters."""
    h, w, _ = day.shape
    r = day[:, :, 0]
    g = day[:, :, 1]

    # Identify thin bright turquoise/emerald rift veins & crater rims on dark crust,
    # suppressing broad flat green seas via tight local high-pass filtering.
    sat, val, _ = rgb_to_hsv_stats(day)
    local_val = gaussian_approx_blur(val, radius=4, passes=2)
    rift_contrast = np.clip((val - local_val) * 5.0, 0.0, 1.0)
    bio_hue = np.clip((g - r * 1.12) * 3.5, 0.0, 1.0) * smoothstep(0.22, 0.55, sat)
    sharp_rifts = rift_contrast * bio_hue * smoothstep(0.22, 0.52, val)

    # Sparse deterministic organic node clusters (no city grids).
    rng = np.random.default_rng(zlib.crc32(seed_name.encode("utf-8")))
    coarse = rng.random((h // 4, w // 4), dtype=np.float32)
    coarse_up = np.repeat(np.repeat(coarse, 4, axis=0), 4, axis=1)[:h, :w]
    organic_patches = gaussian_approx_blur((coarse_up > 0.78).astype(np.float32), radius=5, passes=2)
    node_mask = smoothstep(0.24, 0.54, organic_patches)

    # Rare bright bioluminescent nodes + subtle rift trace
    pinpoints = (rng.random((h, w), dtype=np.float32) > 0.88).astype(np.float32) * sharp_rifts
    glow = sharp_rifts * (0.10 + 0.90 * node_mask) + pinpoints * 0.65
    glow = gaussian_approx_blur(glow, radius=1, passes=1)
    glow = np.where(glow < 0.06, 0.0, np.clip(glow * 1.45, 0.0, 1.0))

    # Turquoise-emerald palette (#14F5B8 .. #0CD87A)
    emerald = np.array([0.05, 0.86, 0.54], dtype=np.float32)
    turquoise = np.array([0.16, 0.98, 0.84], dtype=np.float32)
    mix = np.clip(pinpoints * 2.2, 0.0, 1.0)[:, :, None]
    out = glow[:, :, None] * ((1.0 - mix) * emerald + mix * turquoise)
    return np.clip(out, 0.0, 1.0)


def generate_volcanic_emissive(day: np.ndarray) -> np.ndarray:
    """Extract molten lava fissures directly from volcanic albedo."""
    r = day[:, :, 0]
    g = day[:, :, 1]
    b = day[:, :, 2]

    warmth = np.clip((r - b) * 1.8, 0.0, 1.0) * np.clip((r - g * 0.78) * 2.4, 0.0, 1.0)
    lava_mask = smoothstep(0.28, 0.58, r) * smoothstep(0.12, 0.42, warmth)
    halo = gaussian_approx_blur(lava_mask, radius=2, passes=1)
    combined = np.clip(lava_mask * 0.85 + halo * 0.45, 0.0, 1.0)
    combined = np.where(combined < 0.04, 0.0, combined)

    core = np.array([1.00, 0.42, 0.06], dtype=np.float32)
    hot = np.array([1.00, 0.78, 0.22], dtype=np.float32)
    t = smoothstep(0.55, 0.95, combined)[:, :, None]
    return np.clip(combined[:, :, None] * ((1.0 - t) * core + t * hot), 0.0, 1.0)


def generate_ice_crystal_emissive(day: np.ndarray) -> np.ndarray:
    """Extract luminous cyan crystalline rifts from ice-crystal albedo."""
    r = day[:, :, 0]
    g = day[:, :, 1]
    b = day[:, :, 2]
    sat, val, _ = rgb_to_hsv_stats(day)

    cyan_vein = np.clip((b - r) * 2.4, 0.0, 1.0) * smoothstep(0.36, 0.72, b) * smoothstep(0.28, 0.65, g)
    blurred = gaussian_approx_blur(cyan_vein, radius=5, passes=2)
    sharp = np.clip((cyan_vein - blurred * 0.75) * 2.8, 0.0, 1.0) * smoothstep(0.22, 0.55, sat) * smoothstep(0.32, 0.82, val)
    sharp = np.where(sharp < 0.04, 0.0, sharp)
    tint = np.array([0.32, 0.86, 1.00], dtype=np.float32)
    return np.clip(sharp[:, :, None] * tint, 0.0, 1.0)


def generate_toxic_colonized_emissive(day: np.ndarray, seed_name: str = "planet_toxic") -> np.ndarray:
    """Generate pixel-aligned acid pool glow + dry-crust outposts directly from planet_toxic.png."""
    r = day[:, :, 0]
    g = day[:, :, 1]
    b = day[:, :, 2]

    # Green acid crater basins: green strongly exceeds red and blue.
    ratio_gr = g / np.maximum(r, 1e-4)
    acid_pool = (
        smoothstep(1.16, 1.38, ratio_gr)
        * smoothstep(0.26, 0.52, g)
        * smoothstep(0.18, 0.44, g - b)
    )
    acid_pool_smooth = np.clip(gaussian_approx_blur(acid_pool, radius=2, passes=2), 0.0, 1.0)

    # Inner bright acid vents/rims aligned directly to the green basins of planet_toxic.png
    inner_pool = smoothstep(0.55, 0.95, acid_pool_smooth)
    pool_center = gaussian_approx_blur(inner_pool, radius=8, passes=2)
    acid_intensity = np.clip(inner_pool * (0.28 + 0.52 * pool_center), 0.0, 0.80)
    acid_intensity = np.where(acid_intensity < 0.04, 0.0, acid_intensity)
    acid_tint = np.array([0.32, 0.95, 0.22], dtype=np.float32)
    acid_glow = acid_intensity[:, :, None] * acid_tint

    # Colonized outposts strictly on dry sulfur/basalt crust outside acid basins & poles.
    outposts = generate_city_lights(day, water_mask=acid_pool_smooth, seed_name=seed_name, density=0.45, palette="outpost")
    combined = np.clip(acid_glow + outposts, 0.0, 1.0)
    return np.where(combined < 0.04, 0.0, combined)


# ---------------------------------------------------------------------------
# Pilot 3D sphere verification renders (equator seam, pole, night side)
# ---------------------------------------------------------------------------

def render_pilot_previews(
    stem: str,
    day_path: Path,
    emissive_path: Path | None,
    specular_path: Path | None,
    preview_dir: Path,
) -> None:
    """Render 3D verification spheres in Blender to check 0/360 seam, pole cap, and night lights."""
    preview_dir.mkdir(parents=True, exist_ok=True)
    reset_blender_scene(512, 512)
    scene = bpy.context.scene
    scene.cycles.samples = 16
    scene.render.engine = "CYCLES"
    scene.view_settings.view_transform = "Standard"
    scene.view_settings.look = "None"

    world = bpy.data.worlds.new("SpaceWorld")
    scene.world = world
    if not world.use_nodes:
        world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs["Color"].default_value = (0.01, 0.015, 0.025, 1.0)
        bg.inputs["Strength"].default_value = 1.0

    sphere = create_full_uv_sphere(name="PreviewSphere", segments=128, rings=64)

    mat = bpy.data.materials.new("PreviewMat")
    if not mat.use_nodes:
        mat.use_nodes = True
    nodes = mat.node_tree.nodes
    links = mat.node_tree.links
    nodes.clear()

    out_node = nodes.new("ShaderNodeOutputMaterial")
    bsdf = nodes.new("ShaderNodeBsdfPrincipled")
    bsdf.inputs["Roughness"].default_value = 0.82
    if "Specular IOR Level" in bsdf.inputs:
        bsdf.inputs["Specular IOR Level"].default_value = 0.25

    day_node = nodes.new("ShaderNodeTexImage")
    day_img = bpy.data.images.load(str(day_path), check_existing=False)
    day_img.colorspace_settings.name = "sRGB"
    day_node.image = day_img
    links.new(day_node.outputs["Color"], bsdf.inputs["Base Color"])

    if specular_path and specular_path.is_file():
        spec_node = nodes.new("ShaderNodeTexImage")
        spec_img = bpy.data.images.load(str(specular_path), check_existing=False)
        spec_img.colorspace_settings.name = "Non-Color"
        spec_node.image = spec_img
        # Invert specular mask -> roughness (water = smooth/glossy, land = matte)
        inv = nodes.new("ShaderNodeMath")
        inv.operation = "MULTIPLY_ADD"
        inv.inputs[1].default_value = -0.62
        inv.inputs[2].default_value = 0.85
        links.new(spec_node.outputs["Color"], inv.inputs[0])
        links.new(inv.outputs["Value"], bsdf.inputs["Roughness"])

    if emissive_path and emissive_path.is_file():
        emi_node = nodes.new("ShaderNodeTexImage")
        emi_img = bpy.data.images.load(str(emissive_path), check_existing=False)
        emi_img.colorspace_settings.name = "sRGB"
        emi_node.image = emi_img
        if "Emission Color" in bsdf.inputs:
            links.new(emi_node.outputs["Color"], bsdf.inputs["Emission Color"])
            bsdf.inputs["Emission Strength"].default_value = 1.8

    links.new(bsdf.outputs["BSDF"], out_node.inputs["Surface"])
    sphere.data.materials.append(mat)

    # Camera + Sun light
    cam_data = bpy.data.cameras.new("PreviewCam")
    cam_data.lens = 45.0
    cam = bpy.data.objects.new("PreviewCam", cam_data)
    scene.collection.objects.link(cam)
    scene.camera = cam

    sun_data = bpy.data.lights.new("Sun", type="SUN")
    sun_data.energy = 3.2
    sun = bpy.data.objects.new("Sun", sun_data)
    scene.collection.objects.link(sun)

    def aim_at(obj: bpy.types.Object, pos: tuple[float, float, float]) -> None:
        obj.location = pos
        direction = (-pos[0], -pos[1], -pos[2])
        # Simple track-to constraint
        for c in list(obj.constraints):
            obj.constraints.remove(c)
        c = obj.constraints.new(type="TRACK_TO")
        c.target = sphere
        c.track_axis = "TRACK_NEGATIVE_Z"
        c.up_axis = "UP_Y"

    # 1. Equator view aimed directly at the 0°/360° prime meridian seam.
    # Blender's UV sphere places u=0/1 along the -Y axis (or +X depending on build),
    # so we inspect from the exact UV seam direction detected from the sphere vertices.
    seam_dir = find_uv_seam_direction(sphere)
    aim_at(cam, (seam_dir[0] * 3.1, seam_dir[1] * 3.1, 0.05))
    aim_at(sun, (seam_dir[0] * 4.0 + seam_dir[1] * 2.0, seam_dir[1] * 4.0 - seam_dir[0] * 2.0, 1.5))
    scene.render.filepath = str(preview_dir / f"preview_{stem}_equator_seam.png")
    bpy.ops.render.render(write_still=True)

    # 2. North Pole top-down view (+Z)
    cam.location = (0.0, -0.01, 3.1)
    for c in list(cam.constraints):
        cam.constraints.remove(c)
    c = cam.constraints.new(type="TRACK_TO")
    c.target = sphere
    c.track_axis = "TRACK_NEGATIVE_Z"
    c.up_axis = "UP_Y"
    aim_at(sun, (2.5, -2.5, 3.0))
    scene.render.filepath = str(preview_dir / f"preview_{stem}_pole.png")
    bpy.ops.render.render(write_still=True)

    # 3. Terminator / night-side view (illuminated from behind-right to show night lights & ocean glint)
    aim_at(cam, (seam_dir[0] * 3.1, seam_dir[1] * 3.1, 0.35))
    aim_at(sun, (-seam_dir[0] * 4.0 - seam_dir[1] * 1.5, -seam_dir[1] * 4.0 + seam_dir[0] * 1.5, 0.4))
    scene.render.filepath = str(preview_dir / f"preview_{stem}_night.png")
    bpy.ops.render.render(write_still=True)


def find_uv_seam_direction(sphere: bpy.types.Object) -> tuple[float, float]:
    """Find the equatorial XY unit vector where UV u == 0 / 1 meets on Blender's UV sphere."""
    mesh = sphere.data
    uv_layer = mesh.uv_layers.active.data
    best = (0.0, -1.0)
    best_dist = 999.0
    for poly in mesh.polygons:
        for li in poly.loop_indices:
            uv = uv_layer[li].uv
            v = mesh.vertices[mesh.loops[li].vertex_index].co
            if abs(v.z) < 0.15:
                d = min(abs(uv.x), abs(uv.x - 1.0))
                if d < best_dist:
                    best_dist = d
                    mag = math.hypot(v.x, v.y) or 1.0
                    best = (v.x / mag, v.y / mag)
    return best


def downscale_legacy_map(path: Path, width: int, height: int) -> None:
    """Resize a legacy 2:1 PNG to target resolution via Blender if larger."""
    if not path.is_file():
        return
    img = bpy.data.images.load(str(path), check_existing=False)
    cur_w, cur_h = img.size
    if cur_w == width and cur_h == height:
        bpy.data.images.remove(img)
        return
    img.colorspace_settings.name = "sRGB"
    img.scale(width, height)
    pixels = np.empty(width * height * 4, dtype=np.float32)
    img.pixels.foreach_get(pixels)
    bpy.data.images.remove(img)
    arr = np.ascontiguousarray(pixels.reshape((height, width, 4))[::-1, :, :3])
    write_png(path, arr)
    print(f"[legacy] resized {path.name}: {cur_w}x{cur_h} -> {width}x{height} ({path.stat().st_size // 1024} KB)")


def process_planet(
    stem: str,
    spec: dict[str, str],
    input_dir: Path,
    output_dir: Path,
    width: int,
    height: int,
    mode: str,
    box_blend: float,
    preview_dir: Path | None,
) -> None:
    raw_path = input_dir / f"{stem}.jpg"
    if not raw_path.is_file():
        raise FileNotFoundError(f"Missing raw planet map: {raw_path}")

    day = bake_sphere_map(raw_path, width, height, mode=mode, box_blend=box_blend)
    day_path = output_dir / spec["day"]
    write_png(day_path, day)

    seam_l1 = float(np.mean(np.abs(day[:, 0, :] - day[:, -1, :])) * 255.0)
    top_std = float(np.std(day[0, :, :]) * 255.0)
    bot_std = float(np.std(day[-1, :, :]) * 255.0)

    kind = spec["kind"]
    water_mask = detect_ocean_mask(day, kind)

    spec_path: Path | None = None
    if "specular" in spec:
        spec_path = output_dir / spec["specular"]
        write_png(spec_path, water_mask)

    emi_path: Path | None = None
    if "emissive" in spec:
        if kind == "homeworld_aegis":
            emi = generate_city_lights(day, water_mask, stem, density=1.15, palette="aegis")
        elif kind == "homeworld_vespera":
            emi = generate_city_lights(day, water_mask, stem, density=1.10, palette="vespera")
        elif kind == "homeworld_xylar":
            emi = generate_xylar_bioluminescence(day, stem)
        elif kind == "volcanic":
            emi = generate_volcanic_emissive(day)
        elif kind == "ice_crystal":
            emi = generate_ice_crystal_emissive(day)
        elif kind in ("oceanic", "rocky", "barren"):
            emi = generate_city_lights(day, water_mask, stem, density=0.45, palette="outpost")
        else:
            emi = np.zeros_like(day)
        emi_path = output_dir / spec["emissive"]
        write_png(emi_path, emi)

    sizes = [f"day={day_path.stat().st_size // 1024}KB"]
    if emi_path:
        sizes.append(f"emi={emi_path.stat().st_size // 1024}KB")
    if spec_path:
        sizes.append(f"spec={spec_path.stat().st_size // 1024}KB")

    print(
        f"[baked] {stem:32s} -> {spec['day']:32s} | "
        f"seam_L1={seam_l1:.2f} top_std={top_std:.2f} bot_std={bot_std:.2f} | "
        + ", ".join(sizes)
    )

    if preview_dir is not None:
        render_pilot_previews(stem, day_path, emi_path, spec_path, preview_dir)
        print(f"[preview] rendered 3D sphere previews for {stem} in {preview_dir}")


def rebuild_toxic_emissive(output_dir: Path, width: int, height: int) -> None:
    """Regenerate planet_toxic_colonized_emissive.png directly from planet_toxic.png."""
    toxic_day_path = output_dir / "planet_toxic.png"
    if not toxic_day_path.is_file():
        return
    downscale_legacy_map(toxic_day_path, width, height)
    toxic_day = load_blender_image_topdown(toxic_day_path)
    toxic_emi = generate_toxic_colonized_emissive(toxic_day, seed_name="planet_toxic")
    emi_path = output_dir / "planet_toxic_colonized_emissive.png"
    write_png(emi_path, toxic_emi)
    print(f"[legacy] rebuilt {emi_path.name} from {toxic_day_path.name} ({emi_path.stat().st_size // 1024} KB)")


def main() -> int:
    args = parse_args(sys.argv)
    input_dir = Path(args.input_dir)
    output_dir = Path(args.output_dir)
    preview_dir = Path(args.preview_dir) if args.preview_dir else None

    if args.only:
        requested = [s.strip() for s in args.only.split(",") if s.strip()]
        only_toxic_legacy = requested == ["planet_toxic_legacy"]
        if not only_toxic_legacy:
            unknown = [s for s in requested if s not in PLANET_SPECS and s != "planet_toxic_legacy"]
            if unknown:
                print(f"ERROR: unknown planet stem(s): {unknown}", file=sys.stderr)
                return 2
        stems = [s for s in requested if s in PLANET_SPECS]
        run_toxic_legacy = "planet_toxic_legacy" in requested
    else:
        stems = list(PLANET_SPECS.keys())
        run_toxic_legacy = False

    if stems and not input_dir.is_dir():
        print(f"ERROR: input-dir does not exist: {input_dir}", file=sys.stderr)
        return 2

    output_dir.mkdir(parents=True, exist_ok=True)
    for stem in stems:
        process_planet(
            stem=stem,
            spec=PLANET_SPECS[stem],
            input_dir=input_dir,
            output_dir=output_dir,
            width=args.width,
            height=args.height,
            mode=args.mode,
            box_blend=args.box_blend,
            preview_dir=preview_dir,
        )

    if run_toxic_legacy or (args.preserve_legacy_biomes and not args.only):
        for legacy_name in ("planet_gas_giant.png", "planet_toxic.png"):
            downscale_legacy_map(output_dir / legacy_name, args.width, args.height)
        rebuild_toxic_emissive(output_dir, args.width, args.height)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
