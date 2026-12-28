# PLAN: Rút Gọn Tùy Chọn "Viền Poster" (`PosterBorderStyle`)

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh mục tiêu**: `tet1` (`NuvioTV-Fast`)  
> **Trạng thái**: Chờ chọn danh sách mục giữ lại (chưa chỉnh sửa mã nguồn)

---

## 1. Mục tiêu (Clear Goals)

1. Liệt kê đầy đủ toàn bộ các tùy chọn hiện có trong cài đặt **Viền poster** (`PosterBorderStyle`).
2. Xác định rõ những mục nào trùng lặp / dư thừa để rút gọn danh sách cho gọn đẹp, dễ chọn bằng remote TV.
3. Đảm bảo **không gây crash cho người dùng đã lưu tùy chọn cũ** và **tuân thủ 100% Upstream Diff Budget Gate**.

---

## 2. Hiện trạng: "Viền poster" hiện đang có 8 mục

Định nghĩa tại [PosterBorderStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/model/PosterBorderStyle.kt) và hiển thị trong `ExtensionsSettingsContent.kt`:

| # | Enum | Tên tiếng Việt | Tên tiếng Anh | Hành vi thực tế | Đánh giá |
|---|---|---|---|---|---|
| 1 | `THEME` | Theo chủ đề (Mặc định) | Theme accent (Default) | Viền theo màu Theme đang dùng + hào quang theo màu poster | **Nên giữ** (mặc định) |
| 2 | `POSTER_COLOR` | Theo màu poster | Poster Color (Dynamic) | Tự trích xuất màu chủ đạo của từng poster cho cả viền & hào quang | **Nên giữ** (tính năng nổi bật) |
| 3 | `RAINBOW` | Cầu vồng | Rainbow | Viền gradient 7 màu cầu vồng + hào quang màu poster | **Nên giữ** (hoặc bỏ nếu thích tối giản) |
| 4 | `SOLID_WHITE` | Trắng trơn | Solid White | Viền + hào quang màu trắng `#FFFFFF` | **Tùy chọn** (kiểu cổ điển Apple TV/Android TV) |
| 5 | `SOLID_RED` | Đỏ trơn | Solid Red | Viền + hào quang màu đỏ `#FF2A55` | **Có thể bỏ** (trùng với chọn màu trong Theme) |
| 6 | `SOLID_BLUE` | Xanh lam trơn | Solid Blue | Viền + hào quang màu xanh `#2B7FFF` | **Có thể bỏ** (trùng với chọn màu trong Theme) |
| 7 | `SOLID_GOLD` | Vàng kim trơn | Solid Gold | Viền + hào quang màu vàng `#FFD000` | **Có thể bỏ** (trùng với chọn màu trong Theme) |
| 8 | `NONE` | Không có viền | None | Ẩn hoàn toàn viền focus và hào quang | **Nên giữ** (cho người không thích viền) |

### Đề xuất 2 phương án rút gọn

- **Phương án A — Tối giản 4 mục (Khuyên dùng)**:
  - Giữ: **`Theo chủ đề (Mặc định)`**, **`Theo màu poster`**, **`Cầu vồng`**, **`Không có viền`**
  - Bỏ: `Trắng trơn`, `Đỏ trơn`, `Xanh lam trơn`, `Vàng kim trơn` (giảm 50% số mục).
- **Phương án B — Cân bằng 5 mục**:
  - Giữ: **`Theo chủ đề (Mặc định)`**, **`Theo màu poster`**, **`Cầu vồng`**, **`Trắng trơn`**, **`Không có viền`**
  - Bỏ: `Đỏ trơn`, `Xanh lam trơn`, `Vàng kim trơn`.

---

## 3. Rủi ro & Tương thích ngược

> [!NOTE]
> **An toàn dữ liệu người dùng cũ**:
> Trong [CustomUiPreferencesDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/CustomUiPreferencesDataStore.kt#L146-L148), việc đọc preference đã bọc sẵn:
> `runCatching { PosterBorderStyle.valueOf(it) }.getOrDefault(PosterBorderStyle.Default)`
> Vì vậy máy đang lưu `SOLID_RED` / `SOLID_BLUE` / `SOLID_GOLD` sẽ tự động chuyển an toàn về `THEME` (Mặc định), **không bao giờ crash**.

> [!IMPORTANT]
> **Diff Budget Gate**:
> Toàn bộ file chuỗi chỉ sửa trong `app/src/main/res/values/strings_custom_ui.xml` và `app/src/main/res/values-vi/strings_custom_ui.xml` (không chạm bất kỳ locale ngoài EN/VI nào), nên Diff Budget Gate giữ nguyên `PASSED`.

---

## 4. Kế hoạch Triển khai (Phase-by-Phase)

### Phase 1 — Cập nhật Enum & Logic Ánh xạ Màu
1. [PosterBorderStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/model/PosterBorderStyle.kt): xóa các enum đã chọn bỏ.
2. [PosterFocusRingStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/theme/PosterFocusRingStyle.kt): xóa các nhánh `when` tương ứng trong `createPosterFocusRingStyle` và `resolvePosterFocusGlow`.
3. [LeanbackThemeStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt): xóa các nhánh `when` tương ứng trong `resolveFocusedBorderColor` và `resolveGlowColor`.

### Phase 2 — Cập nhật Giao diện Cài đặt & Chuỗi Ngôn ngữ
1. `ExtensionsSettingsContent.kt`: xóa các nhánh `localizedName()` của enum đã bỏ.
2. `app/src/main/res/values/strings_custom_ui.xml` & `app/src/main/res/values-vi/strings_custom_ui.xml`: xóa các `<string>` tương ứng không còn sử dụng.

### Phase 3 — Cập nhật Unit Tests & Kiểm chứng
1. Cập nhật [PosterFocusGlowTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/theme/PosterFocusGlowTest.kt) và `LeanbackCoreOptimizationTest.kt` (đổi case test `SOLID_GOLD` sang enum còn lại).
2. Chạy `scripts/check-upstream-diff-budget.ps1` → `DIFF BUDGET GATE PASSED!`.
3. Chạy `:app:testFullDebugUnitTest` (`PosterFocusGlowTest`, `LeanbackCoreOptimizationTest`, `CustomDataStoresMigrationTest`) + `:app:compilePlaystoreDebugKotlin` + `:app:assembleFullRelease`.
