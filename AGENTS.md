# AGENTS.md — 專案維護與 AI 交接手冊

本分支（`custom/bopomofo`）將 Trime 改造成「0 部署、安裝即打字」的客製化個人台灣正體大千注音輸入法，並透過 GitHub Actions 自動建置與發布純 `arm64-v8a` Release APK。

## 核心架構與決策

1. **單一設定來源（`custom-rime/`）**
   - 所有純文字 Rime 設定、注音方案、台灣／個人詞庫與客製主題皆集中於 `custom-rime/`。
   - Gradle 任務 `syncCustomRimeAssets` 會在 `generateDataChecksums` 之前自動將 `custom-rime/`、`app/data/rime/essay/` 與預編譯 `custom-rime/build/` 同步進 `app/src/main/assets/shared/`（皆列於 `.gitignore`）。
   - **禁止**在 `app/src/main/assets/` 建立 `rime/` 目錄；`DataManager` 的差異刪除邏輯採遞迴刪除，若追蹤 `assets/rime/` 可能會誤刪使用者資料。

2. **0 部署與 `*.userdb/` 升級保護**
   - `AppPrefs.Profile.dataStorageMode` 預設改為 `DataStorageMode.APP_STORAGE`，免除首次啟動外部 SAF 資料夾授權阻擋。
   - `UserDataManager.SCHEMA_LIST_CUSTOM_PATCH` 預設寫入 `bopomofo_tw`，並自動升級僅含舊版預設 `pinyin_simp` 模板的 `default.custom.yaml`。
   - `DataManager.sync()` 在 checksum 變更或 `rime/build/` 缺檔時，僅將 `shared/build/*` 逐檔覆寫複製至 `rime/build/`，讓 `librime` 啟動比對 CRC32 吻合後直接跳過編譯。
   - `DataManager.isProtectedUserPath()` 與 `removePath()` 硬性禁止刪除 `rime/` 本身以及 `build/` 以外的任何路徑（`*.userdb/`、`user.yaml`、`installation.yaml`、`sync/`）。

3. **主題 `configId` 與 YAML 規範（踩坑注意）**
   - `ThemeFilesManager.listThemes()` 使用 `File.nameWithoutExtension` 取得 `configId`，因此 `xperia_bopomofo.trime.yaml` 的 `configId` 是 **`xperia_bopomofo.trime`**（非 `xperia_bopomofo`）。
   - `ThemeDiagnostics.lint()` 會檢查 `Theme.TOP_LEVEL_KEYS` 與 `GeneralStyle.KNOWN_KEYS`：勿新增頂層自訂鍵（如 `colors:`、`height:`）或已棄用的 `style/preview_*` 欄位。
   - `ButtonsBarUi` 使用 `FlexDirection.ROW_REVERSE` 排列 `buttons.drop(1)`，`AlwaysUi` 將 `primary_button` 放最左、`buttons[0]` 放最右。上游已將懸浮切換鍵移至 `InputBarDelegate` 右側的 `FloatingBarControls`；本分支於 `updateFloatingControlsVisibility()` 加上 `theme.toolBar.buttons.isEmpty()` 條件，在主題有自訂 `tool_bar.buttons` 且未處於懸浮模式時隱藏 `FloatingBarControls`，維持 7 鍵精簡工具列。
   - `tool_bar` 的 `ic@...` 圖示名與 `KeyView` 皆會轉為 `cmd_<name>` 查詢 `CommunityMaterial` enum，調整圖示後務必執行 `XperiaBopomofoThemeTest`。
   - `xperia_bopomofo` 的 `default` 採 `10-10-10-10-7` 方格（`?!@(11) | ABC(11) | ，/。(10) | 空白(33) | ㄦ(10) | ⌫(12) | ↵(13)`，`default` 僅保留 26 顆英文字母鍵上下滑直出 `A–Z`／`a–z`、`letter` 僅保留第 1 列 `q–p` 上滑直出 `1–0`，其餘按鍵停用滑動），以 `hint` + `key_hint_offset_y: -3.0` 底邊錨定「上注音、下英數」排版，並將 `keyboard_height` 設為 `300dp`（`key_height: 60`、`candidate_view_height: 36` + `comment_height: 10` = `46dp`、`tool_bar` 按鈕 `[42, 40]`、`horizontal_gap: 5`、`vertical_gap: 6`、`round_corner: 8`、`symbol_text_size: 9.5`；`letter` 不設 `keyboard_height` 共用 `300dp` 避免切換跳動）。`Keyboard.resolveOffset()` 會將 `0f` 視為未指定而繼承 `style`，因此 `style.key_text_offset_y` 須維持 `0`，改在有副標的 `default` 42 鍵與 `letter` 10 鍵設 `-6.5`，避免功能鍵與其他鍵盤主字上移。含 `long_click` 的 `?!@` 與 `，/。` 須設 `label_symbol: " "` 抑制 `Key.symbolLabel` fallback。

