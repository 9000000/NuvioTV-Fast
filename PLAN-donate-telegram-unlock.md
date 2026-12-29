# PLAN: Hệ thống Nhận Donate & Tự Động Mở Khóa Hiệu Ứng Theo Device ID (`bot-active` Rust + `sent-notify` + `NuvioTV-Fast`)

> **Status**: Revised Draft (v3 — Rust Self-Hosted `bot-active`, No Cloudflare Workers) — Ready for Review  
> **Scope**: Kiến trúc liên dự án gồm 3 repository:
> 1. **`f:\MyGithub\bot-active`** — Server kích hoạt & Telegram Bot tự vận hành viết bằng **Rust** (`axum` + `rusqlite` bundled WAL + `ed25519-dalek` + `reqwest` rustls Telegram Bot + Docker/`systemd`)
> 2. **`f:\MyGithub\sent-notify`** — Ứng dụng Android đọc thông báo ngân hàng trên ĐT Admin (thêm kênh **Bot Active** gửi trực tiếp song song với GAS & CF cũ)
> 3. **`f:\MyGithub\NuvioTV-Fast`** — Ứng dụng Android TV (Device ID `NV-XXXX-XXXX`, xác thực ngoại tuyến Ed25519, khóa/mở 3 hiệu ứng mới + hộp thoại Donate QR tự poll)
> **Updated**: 2026-12-29  
> **Design Decisions Locked**:
> 1. **Không dùng Cloudflare Workers — Viết `bot-active` bằng Rust**: Một file thực thi duy nhất (chạy siêu nhẹ ~5–10 MB RAM, khởi động < 20 ms, không phụ thuộc runtime/OpenSSL ngoài nhờ `rustls` + `rusqlite` bundled), tự host trên VPS Linux hoặc máy Windows 24/7.
> 2. **Gửi trực tiếp từ `sent-notify` sang `bot-active`**: Thêm kênh **`BOT_ACTIVE`** chạy song song trong **`f:\MyGithub\sent-notify`** (giữ nguyên toàn bộ kênh Google Apps Script & Cloudflare Workers hiện có).
> 3. **Quy tắc mở khóa**: **All-in-One Vĩnh Viễn** — Donate 1 lần mở khóa vĩnh viễn toàn bộ 3 hiệu ứng mới (`Crystal`, `Golden Crystal`, `Gold Eclipse`) và các hiệu ứng donate bổ sung trong tương lai cho thiết bị đó.
> 4. **Bảo vệ bản quyền & Offline**: **Chữ ký số Ed25519 (Signed Offline License)** ký bằng `ed25519-dalek` trên Rust server và verify bằng `net.i2p.crypto:eddsa` trên Android TV (API 24–36), lưu cache ngoại tuyến và chống sửa file cục bộ.

---

## 1. Mục tiêu rõ ràng (Clear Goals)

1. **Xây dựng server kích hoạt & Bot Telegram trọn gói bằng Rust tại `f:\MyGithub\bot-active`**:
   - Chạy **1 binary Rust duy nhất** (tiêu thụ ~5–10 MB RAM, tích hợp sẵn lệnh phụ `bot-active keygen` sinh khóa Ed25519):
     - **HTTP API (`axum` + `tokio`)**:
       - `POST /v1/activate/transfer` — nhận trực tiếp chuyển khoản từ app **`sent-notify`** trên điện thoại Admin (so khớp hằng-thời-gian `subtle::ConstantTimeEq` cho `X-Webhook-Secret` + chống trùng lặp `X-Idempotency-Key` / `tx_hash`).
       - `GET /v1/license/status?device_code=NV8K4P9M2X` — app **Nuvio TV** gọi để lấy giấy phép đã ký **Ed25519** (hoặc metadata `LOCKED` gồm link ảnh VietQR & link Bot Telegram).
       - `GET /health` — kiểm tra tình trạng server, SQLite và Telegram Bot.
     - **Telegram Bot Engine (`reqwest` với `rustls-tls`, Long Polling `getUpdates` mặc định)**:
       - Không phụ thuộc `openssl-sys` (biên dịch sạch trên cả Windows `rustc 1.100.1` lẫn Docker Linux Alpine/Debian), không cần mở HTTPS Webhook riêng cho Telegram, dễ mock qua trait `TelegramMessenger` trong `cargo test`.
       - Tự động bắn biên lai cho Admin & tin chúc mừng cho người donate (nếu đã ghép `/start <CODE>`) ngay sau khi `sent-notify` đẩy tiền vào.
       - Bộ lệnh quản trị Admin (`/unlock`, `/revoke`, `/check`, `/pending`, `/stats`) + nút bấm inline 1 chạm (`[✅ Duyệt mở khóa]`, `[🚫 Thu hồi]`) + tự parse tin nhắn ngân hàng khi Admin dán/forward thủ công.
     - **SQLite nhúng (`rusqlite` với feature `bundled`, WAL mode)**: 1 file duy nhất `data/bot-active.db`, không cần cài thêm thư viện SQLite hệ thống hay Postgres/MySQL, dễ sao lưu.
