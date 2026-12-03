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
import shutil
import subprocess
import sys
import zipfile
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


def build_manifest(assets_dir: Path, tag: str, version: int, revision: str, archive_name: str = "ota-pack.zip", archive_path: Path | None = None) -> tuple[dict, Path, list[Path]]:
    files = asset_paths(assets_dir)
    assets = []
    seen_paths: set[str] = set()
    for path in files:
        relative = path.relative_to(assets_dir).as_posix()
        if relative in seen_paths:
            raise ValueError(f"duplicate asset path: {relative}")
        seen_paths.add(relative)
        assets.append({
            "path": relative,
            "url": "",
            "size": path.stat().st_size,
            "sha256": sha256_file(path),
            "archive": f"https://github.com/Rilard-T/Void-Alliances/releases/download/{tag}/{archive_name}",
            "archivePath": relative,
        })

    if not assets:
        raise ValueError("no OTA assets found")

    if archive_path is None:
        archive_path = Path("ota") / archive_name
    archive_path = Path(archive_path)
    archive_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive_path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in files:
            relative = path.relative_to(assets_dir).as_posix()
            archive.write(path, relative)

    archive_url = f"https://github.com/Rilard-T/Void-Alliances/releases/download/{tag}/{archive_name}"
    manifest = {
        "version": version,
        "revision": revision,
        "archives": [
            {
                "url": archive_url,
                "sha256": sha256_file(archive_path),
                "size": archive_path.stat().st_size,
            }
        ],
        "assets": assets,
    }
    return manifest, archive_path, files


def optimize_png_assets(assets_dir: Path) -> None:
    """Losslessly optimize PNG textures when a suitable tool is available."""
    optimizer = shutil.which("oxipng") or shutil.which("optipng")
    if optimizer is None:
        print("warning: no PNG optimizer found (oxipng/optipng); skipping optimization")
        return
    pngs = [p for p in asset_paths(assets_dir) if p.suffix.lower() == ".png"]
    if not pngs:
        return
    if os.path.basename(optimizer) == "oxipng":
        command = [optimizer, "-o", "2", "--strip", "safe", "--quiet", *[str(p) for p in pngs]]
    else:
        command = [optimizer, "-o3", "-strip", "all", "-quiet", *[str(p) for p in pngs]]
    subprocess.run(command, check=False)
    print(f"optimized {len(pngs)} PNG textures with {os.path.basename(optimizer)}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--assets-dir", default="androidApp/src/main/assets")
    parser.add_argument("--output", default="ota/ota-manifest.json")
    parser.add_argument("--tag", default="latest")
    parser.add_argument("--version", type=int, default=1)
    parser.add_argument("--revision", default=None)
    parser.add_argument("--archive-name", default="ota-pack.zip")
    parser.add_argument("--archive-output", default=None)
    parser.add_argument("--optimize", action="store_true", default=False)
    parser.add_argument("--no-optimize", dest="optimize", action="store_false")
    args = parser.parse_args()

    assets_dir = Path(args.assets_dir)
    if not assets_dir.is_dir():
        print(f"assets directory not found: {assets_dir}", file=sys.stderr)
        return 2

    if args.optimize:
        optimize_png_assets(assets_dir)

    revision = args.revision
    if revision is None:
        # Keep the manifest reproducible for a given release date.
        revision = "2026-12-03"

    default_archive = Path(args.output).resolve().parent / args.archive_name
    manifest, archive_path, files = build_manifest(assets_dir, args.tag, args.version, revision, args.archive_name, default_archive)
    if args.archive_output:
        target = Path(args.archive_output)
        target.parent.mkdir(parents=True, exist_ok=True)
        archive_path.replace(target)
        archive_path = target

    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8") as stream:
        json.dump(manifest, stream, indent=2, ensure_ascii=False)
        stream.write("\n")

    print(f"generated {output} with {len(manifest['assets'])} assets and {archive_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
