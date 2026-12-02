# Kế Hoạch Rà Soát & Khắc Phục Chuyên Sâu Cơ Chế Phiên Âm TTS — Vòng 2 (`review-tts-transliteration-r2`)

> [!IMPORTANT]
> **Bối cảnh vòng 2**: Sau khi hoàn tất 15 lỗi ở vòng 1 ([PLAN-audit-fix-tts-transliteration.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-audit-fix-tts-transliteration.md), 96/96 unit test PASS), đợt kiểm toán phản biện sâu (Red-Team Audit) trên toàn bộ `1.104` mục từ điển và hơn `50` kịch bản phụ đề thực tế đã phát hiện thêm **12 lỗ hổng tinh vi** ở tầng chính tả tiếng Việt, số La Mã, viết tắt có dấu chấm, số nhiều tiếng Anh, chữ Latin châu Âu, quy tắc Magic-E và tối ưu cấp phát bộ nhớ.
> **Mục tiêu vòng 2**: Đưa chất lượng phiên âm lên mức **Production-Grade**, đạt `0` lỗi chính tả/âm vận tiếng Việt trên cả từ điển lẫn G2P và xử lý trơn tru mọi dạng phụ đề phim thực tế.

---

## 1. Kết Quả Kiểm Toán Phản Biện Vòng 2 (Discovery & Red-Team Findings)

