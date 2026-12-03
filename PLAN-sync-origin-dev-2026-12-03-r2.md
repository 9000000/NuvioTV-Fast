# Kế Hoạch Đồng Bộ `origin/dev` → `tet2` (03/12/2026, đợt 2)

> [!IMPORTANT]
> **Phạm vi đã chốt:** lấy mọi commit reachable từ `origin/dev` mà `tet2` chưa có, tích hợp bằng merge commit, tạo backup trước khi merge, giữ nguyên tùy chỉnh `tet2`. Chỉ thay thế hành vi hiện tại khi đối chiếu cho thấy cập nhật mới tốt hơn; quyết định phải được ghi rõ theo từng tệp.
>
> **Trạng thái thực thi:** lần fetch cuối xác nhận `origin/dev` vẫn ở `feb23fefc9b1e5eea08446869bc66aa7865157ad`, đúng 7 commit source-only. Đã tạo merge commit `b8af070d83df9e50e90d63a1ad82299339d950d8` với parent 1 là HEAD cũ `8e3aa008ee3fdfd7b50d0057dd680b986f4c8515` và parent 2 là `origin/dev`; backup được giữ nguyên. Prebuilt đã được tải/xác minh theo manifest. Unit test Usenet đạt 72/72; `assembleFullDebug` và `assemblePlaystoreDebug` thành công. Không có thiết bị Android kết nối nên smoke test chưa chạy; chưa push.

## 1. Mục tiêu và tiêu chí hoàn thành

1. Đồng bộ các commit mới nhất từ `origin/dev` vào `tet2`, sau khi làm mới remote-tracking ref ngay trước khi thực thi.
2. Giữ nguyên cấu hình và hành vi riêng của `tet2`; không chọn nguyên một phía cho các tệp giao nhau.
3. Áp dụng cải tiến Usenet và MPV nếu kiểm toán xác nhận tương thích, đồng thời giữ nguyên các thay đổi khác của `tet2`.
4. Xử lý mọi textual conflict phát sinh; dù merge tự động sạch vẫn phải audit giao cắt ngữ nghĩa.
5. Chạy kiểm chứng tự động và smoke test phù hợp, tạo merge commit cùng báo cáo chi tiết, không tự push.

**Tiêu chí nghiệm thu:**

- Đã xác nhận lại SHA của `origin/dev` và danh sách commit chưa có trong `tet2` sau fetch.
- Có backup trỏ đúng HEAD `tet2` trước merge.
- Không còn conflict marker hoặc tệp unmerged.
- Các bản cập nhật Usenet, native engine và MPV được giữ hoặc điều chỉnh với lý do cụ thể; mọi tùy chỉnh `tet2` ngoài phạm vi được bảo toàn.
- Unit test Usenet và compile `FullDebug` + `PlaystoreDebug` đạt; smoke test được ghi rõ đã chạy hay còn pending.
- Báo cáo liệt kê từng commit, tệp, quyết định giữ/hòa trộn/thay thế và bằng chứng kiểm chứng.

## 2. Hiện trạng khảo sát

