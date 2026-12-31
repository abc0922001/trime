#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 abc0922001
# SPDX-License-Identifier: GPL-3.0-or-later
#
# 使用與 Android APK 完全相同來源的 librime submodule 編譯主機端 rime_deployer，
# 並將 custom-rime/ 預編譯為 build/ 產物（*.prism.bin、*.table.bin、*.yaml）。

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

HOST_BUILD_DIR="build/host-rime"
DEPLOYER_BIN="$HOST_BUILD_DIR/rime_deployer"
WORK_DIR="build/rime-prebuild"
USER_DIR="$WORK_DIR/user"
SHARED_DIR="$WORK_DIR/shared"
OUT_DIR="custom-rime/build"
LOG_FILE="$WORK_DIR/deployer.log"

if [[ ! -x "$DEPLOYER_BIN" ]]; then
  echo "[INFO] 編譯同源主機端 rime_deployer ..."
  (
    cd app
    cmake -S src/main/jni -B "../$HOST_BUILD_DIR" -G Ninja -DCMAKE_BUILD_TYPE=Release
  )
  cmake --build "$HOST_BUILD_DIR" --target rime_deployer --parallel
fi

echo "[INFO] 準備預編譯暫存目錄 ..."
rm -rf "$WORK_DIR" "$OUT_DIR"
mkdir -p "$USER_DIR" "$SHARED_DIR" "$OUT_DIR"

# 複製 custom-rime 純文字設定與詞庫
find custom-rime -maxdepth 1 -type f \( -name '*.yaml' -o -name '*.txt' \) -exec cp -f {} "$SHARED_DIR/" \;

# 複製上游 essay 預設詞頻
for src in \
  app/data/rime/essay/essay.txt; do
  if [[ -f "$src" ]]; then
    cp -f "$src" "$SHARED_DIR/"
  else
    echo "[ERROR] 缺少上游詞庫檔案：$src" >&2
    exit 1
  fi
done

# 寫入預設方案補丁，確保 rime_deployer 編譯 bopomofo_tw
cat << 'EOF' > "$USER_DIR/default.custom.yaml"
patch:
  schema_list:
    - schema: bopomofo_tw
EOF

# 僅保留純文字預編譯，避免寫入 build/ 以外的 userdb
echo "[INFO] 執行 rime_deployer --build ..."
set +e
"$DEPLOYER_BIN" --build "$USER_DIR" "$SHARED_DIR" "$OUT_DIR" 2>&1 | tee "$LOG_FILE"
DEPLOY_RC=${PIPESTATUS[0]}
set -e

if [[ "$DEPLOY_RC" -ne 0 ]]; then
  echo "[ERROR] rime_deployer 執行失敗（exit code $DEPLOY_RC）" >&2
  exit "$DEPLOY_RC"
fi

if grep -Eq '^E[0-9]+' "$LOG_FILE"; then
  echo "[ERROR] rime_deployer 輸出包含錯誤訊息：" >&2
  grep -E '^E[0-9]+' "$LOG_FILE" >&2
  exit 1
fi

# 驗證必要預編譯產物皆存在且非空
REQUIRED_FILES=(
  "default.yaml"
  "bopomofo_tw.schema.yaml"
  "bopomofo_tw.prism.bin"
  "bopomofo_tw.extended.table.bin"
  "bopomofo_tw.extended.reverse.bin"
)

for name in "${REQUIRED_FILES[@]}"; do
  if [[ ! -s "$OUT_DIR/$name" ]]; then
    echo "[ERROR] 缺少或空的預編譯產物：$OUT_DIR/$name" >&2
    exit 1
  fi
done

echo "[INFO] 驗證 $OUT_DIR/bopomofo_tw.prism.bin 聲調鍵位 ..."
python3 script/verify-bopomofo-prism.py --prism "$OUT_DIR/bopomofo_tw.prism.bin"

echo "[INFO] 預編譯完成，產物清單："
ls -lh "$OUT_DIR"
