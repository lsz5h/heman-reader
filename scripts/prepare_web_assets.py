#!/usr/bin/env python3
"""Copy local, legally obtained web bundles into the Android assets tree.

The bundles are intentionally NOT included in this repository. This script
only copies files from paths supplied by the developer; it never downloads
third-party material.

Usage (from a Git checkout):
    python scripts/prepare_web_assets.py \
        --jm-source /path/to/prepared/jm-public \
        --pixiv-source /path/to/pixiv-viewer/assets/public

JM requirements:
  * a prepared JMComic3 web bundle (index.html + static/, at least the version
    compatible with the API used by UnifiedSearchClients.kt);
  * the upstream web app normally needs its own native-app guard bypassed for
    a plain WebView. This script injects the same small early-boot scripts we
    ship in our local development bundle:
        window.__IS_NATIVE_APP__ = true
      and an early localStorage cleanup for the old ads cache.
    The script does not audit or remove every possible ad/update behaviour from
    an arbitrary third-party bundle; you are responsible for the bundle you
    supply and the rights to use it.

Pixiv requirements:
  * Pixiv Viewer's web distribution directory (MIT-licensed upstream,
    https://github.com/asadahimeka/pixiv-viewer-app, pinned reference commit
    3ec50be7; full notice in third_party/PixivViewer-LICENSE.txt). Obtain/build
    it yourself and keep the upstream copyright/license notice when redistributing.
"""

from __future__ import annotations

import argparse
import hashlib
import shutil
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]
WEB_ROOT = REPO_ROOT / "app" / "src" / "main" / "assets" / "web"

JM_BOOTSTRAP = (
    "<script>window.__IS_NATIVE_APP__=true;</script>"
    "<script>(function(){try{"
    "var s={stype:{app_detail_between_author_and_related:[]}};"
    "localStorage.setItem(\"adsContent\",JSON.stringify(s));"
    "localStorage.setItem(\"adsList\",\"{}\");"
    "localStorage.removeItem(\"oldAdsCache\");"
    "}catch(e){}})();</script>"
)


def copy_bundle(source: Path, destination: Path, force: bool) -> None:
    source = source.resolve()
    if not source.is_dir():
        raise SystemExit(f"error: source directory does not exist: {source}")
    if not (source / "index.html").is_file():
        raise SystemExit(f"error: {source} is not a web bundle (missing index.html)")
    if destination.exists() and any(destination.iterdir()):
        if not force:
            raise SystemExit(
                f"error: {destination} already has files. Re-run with --force to replace it."
            )
        shutil.rmtree(destination)
    destination.parent.mkdir(parents=True, exist_ok=True)
    shutil.copytree(source, destination, dirs_exist_ok=True)
    print(f"copied {source} -> {destination}")


def configure_jm(index_path: Path) -> None:
    html = index_path.read_text(encoding="utf-8")
    if "__IS_NATIVE_APP__" in html:
        print("JM native flag already present")
        return
    head = "<head>"
    if head not in html.lower():
        raise SystemExit("error: JM index.html has no <head>; cannot inject native flag")
    # Preserve the original tag as written, inject directly after it.
    pos = html.lower().find(head) + len(head)
    html = html[:pos] + JM_BOOTSTRAP + html[pos:]
    index_path.write_text(html, encoding="utf-8")
    print("injected JM native-app guard / old ads-cache cleanup into index.html")


def describe_bundle(root: Path) -> None:
    files = [p for p in root.rglob("*") if p.is_file()]
    total = sum(p.stat().st_size for p in files)
    digest = hashlib.sha256()
    for p in sorted(files):
        digest.update(str(p.relative_to(root)).encode())
        digest.update(b"\0")
        digest.update(p.read_bytes())
    print(f"  {len(files)} files, {total / 1024 / 1024:.1f} MiB, bundle sha256={digest.hexdigest()}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--jm-source", type=Path, help="prepared JM web bundle directory (contains index.html)")
    parser.add_argument("--pixiv-source", type=Path, help="Pixiv Viewer web dist directory (contains index.html)")
    parser.add_argument("--force", action="store_true", help="replace an existing bundle in app/src/main/assets/web")
    args = parser.parse_args()
    if not args.jm_source and not args.pixiv_source:
        parser.print_help()
        return 2

    if args.jm_source:
        jm_dest = WEB_ROOT / "jm"
        copy_bundle(args.jm_source, jm_dest, args.force)
        configure_jm(jm_dest / "index.html")
        print("JM bundle ready:")
        describe_bundle(jm_dest)
    if args.pixiv_source:
        pixiv_dest = WEB_ROOT / "pixiv"
        copy_bundle(args.pixiv_source, pixiv_dest, args.force)
        print("Pixiv bundle ready:")
        describe_bundle(pixiv_dest)
    print("\nThese directories are git-ignored. Do not commit them unless you have redistribution rights.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
