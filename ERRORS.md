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
## [2026-12-03 15:54] - Test Fail có sẵn: Back buffer của ExoPlayer không còn bị chặn bởi `minBufferMs` nhưng test vẫn kỳ vọng giá trị cũ

- **Type**: Process / Test Fail
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/ui/screens/player/NuvioExoPlayerPerformanceHelperTest.kt:260`
- **Agent**: mon
- **Root Cause**: Commit `362b91140` bỏ giới hạn back buffer theo `minBufferMs`; sau đó merge `3cc119421` cũng bỏ lời gọi `BufferSizing.backBufferMsForTarget(...)`. `buildLoadControl()` hiện truyền nguyên `backBufferMs = 12,000` vào `ReservableLoadControl`, trong khi test vẫn kỳ vọng được fit theo target còn 1,200 ms. Hai file helper/test không thuộc diff next-episode.
- **Error Message**:
  ```
  NuvioExoPlayerPerformanceHelperTest > custom playback buffers on a small sized target get a back buffer that leaves 5 s ahead FAILED
      java.lang.AssertionError at NuvioExoPlayerPerformanceHelperTest.kt:260
  15 tests completed, 1 failed
  ```
- **Fix Applied**: Chưa sửa (ngoài phạm vi công việc hiện tại). Full-suite XML ngày 03/12/2026 tái hiện cùng lỗi: expected `1,200,000` µs, actual `12,000,000` µs. Cả `NuvioExoPlayerPerformanceHelper.kt` và test đều không nằm trong diff next-episode.
- **Prevention**: Khi đổi ngữ nghĩa của một hàm cấu hình runtime, phải cập nhật test tương ứng trong cùng commit; đồng thời tách test buffer ra khỏi nhóm test player để tránh nhiễu khi chạy theo package.
- **Status**: Deferred

---
## [2026-12-03 16:02] - Agent Error: Regex dùng cú pháp block property không tương thích Android làm fail `AndroidRegexCompatibilityTest`

- **Type**: Agent / Syntax
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt:78`
- **Agent**: mon
- **Root Cause**: `foldVietnameseAccents()` dùng `Regex("\\p{InCombiningDiacriticalMarks}+")`. Android ICU từ chối cú pháp block property này. Repo đã có helper tương thích dùng `\\p{M}+` trong `TextNormalization.kt`, nhưng chưa được tái sử dụng.
- **Error Message**:
  ```
  AndroidRegexCompatibilityTest > main sources use no regex property syntax that Android rejects FAILED
      java.lang.AssertionError: expected <[]> but was <[src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt:78]>
  ```
- **Fix Applied**: Đổi sang `Regex("\\p{M}+")`. Quét toàn bộ `app/src/main/java` không còn cú pháp block bị Android cấm; `AndroidRegexCompatibilityTest` đạt 2/2 và suite mục tiêu đạt 42/42 (03/12/2026 16:36 +07). Build đang được chạy lại sau sửa đổi.
- **Prevention**: Dùng regex mark `\\p{M}+` tương thích Android; sau khi sửa, xác nhận source vẫn giữ nội dung qua thời gian và chạy lại test quét trước các kiểm chứng build.
- **Status**: Fixed
---

## [2026-12-03 16:24] - Agent Error: Công cụ sửa tài liệu không khớp do target nhiều dòng

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `ERRORS.md`, `walkthrough.md`
- **Agent**: mon
- **Root Cause**: Hai lần gọi `edit_file` dùng target nhiều dòng không khớp chính xác với line ending của tài liệu; thao tác bị từ chối và không ghi thay đổi.
- **Error Message**:
  ```
  target content not found in the file; The Target must exactly match existing file text, including whitespace
  ```
- **Fix Applied**: Đọc lại các đoạn đích và chuyển sang thay thế theo ranh giới section.
- **Prevention**: Với tài liệu CRLF, tránh thay khối nhiều dòng bằng target giả định LF; xác nhận line ending hoặc thay thế theo marker duy nhất.
- **Status**: Fixed

---

