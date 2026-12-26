#!/usr/bin/env python3
"""Fail if obviously private/build artifacts are tracked in this repository.

Run before publishing:
    python scripts/check_public_repo.py

Checks are intentionally conservative and only inspect files tracked by Git.
"""

from __future__ import annotations

import re
import subprocess
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
FORBIDDEN_NAMES = {
    "local.properties",
    "appkey.jks",
    ".env",
}
FORBIDDEN_SUFFIXES = (".jks", ".keystore", ".p12", ".pfx", ".apk", ".aab", ".ap_")
FORBIDDEN_PATH_PARTS = (
    "src/main/assets/web/jm/",
    "src/main/assets/web/pixiv/",
)
PERSONAL_PATH_PATTERNS = [
    re.compile(r"[A-Za-z]:\\Users\\[^\\\s]+\\"),
    re.compile(r"/home/[^/\s]+/"),
    re.compile(r"/Users/[^/\s]+/"),
]
MAX_TEXT_CHECK_BYTES = 512 * 1024
ALLOW_PERSONAL_PATHS_IN = {"scripts/check_public_repo.py"}


def main() -> int:
    result = subprocess.run(
        ["git", "-C", str(REPO), "ls-files", "-z"],
        check=True,
        stdout=subprocess.PIPE,
    )
    files = [p.decode("utf-8") for p in result.stdout.split(b"\0") if p]
    problems: list[str] = []
    for rel in files:
        path = REPO / rel
        lower = rel.lower()
        name = path.name.lower()
        if name in FORBIDDEN_NAMES or lower.endswith(FORBIDDEN_SUFFIXES):
            problems.append(f"forbidden private/build artifact: {rel}")
        if any(part.lower() in lower for part in FORBIDDEN_PATH_PARTS):
            problems.append(f"third-party web bundle should not be tracked: {rel}")
        if path.is_symlink():
            problems.append(f"symlink should be reviewed before publishing: {rel}")
        if not path.is_file() or path.stat().st_size > MAX_TEXT_CHECK_BYTES:
            continue
        data = path.read_bytes()
        if b"\0" in data[:4096]:
            continue
        try:
            text = data.decode("utf-8")
        except UnicodeDecodeError:
            continue
        if rel not in ALLOW_PERSONAL_PATHS_IN:
            for pattern in PERSONAL_PATH_PATTERNS:
                if pattern.search(text):
                    problems.append(f"local absolute user path in {rel}")
                    break
        # Common secret-ish assignments with literal values. The project's own
        # settings use variables/env, not literal passwords.
        if re.search(r"(?i)(storePassword|keyPassword)\s*=\s*[\"'][^\"']+[\"']", text):
            problems.append(f"literal signing password in {rel}")
        if re.search(r"(?i)(ghp_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16})", text):
            problems.append(f"possible access token in {rel}")

    if problems:
        print("Public repository checks failed:", file=sys.stderr)
        for p in problems:
            print("  -", p, file=sys.stderr)
        return 1
    print(f"OK: {len(files)} tracked files; no forbidden keys, APKs, generated web bundles or local paths found.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
