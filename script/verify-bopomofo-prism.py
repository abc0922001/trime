#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 abc0922001
# SPDX-License-Identifier: GPL-3.0-or-later
#
# 驗證編譯後的 Rime bopomofo_tw.prism.bin（Rime::Prism/5.0, darts-clone）：
# 1. max_key_length 須為 4（防止帶調音節誤附加一聲空白變成 5 碼）。
# 2. 詞庫中所有原生注音音節皆存在對應的精確大千按鍵碼。
# 3. 所有二、三、四、輕聲音節皆不存在誤帶尾端空白的鍵位（<key> ）。
# 4. 驗證所有額外指定的 --expect / --forbid 鍵位。

from __future__ import annotations

import argparse
import re
import struct
import sys
from pathlib import Path

BOPOMOFO_SRC = "ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙㄧㄨㄩㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦˉˊˇˋ˙"
DACHEN_KEYS = "1qaz2wsxedcrfv5tgbyhnujm8ik,9ol.0p;/- 6347"
TO_DACHEN = str.maketrans(BOPOMOFO_SRC, DACHEN_KEYS)
SYLLABLE_RE = re.compile(r"^˙?[ㄅ-ㄩ]+[ˉˊˇˋ˙]?$")


class PrismTrie:
    """Rime::Prism/5.0（darts-clone double-array trie）唯讀查詢器。"""

    def __init__(self, path: Path) -> None:
        self.data = path.read_bytes()
        if len(self.data) < 320:
            raise ValueError(f"prism 檔案過小，無法解析標頭：{path} ({len(self.data)} bytes)")

        fmt, _dict_ck, _schema_ck, num_syll, num_spell, da_size, da_rel, sm_rel = (
            struct.unpack_from("<32s5Iii", self.data, 0)
        )
        fmt_str = fmt.split(b"\0", 1)[0].decode("ascii", "replace")
        if fmt_str != "Rime::Prism/5.0":
            raise ValueError(f"不支援的 prism 格式：{fmt_str!r}（預期 'Rime::Prism/5.0'）")

        self.num_syllables = num_syll
        self.num_spellings = num_spell
        self.da_size = da_size
        self.da_off = 52 + da_rel
        sm_off = 56 + sm_rel
        if sm_off - self.da_off != da_size * 4:
            raise ValueError(
                f"double-array 區段配置異常：offset delta={sm_off - self.da_off}, da_size={da_size}"
            )
        if self.da_off < 0 or self.da_off + da_size * 4 > len(self.data):
            raise ValueError("double-array 區段超出檔案邊界")

        self.max_key_length = struct.unpack_from("<I", self.data, 316)[0]

    def has_key(self, key: str) -> bool:
        return self.exact_match(key) != -1

    def exact_match(self, key: str) -> int:
        node_pos = 0
        for ch in key.encode("ascii"):
            u = struct.unpack_from("<I", self.data, self.da_off + node_pos * 4)[0]
            offset = (u >> 10) << ((u & (1 << 9)) >> 6)
            node_pos ^= offset ^ ch
            if node_pos >= self.da_size:
                return -1
            u2 = struct.unpack_from("<I", self.data, self.da_off + node_pos * 4)[0]
            if (u2 & 0xFF) != ch:
                return -1

        u = struct.unpack_from("<I", self.data, self.da_off + node_pos * 4)[0]
        if not (u & (1 << 8)):
            return -1
        offset = (u >> 10) << ((u & (1 << 9)) >> 6)
        leaf_pos = node_pos ^ offset
        if leaf_pos >= self.da_size:
            return -1
        leaf = struct.unpack_from("<I", self.data, self.da_off + leaf_pos * 4)[0]
        return (leaf & 0x7FFFFFFF) if (leaf & (1 << 31)) else -1


def load_syllables(dict_paths: list[Path]) -> list[str]:
    syllables: set[str] = set()
    for path in dict_paths:
        in_body = False
        for line in path.read_text(encoding="utf-8").splitlines():
            if line == "...":
                in_body = True
                continue
            if not in_body or not line or line.startswith("#"):
                continue
            parts = line.split("\t")
            if len(parts) < 2:
                continue
            for tok in parts[1].split():
                syllables.add(tok)
    return sorted(syllables)