| Hạng mục | Trạng thái tại thời điểm lập kế hoạch |
|---|---|
| Nhánh hiện tại | `tet2` tại `8e3aa008e`; `origin/tet2` cùng SHA |
| Ref nguồn đã chọn | `origin/dev` tại `feb23fefc` (PR #5003) |
| Merge-base | `47ab676ed` |
| Commits chỉ có ở `origin/dev` | 7 commit; `tet2` đã chứa lịch sử riêng nên đây là merge, không phải fast-forward |
| Các ref `dev` còn lại | `upstream/dev` và nhánh local `dev` đang ở `47ab676ed`, chưa có commit mới hơn trong snapshot hiện tại |
| Mô phỏng merge | `git merge-tree --write-tree tet2 origin/dev` trả tree `81a77dd55199cdc6d3a8153f14d2826e76cce5a9`; không phát hiện textual conflict tại các ref hiện có |
| Tệp nguồn giao nhau | 7 tệp nguồn: 2 Kotlin, 2 test, 1 Gradle, 2 manifest/source descriptor native Usenet |
| Tùy chỉnh `tet2` trên giao cắt | Trong diff `47ab676ed..tet2`, `app/build.gradle.kts` là tệp giao cắt duy nhất có thay đổi riêng sau merge-base (149 dòng thay đổi). HEAD `tet2` đã dùng MPV `0.2.2`, giống `origin/dev`, nên merge không tạo diff Gradle; thay đổi chưa commit của người dùng hạ working copy xuống `0.2.1` được giữ riêng trong patch/stash đã xác minh. |
| Working tree | Sạch khi bắt đầu khảo sát. Trước khi thực thi, người dùng có một thay đổi chưa commit trong `app/build.gradle.kts` hạ MPV từ `0.2.2` xuống `0.2.1`; patch đã lưu/checksum và stash riêng sau backup. Plan, `task.md`, `ERRORS.md` nằm ngoài merge index. |

> [!WARNING]
> Lần fetch cuối trước merge commit xác nhận `origin/dev` không đổi so với snapshot `feb23fefc9b1e5eea08446869bc66aa7865157ad`; delta vẫn là 7 commit, merge-base `47ab676ed4bbd1066ddc4eaa02aaa7c1ca26b951`, không phát sinh tệp giao cắt hoặc textual conflict mới.

## 3. Commit trong snapshot hiện tại

| Commit | Nội dung |
|---|---|
| `871cb1c07` | Phân biệt tên Usenet trùng nhau bằng thông tin tập phim |
| `a6f23c6dc` | Xử lý bài đăng lại tên trần sau ngày phát sóng của series trùng tên |
| `3ac90716c` | Merge PR #4991: sửa phân biệt series trùng tên theo ngày phát sóng |
| `767976680` | Cập nhật Usenet engine để thay kết nối NNTP khi provider ngắt kết nối |
| `dea305928` | Nâng `mpv-android-lib` lên `0.2.2` |
| `a12156da4` | Merge PR #5002: sửa kết nối chết trong Usenet engine |
| `feb23fefc` | Merge PR #5003: nâng `mpv-android-lib` lên `0.2.2` |

## 4. Bản đồ thay đổi và nguyên tắc bảo toàn

| Tệp | Cập nhật dự kiến | Quyết định khi thực thi |
|---|---|---|
| `app/src/main/java/com/nuvio/tv/core/usenet/BuiltInUsenetService.kt` | Tra thông tin mùa/tập và ngày phát sóng để phân biệt series cùng tên | Hòa trộn logic mới sau khi kiểm tra timeout, cancellation, TMDB không trả dữ liệu và khả năng fallback; không làm đổi cấu hình nguồn Usenet hiện hữu ngoài yêu cầu |
| `app/src/main/java/com/nuvio/tv/core/usenet/NewznabProtocol.kt` | Quy tắc nhận diện tên trần, ngày tập và bài đăng lại | Nhận cải tiến nếu test chứng minh không gán nhầm release cho series khác; giữ tương thích với parser và quy tắc release hiện có |
| `app/src/test/java/com/nuvio/tv/core/usenet/BuiltInUsenetServiceTest.kt` | Regression test cho việc đối chiếu series/tập | Giữ các test upstream và bổ sung/chỉnh fixture nếu chúng không đại diện cho hành vi thực tế; không xóa kiểm thử hiện có của `tet2` |
| `app/src/test/java/com/nuvio/tv/core/usenet/NewznabProtocolTest.kt` | Regression test cho title, ngày phát sóng và bài repost | Kiểm tra cả trường hợp dương, âm, thiếu metadata và namesake |
| `native/usenet/engine-source.json` | Cập nhật nguồn/version Usenet engine | Nhận đúng revision nguồn mới; đối chiếu với binary/manifest được đóng gói |
| `native/usenet/prebuilt/manifest.json` | Cập nhật manifest artifact Usenet | Xác minh metadata/hash/version nhất quán với source descriptor và binary; không tự tạo lại artifact ngoài quy trình dự án |
| `app/build.gradle.kts` | `origin/dev` có commit nâng `mpv-android-lib` lên `0.2.2`, nhưng HEAD `tet2` đã ở `0.2.2`, nên merge tree không có thay đổi Gradle ròng và file không nằm trong staged diff. Tùy chỉnh chưa commit của người dùng hạ xuống `0.2.1` được giữ riêng trong stash đã xác minh; sau kiểm chứng sẽ khôi phục nguyên trạng và báo cáo rõ. Không chép đè cả file. |

## 5. Rủi ro và cách giảm thiểu

- **Remote ref đã cũ:** đã fetch `origin/dev` ngay trước bước chuẩn bị backup; SHA hiện tại trùng snapshot. Nếu remote tiến thêm trước lúc merge, fetch và tính lại phạm vi.
- **Merge sạch nhưng hành vi xung đột:** `merge-tree` hiện không báo textual conflict, nhưng `BuiltInUsenetService.kt`, `NewznabProtocol.kt`, native manifest và Gradle vẫn cần audit ngữ nghĩa sau merge.
- **TMDB chậm hoặc thiếu dữ liệu:** kiểm tra timeout có giới hạn, cancellation không bị nuốt và fallback không làm dừng các nguồn khác.
- **Native engine và manifest lệch nhau:** đối chiếu revision, checksum và quy trình lấy prebuilt trước khi build.
- **MPV dependency đổi API/runtime:** compile cả hai flavor và smoke test phát MPV; nếu lỗi hồi quy, không giữ nâng cấp một cách máy móc, ghi rõ bằng chứng và đề xuất.
- **Tài liệu đang sửa trong working tree:** không dùng `git reset`, `git clean` hoặc stash mù. Chụp lại `git status`; chỉ stage các tệp merge đã kiểm toán. Giữ riêng plan, `task.md` và nhật ký lỗi; không đưa chúng vào merge commit nếu chưa có chủ đích.
- **Thay đổi khác xuất hiện trong lúc chờ:** dừng trước merge nếu phát hiện tệp người dùng chỉnh sửa ngoài các tài liệu đã biết; xác định cách bảo toàn trước khi tiếp tục.

## 6. Lộ trình thực thi

```mermaid
flowchart TD
    A["Làm mới origin/dev và xác nhận phạm vi"] --> B["Tạo backup tet2 và khởi tạo merge"]
    B --> C["Hòa trộn Usenet cùng test"]
    B --> D["Cập nhật native engine và MPV"]
    C --> E["Audit diff, tùy chỉnh và conflict"]
    D --> E
    E --> F["Chạy unit test và compile hai flavor"]
    F --> G["Smoke test phát Usenet và MPV"]
    G --> H["Tạo merge commit, task và báo cáo"]
```

### Giai đoạn 1 — Làm mới nguồn và bảo toàn điểm khôi phục

1. Xác nhận đang ở `tet2`, ghi lại `git status --short` và SHA hiện tại.
2. Fetch `origin/dev`; ghi SHA mới, các commit source-only và danh sách tệp thay đổi.
3. Nếu phạm vi khác snapshot 7 commit, tính lại merge-base, `git merge-tree`, bảng tệp và rủi ro trước khi tiếp tục.
4. Tạo `backup-tet2-before-merge-20261203-r2` tại HEAD `tet2` hiện hành.
5. Khởi tạo merge `--no-commit --no-ff` từ `origin/dev`. Không stage tài liệu lập kế hoạch hoặc nhật ký lỗi.

### Giai đoạn 2 — Hòa trộn cải tiến Usenet

1. Rà soát `BuiltInUsenetService.kt` và `NewznabProtocol.kt` theo các commit PR #4991; kiểm tra logic namesake, air date, tên tập, metadata thiếu và timeout.
2. Nhận cập nhật engine dead-connection của PR #5002 cùng hai manifest/source descriptor; xác minh chúng cùng trỏ tới một artifact hợp lệ.
3. Rà hai test upstream; giữ regression coverage cho hành vi cũ và mới.
4. Nếu có textual conflict, giải từng khối theo hợp đồng hiện hành; không chọn `ours`/`theirs` toàn tệp.

### Giai đoạn 3 — Nâng MPV và giữ cấu hình `tet2`

1. Đổi riêng dependency MPV sang `0.2.2` nếu API và runtime tương thích.
2. So diff đầy đủ `app/build.gradle.kts` với HEAD trước merge để xác nhận mọi cấu hình `tet2` ngoài dòng dependency vẫn còn.
3. Ghi rõ kết luận giữ, sửa hoặc hoãn dependency bump cùng bằng chứng compile/smoke test.

### Giai đoạn 4 — Audit tích hợp

1. Rà toàn bộ diff merge, kể cả các tệp auto-merge không có marker.
2. Xác minh không có conflict marker, tệp unmerged, dependency hoặc manifest thừa/lệch.
3. So sánh các hành vi thay đổi với yêu cầu: bảo toàn tùy chỉnh; áp dụng cải tiến có lợi; báo rõ mọi thay thế.
4. Xác nhận các thay đổi tài liệu/log vẫn nằm ngoài index của merge commit.

### Giai đoạn 5 — Kiểm chứng tự động

1. Chạy `:app:testFullDebugUnitTest` với hai lớp test:
   - `com.nuvio.tv.core.usenet.BuiltInUsenetServiceTest`
   - `com.nuvio.tv.core.usenet.NewznabProtocolTest`
2. Compile `FullDebug` và `PlaystoreDebug`; rà cảnh báo/lỗi phát sinh từ MPV bump và native Usenet artifact.
3. Chạy `git diff --check`, kiểm tra `git status` và xác nhận phạm vi staged chỉ gồm các tệp tích hợp.
4. Nếu có failure, phân loại lỗi mới hay lỗi nền trước; ghi bằng chứng vào báo cáo và nhật ký lỗi theo quy tắc dự án.

### Giai đoạn 6 — Smoke test thủ công

- Tìm một series có tên trùng với series khác, có Newznab release tên trần cho các tập khác nhau; xác nhận kết quả đúng tập và không lấy nhầm bài đăng lại.
- Thử tình huống NNTP provider ngắt kết nối; xác nhận engine thay kết nối và các nguồn còn lại tiếp tục hoạt động.
- Phát một stream bằng MPV trên Android TV, kiểm tra khởi tạo, seek và đổi stream sau khi nâng dependency.
- Ghi rõ thiết bị, phiên bản, kết quả và mọi bước chưa thực hiện.

### Giai đoạn 7 — Chốt merge và báo cáo

1. Tạo merge commit trên `tet2` sau khi kiểm chứng hoàn tất.
2. Hoàn tất task list và tạo báo cáo mới tại `docs/merges/2026-12-03-origin-dev-sync-r2-report.md`; không ghi đè `docs/merges/2026-12-03-dev-sync-report.md` của đợt trước.
3. Báo cáo theo từng commit/tệp: upstream thay đổi gì, tùy chỉnh `tet2` nào được giữ, phần nào được thay thế/hòa trộn, lý do và bằng chứng test.
4. Không push remote nếu chưa có yêu cầu riêng.

## 7. Task distribution

| ID | Tác vụ | Vai trò | Phụ thuộc |
|---|---|---|---|
| `SYNC1203-R2-01` | Fetch `origin/dev`, xác nhận delta, ghi status, tạo backup và khởi tạo merge | Git Release Architect | — |
| `SYNC1203-R2-02` | Hòa trộn logic Usenet namesake/episode-date và hai regression test; xử lý conflict nếu phát sinh | Usenet Domain Engineer | `01` |
| `SYNC1203-R2-03` | Cập nhật Usenet engine source/manifest và nâng MPV dependency có điều kiện | Native Build & Playback Engineer | `01` |
| `SYNC1203-R2-04` | Audit merge diff, bảo toàn cấu hình `tet2`, kiểm tra conflict marker và tính nhất quán artifact | Quality Inspector | `02`, `03` |
| `SYNC1203-R2-05` | Chạy hai unit test Usenet và compile hai flavor; phân loại failure | Build Verification Engineer | `04` |
| `SYNC1203-R2-06` | Thực hiện smoke test Usenet/MPV trên thiết bị phù hợp và ghi kết quả | Playback QA Engineer | `05` |
| `SYNC1203-R2-07` | Tạo merge commit, cập nhật task/report và tổng kết quyết định từng tệp | Release Coordinator | `05`, `06` |

## 8. Trạng thái kế hoạch

- Checklist rút kinh nghiệm trong đợt này: đọc lại nội dung sát trước khi sửa tài liệu, ưu tiên target ngắn và duy nhất, kiểm tra `git check-ignore` cho file mới, rồi chạy `git diff --cached --check` trên đúng danh sách stage trước khi commit.

- Ref nguồn và phạm vi được người dùng xác nhận: `origin/dev`, tất cả commit chưa có trong `tet2`, merge commit có backup.
- Sau fetch: `origin/dev`=`feb23fefc9b1e5eea08446869bc66aa7865157ad`, `tet2`=`8e3aa008ee3fdfd7b50d0057dd680b986f4c8515`; merge-base=`47ab676ed4bbd1066ddc4eaa02aaa7c1ca26b951`; có 7 commit source-only, đúng 7 tệp dự kiến; `git merge-tree` cho tree `81a77dd55199cdc6d3a8153f14d2826e76cce5a9` và không báo textual conflict.
- Patch `.git/sync-backups/tet2-app-build-gradle-before-origin-dev-r2.patch` đã được lưu; SHA-256=`463A49EE7CF15C56D820BBE530A0AE28BCF12CCB072CE025DF84CB55D444BE20`; `git apply --reverse --check` và đối chiếu diff đều đạt.
- Đã tạo backup branch `backup-tet2-before-merge-20261203-r2` tại `8e3aa008ee3fdfd7b50d0057dd680b986f4c8515`, stash riêng đúng `app/build.gradle.kts` (stash `796e6cd54ccc3afd8c0ec5617e542ec657e51f80`) và khởi tạo merge `--no-commit --no-ff`. Merge tự động sạch; staged đúng 6 tệp Kotlin/test/native. Gradle không có diff ròng vì HEAD `tet2` và `origin/dev` đều dùng MPV `0.2.2`.
- Lý do thực thi trên checkout hiện tại: `tet2` đang được checkout và có thay đổi Gradle do người dùng cùng tài liệu kế hoạch/task/log trong working tree; tạo worktree bổ sung sẽ yêu cầu di chuyển/tích hợp nhánh đang checkout và tăng thao tác lên trạng thái dirty. Thực thi tại chỗ với patch đã xác minh, backup branch trước merge và stash giới hạn riêng tệp Gradle là đường đi ít rủi ro hơn. Chỉ stash sau khi backup, không đụng tới tài liệu.
- Native prebuilt checker phát hiện bốn `.so` cục bộ (ignored) có hash cũ, không khớp manifest mới. `native/usenet/scripts/fetch_prebuilts.py` đã tải các release asset theo pin và xác minh; `check_prebuilts.py` chạy lại đạt trên đủ bốn ABI. Lỗi đã được ghi trong `ERRORS.md` và cập nhật trạng thái Fixed.
- Unit test: `BuiltInUsenetServiceTest` + `NewznabProtocolTest` đạt 72 test, 0 failure/error/skip. `assembleFullDebug` và `assemblePlaystoreDebug` thành công; chỉ có warning AndroidManifest hiện hữu và warning Kotlin/dependency.
- `adb devices -l` chạy qua ADB trong Android SDK nhưng danh sách thiết bị trống; không thể smoke test. Lỗi cấu hình PATH của REA và đường dẫn skill con không tồn tại đã được ghi/cập nhật trong `ERRORS.md`; hướng dẫn Android CLI chung đã đọc.
- Merge commit `b8af070d83df9e50e90d63a1ad82299339d950d8` đã hoàn tất. Parent thứ nhất=`8e3aa008ee3fdfd7b50d0057dd680b986f4c8515`, parent thứ hai=`feb23fefc9b1e5eea08446869bc66aa7865157ad`; xác minh `origin/dev` là ancestor của HEAD, backup branch còn nguyên và không còn `MERGE_HEAD`. Tùy chỉnh MPV `0.2.1` vẫn được khôi phục ngoài commit. Chưa push.
