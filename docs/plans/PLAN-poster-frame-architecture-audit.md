# PLAN: Phân Tích Toàn Bộ Cấu Tạo Khung Viền Poster & Đề Xuất Tinh Gọn

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh mục tiêu**: `tet1` (`NuvioTV-Fast`)  
> **Trạng thái**: Kế hoạch phân tích & tinh gọn (chưa chỉnh sửa mã nguồn)

---

## 1. Toàn cảnh Cấu tạo Khung Viền Poster hiện tại (3,188 dòng / 12 file)

Hiện tại, để vẽ một **khung viền poster khi focus**, ứng dụng đang vận hành song song **5 lớp thành phần** rải rác trên **4 luồng vẽ khác nhau**:

```mermaid
flowchart TD
    S["Cài đặt: PosterBorderStyle (8 kiểu) + ThemeColorPalette + CardDepthStyle"] --> C1["Color Engine 1: LeanbackColorEngine (296 dòng)"]
    S --> C2["Color Engine 2: CollectionCardGlow (140 dòng, upstream)"]
    C1 --> P1["Luồng 1 - Home Modern: ModernRowFloatingFocusRingView (980 dòng)"]
    C1 --> P2["Luồng 2 - Leanback Grid/Row + Live TV: PlayStoreGlowView (199) + LeanbackFocusBorderDrawable (195)"]
    C1 --> P3["Luồng 3 - Compose TV: LightweightCard (721) + PosterFocusRingStyle (269) + FocusRingStyle (58)"]
    C2 --> P4["Luồng 4 - Collections Row (upstream): CardDefaults.glow"]
    S --> D["Lớp phụ: CardDepthEffect (96 dòng, viền sáng cạnh trên 1dp)"]
```

### Một khung viền poster hoàn chỉnh khi focus gồm **4 lớp chồng lên nhau**:
1. **Lớp 1 — Khung bo góc & kích thước** (`PosterCardDefaults.kt`, `32 dòng`): quyết định `width`, `height`, `cornerRadius`, `focusedBorderWidth`, `focusedScale`.
2. **Lớp 2 — Độ sâu thẻ tĩnh** (`CardDepthEffect.kt`, `96 dòng`, mặc định TẮT): viền trắng mờ `1dp` + bóng sheen 22% cạnh trên (tính năng upstream).
3. **Lớp 3 — Hào quang Skia Gaussian Bloom** (tỏa mềm cả ra ngoài lẫn vào trong mép ảnh):
   - `auraPaint`: `BlurMaskFilter` bán kính `0.65 × spread`, nét `0.75 × spread`, độ mờ `alpha 85/255`.
   - `midPaint`: `BlurMaskFilter` bán kính `0.35 × spread`, nét `0.40 × spread`, độ mờ `alpha 185/255`.
   - Dùng chung bộ đệm `LeanbackBlurFilterCache.kt` (`23 dòng`).
4. **Lớp 4 — Đường viền sắc nét (`Focus Border Stroke`)**: nét `2.5–4dp` màu đơn sắc / màu dominant của poster / gradient cầu vồng nằm trên cùng.

---

## 2. Phân tích: Cái gì DƯ THỪA có thể bỏ / gộp, cái gì NÊN GIỮ?

| Thành phần | Dung lượng | Đánh giá | Có thể bỏ / gộp không? |
|---|---:|---|---|
| **1. Công thức Paint Skia Bloom bị viết lặp ở 3 nơi** (`ModernRowFloatingFocusRingView`, `PlayStoreGlowView`, `LightweightCard`) | ~150 dòng trùng | **DƯ THỪA** — mỗi lần chỉnh độ sáng/bán kính/alpha phải sửa tay 3 chỗ dễ lệch nhau | ✅ **GỘP** thành 1 lớp dùng chung `SkiaFocusBloomPainter` (~50 dòng) → sửa 1 nơi ăn cả 3 luồng! |
| **2. Trích xuất màu dominant bị lặp 2 lần trong `PosterFocusRingStyle.kt`** (`rememberPosterFocusRingStyle` và `rememberPosterFocusGlow`) | ~50 dòng trùng | **DƯ THỪA** — cùng chạy `ImageRequest(64×64)` + `LeanbackColorEngine.extractDominantColor` | ✅ **GỘP** thành 1 helper nội bộ `rememberPosterDominantColor(...)` |
| **3. 4 màu cứng trong `PosterBorderStyle.kt`** (`SOLID_RED`, `SOLID_BLUE`, `SOLID_GOLD`, `SOLID_WHITE`) | ~60 dòng code + 8 string | **DƯ THỪA** — trùng lặp với bảng chọn màu Theme / Custom Theme có sẵn | ✅ **BỎ BỚT** xuống còn 4 mục (`THEME`, `POSTER_COLOR`, `RAINBOW`, `NONE`) hoặc 5 mục (giữ `SOLID_WHITE`) |
| **4. `corePaint` dư trong `PlayStoreGlowView.kt`** | ~15 dòng | Chỉ còn dùng cho **Live TV** (vì Discover/Search/Detail đã đặt `drawCore = false` giống Home) | ⚠️ **GIỮ** để đảm bảo yêu cầu không thay đổi Live TV |
| **5. `ModernRowFloatingFocusRingView.kt`** | 980 dòng | Khung trượt cố định keyline + morph chiều rộng khi mở rộng backdrop trên Home Modern | ❌ **KHÔNG BỎ** — giữ nguyên trải nghiệm 60 FPS đặc trưng của màn Home |
| **6. `CollectionCardGlow.kt` & `CardDepthEffect.kt` (upstream)** | 140 + 96 dòng | File của upstream `dev` (`CollectionRowSection` & Cài đặt Độ sâu thẻ) | ❌ **KHÔNG XÓA FILE** — vi phạm Diff Budget Gate (`Deleted files under app/src/: 0`) và gây xung đột khi rebase upstream |
| **7. `LeanbackColorEngine.kt` & `LeanbackBlurFilterCache.kt`** | 296 + 23 dòng | Cache màu dominant + cache `BlurMaskFilter` chống GC trên box 2 GB RAM | ❌ **KHÔNG BỎ** — cực kỳ quan trọng cho hiệu năng RAM/GC |

