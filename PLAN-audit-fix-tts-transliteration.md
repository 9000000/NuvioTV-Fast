# Kế Hoạch Kiểm Toán & Nâng Cấp Cơ Chế Phiên Âm TTS (Anh → Việt)

> [!IMPORTANT]
> **Mục tiêu cốt lõi**: Kiểm tra toàn diện và khắc phục triệt để **15 lỗ hổng thực tế** đã phát hiện trong toàn bộ hệ thống phiên âm phụ đề offline (`EnglishToVietnameseTransliterator`, `TtsPhoneticDictionary`, `tts_en_vi_dict.tsv`, `SubtitleTtsCoordinator` và bộ Unit Test), đảm bảo:
> 1. **An toàn tuyệt đối cho tiếng Việt** (bao gồm phụ đề có dấu, không dấu, và đặc biệt phụ đề **VIẾT HOA TOÀN BỘ**).
> 2. **100% đầu ra tuân thủ ngữ âm học tiếng Việt** để giọng Google TTS Offline (`vi-VN`) đọc tự nhiên, trôi chảy, không vấp âm, không đánh vần nhầm.
> 3. **Độ trễ bằng 0 (Zero-Latency)** trên Main Thread, không cấp phát dư thừa mỗi cue, không làm mất cấu hình/tính năng sẵn có.

---

## 1. Kết Quả Khảo Sát & Kiểm Toán Hiện Trạng (Discovery & Terrain Analysis)

### 1.1. Bản đồ thành phần hiện có
- **Từ điển phiên âm**: [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv) (`1.065` dòng: `895` từ đơn, `165` cụm từ, `0` dòng lỗi cú pháp).
- **Bộ nạp & cache từ điển**: [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt).
- **Động cơ phiên âm**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt).
- **Điều phối TTS & ước lượng tốc độ**: [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt), [SubtitleTtsModels.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsModels.kt), [SubtitleTtsTextCleaner.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsTextCleaner.kt), [SubtitleTtsTimingCalculator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsTimingCalculator.kt).
- **Cài đặt & Giao diện**: [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt), [SubtitleTtsOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleTtsOverlay.kt), [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt).
- **Kiểm thử hiện tại**: [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt) (hiện chạy PASS trên `:app:testFullDebugUnitTest`, nhưng bỏ lọt nhiều lỗi nghiêm trọng dưới đây).

### 1.2. Tổng hợp 15 lỗ hổng đã xác minh bằng phân tích mã nguồn & mô phỏng thực tế

