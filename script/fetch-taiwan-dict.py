# SPDX-FileCopyrightText: 2026 abc0922001
# SPDX-License-Identifier: LGPL-2.1-or-later
#
# 從開源新酷音詞庫（libchewing-data）擷取台灣教育部標準讀音與常用詞彙，
# 轉換為 Rime .dict.yaml 格式，寫入 custom-rime/bopomofo_tw.taiwan.dict.yaml。
#
# 執行方式：
#   uv run script/fetch-taiwan-dict.py

from __future__ import annotations

import csv
import io
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
OUTPUT_PATH = REPO_ROOT / "custom-rime" / "bopomofo_tw.taiwan.dict.yaml"

TSI_URLS = (
    "https://codeberg.org/chewing/libchewing-data/raw/branch/main/dict/chewing/tsi.csv",
    "https://raw.githubusercontent.com/chewing/libchewing/master/data/tsi.src",
)
WORD_URLS = (
    "https://codeberg.org/chewing/libchewing-data/raw/branch/main/dict/chewing/word.csv",
    "https://raw.githubusercontent.com/chewing/libchewing/master/data/word.src",
)

ZHUYIN_SYLLABLE_RE = re.compile(r"^[ㄅ-ㄩ]+[ˊˇˋ˙]?$")
CJK_CHAR_RE = re.compile(r"^[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff\U00020000-\U0002ebef]+$")


def fetch_text(urls: tuple[str, ...]) -> tuple[str, str]:
    last_error: Exception | None = None
    for url in urls:
        req = urllib.request.Request(
            url,
            headers={"User-Agent": "trime-custom-bopomofo-dict-fetcher/1.0"},
        )
        try:
            with urllib.request.urlopen(req, timeout=60) as resp:
                data = resp.read().decode("utf-8")
                return url, data
        except (urllib.error.URLError, TimeoutError, OSError) as exc:
            print(f"[WARN] 無法下載 {url}: {exc}", file=sys.stderr)
            last_error = exc
    raise RuntimeError(f"所有來源皆無法下載：{urls} ({last_error})")


def normalize_zhuyin_syllable(raw: str) -> str | None:
    s = raw.strip().replace("１", "").replace("ˉ", "")
    if not s:
        return None
    if s.startswith("˙") and len(s) > 1:
        s = s[1:] + "˙"
    if not ZHUYIN_SYLLABLE_RE.match(s):
        return None
    return s


def parse_chewing_file(text: str, is_csv: bool) -> list[tuple[str, str, int]]:
    entries: list[tuple[str, str, int]] = []
    if is_csv:
        reader = csv.reader(io.StringIO(text))
        for row in reader:
            if not row or row[0].lstrip().startswith("#"):
                continue
            if len(row) < 3:
                continue
            word = row[0].strip()
            freq_str = row[1].strip()
            reading_raw = row[2].strip()
            if not word or not CJK_CHAR_RE.match(word):
                continue
            try:
                weight = int(freq_str)
            except ValueError:
                continue
            if weight < 0:
                continue
            syllables = [normalize_zhuyin_syllable(tok) for tok in reading_raw.split()]
            if not syllables or any(tok is None for tok in syllables):
                continue
            if len(syllables) != len(word):
                continue
            entries.append((word, " ".join(tok for tok in syllables if tok), weight))
    else:
        for line in text.splitlines():
            stripped = line.strip()
            if not stripped or stripped.startswith("#"):
                continue
            parts = stripped.split()
            if len(parts) < 3:
                continue
            word = parts[0]
            if not CJK_CHAR_RE.match(word):
                continue
            try:
                weight = int(parts[1])
            except ValueError:
                continue
            if weight < 0:
                continue
            syllables = [normalize_zhuyin_syllable(tok) for tok in parts[2:]]
            if not syllables or any(tok is None for tok in syllables):
                continue
            if len(syllables) != len(word):
                continue
            entries.append((word, " ".join(tok for tok in syllables if tok), weight))
    return entries


def main() -> int:
    tsi_url, tsi_text = fetch_text(TSI_URLS)
    word_url, word_text = fetch_text(WORD_URLS)

    print(f"[INFO] 詞彙來源：{tsi_url}")
    print(f"[INFO] 單字來源：{word_url}")

    tsi_entries = parse_chewing_file(tsi_text, is_csv=tsi_url.endswith(".csv"))
    word_entries = parse_chewing_file(word_text, is_csv=word_url.endswith(".csv"))

    # 合併去重：保留同一（詞彙、注音）的最大權重
    merged: dict[tuple[str, str], int] = {}
    for word, code, weight in (*word_entries, *tsi_entries):
        key = (word, code)
        prev = merged.get(key)
        if prev is None or weight > prev:
            merged[key] = weight

    # 確保常見台灣讀音詞條具備明確條目與足夠權重
    tw_overrides = (
        ("垃圾", "ㄌㄜˋ ㄙㄜˋ", 20000),
        ("垃圾桶", "ㄌㄜˋ ㄙㄜˋ ㄊㄨㄥˇ", 5000),
        ("垃圾車", "ㄌㄜˋ ㄙㄜˋ ㄔㄜ", 5000),
        ("液體", "ㄧㄝˋ ㄊㄧˇ", 5000),
        ("網路", "ㄨㄤˇ ㄌㄨˋ", 15000),
        ("資訊", "ㄗ ㄒㄩㄣˋ", 15000),
        ("軟體", "ㄖㄨㄢˇ ㄊㄧˇ", 15000),
        ("硬體", "ㄧㄥˋ ㄊㄧˇ", 12000),
        ("伺服器", "ㄙˋ ㄈㄨˊ ㄑㄧˋ", 10000),
        ("最佳化", "ㄗㄨㄟˋ ㄐㄧㄚ ㄏㄨㄚˋ", 8000),
    )
    for word, code, min_weight in tw_overrides:
        key = (word, code)
        merged[key] = max(merged.get(key, 0), min_weight)

    sorted_entries = sorted(merged.items(), key=lambda item: (-item[1], item[0][0], item[0][1]))

    OUTPUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    header = "\n".join(
        [
            "# SPDX-FileCopyrightText: Chewing Project contributors",
            "# SPDX-License-Identifier: LGPL-2.1-or-later",
            "#",
            f"# 來源：{tsi_url}",
            f"# 單字：{word_url}",
            "# 由 script/fetch-taiwan-dict.py 自動產生，請勿手動編輯；",
            "# 個人自訂詞彙請寫入 custom-rime/bopomofo_tw.personal.dict.yaml。",
            "",
            "---",
            "name: bopomofo_tw.taiwan",
            'version: "2026.12"',
            "sort: by_weight",
            "...",
            "",
        ]
    )

    body = "\n".join(f"{word}\t{code}\t{weight}" for (word, code), weight in sorted_entries) + "\n"
    OUTPUT_PATH.write_bytes((header + body).encode("utf-8"))

    print(f"[INFO] 已寫入 {len(sorted_entries)} 筆台灣正體詞條至 {OUTPUT_PATH}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
