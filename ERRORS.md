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