| Mã | Mức độ | Vị trí | Lỗi đã chứng minh bằng thực nghiệm (Đầu vào → Đầu ra hiện tại bị lỗi) |
|---|---|---|---|
| **R2-01** | **Rất cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L461-L481) | **Số La Mã bị đánh vần thành chữ cái tiếng Anh**: `"Thế chiến II"` → `"Thế chiến ai ai"`, `"Phần III"` → `"Phần ai ai ai"`, `"Chương IV"` → `"Chương ai vi"`, `"Tập VII"` → `"Tập vi ai ai"`, `"Chương IX"` → `"Chương ai ích"`, `"Louis XIV"` → `"Lao ít ích ai vi"`, `"Thế kỷ XX"` → `"Thế kỷ ích ích"`. |
| **R2-02** | **Rất cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L62-L64), [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv) | **Bỏ lọt cụm viết tắt có dấu chấm & danh xưng viết tắt**: `"J.K. Rowling"`, `"J.R.R. Tolkien"`, `"F.B.I."`, `"U.S.A."`, `"U.K."`, `"Washington D.C."` bị tách thành token 1 chữ cái nên không phiên âm; `"Mr. Stark"`, `"Mrs. Robinson"`, `"Ms. Marvel"`, `"Dr. Strange"`, `"Robert Downey Jr."`, `"Batman vs. Superman"` bị bỏ nguyên `"Mr."`/`"Dr."`/`"Mrs."`/`"Jr."`/`"vs."` khiến Google `vi-VN` đọc vấp. |
| **R2-03** | **Rất cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L497-L516), [L673-L684](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L673-L684) | **Chữ Latin châu Âu có dấu (`ü`, `ë`, `ï`, `ç`, `ö`, `ä`, `ñ`) làm hỏng G2P**: `"Müller"` → `"Lơ"` (mất đầu!), `"Zürich"` → `"Đờ rích"`, `"Zoë"` → `"Dô"`, `"Naïve"` → `"Náp"`, `"François"` → `"Phờ ran çoi"` (lọt ký tự `ç` ngoại lai!) vì `isLetter()` chấp nhận Unicode ngoài ASCII nhưng G2P không nhận diện chúng là nguyên âm/phụ âm hợp lệ. |
| **R2-04** | **Cao** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L36), [L93](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L93), [L152](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L152), [L201](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L201), [L219](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L219), [L227](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L227), [L613](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L613), [L789](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L789) | **11 lỗi chính tả `g/gh`, `c/k`, thiếu dấu âm tắc & từ `"đần"` còn sót**: `give up -> gip ắp` (vừa sai `g+i` vừa thiếu dấu sắc trên âm tắc `-p`, phải là `ghíp ắp`), `game -> gêm` (`ghêm`), `gate/golden gate -> gết/Gôn đần Gết` (`ghết`/`Gôn đơn Ghết`), `gimli -> Gim li` (`Ghim li`), `geoffrey -> Gép ri` (`Giép phờ ri`), `campbell -> Cem bồ` (`Kem bồ`), `hercule poirot -> Héc ciu Poa rô` (`Héc kiu Poa rô`), `president -> Pờ ré di đần` (`Pờ re di đơn`). |
| **R2-05** | **Cao** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L22), [L38](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L38), [L716](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv#L716), [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L682), [L787-L795](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L787-L795) | **Vần phi tiếng Việt `-ing` / `-ic` ở cả từ điển (`10` mục) lẫn G2P + lỗi `x` giữa từ**: Từ điển còn `King`, `Ring`, `đing`, `Ha ring tơn`, `Phờ ring`, `xờ píc` (phải là `-inh`/`-ích`); G2P quên đổi `c/ng` sau `i/ê` nên tự sinh `Díc`, `Ríc`, `Râu ling` (phải là `Dích`, `Rích`, `Râu linh`); `x` giữa từ chỉ đổi thành `c` nên `Dixon` thành `"Đi côn"` thay vì `"Đích xơn"`. |
| **R2-06** | **Cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L423-L428) | **Số nhiều tiếng Anh (`-s` / `-es` / `-ies`) của từ đã có trong từ điển bị trượt sang G2P sai lệch**: `"Files"` → `"Phi lét"` (thay vì `"phai"`), `"Games"` → `"Ga mét"` (`"ghêm"`), `"Zombies"` → `"Dôm bít"` (`"dôm bi"`), `"Vampires"` → `"Vam pi rét"` (`"vam pai ơ"`), `"Videos"` → `"Vi đe ốt"` (`"vi đê ô"`), `"Hackers"` → `"Ha cớt"` (`"hách cơ"`), `"Servers"` → `"Sơ vớt"` (`"xơ vơ"`), `"Skywalkers"` → `"Xờ ki oan cớt"`. |
| **R2-07** | **Cao** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L450-L459), [L564-L582](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L564-L582) | **Cắt nhầm `'s` trên từ rút gọn tiếng Anh & thiếu quy tắc Magic-E (`a_e/i_e/o_e`)**: `"she's"` → `"se"`, `"who's"` → `"uô"` (do cắt `'s` từ rút gọn `is` như sở hữu cách); `"fine"` → `"phin"`, `"Grimes"` → `"Gờ ri mét"` (vì cắt silent `e` mà không kéo dài nguyên âm trước nó, và không xử lý đuôi `-es` sau silent `e`). |
| **R2-08** | **Trung bình** | [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv) | **Thiếu thuật ngữ phim/TV phổ biến dạng ghép & chữ-số**: `X-Men`, `T-Rex`, `Sci-Fi`, `A-Team`, `G-Force`, `HEVC`, `AV1`, `MP3`, `MP4`, `5G`, `4G`, `1080p`, `720p`, `60fps`, `Dolby Vision`, `DTS-HD`, `HDR10`, `Avengers` chưa có trong từ điển nên bị bỏ qua hoặc đọc nửa vời (`A-tim`, `G-Phót`, `A ve ngớt`). |
| **R2-09** | **Trung bình** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L819-L834) | **Thiếu nhánh `â/ấ` trong `formatWGlideSyllable` (`way -> ây` thay vì `uây`)**: Khi âm đầu là `w` (`"u"`) gặp nguyên âm `ây` (`way`, `wayne`, `sway`), hàm bỏ rơi vào `else` làm mất âm đệm `u`. |
| **R2-10** | **Trung bình** | [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L260-L298), [L355-L360](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L355-L360) | **Bấm "Nghe thử" khi TTS đang TẮT vẫn parse đồng bộ TSV trên Main Thread**: `applyConfigUpdate` chỉ gọi `preloadAsync()` khi `updated.enabled == true`, nên người dùng mở Cài đặt (TTS chưa bật) rồi bấm **Nghe thử giọng đọc** sẽ kích hoạt parse 1.104 dòng đồng bộ trên Main Thread. |
| **R2-11** | **Thấp–TB** | [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L353), [L787-L790](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt#L787-L790) | **Cấp phát thừa trên hot path**: Gọi `text.substring(matchStart, endIndex)` cho cả cụm `CaseRule.ANY` (~95% cụm từ), và tạo `setOf("a", "ê", "i")` + `setOf("ơ", "e", "o", "ô", "u", "ư")` mới trên mỗi âm tiết G2P. |
| **R2-12** | **Thấp–TB** | [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt#L308-L355) | **Linter ngữ âm trong Unit Test chưa bắt 3 quy tắc chính tả tiếng Việt**: Chưa kiểm tra dấu sắc/nặng bắt buộc cho âm tắc `c/ch/p/t`, chưa kiểm tra luật `c/k`, `g/gh`, `ng/ngh`, và chưa chặn `i+c`/`i+ng`/`ê+c`/`ê+ng`/`ơ+ch`. |

---

## 2. Phân Tích Rủi Ro & Nguyên Tắc An Toàn Vòng 2

> [!WARNING]
> **Rủi ro #1 — Bảo vệ tuyệt đối chữ tiếng Việt khi mở rộng quy tắc Số La Mã & Số nhiều**:
> - **Số La Mã**: Tránh đổi nhầm đại từ tiếng Anh `"I"` hoặc chữ `"V"`, `"X"`, `"L"`, `"C"`, `"D"`, `"M"` đứng đơn lẻ, hoặc từ tiếng Việt `"VI"` (trong `"phạm vi"`, `"hành vi"`, `"tư vi"`). Chỉ áp dụng guard chống đánh vần cho số La Mã ≥ 2 ký tự hợp lệ (`II`, `III`, `IV`, `VI`, `VII`, `VIII`, `IX`, `XI`, `XII`, `XIII`, `XIV`, `XV`, `XVI`, `XVII`, `XVIII`, `XIX`, `XX`, `XXI`...) — không bao giờ biến `"II"` thành `"ai ai"` hay `"IV"` thành `"ai vi"`!
> - **Tra cứu số ít cho từ kết thúc `-s`**: Không bao giờ áp dụng nếu từ đã có dấu tiếng Việt, là `UPPER_ONLY`, hoặc có độ dài `< 4`; ngoài ra không có từ tiếng Việt nào kết thúc bằng `s` nên độ an toàn bằng 100%.

> [!IMPORTANT]
> **Rủi ro #2 — Cụm viết tắt có dấu chấm (`F.B.I.`, `J.K.`, `Mr.`, `Dr.`, `a.m.`) và dấu chấm cuối câu**:
> - Cần cẩn thận để không nuốt mất dấu chấm kết thúc câu khi cụm đứng cuối câu (ví dụ `"Đặc vụ F.B.I."` hoặc `"Robert Downey Jr."`) — hoặc giữ lại 1 dấu chấm cuối câu khi sau cụm là kết thúc chuỗi / khoảng trắng + chữ viết hoa, vì `SubtitleTtsTextCleaner.ensureSentenceEndingPunctuation` sẽ đảm bảo câu luôn kết thúc tự nhiên.
> - Tuyệt đối không bắt nhầm tên miền/URL (như `a.b.com`) vì lớp bảo vệ URL/Email chạy TRƯỚC bước khớp viết tắt dấu chấm.

---

## 3. Chuỗi Phụ Thuộc (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Guard Số La Mã, Viết tắt Dấu chấm & Danh xưng<br/>Roman Numerals, Dotted Initialisms, Honorifics, Contractions"] --> P2["Phase 2: Tra cứu Số nhiều & Nâng cấp G2P V2<br/>Plural Singular-Fallback, Non-ASCII Guard, Magic-E, -inh/-ích, x=/ks/"]
    P2 --> P3["Phase 3: Tối ưu Hot Path & Coordinator Preload<br/>Bỏ substring/setOf thừa, Preload an toàn trước Preview"]
    P1 --> P4["Phase 4: Làm sạch Chính tả Tiếng Việt cho Từ điển TSV<br/>Sửa g/gh, c/k, -inh/-ích, dấu âm tắc, bổ sung thuật ngữ phim/TV"]
    P3 --> P5["Phase 5: Linter Chính tả Nghiêm ngặt & Regression Tests V2<br/>Bắt 100% quy tắc chính tả Việt + 12 kịch bản R2 + Build đa biến thể"]
    P4 --> P5
```

---

## 4. Lộ Trình Triển Khai Chi Tiết Theo Từng Phase

### Phase 1: Số La Mã, Cụm Viết Tắt Dấu Chấm, Danh Xưng & Chặn Cắt Rút Gọn (`R2-01`, `R2-02`, `R2-07a`)
- **Tệp tác động**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)
- **Chiến lược triển khai**:
  1. **Roman Numeral Guard (`R2-01`)**:
     - Thêm `ROMAN_NUMERAL_REGEX = Regex("^(?:X{0,3})(?:IX|IV|V?I{0,3})$")` (chỉ xét độ dài ≥ 2 như `II`, `III`, `IV`, `VI`, `VII`, `VIII`, `IX`, `XI`..`XXXIX`) trong `shouldSpellOutAcronym()`: nếu là số La Mã hợp lệ → **trả `false`** (tuyệt đối không đánh vần `"ai ai"`, `"ai vi"`, `"ích ích"`!).
     - (Nâng cấp tự nhiên cho TTS `vi-VN`): Ánh xạ số La Mã phổ biến (`II` → `"hai"`, `III` → `"ba"`, `IV` → `"bốn"`, `V` khi đi sau tiền tố thứ tự, `VI`–`XXI` khi đứng sau từ chỉ thứ tự như *Thế chiến, Phần, Chương, Tập, Mùa, Thế kỷ, Vua, Hoàng đế, Giáo hoàng, Hạng, Khu, Quận, Đường, Tầng, Cấp* hoặc đứng sau tên vua/phim) để Google `vi-VN` đọc tự nhiên `"Thế chiến hai"`, `"Phần ba"`, `"Chương bốn"`, `"Thế kỷ hai mươi"` thay vì đọc `"i i"` hay `"vê i"`!
  2. **Dotted Initialisms (`R2-02a`)**:
     - Trước bước khớp cụm từ/từ đơn, nhận diện chuỗi viết tắt có dấu chấm dạng `([A-Z]\.){2,}` (VD `F.B.I.`, `U.S.A.`, `U.K.`, `D.C.`, `J.K.`, `J.R.R.`, `C.I.A.`, `L.A.`, `N.Y.`) và `a.m.` / `p.m.` (không trùng URL/Email vì protected span chạy trước):
       - Gom chữ cái thành khóa thuần (`"fbi"`, `"usa"`, `"uk"`, `"dc"`, `"jk"`, `"jrr"`): tra `dictionaryWords` trước, nếu không có thì đánh vần từng chữ cái qua `ACRONYM_SPELLOUT` (`"giây cây"`, `"giây a rờ a rờ"`, `"đi xi"`).
  3. **Danh xưng viết tắt kèm dấu chấm (`R2-02b`)**:
     - Khớp an toàn các danh xưng chuẩn kèm `.` (`Mr.` → `Mít xờ tơ`, `Mrs.` → `Mít xít`, `Ms.` → `Mít`, `Dr.` → `Đốc tơ`, `Jr.` → `Giu ni ơ`, `Sr.` → `Xi ni ơ`, `St.` → `Xên`, `vs.` → `vơ xớt`), xử lý trọn cả dấu chấm đi kèm để TTS không đọc dừng ngắt quãng giữa `"Mít xờ tơ"` và `"Xờ tác"`.
  4. **Bảo vệ từ rút gọn tiếng Anh (`R2-07a`)**:
     - Thêm tập `ENGLISH_S_CONTRACTIONS = setOf("he's", "she's", "it's", "that's", "what's", "who's", "where's", "there's", "here's", "let's", "how's", "when's", "why's")` trong `stripPossessiveSuffix()` để không cắt nhầm `'s` biến `she's` → `se`, `who's` → `uô`.

### Phase 2: Tra Cứu Số Nhiều, Bảo Vệ Non-ASCII Latin & Nâng Cấp G2P V2 (`R2-03`, `R2-05b`, `R2-06`, `R2-07b`, `R2-09`)
- **Tệp tác động**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)
- **Chiến lược triển khai**:
  1. **Plural Singular-Fallback (`R2-06`)**:
     - Khi `lowerBase` không có trực tiếp trong `dictionaryWords`, nếu `lowerBase.length >= 4` và kết thúc bằng `s` (không kết thúc bằng `ss`):
       - Thử `lowerBase.dropLast(1)` (bắt `files`, `games`, `apps`, `videos`, `zombies`, `vampires`, `robots`, `hackers`, `servers`, `starks`, `skywalkers`...).
       - Nếu kết thúc bằng `ies` (`len >= 5`), thử `dropLast(3) + "y"` (bắt `cities`, `parties`, `armies`, `babies`, `ladies`).
       - Nếu kết thúc bằng `es` (`len >= 5`), thử `dropLast(2)` (bắt `heroes`, `bosses`, `princesses`).
       - Chỉ chấp nhận mục tra ra có `caseRule != UPPER_ONLY` và thỏa `caseRule.matches(...)`.
  2. **Non-ASCII European Latin Safety (`R2-03`)**:
     - Trong `isLikelyEnglishProperName()`: yêu cầu mọi ký tự đều là chữ cái ASCII (`it in 'A'..'Z' || it in 'a'..'z'`), không đẩy các tên châu Âu có ký tự mở rộng (`Müller`, `Zürich`, `François`, `Zoë`, `Naïve`) vào G2P tiếng Anh làm mất âm tiết hoặc lọt `ç`!
     - Bổ sung bước folding an toàn hoặc đưa các địa danh/tên châu Âu phổ biến (`Zürich`, `Müller`, `François`, `Pokémon`, `Beyoncé`, `Chloé`, `Zoë`) vào từ điển nếu cần, còn ngoài từ điển thì giữ nguyên sạch sẽ thay vì biến `"Müller"` thành `"Lơ"`!
  3. **Nâng cấp G2P V2 (`R2-05b`, `R2-07b`, `R2-09`)**:
     - **Luật `-inh` / `-ích` / `-ênh` / `-ếch` trong `formatVietnameseSyllable`**:
       - Khi nguyên âm là `i` hoặc `ê`: ép `c` → `ch` (`Díc` → `Dích`, `Ríc` → `Rích`, `êc` → `ếch`) và `ng` → `nh` (`ling` → `linh`, `êng` → `ênh`).
     - **Xử lý `x` giữa từ = `/ks/`**: Khi `x` không đứng đầu từ và đứng trước nguyên âm (`Dixon`, `Nixon`, `Galaxy`, `Pixel`, `Maximus`), phát ra 2 đơn vị phụ âm `c` + `x` để tách thành âm tiết tự nhiên (`Đích xơn`, `Ga lác xi`).
     - **Magic-E & đuôi `-es` sau Magic-E**: Trước khi cắt silent `e` cuối (hoặc `e` trước `s` trong `Grimes`, `Miles`, `Gates`, `Blake`, `Drake`, `Chase`), kéo dài nguyên âm trước 1 phụ âm (`i -> ai`, `a -> ây`, `o -> ô`, `u -> iu`) → `fine -> phai`, `Grimes -> Gờ rai`, `Blake -> Bờ lây` (thay vì `phin`, `Gờ ri mét`).
     - **Bổ sung nhánh `â/ấ` trong `formatWGlideSyllable`**: `vowel.startsWith('â') || vowel.startsWith('ấ') -> "u$vowel$coda"` (sửa `way -> uây`).
     - **Thu hẹp false-positive G2P cho từ viết thường không trong từ điển**: Nếu từ viết thường (chữ đầu thường) kết thúc bằng `e` câm hoặc là từ tiếng Anh thông dụng ngắn (`fine`, `worry`, `back`, `she`, `who`) — sau khi đã có Magic-E + contraction guard, kiểm chứng kỹ không biến dạng từ rút gọn hay từ Việt.

### Phase 3: Tối Ưu Hot Path & Coordinator Preload An Toàn (`R2-10`, `R2-11`)
- **Tệp tác động**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt), [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)
- **Chiến lược triển khai**:
  1. **Zero-allocation hot path (`R2-11`)**:
     - Trong `tryAppendMatchedPhrase()`: chỉ gọi `text.substring(matchStart, endIndex)` khi `candidate.caseRule != TtsPhoneticDictionary.CaseRule.ANY` (tiết kiệm cấp phát cho ~95% lần khớp cụm từ).
     - Đưa `FRONT_CH_NH_VOWELS` và `T_REPLACE_CH_VOWELS` lên hằng số tĩnh trong `companion object` thay vì cấp phát `setOf(...)` trên mỗi âm tiết G2P.
  2. **Preload trước Preview (`R2-10`)**:
     - Trong `SubtitleTtsCoordinator.applyConfigUpdate(...)`: kích hoạt `transliterator?.preloadAsync()` ngay khi `updated.transliterateEnglishNames` là `true` (hoặc khi người dùng mở Cài đặt TTS) kể cả khi `ttsEnabled` đang `false`, để bấm **Nghe thử giọng đọc** không bao giờ parse đồng bộ trên Main Thread.

