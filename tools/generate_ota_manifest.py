#!/usr/bin/env python3
"""Generate ota-manifest.json for Void Alliances: Starlight OTA assets.

The output is consumed by OtaManifestParser (core/ota/OtaManifest.kt).  Every
asset path is validated against the same relative-path rules, and every size
and SHA-256 is computed from the real file so the manifest cannot drift.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
from pathlib import Path

ALLOWED_PREFIXES = ("textures/", "bridges/", "content/")
ALLOWED_SUFFIXES = (".png", ".jpg", ".jpeg", ".webp", ".json")


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def asset_paths(assets_dir: Path) -> list[Path]:
    result: list[Path] = []
    for path in sorted(assets_dir.rglob("*")):
        if not path.is_file():
            continue
        relative = path.relative_to(assets_dir).as_posix()
        if not relative.startswith(ALLOWED_PREFIXES):
            continue
        if not relative.lower().endswith(ALLOWED_SUFFIXES):
            continue
        # Reject anything that could escape the cache directory.
        if ".." in relative.split("/") or relative.startswith("/"):
            raise ValueError(f"unsafe asset path: {relative}")
        result.append(path)
    return result


def build_manifest(assets_dir: Path, tag: str, version: int, revision: str) -> dict:
    assets = []
    seen_paths: set[str] = set()
    seen_names: set[str] = set()
    for path in asset_paths(assets_dir):
        relative = path.relative_to(assets_dir).as_posix()
        if relative in seen_paths:
            raise ValueError(f"duplicate asset path: {relative}")
        seen_paths.add(relative)

        asset_name = path.name
        if asset_name in seen_names:
            raise ValueError(f"duplicate release asset name: {asset_name}")
        seen_names.add(asset_name)

        url = f"https://github.com/Rilard-T/Void-Alliances/releases/download/{tag}/{asset_name}"
        assets.append({
            "path": relative,
            "url": url,
            "size": path.stat().st_size,
            "sha256": sha256_file(path),
        })

    if not assets:
        raise ValueError("no OTA assets found")

    return {
        "version": version,
        "revision": revision,
        "assets": assets,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--assets-dir", default="androidApp/src/main/assets")
    parser.add_argument("--output", default="ota/ota-manifest.json")
    parser.add_argument("--tag", default="latest")
    parser.add_argument("--version", type=int, default=1)
    parser.add_argument("--revision", default=None)
    args = parser.parse_args()

    assets_dir = Path(args.assets_dir)
    if not assets_dir.is_dir():
        print(f"assets directory not found: {assets_dir}", file=sys.stderr)
        return 2

    revision = args.revision
    if revision is None:
        # Keep the manifest reproducible for a given release date.
        revision = "2026-12-03"

    manifest = build_manifest(assets_dir, args.tag, args.version, revision)
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8") as stream:
        json.dump(manifest, stream, indent=2, ensure_ascii=False)
        stream.write("\n")

    print(f"generated {output} with {len(manifest['assets'])} assets")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