2. **Bổ sung kênh gửi trực tiếp `BOT_ACTIVE` trong `f:\MyGithub\sent-notify`**:
   - Tận dụng ngay bộ nhận diện 23 ngân hàng/ví điện tử Việt Nam (`TransferDetector`) và bộ gửi `WebhookDispatcher` (singleton OkHttp + retry backoff + gửi song song) đã có sẵn trong `sent-notify`.
   - Thêm kênh `ChannelType.BOT_ACTIVE` độc lập với bộ lọc của Cloudflare Workers để từ khóa/hạn mức CF cũ **không bao giờ làm lọt** giao dịch donate Nuvio TV.
   - Bổ sung bộ tách mã **`NV-XXXX-XXXX`** (`ActivationCodeExtractor`) và giao diện Card **"🤖 Bot Active"** + nút **🧪 Test gửi kích hoạt mẫu** ngay trên `MainActivity`.
3. **Tích hợp khóa/mở hiệu ứng ngoại tuyến Ed25519 trong `f:\MyGithub\NuvioTV-Fast`**:
   - Sinh mã thiết bị rút gọn thân thiện ngân hàng **`NV-8K4P-9M2X`** (`SHA-256` + Crockford Base32 từ `ANDROID_ID`, có fallback `UUID` cho TV Box ROM lỗi).
   - Khóa 3 hiệu ứng mới (`CRYSTAL`, `CRYSTAL_GOLD`, `GOLD_ECLIPSE`) sau huy hiệu **🔒 Donate** trong `AppIconPickerDialog`, bật `DonateUnlockDialog` (QR VietQR ↔ QR Telegram Bot + tự poll mỗi 4 giây).
   - Xác thực chữ ký Ed25519 thuần Java (`net.i2p.crypto:eddsa:0.3.0`) tương thích **Android 7 → 16 (`minSdk 24`)**, giữ nguyên mở khóa khi ngoại tuyến.

---

## 2. Cảnh báo Rủi ro & Biện pháp Phòng ngừa (Guardrails)

> [!WARNING]
> **Xung đột bộ lọc giữa Cloudflare Workers và Bot Active trong `sent-notify`**  
> Hiện tại `NotificationListenerService.kt` gọi `TransferDetector.detect(...)` 1 lần duy nhất dùng chung `NotificationSenderApp.getTransferFilterConfig()` (vốn gắn với mục Cloudflare Workers: từ khóa tùy chỉnh, số tiền tối thiểu, regex). Nếu kênh `BOT_ACTIVE` dùng lại kết quả này, việc người dùng nhập từ khóa CF (VD: `NAP`) sẽ **chặn nhầm** giao dịch có nội dung `NUVIO NV8K4P9M2X`!  
> **Giải pháp**: Khi `botActiveEnabled == true`, chạy tách biệt một lần `TransferDetector.detect(...)` với bộ lọc riêng của `BOT_ACTIVE` (`DirectionFilter.IN_ONLY`, `minAmount = botActiveMinAmount`, không bị ràng buộc bởi từ khóa/regex của kênh CF), rồi mới gộp `DispatchTarget(ChannelType.BOT_ACTIVE)` vào `WebhookDispatcher.dispatchAll(...)` để gửi song song.

> [!WARNING]
> **Tại sao `sent-notify` gửi HTTP trực tiếp đến `bot-active` thay vì gửi qua `api.telegram.org`?**  
> Telegram Bot API **cấm Bot đọc tin nhắn do Bot khác gửi**. Gửi thẳng từ `sent-notify` tới `POST /v1/activate/transfer` của `bot-active` giúp:
> 1. Bỏ qua hoàn toàn giới hạn Bot-to-Bot của Telegram.
> 2. Giữ nguyên cơ chế **HTTP 200/4xx + Retry Backoff + `X-Idempotency-Key`** của `WebhookDispatcher` trong `sent-notify` và ghi log trạng thái kích hoạt thật (`ACTIVATED` / `UNDERPAID` / `DUPLICATE`) ngay trên màn hình điện thoại Admin.
> 3. `TELEGRAM_BOT_TOKEN` chỉ tồn tại ở 1 nơi duy nhất trong `.env` trên server Rust (không lưu Bot Token lên điện thoại), rồi server chủ động đẩy biên lai + nút quản trị về Telegram ngay lập tức.

> [!WARNING]
> **Tương thích Ed25519 trên Android API 24–32 (`minSdk = 24`) & Khớp định dạng khóa Rust ↔ Java**  
> 1. JCA mặc định `Signature.getInstance("Ed25519")` chỉ hỗ trợ từ **Android 13 (API 33+)**, sẽ lỗi trên Mi Box 4 / Sony BRAVIA Android 9–11 → dùng `net.i2p.crypto:eddsa:0.3.0` (~82 KB pure Java, không JNI).
> 2. `ed25519-dalek` xuất **raw 32-byte verifying key** (Base64 = 44 ký tự), khớp trực tiếp với `EdDSAPublicKeySpec(raw32Bytes, EdDSANamedCurveTable.ED_25519_CURVE_SPEC)` của `net.i2p.crypto:eddsa` (không cần gói ASN.1/X.509 phức tạp!). Bắt buộc dùng chung test vector sinh từ `bot-active keygen` trong cả `cargo test` lẫn Android JUnit test.