### Phase 4: Chuẩn Hóa Chính Tả Tiếng Việt Tuyệt Đối Cho Từ Điển TSV (`R2-04`, `R2-05a`, `R2-08`)
- **Tệp tác động**: [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv)
- **Chiến lược triển khai**:
  1. **Sửa 11 lỗi chính tả `g/gh`, `c/k`, thiếu dấu âm tắc & từ `"đần"`**:
     - `give up -> ghíp ắp`, `game -> ghêm`, `game over -> ghêm ô vơ`, `gate -> ghết`, `golden gate -> Gôn đơn Ghết`, `gimli -> Ghim li`, `geoffrey -> Giép phờ ri`, `campbell -> Kem bồ`, `hercule poirot -> Héc kiu Poa rô`, `president -> Pờ re di đơn`.
  2. **Sửa 10 lỗi vần `-ing` / `-ic` sang chuẩn tiếng Việt `-inh` / `-ích`**:
     - `king -> Kinh	title`, `ring -> Rinh	title`, `king's landing -> Kinh xờ len đinh`, `kings landing -> Kinh xờ len đinh`, `united kingdom -> Du nai tịt Kinh đừm`, `steve harrington -> Xờ tiu Ha rinh tơn`, `gus fring -> Gớt Phờ rinh`, `speak -> xờ pích`.
  3. **Dọn mục no-op dư thừa** (`han -> Han`, `chen -> Chen` nếu không cần chặn nhánh khác — giữ `pin -> pin	upper` có chú thích rõ để chặn đánh vần `PIN`!).
  4. **Bổ sung nhóm thuật ngữ phim/TV, ghép dấu gạch ngang & nhân vật phổ biến**:
     - `avengers -> Ơ ven giơ`, `marvel -> Ma vồ`, `disney -> Đít ni`, `pixar -> Pích xa`, `x-men -> Ích Men`, `t-rex -> Ti Rếch`, `sci-fi -> Xai phai`, `a-team -> Ây Tim`, `g-force -> Giê Phót`, `hevc -> hát i vi xi	upper`, `av1 -> ây vi một	upper`, `mp3 -> em pi ba	upper`, `mp4 -> em pi bốn	upper`, `mkv -> em cây vi	upper`, `5g -> năm giê	upper`, `4g -> bốn giê	upper`, `1080p -> một không tám mươi pê`, `720p -> bảy hai mươi pê`, `60fps -> sáu mươi ép pi ét`, `dolby vision -> Đôn bi Vi dần`, `dts-hd -> đi ti ét hát đê	upper`, `hdr10 -> hát đê a rờ mười	upper`, `downey -> Đao ni`, `sparrow -> Xờ pa râu`, `grimes -> Gờ ram`, `dixon -> Đích xơn`, `negan -> Nê gần`, `katniss -> Cát nít`, `zuko -> Du cô`, `katara -> Ca ta ra`, `zürich -> Duy rích`, `müller -> Muy lơ`, `françois -> Phờ răng xoa`, `pokémon -> Pô kê môn`, `beyoncé -> Bi ôn xê`, `chloé -> Cờ lô ê`, `zoë -> Dô i`.