## [2026-12-03 16:21] - Agent Error: `rg` không khả dụng trong PATH của môi trường PowerShell

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic command)`
- **Agent**: mon
- **Root Cause**: Lệnh chẩn đoán giả định `rg` đã có trong PATH, nhưng môi trường hiện tại không cài/không expose ripgrep.
- **Error Message**:
  ```
  rg : The term 'rg' is not recognized as the name of a cmdlet, function, script file, or operable program.
  ```
- **Fix Applied**: Thay bằng `Get-ChildItem` và `Select-String`; việc kiểm tra source/test sau đó đã chạy thành công.
- **Prevention**: Kiểm tra command availability hoặc dùng `Select-String` khi `rg` không tồn tại trong shell.
- **Status**: Fixed

---

## [2026-12-03 16:37] - Agent Error: Dư dấu ngoặc đóng trong lệnh PowerShell tổng hợp test XML

- **Type**: Agent / Syntax
- **Severity**: Low
- **File**: `N/A (diagnostic command)`
- **Agent**: mon
- **Root Cause**: Lệnh PowerShell thống kê XML có một dấu `}` thừa sau khối `foreach`, nên parser từ chối chạy.
- **Error Message**:
  ```
  ParserError: Unexpected token '}' in expression or statement
  ```
- **Fix Applied**: Bỏ dấu `}` thừa và chạy lại lệnh tổng hợp.
- **Prevention**: Kiểm tra cấu trúc khối PowerShell trước khi chạy lệnh nhiều dòng.
- **Status**: Fixed

---
## [2026-12-03 16:41] - Test Fail: Startup splash vẫn che các màn hình mở trực tiếp

- **Type**: Logic / Process
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/components/StartupLoadingPolicy.kt:24`
- **Agent**: mon
- **Root Cause**: Test yêu cầu các route Detail/Stream/Player/Settings không chờ Home, nhưng `startupDestinationForRoute()` phân loại chúng là `Content` và `shouldShowStartupSplash()` trả `true` cho `Content`. Lịch sử xác nhận policy thêm `Content` ở commit `bfcc1fecd` (11/11/2026); mã và test không thuộc diff next-episode. Chưa kết luận test contract hay policy cần đổi.
- **Error Message**:
  ```
  java.lang.AssertionError
      at StartupLoadingPolicyTest.direct launches do not wait for home(StartupLoadingPolicyTest.kt:43)
  ```
- **Fix Applied**: Chưa sửa; độc lập với tính năng next-episode.
- **Prevention**: Cập nhật bảng route startup, policy splash và test contract cùng một thay đổi.
- **Status**: Deferred

---

## [2026-12-03 16:41] - Test Fail: Submit search giữ lại suggestions cũ

- **Type**: Logic / Process
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/search/SearchViewModel.kt:543`
- **Agent**: mon
- **Root Cause**: Khi live search đã có kết quả cho đúng query, `submitSearch()` lưu lịch sử rồi return sớm. Nhánh này không gọi `performSearch()`, nơi xóa suggestions theo mặc định, nên strip vẫn giữ `The Wolf of Wall Street`. Nhánh này có từ commit `523d592cc7` (09/11/2026) và không thuộc diff next-episode.
- **Error Message**:
  ```
  SearchViewModelSuggestionsTest > submitting retires the suggestions FAILED
  expected:<[]> but was:<[The Wolf of Wall Street]>
      at SearchViewModelSuggestionsTest.kt:145
  ```
- **Fix Applied**: Chưa sửa; deferred sang phạm vi SearchViewModel.
- **Prevention**: Đảm bảo fast path khi submit đồng bộ xóa trạng thái suggestions trước khi return; giữ test submit sau live search.
- **Status**: Deferred

---

## [2026-12-03 16:41] - Test Fail: Xóa query bị nhận nhầm là recomposition artifact

- **Type**: Logic / Process
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/search/SearchViewModel.kt:336`
- **Agent**: mon
- **Root Cause**: Sau khi nhập `wolf`, `lastNonEmptyQuery` cũng là `wolf`. Sự kiện người dùng xóa query thành chuỗi rỗng thỏa heuristic `isRecompositionArtifact`; hàm return trước `performSearch("")` và `fetchSuggestions("")`, nên suggestions cũ không bị xóa và submitted query không được reset. Heuristic có từ commit `5e0c9a0b3b` (09/11/2026); file này không thuộc diff next-episode.
- **Error Message**:
  ```
  SearchViewModelSuggestionsTest > clearing the field retires the suggestions and the submitted query FAILED
  expected:<[]> but was:<[The Wolf of Wall Street]>
      at SearchViewModelSuggestionsTest.kt:173
  ```
