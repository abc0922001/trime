# custom-rime 專屬設定目錄

本目錄以純文字集中管理個人注音輸入法的所有 Rime 設定、方案、詞庫與主題。修改此目錄後 push 至 `custom/bopomofo` 分支，GitHub Actions（`.github/workflows/build-custom-apk.yml`）會自動使用與 APK 相同版本的 `librime` 重新編譯 `build/` 二進位產物、執行測試與 16KB Page Size 驗證，並發布新 Tag 的 Release APK（供 Obtainium 追蹤更新）。

## 檔案清單

| 檔案 | 用途 |
| :--- | :--- |
| `default.yaml` | Rime 全域預設設定，預設唯一啟用 `bopomofo_tw`。 |
| `bopomofo_tw.schema.yaml` | 台灣正體大千 41 鍵注音方案，同時支援帶調拼音與原生注音詞庫，預設開啟 `t2tw.json` 並支援工具列 `繁` / `簡` 切換。 |
| `bopomofo_tw.custom.yaml` | 個人客製補丁；已啟用 `translator/enable_correction: true` 與 `translator/spelling_hints: 0`，並預留鄰鍵誤觸與台灣模糊音註解範本。 |
| `bopomofo_tw.extended.dict.yaml` | 聚合詞庫入口，依序匯入 `bopomofo_tw.taiwan` 與 `bopomofo_tw.personal`，並啟用 `use_preset_vocabulary`（`essay.txt` 詞頻）。 |
| `bopomofo_tw.taiwan.dict.yaml` | 由 `uv run script/fetch-taiwan-dict.py` 從開源新酷音詞庫（`libchewing-data`）轉換的台灣教育部讀音與常用詞庫。 |
| `bopomofo_tw.personal.dict.yaml` | 個人專屬詞庫，可直接用原生注音符號新增詞彙（以 Tab 分隔詞條、注音與權重）。 |
| `punctuation.yaml` | 台灣繁體全形／半形標點符號設定。 |
| `key_bindings.yaml` | 標準 Rime 按鍵綁定設定。 |
| `symbols.yaml` | Rime `/X` 符號表設定。 |
| `xperia_bopomofo.trime.yaml` | 41 鍵大千深色主題（頂部 7 鍵工具列、10-10-10-10-7 佈局、26 鍵上下滑直出英文、英文首列上滑數字、`300dp` 高度、`#CDBB83` 點綴色與上注音下英數副標）。 |

## 日常維護指令

更新台灣開源詞庫（需要網路）：

```powershell
uv run script/fetch-taiwan-dict.py
```

新增個人詞彙時，直接編輯 `bopomofo_tw.personal.dict.yaml`：

```tsv
詞條名稱	ㄓㄨˋ ㄧㄣ ㄆㄧㄣ ㄒㄧㄝˇ	5000
```

一聲不需加聲調符號，輕聲 `˙` 放音節開頭或結尾皆可。