4. **大千注音 `speller/algebra` 注意事項**
   - `librime` 的 `xform`/`derive`/`erase`/`fuzz`/`abbrev` 使用位元組層級 `boost::regex`，**禁止**在其中使用 UTF-8 字元區間（如 `[ㄅ-ㄩ]` 會被展開為位元組 `0x84..0xE3`，誤匹配所有聲調記號 `ˉˊˇˋ˙`）。原生注音須先以 code-point 安全的 `xlit` 轉為純 ASCII 中間碼，再以 `xform|^5([A-Za-z]+)$|${1}5|` 與 `xform|^([A-Za-z]+)$|${1}1|`（必須以 `${1}` 區隔後接數字，否則 `boost::regex_replace` 會把 `$15`/`$11` 解析為第 15/11 個群組）正規化輕聲與一聲（`custom-rime/build/bopomofo_tw.prism.bin` 由 `script/verify-bopomofo-prism.py` 於預編譯後驗證）。
   - `bopomofo_tw.custom.yaml` 的 `speller/algebra/+` 在 `xlit` 之後執行（已轉為大千鍵位碼）；因 `ㄥ` 對應 `/`，正則分隔符必須用 `|`。

5. **中英數混打順序**
   - `CommonKeyboardActionListener` 處理 `action.commit` 時，若 `statusCached.isComposing` 為 `true`，會先透過 `postRimeJob` 執行 `commitComposition()` 再於主執行緒呼叫 `commitText()`，避免滑動直出的英數或標點跑在未上屏注音之前。

6. **16KB Page Size 與 `applicationId`**
   - `applicationId` 為 `com.osfans.trime.custom`（與官方 Trime 共存），顯示名稱為「同文注音」。
   - `NativeAppConventionPlugin.kt` 設為 `useLegacyPackaging = false`；`app/src/main/jni/librime_jni/CMakeLists.txt` 加上 `"LINKER:-z,max-page-size=16384"`。

7. **剪貼簿建議條與資料庫保護**
   - `AppPrefs.Clipboard` 預設開啟監聽與建議條，`clipboardSuggestionTimeout` 預設為 `1800` 秒（30 分鐘）；`SettingsScreens.kt` 上限須維持 `max = 3600`（`IntPreference` 區間 >= 256 自動改用 `IntValueDialog`）。
   - `InputBarDelegate` 使用 `SystemClock.elapsedRealtime()` 搭配 `remainingClipboardSuggestionMs()` 在 `onStartInput()` 與 `launchClipboardTimeoutJob()` 重新核對剩餘時間（涵蓋休眠且不受 NTP 校時影響），重新排程前一律先 `cancel()` 舊 job，並由 `resetClipboardSuggestionState()` 避免 coroutine 自我取消。
   - `ClipboardHelper.deleteAll(skipUnpinned: Boolean = true)` 為上游反向命名：傳入 `true` 實際呼叫 `dao.deleteAllUnpinned()`（保留已釘選項目）。`ClipboardPage` 一律傳入 `skipUnpinned = true`，防止全數釘選時誤刪。
   - `clip.db` 位於 App 內部 `databases/`（無 `fallbackToDestructiveMigration()`），不在 `DataManager.userDataDir`（`externalFilesDir/rime/`）之下，覆蓋升級 APK 不會清空。