- **Fix Applied**: Chưa sửa; deferred sang phạm vi SearchViewModel.
- **Prevention**: Không suy luận sự kiện xóa thật chỉ từ giá trị query trước đó; kiểm tra riêng trạng thái nhập và thay đổi do recomposition.
- **Status**: Deferred

---

## [2026-12-03 16:41] - Test Fail: Hero runtime formatter gọi Android ICU stub trong JVM

- **Type**: Process / Test Fail
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/core/util/RuntimeFormat.kt:24`
- **Agent**: mon
- **Root Cause**: Hai test gọi `formatHeroRuntime()` trên local JVM. `MeasureFormat.getInstance()` thuộc Android framework mockable jar trả `null` khi `unitTests.isReturnDefaultValues = true`; lời gọi `.formatMeasures()` vì thế ném NPE. Đây là giới hạn môi trường unit test hiện tại; formatter/test không thuộc diff next-episode và lỗi này cũng xuất hiện trong full-suite trước đó.
- **Error Message**:
  ```
  HeroMetadataFormatterTest > formats hours and minutes FAILED
  HeroMetadataFormatterTest > drops the minute part when a runtime is whole hours FAILED
  java.lang.NullPointerException: MeasureFormat.getInstance(...) returned null
      at RuntimeFormat.kt:25
  ```
- **Fix Applied**: Chưa sửa; cần xử lý riêng test Android ICU (ví dụ chạy trên Android/Robolectric hoặc tách formatter thuần JVM).
- **Prevention**: Không gọi trực tiếp Android framework API từ test JVM thuần nếu không có implementation/mock tương ứng.
- **Status**: Deferred

---


## [2026-12-03 17:42] - Agent Error: Matcher thiếu helper và khai báo `refFp` trùng được phát hiện khi rà soát hậu review (timestamp gốc không còn; ghi nhận bổ sung)

- **Type**: Agent / Syntax
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt`
- **Agent**: mon
- **Root Cause**: Trong lượt chỉnh guard torrent pack, có lời gọi `isSafePackEpisodeCandidate` chưa có định nghĩa và một khai báo `refFp` bị lặp trong cùng phạm vi.
- **Error Message**:
  ```
  Static review: unresolved reference isSafePackEpisodeCandidate; conflicting duplicate declaration refFp
  ```
- **Fix Applied**: Thêm helper `internal isSafePackEpisodeCandidate` và bỏ khai báo `refFp` trùng. Chưa chạy compile/test sau hậu review theo ràng buộc hiện tại.
- **Prevention**: Sau khi thêm helper dùng chung, rà soát toàn bộ call sites và khai báo cục bộ liên quan trước khi kết thúc.
- **Status**: Fixed

---

## [2026-12-03 17:42] - Agent Error: Các lần sửa tài liệu trước dùng sai target hoặc metadata (timestamp gốc không còn; ghi nhận bổ sung)

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `PLAN-next-episode-source-matching.md`, `walkthrough.md`
- **Agent**: mon
- **Root Cause**: Một lần nhắm target controller vào sai file matcher; một lần gắn `ArtifactMetadata` cho plan trong repo; một batch chỉnh plan chứa target thuộc walkthrough nên các edit bị từ chối. Các lần gọi đều không áp dụng thay đổi tương ứng.
- **Error Message**:
  ```
  target content not found; ArtifactMetadata is only valid for artifact files; edits 9 and 10 target text from walkthrough.md
  ```
- **Fix Applied**: Chia thao tác theo đúng file; dùng metadata chỉ cho artifact và cập nhật tài liệu bằng phần append có đường dẫn tường minh.
- **Prevention**: Xác nhận `Path` của target trước khi sửa; chỉ gửi metadata cho artifact; không gộp target thuộc nhiều file trong một lần edit.
- **Status**: Fixed

---

## [2026-12-03 17:42] - Agent Error: Bảy lần gọi `write_file` thiếu trường `Path` (timestamp gốc không còn; ghi nhận bổ sung)

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `ERRORS.md`, `.agent/logs/errors-2026-12.md`
- **Agent**: mon
- **Root Cause**: Bảy lần gọi `write_file` dùng `Append`/`Content` nhưng bỏ trường bắt buộc `Path`, nên không có log nào được ghi.
- **Error Message**:
  ```
  missing property 'Path' (7 calls; no content was appended)
  ```