| Mã | Mức độ | Vị trí | Mô tả lỗi & Bằng chứng đầu vào → đầu ra bị hỏng |
|---|---|---|---|
| **AUD-01** | **Rất cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L234-L237) | **Phá hỏng phụ đề tiếng Việt VIẾT HOA toàn bộ & tên riêng viết HOA**: Mọi token HOA 2–6 chữ cái ASCII ngoài `VIETNAMESE_STOP_WORDS` bị đánh vần từng chữ cái. VD: `"XIN CHÀO CÁC BẠN!"` → `"ích ai en CHÀO CÁC BẠN!"`, `"PHIM HÀNH ĐỘNG MỸ"` → `"pi hát ai em HÀNH ĐỘNG MỸ"`, `"ANH TRAI"` → `"ANH ti a rờ ây ai"`, `"COVID-19"` → `"xi ô vi ai đi-19"`, `"MORGAN"` → `"em ô a rờ giê ây en"`. |
| **AUD-02** | **Rất cao** | [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt#L47-L52) | **6 mục từ đơn chứa `-` / `.` bị vô hiệu hóa 100% (Dead Entries)**: Vì tách bằng `WHITESPACE_REGEX` ra 1 token nên bị đưa vào `words`, trong khi `TOKEN_REGEX` tách tại `-` và `.` nên không bao giờ khớp. VD: `"Spider-Man"` → `"Spidơ-Man"`, `"Wi-Fi"` → `"Wi-Fi"`, `"Middle-Earth"` → `"Middle-Irth"`, `"Obi-Wan"` → `"Obi-Uan"`, `"Feyd-Rautha"` → `"Phâyd-Rautha"`, `"K.O"` → `"K.O"`. |
| **AUD-03** | **Rất cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L34), [L216-L218](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L216-L218) | **Lỗi dấu nháy cong (`’`), dấu nháy đơn trích dẫn (`'...'`) & `'S` viết hoa**: `TOKEN_REGEX` không chứa `’` (làm `endsWith("’s")` thành dead code: `"John’s"` → `"Giôn’s"`, `"You’re welcome"` → `"Iau’re oen căm"`, `"King’s Landing"` trượt khớp); ngược lại `'` ở biên bị dính vào từ (`"'Tony Stark'"`, `"'Thanos'"` trượt phiên âm 100%); `"JOHN'S"` bị trượt vì phân biệt hoa thường. |
| **AUD-04** | **Rất cao** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L962), [L981](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L981) | **Từ viết tắt không phân biệt hoa/thường phá nghĩa câu**: `who -> uốc hắt ô` (vừa sai cách đọc WHO, vừa biến `"Doctor Who"` → `"Đốc tơ uốc hắt ô"`!); `us -> iu ét` (biến `"Help us"` → `"hép iu ét"`!). Tương tự với các mã 2–3 ký tự nhạy cảm (`ar`, `hr`, `id`, `mc`, `pc`, `pr`, `uk`, `vr`, `wu`). |
| **AUD-05** | **Cao** | [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L370-L376) | **Nhận diện `isVietnameseTarget` sai cả hai chiều**: Dùng toán tử `||` giữa `preferredLanguageCode` và `voiceName`. Khi `preferredLanguage = "vi"` nhưng người dùng chọn giọng tiếng Anh (`en-us-...`), vẫn phiên âm sang tiếng Việt rồi đưa giọng Anh đọc; ngược lại khi `preferredLanguage = "en"` (mặc định của `PlayerSettingsDataStore`) + `voiceName = null` nhưng máy đang dùng giọng `vi-vn-...` (`engine.activeVoiceName`), phiên âm bị bỏ qua hoàn toàn. |
| **AUD-06** | **Cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L105-L116), [L279-L319](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L279-L319) | **Rule-based fallback không tách âm tiết & tạo chuỗi không đọc được**: Tên ngoài từ điển bị ghép thành khối phụ âm ngoại lai mà Google `vi-VN` đọc vấp/lỗi: `"Fitzgerald"` → `"Phitdgơald"`, `"Hofstadter"` → `"Hophstadtơ"`, `"Wolowitz"` → `"Uolâuitd"`, `"Zyxwulf"` → `"Dixuulph"`, `"Force"` → `"Phoc"`. Ngoài ra quy tắc `ar/er/ir/or/ur` xóa nhầm âm `r` đứng trước nguyên âm (`"Derek"` → `"Dơek"`, `"Fury"` → `"Phơi"`, `"Faraday"` → `"Phaaday"`). |
| **AUD-07** | **Cao** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L1-L1065) | **47 mục trong từ điển vi phạm ngữ âm tiếng Việt**: `3` mục dính âm tiết không dấu cách (`Crítxtin`, `crítxtồ`, `pítxtôn`); `12` mục còn chữ `z` (`A lếch zan đơ`, `xi zừn`, `Hai zừn bớc`...); `9` mục phụ âm cuối ngoại lai (`Cler`, `Xtâyts`, `Xpâyts`, `phel`, `muv`, `naiph`, `laiph`); `23` mục tổ hợp nguyên âm/vần phi tiếng Việt (`hát ooe`, `Uyu xơn`, `Gaa ra`, `sôu giơ`, `clôu`, `nait`, `phait`, `thaim`, `Xaun`, `Taun`, `ri dium`, `Y u gi`). |
| **AUD-08** | **Cao** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L124), [L162](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L162), [L464](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L464), [L805](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L805), [L837](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L837), [L998](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L998), [L1059](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L1059) | **Nhiều mục phiên âm sai thực tế hoặc tạo từ phản cảm**: `fast food -> phát phuýt`, `congratulations -> công goát chu lây sừn`, `luke -> Lục`, `brook -> Búc`, `idol -> ai đần`, `gordon -> Go đần`, `london -> Lăn đần`, `marcus -> Mác cút`, `baines -> Bây nơ`, `shanks -> Sanh`, `bus -> bớt`, `live -> líp`, `fan -> phen`, `rna -> a ren nây`, `eur -> i u a`. |
| **AUD-09** | **Trung bình** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L89-L94), [L318](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L318) | **Biến nhầm từ tiếng Việt hợp lệ chứa `oo` & ép viết hoa**: `"boong tàu"` → `"Bung tàu"`, `"cái xoong"` → `"cái Xung"` vì `"oo"` nằm trong `ENGLISH_ONLY_CLUSTERS` và hàm fallback luôn ép `titlecase` kể cả từ thường. |
| **AUD-10** | **Trung bình** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L152) | **Bỏ sót URL / Email nằm giữa câu**: Chỉ kiểm tra `text.startsWith("http://")`. Câu như `"Truy cập https://example.com/Spider-Man"` → `"https://Exampl.com/Spidơ-Man"`, `"vào www.nuvio.tv"` → `"Uuu.nuvio.ti vi"`. |
| **AUD-11** | **Trung bình** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L93), [L498](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L498), [L730](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L730), [L816](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L816), [L934](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L934) | **Trộn lẫn dịch nghĩa vào phiên âm & 13 cặp bất nhất cụm từ/từ đơn**: `prince -> Hoàng tử`, `tower -> tháp`, `kiss -> hôn`, `hug -> ôm`, `gotham city -> Thành phố Gô tham` gây lặp nghĩa (`"Hoàng tử Hoàng tử"`, `"Tháp Avengers tháp"`, `"thành phố Thành phố Gô tham"`). 13 cụm từ lệch với từ đơn (`thomas shelby: Tô mát` vs `thomas: Tho mát`, `middle-earth: Trung Địa` vs `middle earth: Mi đờ ợt`...). |
| **AUD-12** | **Trung bình** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L1-L1065) | **181 mục chứa cụm phụ âm đầu ngoại lai chưa nhất quán** (`xt-`, `xp-`, `xc-`, `xn-`, `xcr-`, `xtr-`, `phr-`, `phl-`, `đr-`...): Một số mục đã tách âm tiếng Việt (`krypton -> Cờ ríp tơn`, `score -> Xờ co`, `bridge -> bờ rích`, `floor -> Phờ lo`), nhưng phần lớn vẫn giữ cụm ngoại lai (`Xtác`, `Xpai`, `Xcrây`, `Xcát`, `Xnếp`) dễ khiến Google `vi-VN` nuốt âm hoặc vấp. |
| **AUD-13** | **Trung bình** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L157), [L182-L186](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L182-L186), [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt#L43) | **Rủi ro lệch chỉ số Unicode & Locale hệ thống**: `TtsPhoneticDictionary.kt:43` gọi `.lowercase()` không truyền `Locale.ROOT`; `transliterate()` cấp phát `lowerText` mỗi cue và dùng chung offset với `text` (dễ lệch nếu gặp ký tự đổi độ dài khi lowercase như `İ`). |
| **AUD-14** | **Trung bình** | [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L260-L298), [L320-L352](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L320-L352), [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt#L29), [L102-L110](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt#L102-L110) | **Cold-start chặn Main Thread & cache vĩnh viễn khi lỗi đọc**: Bật TTS hoặc bật công tắc phiên âm giữa phim (hay bấm Nghe thử trong Cài đặt) không gọi `preloadAsync()`, gây đọc/parse đồng bộ TSV trên Main Thread (và nguy cơ priority inversion với thread `MIN_PRIORITY`); nếu `assets.open` lỗi tạm thời sẽ cache từ điển rỗng suốt phiên chạy. |
| **AUD-15** | **Thấp–TB** | [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt#L127-L145), [L203-L214](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt#L203-L214) | **Điểm mù trong bộ kiểm thử**: `dictionaryMatchWinsOverVietnameseStopWordList()` test `"Cho"` / `"đi song"` nhưng cả 2 khóa đều không có trong từ điển; test fallback chấp nhận chuỗi lỗi `"Dixuulph"`; thiếu hoàn toàn test toàn vẹn ngữ âm cho toàn bộ file `tts_en_vi_dict.tsv` và test `isVietnameseTarget` trong `SubtitleTtsCoordinator`. |

---

## 2. Phân Tích Rủi Ro & Điểm Cần Thống Nhất Trước Khi Thực Thi

> [!WARNING]
> **Rủi ro hồi quy trên phụ đề tiếng Việt & tốc độ khung hình TV**:
> 1. **Chặn nhầm tiếng Việt vs bỏ sót tiếng Anh**: Mọi thay đổi ở tầng tokenizer, ALL-CAPS acronym và rule-based fallback đều có nguy cơ tạo false-positive mới trên tiếng Việt không dấu hoặc viết hoa. Bắt buộc phải chạy bộ test hồi quy rộng (câu tiếng Việt có dấu, không dấu, viết HOA toàn bộ, tên người Việt, từ mượn có `oo`).
> 2. **Giữ vững ngân sách hiệu năng `< 1 ms / cue`**: Tuyệt đối không dùng regex biên dịch động theo từng cue hoặc cấp phát cấu trúc nặng trong vòng lặp `transliterate()`. Phải giữ benchmark `500` lần gọi `< 500 ms` (mục tiêu `< 150 ms`).

> [!IMPORTANT]
> **2 quyết định phong cách phát âm khuyến nghị (bạn có thể điều chỉnh trước khi chạy `/create`)**:
> 1. **Xử lý cụm phụ âm đầu ngoại lai trong từ điển (`Xtác`, `Xpai`, `Xcát`, `Xcrây`, `Phrét`, `Đra`)**:
>    - *Khuyến nghị*: Chuyển các cụm **Google `vi-VN` hay đọc sai/nuốt âm** (`xt-`, `xp-`, `xc-`, `xn-`, `xm-`, `xl-`, `xk-`, `xcr-`, `xtr-`, `đr-`, `phr-`, `phl-`, `ski`) sang âm tiết tiếng Việt chuẩn ngắn gọn (ví dụ `Xờ tác` / `Tác`, `Xờ pai`, `Cờ rít`, `Phờ rét`, `Đờ ra` — đồng bộ với cách viết sẵn của `krypton -> Cờ ríp tơn`, `score -> Xờ co`, `bridge -> bờ rích`, `floor -> Phờ lo`), sau đó kiểm nghe thực tế trên Google `vi-VN`.
>    - *Phương án thay thế*: Giữ nguyên `Br/Cr/Gr/Pr/Cl/Bl/Pl` và chỉ sửa nhóm `Xt/Xp/Xc/Xn/Xcr/Xtr/Đr/Phr/Phl` + 47 lỗi vần/dính âm tiết/`z`.
> 2. **Xử lý các mục dịch nghĩa trong từ điển (`prince`, `tower`, `kiss`, `hug`, `gotham city`, `middle-earth`)**:
>    - *Khuyến nghị*: Chuyển sang **thuần phiên âm** (`prince -> prin`, `tower -> tao ơ`, `kiss -> kít`, `hug -> hắc`, `gotham city -> Gô tham xi ti`, `middle-earth -> Mi đờ ớt`) để không bao giờ bị lặp nghĩa (`"Hoàng tử Hoàng tử"`, `"Tháp Avengers tháp"`), chỉ giữ cách đọc Hán-Việt tự nhiên cho họ Hoa (`zhao -> Triệu`, `zhou -> Châu`).

---

## 3. Kiến Trúc Đích & Chuỗi Phụ Thuộc (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Chuẩn hóa TtsPhoneticDictionary<br/>Hỗ trợ khóa chứa '-' / '.', cột cờ Case, Locale.ROOT"] --> P2["Phase 2: Nâng cấp Transliterator Core<br/>Tokenizer, ALL-CAPS Guard, URL/Email, regionMatches"]
    P2 --> P3["Phase 3: Thiết kế lại Rule-Based G2P<br/>Tách âm tiết VN, sửa intervocalic 'r'"]
    P1 --> P4["Phase 4: Kiểm toán & Làm sạch tts_en_vi_dict.tsv<br/>Sửa 47 lỗi vần, xóa dịch nghĩa, đồng bộ 13 cụm từ"]
    P3 --> P5["Phase 5: Sửa Coordinator & Preload<br/>isVietnameseTarget chính xác, loại bỏ Main-Thread I/O"]
    P4 --> P6["Phase 6: Bộ Kiểm Thử Toàn Diện & Nghiệm Thu<br/>Dictionary Linter Test, Stress Tests, Benchmark"]
    P5 --> P6
```

---

## 4. Lộ Trình Triển Khai Chi Tiết Theo Từng Phase

### Phase 1: Nâng cấp `TtsPhoneticDictionary` (Lập chỉ mục & Cờ phân biệt hoa/thường)
- **Tệp tác động**: [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt)
- **Thay đổi chiến lược**:
  1. **Mở rộng định dạng TSV tương thích ngược** (`key<TAB>phonetic[<TAB>case_rule]`):
     - Hỗ trợ cột thứ 3 tùy chọn (`any` mặc định, `upper` chỉ khớp chữ HOA toàn bộ như `US`, `WHO`, `UK`, `AR`, `HR`, `ID`, `PR`, `VR`, `PC`, `MC`; `title` chỉ khớp khi viết hoa chữ cái đầu như `Chen`, `Don`, `Mia`, `Sam`, `Wu`).
     - Thay thế hoàn toàn hằng số `AMBIGUOUS_VIETNAMESE_KEYS` hardcode rời rạc bằng 1 nguồn chân lý duy nhất ngay trong `tts_en_vi_dict.tsv`.
  2. **Sửa lỗi 6 mục từ chết có dấu `-` / `.`**:
     - Trong `parseFromInputStream`, thay điều kiện `if (tokens.size > 1)` bằng kiểm tra `isCompositeKey(key)`: bất kỳ khóa nào có khoảng trắng HOẶC ký tự ngăn cách không thuộc `[a-z0-9']` (như `-`, `.`, `&`, `/`) đều được lập chỉ mục vào `phrasesByFirstWord` (chuẩn hóa `’` → `'`).
     - Dùng chung helper lấy từ đầu tiên khớp 100% với tokenizer của `EnglishToVietnameseTransliterator`.
  3. **An toàn Locale & Cache**:
     - Thay `.lowercase()` bằng `.lowercase(Locale.ROOT)` tại dòng 43.
     - Không cache kết quả rỗng khi `assets.open(...)` gặp lỗi ngoại lệ; nâng ưu tiên thread preload từ `Thread.MIN_PRIORITY` lên `Thread.NORM_PRIORITY - 1` để triệt tiêu priority inversion khi Main Thread cần đọc sớm.

### Phase 2: Sửa lỗi lõi Tokenizer, ALL-CAPS Guard, Sở hữu cách & URL/Email
- **Tệp tác động**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)
- **Thay đổi chiến lược**:
  1. **Tokenizer chuẩn cho nháy đơn & nháy cong**:
     - Đổi `TOKEN_REGEX` sao cho dấu nháy đơn `'` và nháy cong `’` chỉ được gộp khi nằm **bên trong** từ (ví dụ `O'Conner`, `John's`, `John’s`, `You're`, `King’s`), không bao giờ nuốt nháy mở/đóng bao quanh từ (`'Tony Stark'`, `'Thanos'`, `‘New York’`).
     - Xử lý sở hữu cách không phân biệt hoa thường (`'s` / `'S` / `’s` / `’S`) cho cả từ đơn (`JOHN'S`, `John’s`) lẫn cụm từ (`Tony Stark's`, `John Wick’s`).
  2. **Bảo vệ URL & Email ở mọi vị trí trong câu**:
     - Bỏ qua các span khớp `https?://\S+`, `www\.\S+` và email `\S+@\S+\.\S+` ngay trong luồng quét (thay vì chỉ check `text.startsWith("http")`), giữ nguyên toàn bộ nội dung còn lại của câu.
  3. **Khớp cụm từ an toàn Unicode & không cấp phát `lowerText`**:
     - Thay `lowerText.startsWith(...)` bằng hàm so khớp trực tiếp trên `text` (`matchesPhraseAt(text, matchStart, candidate.rawKey)`) xử lý không phân biệt hoa thường (`Locale.ROOT`), coi `’` tương đương `'`, và cho phép nhiều khoảng trắng liên tiếp khớp 1 dấu cách trong `rawKey` — vừa triệt tiêu cấp phát `lowerText` vừa loại bỏ hoàn toàn nguy cơ lệch chỉ số Unicode.
  4. **Cơ chế ALL-CAPS Acronym Guard (chấm dứt đánh vần nhầm tiếng Việt viết HOA)**:
     - Nhận diện ngữ cảnh câu viết HOA toàn bộ (`isAllCapsSentence`: câu có ≥ 2 từ chữ cái và gần như toàn bộ chữ cái đều viết HOA).
     - Khi gặp token HOA 2–6 chữ cái ngoài từ điển:
       - Nếu `isAllCapsSentence == true`: **không đánh vần tự động** theo kiểu acronym (trừ trường hợp toàn phụ âm ngoại lai rõ rệt như `KGB`, `BBC`, `CNN`, `NHK`, `MTV`, `HDR`, `SDR`, `DTS`, `MPV`, `VPN`, `DNS`, `SSL`, `SDK`, `BTC`, `VNĐ` hoặc đã khai báo trong từ điển với cờ `upper`).
       - Kể cả trong câu thường: chặn đánh vần những từ khớp cấu trúc âm tiết tiếng Việt (`XIN`, `PHIM`, `TRAI`, `THEO`, `QUAN`, `TIN`, `MANG`, `CHIA`, `LOI`, `CONG`, `THAN`, `NHAN`...) hoặc từ tiếng Anh phát âm được thành âm tiết dài ≥ 4 chữ cái có nguyên âm (`MORGAN`, `CARL`, `RICK`, `COVID`, `IMAX`, `DOLBY`, `ATMOS` — chuyển sang luồng tên riêng thay vì đánh vần!).
  5. **Bảo vệ từ tiếng Việt chứa `oo` & giữ nguyên hoa/thường**:
     - Bổ sung từ tiếng Việt có `oo` (`xoong`, `boong`, `soong`, `mooc`, `cooc`) vào danh sách loại trừ hoặc chặn fallback rule-based cho từ thường khớp cấu trúc tiếng Việt; giữ kiểu chữ hoa/thường theo token gốc.

### Phase 3: Thiết kế lại Rule-Based Fallback G2P (`applyRuleBasedPhonetics`)
- **Tệp tác động**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)
- **Thay đổi chiến lược**:
  1. **Sửa lỗi intervocalic `r`**: Chỉ áp dụng rút gọn `ar/er/ir/or/ur` khi đứng cuối từ hoặc trước phụ âm; khi sau `r` là nguyên âm (VD `Faraday`, `Derek`, `Fury`, `Jorah`, `Meredith`) phải giữ `r` làm phụ âm đầu của âm tiết kế tiếp.
  2. **Quy tắc ngữ cảnh đầy đủ hơn**:
     - `c` trước `e/i/y` → `x`, còn lại → `c`/`k`; `qu` → `qu`; `x` cuối → `ích`/`c`; `ck` → `c`; `dge/ge/gi` → `gi`; hậu tố `-tion/-sion` → `sần`, `-ture` → `chơ`, `-ble/-ple/-tle/-dle/-fle/-gle/-kle` → `bồ/pồ/tồ/đồ/phồ/gồ/cồ`.
     - Chặn biến dạng từ tiếng Anh ngắn khi bị trượt từ điển.
  3. **Tách âm tiết hợp lệ ngữ âm tiếng Việt (Vietnamese Syllabification)**:
     - Chia từ dài thành các âm tiết ngắn cách nhau bằng khoảng trắng (mỗi âm tiết tuân thủ mẫu `Phụ âm đầu VN + Vần nguyên âm VN + Phụ âm cuối VN ∈ {c, ch, m, n, ng, nh, p, t, ∅}`).
     - Hậu xử lý loại bỏ tổ hợp phụ âm không đọc được (`tdg`, `phst`, `ld`, `lph`, `nd` ở cuối âm tiết) và ký tự ngoại lai (`f`, `j`, `w`, `z`), đảm bảo `Fitzgerald`, `Hofstadter`, `Wolowitz`, `Sheldon`, `Stannis`, `Galadriel`, `Zyxwulf` đều tách thành âm tiết tiếng Việt trơn tru mà Google `vi-VN` đọc được ngay và `SubtitleTtsTimingCalculator` ước lượng đúng thời lượng.

### Phase 4: Kiểm toán & Chuẩn hóa Dữ liệu Từ điển (`tts_en_vi_dict.tsv`)
- **Tệp tác động**: [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv)
- **Thay đổi chiến lược**:
  1. **Sửa 47 mục vi phạm ngữ âm tiếng Việt**:
     - Tách `3` mục dính âm tiết (`christine`, `crystal`, `pistol`).
     - Thay toàn bộ `z` trong `12` mục sang `d`/`x` chuẩn tiếng Việt (`A lếch xan đơ`, `Ê li da bét`, `xi dừn`, `Xu dần`, `Hai dần bớc`...).
     - Chuẩn hóa `9` mục phụ âm cuối ngoại lai (`cler`, `Xtâyts`, `Xpâyts`, `phel`, `muv`, `naiph`, `laiph`) và `23` mục vần không tồn tại trong tiếng Việt (`ooe`, `Uyu`, `Gaa`, `sôu`, `clôu`, `nait`, `phait`, `lait`, `Oait`, `Rait`, `troit`, `thaim`, `Taim`, `Praim`, `Xaun`, `Taun`, `main`, `dium`, `Y u gi`).
  2. **Sửa các mục phiên âm sai / phản cảm**:
     - `fast food -> phát phút`, `congratulations -> côn gờ rát chu lây sừn`, `who -> vê kép hát ô	upper`, `luke -> Lúc`, `brook -> Bờ rúc`, `idol -> ai đồ`, `gordon -> Go đơn`, `london -> Luân Đôn`, `marcus -> Mác cớt`, `baines -> Bên`, `shanks -> Săng`, `bus -> buýt`, `fan -> phan`, `rna -> a rờ en ây`, `eur -> ơ rô	upper`, `hr -> hát a rờ	upper`, `omg -> ô em giê	upper`, xử lý lại `live` (tránh biến `"nhạc live"` thành `"nhạc líp"`).
  3. **Gắn cờ phân biệt hoa/thường (`upper` / `title`) ở cột 3**:
     - Gắn `upper` cho các từ viết tắt nhạy cảm (`us`, `who`, `uk`, `ar`, `hr`, `id`, `mc`, `pc`, `pr`, `vr`, `eur`, `usd`, `vnd`, `asap`, `diy`, `faq`, `fyi`, `gps`, `gpu`, `cpu`, `cfo`, `cto`, `mvp`, `nsa`, `omg`, `rpg`, `sms`, `sos`, `ufo`, `fhd`, `uhd`, `hd`, `dj`, `wtf`, `k.o`).
     - Gắn `title` cho các tên riêng trùng từ tiếng Việt không dấu (`chen`, `don`, `mia`, `sam`, `wu`, `lee`, `han`, `park`, `young`, `king`, `grant`...).
  4. **Loại bỏ mục dịch nghĩa & đồng bộ 13 cặp cụm từ – từ đơn**:
     - Chuyển `prince`, `tower`, `kiss`, `hug`, `gotham city`, `middle-earth` về chuẩn phiên âm nhất quán (hoặc bỏ các từ quá phổ thông khỏi từ điển nếu không cần thiết).
     - Đồng bộ hóa 13 cặp cụm từ / từ đơn (`thomas shelby` ↔ `thomas`, `lord voldemort` ↔ `lord`/`voldemort`, `winter soldier` ↔ `soldier`, `mission impossible` ↔ `mission`, `professor moriarty` ↔ `professor`/`moriarty`, `white house` ↔ `white`, `middle-earth` ↔ `middle earth`, `light yagami` ↔ `yagami`...).
  5. **Chuẩn hóa cụm phụ âm đầu ngoại lai (`181` mục)** theo phương án phong cách đã chọn ở Mục 2, bổ sung thêm các thuật ngữ/thương hiệu thường gặp trên TV/Phim (`nuvio -> Nu vi ô`, `netflix`, `dolby -> Đôn bi`, `atmos -> Át mốt`, `imax -> Ai mắc`, `covid -> Cô vít`, `hdr -> hát đê a rờ	upper`, `sdr -> ét đê a rờ	upper`, `hdmi -> hát đê em ai	upper`).

### Phase 5: Sửa Luồng Tích hợp `SubtitleTtsCoordinator` & Preload Không Chặn Main Thread
- **Tệp tác động**: [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)
- **Thay đổi chiến lược**:
  1. **Tách hàm thuần `isVietnameseTtsTarget(config, activeVoiceName, voices)`**:
     - Ưu tiên xác định theo giọng **đang thực sự được chọn/dùng**:
       1. Nếu `config.voiceName != null` → kiểm tra `localeTag` tương ứng trong `engine.voices` (fallback `config.voiceName.startsWith("vi", ignoreCase = true)`).
       2. Ngược lại nếu `engine.activeVoiceName.value != null` → kiểm tra `localeTag` / tiền tố `"vi"` của giọng đang hoạt động.
       3. Cuối cùng mới fallback sang `GoogleOfflineTtsVoiceSelector.isVietnameseLocale(config.preferredLanguageCode)`.
     - Giải quyết dứt điểm cả 2 chiều lỗi: không bao giờ gửi chữ phiên âm tiếng Việt cho giọng tiếng Anh, và luôn bật phiên âm khi máy đang đọc bằng giọng tiếng Việt dù `preferredSubtitleLanguage` đang để mặc định `"en"`.
  2. **Preload từ điển ở mọi điểm kích hoạt**:
     - Gọi `transliterator?.preloadAsync()` trong `applyConfigUpdate(...)` khi `updated.enabled` hoặc `updated.transliterateEnglishNames` chuyển sang `true`, và ở đầu `previewVoice(...)`.
     - Đảm bảo luồng chống lặp cue (`SubtitleTtsCueQueueState`) vẫn giữ `cleanText` gốc để bật/tắt công tắc giữa phim không gây đọc lặp câu.

### Phase 6: Kế Hoạch Kiểm Chứng Toàn Diện (Verification Plan)

#### 6.1. Kiểm thử tự động (Automated Verification)
1. **Biên dịch đa biến thể**:
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin`
2. **Mở rộng bộ Unit Tests** ([EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt) & [SubtitleTtsCoordinatorLifecycleTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinatorLifecycleTest.kt)):
   - **Dictionary Integrity Linter Test (tự động quét 100% file `tts_en_vi_dict.tsv`)**:
     - `0` khóa trùng lặp, `0` dòng sai định dạng.
     - `0` dead key (mọi khóa có `-`/`.`/`&` đều phải nằm trong `phrasesByFirstWord` và khớp thực tế).
     - `0` ký tự ngoài bảng chữ cái Việt (`f`, `j`, `w`, `z`) trong cột phiên âm.
     - `0` âm tiết dính liền hoặc phụ âm cuối phi tiếng Việt (`-r`, `-l`, `-v`, `-ts`, `-ph`, `ooe`, `uyu`, `ôu`...).
   - **Regression Tests cho toàn bộ 15 lỗi đã phát hiện**:
     - 6 mục `-`/`.` (`Spider-Man`, `Wi-Fi`, `Middle-Earth`, `Obi-Wan`, `Feyd-Rautha`, `K.O`).
     - Nháy cong `’`, nháy đơn trích dẫn `'Tony Stark'` / `'Thanos'`, sở hữu cách `JOHN'S`, `John’s`, `Tony Stark's`.
     - Phụ đề tiếng Việt VIẾT HOA toàn bộ (`XIN CHÀO CÁC BẠN!`, `PHIM HÀNH ĐỘNG MỸ`, `ANH TRAI`, `THÔNG TIN QUAN TRỌNG`, `COVID-19`, `MORGAN`).
     - Từ viết tắt phân biệt hoa/thường (`Doctor Who` vs `WHO`, `Help us` vs `US`, `Chen` vs `chen lấn`, `Don` vs `don dẹp`).
     - Bảo vệ từ tiếng Việt chứa `oo` (`boong tàu`, `cái xoong`), câu tiếng Việt không dấu, tên người Việt.
     - URL / Email giữa câu (`https://example.com/Spider-Man`, `www.nuvio.tv`, `admin@gmail.com`).
     - Chất lượng tách âm tiết rule-based (`Fitzgerald`, `Hofstadter`, `Wolowitz`, `Faraday`, `Derek`, `Sheldon`, `Zyxwulf` — assert mọi âm tiết đầu ra hợp lệ ngữ âm tiếng Việt, không chứa `f/j/w/z`).
     - Xác minh `isVietnameseTtsTarget` trong `SubtitleTtsCoordinator` (giọng EN + sub VI → không phiên âm; giọng VI + sub EN → có phiên âm).
     - Benchmark hiệu năng `500` lần gọi `< 300 ms`.
3. **Chạy toàn bộ gói TTS unit tests**:
   - `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.tts.*"`

#### 6.2. Kiểm thử thủ công trên Android TV (Manual Verification)
1. Mở Cài đặt Phát lại → Đọc phụ đề thành tiếng (giọng `vi-VN` offline) → bật/tắt công tắc **"Phiên âm tên riêng & từ tiếng Anh"** và bấm **Nghe thử giọng đọc** để xác nhận không khựng UI và phân biệt rõ âm đọc.
2. Phát phim có phụ đề tiếng Việt chứa hỗn hợp: tên nhân vật (`Spider-Man`, `Doctor Who`, `Luke Skywalker`, `Tony Stark's`, `John’s`), chữ VIẾT HOA toàn bộ (`XIN CHÀO`, `PHIM HÀNH ĐỘNG`), tên ngoài từ điển (`Fitzgerald`, `Sheldon`), và cụm viết tắt (`FBI`, `CIA`, `WHO`, `US`).
3. Đổi sang giọng tiếng Anh (`en-US`) trong lúc `preferredSubtitleLanguage = "vi"` → xác nhận TTS đọc thẳng nguyên văn tiếng Anh, không bị phiên âm sang chữ Việt.
4. Bật công tắc TTS giữa lúc đang xem phim → xác nhận câu thoại đầu tiên không gây giật khung hình trên TV.

---

## 5. Phân Công Chuyên Trách (Surgical Task Distribution)

Chi tiết từng bước có mã định danh duy nhất (`TTS-PHON-01` → `TTS-PHON-08`) đã được cập nhật vào đầu tệp [task.md](file:///f:/MyGithub/NuvioTV-Fast/task.md):
- **Phase 1 (`TTS-PHON-01`)**: *Android Core / Data Structures Engineer* — Nâng cấp `TtsPhoneticDictionary`.
- **Phase 2 (`TTS-PHON-02`, `TTS-PHON-03`)**: *NLP / Text Processing Engineer* — Sửa Tokenizer, Phrase Matching, URL/Email, Sở hữu cách, ALL-CAPS Guard & Vietnamese Stop Guard.
- **Phase 3 (`TTS-PHON-04`)**: *Vietnamese Phonetics / G2P Engineer* — Thiết kế lại `applyRuleBasedPhonetics` tách âm tiết chuẩn tiếng Việt.
- **Phase 4 (`TTS-PHON-05`)**: *Linguistic Data Specialist* — Kiểm toán & làm sạch toàn bộ `tts_en_vi_dict.tsv`.
- **Phase 5 (`TTS-PHON-06`)**: *Player TTS Architecture Engineer* — Sửa `isVietnameseTarget` & preload không chặn Main Thread trong `SubtitleTtsCoordinator`.
- **Phase 6 (`TTS-PHON-07`, `TTS-PHON-08`)**: *QA & Verification Engineer* — Bổ sung Dictionary Linter Test, Regression Tests, Benchmark và chạy kiểm chứng build đa biến thể.
