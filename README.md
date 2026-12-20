# tokaDiagnostics

連線診斷、封包追蹤、送出資料的結構驗證與報告匯出，用於分析客戶端 `Block` 斷線等問題。本插件不修改世界或核心；報告中的最後一筆封包不一定是斷線原因。

[English](#english)

## 安裝與使用

將 jar 放入 `plugins/`，移除舊版後重新啟動伺服器（不要用 reload）。啟動時建立 `plugins/tokaDiagnostics/reports/`，並在後台顯示完整路徑。

**預設自動追蹤，不需輸入指令。** 從第一個收送封包事件開始，不等待 UUID；同時最多兩條連線，每條自動追蹤一次、最多 120 秒。斷線、到期或插件關閉時背景匯出 ZIP。超過兩位時部分連線不會被追蹤；超過 120 秒的同一條連線不會自動延長，必要時可手動再次開始。

```text
diag status
diag start <玩家> 120
diag mark <玩家> before-teleport
diag export <玩家>
```

遊戲內加 `/`；管理權限為 `tokaDiagnostics.admin`，預設 OP，也可透過權限插件授權。手動 start 的秒數為 10–300，對象必須在線上。標記請勿輸入密碼或機密。

## 報告格式

ZIP 包含 `trace.txt` 與解讀方式 `README.txt`。時間使用 UTC，另有單調時鐘計算的 elapsedMs，方便對照事件先後。

| 段落 | 保留內容與上限 |
| --- | --- |
| lifecycle | 登入關鍵封包、JOIN、傳送事件（原因／是否取消／前後世界及座標）、每秒位置／tick／heap、標記與結束；最近 512 筆 |
| first-packets | 最初 64 筆封包摘要，之後不覆蓋 |
| incoming | 收到的封包，最近 512 筆 |
| chunks | LevelChunk 摘要，最近 512 筆 |
| blocks | UpdateBlock 摘要，最近 2048 筆 |
| block-entities | BlockEntityData 摘要，最近 512 筆 |
| other-outgoing | 其他送出封包，最近 256 筆 |
| packet-totals | 整段追蹤的封包數、取消數、已知 payload 長度總和及最大值；類型過多時合併 OTHER_TYPES |
| per-second-counts | 每秒／每類封包數，最多 301 個時間桶，每桶超過 32 類合併統計 |

每個段落分別顯示 dropped。**各段落分開計算上限**，某一類超量不影響其他段落，封包總量仍保留。明細有上限，不是完整封包紀錄。分段內容不是全域排序，需用時間／elapsedMs 對照。

- Login／RequestNetworkSettings 記錄協定號碼，不讀取登入 token。
- UpdateBlock 記錄座標、runtime ID、layer、flags。
- LevelChunk 記錄座標、維度、section 數、cache／requestSubChunks／blob 數、payload 長度。
- BlockEntityData 記錄座標及 NBT 長度，不記錄 NBT 內容。
- 區塊與方塊實體另記 `crc32First4096`：只對前 4096 bytes 計算的指紋，方便比對重複資料；不是完整雜湊、有效性驗證或網路封包校驗。
- 環境記錄核心顯示版本、Java、插件版本；匯出執行緒計算核心來源 JAR 的 `coreJarOnDiskSha256`。這是匯出時磁碟上的檔案，不代表可以偵測執行期間遭替換的 JAR，請避免運行中覆蓋核心。

## 限制、效能與隱私

記憶體明細與統計均有上限；封包執行緒不寫檔、不解析 NBT，不呼叫封包 encode，也不對整份 payload 計算雜湊。ZIP 和核心 JAR SHA-256 由單一背景執行緒處理，等待佇列最多四份。reports 最多 50 份 ZIP，達上限會明確記錄匯出失敗，請先移出舊報告，舊報告不會自動刪除。

沒有保存原始封包、登入 JWT、聊天、IP 或資料庫密碼。世界名稱、座標和自訂標記仍可能透露私人資訊，公開前請檢查。

封包事件只代表插件觀察到該事件，不證明編碼完成、實際送達或客戶端接受；不擷取 RakNet 重送、壓縮後資料或客戶端解析錯誤。取消狀態是此監聽器觀察當下的狀態。傳送事件也只是請求，請搭配之後的 CONTEXT 確認位置。必要時另行檢查核心編碼流程與客戶端 Content Log。

## 送出資料 payload 的結構驗證

檢查送出的 LevelChunk 資料與 BlockEntityData NBT，不需修改核心。檢查的是事件當下的 payload，不是壓縮／加密後的最終網路資料；同優先序的後續監聽器仍可能修改封包。較早匯出的 ZIP 若沒保存原始資料，不能事後回溯驗證。

- LevelChunk：subchunk v9、layer 數、連續 section Y、palette bit 寬／長度、4096 個索引是否超界、runtime 是否非負、24／8／16 組維度 biome palette、border 與後續 network NBT 邊界。
- 方塊 palette runtime 對照正在執行的核心表；核心表缺少某 ID 會列 UNSUPPORTED，不代表客戶端不支援。
- UpdateBlock：runtime 非負、layer 0／1 與核心 palette 是否有對照。這只是基本欄位檢查，不代表方塊的遊戲語意正確。
- BlockEntityData：network NBT root、長度、巢狀標籤、varint 及結尾資料邊界。不保存／輸出 NBT 內文。

背景驗證使用單一執行緒，佇列最多 32 筆，每筆複製最多 256 KiB；超限明確記錄 SKIPPED_SIZE／SKIPPED_QUEUE。主執行緒不等待驗證。背景匯出最多等兩秒收齊結果，若仍有工作，`validationPendingAtExport` 會顯示未完成筆數。

`validation-totals` 記錄驗證統計，`validation-findings` 保留最近 128 筆非 PASS 結果。PASS 僅代表這些結構檢查通過；FAIL 表示檢查器發現結構違規；UNSUPPORTED 表示格式、維度或資源預算不支援；UNMAPPED_SERVER_RUNTIME、SKIPPED_*、VALIDATOR_ERROR 都不算通過。自訂維度、biome reuse 格式、其他 subchunk 版本目前不驗證。不解析 BatchPacket 內部，且不證明協定版本的完整相容性或客戶端一定接受。

## 依賴

### 必要

| 項目 | 用途 |
| --- | --- |
| Nukkit | 伺服器核心 |

### 選用

無。

jar 內已包含，不需另外安裝：tokaI18n（GPL-3.0）、SnakeYAML（Apache-2.0）。

Java 版本見 `pom.xml`。建置：`build.ps1`。

## 授權

以 [GNU General Public License v3.0](LICENSE) 授權。

Copyright © zisunny104 與貢獻者。

---

# English

Connection diagnostics for Nukkit: packet tracing, structural checks of outgoing chunk and block entity data, and ZIP reports. It does not modify the world or the core.

## Use

Put the jar in `plugins/` and restart. Tracing starts automatically for up to two connections, 120 seconds each. Reports are written to `plugins/tokaDiagnostics/reports/` (50 at most).

| Command | Purpose |
|---|---|
| `diag status` | Current traces |
| `diag start <player> [seconds]` | Trace an online player (10–300 seconds) |
| `diag mark <player> <label>` | Add a marker |
| `diag export <player>` | Write the report now |

Permission `tokaDiagnostics.admin` (OP by default). Reports contain no raw packets, login tokens, chat or IP addresses, but world names, coordinates and labels may be private. A passing structural check does not prove that the client accepts the data.

## Dependencies

**Required**

| Item | Used for |
|---|---|
| Nukkit | Server core |

**Optional**

None.

Bundled libraries are listed in the Chinese section above. Java version: see `pom.xml`. Build: `build.ps1`.

## License

[GNU General Public License v3.0](LICENSE). Copyright © zisunny104 and contributors.

[授權沿革與致謝](ACKNOWLEDGMENTS.md)

`/diag ui` 開啟視窗類型示範。


## 指令入口

`/diag` 顯示插件簡介與可用入口，`/diag help` 查看完整指令說明。
後台使用文字指令；視窗需在遊戲內開啟。