- **Fix Applied**: Ghi lại các sự việc vào cả hai error log bằng `Path` đầy đủ.
- **Prevention**: Trước mỗi lần gọi `write_file`, kiểm tra payload có đường dẫn tuyệt đối; không xem một lần gọi thất bại là đã ghi log.
- **Status**: Fixed

---

## [2026-12-03 17:42] - Agent Error: Một số thao tác đọc/timer trước đó bị từ chối (timestamp gốc không còn; ghi nhận bổ sung)

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (tool invocation)`
- **Agent**: mon
- **Root Cause**: Tóm tắt phiên trước ghi nhận một range `read_file` không hợp lệ và một timer conflict. Timestamp cùng thông báo gốc không còn trong phần ngữ cảnh được giữ lại; ghi nhận này dùng thời điểm tổng hợp lại.
- **Error Message**:
  ```
  Invalid read_file range; timer conflict (original output unavailable in the current context summary)
  ```
- **Fix Applied**: Tiếp tục bằng các khoảng đọc hợp lệ; không tạo lại timer.
- **Prevention**: Kiểm tra giới hạn range trước khi đọc và không tạo timer trùng khi đã có lịch đang hoạt động.
- **Status**: Fixed

---

## [2026-12-03 17:39] - Agent Error: `rg` không có trong PATH PowerShell (lặp lại)

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic command)`
- **Agent**: mon
- **Root Cause**: Lệnh tra fixture giả định `rg` khả dụng; PowerShell hiện tại không tìm thấy chương trình này. Cùng loại lỗi đã có mục ngày 03/12/2026 16:21.
- **Error Message**:
  ```
  rg : The term 'rg' is not recognized as the name of a cmdlet, function, script file, or operable program.
  ```
- **Fix Applied**: Đọc trực tiếp file fixture; không cần chạy lại lệnh tìm kiếm.
- **Prevention**: Thêm checklist vào `.agent/rules/debug.md`: kiểm tra lệnh ngoài bằng `Get-Command` trước khi dùng trong PowerShell, nếu thiếu thì dùng `Select-String`/cmdlet có sẵn.
- **Status**: Fixed

---

## [2026-12-03 17:39] - Static Review: Fixture torrent pack không cung cấp filename mà guard hiện yêu cầu

- **Type**: Logic / Agent
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt:493`; `app/src/test/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcherTest.kt:196`
- **Agent**: mon
- **Root Cause**: Fixture `matches pack infoHash and badges strongly within addon` kỳ vọng chọn `samePack` cùng `infoHash`, nhưng reference và candidate không đặt filename. Guard yêu cầu filename tập kế dự kiến cùng filename candidate khớp chính xác, nên loại `samePack` trước khi xếp hạng. Đây là mismatch tĩnh giữa fixture và guard; chưa xác nhận bằng lần chạy test.
- **Error Message**:
  ```
  Static trace: expectedNextFilename == null, so isSafePackEpisodeCandidate(samePack, refFp) returns false; the existing assertion expects samePack to rank first.
  ```
- **Fix Applied**: Không sửa code/test và không chạy test theo ràng buộc hiện tại; ghi rủi ro vào plan và walkthrough để xem lại hợp đồng an toàn khi được phép kiểm chứng.
- **Prevention**: Khi thêm guard an toàn cho torrent pack, đối chiếu fixture cũ có cùng `infoHash` và đảm bảo chúng thể hiện rõ nguồn filename cần thiết.
- **Status**: Investigating


## [2026-12-03 17:50] - Agent Error: Gọi `read_file` với khoảng dòng đảo ngược

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic read)`
- **Agent**: mon
- **Root Cause**: Tham số `StartLine=1020` lớn hơn `EndLine=260` do đảo thứ tự khoảng dòng.
- **Error Message**:
  ```
  invalid line range: StartLine 1020 is greater than EndLine 260
  ```
- **Fix Applied**: Đọc lại các phần cần thiết bằng khoảng dòng tăng dần; các lần đọc tiếp theo thành công.
- **Prevention**: Kiểm tra `StartLine <= EndLine` và số dòng thực tế trước khi gọi `read_file`.
- **Status**: Fixed

---

