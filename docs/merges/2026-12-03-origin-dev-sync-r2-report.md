# Báo cáo đồng bộ `origin/dev` → `tet2` — đợt 2

**Ngày:** 03/12/2026
**Nhánh đích:** `tet2`
**Merge commit:** `b8af070d83df9e50e90d63a1ad82299339d950d8`
**Kết quả:** Đã tích hợp toàn bộ 7 commit có trên `origin/dev`; không push.

## Kết quả Git

| Hạng mục | Giá trị |
|---|---|
| HEAD trước merge / parent 1 | `8e3aa008ee3fdfd7b50d0057dd680b986f4c8515` |
| `origin/dev` sau lần fetch cuối | `feb23fefc9b1e5eea08446869bc66aa7865157ad` |
| Parent 2 của merge | `feb23fefc9b1e5eea08446869bc66aa7865157ad` |
| Merge-base | `47ab676ed4bbd1066ddc4eaa02aaa7c1ca26b951` |
| Backup trước merge | `backup-tet2-before-merge-20261203-r2` → `8e3aa008ee3fdfd7b50d0057dd680b986f4c8515` |
| Textual conflict | Không có; merge tự động sạch, 0 tệp unmerged |

Fetch cuối không phát hiện commit mới trên `origin/dev`. Sau merge đã xác minh parent thứ hai khớp chính xác với remote tip và `origin/dev` là ancestor của HEAD.

## Các commit được tích hợp

| Commit | Thay đổi |
|---|---|
| `871cb1c07` | Phân biệt release Usenet tên trần của series với series namesake bằng thông tin tập phim. |
| `a6f23c6dc` | Giữ cách xử lý repost tên trần sau khi tập của namesake đã phát sóng. |
| `3ac90716c` | Merge PR #4991 về đối chiếu series trùng tên và ngày phát sóng. |
| `767976680` | Thay kết nối NNTP khi provider ngắt kết nối trong Usenet engine. |
| `dea305928` | Nâng `mpv-android-lib` lên `0.2.2`. |
| `a12156da4` | Merge PR #5002 về kết nối chết trong Usenet engine. |
| `feb23fefc` | Merge PR #5003, xác nhận bump `mpv-android-lib` lên `0.2.2`. |

## Quyết định theo từng tệp

| Tệp | Quyết định và lý do |
|---|---|
| `app/src/main/java/com/nuvio/tv/core/usenet/BuiltInUsenetService.kt` | Nhận logic tra các series cùng tên và dữ kiện mùa/tập của series gốc lẫn namesake. Các truy vấn tập chạy song song, có giới hạn thời gian và vẫn giữ fallback khi metadata TMDB thiếu hoặc lỗi; cancellation được ném tiếp thay vì bị nuốt. Không ghi đè cấu hình nguồn Usenet riêng của `tet2`. |
| `app/src/main/java/com/nuvio/tv/core/usenet/NewznabProtocol.kt` | Nhận quy tắc phân loại release tên trần dựa trên tên tập, ngày phát sóng, thời điểm đăng và độ phổ biến của series. Quy tắc có thể loại một số repost tên trần của series cũ trong vòng 90 ngày sau tập tương ứng của namesake mới, tùy chênh lệch vote; đây là tradeoff được test upstream chủ ý khóa. |
| `app/src/test/java/com/nuvio/tv/core/usenet/BuiltInUsenetServiceTest.kt` | Giữ regression tests upstream cho metadata namesake/tập và các đường fallback; không xóa test hiện có của `tet2`. |
| `app/src/test/java/com/nuvio/tv/core/usenet/NewznabProtocolTest.kt` | Giữ regression tests cho release tên trần, tên tập, ngày phát sóng và repost; bao phủ hành vi chấp nhận/loại release theo namesake. |
| `native/usenet/engine-source.json` | Cập nhật source revision của engine từ `1f641985…` lên `b10299213fa8d9c04bd54c1c7db3250b98ea6d39`, theo thay đổi upstream xử lý kết nối NNTP chết. |
| `native/usenet/prebuilt/manifest.json` | Cập nhật source/release digest và SHA-256 của binary cho `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`. Các sidecar local cũ không khớp manifest sau merge nên đã được lấy lại bằng script chính thức; `check_prebuilts.py` xác nhận đủ bốn ABI. Checker xác minh hash binary; checksum của source archive chưa được kiểm tra độc lập ngoài quy trình hiện có. |
| `app/build.gradle.kts` | Không có thay đổi trong merge tree: cả HEAD `tet2` trước merge và `origin/dev` đều dùng MPV `0.2.2`. Thay đổi local của người dùng hạ dependency xuống `0.2.1` vẫn nằm ngoài merge commit, đã được khôi phục và đối chiếu nguyên trạng. Patch có SHA-256 `463A49EE7CF15C56D820BBE530A0AE28BCF12CCB072CE025DF84CB55D444BE20`; stash bảo toàn là `796e6cd54ccc3afd8c0ec5617e542ec657e51f80` (`stash@{0}`). |

## Kiểm chứng

- `:app:testFullDebugUnitTest` lọc `BuiltInUsenetServiceTest` và `NewznabProtocolTest`: **72 test, 0 failure, 0 error, 0 skipped**.
- `:app:assembleFullDebug`: **BUILD SUCCESSFUL**.
- `:app:assemblePlaystoreDebug`: **BUILD SUCCESSFUL**.
- `native/usenet/scripts/check_prebuilts.py`: thành công trên đủ bốn ABI sau khi tải lại sidecar theo manifest.
- `git diff --cached --check`, `git diff --check`: đạt; trước commit có đúng 6 tệp merge đã stage và 0 tệp unmerged.
- Sau commit: parent thứ nhất/parent thứ hai khớp SHA đã nêu; `origin/dev` là ancestor của HEAD; không còn `MERGE_HEAD`.
- Build có warning AndroidManifest (`extractNativeLibs`) cùng warning Kotlin/dependency; không có lỗi làm build thất bại.

Reviewer độc lập không ghi nhận lỗi chặn. Các giới hạn được ghi nhận: chưa có test riêng cho timeout treo hoặc cancellation của season lookup; quy tắc repost có tradeoff 90 ngày như mô tả ở trên.

## Smoke test và trạng thái cuối

Không có thiết bị Android kết nối (`adb devices -l` trả danh sách trống), nên chưa chạy smoke test phát MPV, seek/đổi stream hoặc thử NNTP reconnect trên thiết bị. Không suy diễn kết quả runtime từ build.

Các tài liệu kế hoạch, checklist và nhật ký lỗi được giữ ngoài merge commit và cập nhật trong commit tài liệu riêng. Tùy chỉnh `app/build.gradle.kts` của người dùng vẫn nằm ngoài commit tài liệu. Nhánh chưa được push.
