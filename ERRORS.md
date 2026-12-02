# ERRORS

## [2026-12-01 16:39] - Chỉnh "Âm lượng phim khi thuyết minh" không có tác dụng

- **Type**: Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt:1514`
- **Agent**: mon
- **Root Cause**: Âm lượng ducking chỉ được tính lại khi `isSpeaking` đổi trạng thái; khi các câu thoại nối liền nhau, StateFlow gộp false→true nên giá trị `movieVolume` mới không bao giờ được áp dụng. Thêm vào đó, mức 0% bị kẹp lên 5%.
- **Error Message**:
  ```
  (không có exception — volume của player giữ nguyên giá trị cũ)
  ```
- **Fix Applied**: `combine(isSpeaking, movieVolume)` qua `PlayerTtsVolumeDuckingPolicy.duckingRequests`; hạ `MIN_DUCKING_VOLUME_SCALE` xuống 0.0f.
- **Prevention**: Mọi giá trị cài đặt ảnh hưởng tới runtime phải được observe trực tiếp, không đọc snapshot bên trong collector của một flow khác.
- **Status**: Fixed

---


## [2026-12-02 12:21] - Test Fail: Tên riêng ngoại lai đa âm tiết không chứa ký tự độc quyền (`Derek`) bị bỏ qua bởi `isLikelyEnglishProperName`

- **Type**: Process / Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt:398`
- **Agent**: mon
- **Root Cause**: `isLikelyEnglishProperName()` chỉ kiểm tra chữ cái ngoại lai (`j/w/z/f`) và `ENGLISH_ONLY_CLUSTERS`, nên các tên tiếng Anh viết hoa đa âm tiết hoặc có phụ âm cuối phi tiếng Việt (`Derek`, `Leonard`, `Baratheon`, `Meredith`) không được đưa vào nhánh G2P dự phòng.
- **Error Message**:
  ```
  java.lang.AssertionError: Expected 'Derek' to be transliterated
      at EnglishToVietnameseTransliteratorTest.ruleBasedFallbackProducesValidVietnameseSyllablesWithoutForeignLetters(EnglishToVietnameseTransliteratorTest.kt:261)
  ```
- **Fix Applied**: Bổ sung nhận diện an toàn cho danh từ riêng viết hoa (`len >= 4`, ngoài câu tiếng Việt viết HOA toàn bộ) có ≥ 2 cụm nguyên âm tách biệt (`countVowelGroups >= 2`) hoặc phụ âm cuối phi tiếng Việt (`b/d/k/l/r/s/v/x` hoặc `g` không sau `n`), đồng thời bảo vệ `vietnam`, `hanoi`, `saigon`, `danang` trong `VIETNAMESE_STOP_WORDS`.
- **Prevention**: Luôn đưa nhóm tên ngoại lai không chứa `j/w/z/f` (`Derek`, `Leonard`, `Baratheon`, `Meredith`) vào bộ regression test G2P.
- **Status**: Fixed

---

## [2026-12-02 12:48] - Test Fail: Nuốt khoảng trắng/dấu câu đi sau từ viết tắt có dấu chấm (`F.B.I. `, `D.C.!`, `Mr. `)

- **Type**: Logic / Process
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt:296`
- **Agent**: mon
- **Root Cause**: `TOKEN_REGEX` gom các ký tự phi chữ/số liên tiếp (như `". "` hoặc `".!"`) thành 1 non-word token duy nhất; khi `skipUntil` dừng ngay sau dấu chấm viết tắt (ở giữa non-word token), lệnh `if (matchStart < skipUntil) continue` bỏ qua toàn bộ non-word token và làm mất khoảng trắng/`!` phía sau.
- **Error Message**:
  ```
  org.junit.ComparisonFailure: expected:<Đặc vụ ép bi ai[ ở Oa sinh tơn đi xi!]> but was:<Đặc vụ ép bi ai[ở Oa sinh tơn đi xi]>
      at EnglishToVietnameseTransliteratorTest.transliteratesDottedInitialismsAndHonorifics(EnglishToVietnameseTransliteratorTest.kt:167)
  ```
- **Fix Applied**: Khi `matchStart < skipUntil` nhưng `!isWord && matchEndExclusive > skipUntil`, chép nguyên phần đuôi chưa tiêu thụ `sb.append(text, skipUntil, matchEndExclusive)` vào kết quả.
- **Prevention**: Luôn test các cụm kết thúc bằng dấu câu (`Mr. `, `F.B.I. `, `D.C.!`, `a.m. `) nối trực tiếp với khoảng trắng hoặc dấu cảm thán.
- **Status**: Fixed

---

## [2026-12-02 12:48] - Test Fail: Cụm viết tắt kết thúc bằng dấu chấm (`F.B.I.`, `D.C.`, `Mr.`) nuốt khoảng trắng/dấu câu kế tiếp

- **Type**: Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt:287`
- **Agent**: mon
- **Root Cause**: Nhóm non-word của `TOKEN_REGEX` (`[^\p{L}\p{N}]+`) gộp cả dấu `.` cuối từ viết tắt lẫn khoảng trắng hoặc dấu `!` liền sau thành một token duy nhất (`. ` hoặc `.!`); khi `skipUntil` tiến qua dấu `.`, lệnh `if (matchStart < skipUntil) continue` bỏ qua trọn token non-word đó làm mất khoảng trắng/dấu cảm thán phía sau.
- **Error Message**:
  ```
  org.junit.ComparisonFailure: expected:<Đặc vụ ép bi ai[ ở Oa sinh tơn đi xi!]> but was:<Đặc vụ ép bi ai[ở Oa sinh tơn đi xi]>
      at EnglishToVietnameseTransliteratorTest.transliteratesDottedInitialismsAndHonorifics(EnglishToVietnameseTransliteratorTest.kt:167)
  ```
- **Fix Applied**: Khi `matchStart < skipUntil` nhưng `matchEndExclusive > skipUntil` trên token non-word, giữ lại phần hậu tố `text.substring(skipUntil, matchEndExclusive)` vào `StringBuilder`.
- **Prevention**: Mọi thao tác nhảy `skipUntil` dừng giữa một chuỗi ký tự phân tách phải bảo toàn phần ký tự phân tách còn lại sau `skipUntil`.
- **Status**: Fixed

---
