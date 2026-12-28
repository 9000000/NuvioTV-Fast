# PLAN — Lỗi mở thanh điều hướng (Sidebar) bị đơ, chỉ bấm được Back để thoát app

- **Ngày kiểm tra:** `2026-12-15`
- **Trạng thái repo đối chiếu:** nhánh `tet1`, HEAD `c4ab476ca` (`FastUiConfig.useNativeSidebar = true` mặc định ở [FastUiConfig.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/fast/FastUiConfig.kt#L13))
- **Đã có trong [PLAN-sentry-14d-audit.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sentry-14d-audit.md) chưa?** **CHƯA.** Đây là lỗi logic focus / key-trapping nên không ném exception hay ANR lên Sentry (ngoài ra có liên quan gián tiếp tới `NUVIOTV-FAST-V` `ComposeRuntimeError` khi tháo `AndroidView` giữ focus).
- **Phạm vi `/plan`:** Chỉ phân tích và lập kế hoạch sửa; **chưa sửa code nguồn, chưa commit**.

> [!IMPORTANT]
> Commit gần nhất liên quan sidebar ([63f0bf851](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L557-L561)) chỉ sửa double-fire phím `Back` trên `NativeSidebarView` (giao `KEYCODE_BACK` về `BackHandler`), **chưa** xử lý mất focus / kẹt phím khi mở `FastNativeSidebarScaffold`.

> [!WARNING]
> **Cơ chế khớp chính xác 100% triệu chứng *"bị đơ, chỉ bấm được Back để thoát app"*:**
> Khi `isSidebarExpanded == true` và `!sidebarCollapsePending`, `isBlockedContentKey` ([MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2841-L2848)) trong [FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L359-L369) **nuốt toàn bộ** `Up / Down / Left / Right / Center / Enter` đi qua content `Box`. **Chỉ `Key.Back` lọt qua** và đi thẳng vào `BackHandler` gọi `onExitApp()` ([FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L162-L165)). Nếu `NativeSidebarView` không giữ được focus (hoặc bị khóa focus), toàn bộ app trông như bị đơ hoàn toàn và chỉ còn `Back` để thoát.

---

## 1. Các nguyên nhân gốc đã xác định trong code

| Mức độ | Vị trí | Mô tả lỗi | So sánh với `ModernSidebarScaffold` |
| :--- | :--- | :--- | :--- |
| **CRITICAL** | [FastNativeSidebarScaffold.kt:295-305](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L295-L305) | Chỉ thử `requestSidebarFocus` đúng `15 × 16ms` (~240ms) rồi bỏ cuộc vĩnh viễn. Nếu TV box chậm, `AndroidView` attach trễ, hoặc `ModernInteropHorizontalGridView`/`VerticalOverlayHost` cướp focus sau 240ms → kẹt phím vĩnh viễn. | `ModernSidebarScaffold` ([MainActivity.kt:2450-2456](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2450-L2456)) có `SidebarFocusRecoveryEffect` liên tục theo dõi `sidebarHasFocus` để kéo focus lại. |
| **HIGH** | [FastNativeSidebarScaffold.kt:525-600](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L525-L600) | Thiếu `onRelease` trên `AndroidView` để reset `nativeSidebarRef = null` khi `showExpandedPanel` đóng. Các lần mở lại ở dòng `159`, `390`, `408` gọi `requestSidebarFocus()` vào **View cũ đã detach** (và gây rò tham chiếu View). Đồng thời dòng `629-632` (`CollapsedSidebarPill.onExpand`) không gọi `requestSidebarFocus`. | `ModernSidebarScaffold` dùng `Map<String, FocusRequester>` luôn gắn với node hiện tại. |
| **HIGH** | [NativeSidebarView.kt:296-311](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L296-L311) | `update` gọi `view.setItems(drawerItems, selectedDrawerRoute)` ở mỗi recomposition. Khi `currentItems != items`, `itemsContainer.removeAllViews()` **xóa ngay item đang giữ focus** → mất focus (và có nguy cơ kích hoạt `ComposeRuntimeError` `NUVIOTV-FAST-V`). | Upstream giữ `key(item.route)` ổn định hơn, không remove-all đột ngột. |
| **HIGH** | [FastNativeSidebarScaffold.kt:225, 321-324](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L225) | Bật/tắt `Modifier.hazeSource(state = sidebarHazeState)` động ngay trên `Box` bọc toàn bộ `NuvioNavHost` mỗi lần `isSidebarExpanded` đổi → thay đổi modifier chain, gây giật/khựng đúng lúc mở sidebar trên Android 12+. | `ModernSidebarScaffold` ([MainActivity.kt:2393](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2393)) giữ `shouldApplySidebarHaze = showSidebar && modernSidebarBlurEnabled` ổn định. |
| **MEDIUM** | [NativeSidebarView.kt:73-82, 415-418](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L73-L82) | `notifyClose(isRight = false)` đặt `isSidebarClosing = true` + `descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS` + `clearFocus()` nhưng không tự đóng panel. Nếu có thao tác click bị hủy hoặc `isSidebarExpanded` không kịp chuyển `false`, sidebar bị khóa cứng `FOCUS_BLOCK_DESCENDANTS` và nuốt `KEYCODE_DPAD_LEFT`. | Không có trạng thái khóa `FOCUS_BLOCK_DESCENDANTS` kéo dài bên trong View. |
| **MEDIUM** | [FastNativeSidebarScaffold.kt:236, 436](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L236) & [LegacySidebarBlurSnapshot.kt:68-134](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt#L68-L134) | Trên Android `< 12` khi bật blur: `awaitingLegacyBlurSnapshot` ẩn panel (`alpha = 0f`) tối đa 140ms; riêng API `24–25` chạy `decorView.draw(canvas)` đồng bộ trên Main thread. | `ModernSidebarBlurPanel` chỉ dùng Haze trên Android 12+. |
| **MEDIUM** | [FastNativeSidebarScaffold.kt:162-165](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L162-L165) & [FastNativeSidebarScaffold.kt:347-369](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L347-L369) | Khi sidebar đang mở nhưng focus vẫn ở `content Box` (vd: `FastModernHomeRowsList` `VerticalOverlayHost` hoặc `ModernInteropHorizontalGridView`), `isBlockedContentKey` chặn luôn `Up/Down/Left/Center/Enter` thay vì kéo focus về sidebar. | — |

---

## 2. Mục tiêu & Ngoài phạm vi

### Mục tiêu
1. Đảm bảo **không bao giờ kẹt phím** khi mở `FastNativeSidebarScaffold` (mọi tình huống TV chậm, focus bị cướp, `drawerItems` đổi, blur bật/tắt).
2. Sửa dứt điểm lifecycle `nativeSidebarRef` (`onRelease`, pre-detach `clearFocus` khớp luôn với fix `NUVIOTV-FAST-V`).
3. Ổn định modifier `hazeSource` khi bật blur để mở sidebar mượt ngay trên Android 12+.
4. Bảo toàn focus khi `NativeSidebarView.setItems()` cập nhật danh sách item.
5. Thêm lưới an toàn: nếu `isSidebarExpanded == true` mà người dùng bấm `Up/Down/Left/Center/Enter` khi `nativeSidebarRef` chưa giữ focus, tự động gọi `requestSidebarFocus()` ngay trong handler thay vì nuốt phím im lặng.

### Ngoài phạm vi
- Không đổi hành vi `Decision 5A` (*Back khi sidebar mở → thoát app*) trừ khi người dùng chủ động yêu cầu đổi lại thành *Back đóng sidebar*.
- Không xóa `ModernSidebarScaffold` / `LegacySidebarScaffold`.

---

## 3. Chuỗi phụ thuộc

```mermaid
flowchart LR
    P1["Phase 1: Lifecycle & Focus Recovery\n(FastNativeSidebarScaffold + NativeSidebarView)"] --> P2["Phase 2: Key-trap Failsafe & Blur Stability\n(hazeSource + LegacyBlur)"]
    P2 --> P3["Phase 3: Pre-detach ClearFocus (gộp NUVIOTV-FAST-V)"]
    P3 --> V["Verify: Compile + Diff Budget + Repro TV Test"]
```

---

## 4. Phân rã kỹ thuật theo Phase

### Phase 1 — Focus Recovery & Lifecycle `NativeSidebarView` (xử lý gốc)
1. **[FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L525-L600)**:
   - Thêm `onRelease = { view -> if (view.hasFocus()) view.clearFocus(); if (nativeSidebarRef === view) nativeSidebarRef = null }` (xóa reference View cũ + chặn `ComposeRuntimeError` `NUVIOTV-FAST-V`).
   - Thay `LaunchedEffect` 15×16ms (`295-305`) bằng **vòng recovery bám theo trạng thái focus thật của `NativeSidebarView`** (tương đương `SidebarFocusRecoveryEffect`):
     - Track `var sidebarHasFocus by remember { mutableStateOf(false) }` cập nhật từ `OnFocusChangeListener` / `ViewTreeObserver.OnGlobalFocusChangeListener` trong `NativeSidebarView`.
     - Mỗi khi `showSidebar && isSidebarExpanded && !sidebarCollapsePending && !sidebarHasFocus`, tự động gọi `nativeSidebarRef?.requestSidebarFocus(targetRoute)` (có throttle nhỏ + kiểm tra `isAttachedToWindow`).
   - Reset `isSidebarClosing = false` và `descendantFocusability = FOCUS_AFTER_DESCENDANTS` bất cứ khi nào `isSidebarExpanded` chuyển sang `true` hoặc khi panel đang mở (`update`).
   - Chặn `LaunchedEffect` của `FastModernHomeRowsList` (`rowGrids` / `VerticalOverlayHost`) không gọi `requestFocus()` khi `isSidebarExpandedState.value == true`.
2. **[NativeSidebarView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L296-L311)**:
   - Trong `setItems()`: ghi nhớ `val hadFocus = hasFocus()` và route của item đang focus trước `itemsContainer.removeAllViews()`, sau khi dựng lại view thì khôi phục focus ngay (nếu `!isSidebarClosing && hadFocus`).
   - Trong `setHeader()`: tương tự nếu `headerContainer` đang giữ focus khi đổi profile/header.
   - Bổ sung callback `onFocusStateChanged: ((Boolean) -> Unit)?` (hoặc listener) dùng `viewTreeObserver.addOnGlobalFocusChangeListener` (gỡ trong `onDetachedFromWindow()`).
   - Ở `notifyClose(isRight = false)` (`415-418`): chỉ khóa `isSidebarClosing = true` nếu callback đóng chắc chắn chuyển `isSidebarExpanded = false`; nếu panel vẫn mở, `update` phải mở khóa lại ngay thay vì để `FOCUS_BLOCK_DESCENDANTS` vĩnh viễn.

### Phase 2 — Lưới an toàn chống kẹt phím & ổn định Blur
1. **[FastNativeSidebarScaffold.kt:359-369](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L359-L369)** (failsafe quan trọng):
   - Khi `isSidebarExpanded && !sidebarCollapsePending && isBlockedContentKey(keyEvent.key)`:
     - Kiểm tra `val sidebar = nativeSidebarRef`. Nếu `sidebar != null && sidebar.isAttachedToWindow && !sidebar.hasFocus()`: gọi **`sidebar.requestSidebarFocus(selectedDrawerRoute)`** ngay khi người dùng bấm phím, không nuốt phím im lặng!
     - Nếu `sidebar == null || !sidebar.isAttachedToWindow` quá ngưỡng an toàn (vd: View không tồn tại / lỗi attach): không được giữ `isBlockedContentKey` khóa chết người dùng — tự đóng hoặc log cảnh báo để không bị treo app.
   - Ở dòng `629-632` (`CollapsedSidebarPill.onExpand`): gọi thêm `nativeSidebarRef?.requestSidebarFocus(selectedDrawerRoute)` (nếu đang attach).
2. **[FastNativeSidebarScaffold.kt:225, 321-324](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L225)**:
   - Đổi `shouldApplySidebarHaze` thành `showSidebar && useRealtimeHazeBlur` (ổn định giống `ModernSidebarScaffold` ở `MainActivity.kt:2393`) để tránh thay đổi modifier chain quanh `NuvioNavHost` mỗi lần đóng/mở sidebar.
3. **[FastNativeSidebarScaffold.kt:236, 436](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L236)** & **[LegacySidebarBlurSnapshot.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt#L68-L134)**:
   - Giữ sidebar nhận focus ngay kể cả khi đang chờ snapshot (chỉ trì hoãn vẽ ảnh nền mờ hoặc dùng fallback nền mờ tĩnh `0.88f` nếu snapshot chưa xong — tránh cảm giác "bấm rồi mà không hiện gì").
   - Với API `24–25`, tránh `decorView.draw(canvas)` đồng bộ trên Main thread nếu gây khựng (dùng nền bán trong suốt tĩnh).

### Phase 3 — Pre-detach Focus Evacuation (gộp với `NUVIOTV-FAST-V`)
- Trước khi `isSidebarExpanded = false` trong `onDrawerItemClick`, `onNavigateRight`, và nhánh `closeKey` (`353`): gọi `nativeSidebarRef?.prepareForDetach()` (clear focus đồng bộ + hủy `pendingFocusRunnables`) trước khi Compose tháo `AndroidView`.

---

## 5. Kế hoạch kiểm chứng (Verification Plan)

1. **Compile đa flavor:**
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin`
   - `.\gradlew.bat :app:assembleFullDebug`
2. **Upstream Diff Budget:**
   - `powershell -File scripts/check-upstream-diff-budget.ps1` → `PASSED`.
3. **Kiểm tra thủ công trên TV / thiết bị yếu (bắt buộc để xác nhận hết đơ):**
   - **Test 1 (Mở lúc Home đang tải / cuộn):** Vào Home, cuộn nhanh / lúc row vẫn đang load rồi bấm `Left` hoặc `Back` mở sidebar → D-pad `Up/Down/Enter/Right` phải hoạt động ngay.
   - **Test 2 (Mở đóng liên tục 20 lần):** Bấm `Back` mở → `Right` đóng → `Left` mở lại ngay giữa animation đóng → không mất focus, không kẹt phím, không crash `ComposeRuntimeError`.
   - **Test 3 (Blur bật trên Android 12+ và Android < 12):** Mở sidebar khi bật `modernSidebarBlurEnabled` → panel hiển thị và nhận phím mượt, không delay ẩn `alpha = 0f`.
   - **Test 4 (Nhấn item đang ở route hiện tại + switch profile + đổi `drawerItems`):** Không khóa `FOCUS_BLOCK_DESCENDANTS`, không mất focus.
   - **Test 5 (Nhấn `CollapsedSidebarPill` / chuột/air-mouse):** Bấm mở rồi dùng D-pad ngay → nhận focus bình thường.

---

## 6. Điểm cần bạn xác nhận trước khi sửa code

1. **Thiết bị & thao tác bị đơ cụ thể:** Bạn bị lỗi này trên **Android TV bản nào (Android `< 12` hay `12+`)**, **bật hay tắt blur sidebar**, và **bị ngay lần mở đầu hay sau khi mở/đóng/chuyển trang**? (Dù trả lời sao, Phase 1+2 đã phủ cả hai trường hợp.)
2. **Hành vi phím `Back` khi sidebar đang mở (`Decision 5A`):** Giữ nguyên *Back khi sidebar mở → bấm 2 lần thoát app* như hiện tại, hay bạn muốn *Back đóng sidebar trước*?
3. **Phạm vi triển khai:** Có muốn **gộp sửa luôn lỗi này cùng Phase 1 (`R` + `V`) trong [PLAN-sentry-14d-audit.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sentry-14d-audit.md)** không?

---

## 7. Next Steps

Trả lời xác nhận để bắt đầu sửa:
- Ví dụ: *"Sửa luôn lỗi sidebar đơ + xác nhận giữ 5A (hoặc đổi Back đóng sidebar)"*
- Hoặc: *"Làm gộp lỗi sidebar đơ + R + V + M + J"*.
