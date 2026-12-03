# Kế Hoạch Đồng Bộ `upstream/dev` Vào Nhánh `tet2` (02/12/2026 – 03/12/2026: `f03b74c75` → `47ab676ed`)

> [!IMPORTANT]
> **Phạm vi đồng bộ**:
> - Đợt sync tối 02/12/2026 (`74954e79c`) đã hợp nhất `upstream/dev` đến mốc `f03b74c75`.
> - Từ `f03b74c75` đến hiện tại (`08:49 03/12/2026`), `upstream/dev` (`NuvioMedia/NuvioTV`) đã tiến thêm **8 commit (3 PR + 1 commit trực tiếp)** tới `47ab676ed`, tác động lên **15 tệp** (`5` tệp xóa bỏ mã chẩn đoán Auth dư thừa, `4` tệp Kotlin/API/ViewModel/DataStore, `5` tệp i18n tiếng Ý, `1` tệp DTO).
> - Lưu ý về các nhánh `dev`: Nhánh `dev` cục bộ và `origin/dev` hiện đang ở `f03b74c75` (tụt 8 commit sau `upstream/dev`, 0 commit riêng). Kế hoạch này sẽ fast-forward nhánh `dev` cục bộ lên `47ab676ed` và hợp nhất `upstream/dev` (`47ab676ed`) vào `tet2`.
>
> **Nguyên tắc bất di bất dịch**:
> 1. **Giữ nguyên 100%** mọi tùy chỉnh riêng trên nhánh `tet2` (đặc biệt tối ưu cold-start xuất sớm `AuthState.FullAccount` trước khi xác thực mạng trong `AuthManager.kt`, `Dispatcher`/`ArcDns.onChange` trong `NetworkModule.kt`, toàn bộ tùy chỉnh `PlayerSettingsDataStore.kt` như `SubtitleFontOption`/TTS/Surround/TorrServer, bản vá thứ tự `markMediaRequested(url)` → `applyHeaders(url, headers)` & IPTV/Audio/TTS/CustomFonts trong `NuvioMpvSurfaceView.kt`, cùng `Nuvio TV` branding/cấu hình trong `values-it/strings.xml`).
> 2. **Áp dụng đầy đủ các cải tiến ưu việt từ `upstream/dev`**: gỡ bỏ hệ thống upload `AuthDiagnostics` nặng nề (~1.008 dòng code chết), sinh Moshi adapter compile-time cho `MDBListRatingDtos.kt` (PR #4995), đổi mặc định giải mã phần cứng MPV sang `HARDWARE_DIRECT` (`mediacodec`, PR #4999) và bổ sung bản dịch tiếng Ý (PR #4997).
> 3. **Báo cáo chi tiết** mọi điểm giữ nguyên, thay thế/nâng cấp và bằng chứng kiểm chứng build + unit tests.

---

## 1. Hiện Trạng Khảo Sát (Discovery & Terrain Analysis)

- **Nhánh hiện tại**: `tet2` tại `2a6d19bfd` (tag `v1.8.6`, đồng bộ `origin/tet2`, working tree sạch).
- **Merge-base hiện tại**: `f03b74c75` — *Merge pull request #4996 from scheperr/dev* (02/12/2026 15:49 +0100).
- **HEAD mới của `upstream/dev`**: `47ab676ed` — *Merge pull request #4999 from skoruppa/fix/mpv-hardware-direct-default* (02/12/2026 20:52 +0100).
- **Nhánh backup dự kiến**: `backup-tet2-before-merge-20261203` tại `2a6d19bfd`.
- **Kết quả mô phỏng hợp nhất read-only (`git merge-tree --write-tree HEAD upstream/dev`)**:
  - **1 tệp `CONFLICT` trực tiếp**: [AuthManager.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/auth/AuthManager.kt) (xung đột duy nhất tại khối `validateAuthenticatedSession`, nơi `tet2` đã tối ưu cold-start bằng cách gán `_authState.value = AuthState.FullAccount(...)` trước khi kiểm tra mạng).
  - **4 tệp auto-merge có giao cắt với tùy chỉnh `tet2`**:
    - [NetworkModule.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/di/NetworkModule.kt)
    - [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt)
    - [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt)
    - [values-it/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-it/strings.xml)
  - **10 tệp thuần `upstream/dev`**:
    - `AuthDiagnostics.kt`, `AuthDiagnosticReportApi.kt`, `AuthDiagnosticReportDto.kt`, `AuthDiagnosticReportRepository.kt` (bị xóa sạch).
    - `AccountViewModel.kt`, `MDBListRatingDtos.kt`, `values-it/audio_sync_strings.xml`, `values-it/strings_party.xml`, `values-it/strings_ratings.xml`, `values-it/strings_servers.xml`.
  - **Kiểm tra trước xung đột tài nguyên XML**: Quét thử toàn bộ khóa mới của PR #4997 trên `values-it/*.xml` cho kết quả **`Duplicates if merged: 0`**.

---

## 2. Đánh Giá Chi Tiết 4 Thay Đổi / PR Mới Từ `upstream/dev` (`f03b74c75..47ab676ed`)

| PR / Commit | Nội dung cải tiến từ `upstream/dev` | Mức độ tác động lên `tet2` | Quyết định xử lý (Giữ / Thay thế / Hòa trộn) |
|---|---|---|---|
| **`c980194ec`** *(tapframe)* | Gỡ bỏ toàn bộ cơ chế thu thập & upload `AuthDiagnostics` (`AuthDiagnostics.kt`, `AuthDiagnosticReportApi/Dto/Repository`, `provideAuthDiagnosticReportApi`), tự dọn tệp `auth_diagnostics_queue.jsonl` khi khởi tạo `AuthManager`. | **CONFLICT** tại `AuthManager.kt`; auto-merge sạch tại `NetworkModule.kt` & `AccountViewModel.kt`; xóa 4 tệp chẩn đoán Auth. | **Hòa trộn tối ưu**: Nhận 100% việc gỡ `AuthDiagnostics` (nhẹ app, bỏ queue/upload không cần thiết) **NHƯNG giữ nguyên** tối ưu cold-start của `tet2` ở `AuthManager.kt#L137-L149` (gán `_authState.value = AuthState.FullAccount(...)` trước `validateAuthenticatedSession(force = false)`). |
| **#4995** (`45a006d9a`) | Thêm `@JsonClass(generateAdapter = true)` cho `MDBListMediaRequestDto`, `MDBListMediaResponseDto`, `MDBListMediaRatingDto` trong `MDBListRatingDtos.kt`. | Thuần upstream, merge sạch 100%. | **Nhận 100%** (tăng tốc khởi động & giảm reflection Moshi; kiểm chứng kapt codegen vì `MDBListMediaResponseDto` có trường `keywords: List<Any?>?`). |
| **#4997** (`7168db182`) | Bổ sung bản dịch tiếng Ý còn thiếu ở Settings & Player (`values-it/*.xml`, +310 dòng). | Auto-merge tại `values-it/strings.xml`; 4 tệp `values-it/*.xml` thuần upstream. | **Nhận 100%** (giữ nguyên `app_name = Nuvio TV`, `formatted="false"`, bỏ `essential_p2p_streams` của `tet2`; đã xác nhận 0 trùng khóa với `values-it` hiện tại). |
| **#4999** (`47ab676ed`) | Đổi giá trị mặc định giải mã phần cứng MPV (`mpvHardwareDecodeMode`) từ `AUTO_SAFE` sang `HARDWARE_DIRECT` (`mediacodec`). | Auto-merge tại `PlayerSettingsDataStore.kt` và `NuvioMpvSurfaceView.kt`. | **Nâng cấp mặc định từ upstream**: Nhánh `tet2` chưa từng tùy biến giá trị mặc định này (`AUTO_SAFE` là mặc định cũ của upstream). Chuyển sang `HARDWARE_DIRECT` giúp MPV mặc định giải mã phần cứng trực tiếp nhanh hơn trên Android TV; người dùng đã lưu chế độ khác vẫn giữ nguyên cấu hình cũ. |

---

## 3. Phân Tích Rủi Ro & Chiến Lược Xử Lý

> [!WARNING]
> **Rủi ro #1 (Trung bình — `AuthManager.kt`)**:
> Nếu giải conflict bằng cách chọn nguyên nhánh `upstream/dev`, **sẽ làm mất tối ưu cold-start của `tet2`** (app sẽ bị kẹt màn hình trống ở `AuthState.Loading` suốt thời gian chờ gọi mạng `validateAuthenticatedSession()` mỗi lần mở app). Ngược lại, nếu giữ nguyên khối `HEAD` không xóa `finishStartupAuthDiagnostics(...)`, code sẽ **lỗi biên dịch** vì hàm đó đã bị upstream gỡ bỏ.
> **Cách xử lý**:
> - Giữ nguyên cấu trúc `tet2`:
>   ```kotlin
>   _authState.value = AuthState.FullAccount(userId = user.id, email = user.email!!)
>   if (validateAuthenticatedSession(force = false)) {
>       authSessionNoticeDataStore.markNuvioAuthenticated()
>   }
>   ```
> - Kiểm tra bằng `git grep` xác nhận **0 tham chiếu còn sót** tới `AuthDiagnostics`, `AuthDiagnosticReport*`, `finishStartupAuthDiagnostics` trong toàn bộ `app/src/main/java` và `app/src/test/java` (chỉ còn các dòng gợi ý cũ trong `baseline-prof.txt` không ảnh hưởng biên dịch).

> [!IMPORTANT]
> **Rủi ro #2 (Thấp — `MDBListRatingDtos.kt` & Moshi Codegen kapt)**:
> PR #4995 gắn `@JsonClass(generateAdapter = true)` lên `MDBListMediaResponseDto`, vốn có trường `val keywords: List<Any?>? = null`. Vì `app/build.gradle.kts` dùng `kapt` cho `moshi-kotlin-codegen`, bắt buộc chạy biên dịch đầy đủ cả `FullDebug` và `PlaystoreDebug` cùng `MDBListMediaResponseDtoTest` để bảo đảm kapt sinh adapter không lỗi.

> [!IMPORTANT]
> **Rủi ro #3 (Thấp — 4 Tệp Auto-Merge Giao Cắt Với `tet2`)**:
> - [NetworkModule.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/di/NetworkModule.kt): Kiểm tra `Dispatcher(maxRequests = 32, maxRequestsPerHost = 12)` và `ArcDns.onChange(...)` của `tet2` còn nguyên vẹn sau khi gỡ `provideAuthDiagnosticReportApi`.
> - [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt): Kiểm tra toàn bộ `SubtitleFontOption`, `tts*`, `surround*`, `deniedCodecHandling` còn nguyên và chỉ 2 chỗ đổi sang `HARDWARE_DIRECT`.
> - [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt): Kiểm tra giữ nguyên bản vá `markMediaRequested(url)` → `applyHeaders(url, headers)` + `IptvHeaderProvider` + TTS/Audio/Cache metrics/CustomFonts.
> - [values-it/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-it/strings.xml): Quét XML trùng khóa trên toàn bộ mọi thư mục `app/src/main/res/values*/*.xml` (bao gồm `audio_sync_strings.xml`, `strings_party.xml`, `strings_ratings.xml`, `strings_servers.xml`).

---

## 4. Chuỗi Phụ Thuộc & Lộ Trình Thực Thi (Phase-by-Phase Breakdown)

```mermaid
flowchart LR
    P1["Phase 1: Backup & Merge<br/>backup-tet2-before-merge-20261203<br/>dev -> 47ab676ed"] --> P2["Phase 2: Giải Conflict & Rà Soát<br/>AuthManager.kt + 4 Auto-Merge<br/>+ Xác nhận xóa AuthDiagnostics"]
    P2 --> P3["Phase 3: Quét XML & Biên Dịch<br/>All values*/*.xml + FullDebug<br/>+ PlaystoreDebug + Moshi Codegen"]
    P3 --> P4["Phase 4: Unit Tests Kiểm Chứng<br/>Auth, MDBList, PlayerSettings,<br/>MPV UA Fallback, TTS"]
    P4 --> P5["Phase 5: Đóng Gói Commit & Báo Cáo<br/>Merge Commit + Walkthrough"]
```

### Phase 1: Tạo nhánh dự phòng, đồng bộ `dev` cục bộ & khởi tạo Merge
- Tạo nhánh `backup-tet2-before-merge-20261203` tại `2a6d19bfd`.
- Fast-forward nhánh `dev` cục bộ lên `upstream/dev` (`47ab676ed`).
- Chạy `git merge --no-commit --no-ff upstream/dev` trên `tet2`.

### Phase 2: Giải quyết xung đột `AuthManager.kt` & Kiểm toán 4 tệp auto-merge
- Giải conflict duy nhất tại `AuthManager.kt` (giữ `_authState.value = AuthState.FullAccount(...)` trước `validateAuthenticatedSession(force = false)`, nhận bỏ toàn bộ `AuthDiagnostics`).
- Kiểm tra diff của 4 tệp auto-merge giao cắt (`NetworkModule.kt`, `PlayerSettingsDataStore.kt`, `NuvioMpvSurfaceView.kt`, `values-it/strings.xml`) và `AccountViewModel.kt`, `MDBListRatingDtos.kt`.
- Chạy `git grep` xác nhận không còn tham chiếu code chết tới các lớp `AuthDiagnostics*` / `AuthDiagnosticReport*` đã bị xóa.

### Phase 3: Kiểm tra tài nguyên XML & Biên dịch đa flavor
- Chạy script Python quét toàn bộ thư mục `app/src/main/res/values*/*.xml` (kiểm tra trùng khóa theo từng namespace ngôn ngữ và 0 conflict marker).
- Biên dịch kiểm tra cả 2 flavor + kapt Moshi codegen:
  - `.\gradlew.bat :app:compileFullDebugKotlin :app:compileFullDebugJavaWithJavac :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:mergeFullDebugResources`

### Phase 4: Kế Hoạch Kiểm Chứng (Verification Plan)
1. **Unit Tests tự động (Automated Tests)**:
   - Chạy bộ test cho các module bị tác động + tùy chỉnh `tet2`:
     - `com.nuvio.tv.core.auth.*` (`AuthRefreshResponsePolicyTest`, `AuthSessionValidationPolicyTest`, `SupabaseAuthSessionTest`)
     - `com.nuvio.tv.data.remote.dto.mdblist.*` (`MDBListMediaResponseDtoTest`) & `com.nuvio.tv.data.mdblist.*`
     - `com.nuvio.tv.data.local.PlayerSettings*`
     - `com.nuvio.tv.ui.screens.player.UserAgentFallbackTest`
     - `com.nuvio.tv.core.tts.*`
2. **Kiểm tra thủ công trên Android TV (Manual Checklist)**:
   - Mở app khi đã đăng nhập sẵn → xác nhận vào thẳng màn hình chính không bị khựng chờ `AuthState.Loading`.
   - Mở Tài khoản / Đăng nhập QR → xác nhận đăng nhập, poll và đăng xuất hoạt động bình thường không lỗi DI/Hilt.
   - Mở Cài đặt Phát lại → kiểm tra mục *Giải mã phần cứng (chỉ MPV)* hiển thị mặc định mới `Phần cứng (trực tiếp) (mediacodec)` với cài đặt mới, và phát thử luồng MPV + Live TV IPTV xác nhận mượt và không lỗi.
   - Kiểm tra màn hình chi tiết phim có điểm MDBList → xác nhận parse JSON bình thường.

### Phase 5: Hoàn Tất Merge Commit & Báo Cáo Chi Tiết
- Kiểm tra `git status` sạch, tạo merge commit chuẩn trên `tet2` + cập nhật `task.md` (không tự động `git push`).
- Báo cáo chi tiết từng điểm giữ nguyên, thay thế/nâng cấp và kết quả kiểm chứng.

---

## 5. Bảng Phân Công Tác Vụ (Task Distribution)

| ID | Tác vụ | Phạm vi / Tệp | Phụ thuộc |
|---|---|---|---|
| `SYNC1203-01` | Tạo `backup-tet2-before-merge-20261203`, fast-forward `dev` cục bộ lên `47ab676ed`, chạy `git merge --no-commit --no-ff upstream/dev` | Git | Không |
| `SYNC1203-02` | Giải conflict `AuthManager.kt` (giữ early `_authState` cold-start của `tet2`, gỡ `AuthDiagnostics` theo upstream) | `AuthManager.kt` | `01` |
| `SYNC1203-03` | Kiểm toán 4 tệp auto-merge giao cắt (`NetworkModule.kt`, `PlayerSettingsDataStore.kt`, `NuvioMpvSurfaceView.kt`, `values-it/strings.xml`) + xác nhận 0 tham chiếu dead-code AuthDiagnostics | 5+ tệp auto-merge | `01` |
| `SYNC1203-04` | Quét trùng khóa toàn bộ `app/src/main/res/values*/*.xml` & biên dịch kiểm tra `FullDebug`, `PlaystoreDebug`, `UnitTestKotlin`, `mergeFullDebugResources` (bao gồm Moshi kapt `MDBListRatingDtos`) | XML / Gradle | `02`, `03` |
| `SYNC1203-05` | Chạy Unit Test (`core.auth.*`, `mdblist.*`, `PlayerSettings*`, `UserAgentFallbackTest`, `core.tts.*`) | Gradle Test | `04` |
| `SYNC1203-06` | Tạo commit merge sạch trên `tet2`, cập nhật `task.md` và xuất báo cáo chi tiết | Git / Báo cáo | `05` |