8. **CI/CD 與 Obtainium**
   - `.github/workflows/build-custom-apk.yml` 僅在 `custom/bopomofo` push 或手動 `workflow_dispatch` 時於 `ubuntu-latest` 執行，建置純 `arm64-v8a` Release APK。
   - `script/prebuild-custom-rime.sh` 以 `app/src/main/jni` 同源 `librime` 編譯主機端 `rime_deployer` 預編譯 `custom-rime/`，並檢查零錯誤日誌。
   - 簽章沿用 GitHub Secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`；Release Tag 為遞增的 `custom-r${{ github.run_number }}`（不覆蓋固定 Tag）。
   - 上游多平台 `.github/workflows/commit-ci.yml` 已限制為 `github.repository == 'osfans/trime'`。

9. **`express_editor` 與按鍵確認行為**
   - `custom-rime/bopomofo_tw.schema.yaml` 使用 `express_editor`（非 `fluency_editor`），讓 `_auto_commit = true`，點選涵蓋全部音節的候選詞後立即輸出；長句僅點選前半段時，後半段維持可選，選完後自動整句輸出。
   - `editor/bindings` 必須明確保留 `Return: commit_composition`，覆寫 `ExpressEditor` 預設的 `commit_raw_input`（否則組字中按 `↵` 會輸出英數鍵碼）。`commit_composition` 在尾端無選單時會直接 `ctx->Commit()`，優於 `confirm`。
   - **陷阱**：上游 `app/data/rime/bopomofo/bopomofo_express.schema.yaml` 僅移除 `zhuyin:/free_order`，實際仍繼承 `fluency_editor`，不可照抄。
   - `speller`（`use_space: true`、`finals: " 6347"`）位於 `express_editor` 之前，一聲空白鍵仍由 `speller` 優先消費；僅當 `previous_char` 已在 `finals` 時才交給 `express_editor` 處理 `space: toggle_selection`（確認並輸出）。`auto_clear` 維持預設 `none`，無一聲候選時第一次空白保留組字供退格修正。

10. **快速打字最佳化（滑動閘門、`inline_preedit` 與 `librime` 大千鄰鍵補丁）**：
    - `GestureFrame.kt` 與 `KeyView.kt` 使用 4-bit `swipeMask` 閘門（`resolveSwipeBehavior`），未宣告 `swipe_*` 的按鍵一律維持 `CLICK`，避免快打微滑重彈預覽氣泡或中止 `longPressJob`，且不影響空白鍵 `isSlideCursor`。`swipeTravel` 已換算為 `dp(swipeTravel)`，預設設為 `40`（`40dp`，對齊 `KeyboardSettingsScreen` 的 `step = 10` 滑桿刻度），而 `slideStepSize` 刻意維持原 `px` 邏輯（預設 `24px`，避免套用 `dp()` 後在 `3.0x` 螢幕變成 `72px` 過於遲鈍）。
    - `AppPrefs.General.inlinePreeditMode` 預設改為 `InlinePreeditMode.COMPOSING_TEXT`，直接於輸入框內顯示注音並隱藏浮動 `PreeditDelegate` 條。
    - `patches/librime-dachen-corrector.patch` 將 `corrector.cc` 的 `keyboard_map` 補齊為大千 `4×10` 嚴格 4 向正交鄰鍵（含 `;`↔`/`、`p`↔`;`、`q–p`↔`1–0`），第 5 列 `-`（`ㄦ`）留空不亂指 `0`/`[`，且維持 `Speller` / `finals` 不動。`Makefile` 的 `patch-apply` 會先以 `--reverse --check` 判斷已套用避免吞錯；`build-custom-apk.yml` 於 `Prebuild custom-rime` 之前執行 `make patch-apply` 並將 `patches/**` 納入 `rime_deployer` 與 `NativeCacheHashPlugin.kt` 快取鍵。

11. **Windows 本機測試已知差異（`SafePathsTest` 符號連結權限）**：
    - 上游 `SafePathsTest` 會呼叫 `Files.createSymbolicLink`，在 Windows 10 未開啟開發人員模式的非系統管理員環境下會拋出 `java.nio.file.FileSystemException`（用戶端沒有這項特殊權限），屬於已知作業系統權限差異，非程式或合併錯誤。
    - **禁止**修改、停用或跳過上游 `SafePathsTest.kt`（避免日後合併 `origin/develop` 產生無謂衝突），亦無須開啟 Windows 開發人員模式。
    - 本機跑完整 `:app:testDebugUnitTest` 若僅此項因符號連結權限失敗可視為已知差異，完整回歸一律以 GitHub Actions（`ubuntu-latest`）CI 結果為準；日常驗證本分支客製測試可直接執行：
      `.\gradlew.bat :app:testDebugUnitTest --tests "*XperiaBopomofo*" --tests "*KeyPreview*" --tests "*GestureFrameSwipeGate*" --tests "*Clipboard*" --tests "*BopomofoSchema*"`

## 常用本機驗證指令

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat spotlessCheck :app:testDebugUnitTest
.\gradlew.bat :app:syncCustomRimeAssets :app:generateDataChecksums
```
