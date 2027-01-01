#!/usr/bin/env python3
"""Build the offline search-alias dictionary for Sanyuanse.

Inputs (downloaded separately, not committed):
  --anilist   JSON array of popular anime/manga records with id/title/synonyms
              (from AniList public GraphQL, sorted by POPULARITY_DESC)
  --bangumi   bangumi-data dist/data.json (CC-BY-4.0) for zh-Hans/zh-Hant/en titles

The generated asset contains only titles/synonyms, canonical labels and
per-source query variants. No synopsis, images or account data.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import unicodedata
from collections import defaultdict
from datetime import date
from pathlib import Path

MANUAL = [
    {
        "id": "manual:genshin",
        "display": "原神",
        "type": "game",
        "titles": {"zh": ["原神"], "ja": ["原神"], "en": ["Genshin Impact"]},
        "synonyms": ["Genshin", "GenshinImpact"],
        "queries": {"bika": ["原神", "Genshin Impact"], "jm": ["原神", "Genshin Impact"], "pixiv": ["原神", "Genshin Impact"]},
    },
    {
        "id": "manual:miku",
        "display": "初音未来",
        "type": "character",
        "titles": {"zh": ["初音未来", "初音未來"], "ja": ["初音ミク"], "en": ["Hatsune Miku"]},
        "synonyms": ["Miku Hatsune"],
        "queries": {"bika": ["初音未来", "初音ミク"], "jm": ["初音未来", "初音ミク"], "pixiv": ["初音ミク", "初音未来", "Hatsune Miku"]},
    },
    {
        "id": "manual:blue-archive",
        "display": "蔚蓝档案",
        "type": "game",
        "titles": {"zh": ["蔚蓝档案", "蔚藍檔案"], "ja": ["ブルーアーカイブ"], "en": ["Blue Archive"]},
        "synonyms": ["ブルアカ", "碧藍檔案"],
        "queries": {"bika": ["蔚蓝档案", "Blue Archive"], "jm": ["蔚蓝档案", "Blue Archive"], "pixiv": ["ブルーアーカイブ", "ブルアカ", "Blue Archive", "蔚蓝档案"]},
    },
    {
        "id": "manual:fate-stay-night",
        "display": "Fate/stay night",
        "type": "game",
        "titles": {"zh": ["Fate/stay night"], "ja": ["Fate/stay night"], "en": ["Fate/stay night"]},
        "synonyms": ["Fate stay night", "FSN"],
        "queries": {"bika": ["Fate/stay night", "Fate"], "jm": ["Fate/stay night", "Fate"], "pixiv": ["Fate/stay night", "Fate"]},
    },
    {
        "id": "manual:honkai-star-rail",
        "display": "崩坏：星穹铁道",
        "type": "game",
        "titles": {"zh": ["崩坏：星穹铁道", "崩壞：星穹鐵道"], "ja": ["崩壊：スターレイル"], "en": ["Honkai: Star Rail"]},
        "synonyms": ["星铁", "星穹铁道", "Honkai Star Rail"],
        "queries": {"bika": ["崩坏：星穹铁道", "星穹铁道"], "jm": ["崩坏：星穹铁道", "星穹铁道"], "pixiv": ["崩壊：スターレイル", "崩壊スターレイル", "Honkai: Star Rail"]},
    },
    {
        "id": "manual:honkai-impact",
        "display": "崩坏3",
        "type": "game",
        "titles": {"zh": ["崩坏3", "崩壞3"], "ja": ["崩壊3rd"], "en": ["Honkai Impact 3rd"]},
        "synonyms": ["崩坏3rd", "Honkai Impact"],
        "queries": {"bika": ["崩坏3", "崩坏3rd"], "jm": ["崩坏3", "崩坏3rd"], "pixiv": ["崩壊3rd", "崩壊3", "Honkai Impact 3rd"]},
    },
    {
        "id": "manual:arknights",
        "display": "明日方舟",
        "type": "game",
        "titles": {"zh": ["明日方舟"], "ja": ["アークナイツ"], "en": ["Arknights"]},
        "synonyms": [],
        "queries": {"bika": ["明日方舟", "Arknights"], "jm": ["明日方舟", "Arknights"], "pixiv": ["アークナイツ", "明日方舟", "Arknights"]},
    },
    {
        "id": "manual:zzz",
        "display": "绝区零",
        "type": "game",
        "titles": {"zh": ["绝区零", "絕區零"], "ja": ["ゼンレスゾーンゼロ"], "en": ["Zenless Zone Zero"]},
        "synonyms": ["ZZZ"],
        "queries": {"bika": ["绝区零", "Zenless Zone Zero"], "jm": ["绝区零", "Zenless Zone Zero"], "pixiv": ["ゼンレスゾーンゼロ", "绝区零", "Zenless Zone Zero"]},
    },
    {
        "id": "manual:wuthering-waves",
        "display": "鸣潮",
        "type": "game",
        "titles": {"zh": ["鸣潮", "鳴潮"], "ja": ["鳴潮"], "en": ["Wuthering Waves"]},
        "synonyms": ["WutheringWaves"],
        "queries": {"bika": ["鸣潮", "Wuthering Waves"], "jm": ["鸣潮", "Wuthering Waves"], "pixiv": ["鳴潮", "Wuthering Waves", "鸣潮"]},
    },
    {
        "id": "manual:touhou",
        "display": "东方Project",
        "type": "game",
        "titles": {"zh": ["东方Project", "東方Project"], "ja": ["東方Project"], "en": ["Touhou Project"]},
        "synonyms": ["东方", "東方", "Touhou"],
        "queries": {"bika": ["东方Project", "东方"], "jm": ["东方Project", "东方"], "pixiv": ["東方Project", "東方", "Touhou Project"]},
    },
    {
        "id": "manual:frieren",
        "display": "葬送的芙莉莲",
        "type": "anime",
        "titles": {"zh": ["葬送的芙莉莲", "葬送的芙莉蓮"], "ja": ["葬送のフリーレン"], "en": ["Frieren", "Frieren: Beyond Journey's End"]},
        "synonyms": ["Frieren", "Frieren Beyond Journey's End", "葬送のフリーレン"],
        "queries": {"bika": ["葬送的芙莉莲", "葬送のフリーレン"], "jm": ["葬送的芙莉莲", "葬送のフリーレン"], "pixiv": ["葬送のフリーレン", "Frieren", "葬送的芙莉莲"]},
    },
    {
        "id": "manual:doujin",
        "display": "同人",
        "type": "tag",
        "titles": {"zh": ["同人"], "ja": ["同人"], "en": ["Doujin", "Doujinshi"]},
        "synonyms": ["同人誌"],
        "queries": {"bika": ["同人"], "jm": ["同人"], "pixiv": ["同人"]},
    },
]


def _manual_seed(slug, kind, display, zh, ja=(), en=(), romaji=(), synonyms=(), bika=None, jm=None, pixiv=None):
    """Small curated entry kept reproducible across full dictionary rebuilds."""
    def values(value):
        if value is None:
            return []
        if isinstance(value, str):
            return [value]
        return list(value)

    zh_values = values(zh)
    ja_values = values(ja)
    en_values = values(en)
    return {
        "id": f"manual:{slug}",
        "display": display,
        "type": kind,
        "titles": {
            "zh": zh_values,
            "ja": ja_values,
            "en": en_values,
            "romaji": values(romaji),
        },
        "synonyms": values(synonyms),
        "queries": {
            "bika": values(bika) or zh_values or [display],
            "jm": values(jm) or zh_values or [display],
            "pixiv": values(pixiv) or ja_values or en_values or zh_values or [display],
        },
    }


# Characters and authors: keep the native-language name on Pixiv and the
# Chinese name on Bika/JM. Queries cannot be perfect for every work, so the
# source's own search page remains editable after the handoff.
for slug, display, zh, ja, en in [
    ("character-frieren", "芙莉莲", ["芙莉莲", "芙莉蓮"], ["フリーレン"], []),
    ("character-fern", "菲伦", ["菲伦", "菲倫"], ["フェルン"], ["Fern"]),
    ("character-himmel", "辛美尔", ["辛美尔", "辛美爾"], ["ヒンメル"], ["Himmel"]),
    ("character-furina", "芙宁娜", ["芙宁娜", "芙寧娜"], ["フリーナ"], ["Furina"]),
    ("character-raiden-shogun", "雷电将军", ["雷电将军", "雷電將軍"], ["雷電将軍"], ["Raiden Shogun"]),
    ("character-nahida", "纳西妲", ["纳西妲", "納西妲"], ["ナヒーダ"], ["Nahida"]),
    ("character-hutao", "胡桃", ["胡桃"], ["胡桃"], ["Hu Tao"]),
    ("character-ganyu", "甘雨", ["甘雨"], ["甘雨"], ["Ganyu"]),
    ("character-zhongli", "钟离", ["钟离", "鍾離"], ["鍾離"], ["Zhongli"]),
    ("character-rem", "雷姆", ["雷姆"], ["レム"], ["Rem"]),
    ("character-emilia", "艾米莉亚", ["艾米莉亚", "艾米莉亞"], ["エミリア"], ["Emilia"]),
    ("character-asuna", "亚丝娜", ["亚丝娜", "亞絲娜"], ["アスナ"], ["Asuna"]),
    ("character-kirito", "桐人", ["桐人"], ["キリト"], ["Kirito"]),
    ("character-megumin", "惠惠", ["惠惠"], ["めぐみん"], ["Megumin"]),
    ("character-rei", "绫波丽", ["绫波丽", "綾波麗"], ["綾波レイ"], ["Rei Ayanami"]),
    ("character-asuka", "明日香", ["明日香"], ["アスカ"], ["Asuka"]),
    ("character-gojo", "五条悟", ["五条悟", "五條悟"], ["五条悟"], ["Satoru Gojo"]),
    ("character-itadori", "虎杖悠仁", ["虎杖悠仁"], ["虎杖悠仁"], ["Yuji Itadori"]),
    ("character-tanjiro", "灶门炭治郎", ["灶门炭治郎", "竈門炭治郎"], ["竈門炭治郎"], ["Tanjiro Kamado"]),
    ("character-nezuko", "灶门祢豆子", ["灶门祢豆子", "竈門禰豆子"], ["竈門禰豆子"], ["Nezuko Kamado"]),
    ("character-anya", "阿尼亚", ["阿尼亚", "阿妮亞"], ["アーニャ"], ["Anya Forger"]),
    ("character-makima", "玛奇玛", ["玛奇玛", "瑪奇瑪"], ["マキマ"], ["Makima"]),
    ("character-power", "帕瓦", ["帕瓦"], ["パワー"], ["Power"]),
]:
    MANUAL.append(_manual_seed(slug, "character", display, zh, ja, en))

for slug, display, zh, ja, en in [
    ("author-fujimoto", "藤本树", ["藤本树", "藤本樹"], ["藤本タツキ"], ["Tatsuki Fujimoto"]),
    ("author-isayama", "谏山创", ["谏山创", "諫山創"], ["諫山創"], ["Hajime Isayama"]),
    ("author-oda", "尾田荣一郎", ["尾田荣一郎", "尾田榮一郎"], ["尾田栄一郎"], ["Eiichiro Oda"]),
    ("author-kishimoto", "岸本齐史", ["岸本齐史", "岸本齊史"], ["岸本斉史"], ["Masashi Kishimoto"]),
    ("author-kubo", "久保带人", ["久保带人", "久保帶人"], ["久保帯人"], ["Tite Kubo"]),
    ("author-miyazaki", "宫崎骏", ["宫崎骏", "宮崎駿"], ["宮崎駿"], ["Hayao Miyazaki"]),
    ("author-shinkai", "新海诚", ["新海诚", "新海誠"], ["新海誠"], ["Makoto Shinkai"]),
]:
    MANUAL.append(_manual_seed(slug, "author", display, zh, ja, en))

# Attribute/tag seeds: Pixiv uses Japanese tags, Bika/JM use Chinese labels.
# These are deliberately small and editable; source-specific tag tables can
# grow here without touching the planner.
for slug, display, zh, ja in [
    ("tag-white-hair", "白发", ["白发", "白髮"], ["白髪"]),
    ("tag-silver-hair", "银发", ["银发", "銀髮"], ["銀髪"]),
    ("tag-twintails", "双马尾", ["双马尾", "雙馬尾"], ["ツインテール"]),
    ("tag-ponytail", "马尾", ["马尾", "馬尾"], ["ポニーテール"]),
    ("tag-maid", "女仆", ["女仆", "女僕"], ["メイド"]),
    ("tag-cat-ears", "猫耳", ["猫耳", "貓耳"], ["猫耳"]),
    ("tag-bunny-ears", "兔耳", ["兔耳"], ["うさぎ耳"]),
    ("tag-kemonomimi", "兽耳", ["兽耳", "獸耳"], ["ケモ耳"]),
    ("tag-glasses", "眼镜", ["眼镜", "眼鏡"], ["メガネ"]),
    ("tag-swimsuit", "泳装", ["泳装", "泳裝"], ["水着"]),
    ("tag-kimono", "和服", ["和服"], ["和服"]),
    ("tag-uniform", "制服", ["制服"], ["制服"]),
    ("tag-black-tights", "黑丝", ["黑丝", "黑絲"], ["黒タイツ"]),
    ("tag-white-tights", "白丝", ["白丝", "白絲"], ["白タイツ"]),
    ("tag-pure-love", "纯爱", ["纯爱", "純愛"], ["純愛"]),
    ("tag-yuri", "百合", ["百合"], ["百合"]),
    ("tag-bl", "耽美", ["耽美", "BL"], ["BL"]),
    ("tag-isekai", "异世界", ["异世界", "異世界"], ["異世界"]),
    ("tag-fantasy", "奇幻", ["奇幻"], ["ファンタジー"]),
    ("tag-adventure", "冒险", ["冒险", "冒險"], ["冒険"]),
    ("tag-slice-of-life", "日常", ["日常"], ["日常"]),
    ("tag-comedy", "搞笑", ["搞笑"], ["コメディ"]),
    ("tag-romance", "恋爱", ["恋爱", "戀愛"], ["恋愛"]),
    ("tag-school", "校园", ["校园", "校園"], ["学園"]),
    ("tag-action", "战斗", ["战斗", "戰鬥"], ["戦闘"]),
    ("tag-mecha", "机甲", ["机甲", "機甲"], ["メカ"]),
    ("tag-horror", "恐怖", ["恐怖"], ["ホラー"]),
    ("tag-mystery", "悬疑", ["悬疑", "懸疑"], ["ミステリー"]),
    ("tag-healing", "治愈", ["治愈", "治癒"], ["癒し"]),
    ("tag-full-color", "全彩", ["全彩"], ["フルカラー"]),
    ("tag-harem", "后宫", ["后宫", "後宮"], ["ハーレム"]),
    ("tag-gender-bender", "性转", ["性转", "性轉"], ["性転換"]),
    ("tag-large-breasts", "巨乳", ["巨乳"], ["巨乳"]),
    ("tag-flat-chest", "贫乳", ["贫乳", "貧乳"], ["貧乳"]),
    ("tag-tentacles", "触手", ["触手"], ["触手"]),
]:
    MANUAL.append(_manual_seed(slug, "tag", display, zh, ja))


SUGGESTED = ["原神", "初音未来", "蔚蓝档案", "Fate/stay night", "葬送的芙莉莲", "同人"]

KANA = re.compile(r"[\u3040-\u30ff]")
HAN = re.compile(r"[\u3400-\u9fff]")
HANGUL = re.compile(r"[\uac00-\ud7af]")


def nfkc(value: str) -> str:
    return unicodedata.normalize("NFKC", value or "").strip()


def fold(value: str) -> str:
    """Lookup key: compatibility-normalized, case-folded, letters/digits only."""
    value = unicodedata.normalize("NFKC", value or "").casefold()
    return "".join(ch for ch in value if ch.isalnum())


def clean(value) -> str | None:
    if not isinstance(value, str):
        return None
    value = re.sub(r"\s+", " ", unicodedata.normalize("NFKC", value)).strip()
    if not value or len(value) > 64:
        return None
    return value


def uniq(values):
    out, seen = [], set()
    for value in values:
        value = clean(value)
        if not value:
            continue
        key = fold(value)
        if not key or key in seen:
            continue
        seen.add(key)
        out.append(value)
    return out


def is_chinese_text(value: str) -> bool:
    return bool(HAN.search(value)) and not KANA.search(value) and not HANGUL.search(value)


def is_japanese_text(value: str) -> bool:
    return bool(KANA.search(value)) and not HANGUL.search(value)


class DSU:
    def __init__(self, n: int):
        self.parent = list(range(n))

    def find(self, x: int) -> int:
        while self.parent[x] != x:
            self.parent[x] = self.parent[self.parent[x]]
            x = self.parent[x]
        return x

    def union(self, a: int, b: int):
        ra, rb = self.find(a), self.find(b)
        if ra != rb:
            self.parent[rb] = ra


def build(anilist_path: str, bangumi_path: str) -> dict:
    anilist = json.loads(Path(anilist_path).read_text(encoding="utf-8-sig"))
    bangumi = json.loads(Path(bangumi_path).read_text(encoding="utf-8"))["items"]

    by_anilist_id = {}
    by_title_key = defaultdict(list)
    for b in bangumi:
        for site in b.get("sites", []):
            if site.get("site") == "aniList":
                by_anilist_id[str(site.get("id"))] = b
        titles = [b.get("title", "")]
        for values in b.get("titleTranslate", {}).values():
            titles.extend(values)
        for title in uniq(titles):
            key = fold(title)
            if key and b not in by_title_key[key]:
                by_title_key[key].append(b)

    records = []

    def add_record(*, source_id: str, source_type: str, display: str, zh, ja, en, romaji, synonyms, queries, rank: int, manual: bool = False):
        display = clean(display)
        if not display:
            return
        titles = {"zh": uniq(zh), "ja": uniq(ja), "en": uniq(en), "romaji": uniq(romaji)}
        all_keys = uniq([display] + titles["zh"] + titles["ja"] + titles["en"] + titles["romaji"])
        group_keys = {fold(v) for v in all_keys if fold(v)}
        records.append({
            "sourceId": source_id,
            "sourceType": source_type,
            "display": display,
            "titles": titles,
            "synonyms": uniq(synonyms),
            "queries": {k: uniq(v) for k, v in queries.items()},
            "rank": rank,
            "manual": manual,
            "groupKeys": group_keys,
        })

    # 1) Curated manual entries first; they win display choice and query order.
    for i, m in enumerate(MANUAL):
        t = m["titles"]
        add_record(source_id=m["id"], source_type=m["type"], display=m["display"],
                   zh=t.get("zh", []), ja=t.get("ja", []), en=t.get("en", []), romaji=[],
                   synonyms=m.get("synonyms", []), queries=m["queries"], rank=-10000 + i, manual=True)

    # 2) AniList popularity ranking: anime then manga, each list already popularity-sorted.
    for i, row in enumerate(anilist):
        native = clean(row.get("native"))
        romaji = clean(row.get("romaji"))
        english = clean(row.get("english"))
        synonyms = [clean(x) for x in (row.get("synonyms") or []) if clean(x)]
        kind = row.get("anilistType")
        source_id = f"anilist:{row.get('id')}"

        if kind == "ANIME":
            b = by_anilist_id.get(str(row.get("id")))
            zh = []
            ja = [native]
            en = [english]
            romaji_list = [romaji]
            if b:
                tt = b.get("titleTranslate", {})
                zh.extend(tt.get("zh-Hans", []))
                zh.extend(tt.get("zh-Hant", []))
                en.extend(tt.get("en", []))
                ja.append(b.get("title"))
            if not zh:
                zh.extend([s for s in synonyms if is_chinese_text(s)])
            if zh:
                display = zh[0]
                add_record(source_id=source_id, source_type="anime", display=display,
                           zh=zh, ja=ja, en=en, romaji=romaji_list, synonyms=synonyms,
                           queries={}, rank=i)
            continue

        # MANGA: popular manga often have an anime entry in bangumi-data with the
        # same native/romaji title; otherwise use a Chinese synonym from AniList.
        candidates = []
        for title in [native, romaji, english]:
            key = fold(title) if title else ""
            if key:
                for b in by_title_key.get(key, []):
                    if b not in candidates:
                        candidates.append(b)
        zh = []
        ja = [native]
        en = [english]
        romaji_list = [romaji]
        zh_hans = []
        zh_hant = []
        for b in candidates:
            tt = b.get("titleTranslate", {})
            zh_hans.extend(tt.get("zh-Hans", []))
            zh_hant.extend(tt.get("zh-Hant", []))
            en.extend(tt.get("en", []))
            ja.append(b.get("title"))
        zh_hans = uniq(zh_hans)
        zh_hant = uniq(zh_hant)
        syn_zh = uniq([s for s in synonyms if is_chinese_text(s)])
        if zh_hans:
            zh = zh_hans + zh_hant + syn_zh
        elif syn_zh:
            zh = syn_zh
        if not zh:
            # Still useful for search only if we have a Chinese label; skip otherwise.
            continue
        add_record(source_id=source_id, source_type="manga", display=zh[0],
                   zh=zh, ja=ja, en=en, romaji=romaji_list, synonyms=synonyms,
                   queries={}, rank=600 + i)

    # 3) Merge records that share a primary title (anime + manga adaptation, manual + generated).
    dsu = DSU(len(records))
    owner = {}
    for idx, rec in enumerate(records):
        for key in rec["groupKeys"]:
            if key in owner:
                dsu.union(owner[key], idx)
            else:
                owner[key] = idx
    groups = defaultdict(list)
    for idx, rec in enumerate(records):
        groups[dsu.find(idx)].append(rec)

    entries = []
    for group in groups.values():
        group.sort(key=lambda r: r["rank"])
        manual_records = [r for r in group if r["manual"]]
        primary = manual_records[0] if manual_records else min(group, key=lambda r: r["rank"])
        # display: manual > anime > manga (records are rank-sorted; manual first)
        display = primary["display"]
        zh, ja, en, romaji, synonyms = [], [], [], [], []
        for rec in sorted(group, key=lambda r: r["rank"]):
            zh.extend(rec["titles"]["zh"])
            ja.extend(rec["titles"]["ja"])
            en.extend(rec["titles"]["en"])
            romaji.extend(rec["titles"]["romaji"])
            synonyms.extend(rec["synonyms"])
        zh = uniq(zh)
        ja = uniq(ja)
        en = uniq(en)
        romaji = uniq(romaji)
        # Chinese labels first in display order.
        if display in zh:
            zh.remove(display)
        zh = [display] + zh
        # Japanese query hints: native/kana titles first, then kana synonyms.
        ja = uniq(ja + [s for s in synonyms if is_japanese_text(s)])
        # Aliases indexed for lookup/candidates.
        aliases = uniq(zh + ja + en + romaji + synonyms)
        if len(aliases) > 40:
            aliases = aliases[:40]
        synonyms = [s for s in synonyms if fold(s) not in {fold(x) for x in zh + ja + en + romaji}][:16]

        manual_queries = {"bika": [], "jm": [], "pixiv": []}
        for rec in manual_records:
            for source, values in rec["queries"].items():
                manual_queries.setdefault(source, []).extend(values)

        bika = uniq(manual_queries["bika"] + [display] + zh[1:3] + en[:1] + romaji[:1])[:4]
        jm = uniq(manual_queries["jm"] + [display] + zh[1:3] + en[:1] + romaji[:1])[:4]
        if manual_queries["pixiv"]:
            pixiv = uniq(manual_queries["pixiv"])
        else:
            pixiv = uniq(ja[:2] + [display] + en[:1] + romaji[:1])[:4]
        if not bika:
            bika = [display]
        if not jm:
            jm = [display]
        if not pixiv:
            pixiv = [display]

        best_rank = min(r["rank"] for r in group)
        type_name = primary["sourceType"]
        entry_id = primary["sourceId"]
        if len(group) > 1 and not manual_records:
            entry_id = f"anilist-group:{entry_id.split(':')[-1]}"
        entries.append({
            "id": entry_id,
            "display": display,
            "type": type_name,
            "titles": {"zh": zh[:8], "ja": ja[:6], "en": en[:4], "romaji": romaji[:4]},
            "synonyms": synonyms,
            "queries": {"bika": bika, "jm": jm, "pixiv": pixiv},
            "_rank": best_rank,
        })

    entries.sort(key=lambda e: e["_rank"])
    for e in entries:
        e.pop("_rank", None)

    # Ensure suggested labels exist and are unique.
    by_display = {fold(e["display"]): e["display"] for e in entries}
    suggested = [by_display.get(fold(x)) for x in SUGGESTED]
    missing = [x for x in suggested if not x]
    if missing:
        raise RuntimeError(f"suggested labels missing from dictionary: {missing}")

    return {
        "schemaVersion": 1,
        "generatedAt": date.today().isoformat(),
        "entryCount": len(entries),
        "sources": [
            {"name": "AniList", "url": "https://anilist.co", "note": "popular anime/manga titles and synonyms (public GraphQL metadata)"},
            {"name": "bangumi-data", "url": "https://github.com/bangumi-data/bangumi-data", "note": "Chinese/English title translations; CC-BY-4.0, version 0.3.242"},
            {"name": "Sanyuanse manual seeds", "note": "curated game/character/generic aliases, including the six suggested prompts"},
        ],
        "notes": "Titles and synonyms only. No synopsis, images, user data or machine translation. Queries: first item is primary; later items are fallbacks.",
        "suggested": suggested,
        "entries": entries,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--anilist", required=True)
    parser.add_argument("--bangumi", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    data = build(args.anilist, args.bangumi)
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"wrote {out} : {len(data['entries'])} entries, {out.stat().st_size} bytes")
    types = defaultdict(int)
    for entry in data["entries"]:
        types[entry["type"]] += 1
    print("types:", dict(types))
    print("suggested:", data["suggested"])
    print("first entries:", [(e["display"], e["queries"]["pixiv"][:2]) for e in data["entries"][:12]])


if __name__ == "__main__":
    main()
