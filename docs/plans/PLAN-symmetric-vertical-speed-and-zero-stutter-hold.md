# PLAN: Cân Bằng Tốc Độ Bấm Lên = Bấm Xuống & Xóa Khựng ~1 Giây Đầu Khi Giữ Phím 4 Hướng (Kiểm Chứng Bằng Log Mi Box `192.168.7.142`)

> [!IMPORTANT]
> **Trạng thái ADB Mi Box 4 (`192.168.7.142:5555`, package `com.nuvio.tv.fast`)**:
> Đã kết nối ADB, reset `dumpsys gfxinfo com.nuvio.tv.fast` và bật tiến trình ghi `logcat -v threadtime` nền vào file scratch để bạn thao tác test trực tiếp trên Mi Box (nhấn đơn Lên/Xuống, nhấn giữ cả 4 hướng). Sau khi bạn báo **"xong"**, mình sẽ đọc toàn bộ log + chụp `dumpsys gfxinfo` để xác nhận chính xác nguyên nhân trước khi sửa code.

---

## 1. Mục tiêu (Goals)

1. **Tốc độ di chuyển Bấm Lên = Bấm Xuống tuyệt đối** (cả bấm từng bước lẫn nhấn giữ liên tục) trên cả **Modern Home** (`ModernHomeVerticalGridView`) và **Classic Home** (`ClassicHomeVerticalGridView`).
2. **Xóa hiện tượng khựng trong ~1 giây đầu khi bắt đầu nhấn giữ cả 4 hướng** (Lên / Xuống / Trái / Phải) trên Mi Box 4 / Sony BRAVIA, để ngay từ nhịp giữ đầu tiên đã vào quỹ đạo 60fps mượt mà.
3. **Không phá vỡ các tối ưu đã đạt**: giữ tốc độ giữ phím chuẩn 60fps (`115 ms / 140 ms`), giữ tái chế 2 tầng (`rowPool` + `sharedCardPool`), giữ `HomeStartCalm`, `HomePosterLoadingInterceptor`, `550 ms` Hero settle, Back 1x, Sidebar, expand card + trailer, và **Diff Budget Gate `PASSED`**.

---

## 2. Chẩn đoán Gốc rễ Sơ bộ (Từ Mã nguồn — Sẽ Đối chiếu Với Log Mi Box)

```mermaid
flowchart TD
    subgraph Asym["1. Bat doi xung LEN vs XUONG"]
        D["Bam/giu XUONG (row + 1)"] --> DV["Child dang nam SAN trong viewport"]
        DV --> DS["GridLayoutManager goi smoothScrollBy -> 140ms\n+ focusRowViewHolderDirect ngat nhip o buoc don"]
        U["Bam/giu LEN (row - 1)"] --> UV["Child da KHUAT khoi mep tren (y < 0)"]
        UV --> US["GridLayoutManager khong di qua smoothScrollBy\n-> chay GridLinearSmoothScroller mac dinh nhanh hon!"]
    end

    subgraph Stutter["2. Khung ~1 giay dau khi giu 4 huong"]
        S1["Buoc 0 (DecelerateInterpolator) -> tre ~450ms -> repeat 1 (Linear)"]
        S2["Giu doc: goi onActiveRowTargetChanged + onFastScrollingChanged(true)\n-> kich hoat Compose recompose & LaunchedEffect(550ms) moi 115ms!"]
        S3["rowPool & cardPool chua day trong 1s dau\n-> onCreateViewHolder don dap tren Main Thread"]
        S4["Giu ngang: tao CardViewHolder moi + requestLayout hoan smoothScroll\n+ trich mau / redraw focus ring o nhip dau"]
    end
```

### Chi tiết từng điểm nghi phạm trong mã nguồn