### Phase 5: Linter Chính Tả Nghiêm Ngặt & Bộ Kiểm Chứng Vòng 2 (`R2-12`)
- **Tệp tác động**: [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt), [SubtitleTtsCoordinatorLifecycleTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinatorLifecycleTest.kt)
- **Kế hoạch kiểm chứng tự động (Automated Verification)**:
  1. **Nâng cấp `validateVietnamesePhonetics()` thành Linter Chính Tả Tiếng Việt Đầy Đủ**:
     - Bắt buộc âm tắc `c/ch/p/t` phải mang dấu sắc hoặc dấu nặng (`0` vi phạm).
     - Bắt buộc tuân thủ luật chính tả `c/k`, `g/gh`, `ng/ngh` (trừ phụ âm đầu `gi` + nguyên âm hợp lệ và ngoại lệ danh từ riêng chuẩn tiếng Việt như `Hồng Kông`).
     - Cấm tuyệt đối vần phi tiếng Việt `i+c`, `i+ng`, `ê+c`, `ê+ng`, `ơ+ch`, `o+ch`, `u+ch` trên cả `100%` từ điển TSV lẫn `100%` đầu ra G2P.
  2. **Thêm toàn bộ Regression Tests cho 12 phát hiện vòng 2**:
     - Số La Mã (`Thế chiến II`, `Phần III`, `Chương IV`, `Tập VII`, `Chương IX`, `Thế kỷ XX`, `Louis XIV`).
     - Viết tắt dấu chấm & danh xưng (`J.K. Rowling`, `J.R.R. Tolkien`, `F.B.I.`, `U.S.A.`, `U.K.`, `D.C.`, `Mr. Stark`, `Mrs. Robinson`, `Dr. Strange`, `Robert Downey Jr.`, `Batman vs. Superman`, `9:30 a.m.`).
     - Số nhiều tiếng Anh (`Files`, `Games`, `Zombies`, `Vampires`, `Videos`, `Hackers`, `Servers`, `Skywalkers`, `Avengers`).
     - Chữ Latin châu Âu (`Zürich`, `Müller`, `François`, `Zoë`, `Naïve` — 0 ký tự `ç`/`ü` lọt ra và không làm cụt tên).
     - Từ rút gọn tiếng Anh (`she's`, `who's`, `it's`, `that's`, `let's` không bị cắt hỏng) + Magic-E (`fine`, `Grimes`, `Blake`, `Dixon`).
     - Thuật ngữ phim/TV (`X-Men`, `T-Rex`, `Sci-Fi`, `HEVC`, `MP4`, `5G`, `Dolby Vision`, `DTS-HD`, `1080p`, `60fps`).
     - Preload khi `ttsEnabled == false` nhưng `transliterateEnglishNames == true` trong `SubtitleTtsCoordinatorLifecycleTest`.
  3. **Biên dịch & chạy kiểm thử**:
     - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.tts.*" --tests "com.nuvio.tv.ui.screens.player.*Tts*"`