def syllable_to_dachen_key(syllable: str) -> tuple[str, bool]:
    if not SYLLABLE_RE.fullmatch(syllable):
        raise ValueError(f"無法辨識的注音音節格式：{syllable!r}")
    if syllable.startswith("˙") and syllable[-1] in "ˉˊˇˋ˙":
        raise ValueError(f"音節同時含前置輕聲與尾端聲調：{syllable!r}")

    if syllable.startswith("˙"):
        normalized = syllable[1:] + "˙"
        is_first_tone = False
    elif syllable[-1] in "ˊˇˋ˙":
        normalized = syllable
        is_first_tone = False
    elif syllable[-1] == "ˉ":
        normalized = syllable
        is_first_tone = True
    else:
        normalized = syllable + "ˉ"
        is_first_tone = True

    return normalized.translate(TO_DACHEN), is_first_tone


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="驗證 bopomofo_tw.prism.bin 聲調鍵位與完整性")
    parser.add_argument(
        "--prism",
        type=Path,
        default=Path("custom-rime/build/bopomofo_tw.prism.bin"),
        help="編譯後的 prism.bin 路徑",
    )
    parser.add_argument(
        "--dict",
        dest="dicts",
        action="append",
        type=Path,
        help="要檢查的注音詞庫 .dict.yaml（可重複指定）",
    )
    parser.add_argument(
        "--expect",
        action="append",
        default=[],
        help="額外要求存在的精確鍵位（可重複指定）",
    )
    parser.add_argument(
        "--forbid",
        action="append",
        default=[],
        help="額外禁止存在的精確鍵位（可重複指定）",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    dict_paths = args.dicts or [
        Path("custom-rime/bopomofo_tw.taiwan.dict.yaml"),
        Path("custom-rime/bopomofo_tw.personal.dict.yaml"),
    ]

    prism = PrismTrie(args.prism)
    errors: list[str] = []

    if prism.max_key_length != 4:
        errors.append(f"max_key_length={prism.max_key_length}（預期 4）")

    syllables = load_syllables(dict_paths)
    if not syllables:
        errors.append(f"未從詞庫讀到任何音節：{', '.join(str(p) for p in dict_paths)}")

    missing_keys: list[tuple[str, str]] = []
    spurious_keys: list[tuple[str, str]] = []
    non_first_count = 0

    for syll in syllables:
        key, is_first_tone = syllable_to_dachen_key(syll)
        if not prism.has_key(key):
            missing_keys.append((syll, key))
        if not is_first_tone:
            non_first_count += 1
            bad_key = key + " "
            if prism.has_key(bad_key):
                spurious_keys.append((syll, bad_key))

    if missing_keys:
        sample = ", ".join(f"{s}->{k!r}" for s, k in missing_keys[:8])
        errors.append(f"缺少 {len(missing_keys)} 個預期音節鍵位（範例：{sample}）")
    if spurious_keys:
        sample = ", ".join(f"{s}->{k!r}" for s, k in spurious_keys[:8])
        errors.append(f"發現 {len(spurious_keys)} 個非一聲誤帶尾端空白鍵位（範例：{sample}）")

    for key in args.expect:
        if not prism.has_key(key):
            errors.append(f"缺少 --expect 指定鍵位：{key!r}")
    for key in args.forbid:
        if prism.has_key(key):
            errors.append(f"存在 --forbid 禁止鍵位：{key!r}")

    if errors:
        print(f"[ERROR] prism 驗證失敗：{args.prism}", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(
        f"[INFO] prism 驗證通過：{args.prism} "
        f"(num_syll={prism.num_syllables}, num_spell={prism.num_spellings}, "
        f"max_key_length={prism.max_key_length}, checked_syll={len(syllables)}, "
        f"non_first_tone={non_first_count})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