| Hiện tượng | Vị trí mã nguồn | Nguyên nhân kỹ thuật |
|---|---|---|
| **Bấm LÊN nhanh hơn bấm XUỐNG** | [ModernHomeVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt#L194-L200), `#L350-L498`<br>[ClassicHomeVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeVerticalGridView.kt#L168-L174), `#L300-L435` | 1. Do hàng đang chọn neo sát đỉnh (`windowAlignmentOffset = 0`), hàng phía trên (`idx - 1`) đã bị detach khỏi layout (`findViewByPosition(idx - 1) == null`). Khi gọi `setSelectedPositionSmooth(idx - 1)`, Leanback `GridLayoutManager` **không gọi `smoothScrollBy(dx, dy)`** mà tạo `GridLinearSmoothScroller` nội bộ (chạy tốc độ mặc định nhanh hơn `140 ms`!). Trong khi đi **XUỐNG**, hàng `idx + 1` đang có sẵn trong viewport nên đi qua `smoothScrollBy` `140 ms` + ở bước đơn còn bị `focusRowViewHolderDirect()` → `grid.requestFocus()` chen vào giữa chừng.<br>2. Đi xuống còn phải nạp hàng mới ở đáy viewport (`onBindViewHolder` + decode ảnh mới), còn đi lên dùng lại hàng vừa trượt qua nên ít trễ hơn. |
| **Khựng ~1s đầu khi giữ phím DỌC** | [ModernHomeVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt#L465-L495)<br>[FastModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt#L510-L535) | 1. Trong `onVerticalHoldRepeat`, mỗi `115 ms` đều gọi `onActiveRowTargetChanged(...)` → cập nhật Compose state `activeRowKey` / `activeItemIndex` → kéo theo `ModernHomeContent` chạy lại `derivedStateOf` + hủy/tạo `LaunchedEffect(currentHeroFocusKey)` liên tục trong lúc giữ phím!<br>2. Ở nhịp `repeatCount == 1`, gọi `onFastScrollingChanged(true)` làm đổi `LocalFastScrollActive` → kích hoạt 1 đợt Compose recomposition ngay giây đầu.<br>3. `rowPool` ban đầu mới có 2–3 `ModernHomeRowViewHolder`; khi mới giữ phím đi qua 3–4 hàng đầu phải chạy `onCreateViewHolder` (tạo mới `ModernInteropHorizontalGridView` + `ModernRowFloatingFocusRingView` + `LeanbackRowAdapter`) trên main thread — sau ~1s pool đủ 5–6 hàng thì hết tạo mới nên mượt hẳn. |
| **Khựng ~1s đầu khi giữ phím NGANG** | [ModernInteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt#L1140-L1255)<br>[InteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt#L680-L775)<br>[LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt) | 1. Bước `repeatCount == 0` chạy `DecelerateInterpolator` (giảm tốc về 0) + kích hoạt trích màu `LeanbackColorEngine` + cập nhật Compose state; đến ~450 ms sau `repeatCount == 1` mới chuyển sang `LinearInterpolator` `140 ms` → tạo cảm giác "đi 1 bước → khựng dừng → bật sang trượt đều".<br>2. Trong 3–5 thẻ ngang đầu chưa nằm sẵn trong `sharedCardPool`, `onCreateViewHolder` tạo hàng loạt `LeanbackCardViewHolder` + inflate View con + layout pass làm `isLayoutRequested == true`, khiến `dispatchSelectedPosition` phải hoãn 1–2 frame liên tiếp trong giây đầu! |

> [!WARNING]
> **Nguyên tắc kiểm chứng (theo `debug.md`)**:
> Không phỏng đoán mù quáng — **Phase 0** sẽ đọc trực tiếp `mibox_nav_logcat.txt` + `dumpsys gfxinfo com.nuvio.tv.fast` sau khi bạn test xong trên Mi Box để xác nhận có thêm `Choreographer: Skipped frames`, `GC` pause, `OpenGLRenderer`, hay `GridLayoutManager` warning nào khác không rồi mới áp dụng bản vá.

---

## 3. Kế hoạch Triển khai Theo Giai đoạn (Phase-by-Phase)

### Phase 0: Kết quả Phân tích Log & `gfxinfo` Thực tế Trên Mi Box 4 (`192.168.7.142`, PID `17459`)

> [!IMPORTANT]
> **Số liệu đo trực tiếp trên Mi Box 4 (`com.nuvio.tv.fast` v`1.9.17`)**:
> - **Bộ nhớ & View**: chỉ **`245` views** (`213.12 KB` DisplayList), **`146.9 MB` PSS**, **`40.16 MB` GPU**, `0` software layers, **0 lỗi crash/exception Leanback**.
> - **Khung hình (`dumpsys gfxinfo`)**: `5.990` frames, `Janky frames: 1.462 (24.41%)`, `50th: 13 ms`, `90th: 22 ms`, `95th: 28 ms`, **`99th: 53 ms`** (có **`4` frame `150 ms`**, `1` frame `117 ms`, `139` `Slow UI thread`, `46` `Slow issue draw commands`, `20` `Slow bitmap uploads`).
> - **Bằng chứng logcat (`mibox_nav_logcat.txt`) — Xác nhận thêm 2 nguyên nhân trực tiếp gây khựng lúc giữ phím**:
>   1. **Bão `NativeAlloc / Background concurrent copying GC` dài `478 ms – 1.328 s` liên tục trong lúc giữ phím** (`16:26:16` `1.210s`, `16:26:19` `1.025s`, `16:28:34` `1.328s`, `16:28:36` `815ms` với `52–106` LOS object mỗi đợt!):
>      - Khi đang giữ **dọc** (`16:28:32.510–33.482`), `onVerticalHoldRepeat` vẫn gọi `onRequestLazyForRowIndex` + `onActiveRowTargetChanged` mỗi `115 ms` → kích hoạt `HomeViewModel` tải & giải mã JSON tới **5 catalog cùng lúc** ngay trong lúc trượt (`209k–357k` AllocSpace objects = `12 MB` rác liên tục!).
>      - Khi đang giữ **ngang**, `LeanbackRowAdapter.onFocusedPositionChanged` vẫn bắn prefetch ngang mỗi `3` thẻ (`HORIZONTAL_HOLD_PREFETCH_STRIDE = 3`) → giải mã hàng loạt bitmap mới tạo `LOS objects` gây `NativeAlloc GC` ngay lúc giữ phím!
>   2. **Bất đối xứng LÊN vs XUỐNG + khựng chuyển pha `repeatCount 0 → 1`**:
>      - Đi **LÊN**: hàng `idx - 1` đã bị gỡ khỏi layout mép trên (`top < 0`) → `GridLayoutManager` bỏ qua `smoothScrollBy` `140 ms` và chạy `GridLinearSmoothScroller` nội bộ nhanh hơn hẳn đi **XUỐNG** (nơi hàng `idx + 1` đang hiện sẵn và đi qua `smoothScrollBy` `140 ms`).
>      - Chuyển pha bước 0 (`DecelerateInterpolator`) → `repeatCount == 1` + `onCreateViewHolder` dồn dập khi `rowPool`/`cardPool` chưa ấm tạo các cú giật `53–150 ms` trong ~1 giây đầu.

#### Điều chỉnh bổ sung vào Phase 2 từ bằng chứng log Mi Box:
- **Bổ sung `T2.4`**: Trong `ModernHomeVerticalGridView.onVerticalHoldRepeat` (và `ClassicHomeVerticalGridView`), **KHÔNG gọi `onRequestLazyForRowIndex` trong lúc đang giữ phím** — chỉ gọi 1 lần sau khi thả phím (`endVerticalHoldScroll()`) để cắt đứt hoàn toàn bão JSON `12 MB` + `GC 1.3s` khi lướt dọc!
- **Bổ sung `T2.5`**: Trong `LeanbackRowAdapter.onFocusedPositionChanged` (và `LeanbackUniversalAdapter`), **dừng prefetch nền hoàn toàn khi `isHoldingHorizontalKey == true`** (chỉ prefetch sau khi thả phím ở `onScrollSettled()`), cắt đứt bão `LOS objects` / `NativeAlloc GC` khi giữ Trái/Phải!

### Phase 1: Cân Bằng Tuyệt Đối Tốc Độ Bấm LÊN = Bấm XUỐNG
| ID | File | Thay đổi dự kiến |
|---|---|---|
| `T1.1` | `ModernHomeVerticalGridView.kt` & `ClassicHomeVerticalGridView.kt` | - Cấu hình **`extraLayoutSpace`** (một khoảng bằng ~1 chiều cao hàng ở cả phía trên và dưới) để hàng `currentIdx - 1` ngay phía trên mép trên **vẫn được giữ trong layout** giống hệt hàng `currentIdx + 1` phía dưới.<br>- Ghi đè / điều phối **1 đường cuộn thống nhất** cho cả UP và DOWN:<br>  • **Bước đơn (`stepRow`)**: dùng cùng `VERTICAL_STEP_SCROLL_DURATION_MS` (ví dụ **`165 ms`** với `DecelerateInterpolator` nhẹ hoặc `FastOutSlowInInterpolator`) cho cả 2 chiều, áp dụng qua cả `smoothScrollBy` lẫn custom `LinearSmoothScroller` khi target ngoài layout.<br>  • **Giữ phím (`onVerticalHoldRepeat`)**: dùng cùng `VERTICAL_HOLD_SCROLL_DURATION_MS = 140 ms` (`LinearInterpolator`) + nhịp `115 ms` cho cả UP và DOWN, ép đi qua cùng một `SmoothScroller` / `smoothScrollBy` (tuyệt đối không để Leanback tự fallback về `GridLinearSmoothScroller` tốc độ khác khi đi lên!). |
| `T1.2` | `ModernHomeVerticalGridView.kt` & `ClassicHomeVerticalGridView.kt` | - Đồng nhất thời điểm cấp focus khi bấm đơn (`stepRow`): tránh trường hợp bấm XUỐNG gọi `grid.requestFocus()` ngay lúc `SmoothScroller` vừa khởi chạy làm `onRequestChildFocus()` cắt ngang animation, trong khi bấm LÊN thì đợi layout xong mới focus! |

### Phase 2: Triệt Tiêu Khựng ~1 Giây Đầu Khi Giữ Phím Cả 4 Hướng
| ID | File | Thay đổi dự kiến |
|---|---|---|
| `T2.1` | `ModernHomeVerticalGridView.kt` & `ClassicHomeVerticalGridView.kt` | **Hoãn cập nhật Compose state khi đang giữ phím dọc** (đối xứng với hướng ngang): trong `onVerticalHoldRepeat`, chỉ cập nhật biến native `pendingFocusRowIndex` / `pendingFocusRowKey`, **KHÔNG** gọi `onActiveRowTargetChanged` (Compose state) và **KHÔNG** spam `onFastScrollingChanged` trên mỗi bước `115 ms` — chỉ flush 1 lần duy nhất khi thả phím (`endVerticalHoldScroll()`)! |
| `T2.2` | `ModernHomeRowsAdapter.kt`, `ClassicHomeRowsAdapter.kt`, `FastModernHomeRowsList.kt`, `ClassicHomeContent.kt` | **Pre-warm nhẹ `rowPool` + `cardPool` lúc rảnh (sau `HomeStartCalm`)**: dùng `Choreographer` / `postOnAnimation` tạo sẵn từng cái một (tối đa 1 ViewHolder/frame để không drop frame):<br>- `2–3` `ModernHomeRowViewHolder` / `ClassicRowViewHolder` vào `rowPool`<br>- `8–12` `LeanbackCardViewHolder` / `LeanbackPosterViewHolder` vào `sharedCardPool`<br>→ Khi bạn bắt đầu nhấn giữ bất kỳ hướng nào, 100% ViewHolder đã nằm sẵn trong pool, không bị burst `onCreateViewHolder` trong 1 giây đầu! |
| `T2.3` | `ModernInteropHorizontalGridView.kt` & `InteropHorizontalGridView.kt` | - Đặt `extraLayoutSpace` ngang (~1.5× chiều rộng card) cho các hàng ngang đang hiển thị để thẻ kế tiếp đã bind sẵn trước khi trượt tới, giảm tối đa `isLayoutRequested == true` trong giây đầu.<br>- Thống nhất tốc độ bước đơn (`HORIZONTAL_STEP_SCROLL_DURATION_MS`, ví dụ `155 ms`) với bước giữ (`140 ms`) để chuyển tiếp từ `repeatCount == 0` sang `repeatCount >= 1` mượt liền mạch, không bị cảm giác "phanh cứng rồi mới chạy lại".<br>- Tránh trigger trích màu `LeanbackColorEngine` hoặc cập nhật focus ring thừa ngay ở khung hình bắt đầu hold. |

### Phase 3: Kiểm Thử Tự Động, Diff Budget Gate & Xác Minh Trên Mi Box 4
| ID | Hạng mục | Tiêu chí đạt |
|---|---|---|
| `T3.1` | Unit Tests | Bổ sung test đối xứng UP/DOWN duration & step policy trong `ModernHomeVerticalStepHandoffPolicyTest.kt` và `LeanbackCoreOptimizationTest.kt`; chạy full bộ test Home/Leanback/Image (`BUILD SUCCESSFUL`). |
| `T3.2` | Diff Budget Gate & Build | `scripts\check-upstream-diff-budget.ps1` → `PASSED`; chạy tuần tự `:app:compilePlaystoreDebugKotlin` → `:app:assembleFullRelease`. |
| `T3.3` | Kiểm chứng thực tế trên Mi Box 4 (`192.168.7.142`) | Cài bản mới bằng `adb install -r` (không xóa dữ liệu) hoặc gửi APK để bạn tự test, đo lại `dumpsys gfxinfo com.nuvio.tv.fast` so sánh Trước vs Sau: (1) tốc độ Lên == Xuống, (2) không còn khựng ~1s đầu ở cả 4 hướng. |

---

## 4. Phân bổ Công việc (Surgical Task Distribution)

| Giai đoạn | Task IDs | Phụ trách | Tập tin chính |
|---|---|---|---|
| **Phase 0** | `T0.1` – `T0.2` | Debugger / Profiler | `mibox_nav_logcat.txt`, `dumpsys gfxinfo` |
| **Phase 1** | `T1.1` – `T1.2` | Leanback Vertical Specialist | `ModernHomeVerticalGridView.kt`, `ClassicHomeVerticalGridView.kt` |
| **Phase 2** | `T2.1` – `T2.3` | TV Performance / Pool Specialist | `ModernHomeRowsAdapter.kt`, `ClassicHomeRowsAdapter.kt`, `ModernInteropHorizontalGridView.kt`, `InteropHorizontalGridView.kt`, `FastModernHomeRowsList.kt`, `ClassicHomeContent.kt` |
| **Phase 3** | `T3.1` – `T3.3` | QA / Verification | `ModernHomeVerticalStepHandoffPolicyTest.kt`, `LeanbackCoreOptimizationTest.kt`, APK `1.9.17` |

---

## 5. Xác nhận Tuân thủ (Plan Validation & Sign-off)

- [x] **Không sửa code trong bước `/plan`**: chỉ phân tích, lập kế hoạch và bật ghi log ADB Mi Box theo yêu cầu.
- [x] **Diff Budget Gate an toàn**: chỉ sửa các file fork-only và các container Leanback/Home trong ngân sách (0 file upstream bị xóa, `ModernHomeRows.kt` & `ModernHomeRowsList.kt` giữ `0/0`).
- [x] **Không xóa dữ liệu thiết bị**: mọi lệnh ADB chỉ đọc log / `gfxinfo` (và sau này nếu cài thì luôn dùng `adb install -r`).
- [x] **Sẵn sàng nhận log test từ Mi Box `192.168.7.142`**.