> [!CAUTION]
> **Chính sách Google Play (`playstore` flavor) & HTTPS cho Server Rust tự host**  
> 1. **Google Play**: Tách cờ `BuildConfig.FEATURE_DONATE_UNLOCK_ENABLED` = `true` cho `full` (`com.nuvio.tv.fast`) và `false` cho `playstore` (`com.nuvio.app`) để không vi phạm Google Play Payments Policy.
> 2. **HTTPS / Cleartext**: Khi deploy `bot-active` ra Internet trên VPS hoặc máy nhà, **bắt buộc** bọc HTTPS phía trước (Nginx + Let's Encrypt / Caddy / Cloudflare Tunnel `cloudflared`) để bảo vệ `X-Webhook-Secret` khi `sent-notify` gửi qua 4G/Wi-Fi.

> [!IMPORTANT]
> **Bảo vệ giao dịch thiếu tiền / trừ tiền / gửi trùng & Chống nghẽn Async trên Rust**  
> - `rusqlite::Connection` chạy đồng bộ nên mọi thao tác DB đều đi qua `tokio::task::spawn_blocking` trên `Arc<Mutex<Connection>>` bật `PRAGMA journal_mode = WAL; PRAGMA busy_timeout = 5000;` để không bao giờ block Tokio worker threads.
> - `bot-active` chỉ tự động mở khóa khi: `direction == "IN"`, `amount >= MIN_DONATE_VND`, và tách được `device_code` hợp lệ (`NV[0-9A-HJKMNP-TV-Z]{8}`).
> - Chống trùng lặp ở 2 tầng: `NotificationDeduplicator` (10s trên ĐT) + cột `dedup_key UNIQUE` (từ `X-Idempotency-Key` / `tx_hash`) trong SQLite.
> - Giao dịch tiền vào nhưng **thiếu tiền** (`UNDERPAID`) hoặc **thiếu/sai mã** (`UNMATCHED`) đều lưu `donation_events` và gửi cảnh báo ngay về Telegram Admin kèm nút **`[✅ Duyệt mở khóa]`** hoặc gợi ý `/unlock NV-XXXX-XXXX`.

---

## 3. Kiến trúc liên dự án & Chuỗi phụ thuộc (Architecture & Dependency Chain)

### Luồng kích hoạt trực tiếp End-to-End

```mermaid
sequenceDiagram
    actor User as Người dùng (TV + ĐT)
    participant TV as NuvioTV-Fast (Android TV)
    participant Bot as bot-active (Rust: axum + SQLite + TG Bot)
    participant SN as sent-notify (ĐT Admin)
    participant TG as Telegram App (Admin & Donor)

    User->>TV: Chọn hiệu ứng bị khóa (vd: Gold Eclipse)
    TV->>Bot: GET /v1/license/status?device_code=NV8K4P9M2X
    Bot-->>TV: LOCKED + vietqr_url + telegram_bot_url + min_amount_vnd
    TV-->>User: Hiện QR (VietQR / Bot TG) + Mã NV-8K4P-9M2X
    Note over TV: Tự động poll mỗi 4s khi hộp thoại đang mở

    opt Tùy chọn: User quét QR Telegram Bot
        User->>TG: /start NV8K4P9M2X
        TG->>Bot: Long Polling (getUpdates) nhận /start NV8K4P9M2X
        Bot->>Bot: Lưu telegram_links (chat_id ↔ NV8K4P9M2X)
        Bot-->>TG: Gửi ảnh VietQR + nút [🔄 Kiểm tra trạng thái]
    end

    User->>User: Quét VietQR & chuyển khoản nội dung "NUVIO NV8K4P9M2X"
    Note over SN: ĐT Admin bắt thông báo Bank (+50,000đ "NUVIO NV8K4P9M2X")
    SN->>SN: TransferDetector (IN) + ActivationCodeExtractor (NV8K4P9M2X)
    SN->>Bot: POST /v1/activate/transfer (X-Webhook-Secret, X-Idempotency-Key)
    Bot->>Bot: Verify secret (subtle) + dedup SQLite + amount >= MIN_DONATE_VND
    Bot->>Bot: Upsert SQLite (ACTIVE) + Ký ed25519-dalek
    Bot-->>SN: 200 OK { result: "ACTIVATED", device_code: "NV8K4P9M2X" }
    Note over SN: Ghi log "📤 [BOT] MB Bank (+50,000 VND | NV-8K4P-9M2X -> ACTIVATED)"
    Bot->>TG: Gửi biên lai cho Admin (+ tin chúc mừng cho User nếu đã link)

    TV->>Bot: GET /v1/license/status?device_code=NV8K4P9M2X (poll)
    Bot-->>TV: ACTIVE + canonical + Ed25519 signature_b64
    TV->>TV: Verify Ed25519 Public Key & lưu DataStore offline
    TV-->>User: "✅ Đã mở khóa trọn bộ hiệu ứng!" — áp dụng ngay không cần restart
```

### Chuỗi phụ thuộc triển khai (Dependency Chain)

```mermaid
flowchart TD
    P1["Phase 1: Cargo Workspace & Ed25519 Keygen CLI<br/>(f:/MyGithub/bot-active: Cargo.toml, keygen subcommand, Spec)"] --> P2["Phase 2: bot-active Core Rust Server & SQLite WAL<br/>(config, rusqlite bundled, ed25519-dalek, parser, axum API)"]
    P2 --> P3["Phase 3: bot-active Telegram Bot & Deploy Pack<br/>(reqwest rustls Long Polling, Admin Commands, Docker/systemd/Nginx)"]
    P1 --> P4["Phase 4: sent-notify Direct Channel BOT_ACTIVE<br/>(f:/MyGithub/sent-notify: Extractor, Router, UI Card, Tests)"]
    P2 --> P4
    P1 --> P5["Phase 5: NuvioTV-Fast Core Offline License<br/>(f:/MyGithub/NuvioTV-Fast: DeviceCode, Ed25519, Repository)"]
    P2 --> P5
    P5 --> P6["Phase 6: NuvioTV-Fast UI, Lock Badges & Polling Dialog<br/>(AppIconPicker, DonateUnlockDialog, AppIconManager Guard)"]
    P3 --> P7["Phase 7: Cross-Repo Automated & E2E Verification<br/>(cargo test, sent-notify JUnit, NuvioTV JUnit, Live 3-Device E2E)"]
    P4 --> P7
    P6 --> P7
```

---

## 4. Hợp đồng dữ liệu dùng chung (Cross-Repo Contracts)

### 4.1. Mã kích hoạt thiết bị (`DeviceCode`)
- **Thuật toán** (tính trên `NuvioTV-Fast`):
  1. `rawId = Settings.Secure.ANDROID_ID` (fallback `UUID` lưu bền vững trong DataStore nếu `ANDROID_ID` rỗng / `"9774d56d682e549c"` / toàn số `0`).
  2. `SHA-256("nuvio-donate-v1:" + rawId + ":" + BuildConfig.APPLICATION_ID)` → lấy 5 byte đầu (`40 bit`) mã hóa **Crockford Base32** (`0123456789ABCDEFGHJKMNPQRSTVWXYZ`, loại bỏ `I, L, O, U`).
  3. Ghép tiền tố **`NV`** → mã gốc **`NV8K4P9M2X`**, hiển thị TV **`NV-8K4P-9M2X`**.
- **Regex nhận diện dùng chung (trong cả `sent-notify` và `bot-active`)**:
  ```regex
  (?i)(?:^|[^A-Z0-9])(NV[\s-]?[0-9A-HJKMNP-TV-Z]{4}[\s-]?[0-9A-HJKMNP-TV-Z]{4})(?:[^A-Z0-9]|$)
  ```
  Chuẩn hóa: bỏ dấu `-`/khoảng trắng + viết hoa → `NV8K4P9M2X`.

### 4.2. Payload `sent-notify` → `bot-active` (`POST /v1/activate/transfer`)
- **Headers**:
  - `Content-Type: application/json; charset=utf-8`
  - `X-Webhook-Secret: <BOT_ACTIVE_SECRET>`
  - `X-Idempotency-Key: <transfer.tx_hash>`
- **Body JSON**:
  ```json
  {
    "app_name": "MB Bank",
    "package_name": "com.mbmobile",
    "message": "TK 0123456789 | GD: +50,000VND ... | ND: NUVIO NV8K4P9M2X",
    "time": "2026-12-29 19:30:00",
    "transfer": {
      "is_transfer": true,
      "amount": 50000,
      "currency": "VND",
      "direction": "IN",
      "content": "NUVIO NV8K4P9M2X",
      "sender": "NGUYEN VAN A",
      "bank_name": "MB Bank",
      "matched_rule": "bank_auto",
      "tx_hash": "a1b2c3d4e5f67890"
    },
    "activation": {
      "device_code": "NV8K4P9M2X",
      "raw_match": "NV8K4P9M2X",
      "source_app": "sent-notify"
    }
  }
  ```
- **Response JSON từ `bot-active`**:
  - `200 OK`: `{ "ok": true, "result": "ACTIVATED" | "ALREADY_ACTIVE" | "DUPLICATE" | "UNDERPAID" | "UNMATCHED", "device_code": "NV8K4P9M2X", "amount_vnd": 50000 }`.
  - `401 Unauthorized`: sai `X-Webhook-Secret`.

### 4.3. Chuỗi ký số Ed25519 (`bot-active` → `NuvioTV-Fast`, `GET /v1/license/status?device_code=...`)
- **Chuỗi ký chuẩn hóa (Canonical v1)**:
  ```text
  v1|<DEVICE_CODE>|<STATUS>|<ENTITLEMENT>|<ISSUED_AT_EPOCH_SEC>|<EXPIRES_AT_EPOCH_SEC>|<REV>
  ```
  - Ví dụ kích hoạt vĩnh viễn: `v1|NV8K4P9M2X|ACTIVE|ALL_PREMIUM_FX|1798529533|0|1`
  - Ví dụ thu hồi: `v1|NV8K4P9M2X|REVOKED|NONE|1798600000|0|2`
- **Khóa công khai**: Raw 32-byte Ed25519 VerifyingKey mã hóa Base64 chuẩn (44 ký tự).
- **Response `ACTIVE`/`REVOKED`**: `{ "status": "ACTIVE", "canonical": "...", "signature_b64": "...", "device_code": "NV8K4P9M2X", "entitlement": "ALL_PREMIUM_FX", "issued_at": 1798529533, "expires_at": 0, "rev": 1 }`.
- **Response `LOCKED`**: `{ "status": "LOCKED", "device_code": "NV8K4P9M2X", "min_amount_vnd": 50000, "transfer_memo": "NUVIO NV8K4P9M2X", "vietqr_url": "https://img.vietqr.io/image/...", "telegram_bot_url": "https://t.me/<bot>?start=NV8K4P9M2X" }`.

### 4.4. Schema SQLite (`f:\MyGithub\bot-active\src\db\schema.sql`)
- **`device_licenses`**: `device_code TEXT PRIMARY KEY`, `status TEXT NOT NULL` (`ACTIVE`|`REVOKED`), `entitlement TEXT NOT NULL DEFAULT 'ALL_PREMIUM_FX'`, `total_amount_vnd INTEGER NOT NULL DEFAULT 0`, `rev INTEGER NOT NULL DEFAULT 1`, `unlocked_at INTEGER NOT NULL`, `expires_at INTEGER NOT NULL DEFAULT 0`, `source TEXT NOT NULL` (`SENT_NOTIFY`|`TELEGRAM_PASTE`|`ADMIN_MANUAL`), `note TEXT`, `updated_at INTEGER NOT NULL`.
- **`donation_events`**: `id INTEGER PRIMARY KEY AUTOINCREMENT`, `dedup_key TEXT UNIQUE NOT NULL`, `device_code TEXT`, `amount_vnd INTEGER`, `direction TEXT`, `bank_name TEXT`, `sender TEXT`, `status TEXT NOT NULL` (`ACTIVATED`|`ALREADY_ACTIVE`|`UNDERPAID`|`UNMATCHED`|`IGNORED_OUTGOING`), `source TEXT NOT NULL`, `raw_message TEXT NOT NULL`, `created_at INTEGER NOT NULL`.
- **`telegram_links`**: `device_code TEXT PRIMARY KEY`, `chat_id TEXT NOT NULL`, `username TEXT`, `linked_at INTEGER NOT NULL`.

---

## 5. Phân rã triển khai theo từng Phase (Phase-by-Phase Breakdown)

### Phase 1 — Khởi tạo Crate Rust & Công cụ Sinh Khóa Ed25519
- **Owner**: `rust-security-specialist`
- **`T1.1`**: Khởi tạo crate Rust tại `f:\MyGithub\bot-active` (`Cargo.toml` với `tokio`, `axum`, `tower-http`, `rusqlite` (`bundled`), `ed25519-dalek` (`rand_core`), `reqwest` (`json`, `rustls-tls`), `serde`, `serde_json`, `regex`, `sha2`, `base64`, `hex`, `subtle`, `dotenvy`, `tracing`, `tracing-subscriber`; `.env.example`; `.gitignore`) và tích hợp lệnh phụ CLI `bot-active keygen` in sẵn `ED25519_PRIVATE_KEY_HEX`, `DONATE_LICENSE_PUBLIC_KEY_B64` (raw 32-byte Base64) cùng test vector chuẩn.
- **`T1.2`**: Cập nhật `f:\MyGithub\NuvioTV-Fast\local.example.properties` và `fork-defaults.properties` thêm cấu hình `DONATE_API_BASE_URL`, `DONATE_LICENSE_PUBLIC_KEY_B64`, `DONATE_TELEGRAM_BOT_USERNAME`.

### Phase 2 — Xây dựng Core Server Rust, SQLite WAL & HTTP API tại `f:\MyGithub\bot-active`
- **Owner**: `rust-backend-specialist`
- **`T2.1`**: Viết `src/config.rs` nạp `.env` (`dotenvy`) và validate chặt kiểu dữ liệu (`BIND_ADDR`, `SQLITE_PATH`, `ED25519_PRIVATE_KEY_HEX`, `WEBHOOK_SECRET`, `TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_USERNAME`, `ADMIN_TELEGRAM_USER_ID`, `BANK_ID`, `BANK_ACCOUNT_NO`, `BANK_ACCOUNT_NAME`, `MIN_DONATE_VND`).
- **`T2.2`**: Viết tầng SQLite WAL (`src/db/schema.sql`, `src/db/mod.rs`) dùng `rusqlite` (`bundled`) chạy qua `spawn_blocking`, tự khởi tạo schema & index khi boot, thực thi transaction nguyên tử cho kích hoạt + ghi `donation_events` chống trùng lặp `dedup_key`.
- **`T2.3`**: Viết `src/crypto.rs` (`ed25519-dalek` ký/xác thực Canonical v1 + `subtle::ConstantTimeEq` so khớp `X-Webhook-Secret`) và `src/parser.rs` (tách & chuẩn hóa `NV-XXXX-XXXX`, kiểm tra chiều `IN`/số tiền VND cho cả payload từ `sent-notify` lẫn tin nhắn thô forward từ Telegram).
- **`T2.4`**: Viết `src/service.rs` (`ActivationService` dùng chung cho HTTP lẫn Telegram Bot) và `src/http.rs` (`axum::Router`):
  - `GET /health`
  - `GET /v1/license/status` (rate-limit nhẹ theo IP bằng bộ đếm in-memory)
  - `POST /v1/activate/transfer` (constant-time verify `X-Webhook-Secret`, xử lý kích hoạt nguyên tử, bắn thông báo Telegram nền bằng `tokio::spawn` để trả `200 OK` về `sent-notify` dưới ~20 ms).

### Phase 3 — Xây dựng Telegram Bot Rust & Gói Triển Khai Self-Host tại `f:\MyGithub\bot-active`
- **Owner**: `rust-backend-specialist`
- **`T3.1`**: Viết `src/bot/client.rs` (trait `TelegramMessenger` + `ReqwestTelegramClient` dùng `reqwest` `rustls-tls`: `get_updates`, `send_message`, `send_photo`, `answer_callback_query`, `edit_message_reply_markup`) và `src/bot/handler.rs`:
  - **Người dùng (Donor)**: `/start`, `/start <CODE>` (lưu `telegram_links`, gửi ảnh VietQR + nội dung `NUVIO <CODE>` + nút `[🔄 Kiểm tra trạng thái]`), `/status <CODE>`.
  - **Quản trị Admin (`from.id == ADMIN_TELEGRAM_USER_ID`)**:
    - `/unlock <CODE> [note]` — kích hoạt thủ công tức thì.
    - `/revoke <CODE> [reason]` — thu hồi quyền & tăng `rev`.
    - `/check <CODE>` — xem trạng thái + lịch sử giao dịch gần nhất.
    - `/pending` — liệt kê các giao dịch thiếu tiền / chưa khớp mã gần nhất.
    - `/stats` — thống kê tổng thiết bị đã mở khóa & tổng tiền donate.
    - Inline callback buttons: `approve:<event_id>` (duyệt nhanh `UNDERPAID`), `revoke:<device_code>`.
    - Fallback tự parse tin nhắn ngân hàng nếu Admin dán/forward thủ công vào Bot.
- **`T3.2`**: Viết `src/bot/poller.rs` chạy vòng lặp Long Polling song song với `axum::serve` trong `src/main.rs` bằng `tokio::select!` + graceful shutdown (`Ctrl+C` / `SIGTERM`) và exponential backoff khi mất kết nối tạm thời tới Telegram.
- **`T3.3`**: Tạo gói vận hành sẵn sàng chạy 24/7:
  - `Dockerfile` (multi-stage `rust:1-bookworm` → `debian:bookworm-slim` ~25 MB, non-root user, healthcheck)
  - `docker-compose.yml` (mount `./data:/app/data`, `restart: unless-stopped`, nạp `.env`)
  - `deploy/bot-active.service` (`systemd` service cho Linux VPS — không cần PM2/Node)
  - `deploy/nginx.conf` (mẫu Reverse Proxy HTTPS + Let's Encrypt) & `README.md` (hướng dẫn build/chạy trên Windows, VPS Linux, Docker, Tunnel).

### Phase 4 — Thêm cơ chế gửi trực tiếp `BOT_ACTIVE` vào `f:\MyGithub\sent-notify`
- **Owner**: `android-sent-notify-specialist`
- **`T4.1`**: Mở rộng `core/TransferModels.kt`:
  - Thêm `ChannelType.BOT_ACTIVE`.
  - Thêm `ActivationCodeMatch(val normalizedCode: String, val rawMatch: String)` và các trường cấu hình Bot Active vào `RoutingConfig` (`botActiveEnabled`, `botActiveUrl`, `botActiveSecret`, `botActiveOnlyWithCode`, `botActiveMinAmount`).
- **`T4.2`**: Tạo `core/ActivationCodeExtractor.kt` tách & chuẩn hóa mã `NV-XXXX-XXXX` (Crockford Base32, ưu tiên tìm trong `transfer.content`, sau đó quét toàn bộ `message`).
- **`T4.3`**: Cập nhật `core/NotificationRouter.kt` & `NotificationSenderApp.kt`:
  - Lưu/cache in-memory cấu hình `BOT_ACTIVE` trong `NotificationSenderApp` (`KEY_BOT_ACTIVE_*`).
  - Thêm `buildBotActivePayloadJson(data, transfer, codeMatch)`.
  - Cập nhật `resolveTargets(...)` nhận thêm `botTransfer: TransferInfo` tách biệt (được `TransferDetector.detect` phân tích với `DirectionFilter.IN_ONLY` + `botActiveMinAmount`, **độc lập hoàn toàn với bộ lọc từ khóa/regex của Cloudflare Workers**) để xuất `DispatchTarget(ChannelType.BOT_ACTIVE, ...)` gửi song song cùng GAS & CF.
- **`T4.4`**: Cập nhật `NotificationListenerService.kt`, `MainActivity.kt`, `res/layout/activity_main.xml` & `res/values/strings.xml`:
  - Parse `result` từ response JSON của `bot-active` để ghi log trực quan (`📤 [BOT] MB Bank (+50,000 VND | NV-8K4P-9M2X -> ACTIVATED) • 18ms`).
  - Thêm Card **"🤖 Bot Active (Kích hoạt Donate trực tiếp)"** ngay trong `activity_main.xml` gồm: Switch bật/tắt, ô URL `bot-active` (`/v1/activate/transfer`), ô Secret (`X-Webhook-Secret`), ô số tiền tối thiểu tùy chọn, Switch **"Chỉ gửi khi có mã NV-XXXX-XXXX"**, nút **Lưu cấu hình** và nút **🧪 Test kích hoạt mẫu**.

### Phase 5 — Tầng Bản quyền Ngoại tuyến Ed25519 trên `f:\MyGithub\NuvioTV-Fast`
- **Owner**: `android-core-specialist`
- **`T5.1`**: Thêm `net.i2p.crypto:eddsa:0.3.0` vào `gradle/libs.versions.toml` & `app/build.gradle.kts`; thêm các `BuildConfig` fields (`FEATURE_DONATE_UNLOCK_ENABLED` = `true` trên `full`, `false` trên `playstore`; `DONATE_API_BASE_URL`; `DONATE_LICENSE_PUBLIC_KEY_B64`; `DONATE_TELEGRAM_BOT_USERNAME`).
- **`T5.2`**: Tạo gói `com.nuvio.tv.core.donate`:
  - `DeviceLicenseIdProvider.kt` (sinh `NV8K4P9M2X` & định dạng `NV-8K4P-9M2X`).
  - `Ed25519LicenseVerifier.kt` (xác thực chữ ký Ed25519 trên API 24–36 bằng raw 32-byte Public Key + parse Canonical v1 + khớp `deviceCode` & `expiresAt`).
  - `DonateLicenseDataStore.kt` (DataStore lưu `canonical` + `signature_b64` + mirror nhanh `SharedPreferences("donate_license_fast")`).
  - `DonateLicenseApi.kt` (OkHttp/Retrofit gọi `GET /v1/license/status` về server Rust `bot-active`, timeout 8s).
  - `DonateEntitlementRepository.kt` (`@Singleton`, `StateFlow<DonateEntitlementState>`, tự verify offline lúc khởi động, refresh định kỳ 24h, `refreshNow()` phục vụ polling 4s).

### Phase 6 — Giao diện TV, Khóa 3 Hiệu ứng Mới & Bảo vệ Chặt trong `f:\MyGithub\NuvioTV-Fast`
- **Owner**: `android-ui-specialist`
- **`T6.1`**: Thêm `val AppIconOption.requiresDonateUnlock: Boolean` (`CRYSTAL`, `CRYSTAL_GOLD`, `GOLD_ECLIPSE` = `true`) và chặn chọn trong `AppIconManager.select(option)` khi `FEATURE_DONATE_UNLOCK_ENABLED && option.requiresDonateUnlock && !isUnlocked`.
- **`T6.2`**: Cập nhật `AppIconPicker.kt` hiển thị huy hiệu khóa vàng **🔒 Donate** trên 3 thẻ hiệu ứng khi chưa mở khóa (giữ nguyên preview shimmer lấp lánh).
- **`T6.3`**: Tạo `DonateUnlockDialog.kt` (sử dụng `NuvioDialog` + `QrCodeGenerator` có sẵn):
  - Bố cục 2 cột tối ưu D-pad TV: bên trái là QR to rõ (tab chuyển **`VietQR Ngân hàng`** ↔ **`Telegram Bot`**), bên phải là mã **`NV-8K4P-9M2X`**, nội dung chuyển khoản **`NUVIO NV8K4P9M2X`**, trạng thái tự động kiểm tra mỗi **4 giây**, nút **`🔄 Kiểm tra ngay`** và **`Đóng`**.
  - Tự động chuyển sang **`✅ Đã mở khóa trọn bộ hiệu ứng!`** ngay khi `bot-active` trả về chữ ký Ed25519 hợp lệ.
- **`T6.4`**: Nối vào `ThemeSettingsViewModel.kt`, `ThemeSettingsScreen.kt` (đánh dấu `[CUSTOM-HOOK: DONATE-UNLOCK]`), bổ sung chuỗi EN/VI (`strings.xml`, `values-vi/strings.xml`), thêm nút giả lập `LOCKED/UNLOCKED` trong Debug Settings (`IS_DEBUG_BUILD`), và xử lý fallback về `AppIconOption.ORIGINAL` khi nhận chữ ký `REVOKED` hợp lệ.

### Phase 7 — Kiểm chứng Tự động & Thực chiến 3 Thiết bị (Verification)
- **Owner**: `qa-verification-specialist`
- **`T7.1`**: Bộ test Rust `bot-active` (`cargo test` + `cargo clippy -- -D warnings`): test SQLite in-memory, `ed25519-dalek` sign/verify, parser `NV-XXXX-XXXX`, `axum` integration test (`tower::ServiceExt::oneshot`) cho `/health`, `/v1/activate/transfer` (valid / duplicate / underpaid / wrong secret / outgoing), `/v1/license/status`, và mock `TelegramMessenger` cho các lệnh Admin/Donor.
- **`T7.2`**: Bộ test `sent-notify` (JUnit): thêm `ActivationCodeExtractorTest`, mở rộng `NotificationRouterTest` kiểm tra tách biệt bộ lọc CF vs `BOT_ACTIVE` và gửi song song 3 kênh (`GAS` + `CF` + `BOT_ACTIVE`), chạy `.\gradlew.bat testDebugUnitTest assembleDebug`.
- **`T7.3`**: Bộ test `NuvioTV-Fast` (JUnit): `DeviceLicenseIdProviderTest`, `Ed25519LicenseVerifierTest` (xác thực đúng vector sinh bởi `bot-active keygen` của Rust!), `DonateEntitlementRepositoryTest` (offline hold, tampered cache reject, signed revoke), cập nhật `CrystalSplashAndIconTest`; verify cả `full` và `playstore` flavor.

---

## 6. Phân công Chuyên gia (Surgical Task Distribution)

| Phase | Specialist Role | Repository & Tệp trọng tâm | Task IDs |
|---|---|---|---|
| Phase 1 | Rust Security & Crypto Architect | `bot-active/Cargo.toml`, `src/cli.rs`, `NuvioTV-Fast/fork-defaults.properties` | `T1.1`–`T1.2` |
| Phase 2 | Rust Backend Engineer | `bot-active/src/{config,crypto,parser,service,http}.rs`, `src/db/*` | `T2.1`–`T2.4` |
| Phase 3 | Rust Telegram Bot & DevOps Engineer | `bot-active/src/bot/*`, `Dockerfile`, `docker-compose.yml`, `deploy/*` | `T3.1`–`T3.3` |
| Phase 4 | Android `sent-notify` Engineer | `sent-notify/app/src/main/java/com/notification/sender/{core,MainActivity,NotificationListenerService,NotificationSenderApp}.kt` | `T4.1`–`T4.4` |
| Phase 5 | Android Core (`NuvioTV`) Engineer | `NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/donate/*`, `app/build.gradle.kts` | `T5.1`–`T5.2` |
| Phase 6 | Android TV UI Engineer | `AppIconOption.kt`, `AppIconManager.kt`, `AppIconPicker.kt`, `DonateUnlockDialog.kt`, `ThemeSettings*` | `T6.1`–`T6.4` |
| Phase 7 | QA & Cross-Repo Inspector | `bot-active/tests/*`, `sent-notify/app/src/test/*`, `NuvioTV-Fast/app/src/test/*` | `T7.1`–`T7.3` |

---

## 7. Kế hoạch Kiểm chứng (Verification Plan)

### A. Kiểm chứng tự động (Automated)
1. **`bot-active` (Rust)**: `cd f:\MyGithub\bot-active && cargo test && cargo clippy --all-targets -- -D warnings && cargo build --release`.
2. **`sent-notify`**: `cd f:\MyGithub\sent-notify && .\gradlew.bat testDebugUnitTest assembleDebug` — pass 100% test cũ + test mới cho `BOT_ACTIVE`.
3. **`NuvioTV-Fast`**:
   - `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.donate.*" --tests "com.nuvio.tv.ui.components.CrystalSplashAndIconTest"`
   - `.\gradlew.bat :app:processFullDebugResources :app:processPlaystoreDebugResources :app:compilePlaystoreDebugKotlin`

### B. Kiểm chứng thủ công End-to-End (3 Thiết bị thực tế)
1. **Khởi chạy `bot-active`**: chạy `cargo run -- keygen` lấy cặp khóa Ed25519, điền `.env`, chạy `docker compose up -d` (hoặc `target\release\bot-active.exe`), kiểm tra `GET /health` trả `200 OK` và nhắn `/stats` tới Bot Telegram thấy phản hồi.
2. **Cấu hình `sent-notify` trên ĐT Admin**: mở app → bật Card **Bot Active** → nhập URL `https://<domain>/v1/activate/transfer` + Secret → bấm **🧪 Test kích hoạt mẫu** → xác nhận log hiện `[BOT] ... -> ACTIVATED` và Telegram Admin nhận ngay biên lai test.
3. **Thử chuyển khoản thật từ TV**:
   - Mở `NuvioTV-Fast` → chọn **Nhật thực Hoàng Kim** → hiện `DonateUnlockDialog` với VietQR & mã `NV-XXXX-XXXX`.
   - Quét VietQR chuyển khoản đúng mức tối thiểu → trong **2–5 giây**:
     1. `sent-notify` bắt thông báo ngân hàng & gửi thẳng tới `bot-active`.
     2. `bot-active` (Rust) ghi SQLite, ký `ed25519-dalek`, trả `ACTIVATED` về `sent-notify` và bắn biên lai về Telegram.
     3. TV tự động chuyển sang **`✅ Đã mở khóa trọn bộ hiệu ứng!`** và áp dụng ngay.
   - Ngắt Wi-Fi trên TV, thoát hẳn app và mở lại → xác nhận vẫn mở khóa và phát splash mượt ngoại tuyến.
   - Gửi `/revoke NV-XXXX-XXXX` trên Telegram → bật lại Wi-Fi trên TV → xác nhận thu hồi sạch; gửi `/unlock NV-XXXX-XXXX` → xác nhận mở lại ngay.
