#!/usr/bin/env python3
"""Build the optional extended search dictionary from danbooru-zh-dict.

The base dictionary (search_aliases.json) stays untouched and has priority.
This script selects a bounded set of high-usage Danbooru tags by category and
drops any new entry whose display/title/alias keys collide with the base or an
earlier selected entry. The generated asset is bundled separately so its
attribution and license notes stay explicit.

Usage:
  python scripts/build_search_extra.py \
      --danbooru-csv /path/to/danbooru_zh_dict.csv \
      --base app/src/main/assets/search_aliases.json \
      --out app/src/main/assets/search_extra.json
"""
from __future__ import annotations

import argparse
import csv
import json
import unicodedata
from collections import defaultdict
from datetime import date
from pathlib import Path

# Keep this intentionally smaller than the full 125k-row source. Selection is
# by Danbooru usage count, then ambiguous/colliding aliases are removed.
CATEGORY_LIMITS = {
    "通用": 1500,
    "角色": 700,
    "作品": 300,
    "画师": 250,
}

# Generic composition/meta/format tags are not useful as cross-source search
# keywords and would flood the type-ahead list.
GENERAL_STOP = {
    "1girl", "1boy", "2girls", "2boys", "multiple_girls", "multiple_boys",
    "solo", "solo_focus", "male_focus", "looking_at_viewer", "smile",
    "open_mouth", "simple_background", "white_background",
    "transparent_background", "standing", "sitting", "lying", "full_body",
    "upper_body", "cowboy_shot", "monochrome", "greyscale", "artist_name",
    "signature", "twitter_username", "english_text", "speech_bubble",
    "comic", "censored", "alternate_costume", "official_alternate_costume",
    "highres", "absurdres", "lowres", "commentary", "commentary_request",
    "bad_id", "bad_pixiv_id", "bad_twitter", "bad_deviantart",
    "bad_artstation", "bad_instagram", "bad_tumblr", "watermark", "logo",
    "text", "border", "resolution", "variations", "official_art", "scan",
    "translated", "translation_request",
}

KIND_BY_CATEGORY = {
    "通用": "tag",
    "角色": "character",
    "作品": "manga",
    "画师": "author",
}

# Danbooru alias lists contain meme/adult joke tags. They are kept as searchable
# aliases, but ordinary names are listed first when choosing the primary Pixiv
# query for characters and works.
ADULT_OR_MEME_ALIAS_HINTS = (
    "おっぱ", "ぱい", "パイ", "ちん", "まん", "えっち", "エッチ", "セックス",
    "全裸", "裸", "巨乳", "爆乳", "痴女", "淫", "肉便器", "調教", "奴隷",
    "孕", "妊娠", "腐", "夢", "ホモ", "深夜の真剣", "真剣お絵", "ネタ", "陣営",
)

ZH_LIMIT = 4
JA_LIMIT = 4
EN_LIMIT = 4
SYNONYM_LIMIT = 8


def norm(value: str | None) -> str:
    return "".join(
        ch for ch in unicodedata.normalize("NFKC", value or "").lower()
        if ch.isalnum()
    )


def split_aliases(value: str | None) -> list[str]:
    return [part.strip() for part in (value or "").split("|") if part.strip()]


def uniq(values) -> list[str]:
    result: list[str] = []
    seen: set[str] = set()
    for value in values:
        clean = (value or "").strip()
        key = norm(clean)
        if not key or key in seen:
            continue
        seen.add(key)
        result.append(clean)
    return result


def has_kana(value: str) -> bool:
    return any(0x3040 <= ord(ch) <= 0x30FF for ch in value)


def has_han(value: str) -> bool:
    return any(0x3400 <= ord(ch) <= 0x9FFF or 0xF900 <= ord(ch) <= 0xFAFF for ch in value)


def japanese_ordered(values: list[str], category: str) -> list[str]:
    """Prefer normal names; keep joke/adult aliases lower in the list."""
    def is_joke_alias(value: str) -> bool:
        return category in {"角色", "作品"} and any(
            part in value for part in ADULT_OR_MEME_ALIAS_HINTS
        )

    def bucket(value: str) -> int:
        if has_kana(value):
            return 0
        if has_han(value):
            return 1
        return 2

    return sorted(values, key=lambda value: (1 if is_joke_alias(value) else 0, bucket(value)))


def base_keys(base_path: Path) -> set[str]:
    data = json.loads(base_path.read_text(encoding="utf-8"))
    keys: set[str] = set()
    for entry in data.get("entries", []):
        values = [entry.get("display", "")]
        titles = entry.get("titles") or {}
        for values_list in titles.values():
            values.extend(values_list or [])
        values.extend(entry.get("synonyms") or [])
        for value in values:
            key = norm(value)
            if key:
                keys.add(key)
    return keys