---

## 3. Rủi ro & Ràng buộc

> [!IMPORTANT]
> **Ràng buộc Diff Budget Gate (`scripts/check-upstream-diff-budget.ps1`)**:
> - **Không được xóa bất kỳ file upstream nào** trong `app/src/` (`Deleted files budget = 0`), nên không xóa `CollectionCardGlow.kt`, `CardDepthEffect.kt`, `FocusRingStyle.kt`.
> - Chỉ gộp/tối giản các file tùy chỉnh của `NuvioTV-Fast` (`PosterBorderStyle.kt`, `PosterFocusRingStyle.kt`, `LeanbackThemeStyle.kt`, `PlayStoreGlowView.kt`, `ModernRowFloatingFocusRingView.kt`, `LightweightCard.kt`).

> [!WARNING]
> **Giữ nguyên Live TV & hiệu năng Mi Box 4**:
> - Không thay đổi hành vi hiển thị mặc định của `LiveTvGuidePanels.kt` (`drawCore = true`).
> - Mọi lớp gộp `SkiaFocusBloomPainter` phải giữ **0 cấp phát (zero-allocation)** trong `onDraw` / `drawGlowOutline`.

---

## 4. Kế hoạch Tinh gọn Đề xuất (3 Phase Độc lập)

### Phase 1 — Gộp 1 bộ vẽ Skia Bloom duy nhất (`SkiaFocusBloomPainter`) *(Rủi ro thấp, lợi ích bảo trì lớn nhất)*
- Tạo 1 helper nhỏ `app/src/main/java/com/nuvio/tv/ui/leanback/core/SkiaFocusBloomPainter.kt` (~55 dòng) chứa đúng công thức 2 lớp `auraPaint` + `midPaint` (`LeanbackBlurFilterCache`, `0.65×/0.75×/85` & `0.35×/0.40×/185`).
- Cho `ModernRowFloatingFocusRingView`, `PlayStoreGlowView`, và `LightweightCard` cùng gọi `SkiaFocusBloomPainter` → bảo đảm **Home, Thư viện, Khám phá, Tìm kiếm, Lịch chiếu, Chi tiết phim luôn đồng nhất 100% mãi về sau** mà chỉ cần chỉnh 1 file duy nhất!

### Phase 2 — Gộp hàm trích xuất màu trùng lặp trong `PosterFocusRingStyle.kt` *(Rủi ro cực thấp)*
- Tách 1 hàm private `rememberDominantPosterArgb(imageUrl, shouldExtract)` dùng chung cho cả `rememberPosterFocusRingStyle` và `rememberPosterFocusGlow`, xóa ~45 dòng lặp.

### Phase 3 — Rút gọn tùy chọn `PosterBorderStyle` *(Tùy chọn)*
- Rút từ 8 kiểu xuống 4 kiểu (`THEME`, `POSTER_COLOR`, `RAINBOW`, `NONE`) hoặc 5 kiểu (giữ `SOLID_WHITE`), tự động fallback an toàn về `THEME` cho máy đang lưu tùy chọn cũ.

---

## 5. Kế hoạch Kiểm chứng (Verification Plan)
1. `scripts/check-upstream-diff-budget.ps1` → **DIFF BUDGET GATE PASSED!** (`Deleted files = 0`).
2. Chạy unit tests (`PosterFocusGlowTest`, `LeanbackCoreOptimizationTest`, `CustomDataStoresMigrationTest`).
3. Build `:app:compilePlaystoreDebugKotlin` + `:app:assembleFullRelease` (tuần tự).
4. Cài đè APK lên Mi Box 4 (`adb install -r`) và chụp ảnh đối chiếu Home / Thư viện / Khám phá / Live TV xác nhận hiển thị y hệt, không sai lệch 1 pixel.