- **Kiểm chứng thủ công trên Android TV (Manual Verification)**:
  - Mở phim tài liệu / lịch sử có số La Mã (`Thế chiến II`, `Thế kỷ XX`, `Phần III`) và danh xưng (`Dr. Strange`, `Mr. Stark`, `F.B.I.`, `J.K. Rowling`), xác nhận giọng `vi-VN` đọc liền mạch, không đánh vần nhầm và không khựng.

---

## 5. Phân Công Chuyên Trách (Surgical Task Distribution)

Toàn bộ 7 task có mã định danh duy nhất (`TTS-PHON-R2-01` → `TTS-PHON-R2-07`) đã được thêm vào đầu tệp [task.md](file:///f:/MyGithub/NuvioTV-Fast/task.md):
- **Phase 1 (`TTS-PHON-R2-01`, `TTS-PHON-R2-02`)**: *NLP / Subtitle Pattern Engineer* — Số La Mã, viết tắt dấu chấm, danh xưng và bảo vệ từ rút gọn.
- **Phase 2 (`TTS-PHON-R2-03`, `TTS-PHON-R2-04`)**: *Vietnamese Phonetics / G2P Engineer* — Số nhiều tiếng Anh, bảo vệ Non-ASCII Latin, G2P V2 (`-inh/-ích`, `x=/ks/`, Magic-E, `w+â`).
- **Phase 3 (`TTS-PHON-R2-05`)**: *Performance & TTS Coordinator Engineer* — Tối ưu hot-path zero-allocation & preload trước Preview.
- **Phase 4 (`TTS-PHON-R2-06`)**: *Linguistic Data Specialist* — Sửa lỗi chính tả `g/gh`, `c/k`, `-inh/-ích`, dấu âm tắc và bổ sung thuật ngữ phim/TV trong `tts_en_vi_dict.tsv`.
- **Phase 5 (`TTS-PHON-R2-07`)**: *QA & Verification Engineer* — Linter chính tả tiếng Việt nghiêm ngặt, 12 bộ regression test vòng 2 và xác minh build đa biến thể.