## [2026-12-03 17:52] - Agent Error: Đọc nhầm tên file `PlayerRuntimeControllerPlayback.kt`

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic read)`
- **Agent**: mon
- **Root Cause**: Tự suy đoán tên file sibling thay vì xác nhận tên file tồn tại trong workspace.
- **Error Message**:
  ```
  file does not exist
  ```
- **Fix Applied**: Tiếp tục truy vết qua các file player đã xác nhận tồn tại, gồm `PlayerRuntimeControllerMetadata.kt` và `PlayerRuntimeControllerStreams.kt`.
- **Prevention**: Xác nhận đường dẫn bằng danh sách file trong thư mục trước khi đọc file mới.
- **Status**: Fixed

---


## [2026-12-03 18:01] - Agent Error: Đọc sai đường dẫn `StreamRepository.kt`

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic read)`
- **Agent**: mon
- **Root Cause**: Tự đoán tên file repository thay vì xác nhận đường dẫn tồn tại; file được gọi không có trong workspace.
- **Error Message**:
  ```
  file does not exist: app/src/main/java/com/nuvio/tv/data/repository/StreamRepository.kt
  ```
- **Fix Applied**: Tiếp tục từ file `StreamSearchSessionCache.kt` đã xác nhận tồn tại; thao tác đọc nhầm không làm thay đổi mã nguồn.
- **Prevention**: Xác nhận tên file bằng danh sách file trong thư mục trước khi đọc.
- **Status**: Fixed

---


## [2026-12-03 18:02] - Agent Error: Gọi `read_file` với khoảng dòng không hợp lệ

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (diagnostic read)`
- **Agent**: mon
- **Root Cause**: Tham số dòng bắt đầu là 520 nhưng dòng kết thúc là 65 do đảo thứ tự khoảng đọc.
- **Error Message**:
  ```
  invalid line range: StartLine 520 is greater than EndLine 65
  ```
- **Fix Applied**: Không có nội dung nào được đọc hoặc sửa bởi lệnh lỗi; sẽ dùng tìm kiếm để xác định vị trí trước lần đọc kế tiếp.
- **Prevention**: Kiểm tra `StartLine <= EndLine` trước khi gọi công cụ đọc.
- **Status**: Fixed

---


## [2026-12-03 18:06] - Agent Error: Tạo timer review trùng lặp

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (timer scheduling)`
- **Agent**: mon
- **Root Cause**: Gọi thêm một timer với cùng điều kiện kết thúc sớm khi timer chờ reviewer đầu tiên vẫn đang hoạt động.
- **Error Message**:
  ```
  another active schedule task has a conflicting early termination condition
  ```
- **Fix Applied**: Giữ timer đầu tiên đang hoạt động; không tạo thêm timer.
- **Prevention**: Kiểm tra trạng thái lịch nền hiện có trước khi tạo timer khác cho cùng điều kiện.
- **Status**: Fixed

---
## [2026-12-03 18:14] - Agent Error: `rg` chưa có trong môi trường PowerShell

- **Type**: Process
- **Severity**: Low
- **File**: `N/A (diagnostic search)`
- **Agent**: mon
- **Root Cause**: Môi trường PowerShell hiện tại không cài hoặc không đưa `rg` vào `PATH`, nên lệnh tìm kiếm trả lỗi command not found.
- **Error Message**:
  ```
  rg : The term 'rg' is not recognized as the name of a cmdlet, function, script file, or operable program.
  ```
- **Fix Applied**: Dùng `Get-ChildItem` để xác định file và tiếp tục truy vết bằng `Select-String`/PowerShell.
- **Prevention**: Kiểm tra công cụ tìm kiếm có sẵn trước khi gọi; dùng PowerShell tích hợp khi `rg` không khả dụng.
- **Status**: Fixed

---


## [2026-12-03 18:30] - Agent Error: Bỏ sót Path khi cập nhật walkthrough

- **Type**: Agent / Process
- **Severity**: Low
- **File**: `N/A (artifact update)`
- **Agent**: mon
- **Root Cause**: Lệnh `write_file` cập nhật artifact thiếu trường bắt buộc `Path` nên bị từ chối validation.
- **Error Message**:
  ```
  missing property 'Path'
  ```
- **Fix Applied**: Gọi lại `write_file` với đường dẫn artifact đầy đủ và xác nhận nội dung đã được nối vào báo cáo.
- **Prevention**: Kiểm tra đủ `Path`, `Content` và metadata artifact trước khi cập nhật artifact.
- **Status**: Fixed

---