def select_rows(csv_path: Path):
    with csv_path.open(encoding="utf-8-sig", newline="") as handle:
        rows = list(csv.reader(handle))[1:]
    by_category: dict[str, list[list[str]]] = defaultdict(list)
    for row in rows:
        if len(row) < 8:
            continue
        by_category[row[2]].append(row)
    for category in by_category:
        by_category[category].sort(key=lambda row: int(row[3] or 0), reverse=True)
    return by_category


def make_entry(category: str, row: list[str]) -> dict | None:
    tag, prompt, count, zh, zh_synonyms, en_aliases, other_aliases = (
        row[0], row[1], int(row[3] or 0), row[4], row[5], row[6], row[7]
    )
    if category == "通用" and tag in GENERAL_STOP:
        return None
    if category == "作品" and tag in {"original", "original_character"}:
        return None
    if category in {"通用", "角色", "作品"} and not zh.strip():
        return None

    zh_values = uniq([zh] + split_aliases(zh_synonyms))
    raw_other = split_aliases(other_aliases)
    ja_values = uniq(japanese_ordered([
        value for value in raw_other
        if has_kana(value) or has_han(value)
    ], category))
    prompt_clean = (prompt or "").replace("\\", "")
    en_values = uniq([
        tag.replace("_", " "),
        prompt_clean,
    ] + split_aliases(en_aliases))
    if not zh_values and not en_values:
        return None

    # Display: Chinese labels for searchable Chinese concepts; artists have no
    # translation in the source and keep their original name.
    display = zh.strip() if zh.strip() else (prompt_clean.strip() or tag.replace("_", " "))
    if not display:
        return None

    zh_queries = zh_values[:ZH_LIMIT]
    ja_queries = ja_values[:JA_LIMIT]
    en_queries = en_values[:EN_LIMIT]
    bika_queries = (zh_queries or en_queries or [display])[:4]
    ordinary_ja = [
        value for value in ja_values
        if not (
            category in {"角色", "作品"}
            and any(part in value for part in ADULT_OR_MEME_ALIAS_HINTS)
        )
    ]
    pixiv_queries = (ordinary_ja or en_queries or ja_queries or zh_queries or [display])[:4]

    titles = {
        "zh": zh_values[:4],
        "ja": ja_values[:4],
        "en": en_values[:4],
        "romaji": [],
    }
    synonyms = uniq(zh_values[4:] + ja_values[4:] + en_values[4:])[:SYNONYM_LIMIT]

    return {
        "id": f"danbooru:{tag}",
        "display": display,
        "type": KIND_BY_CATEGORY[category],
        "titles": titles,
        "synonyms": synonyms,
        "queries": {
            "bika": bika_queries,
            "jm": bika_queries,
            "pixiv": pixiv_queries,
        },
        "_category": category,
        "_count": count,
    }


def entry_keys(entry: dict) -> set[str]:
    values = [entry["display"]]
    for v in entry.get("titles", {}).values():
        values.extend(v or [])
    values.extend(entry.get("synonyms") or [])
    for v in entry.get("queries", {}).values():
        values.extend(v or [])
    return {norm(v) for v in values if norm(v)}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--danbooru-csv", required=True)
    parser.add_argument("--base", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    base_path = Path(args.base)
    existing = base_keys(base_path)
    by_category = select_rows(Path(args.danbooru_csv))
    seen = set(existing)
    entries: list[dict] = []
    for category, limit in CATEGORY_LIMITS.items():
        selected = 0
        for row in by_category.get(category, []):
            entry = make_entry(category, row)
            if entry is None:
                continue
            keys = entry_keys(entry)
            if not keys or keys & seen:
                continue
            seen |= keys
            entries.append(entry)
            selected += 1
            if selected >= limit:
                break

    output = {
        "schemaVersion": 1,
        "generatedAt": date.today().isoformat(),
        "entryCount": len(entries),
        "sources": [{
            "name": "danbooru-zh-dict",
            "url": "https://github.com/wangjue520/danbooru-zh-dict",
            "note": "Chinese translations and aliases of Danbooru tags. Repository declares MIT; upstream Danbooru data licenses should be reviewed before distribution.",
        }],
        "selection": "Top Danbooru-usage entries per category, excluding meta/format tags and any alias colliding with the base dictionary.",
        "entries": [
            {k: v for k, v in entry.items() if not k.startswith("_")}
            for entry in entries
        ],
    }
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(
        json.dumps(output, ensure_ascii=False, separators=(",", ":")),
        encoding="utf-8",
    )
    types = defaultdict(int)
    for entry in entries:
        types[entry["type"]] += 1
    print(f"wrote {out}: {len(entries)} entries, {out.stat().st_size} bytes, types={dict(types)}")


if __name__ == "__main__":
    main()
