# NuvioTV-Fast — Hướng Dẫn Toàn Bộ Cài Đặt & Đường Dẫn Cài Đặt (Dành cho Bot CSKH)

> **Mục đích tài liệu:** Nguồn tri thức chuẩn hóa cho Bot hỗ trợ người dùng cuối (QA / CSKH) trên ứng dụng Android TV **NuvioTV-Fast**.
> **Quy ước ngôn ngữ:** Tên mục **Tiếng Việt** theo bản dịch chính thức của app, kèm **(English Name)** trong ngoặc để hỗ trợ người dùng dùng giao diện tiếng Anh.
> **Đối chiếu mã nguồn:** Toàn bộ đường dẫn, tùy chọn, giá trị mặc định và điều kiện ẩn/hiện được trích xuất trực tiếp từ mã nguồn dự án (nhánh `tet1`).

---

## 0. Khái niệm cốt lõi Bot cần biết trước khi hướng dẫn

1. **Hai kiểu giao diện Cài đặt (`Settings Style`):**
   - **Mặc định (`Default`) / Tối giản (`Minimal`):** Danh mục cài đặt nằm theo **cột dọc bên trái** (*Settings Rail*), nội dung chi tiết ở bên phải.
     - Thao tác: Bấm **Lên/Xuống** chọn danh mục → bấm **OK** hoặc **Phải (Right)** để vào chỉnh; bấm **Quay lại (Back)** để về cột danh mục.
   - **Thanh trên cùng (`Top Bar` / `Horizon`):** Danh mục cài đặt xếp thành **hàng ngang phía trên**, nội dung chi tiết ở giữa phía dưới.
     - Thao tác: Bấm **Trái/Phải** chọn tab → bấm **OK** hoặc **Xuống (Down)** để vào chỉnh; bấm **Quay lại (Back)** để về thanh tab.
2. **Hai chế độ trải nghiệm (`Experience Mode`):**
   - **Cơ bản (`Essential`):** Giao diện rút gọn cho người dùng phổ thông. Chỉ giữ các cài đặt thiết yếu ở mục *Bố cục* và *Cài đặt Player*, đồng thời ẩn các tính năng nâng cao (*Trình mở rộng/Plugins, Sắp xếp danh mục, Bộ sưu tập, Gỡ lỗi, phần lớn Nâng cao*).
   - **Nâng cao (`Advanced`):** Mở toàn bộ cài đặt, tùy biến giao diện, bộ sưu tập, trình mở rộng và công cụ chẩn đoán.
   - *Cách chuyển qua lại:* Vào **`Cài đặt (Settings) → Nâng cao (Advanced) → Chế độ trải nghiệm (Experience mode)`**. Chuyển về *Cơ bản* **không làm mất** cài đặt đã lưu ở *Nâng cao*.
3. **Phân biệt Hồ sơ Chính (`Primary Profile`) & Hồ sơ Phụ (`Secondary Profile`):**
   - Chỉ **Hồ sơ chính** thấy mục **Tài khoản (`Account`)** và **Hồ sơ (`Profiles`)** trong Cài đặt, và mặc định có quyền sửa Add-ons / Plugins / Thứ tự danh mục (trừ khi hồ sơ phụ được cấp quyền riêng).
4. **Phân biệt Phiên bản Build:**
   - **Bản đầy đủ (`full`):** Có đủ *Trình mở rộng (`Extensions`/`Plugins`)*, *Tự động cập nhật trong app (`In-app Updates`)*, *Tài trợ Nuvio (`Support Nuvio`)*, *Trailer YouTube*, *Máy chủ tùy chỉnh (`Custom Server`)*.
   - **Bản Play Store (`playstore`):** Ẩn *Plugins*, *Cập nhật trong app*, *Support Nuvio*, *Trailer YouTube*, và *Máy chủ tùy chỉnh*.
   - **Bản `Debug` / `Release`:** Mục **Gỡ lỗi (`Debug`)** chỉ xuất hiện ở bản `debug`/`benchmark` (và chỉ khi đang ở chế độ `Advanced`), **không có** ở bản `release` cho người dùng cuối.
5. **Điểm đặc trưng của bản fork `NuvioTV-Fast`:**
   - Toàn bộ tính năng mở rộng riêng của fork (*Live TV, TorrServer, Thuyết minh Google TTS, Âm thanh vòm & IEC 61937, Nguồn tìm kiếm, DNS DoH, Chế độ chờ phát Trailer, Giao diện nhanh & Tùy biến*) được gom vào một mục riêng tên là **`Tiện ích mở rộng (Extensions)`** trong nhóm `SERVICES`.

---

## 1. Sơ đồ cây đường dẫn tổng thể (Quick Path Index)

```text
Màn hình khởi chạy lần đầu (Onboarding)
├── Đăng nhập bằng mã QR / Email (Auth QR Sign-In) [Có thể chọn "Tiếp tục không cần tài khoản"]
├── Chọn Hồ sơ (Profile Selection) [Nếu có >1 hồ sơ hoặc có mã PIN]
├── Chọn Trải nghiệm (Experience Mode Selection): Cơ bản (Essential) / Nâng cao (Advanced)
├── Chọn Bố cục màn hình chính (Layout Selection) [Bỏ qua nếu chọn Essential]
└── Thiết lập Tiện ích cơ bản (Essential Addon Setup) [Nếu chọn Essential và chưa có addon]

Thanh điều hướng bên trái (Sidebar — mở bằng nút Back, giữ Back, hoặc bấm Phải/Trái sát mép)
├── Chuyển Hồ sơ (Profile Switcher) [Nếu có >1 hồ sơ]
├── Trang chủ (Home)
├── Khám phá (Discover) [Chỉ hiện khi Vị trí Khám phá = Bảng bên]
├── Live TV [Chỉ hiện khi có nguồn IPTV và bật hiển thị trong Sidebar]
├── Tìm kiếm (Search) [Có thể chứa tab Khám phá]
├── Thư viện (Library)
├── Lịch (Calendar) [Ẩn nếu bật "Ẩn Lịch"]
└── Cài đặt (Settings)
    ├── [NHÓM YOU]
    │   ├── Tài khoản (Account) [Chỉ Hồ sơ chính]
    │   ├── Hồ sơ (Profiles) → Quản lý hồ sơ (Manage Profiles) [Chỉ Hồ sơ chính]
    │   └── Xem chung (Watch party) [Khi server hỗ trợ]
    ├── [NHÓM LOOK]
    │   ├── Giao diện (Appearance): Màu chủ đề, Kiểu màn hình Cài đặt, Icon & Banner, Ambient Mode, Phông chữ & Ngôn ngữ
    │   └── Bố cục (Layout): 10 mục con (Essential chỉ hiện mục 1: Bố cục Trang chủ)
    ├── [NHÓM WATCH]
    │   ├── Nội dung & Khám phá (Content & Discovery)
    │   │   ├── Tiện ích (Addons)
    │   │   ├── Máy chủ đa phương tiện (Media servers) → Jellyfin / Emby / Plex / Silo
    │   │   ├── Trình mở rộng (Plugins) [Full + Advanced]
    │   │   ├── Sắp xếp lại danh mục trang chủ (Reorder home catalogs) [Advanced + Có quyền sửa]
    │   │   └── Bộ sưu tập (Collections) [Advanced]
    │   └── Cài đặt Player (Playback): Bản rút gọn (Essential) hoặc 10 mục con (Advanced)
    ├── [NHÓM SERVICES]
    │   ├── Tích hợp (Integrations)
    │   │   ├── Dịch vụ liên kết / Debrid (Connected Services: Torbox, Premiumize)
    │   │   ├── Usenet (Tích hợp sẵn: Nhà cung cấp NNTP, Trình chỉ mục Newznab, Bộ lọc/Sắp xếp, Lõi phát, Chẩn đoán)
    │   │   ├── TMDB (TMDB Enrichment)
    │   │   ├── Điểm đánh giá MDBList (MDBList Ratings)
    │   │   └── Anime-Skip
    │   ├── Tiện ích mở rộng (Extensions) [Fork NuvioTV-Fast]
    │   │   ├── Live TV (M3U, Xtream, Stalker, EPG)
    │   │   ├── TorrServer
    │   │   ├── Thuyết minh phụ đề (Google TTS)
    │   │   ├── Âm thanh vòm & IEC 61937 (Surround & IEC 61937)
    │   │   ├── Tìm kiếm (Search — Lọc addon/danh mục tìm kiếm)
    │   │   ├── DNS tùy chỉnh (DoH)
    │   │   ├── Chế độ chờ phát Trailer (Ambient Trailer Mode)
    │   │   └── Giao diện nhanh & Tùy biến (Fast UI & Tweaks)
    │   └── Theo dõi (Tracking): Trakt, Simkl, MDBList, nguồn Thư viện/Tiến độ/Đề xuất/Điểm đánh giá
    └── [NHÓM SYSTEM]
        ├── Nâng cao (Advanced): Đổi Essential ↔ Advanced, Hiệu năng, Khởi động, Chẩn đoán, Kiểm tra mạng, Cache, DV Diagnostics
        ├── Giới thiệu (About): Cập nhật, Quyền riêng tư, Tài trợ Nuvio, Giấy phép
        └── Gỡ lỗi (Debug) [Chỉ bản Debug + Advanced]

Menu nhanh trong Trình phát video (Bấm Lên/Xuống khi đang xem để mở thanh điều khiển)
├── Phát/Tạm dừng, Tập tiếp
├── Phụ đề (Nhấn giữ = Bật/Tắt nhanh | Nhấn = Chọn ngôn ngữ, phụ đề, Đồng bộ phụ đề, Độ trễ, Kiểu phụ đề)
├── Âm thanh (Kênh âm thanh, Độ trễ, Khuếch đại PCM, Trộn kênh trung tâm, Chế độ ban đêm)
├── Thuyết minh phụ đề (Google TTS nhanh)
├── Chương (Chapters), Nguồn (Sources), Player (Đổi ExoPlayer ↔ Libmpv), Nội dung đĩa (Disc titles), Tập phim (Episodes)
├── Thông tin (Info + nút HUD nếu bật), Thống kê (Stats), Xem chung (Watch Party)
└── Tốc độ (Speed), Tỷ lệ (Aspect), App ngoài (External), Báo lỗi (Report)
```

---

## 2. Bảng giải đáp nhanh: "Tại sao tôi không thấy mục X?" (Visibility Matrix)

| Mục người dùng tìm | Điều kiện bắt buộc để hiển thị | Cách khắc phục nếu bị ẩn |
|---|---|---|
| **Tài khoản (`Account`)** / **Hồ sơ (`Profiles`)** | Đang dùng **Hồ sơ chính** (ID = 1). | Mở Sidebar → bấm tên Hồ sơ ở góc trên → chuyển về Hồ sơ chính. |
| **Xem chung (`Watch party`)** | Máy chủ backend đang kết nối có hỗ trợ Watch Party. | Chỉ xuất hiện khi server khả dụng. |
| **Bố cục (9 mục con)** / **Cài đặt Player nâng cao** / **Nâng cao (đầy đủ)** | Đang ở chế độ **Nâng cao (`Advanced`)**. | Vào `Cài đặt → Nâng cao → Chuyển sang Nâng cao (Switch to Advanced)`. |
| **Trình mở rộng (`Plugins`)** | Bản **`full`** + chế độ **`Advanced`**. | Bản Play Store không hỗ trợ Plugins; nếu dùng bản `full`, hãy chuyển sang `Advanced`. |
| **Sắp xếp danh mục (`Reorder home catalogs`)** / **Bộ sưu tập (`Collections`)** | Chế độ **`Advanced`** + (với Sắp xếp danh mục) hồ sơ không ở chế độ chỉ đọc addon. | Chuyển sang `Advanced`; nếu là hồ sơ phụ, chỉnh trên Hồ sơ chính hoặc tắt dùng chung addon. |
| **Tiện ích / Plugins bị khóa (chỉ đọc)** | Hồ sơ phụ đang dùng chung tiện ích của Hồ sơ chính. | Chuyển về Hồ sơ chính để thêm/sửa/xóa addon & plugin. |
| **Chế độ chờ phát Trailer (`Ambient Trailer Mode`)** | Tính năng phát trailer trong app được bật (có sẵn ở `full` & `playstore`). | Kiểm tra trong `Tiện ích mở rộng → Chế độ chờ phát Trailer`. |
| **Làm mờ Thanh bên Hiện đại (`Modern Sidebar Blur`)** | Ở *Bố cục → Thanh bên*: yêu cầu bật *Thanh bên hiện đại* + **Android 12+**. Trên **Android < 12**, mục này nằm ở *Tiện ích mở rộng → Giao diện nhanh & Tùy biến*. | Kiểm tra phiên bản Android của TV để chỉ đúng nơi (`Bố cục` vs `Tiện ích mở rộng`). |
| **Bộ đệm & Mạng (`Buffer & Network`)** trong *Cài đặt Player* | Lõi trình phát bên trong đang là **ExoPlayer** hoặc **Tự động (`Auto`)**. | Ẩn nếu đang chọn thuần **Libmpv**. |
| **Cài đặt Giải mã/HDR Dolby Vision** | Lõi là **ExoPlayer** hoặc **Auto**. | Ẩn khi chọn **Libmpv**. |
| **Cài đặt Giải mã phần cứng MPV (`mpv hwdec`)** | Lõi là **Libmpv** hoặc **Auto**. | Ẩn khi chọn thuần **ExoPlayer**. |
| **Live TV** trên thanh Sidebar | Đã thêm ít nhất 1 nguồn Live TV (M3U/Xtream/Stalker) **VÀ** bật *Hiện Truyền hình trên thanh bên*. | Vào `Cài đặt → Tiện ích mở rộng → Live TV` thêm playlist và bật hiển thị. |
| **Khám phá (`Discover`)** trên thanh Sidebar | *Vị trí Khám phá* đang đặt là **Bảng bên (`Show in Side Panel`)**. Mặc định nằm trong **Tìm kiếm (`Show in Search`)**. | Đổi tại `Cài đặt → Bố cục → Thanh bên & Điều hướng → Vị trí Khám phá`. |
| **Kiểm tra cập nhật / Ép tải lại bản cập nhật / Tài trợ Nuvio** | Bản **`full`** (ẩn hoàn toàn trên bản **`playstore`**). | Dùng bản cài đặt APK `full` từ GitHub/trang chính thức. |
| **Gỡ lỗi (`Debug`)** | Bản build **`debug` / `benchmark`** + chế độ **`Advanced`**. | Không tồn tại trên bản phát hành chính thức (`release`). |

---

## 3. Luồng thiết lập lần đầu (Onboarding) & Điều hướng Sidebar

### 3.1 Trình tự khi mới cài đặt app lần đầu
1. **Màn hình Đăng nhập QR (`AuthQrSignInScreen`):**
   - Hiện mã QR + mã 6 ký tự (`XXX-XXX`) để quét bằng điện thoại đồng bộ tài khoản Nuvio.
   - Nếu đang kết nối máy chủ tùy chỉnh hỗ trợ Email/Mật khẩu, hiển thị ô nhập **Địa chỉ email (`Email address`)** và **Mật khẩu (`Password`)**.
   - Trên bản **`full`**, góc trên bên trái có nút **`...`** cho phép chuyển sang **Máy chủ tùy chỉnh (`Connect to custom server`)** hoặc quay lại **Máy chủ chính thức (`Use official server`)**.
   - Người dùng có thể bấm **Tiếp tục không cần tài khoản (`Continue without account`)** để bỏ qua bước này.
2. **Màn hình Chọn Hồ sơ (`ProfileSelectionScreen`):**
   - Chỉ hiện khi tài khoản có **nhiều hơn 1 hồ sơ** hoặc hồ sơ đang chọn có **mã PIN 4 số** (trừ khi đã bật *Nhớ hồ sơ gần nhất* và không có PIN).
3. **Chọn Trải nghiệm (`ExperienceModeSelectionScreen`):**
   - **Cơ bản (`Essential`):** Tự động đặt Bố cục Trang chủ là *Hiện đại (`Modern`)*, bỏ qua bước chọn Bố cục và đi thẳng vào thiết lập Tiện ích (nếu chưa có addon).
   - **Nâng cao (`Advanced`):** Chuyển sang bước chọn Bố cục Trang chủ.
4. **Chọn Bố cục màn hình chính (`LayoutSelectionScreen`):** *(Chỉ khi chọn Nâng cao)*
   - Chọn 1 trong 3 kiểu: **Giao diện hiện đại (`Modern View`)** *(mặc định)*, **Giao diện lưới (`Grid View`)**, hoặc **Giao diện cổ điển (`Classic View`)** → bấm **Tiếp tục (`Continue`)**.
5. **Thiết lập tiện ích (`EssentialAddonSetupScreen`):** *(Chỉ khi chọn Cơ bản và chưa cài addon nào)*
   - Cho phép nhập trực tiếp URL addon rồi bấm **Cài đặt (`Install`)**, hoặc bấm **Hiển thị mã QR (`Show QR`)** để **Quản lý từ điện thoại (`Manage from phone`)**, hoặc bấm **Tiếp tục ngay bây giờ (`Continue for now`)** để bỏ qua.

### 3.2 Các mục trên Thanh điều hướng bên trái (`Sidebar`)
Thứ tự từ trên xuống dưới:
1. **Chuyển Hồ sơ (đầu thanh bên):** Hiện khi có > 1 hồ sơ; bấm vào để quay lại màn hình chọn hồ sơ.
2. **Trang chủ (`Home`)** — Luôn hiện.
3. **Khám phá (`Discover`)** — Chỉ hiện khi đặt *Vị trí Khám phá* là *Hiển thị trong Bảng bên* (mặc định nằm trong Tìm kiếm).
4. **Live TV (`Live TV`)** — Chỉ hiện khi có ít nhất 1 danh sách kênh và bật *Hiện Truyền hình trên thanh bên*.
5. **Tìm kiếm (`Search`)** — Luôn hiện.
6. **Thư viện (`Library`)** — Luôn hiện.
7. **Lịch (`Calendar`)** — Hiện mặc định (ẩn nếu bật *Ẩn Lịch*).
8. **Cài đặt (`Settings`)** — Luôn hiện ở cuối.

---

## 4. Chi tiết toàn bộ Cài đặt theo 5 nhóm trong Settings Rail

---

### 4.1 Nhóm `YOU` (Tài khoản, Hồ sơ & Xem chung)

#### A. Tài khoản (`Account`)
- **Đường dẫn:** `Cài đặt (Settings) → Tài khoản (Account)`
- **Điều kiện hiển thị:** Chỉ **Hồ sơ chính (`Primary Profile`)**.

| Tên mục (VI / EN) | Loại điều khiển | Giá trị / Trạng thái | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Đăng nhập bằng mã QR (`Sign In with QR`)** *(hoặc **Đăng nhập / Sign In** với server dùng Email)* | Mở màn hình đăng nhập | Hiện khi chưa đăng nhập | Mở màn hình quét mã QR (hoặc nhập email/mật khẩu nếu server tùy chỉnh hỗ trợ) để đồng bộ thư viện, tiến độ xem, addon và plugin giữa các thiết bị. *(Lưu ý của app: đồng bộ không diễn ra theo thời gian thực khi app đang mở; cần khởi động lại app trên thiết bị kia để nhận thay đổi mới).* |
| **Tổng quan đồng bộ (`Sync Overview`)** | Thẻ thông tin | Hiện khi đã đăng nhập | Hiển thị email tài khoản và số lượng dữ liệu đã đồng bộ (**tiện ích / addons**, **trình mở rộng / plugins**, **thư viện / library**, **tiến độ / progress**, **đã xem / watched**) theo tổng cộng và từng hồ sơ. |
| **Đăng xuất (`Sign Out`)** | Nút + Hộp thoại xác nhận | Hiện khi đã đăng nhập | Xác nhận **Đăng xuất (`Sign Out`)** / **Hủy (`Cancel`)** để ngắt tài khoản Nuvio khỏi TV. |

*(Ghi chú cho CSKH: Trong màn hình `Đăng nhập bằng mã QR`, bản `full` có nút `...` ở góc trên trái để đổi sang **Máy chủ tùy chỉnh (`Connect to custom server`)** hoặc quay về **Máy chủ chính thức (`Use official server`)**.)*

#### B. Hồ sơ (`Profiles`)
- **Đường dẫn:** `Cài đặt (Settings) → Hồ sơ (Profiles) → Quản lý hồ sơ (Manage Profiles)`
- **Điều kiện hiển thị:** Chỉ **Hồ sơ chính (`Primary Profile`)**. Tối đa **6 hồ sơ**.

| Tên mục (VI / EN) | Đường dẫn con | Tùy chọn / Quy tắc | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Quản lý hồ sơ (`Manage Profiles`)** | Mở lưới hồ sơ | Hiển thị tối đa 6 hồ sơ | Bấm vào một hồ sơ bất kỳ để mở menu **Tùy chọn hồ sơ (`Profile Options`)** bên dưới. |
| **Chỉnh sửa (`Edit`)** | *Tùy chọn hồ sơ → Chỉnh sửa* | Tên hồ sơ (tối đa 20 ký tự), tab **Ảnh đại diện (`Avatar`)**, tab **Hình nền (`Background`)** *(nếu có gói Supporter mở khóa)* | Đổi tên, ảnh đại diện hoặc hình nền cho hồ sơ. URL ảnh đại diện tùy chỉnh có thể cài từ bảng điều khiển web Nuvio. |
| **Sao chép cài đặt (`Copy Settings`)** | *Tùy chọn hồ sơ → Sao chép cài đặt* | Hiện khi có > 1 hồ sơ. Chọn hồ sơ nguồn + nút gạt **Mã khóa API: Không sao chép (`API Keys: Do Not Copy`) / Sao chép khóa còn thiếu (`API Keys: Copy Missing Keys`)** *(Mặc định: Không sao chép)* | Chép nhanh các cài đặt TV sang hồ sơ đang chọn. Không ghi đè OAuth, addon, plugin, bố cục trang chủ, PIN, lịch sử hay thư viện. |
| **Đặt / Đổi mã PIN (`Set PIN` / `Change PIN`)** | *Tùy chọn hồ sơ → Đặt/Đổi mã PIN* | Mã PIN **4 chữ số** | Khóa hồ sơ bằng mã PIN 4 số (nếu đổi PIN phải nhập PIN cũ trước). |
| **Xóa mã PIN (`Remove PIN`)** | *Tùy chọn hồ sơ → Xóa mã PIN* | Hiện khi hồ sơ đang có PIN | Nhập lại PIN hiện tại để gỡ khóa PIN. |
| **Xóa (`Delete`)** | *Tùy chọn hồ sơ → Xóa* | Hiện cho **Hồ sơ phụ** (không xóa được Hồ sơ chính) | Xóa vĩnh viễn hồ sơ phụ cùng toàn bộ thư viện, lịch sử và cài đặt riêng của hồ sơ đó. |
| **Thêm hồ sơ (`Add Profile`)** | Thẻ `+` cuối danh sách | Hiện khi số hồ sơ < 6. Nhập tên (tối đa 20 ký tự), chọn nguồn **Bắt đầu mới (`Start fresh`)** hoặc sao chép từ hồ sơ khác, chọn Avatar | Tạo hồ sơ mới cho thành viên gia đình. |

#### C. Xem chung (`Watch party`)
- **Đường dẫn:** `Cài đặt (Settings) → Xem chung (Watch party)`
- **Điều kiện hiển thị:** Chỉ hiện khi máy chủ backend hỗ trợ Watch Party (`isWatchPartyAvailable`). Cần đăng nhập tài khoản Nuvio để sử dụng.

| Tên mục (VI / EN) | Loại & Tùy chọn | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- |
| **Tham gia phòng xem chung (`Join a watch party`)** | Mở màn hình nhập mã **6 ký tự** | Nhập mã phòng 6 ký tự từ bạn bè để xem đồng bộ. *(Để **tạo phòng làm chủ phòng**, người dùng phải bấm nút **Xem chung** ngay trong trình phát khi đang phát phim).* |
| **Khi đang ở trong phòng:** Xem cùng cả phòng (`Watch with the party`), Rời phòng (`Leave party`), Kết thúc với mọi người (`End for everyone` — chỉ chủ phòng), Xóa thành viên (`Remove`) | Hành động trong màn hình phòng | Mở đúng phim/luồng của phòng, rời phòng hoặc kết thúc phòng. |
| **Chỉ tôi có thể điều khiển phát lại (`Only I can control playback`)** | Toggle *(Chỉ chủ phòng thấy)* | Khóa thao tác tua/tạm dừng chỉ cho chủ phòng điều khiển. |
| **Chia sẻ luồng phát của tôi (`Share my stream`)** | Toggle *(Chỉ chủ phòng thấy)* | Chia sẻ link luồng đang phát cho thành viên (app cảnh báo link có thể chứa khóa Debrid). |

---

### 4.2 Nhóm `LOOK` (Giao diện & Bố cục)

#### A. Giao diện (`Appearance`)
- **Đường dẫn:** `Cài đặt (Settings) → Giao diện (Appearance)`
- **Điều kiện hiển thị:** Luôn hiển thị ở mọi chế độ và mọi hồ sơ. *(Riêng Biểu tượng ứng dụng & Ngôn ngữ áp dụng chung toàn thiết bị; các mục còn lại lưu theo từng hồ sơ).*

| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Màu chủ đề (`Color Theme`)** | **Chủ đề màu (`Color Theme`)** | Chọn chip màu ngang:<br>- Chuẩn: **Trắng (`White`)**, **Đỏ thẫm (`Crimson`)**, **Xanh lam (`Ocean`)**, **Tím (`Violet`)**, **Ngọc lục bảo (`Emerald`)**, **Cam (`Amber`)**, **Hồng (`Rose`)**, **Tùy chỉnh (`Custom`)**<br>- Supporter *(nếu mở khóa)*: **Vàng (`Gold`)**, **Ngọc bích (`Jade`)**, **Vàng Hồng (`Rose Gold`)**, **Xanh Bắc Cực (`Arctic Blue`)**, **Than chì (`Graphite`)** | `Trắng (White)` | Luôn hiện *(màu Supporter cần entitlement)* | Đổi màu nhấn chủ đạo của app. Chọn **Tùy chỉnh (`Custom`)** mở trình chỉnh màu: 9 ô màu nhanh, 3 thanh trượt **Sắc độ (`Hue` `0–359°`)**, **Độ bão hòa (`Saturation` `0–100%`)**, **Độ sáng (`Brightness` `0–100%`)**, và nút **Nhập mã Hex (`Enter hex code`)**. *(Người dùng có gói thành viên được chuyển giữa Dải màu `Gradient` 3 màu và Màu trơn `Solid`; chưa có gói dùng Màu trơn).* |
| **Màu chủ đề (`Color Theme`)** | **Chế độ AMOLED (`AMOLED Mode`)** | Toggle | `Tắt (false)` | Luôn hiện | Dùng màu đen tuyệt đối (`#000000`) cho nền ứng dụng, giúp tiết kiệm pin/chống lóa trên TV OLED. |
| **Màu chủ đề (`Color Theme`)** | **Tông nền đen tuyệt đối (`Pure Black Surfaces`)** | Toggle | `Tắt (false)` | Chỉ hiện khi **Chế độ AMOLED = BẬT** | Biến cả các thẻ, bảng chọn và khung chứa sang màu đen tuyệt đối. |
| **Kiểu màn hình Cài đặt (`Settings Style`)** | **Kiểu hiển thị Cài đặt** | Chọn 1 trong 3 thẻ:<br>- **Mặc định (`Default`)**: Bố cục tiêu chuẩn với các thẻ<br>- **Tối giản (`Minimal`)**: Bố cục đơn giản, phẳng<br>- **Thanh trên cùng (`Top Bar`)**: Tab điều hướng ở trên cùng | `Mặc định (Default)` | Luôn hiện | Đổi cách bố trí màn hình Cài đặt giữa thanh dọc bên trái (*Default/Minimal*) và tab ngang phía trên (*Top Bar / Horizon*). |
| **Ảnh hiển thị Trình khởi chạy (`Launcher Artwork`)** | **Biểu tượng ứng dụng & Ảnh biểu ngữ (`App Icon & Banner`)** | Chọn 1 trong 6 mẫu: **Gốc (`Original`)**, **Xanh Bắc Cực (`Arctic Blue`)**, **Ngọc lục bảo (`Emerald`)**, **Vàng Hồng (`Rose Gold`)**, **Đồng (`Copper`)**, **Than chì (`Graphite`)** | `Gốc (Original)` | Luôn hiện | Đổi icon và banner của NuvioTV trên màn hình chính Android TV. Xác nhận sẽ tự đóng app để áp dụng (có thể cần khởi động lại TV nếu launcher lưu cache). |
| **Chế độ môi trường xung quanh (`Ambient Mode`)** | **Chế độ môi trường xung quanh (`Ambient Mode`)** | Toggle | `Bật (true)` | Luôn hiện | Tự bật màn hình chờ hiển thị ảnh phông nền (hoặc trailer nếu cấu hình ở *Tiện ích mở rộng*) khi TV không nhận thao tác điều khiển. |
| **Chế độ môi trường xung quanh** | **Bắt đầu sau (`Start After`)** | Chọn 1 giá trị: `1, 2, 5, 10, 15, 30` phút | `1 phút` | Chỉ hiện khi **Ambient Mode = BẬT** | Thời gian chờ không bấm remote trước khi vào chế độ chờ. |
| **Chế độ môi trường xung quanh** | **Danh mục (`Catalogs`)** | Chọn nhiều danh mục (tối đa **3** danh mục) | Trống (`Giống khu vực nổi bật / Same as hero`) | Chỉ hiện khi **Ambient Mode = BẬT** | Chọn tối đa 3 danh mục để lấy ảnh/trailer trình chiếu ở chế độ chờ. |
| **Phông chữ và ngôn ngữ (`Font and Language`)** | **Phông chữ (`App Font`)** | Chọn 1 trong 3: `Inter`, `DM Sans`, `Open Sans` | `Inter` | Luôn hiện | Đổi font chữ toàn bộ giao diện ứng dụng. |
| **Phông chữ và ngôn ngữ** | **Ngôn ngữ (`App Language`)** | Chọn: **Ngôn ngữ hệ thống (`System default`)** + 38 ngôn ngữ (gồm **Tiếng Việt**, **English**, ...) | `Ngôn ngữ hệ thống (System default)` | Luôn hiện | Ép ngôn ngữ hiển thị riêng cho NuvioTV khác với ngôn ngữ hệ thống của Android TV. |

#### B. Bố cục (`Layout`)
- **Đường dẫn:** `Cài đặt (Settings) → Bố cục (Layout) → <Mục con>`
- **Điều kiện hiển thị tổng:**
  - Ở chế độ **Cơ bản (`Essential`)**: **CHỈ** hiển thị Mục 1 (*Bố cục Trang chủ*), tự động mở sẵn. Các mục 2–10 bị ẩn hoàn toàn.
  - Ở chế độ **Nâng cao (`Advanced`)**: Hiển thị đủ các mục (đóng gọn mặc định), trừ mục 5 (*Poster đang chọn*) ẩn nếu dùng bố cục *Lưới (`Grid View`)*.

##### 1) Bố cục Trang chủ (`Home Layout`) — *Hiện ở cả Essential & Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Kiểu Bố cục Trang chủ** | Chọn 1 trong 3 thẻ: **Giao diện hiện đại (`Modern View`)**, **Giao diện lưới (`Grid View`)**, **Giao diện cổ điển (`Classic View`)** | `Modern View` | Luôn hiện | Đổi toàn bộ giao diện màn hình Trang chủ. |
| **Phông nền Khu vực Nổi bật toàn màn hình (`Fullscreen Hero Backdrop`)** | Toggle | `Tắt (false)` | Chỉ khi chọn `Modern View` | Phóng ảnh nền phim nổi bật phủ kín toàn màn hình thay vì chỉ một vùng phía trên. |
| **Dải màu chuyển tiếp mục đang chọn (`Focused Item Gradient`)** | Toggle | `Tắt (false)` | Chỉ khi chọn `Classic View` | Thêm lớp màu chuyển tiếp làm nổi bật mục đang chọn. |
| **Hiển thị Khu vực Nổi bật (`Show Hero Section`)** | Toggle | `Bật (true)` | Khi chọn `Grid View` hoặc `Classic View` | Bật/tắt banner phim nổi bật ở đầu Trang chủ. |
| **Danh mục Khu vực Nổi bật (`Hero Catalogs`)** | Chọn nhiều chip danh mục | Trống (`empty`) | Khi chọn `Grid/Classic` + bật *Khu vực nổi bật* | Chọn danh mục cụ thể để lấy phim đưa lên banner nổi bật. |

##### 2) Nội dung Trang chủ (`Home Content`) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Hiển thị nhãn Poster (`Show Poster Labels`)** | Toggle | `Tắt (false)` ở `Modern`; `Bật (true)` ở `Classic/Grid` | Có 2 biến thể theo layout | Hiện tên phim (và năm với Modern) bên dưới mỗi poster. |
| **Hiển thị tên tiện ích (`Show Addon Name`)** | Toggle | `Bật (true)` | Khi chọn `Grid/Classic` | Hiện tên addon bên cạnh tiêu đề hàng danh mục. |
| **Hiển thị loại danh mục (`Show Catalog Type`)** | Toggle | `Bật (true)` | Luôn hiện (Advanced) | Hiện chữ loại nội dung (Phim/Series) trên tiêu đề hàng. |
| **Ẩn nội dung chưa phát hành (`Hide Unreleased Content`)** | Toggle | `Tắt (false)` | Luôn hiện (Advanced) | Ẩn phim/tập sắp chiếu chưa tới ngày phát hành khỏi các hàng Trang chủ. |
| **Điểm đánh giá tổng thể (`Overall Ratings`)** | Toggle | `Bật (SHOW_ALL)` | Luôn hiện (Advanced) | Hiện điểm đánh giá IMDb/tổng thể trên poster Trang chủ. |
| **Tự động cuộn phần mô tả (`Auto-scroll Descriptions`)** | Toggle | `Tắt (false)` | Khi `Modern`, hoặc bật Hero, hoặc `Classic` có mở rộng poster | Tự cuộn phần tóm tắt phim nếu nội dung dài quá khung hiển thị. |

##### 3) Thanh bên & Điều hướng (`Sidebar & Navigation`) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Thanh bên hiện đại (`Modern Sidebar`)** | Toggle | `Tắt (false)` | Luôn hiện (Advanced) | Dùng giao diện thanh bên hiện đại dạng phủ nổi. |
| **Làm mờ Thanh bên Hiện đại (`Modern Sidebar Blur`)** | Toggle | `Tắt (false)` | Chỉ hiện ở đây trên **Android 12+** khi bật *Thanh bên hiện đại* *(Android < 12 nằm trong `Tiện ích mở rộng → Giao diện nhanh`)* | Tạo hiệu ứng kính mờ nền sau thanh bên. *(Nếu TV Box lag khi mở Sidebar, nên **tắt** mục này).* |
| **Ẩn thanh điều hướng nổi (`Hide Floating Pill`)** / **Thu gọn thanh bên (`Collapse Sidebar`)** | Toggle | `Tắt (false)` | Đổi nhãn theo *Thanh bên hiện đại* | Ẩn nút nổi góc trên trái (khi dùng Modern Sidebar) hoặc thu gọn thanh bên mặc định. |
| **Hiển thị/ẩn mục Khám phá (`Show/Hide Discover`)** | Toggle | `Bật (IN_SEARCH)` | Luôn hiện (Advanced) | Bật/tắt tính năng Khám phá (lọc phim theo thể loại/năm). |
| **Vị trí Khám phá (`Discover Location`)** | Chọn 1 trong 2: **Hiển thị trong Tìm kiếm (`Show in Search`)**, **Hiển thị trong Bảng bên (`Show in Side Panel`)** | `Hiển thị trong Tìm kiếm (IN_SEARCH)` | Hiện khi bật *Khám phá* | Đưa mục Khám phá ra thành một nút riêng trên Sidebar hoặc gộp trong màn hình Tìm kiếm. |
| **Ẩn Lịch (`Hide Calendar`)** | Toggle | `Tắt (false)` | Luôn hiện (Advanced) | Ẩn mục Lịch phát sóng khỏi thanh bên. |

##### 4) Tiếp tục xem (`Continue Watching`) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Hiển thị mục Tiếp tục xem (`Show Continue Watching`)** | Toggle | `Bật (true)` | Luôn hiện (Advanced) | Bật/tắt hàng *Tiếp tục xem* trên Trang chủ. Tất cả các mục dưới ẩn nếu tắt mục này. |
| **Kiểu thẻ (`Card Style`)** | Chọn 1 trong 3: **Thẻ (`Card`)**, **Ngang (`Wide`)**, **Poster (`Poster`)** | `Thẻ (Card)` | Khi bật Tiếp tục xem | Đổi hình dáng thẻ trong hàng Tiếp tục xem. |
| **Dùng ảnh thu nhỏ tập phim (`Use Episode Thumbnails in Continue Watching / Calendar`)** | Toggle | `Bật (true)` | Khi bật Tiếp tục xem | Hiển thị ảnh chụp cảnh của từng tập thay vì dùng chung poster chính của phim. |
| **Làm mờ Chưa xem (`Blur Unwatched in Continue Watching / Calendar`)** | Toggle | `Tắt (false)` | Khi bật *Dùng ảnh thu nhỏ tập phim* | Làm mờ ảnh thumbnail tập chưa xem để tránh lộ nội dung (spoiler). |
| **Tiếp theo từ tập xa nhất (`Up Next From Furthest Episode`)** | Toggle | `Bật (true)` | Khi bật Tiếp tục xem | Gợi ý tập kế tiếp tính theo tập xa nhất đã xem (hữu ích nếu xem lại tập cũ). |
| **Hiển thị tập tiếp theo chưa phát sóng (`Show Unaired Next Up Episodes`)** | Toggle | `Bật (true)` | Khi bật Tiếp tục xem | Hiện cả các tập sắp chiếu (kèm ngày phát sóng) trong hàng Tiếp tục xem. |
| **Hiển thị mục Ra mắt (`Show Premieres in Continue Watching`)** | Toggle | `Bật (true)` | Khi bật Tiếp tục xem | Hiện phim/mùa mới sắp ra mắt trong hàng Tiếp tục xem. |
| **Khi chọn (`On Select`)** | Chọn 1 trong 3: **Mở luồng phát (`Open Stream`)**, **Mở Chi tiết (`Open Details`)**, **Chỉ chi tiết cho mục Sắp phát sóng (`Details for Upcoming Only`)** | `Mở luồng phát (Open Stream)` | Khi bật Tiếp tục xem | Chọn hành động khi bấm vào thẻ Tiếp tục xem: phát/chọn nguồn luôn hay mở trang thông tin chi tiết phim. |
| **Thứ tự sắp xếp (`Sort Order`)** | Chọn 1 trong 3: **Mặc định (`Default`)**, **Kiểu phát luồng (`Streaming Style`)**, **Tách hàng Sắp phát sóng (`Separate Upcoming Row`)** | `Mặc định (Default)` | Khi bật Tiếp tục xem | Sắp xếp tập chưa chiếu lẫn cùng hàng hoặc tách riêng thành hàng Sắp phát sóng. |

##### 5) Poster đang chọn (`Focused Poster`) — *Chỉ Advanced; ẩn ở Grid View*
| Tên mục (VI / EN) | Loại & Phạm vi | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Mở rộng poster đang chọn thành phông nền (`Expand Focused Poster to Backdrop`)** | Toggle | `Bật (true)` | Ẩn nếu đang dùng `Modern` + `Poster ngang` | Tự phóng ảnh nền ngang khi dừng con trỏ lâu trên một poster. |
| **Độ trễ mở rộng phông nền (`Backdrop Expand Delay`)** | Thanh trượt `0s – 10s` (bước `1s`) | `3s` | Khi bật *Mở rộng poster* | Thời gian đứng yên trước khi phóng to phông nền. |
| **Tự động phát trailer (`Autoplay Trailer`)** | Toggle | `Tắt (false)` | Khi hỗ trợ trailer trong app & bật mở rộng poster (hoặc Modern Landscape) | Tự phát trailer xem trước khi dừng ở một phim. |
| **Phát trailer đã tắt tiếng (`Play Trailer Muted`)** | Toggle | `Bật (true)` | Khi bật *Tự động phát trailer* | Tắt tiếng trailer tự phát trên Trang chủ để tránh làm ồn. |
| **Tiếp tục trailer trong Chi tiết (`Continue Trailer in Details`)** | Toggle | `Tắt (false)` | Khi bật *Tự động phát trailer* | Giữ trailer chạy liền mạch khi bấm vào trang Chi tiết phim. |
| **Vị trí phát trailer (`Modern Trailer Playback Location`)** | Chip: **Thẻ mở rộng (`Expanded Card`)**, **Khu vực Nổi bật (`Hero Media`)**, **Khu vực Nổi bật (Không Mở rộng) (`Hero Media (No Expand)`)** | `Khu vực Nổi bật (Hero Media)` | Chỉ ở `Modern View` + bật *Tự động phát trailer* | Chọn khung phát trailer tại vùng Hero phía trên hay ngay trong thẻ poster mở rộng. |

##### 6) Thẻ poster (`Poster Card`) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Độ rộng (`Width`)** | Chip: **Thu gọn (`Compact` 104dp)**, **Dày đặc (`Dense` 112dp)**, **Tiêu chuẩn (`Standard` 120dp)**, **Cân bằng (`Balanced` 126dp)**, **Thoải mái (`Comfort` 134dp)**, **Lớn (`Large` 140dp)** | `Cân bằng (126dp)` | Điều chỉnh kích thước to/nhỏ của các thẻ poster trên Trang chủ. |
| **Bo tròn góc (`Corner Radius`)** | Chip: **Sắc nét (`Sharp` 0dp)**, **Tinh tế (`Subtle` 4dp)**, **Cổ điển (`Classic` 8dp)**, **Bo tròn (`Rounded` 12dp)**, **Viên nhộng (`Pill` 16dp)** | `Bo tròn (12dp)` | Chỉnh độ bo góc của thẻ poster. |
| **Poster ngang (`Landscape Poster Mode`)** | Toggle | `Tắt (false)` | Chuyển các hàng poster dọc (2:3) sang dạng thẻ ngang (16:9). |
| **Luôn dùng phông nền kèm logo cho poster ngang (`Always Show Landscape Clearlogo`)** | Toggle | `Tắt (false)` | Luôn dùng ảnh backdrop + logo phim cho poster ngang thay vì ảnh poster ngang từ addon. |
| **Hiển thị nhãn Thư viện (`Show Library Badge`)** | Toggle | `Bật (true)` | Hiện biểu tượng đánh dấu trên poster các phim đã lưu trong Thư viện. |
| **Đặt lại mặc định (`Reset to Default`)** | Nút bấm | — | Khôi phục kích thước, bo góc và kiểu thẻ poster về mặc định. |

##### 7) Độ sâu & Viền sáng thẻ (`Card Depth`) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn / Phạm vi | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- |
| **Hiệu ứng độ sâu thẻ (`Card Depth`)** | Toggle | Bật/tắt hiệu ứng viền sáng nổi 3D và ánh bóng cho thẻ. |
| **Độ nổi viền (`Edge Strength`)** | Chip: **Nhẹ (`Subtle` 28%)**, **Cân bằng (`Balanced` 42%)**, **Đậm (`Bold` 56%)** | Hiện khi bật *Độ sâu thẻ*. Chỉnh độ sáng đường viền thẻ. |
| **Độ bóng (`Sheen`)** | Chip: **Tắt (`Off` 0%)**, **Dịu (`Soft` 10%)**, **Sáng (`Bright` 16%)** | Hiện khi bật *Độ sâu thẻ*. Ánh phản chiếu chéo trên mặt thẻ. |
| **Độ phủ viền (`Edge Coverage`)** | Chip: **Trên (`Top` 0%)**, **Một nửa (`Half` 50%)**, **Toàn bộ (`Full` 100%)** | Hiện khi bật *Độ sâu thẻ*. Viền sáng phủ từ đỉnh xuống bao nhiêu % thẻ. |
| **Tinh chỉnh chi tiết (`Fine Tune`)** | Hộp thoại + 3 thanh trượt + xem trước trực tiếp: *Độ nổi viền* (`0–70%`), *Độ bóng* (`0–25%`), *Độ phủ viền* (`0–100%`) | Hiện khi bật *Độ sâu thẻ*. Chỉnh tay chính xác từng % và có nút đặt lại. |
| **Áp dụng cho (`Apply to`)** | 5 Toggle riêng: **Poster (`Posters`)**, **Tiếp tục xem (`Continue Watching`)**, **Thẻ tập phim (`Episode Cards`)**, **Diễn viên (`Cast`)**, **Trailer (`Trailers`)** | Chọn bề mặt nào áp dụng hiệu ứng độ sâu thẻ. |
| **Đặt lại mặc định (`Reset to Default`)** | Nút bấm | Trả toàn bộ thông số độ sâu thẻ về mặc định. |

##### 8) Poster tùy chỉnh (`Custom Posters`) — *Chỉ Advanced*
- **Cấu hình qua điện thoại (`Configure via Phone`):** Quét mã QR trên điện thoại để nhập mẫu URL dịch vụ poster ngoài (ví dụ RPDB / Top Posters).
- **Xóa cấu hình (`Clear`):** Hiện khi đã thiết lập URL.
- **Áp dụng cho (`Apply to`):** 7 Toggle bật/tắt theo màn hình: *Trang chủ (`Home`)*, *Tiếp tục xem (`Continue Watching`)*, *Bộ sưu tập (`Collections`)*, *Thư viện (`Library`)*, *Tìm kiếm (`Search`)*, *Chi tiết (`Details`)*, *Đề xuất TV (`TV Recommendations`)*.

##### 9) Trang Chi tiết (`Detail Page`) — *Chỉ Advanced*
| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Tập phim (`Episodes`)** | **Kiểu lớp phủ tùy chọn tập (`Episode Options Overlay`)** | Chọn 1 trong 3: **Làm mờ (`Blur`)**, **Ảnh minh họa (`Artwork`)**, **Không có (`None`)** | `Blur` | Luôn hiện (Advanced) | Kiểu nền bảng tùy chọn khi bấm giữ vào một tập phim. |
| **Tập phim** | **Tập ngẫu nhiên (`Random Episode`)** | Toggle | *(theo DataStore)* | Luôn hiện (Advanced) | Hiện nút chọn phát một tập ngẫu nhiên trên trang Chi tiết phim bộ. |
| **Tập phim** | **Poster theo mùa (`Season Posters`)** | Toggle | — | Luôn hiện (Advanced) | Hiển thị poster riêng cho từng mùa phim. |
| **Tập phim** | **Làm mờ tập chưa xem (`Blur Unwatched Episodes`)** | Toggle | — | Luôn hiện (Advanced) | Làm mờ ảnh thu nhỏ các tập chưa xem để tránh lộ tình tiết. |
| **Tập phim** | **Điểm đánh giá tập phim (`Episode Ratings`)** | Chọn 1 trong 3: **Hiện (`Show`)**, **Ẩn (`Hide`)**, **Ẩn tập chưa xem (`Hide Unwatched`)** | — | Luôn hiện (Advanced) | Ẩn/hiện điểm đánh giá của từng tập phim. |
| **Trailer (`Trailers`)** | **Tự động phát trailer (`Autoplay Trailers`)** | Toggle | — | Khi bật hỗ trợ trailer trong app | Tự phát trailer trên trang Chi tiết phim. |
| **Trailer** | **Phát trailer ở nền (`Play Trailer in Background`)** | Toggle | — | Khi bật *Tự động phát trailer* | Phát trailer làm nền phía sau thông tin phim. |
| **Trailer** | **Tạm dừng trailer khi cuộn (`Pause Trailer on Scroll`)** | Toggle | — | Khi bật *Phát trailer ở nền* | Tự dừng phát nền khi người dùng cuộn xuống danh sách tập/diễn viên. |
| **Trailer** | **Độ trễ phát trailer (`Trailer Delay`)** | Thanh trượt `3s – 15s` (bước `1s`) | — | Khi bật *Tự động phát trailer* | Thời gian chờ trước khi trailer tự chạy. |
| **Trailer** | **Trailer 4K (`4K Trailers`)** | Toggle | — | Bản **`full`** (`youTubeTrailerPlaybackEnabled`) + bật Autoplay | Ưu tiên luồng YouTube 4K cho trailer nếu có. |
| **Trailer** | **Phụ đề trailer (`Trailer Subtitles`)** | Toggle | — | Bản **`full`** + bật Autoplay | Bật phụ đề tự động cho trailer YouTube. |
| **Trailer** | **Nút Trailer (`Trailer Button`)** | Toggle | — | Luôn hiện (Advanced) | Hiện/ẩn nút bấm xem Trailer thủ công trên trang Chi tiết. |
| **Siêu dữ liệu (`Metadata`)** | **Ưu tiên siêu dữ liệu từ tiện ích ngoài (`Prefer External Meta Addon Detail`)** | Toggle | — | Luôn hiện (Advanced) | Ưu tiên thông tin phim từ addon metadata đã cài thay vì mặc định. |
| **Siêu dữ liệu** | **Hiện đầy đủ ngày phát hành (`Show Full Release Date`)** | Toggle | — | Luôn hiện (Advanced) | Hiện ngày/tháng/năm phát hành đầy đủ thay vì chỉ năm. |

##### 10) Luồng phát (`Streams` / Stream Badges) — *Chỉ Advanced*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Nhãn dung lượng (`Size badges`)** | Toggle | `Bật (true)` | Luôn hiện (Advanced) | Hiện thẻ dung lượng tệp (VD `12.4 GB`) trên danh sách nguồn phát. |
| **Vị trí nhãn (`Badge position`)** | Chọn 1 trong 2: **Phía dưới (`Bottom`)**, **Phía trên (`Top`)** | `Phía dưới (Bottom)` | Luôn hiện (Advanced) | Vị trí hiển thị các nhãn thông số (4K, HDR, Atmos...) trên thẻ nguồn phát. |
| **URL nhãn Fusion (`Fusion badge URLs`)** | Mở mã QR cấu hình từ điện thoại | Chưa nhập | Luôn hiện (Advanced) | Quét QR để nạp bộ quy tắc lọc/gắn nhãn nâng cao (Fusion badge rules). |
| **Hiển thị trong trình phát (`Show in player`)** | Toggle | `Tắt (false)` | Chỉ bật được khi đã nạp *URL nhãn Fusion* | Hiện các nhãn đã cấu hình cả trong bảng *Chọn nguồn* của trình phát. |
| **Nhãn trình phát (`Player badges`)** | Chọn nguồn rule hoặc **Giống nhãn luồng phát (`Same as stream badges`)** | `Giống nhãn luồng phát` | Hiện khi bật *Hiển thị trong trình phát* | Chọn bộ nhãn riêng cho trình phát nếu có nhiều URL nhập. |
| **Biểu tượng tiện ích (`Addon logo`)** | Toggle | `Bật (true)` | Luôn hiện (Advanced) | Hiện/ẩn logo của addon bên cạnh mỗi nguồn phát. |

---

### 4.3 Nhóm `WATCH` (Nội dung & Phát lại)

#### A. Nội dung & Khám phá (`Content & Discovery`)
- **Đường dẫn:** `Cài đặt (Settings) → Nội dung & Khám phá (Content & Discovery)`
- **Điều kiện hiển thị tổng:** Luôn hiển thị ở mọi chế độ và mọi hồ sơ; các mục con bên trong có điều kiện riêng.

| Nhóm | Tên mục (VI / EN) | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Nguồn (`Sources`)** | **Tiện ích (`Addons`)** | Luôn hiện | Cài đặt, bật/tắt, đổi vị trí hoặc xóa Stremio Addons và Usenet tích hợp. *(Nếu là Hồ sơ phụ dùng chung tiện ích của Hồ sơ chính, màn hình sẽ ở chế độ Chỉ đọc: ẩn ô cài đặt, nút bật/tắt, đổi thứ tự và xóa).* |
| **Nguồn** | **Máy chủ đa phương tiện (`Media servers`)** | Luôn hiện | Kết nối máy chủ media cá nhân (**Jellyfin**, **Emby**, **Plex**, **Silo**) để xem phim từ NAS/Server riêng. |
| **Nguồn** | **Trình mở rộng (`Plugins`)** | Bản **`full`** + chế độ **`Advanced`** *(Ẩn trên Play Store & Essential)* | Quản lý kho lưu trữ (repository) và các plugin/scraper cục bộ. |
| **Trang chủ (`Home`)** | **Sắp xếp lại danh mục trang chủ (`Reorder home catalogs`)** | Chế độ **`Advanced`** + hồ sơ có quyền quản lý addon | Bật/tắt và sắp xếp lại thứ tự các hàng danh mục hiển thị trên Trang chủ. |
| **Trang chủ** | **Bộ sưu tập (`Collections`)** | Chế độ **`Advanced`** | Tạo, chỉnh sửa hoặc nhập/xuất các Bộ sưu tập (nhóm nhiều danh mục Addon, TMDB, Trakt thành thư mục). |

##### Chi tiết bên trong `Tiện ích (Addons)`
*Đường dẫn: `Cài đặt → Nội dung & Khám phá → Tiện ích`*
1. **Thiết lập tiện ích (`Install addon`):** *(Ẩn nếu chỉ đọc)* — Nhập URL manifest addon (`https://...`) rồi bấm **Cài đặt (`Install`)**.
2. **Quản lý từ điện thoại (`Manage from phone`):** Hiện mã QR cấu hình web trên cùng mạng Wi-Fi (chỉnh được Addons, hoặc cả Catalogs/Collections tùy chế độ & quyền hồ sơ).
3. **Làm mới Tiện ích (`Refresh Addons`):** Đồng bộ lại cấu hình addon mới nhất cho hồ sơ.
4. **Danh sách Đã cài đặt (`Installed`):**
   - Mỗi addon có công tắc **Bật/Tắt** (mặc định Bật), nút **Sắp xếp (`Reorder`)** *(ẩn ở Essential hoặc chỉ đọc)*, nút **Xóa (`Delete`)** *(ẩn nếu chỉ đọc)*.
   - **Usenet tích hợp sẵn (`Built-in Usenet`):** Không thể xóa; mặc định **Tắt (`false`)**. Bật lần đầu sẽ hiện bảng xác nhận **Bật (`Turn on`)**.

##### Chi tiết bên trong `Máy chủ đa phương tiện (Media servers)`
*Đường dẫn: `Cài đặt → Nội dung & Khám phá → Máy chủ đa phương tiện`*
- **Thêm Máy chủ (`Add server`):**
  - **Jellyfin / Emby:** Nhập **Địa chỉ máy chủ (`Server address`)**, **Tên người dùng (`Username`)**, **Mật khẩu (`Password`)** → **Kết nối (`Connect`)**.
  - **Plex:** Quét mã QR / nhập mã tại `plex.tv/link` → chọn máy chủ → chọn người dùng Plex Home → nhập mã PIN 4 số (nếu có).
  - **Silo:** Nhập địa chỉ máy chủ → chọn duyệt bằng mã (**Use a code**) hoặc mật khẩu (**Use password**) → chọn hồ sơ → nhập mã PIN (nếu có).
- **Cài đặt riêng của từng Máy chủ đã kết nối:**
  - **Đã bật (`Enabled`):** Toggle *(Mặc định: Bật)*.
  - **Sử dụng tiện ích siêu dữ liệu (`Use addon metadata`):** Toggle *(Mặc định: Tắt)* — Dùng metadata từ TMDB/addon thay vì metadata nội bộ server.
  - **Nhập tiến trình xem (`Import watch progress`):** Toggle *(Mặc định: Tắt)* — Đồng bộ các phim đang xem dở từ server vào *Tiếp tục xem*.
  - **Thư viện (`Libraries`):** Toggle bật/tắt từng thư viện phim/series.
  - **Làm mới thư viện (`Refresh libraries`)**, **Đăng nhập lại (`Sign in again`)**, **Xóa máy chủ (`Remove server`)**.

##### Chi tiết bên trong `Trình mở rộng (Plugins)`
*Đường dẫn: `Cài đặt → Nội dung & Khám phá → Trình mở rộng`* *(Chỉ bản `full` + `Advanced`)*
1. **Thêm kho lưu trữ (`Add repository`):** *(Ẩn nếu chỉ đọc)* — Nhập URL repo hoặc mã ngắn → **Thêm (`Add`)**.
2. **Quản lý từ điện thoại (`Manage from phone`):** *(Ẩn nếu chỉ đọc)* — Hiện mã QR quản lý repo.
3. **Bật nhà cung cấp trình mở rộng trên toàn hệ thống (`Enable plugin providers globally`):** Toggle *(Mặc định: Bật)*.
4. **Nhóm các nhà cung cấp theo kho lưu trữ (`Group plugin providers by repository`):** Toggle *(Mặc định: Tắt)*.
5. **Kho lưu trữ (`Repositories`) & Nhà cung cấp (`Providers`):** Bật/tắt toàn bộ hoặc từng scraper, **Làm mới (`Refresh`)**, **Xóa (`Remove`)**, và nút **Kiểm tra (`Test`)** để thử trả kết quả nguồn phát.

##### Chi tiết bên trong `Sắp xếp lại danh mục trang chủ (Reorder home catalogs)`
*Đường dẫn: `Cài đặt → Nội dung & Khám phá → Sắp xếp lại danh mục trang chủ`* *(Chỉ `Advanced` + không chỉ đọc)*
- **Theo thứ tự các tiện ích (`Follow addons order`):** Toggle *(Mặc định: Tắt)*. Khi Bật, thứ tự danh mục bám theo thứ tự cài Addon và khóa nút di chuyển từng danh mục addon.
- **Từng danh mục / Bộ sưu tập:** Công tắc bật/tắt hiển thị trên Trang chủ + nút di chuyển lên/xuống *(bộ sưu tập đang ghim lên đầu cần bỏ ghim mới di chuyển được)*.

##### Chi tiết bên trong `Bộ sưu tập (Collections)`
*Đường dẫn: `Cài đặt → Nội dung & Khám phá → Bộ sưu tập`* *(Chỉ `Advanced`)*
- **Xuất tệp (`Export File`):** *(Android 10+ khi đã có bộ sưu tập)* Xuất ra `nuvio-collections.json` trong thư mục Downloads.
- **Nhập (`Import`):** Nhập từ tệp Downloads (**Từ tệp / `From File`**) hoặc từ đường dẫn web (**Từ URL / `From URL`**).
- **Bộ sưu tập mới (`New Collection`) / Sửa Bộ sưu tập:**
  - *Tiêu đề hàng (`Row Title`)*, *Ảnh phông nền (`Backdrop Image`)*, *Ghim phía trên các danh mục (`Pin Above Catalogs` — mặc định Tắt)*, *Phát sáng khi chọn (`Focus Glow` — mặc định Bật)*, *Chế độ hiển thị (`View Mode`: Thẻ `Tabs` [mặc định] / Hàng `Rows` / Theo bố cục Trang chủ `Follow Home Layout`)*, *Hiển thị thẻ "Tất cả" (`Show "All" Tab` — mặc định Bật, hiện khi chọn Tabs)*.
  - **Thư mục (`Folders`) → Thêm/Sửa thư mục:** Tên thư mục, Ảnh bìa (*Không có / Emoji / URL ảnh*), Ảnh GIF khi chọn & *Phát ảnh GIF khi chọn*, *Ảnh/Video/Logo Khu vực Nổi bật*, *Hình dạng ô (`Poster` / `Rộng` / `Vuông` [mặc định])*, *Ẩn tiêu đề*, và **Nguồn (`Sources`)** (*Thêm danh mục Addon*, *Thêm nguồn TMDB* với 8 chế độ & 18 bộ lọc, *Thêm danh sách Trakt*).

---

#### B. Cài đặt Player (`Playback`)
- **Đường dẫn:** `Cài đặt (Settings) → Cài đặt Player (Playback)`

##### B1. Chế độ Cơ bản (`Essential` Mode)
*Khi đang ở chế độ Cơ bản, mục Cài đặt Player chỉ hiển thị 2 nhóm gọn nhẹ sau:*

| Nhóm | Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Phát lại cơ bản (`Playback basics`)** | **Lựa chọn luồng (`Stream selection`)** | Bấm để đổi qua lại: **Thủ công (`Manual`)** ↔ **Luồng đầu tiên (`First stream`)** | `Thủ công (Manual)` | Chọn tay nguồn phát mỗi lần bấm xem, hoặc tự phát luôn nguồn đầu tiên. |
| **Phát lại cơ bản** | **Tự động phát tập tiếp theo (`Auto-play next episode`)** | Toggle | `Tắt (false)` | Tự động chạy tập kế tiếp khi xem phim bộ. |
| **Phát lại cơ bản** | **Đề xuất sau khi phát (`Post-play Recommendations`)** | Toggle | `Bật (true)` | Hiện gợi ý phim/tập tiếp theo gần cuối video. |
| **Phát lại cơ bản** | **Luồng P2P (`P2P streams`)** | Toggle *(Bật lên có bảng xác nhận)* | `Tắt (false)` | Bật/tắt phát các nguồn torrent P2P trực tiếp. |
| **Phụ đề và âm thanh (`Subtitles and audio`)** | **Ngôn ngữ phụ đề (`Subtitle language`)** | Chọn 1: **Không có (`None`)**, **Ngôn ngữ hệ thống (`System default`)**, + 79 ngôn ngữ (gồm Tiếng Việt) | `Ngôn ngữ hệ thống` | Ngôn ngữ phụ đề tự động chọn khi mở phim. |
| **Phụ đề và âm thanh** | **Sử dụng phụ đề bắt buộc (`Use Forced Subtitles`)** | Toggle | `Bật (true)` | Tự bật phụ đề dịch biển hiệu/ngoại ngữ khi âm thanh đã đúng ngôn ngữ phụ đề. |
| **Phụ đề và âm thanh** | **Ngôn ngữ âm thanh (`Audio language`)** | Chọn 1: **Phương tiện mặc định (`Media default`)**, **Ngôn ngữ thiết bị (`Device language`)**, **Ngôn ngữ gốc (`Original language`)**, + 79 ngôn ngữ | `Ngôn ngữ thiết bị` | Ngôn ngữ lồng tiếng ưu tiên khi mở phim. |
| **Phụ đề và âm thanh** | **Thứ tự ưu tiên bộ giải mã (`Decoder Priority`)** | Chọn 1: `Chỉ dùng bộ giải mã thiết bị (0)`, `Ưu tiên bộ giải mã thiết bị (1)`, `Ưu tiên bộ giải mã ứng dụng (FFmpeg) (2)` | `Ưu tiên bộ giải mã thiết bị (1)` | Nếu bị mất tiếng hoặc không giải mã được âm thanh phim, đổi sang `Ưu tiên bộ giải mã ứng dụng (FFmpeg)`. |

##### B2. Chế độ Nâng cao (`Advanced` Mode — 10 mục mở rộng)
*Đường dẫn: `Cài đặt (Settings) → Cài đặt Player (Playback) → <Tên mục>`*

###### 1) Trình phát (`Player`)
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị / Khả dụng | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Trình phát mặc định (`Default Player`)** | Chọn 1: **Bên trong (`Internal`)**, **Bên ngoài (`External`)**, **Luôn hỏi (`Ask every time`)** | `Bên trong (Internal)` | Luôn hiện | Dùng trình phát sẵn có của app hay mở bằng app ngoài (VLC, MX Player, Kodi...). |
| **Lõi trình phát bên trong (`Internal Engine`)** | Chọn 1: **`ExoPlayer`**, **`Libmpv (Beta)`**, **`Tự động (Tốt nhất cho Nội dung) / Auto (Best for Content)`** *(ExoPlayer cho phim/TV, Libmpv cho Anime)* | `ExoPlayer` | Bị khóa nếu *Trình phát mặc định = Bên ngoài* | Đổi lõi giải mã. ExoPlayer mượt & hỗ trợ DV/HDR tốt nhất trên Android TV; Libmpv mạnh về phụ đề ASS anime và file hiếm. |
| **Tự động chuyển lõi trình phát khi khởi động bị lỗi (`Auto-switch engine on startup error`)** | Toggle | `Tắt (false)` | Khóa nếu chọn *Bên ngoài* hoặc đang bật *Dự phòng sang nguồn tiếp theo khi lỗi* | Tự chuyển giữa ExoPlayer và Libmpv nếu luồng không khởi chạy được. |
| **Giải phóng bộ giải mã trong nền (`Release decoder in background`)** | Toggle | `Tắt (false)` | Ẩn khi chọn *Bên ngoài* | Nhả decoder phần cứng khi thoát app tạm/bật màn hình chờ để tránh treo decoder trên một số TV Box. |
| **Chuyển phụ đề sang trình phát bên ngoài (`Forward subtitles to external player`)** | Toggle | `Tắt (false)` | Chỉ hiện khi chọn *Bên ngoài* hoặc *Luôn hỏi* | Tự tìm phụ đề từ addon và gửi kèm sang app trình phát ngoài. |
| **Gửi mốc thời gian phần giới thiệu và đoạn kết (`Send intro and outro timestamps`)** | Toggle | `Tắt (false)` | Chỉ hiện khi chọn *Bên ngoài* hoặc *Luôn hỏi* | Gửi mốc intro/outro sang app ngoài (nếu app đó hỗ trợ). |

###### 2) Lựa chọn luồng (`Stream Selection`)
| Tên mục (VI / EN) | Loại & Tùy chọn / Phạm vi | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Tự động chọn luồng (`Auto Stream Selection`)** | Chọn 1: **Thủ công (`Manual`)**, **Tự động phát nguồn đầu tiên (`Auto-play first source`)**, **Tự động phát theo biểu thức chính quy (`Auto-play regex match`)** | `Thủ công (Manual)` | Luôn hiện | Tự động chọn nguồn để phát luôn khi bấm Xem. |
| **Mẫu biểu thức chính quy (`Regex Pattern`)** | Nhập Regex hoặc chọn 13 mẫu nhanh (*Any 1080p+, 4K / Remux, 1080p Standard, 720p / Smaller, WEB Sources, BluRay Quality, HEVC / x265, AVC / x264, HDR / Dolby Vision, Dolby Atmos / DTS, English, No CAM/TS, No REMUX/HDR*) | Trống | Chỉ hiện khi chọn *Tự động phát theo biểu thức chính quy* | Tự động lọc và phát nguồn khớp điều kiện tên/chất lượng/codec. |
| **Chuyển sang nguồn phát khớp tiếp theo khi lỗi (`Fallback to next matching source on failure`)** | Toggle | `Tắt (false)` | Hiện khi không ở *Thủ công*; khóa nếu đang dùng *Tự động chuyển lõi* hoặc *Bên ngoài* | Tự nhảy sang nguồn dự phòng tiếp theo nếu nguồn đầu lỗi/chậm. |
| **Nguồn phát sẽ thử khi lỗi (`Sources to try on failure`)** | Thanh trượt `1 – 10` (bước `1`) | `3` | Khi bật *Chuyển sang nguồn tiếp theo* | Số lượng nguồn tối đa sẽ thử thêm. |
| **Thời gian để nguồn phát khởi chạy (`Time for a source to start`)** | Thanh trượt `5s – 45s` (bước `5s`) | `15s` | Khi bật *Chuyển sang nguồn tiếp theo* | Thời gian chờ tối đa trước khi coi nguồn đó bị lỗi và chuyển nguồn mới. |
| **Phạm vi nguồn tự động phát (`Auto-play Source Scope`)** | Chọn 1: **Tất cả nguồn (`All sources`)**, **Chỉ tiện ích đã cài đặt (`Installed addons only`)**, **Chỉ trình mở rộng đã bật (`Enabled plugins only`)** *(ẩn trên Play Store)* | `Tất cả nguồn` | Hiện khi không ở *Thủ công* | Giới hạn tự động phát chỉ lấy từ Addon hay Plugin. |
| **Tiện ích được phép (`Allowed Addons`)** | Chọn nhiều (hoặc tất cả) | Tất cả | Hiện khi không ở *Thủ công* & phạm vi có Addon | Chỉ định addon nào được tự động phát. |
| **Trình mở rộng được phép (`Allowed Plugins`)** | Chọn nhiều (hoặc tất cả) | Tất cả | Hiện khi bản `full` & phạm vi có Plugin | Chỉ định plugin nào được tự động phát. |
| **Thời gian chờ khi chọn luồng (`Stream Selection Timeout`)** | Thanh trượt rời rạc: `0 (Ngay lập tức), 1..10, 15, 20, 25, 30s, Không giới hạn (Unlimited)` | `30s` | Luôn hiện | Đợi tối đa bao lâu để các addon trả đủ nguồn trước khi tự chọn. |
| **Tải trước nguồn tập tiếp theo (`Preload Next Episode Sources`)** | Toggle | `Bật (true)` | Luôn hiện | Tự tìm sẵn nguồn cho tập tiếp theo trước khi tập hiện tại hết 10 phút. |
| **Dùng lại liên kết cuối (`Reuse Last Link`)** | Toggle | `Tắt (false)` *(khi chưa cài)* | Luôn hiện | Phát lại ngay link cũ từng chạy thành công trong thời hạn lưu đệm. |
| **Thời gian lưu bộ nhớ đệm liên kết cuối (`Last Link Cache Duration`)** | Chọn 1: `1h, 2h, 3h, 6h, 12h, 24h (1 ngày), 48h (2 ngày), 72h (3 ngày), 168h (7 ngày)` | `24h (1 ngày)` | Hiện khi bật *Dùng lại liên kết cuối* | Thời hạn lưu nhớ link phát gần nhất. |

###### 3) Tiếp theo (`Up Next`)
| Tên mục (VI / EN) | Loại & Tùy chọn / Phạm vi | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Tự động phát tập tiếp theo (`Auto-play Next Episode`)** | Toggle | `Tắt (false)` | Luôn hiện | Tự động chuyển sang tập sau khi gần hết tập hiện tại. |
| **Dự phòng sang addon khác (`Fall back to another add-on`)** | Toggle | `Bật (true)` | Khi bật *Tự động phát tập tiếp theo* | Nếu addon đang xem không có tập kế tiếp, tự tìm nguồn tương đồng từ addon khác. |
| **Chế độ Ngưỡng tập tiếp theo (`Next Episode Threshold Mode`)** | Chọn 1: **Phần trăm (`Percentage`)**, **Số phút trước khi kết thúc (`Minutes before end`)** | `Phần trăm` | Luôn hiện | Cách tính thời điểm hiện bảng đếm ngược tập sau. |
| **Ngưỡng phần trăm (`Threshold Percentage`)** | Thanh trượt `97% – 100%` (bước `0.5%`) | `99%` | Khi chọn *Phần trăm* | Mốc % thời lượng hiện nút Tập tiếp. |
| **Ngưỡng phút (`Threshold Minutes`)** | Thanh trượt `0 – 3.5 phút` (bước `0.5 phút`) | `2 phút` | Khi chọn *Số phút trước khi kết thúc* | Số phút cuối phim để hiện nút Tập tiếp. |
| **Bạn vẫn đang xem chứ? (`Are You Still Watching?`)** | Toggle | `Tắt (false)` | Khi bật *Tự động phát tập tiếp theo* | Hỏi xác nhận sau vài tập tự phát liên tiếp để tránh chạy suốt đêm. |
| **Ngưỡng tập phim (`Episode Threshold`)** | Thanh trượt `2 – 6` tập (bước `1`) | `3` | Khi bật *Bạn vẫn đang xem chứ?* | Số tập tự chạy liên tiếp trước khi hỏi xác nhận. |
| **Ưu tiên nhóm phát liên tục (`Prefer Binge Group (Next Episode)`)** | Toggle | `Bật (true)` | Luôn hiện | Khi sang tập mới, ưu tiên nguồn cùng nhóm chất lượng/addon (Binge Group) với tập trước. |
| **Dùng lại nhóm phát liên tục (`Reuse Binge Group`)** | Toggle | `Tắt (false)` | Khi bật *Ưu tiên nhóm phát liên tục* | Nhớ nhóm chất lượng ưa thích giữa các lần mở phim khác nhau. |
| **Đề xuất sau khi phát (`Post-play Recommendations`)** | Toggle | `Bật (true)` | Luôn hiện | Hiện gợi ý phim liên quan ở cuối phim. |
| **Thời điểm đề xuất phim (`Movie Recommendation Timing`)** | Thanh trượt `80% – 100%` (bước `1%`) | `96%` | Khi bật *Đề xuất sau khi phát* | Mốc % thời lượng hiện gợi ý cho phim lẻ. |

###### 4) Bỏ qua phân đoạn (`Skip Segments`)
*Tất cả đều bị khóa nếu Trình phát mặc định = Bên ngoài.*
| Tên mục (VI / EN) | Loại | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Bỏ qua Giới thiệu (`Skip Intro`)** | Toggle | `Bật (true)` | Luôn hiện | Phát hiện và hiện nút bỏ qua Intro/Recap/Outro (dùng IntroDB, Anime-Skip, Chapters). |
| **Tự động bỏ qua: Giới thiệu / Mở đầu (`Intro / Opening`)** | Toggle | `Tắt (false)` | Bật được khi *Skip Intro = BẬT* | Tự nhảy qua đoạn mở đầu không cần bấm nút. |
| **Tự động bỏ qua: Tóm tắt (`Recap`)** | Toggle | `Tắt (false)` | Bật được khi *Skip Intro = BẬT* | Tự nhảy qua đoạn tóm tắt tập trước. |
| **Tự động bỏ qua: Đoạn kết / Kết thúc (`Outro / Ending`)** | Toggle | `Tắt (false)` | Bật được khi *Skip Intro = BẬT* | Tự nhảy qua đoạn kết anime. |
| **Tự động bỏ qua: Danh đề kết thúc (`End Credits`)** | Toggle | `Tắt (false)` | Bật được khi *Skip Intro = BẬT* | Tự nhảy qua credit cuối phim lẻ (vẫn giữ cảnh post-credit). |

###### 5) Giao diện trình phát (`Player Interface`)
| Tên mục (VI / EN) | Loại | Mặc định | Điều kiện khả dụng | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Lớp phủ Đang tải (`Loading Overlay`)** | Toggle | `Bật (true)` | Khóa nếu chọn *Bên ngoài* | Hiện màn hình chờ cho tới khi khung hình đầu tiên xuất hiện. |
| **Hiển thị trạng thái tải (`Show loading status`)** | Toggle | `Bật (true)` | Luôn bật được | Hiện chi tiết từng bước kết nối nguồn khi đang tải. |
| **Lớp phủ Tạm dừng (`Pause Overlay`)** | Toggle | `Bật (true)` | Khóa nếu chọn *Bên ngoài* | Hiện thông tin phim khi tạm dừng quá 5 giây. |
| **Đồng hồ hiển thị trên màn hình (`OSD Clock`)** | Toggle | `Bật (true)` | Khóa nếu chọn *Bên ngoài* | Hiện giờ hiện tại và giờ kết thúc dự kiến trên thanh điều khiển. |
| **Cảnh báo nội dung (`Content Warnings`)** | Toggle | `Bật (true)` | Khóa nếu chọn *Bên ngoài* | Hiện cảnh báo độ tuổi/nội dung nhạy cảm khi bắt đầu phát. |
| **Hiển thị chương (`Show Chapters`)** | Toggle | `Tắt (false)` | Khóa nếu chọn *Bên ngoài* | Đọc chapter từ file MKV/mpv để đánh dấu trên thanh tiến trình và nút Chương. |
| **Hiển thị tên chương (`Show Chapter Title`)** | Toggle | `Bật (true)` | Bật được khi *Hiển thị chương = BẬT* | Hiện tên chương đang xem phía trên thanh tiến trình. |

###### 6) Âm thanh (`Audio`)
*Tất cả bị khóa nếu chọn Trình phát Bên ngoài.*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị / Khả dụng | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Ngôn ngữ âm thanh ưu tiên (`Preferred Audio Language`)** | Chọn 1: `Mặc định (tệp phương tiện)`, `Ngôn ngữ thiết bị`, `Ngôn ngữ gốc`, + 79 ngôn ngữ | `Ngôn ngữ thiết bị` | Luôn hiện | Chọn rãnh âm thanh ưu tiên hàng đầu. |
| **Ngôn ngữ ưu tiên thứ hai (`Secondary Preferred Audio Language`)** | Chọn 1: `Không có`, `Ngôn ngữ gốc`, + 79 ngôn ngữ | `Không có (None)` | Luôn hiện | Ngôn ngữ âm thanh dự phòng thứ 2. |
| **Bỏ qua đoạn im lặng (`Skip Silence`)** | Toggle | `Tắt (false)` | Hiện khi dùng ExoPlayer / Auto | Tua nhanh qua khoảng lặng kéo dài. |
| **Chế độ ban đêm (`Night Mode`)** | Chọn 1: **Tắt (`Off`)**, **Nhẹ (`Light` +6 dB)**, **Vừa (`Medium` +10 dB)**, **Mạnh (`Strong` +15 dB)** | `Tắt (Off)` | Hiện khi dùng ExoPlayer / Auto | Tăng rõ lời thoại và giảm tiếng nổ lớn khi xem đêm (không tác dụng khi passthrough ra soundbar/AVR). |
| **Ghi nhớ độ trễ âm thanh cho từng thiết bị (`Remember audio delay per device`)** | Toggle | `Bật (true)` | Luôn hiện | Tự nhớ mức *Audio Delay* riêng cho loa TV, tai nghe Bluetooth, soundbar HDMI... |
| **Thứ tự ưu tiên bộ giải mã (`Decoder Priority`)** | Chọn 1: `0` (*Chỉ dùng bộ giải mã thiết bị*), `1` (*Ưu tiên bộ giải mã thiết bị*), `2` (*Ưu tiên bộ giải mã ứng dụng (FFmpeg)*) | `1` (*Ưu tiên bộ giải mã thiết bị*) | Hiện khi dùng ExoPlayer / Auto | Phải chọn mức `2` mới bật được Downmix; phải chọn khác `0` mới bật được Force AC-3. |
| **Bật tính năng hạ kênh âm thanh (`Enable downmix`)** | Toggle | `Tắt (false)` | ExoPlayer/Auto; chỉ bật được khi *Decoder Priority = 2* và tắt *Force AC-3 Optical* | Dùng FFmpeg gộp âm thanh 5.1/7.1 xuống số kênh phù hợp loa TV/soundbar, giúp lời thoại to rõ hơn. |
| **Số lượng kênh (`Number of channels`)** | Chọn 1: `2.0, 2.1, 3.0, 3.1, 4.0, 4.1, 5.0, 5.1, 7.0, 7.1` | `7.1` | Hiện khi đang bật Downmix | Số kênh loa đầu ra cho bộ hạ kênh FFmpeg. |
| **Giữ nguyên âm lượng gốc khi hạ kênh âm thanh (`Maintain original audio on downmix`)** | Toggle | `Bật (true)` | Hiện khi đang bật Downmix | Tránh bị tụt âm lượng khi gộp nhiều kênh. |
| **Mức LFE khi hạ kênh âm thanh (`LFE level on downmix`)** | Chọn 1: `Tắt (0%)`, `50%`, `100%` | `Tắt (Off)` | Hiện khi bật Downmix; chỉ bật được khi chọn kênh `.0` (`2.0, 3.0, 4.0, 5.0, 7.0`) | Trộn tiếng bass siêu trầm (.1) vào loa chính nếu hệ thống không có loa sub. |
| **Phát lại qua đường hầm (`Tunneled Playback`)** | Toggle | `Tắt (false)` | ExoPlayer/Auto; khóa nếu *Decoder Priority = 2* hoặc bật *Force AC-3* | Đồng bộ hình/tiếng cấp phần cứng trên Android TV. *(Nếu bị đứng hình hoặc không phát được âm thanh, thử tắt mục này).* |
| **Buộc chuyển mã AC-3 (Cổng quang/SPDIF) (`Force AC-3 Transcoding (Optical/SPDIF)`)** | Toggle | `Tắt (false)` | ExoPlayer/Auto; khóa nếu *Decoder Priority = 0* | Chuyển âm thanh TrueHD/DTS/AAC 5.1 sang Dolby Digital (AC-3 5.1) theo thời gian thực cho TV/loa cắm dây quang Optical. |

###### 7) Phụ đề (`Subtitles`)
*Khóa khi dùng trình phát Bên ngoài (trừ 2 mục chọn Ngôn ngữ nếu bật `Chuyển phụ đề sang trình phát bên ngoài`).*
| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn / Phạm vi | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Ngôn ngữ (`Languages`)** | **Ngôn ngữ ưu tiên (`Preferred Language`)** | Chọn: `Không có`, `Ngôn ngữ hệ thống`, + 79 ngôn ngữ | `Ngôn ngữ hệ thống` | Luôn hiện | Ngôn ngữ phụ đề ưu tiên số 1. |
| **Ngôn ngữ** | **Ngôn ngữ ưu tiên thứ hai (`Secondary Preferred Language`)** | Chọn: `Không có`, + 79 ngôn ngữ | `Không có` | Luôn hiện | Ngôn ngữ phụ đề dự phòng số 2. |
| **Ngôn ngữ** | **Tự động đồng bộ phụ đề (`Auto Sync Subtitles`)** | Toggle | `Bật (true)` | Luôn hiện | Tự căn chỉnh lệch thời gian phụ đề rời từ addon theo phụ đề nhúng trong video. |
| **Ngôn ngữ** | **Dung sai tự động đồng bộ (`Auto Sync Tolerance`)** | Thanh trượt rời rạc: `0 (Tắt), 100, 200, 300, 400, 500 ms` | `300 ms` | Khi bật *Tự động đồng bộ phụ đề* | Bỏ qua chỉnh sửa nếu độ lệch nhỏ hơn hoặc bằng ngưỡng này. |
| **Ngôn ngữ** | **Đồng bộ phụ đề theo âm thanh (`Sync subtitles to audio`)** | Toggle | `Tắt (false)` | Bật được khi *Tự động đồng bộ = BẬT* | Phân tích âm thanh lời thoại để tự căn phụ đề khi video không có phụ đề nhúng. |
| **Ngôn ngữ** | **Mô hình giọng nói tiếng Anh (74 MB) (`English speech model (74 MB)`)** | Nút **Tải xuống (`Download`)** / **Xóa (`Delete`)** | Chưa tải | Khi bật *Đồng bộ theo âm thanh* | Tải model offline (~74 MB) tăng độ chính xác khớp thoại tiếng Anh. |
| **Ngôn ngữ** | **Lấy mẫu âm thanh (`Audio sampling`)** | Chọn 1: **Tắt (`Off`)** *(không chạy với MPV)*, **Thấp (`Low` — max 75 MB)**, **Cao (`High` — max 150 MB)** | `Thấp (Low)` | Khi bật *Đồng bộ theo âm thanh* | Mức đọc trước âm thanh để căn lệch nhanh hơn. |
| **Ngôn ngữ** | **Sử dụng phụ đề bắt buộc (`Use Forced Subtitles`)** | Toggle | `Bật (true)` | Luôn hiện | Tự chọn phụ đề forced khi audio đã khớp ngôn ngữ phụ đề. |
| **Ngôn ngữ** | **Chỉ hiển thị ngôn ngữ ưu tiên (`Show Only Preferred Languages`)** | Toggle | `Tắt (false)` | Bật được khi đã chọn ít nhất 1 ngôn ngữ ưu tiên | Ẩn bớt ngôn ngữ lạ khỏi danh sách chọn phụ đề trong trình phát. |
| **Ngôn ngữ** | **Loại bỏ chú thích phụ đề (`Strip SDH subtitles`)** | Toggle | `Tắt (false)` *(khi chưa đặt)* | Luôn hiện | Lọc bỏ mô tả tiếng động như `[tiếng cửa đóng]`, `(thở dài)`. |
| **Kiểu (`Style`)** | **Giao diện phụ đề (`Subtitle Appearance`)** | Mở hộp thoại chỉnh chi tiết *(xem bên dưới)* | — | Luôn hiện | Tùy chỉnh phông, cỡ chữ, màu, viền, bóng, vị trí phụ đề. |
| **Kiểu** | **Kiểu riêng cho HDR / Dolby Vision (`Separate HDR / Dolby Vision style`)** | Toggle | `Tắt (false)` | Luôn hiện | Giảm chói mắt cho phụ đề khi xem phim HDR/DV. |
| **Kiểu** | **Màu chữ HDR (`HDR Text Color`)** | Chọn 9 màu + Độ mờ `0–100%` | `Trắng (#FFFFFFFF)` | Khi bật *Kiểu riêng HDR* | Màu phụ đề riêng cho nội dung HDR/DV. |
| **Kiểu** | **Độ sáng phụ đề HDR (`HDR Brightness`)** | Thanh trượt `0% – 100%` (bước `5%`) | `40%` | Khi bật *Kiểu riêng HDR* | Giảm độ sáng chữ trắng trên màn hình HDR. |
| **Kiểu** | **Làm mờ nút điều khiển trình phát khi bật HDR (`Dim player controls on HDR`)** | Toggle | `Tắt (false)` | Khi bật *Kiểu riêng HDR* | Giảm độ chói của menu điều khiển khi xem HDR. |
| **Kết xuất nâng cao** | **Sử dụng libass cho phụ đề ASS/SSA (`Use libass for ASS/SSA subtitles`)** | Toggle | `Bật (true)` | Luôn hiện | Giữ nguyên hiệu ứng, màu sắc và vị trí chuẩn của phụ đề ASS (nhất là Anime). |
| **Kết xuất nâng cao** | **Chế độ kết xuất ASS (`ASS Render Mode`)** | Chọn 1: **Lớp phủ (`Overlay` — giữ HDR)**, **Hiệu ứng video (`Video Effect` — khớp từng frame, hạ HDR sang SDR)** | `Lớp phủ (Overlay)` | Khi bật `libass` *(Khóa ở `Overlay` nếu bật Tunneled Playback)* | Đổi sang `Video Effect` nếu phụ đề ASS bị lệch nhịp từng frame. |
| **Kết xuất nâng cao** | **Độ phân giải kết xuất phụ đề (`Subtitle Render Resolution`)** | Chọn 1: `1:1 (FULL)`, `¾`, `½`, `⅓`, `¼` | `1:1` | Khi bật `libass` | Hạ xuống `¾` hoặc `½` nếu TV Box yếu bị giật khi xem anime nhiều hiệu ứng chữ. |

> **Chi tiết hộp thoại `Giao diện phụ đề (Subtitle Appearance)`:**
> - **Phông chữ (`Font`):** `Mặc định (Default)` *(mặc định)*, `PhimMoi` *(hỗ trợ tiếng Việt rất đẹp)*, `Oswald`, `Có chân (Serif)`, `Đơn cách (Monospace)`, hoặc **Nhập từ điện thoại (`Import from Phone`)** file `.ttf`/`.otf` (≤ 10 MB).
> - **Cỡ chữ (`Size`):** `50% – 200%` (bước `10%`, mặc định `100%` hoặc `120%` sau khi Đặt lại).
> - **In đậm (`Bold`):** Toggle *(Mặc định: Tắt)*.
> - **Màu chữ (`Text Color`):** 9 màu *(Mặc định của fork: **Vàng / Yellow**)*.
> - **Độ mờ chữ (`Text Opacity`):** `0% – 100%` (bước `5%`, mặc định `100%`).
> - **Màu nền (`Background Color`)** & **Độ mờ nền (`Background Opacity` `0–100%`)** & **Độ bo góc (`Corner Roundness` `0–24`)**: Mặc định nền trong suốt `0%`.
> - **Viền chữ (`Outline`):** Toggle *(Mặc định: Bật)*, **Màu viền** *(Mặc định: Đen)*, **Độ dày viền (`1–15`, mặc định `2`)**.
> - **Đổ bóng (`Drop Shadow`):** Toggle *(Mặc định: Tắt)*, **Độ mờ bóng (`0–100%`, mặc định `75%`)**, **Kích thước bóng (`1–8`, mặc định `2`)**.
> - **Vị trí phụ đề (`Vertical Offset`):** `-20% – 50%` (bước `1%`, mặc định `5%`).
> - **Đặt lại giao diện (`Reset Appearance`):** Khôi phục về mặc định.

###### 8) Video (`Video`)
*Khóa khi dùng trình phát Bên ngoài.*
| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Tốc độ khung hình & Độ phân giải** | **Khớp tốc độ khung hình (`Frame Rate Matching`)** | Chọn 1: **Tắt (`Off`)**, **Khi bắt đầu (`On start`)**, **Khi bắt đầu/dừng (`On start/stop`)** | `Tắt (Off)` | Luôn hiện *(Có cảnh báo nếu TV không hỗ trợ đổi Hz)* | Tự chuyển TV về đúng 24Hz/23.976Hz theo phim để hết khựng khung hình (judder). |
| **Tốc độ khung hình & Độ phân giải** | **Khớp độ phân giải (`Resolution matching`)** | Toggle | `Tắt (false)` | Luôn hiện | Tự đổi độ phân giải xuất của màn hình theo video. |
| **Dolby Vision & HDR** | **Xử lý DV Profile 7 (`DV7 Handling` / `dv7_handling_title`)** | Chọn 1: **Tự động (`Auto`)**, **Lớp nền HDR10 (`HDR10 Base Layer`)**, **Chuyển sang DV 8.1 (`Convert to DV 8.1 / libdovi`)**, **Bỏ lớp DV (`Strip DV`)**, **Tắt (`Off`)** | `Tự động (Auto)` | Chỉ khi dùng ExoPlayer / Auto | Xử lý phim Blu-ray Dolby Vision Profile 7 nếu TV bị màn hình đen hoặc ám tím/xanh lá. |
| **Dolby Vision & HDR** | **Giữ nguyên mapping khi chuyển DV7→8.1** | Toggle | `Tắt (false)` | ExoPlayer/Auto; bật được khi chọn *Convert to DV 8.1* | Giữ nguyên L1/L2 metadata khi chuyển sang Profile 8.1. |
| **Dolby Vision & HDR** | **Chuyển DV5 sang DV8.1 (`Convert DV5 to DV8.1`)** | Toggle | `Tắt (false)` | ExoPlayer/Auto; bật được khi chọn *Convert to DV 8.1* | Chuyển luồng DV Profile 5 sang 8.1 cho thiết bị kén Profile 5. |
| **Dolby Vision & HDR** | **Xóa DOVI Level 5 (viền đen)** | Toggle | `Tắt (false)` | ExoPlayer/Auto | Xóa vùng cắt biên L5 nếu hình bị cắt sai viền đen. |
| **Dolby Vision & HDR** | **Loại bỏ HDR10+ SEI** | Toggle | `Tắt (false)` | ExoPlayer/Auto | Bỏ metadata HDR10+ nếu TV bị chớp sáng hoặc sai màu với luồng hybrid HDR10+/DV. |
| **Dolby Vision & HDR** | **Nền viền đen tuyệt đối (`True black letterbox`)** | Toggle | `Tắt (false)` | ExoPlayer/Auto | Làm viền đen trên/dưới đen tuyệt đối khi xem tỷ lệ điện ảnh. |
| **Giải mã MPV** | **Giải mã phần cứng MPV (`Hardware Decode`)** | Chọn 1: `Auto Safe`, `Hardware Copy`, `Hardware Direct`, `Disabled (Software)`, `Legacy Direct Copy` | `Hardware Direct` | Chỉ hiện khi dùng Libmpv / Auto | Chọn chế độ tăng tốc GPU khi phát bằng Libmpv (nếu bị sọc xanh/lỗi hình, thử đổi sang `Auto Safe` hoặc `Hardware Copy`). |
| **Giải mã MPV** | **Dự phòng phần mềm Hi10p / Gnext** | Toggle | `Tắt (false)` | Chỉ hiện khi dùng Libmpv / Auto | Tự chuyển về giải mã CPU cho anime H.264 10-bit (Hi10p) mà GPU TV không hỗ trợ. |

###### 9) Bộ đệm & Mạng (`Buffer & Network`)
*Chỉ hiển thị khi Lõi trình phát là **ExoPlayer** hoặc **Tự động (`Auto`)** (ẩn khi chọn thuần Libmpv).*
| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn / Phạm vi | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Hiệu năng** | **Chế độ Hiệu năng Nuvio (`Nuvio Performance Mode`)** | Toggle | `Tắt (false)` | Cần Android 8.0+ (API 26+) | Dùng cấp phát bộ nhớ native cho ExoPlayer, cho phép bộ đệm lớn hơn mà không tràn Java heap (hiển thị dung lượng RAM máy & ngưỡng an toàn). |
| **Bộ đệm (`Buffer`)** | **Bộ đệm tùy chỉnh (`Custom Buffer`)** | Toggle | `Tắt (false)` | Luôn hiện | Bật các thanh trượt chỉnh sâu thời gian & dung lượng RAM đệm. |
| **Bộ đệm** | *Bộ đệm tối thiểu (`Min Buffer`)* | `5s – 120s` (hoặc `1200s` nếu bật Performance Mode) | `15s` | Khi bật *Bộ đệm tùy chỉnh* | Thời lượng đệm tối thiểu trước khi dừng tải. |
| **Bộ đệm** | *Bộ đệm tối đa (`Max Buffer`)* | `5s – 120s` (hoặc `1200s`) | `45s` | Khi bật *Bộ đệm tùy chỉnh* | Thời lượng đệm tối đa giữ trong RAM. |
| **Bộ đệm** | *Đệm ban đầu (`Initial Buffer`)* | `1s – 60s` | `5s` | Khi bật *Bộ đệm tùy chỉnh* | Thời lượng đệm cần có để bắt đầu phát ngay. |
| **Bộ đệm** | *Đệm sau khi giật (`Buffer After Rebuffer`)* | `1s – 120s` | `3s` | Khi bật *Bộ đệm tùy chỉnh* | Thời lượng cần nạp lại sau khi bị đứng mạng. |
| **Bộ đệm** | *Đệm lùi (`Back Buffer`)* | `0s – 120s` (bước `5s`) | `0s` | Khi bật *Bộ đệm tùy chỉnh* | Giữ lại đoạn đã xem trong RAM để tua lùi không cần tải lại. |
| **Bộ đệm** | *Quản lý bộ nhớ tự động (`Managed Memory Budget`)* | Toggle | `Tắt (false)` | Khi bật *Bộ đệm tùy chỉnh* | Tự giới hạn *Target Buffer Size* theo RAM an toàn của thiết bị. |
| **Bộ đệm** | *Dung lượng đệm mục tiêu (`Target Buffer Size`)* | Thanh trượt theo bước `25 MB` (tối thiểu `50 MB`, tối đa tới `2048 MB` nếu cho phép đệm lớn) | `50 MB` | Khi bật *Bộ đệm tùy chỉnh* (khóa nếu bật *Quản lý tự động*) | Giới hạn RAM tối đa cho bộ đệm phát. |
| **Bộ đệm** | *Cho phép bộ đệm lớn (`Allow Large Target Buffer`)* | Toggle | `Tắt (false)` | Khi bật *Bộ đệm tùy chỉnh* & tắt *Quản lý tự động* | Mở trần thanh trượt dung lượng đệm lên 2048 MB (cẩn thận tràn RAM trên box 2 GB). |
| **Bộ nhớ đệm đĩa (`Cache`)** | **Bộ nhớ đệm đĩa VOD (`VOD Disk Cache`)** | Toggle | `Tắt (false)` | Luôn hiện | Lưu tạm dữ liệu phim đang phát vào bộ nhớ trong (ổ cứng TV) thay vì chỉ RAM. |
| **Bộ nhớ đệm đĩa** | *Tự động chọn dung lượng (`Auto Size`)* | Toggle | `Bật (AUTO)` | Khi bật *VOD Disk Cache* | Tự tính dung lượng cache đĩa theo bộ nhớ trống của TV. |
| **Bộ nhớ đệm đĩa** | *Dung lượng đệm đĩa (`Disk Cache Size`)* | `100 MB – tối đa theo dung lượng trống` (chừa trống 1 GB, trần `65.536 MB`, bước `50 MB`) | `500 MB` | Khi tắt *Auto Size* | Tự đặt giới hạn dung lượng file cache đĩa (áp dụng sau khi khởi động lại phát). |
| **Mạng (`Network`)** | **Cài đặt mạng tùy chỉnh (`Custom Network`)** | Toggle | `Tắt (false)` | Luôn hiện | Mở tùy chỉnh tải đa luồng tăng tốc nguồn chậm. |
| **Mạng** | *Kết nối đồng thời (`Parallel Connections`)* | Toggle | `Tắt (false)` | Khi bật *Custom Network* | Chia file video thành nhiều đoạn tải song song (rất hiệu quả với nguồn Debrid/server giới hạn tốc độ 1 luồng). |
| **Mạng** | *Số lượng kết nối (`Connection Count`)* | `2 – 4` (tối đa `16` nếu bật *Performance Mode*) | `2` | Khi bật *Parallel Connections* | Số kết nối tải cùng lúc. |
| **Mạng** | *Kích thước đoạn (`Chunk Size`)* | `256 KB, 512 KB, 1 MB, 2 MB, 4 MB, 8 MB, 16 MB, ..., 128 MB` | `16 MB` | Khi bật *Parallel Connections* | Kích thước mỗi đoạn tải song song. |

###### 10) P2P / Torrent (`P2P`)
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Bật luồng P2P (`Enable P2P`)** | Toggle *(có bảng chấp thuận)* | `Tắt (false)` | Cho phép tải và phát trực tiếp nguồn torrent P2P trong app. |
| **Ẩn thống kê Torrent (`Hide Torrent Stats`)** | Toggle | `Tắt (false)` | Ẩn thanh thông số tốc độ tải/seed/peer khi đang phát P2P. |
| **Hồ sơ Torrent (`Torrent Profile`)** | Chọn 1: **Nhẹ (`Soft`)**, **Cân bằng (`Balanced`)**, **Nhanh (`Fast`)** | `Cân bằng (Balanced)` | Điều chỉnh mức độ kết nối peer và chiếm dụng băng thông/CPU của libtorrent. |
| **Dung lượng bộ nhớ đệm (`Cache Size`)** | Chọn 1: **Chỉ dùng RAM (`Memory Only`)**, **Không lưu (`None`)**, **`2 GB`**, **`5 GB`**, **`10 GB`** | `2 GB` | Dung lượng bộ nhớ lưu mảnh torrent tạm trên máy. *(Box bộ nhớ trong ít nên chọn `Memory Only` hoặc `2 GB`)*. |
| **Xóa bộ nhớ đệm Torrent (`Clear Cache`)** | Hành động *(khóa khi đang phát)* | — | Xóa sạch dữ liệu torrent tạm để giải phóng dung lượng bộ nhớ trong. |

---

### 4.4 Nhóm `SERVICES` (Tích hợp, Tiện ích mở rộng của Fork & Theo dõi)

#### A. Tích hợp (`Integrations`)
- **Đường dẫn:** `Cài đặt (Settings) → Tích hợp (Integrations) → <Dịch vụ>`
- **Điều kiện hiển thị:** Luôn hiển thị ở mọi chế độ và mọi hồ sơ.

##### 1) Dịch vụ liên kết / Debrid (`Connected Services`)
*Đường dẫn: `Cài đặt → Tích hợp → Dịch vụ liên kết`* *(Lưu theo từng hồ sơ; hiện ghi chú đây là tích hợp thử nghiệm).*
- **Thư viện đám mây (`Cloud library`):** Toggle *(Mặc định: `Bật (true)`, chỉ bật được khi đã kết nối Torbox hoặc Premiumize)* — Duyệt và phát file lưu sẵn trên đám mây của bạn.
- **Phân giải liên kết phát được (`Resolve playable links`):** Toggle *(Mặc định: `Tắt (false)`, chỉ bật được khi có dịch vụ Debrid kết nối)* — Tự phân giải link xem trực tiếp từ các nguồn tìm được.
- **Phân giải bằng (`Resolve with`):** Chọn tài khoản Debrid ưu tiên *(chỉ hiện khi kết nối >= 2 dịch vụ)*.
- **Tài khoản (`Accounts`):** Hỗ trợ hiển thị trên UI gồm **Torbox** và **Premiumize** (đăng nhập bằng mã thiết bị / QR; *Real-Debrid đang ẩn trên UI*).
- **Chuẩn bị liên kết (`Link Preparation`):** *(Hiện khi bật Phân giải liên kết)*
  - **Chuẩn bị liên kết (`Prepare links`):** Toggle *(Mặc định: `Tắt (false)`, bật lên mặc định chuẩn bị `2` link)* — Phân giải sẵn link ngay khi vừa vào trang Chi tiết phim.
  - **Liên kết cần chuẩn bị (`Links to prepare`):** Chọn `[1, 2, 3, 5]` *(Khuyên giữ số nhỏ để tránh bị dịch vụ Debrid giới hạn lượt gọi).*
- **Định dạng (`Formatting`):**
  - **Trình chỉnh sửa web (`Web editor`):** Quét QR để chỉnh mẫu hiển thị nguồn & bộ lọc trên trình duyệt điện thoại.
  - **Sử dụng cho máy chủ đa phương tiện (`Use for media servers`):** Toggle *(Mặc định: `Tắt`)*.
  - **Đặt lại định dạng (`Reset formatting`):** Khôi phục mẫu hiển thị mặc định.
- **Bộ lọc & Sắp xếp (`Filters & Sorting`):** *(Hiện khi bật Phân giải liên kết)*
  - **Số kết quả tối đa (`Max results`):** `Tất cả (0), 5, 10, 20, 50` *(Mặc định: `Tất cả`)*.
  - **Sắp xếp kết quả (`Sort results`):** `Thứ tự gốc (Original)`, `Chất lượng cao nhất trước`, `Lớn nhất trước`, `Nhỏ nhất trước`, `Âm thanh tốt nhất trước`, `Ngôn ngữ trước` *(Mặc định: `Thứ tự gốc`)*.
  - **Giới hạn theo độ phân giải (`Per resolution limit`)** & **Giới hạn theo chất lượng (`Per quality limit`):** `Tất cả (0), 5, 10, 20, 50` *(Mặc định: `0`)*.
  - **Khoảng dung lượng (`Size range`):** `Tất cả`, `Đến 5 GB`, `Đến 10 GB`, `5–20 GB`, `10–50 GB`, `20–100 GB` *(Mặc định: `Tất cả`)*.
  - **Quy tắc Ưu tiên / Bắt buộc / Loại trừ:** Cho phép chọn nhiều giá trị cho 7 nhóm (*Độ phân giải, Chất lượng, Thẻ hình ảnh HDR/DV, Thẻ âm thanh Atmos/DTS/TrueHD, Kênh âm thanh 7.1/5.1/2.0, Bộ mã hóa AV1/HEVC/AVC, Ngôn ngữ*) + nhập danh sách **Nhóm phát hành (`Release groups`)** bắt buộc hoặc loại trừ.

##### 2) Usenet (`Usenet`)
*Đường dẫn: `Cài đặt → Tích hợp → Usenet`* *(Lưu ý: NuvioTV-Fast dùng lõi NNTP tích hợp sẵn + trình chỉ mục Newznab/Prowlarr/NZBHydra, không dùng SABnzbd/NZBGet bên ngoài).*
- **Thẻ Nguồn Usenet tích hợp sẵn:**
  - **Tìm kiếm trên trình chỉ mục tích hợp sẵn (`Search built-in indexers`):** Toggle *(Mặc định: `Tắt`; bật lần đầu có hộp thoại chấp thuận)*.
  - **Thiết lập từ điện thoại (`Set up from phone`):** Quét QR để cấu hình máy chủ NNTP, trình chỉ mục và sắp xếp nhanh từ trình duyệt.
- **5 mục thu gọn bên dưới:**
  1. **Nhà cung cấp NNTP (`NNTP providers`):** Thêm tối đa `64` máy chủ NNTP (*Tên, Địa chỉ máy chủ, Cổng [mặc định `563` nếu TLS Bật / `119` nếu TLS Tắt], Sử dụng TLS [mặc định Bật], Tên người dùng, Mật khẩu, Số kết nối cho phép [`1–4096`, mặc định `20`], nút Kiểm tra nhà cung cấp*). Mỗi provider đã thêm có tùy chọn *Sửa, Mức ưu tiên `1–5`, Tinh chỉnh kết nối (`Tune connections`), Bật/Tắt, Di chuyển, Xóa*.
  2. **Trình chỉ mục Newznab (`Newznab indexers`):** Thêm tối đa `20` indexer (*Tên, URL, Đường dẫn API [mặc định `/api`], API Key, Giới hạn lấy [`Dùng cài đặt chung` / `Không giới hạn` / `100..1000`], Chế độ tìm kiếm [`Tự động` / `Truy vấn bắt buộc` / `Cả hai`]*, và mục *Nâng cao*: Từ chối ID xung đột [Bật], Ẩn kết quả tiêu đề không rõ ràng [Tắt], Danh mục Phim/TV, Timeout [`25s`], User-Agent). Kèm 2 toggle chung: **Tìm kiếm mức ưu tiên thấp hơn chỉ khi dự phòng** *(Tắt)* và **Ẩn bản phát hành trùng lặp** *(Tắt)*.
  3. **Kết quả tìm kiếm (`Search results`):** *Tên tiện ích Usenet*, *Định dạng nhãn kết quả* (mặc định `{indexer.name}`), **Bộ lọc (`Filters`)** (*Bắt buộc / Loại trừ / Bao gồm / Ưu tiên* cho 9 hạng mục + Giới hạn tối thiểu độ phân giải, tối đa dung lượng/tuổi ngày, Loại trừ CAM/TS/SCR [Bật], Loại trừ Full Disc [Tắt]), **Ưu tiên sắp xếp (`Sort priority` & `Sorting profile`)** (*Sắp xếp hiện tại, Balanced, Best Quality, Smaller Files, HD SDR, Preferred language*), *Chỉnh sửa sắp xếp từ điện thoại*, *Số kết quả tối đa* (mặc định `50`), *Giới hạn lấy mặc định* (mặc định `200`), *Hiển thị kết quả ngay khi từng indexer phản hồi* (Tắt), *Hiển thị bản phát hành có sẵn trước* (Tắt), *Sử dụng định dạng Debrid* (Tắt), *Hiển thị tên bản phát hành* (Bật khi không dùng định dạng Debrid).
  4. **Phát lại và lõi (`Playback and engine`):** *Cho phép máy chủ tự lưu trữ* (Tắt), *User-Agent tìm kiếm/NZB*, *Tự động dự phòng Usenet (`Auto-fallback`, mặc định Tắt)* & *Số lần thử tối đa (`5`)*, *Lấp đầy mảnh dữ liệu còn thiếu (`Fill Missing Articles`, Tắt)* & ngưỡng tối đa (`5` / liên tiếp `2`), *Lấy trước kết quả Usenet đầu tiên* (Tắt), *Lưu bộ nhớ đệm tệp NZB* (Bật), *Khởi động MKV nhanh* (Bật), *Lấy NZB nhanh* (Bật), *Khởi chạy sẵn lõi Usenet* (Tắt), *Hồ sơ hiệu năng (`Low memory` / `Balanced` [mặc định] / `High throughput`)*, *Phân đoạn đọc trước (`0 = Tự động`)*, *Số kết nối tối đa (`0 = Tự động`)*.
  5. **Chẩn đoán (`Diagnostics`):** Thẻ trạng thái khởi động, Cache NZB và thống kê tỷ lệ thành công theo 7 ngày / 30 ngày / Toàn thời gian, nút **Đặt lại thống kê (`Reset statistics`)**.

##### 3) TMDB (`TMDB Enrichment`)
*Đường dẫn: `Cài đặt → Tích hợp → TMDB`*
- **Bật bổ sung dữ liệu TMDB (`Enable TMDB Enrichment`):** Toggle *(Mặc định: `Tắt`)*. Các mục dưới khóa nếu tắt mục này:
  - **Bật trên Trang chủ Hiện đại (`Enable on Modern Home`):** Toggle *(Mặc định: `Tắt`)*.
  - **Bổ sung dữ liệu cho Tiếp tục Xem (`Enrich Continue Watching`):** Toggle *(Mặc định: `Bật`)*.
  - **Ngôn ngữ (`Language`):** Chọn 1 trong 78 ngôn ngữ *(Mặc định: `en` — English; có thể đổi sang Tiếng Việt nếu muốn ưu tiên mô tả tiếng Việt từ TMDB)*.
  - Các trường dữ liệu lấy từ TMDB *(Tất cả mặc định `Bật`, trừ `Poster từng mùa` mặc định `Tắt`)*: **Ảnh hiển thị (`Artwork`)**, **Thông tin cơ bản (`Basic Info`)**, **Chi tiết (`Details`)**, **Danh đề (`Credits`)**, **Hãng sản xuất (`Productions`)**, **Đơn vị phát sóng (`Networks`)**, **Tập phim (`Episodes`)**, **Poster từng mùa (`Season Posters` — Tắt)**, **Trailer (`Trailers`)**, **Nội dung tương tự (`More Like This`)**, **Bộ sưu tập (`Collections`)**.

##### 4) Điểm đánh giá MDBList (`MDBList Ratings`)
*Đường dẫn: `Cài đặt → Tích hợp → Điểm đánh giá MDBList`*
- **Bật điểm đánh giá MDBList (`Enable MDBList Ratings`):** Toggle *(Mặc định: `Tắt`)*.
- **Mã khóa API (`API Key`):** Nhập API Key MDBList *(nếu đã đăng nhập MDBList ở mục `Theo dõi` thì tự động dùng tài khoản đó)*.
- **Sử dụng điểm đánh giá trên Khu vực nổi bật (`Use Ratings on Hero`):** Toggle *(Mặc định: `Tắt`)*.
- **Thứ tự & Nguồn điểm (`Rating Providers`):** Bật/tắt & sắp xếp thứ tự (3 nguồn bật đầu tiên có điểm sẽ hiện trên Modern Hero). Mặc định bật tất cả theo thứ tự: `IMDb`, `Trakt`, `TMDB`, `Rotten Tomatoes`, `Audience Score`, `Letterboxd`, `Metacritic`, `MyAnimeList`.

##### 5) Anime-Skip (`Anime-Skip`)
*Đường dẫn: `Cài đặt → Tích hợp → Anime-Skip`*
- **Bật Anime Skip (`Enable Anime Skip`):** Toggle *(Mặc định: `Tắt`)*.
- **ID máy khách (`Client ID`):** Nhập Client ID từ `anime-skip.com/account/settings` để tự lấy mốc bỏ qua Intro/Outro cho Anime.

---

#### B. Tiện ích mở rộng (`Extensions` — Đặc thù bản Fork NuvioTV-Fast)
- **Đường dẫn:** `Cài đặt (Settings) → Tiện ích mở rộng (Extensions) → <Mục con>`
- **Điều kiện hiển thị:** Luôn hiển thị.

##### 1) Truyền hình trực tiếp (`Live TV`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Live TV` (hoặc bấm nút Cài đặt ngay trong màn hình hướng dẫn kênh `Live TV`)*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Cài đặt từ điện thoại (`Manage from Phone`)** | Mã QR cấu hình web | — | Quét QR trên điện thoại để dán link M3U, tài khoản Xtream hoặc Stalker nhanh hơn nhập trên TV. |
| **Hiện Truyền hình trên thanh bên (`Show Live TV in Sidebar`)** | Toggle | `Bật (true)` | Bật/tắt mục *Live TV* trên Sidebar *(chỉ hiện trên Sidebar khi đã thêm ít nhất 1 nguồn kênh)*. |
| **Danh mục Xem gần đây (`Recent Channels Category`)** | Toggle | `Bật (true)` | Hiện nhóm các kênh mới xem gần đây lên đầu danh sách kênh. |
| **Danh sách phát M3U (`Playlists (M3U)`)** | **Thêm Playlist M3U (`Add M3U Playlist`)** (Tên, URL M3U/M3U8, URL EPG tùy chọn) & **Nhập tệp M3U từ bộ nhớ (`Import M3U from Storage`)**; từng playlist có bật/tắt, Sửa, Xóa | Trống | Nạp danh sách kênh IPTV từ link mạng hoặc file `.m3u`/`.m3u8` trong USB/bộ nhớ TV. |
| **Tài khoản Xtream Codes (`Xtream Codes API`)** | Nhập Server URL, Username, Password → Kết nối / Ngắt | Chưa kết nối | Đăng nhập nguồn IPTV chuẩn Xtream Codes. |
| **Cổng Stalker Portal (MAG) (`Stalker Portal (MAG)`)** | Nhập Portal URL, địa chỉ MAC, Username/Password (tùy chọn) → Kết nối / Ngắt | Chưa kết nối | Kết nối cổng IPTV dạng Stalker / MAC Portal. |
| **Lịch phát sóng EPG / XMLTV (`TV Guide (EPG / XMLTV)`)** | **Link lịch phát sóng (`EPG / XMLTV Source URL`)** & **Tải lại lịch phát sóng ngay (`Sync TV Guide Now`)** | Chưa cấu hình | Gắn link lịch phát sóng `.xml`/`.xml.gz` riêng và đồng bộ thủ công ngay lập tức. |

##### 2) TorrServer (`TorrServer`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → TorrServer`*
| Tên mục (VI / EN) | Loại & Giá trị | Mặc định | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- |
| **Bật TorrServer (`Enable TorrServer`)** | Toggle | `Tắt (false)` | Bật nguồn phát qua máy chủ TorrServer (nhất là xem torrent qua máy chủ nội bộ/NAS/VPS). |
| **Địa chỉ máy chủ TorrServer (`TorrServer URL`)** | Ô nhập URL | `http://127.0.0.1:8090` | Địa chỉ máy chủ TorrServer đang chạy trên mạng LAN, máy TV hoặc VPS. |
| **Kiểm tra kết nối (`Test Connection`)** | Nút kiểm tra | — | Gọi `/echo` để kiểm tra máy chủ có kết nối được không và xem phiên bản TorrServer. |
| **Xác thực HTTP Basic (`HTTP Basic Auth (Optional)`)** | Nhập Username & Password | Trống | Nhập tài khoản bảo vệ nếu TorrServer có đặt mật khẩu. |
| **Tải trước bộ đệm (`Preload buffer`)** | Toggle | `Bật (true)` | Tự nạp trước bộ đệm torrent trên TorrServer khi chuẩn bị phát. |
| **Lưu torrent vào máy chủ (`Save torrent to server`)** | Toggle | `Tắt (false)` | Lưu lại torrent vào danh sách của TorrServer sau khi mở. |
| **Chuyển mã GStreamer (`GStreamer transcoding (GST)`)** | Toggle | `Tắt (false)` | Bật chuyển mã trên TorrServer (app tự kiểm tra xem server có hỗ trợ `-gst` hay không). |

##### 3) Thuyết minh phụ đề Google TTS (`Subtitle Narration (Google TTS)`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Thuyết minh phụ đề (Google TTS)`* *(Tất cả bị khóa nếu Trình phát mặc định = Bên ngoài).*
| Tên mục (VI / EN) | Loại & Phạm vi / Bước | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Đọc phụ đề thành tiếng (`Read Subtitles Aloud`)** | Toggle | `Tắt (false)` | Luôn hiện | Bật đọc thuyết minh phụ đề tiếng Việt/ngoại ngữ tự động bằng Google TTS. Các mục dưới ẩn nếu mục này Tắt. |
| **Giọng đọc (`Voice`)** | Chọn từ các giọng Google TTS trên máy | `Mặc định hệ thống` | Khi bật TTS | Chọn giọng nam/nữ (VD tiếng Việt `vi-VN-...`). |
| **Cho phép dùng giọng trực tuyến dự phòng (`Allow Network Voice Fallback`)** | Toggle | `Tắt (false)` | Khi bật TTS | Cho phép dùng giọng online của Google nếu chưa tải gói giọng offline. |
| **Âm lượng phim khi thuyết minh (`Movie Volume While Speaking`)** | Bấm xoay vòng: `0%, 10%, 20%, 25%, 30%, 40%, 50%, 70%, 85%, 100%` | `25%` | Khi bật TTS | Độ lớn tiếng gốc của phim (hoặc kênh thoại trung tâm nếu bật trộn AC-3 5.1) khi giọng đọc đang phát. |
| **Âm lượng kênh vòm 5.1 (`Surround Channels Volume (5.1)`)** | Thanh trượt `0% – 100%` (bước `5%`) | `65%` | ExoPlayer + bật *Trộn AC-3 5.1* | Độ lớn âm thanh nền/hiệu ứng xung quanh khi trộn thuyết minh vào 5.1. |
| **Độ trễ đệm vòm (`Surround Duck Lead Time`)** | Thanh trượt `0 – 2000 ms` (bước `50 ms`) | `700 ms` | ExoPlayer + bật *Trộn AC-3 5.1* | Giảm tiếng phim sớm hơn câu thoại vài trăm ms để nghe mượt. |
| **Âm lượng giọng đọc (`Voice Volume`)** | Xoay vòng: `20%, 40%, 60%, 75%, 85%, 100%` | `100%` | Khi bật TTS | Độ lớn của giọng thuyết minh. |
| **Tốc độ đọc cơ bản (`Base Speech Speed`)** | Xoay vòng: `0.80x – 2.00x` | `1.40x` | Khi bật TTS | Tốc độ đọc bình thường. |
| **Cao độ giọng (`Voice Pitch`)** | Xoay vòng: `0.60 – 1.50` | `1.00` | Khi bật TTS | Chỉnh giọng trầm hoặc thanh hơn. |
| **Tự động tăng tốc (`Auto-Adjust Speed`)** | Toggle | `Bật (true)` | Khi bật TTS | Tự tăng tốc đọc khi câu phụ đề dài để kịp thời lượng hiển thị. |
| **Tốc độ tối đa (`Max Auto Speed`)** | Xoay vòng: `1.40x – 3.00x` | `2.50x` | Khi bật *Tự động tăng tốc* | Giới hạn tốc độ tối đa khi tăng tốc tự động. |
| **Đợi đọc xong câu hiện tại (`Wait for Cue Completion`)** | Toggle | `Tắt (false)` | Khi bật TTS | Đợi đọc hết câu cũ mới chuyển sang câu phụ đề mới thay vì ngắt ngang. |
| **Phiên âm tên tiếng Anh (`Transliterate English Names`)** | Toggle | `Bật (true)` | Khi bật TTS | Hỗ trợ đọc tên riêng tiếng Anh tự nhiên hơn khi dùng giọng Việt. |
| **Ẩn phụ đề khi bật thuyết minh (`Hide Subtitles When Enabled`)** | Toggle | `Tắt (false)` | Khi bật TTS | Giấu chữ phụ đề trên màn hình để màn hình sạch sẽ khi nghe thuyết minh. |
| **Trộn thuyết minh vào AC-3 5.1 (`Mix Narration into 5.1 AC-3`)** | Toggle | `Tắt (false)` | Khi dùng ExoPlayer/Auto | Mã hóa trộn giọng đọc trực tiếp vào kênh trung tâm 5.1 AC-3 để phát ra dàn loa soundbar/AVR. |
| **Tự động hạ Stereo cho thuyết minh (`Auto Stereo Downmix`)** | Toggle | `Bật (true)` | Khi bật TTS | Tự hạ về 2.0 Stereo nếu đang không dùng chế độ trộn 5.1. |
| **Nghe thử giọng (`Preview Voice`)** | Nút bấm | — | Khi bật TTS | Đọc thử 1 câu mẫu ngay trên màn hình cài đặt. |
| **Cài đặt giọng đọc ngoại tuyến (`Install Offline Voice Data`)** | Nút bấm | — | Khi bật TTS | Mở màn hình tải dữ liệu giọng nói offline của hệ thống Android. |

##### 4) Âm thanh vòm & IEC 61937 (`Surround & IEC 61937`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Âm thanh vòm & IEC 61937`* *(Khả dụng khi dùng trình phát Bên trong & ExoPlayer/Auto).*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Chế độ âm thanh vòm (`Surround Format`)** | Chọn 1: **Tự động (khuyên dùng) (`Auto (recommended)`)**, **Thủ công (`Manual`)** | `Tự động` | Luôn hiện | Tự nhận diện định dạng loa hỗ trợ hoặc cho phép tự tích chọn từng codec. |
| **Âm thanh đi qua TV tới loa thanh (ARC) (`Sound goes through the TV to a soundbar (ARC)`)** | Toggle | `Tắt (false)` | Hiện khi chọn `Tự động` | Dành cho TV nối loa thanh qua HDMI ARC: giữ nguyên DD/DD+ và chuyển các định dạng loa không nhận sang DD 5.1 hoặc Stereo. |
| **Các công tắc định dạng (khi chọn `Thủ công`):**<br>- Đầu thu hỗ trợ **Dolby Digital (AC-3)**<br>- Đầu thu hỗ trợ **Dolby Digital Plus (E-AC-3)**<br>- Đầu thu hỗ trợ **Dolby TrueHD**<br>- Đầu thu hỗ trợ **DTS**<br>- Đầu thu hỗ trợ **DTS-HD**<br>- **Chuyển mã định dạng bị chặn sang AC-3 (`Transcode denied formats to AC-3`)** | 6 Toggle *(Khóa khi `Decoder Priority = 0`)* | 5 codec: `Bật`; Chuyển mã: `Tắt` | Hiện khi chọn `Thủ công` | Tắt bớt codec mà ampli/loa không giải mã được. Bật *Chuyển mã định dạng bị chặn sang AC-3* nếu đầu thu chỉ nhận PCM 2 kênh. |
| **Kênh đích khi giải mã (`Decode Channel Target`)** | Chọn 1: **Tự động (`Auto`)**, **`2.0 Stereo`**, **`5.1`**, **`7.1`** | `Tự động` | Khóa nếu `Decoder Priority = 0` | Ép số kênh đầu ra khi app tự giải mã âm thanh. |
| **Dùng Passthrough hệ thống (`System Passthrough`)** | Toggle | `Tắt (false)` | Luôn hiện | Gửi TrueHD/DTS-HD qua luồng Android hệ thống thay vì Nuvio Arc (IEC). Bật nếu nghe bị rè/mất tiếng ở lossless. |
| **Xóa kết quả kiểm tra IEC 61937 (`Clear IEC Probe Decision`)** | Nút bấm | — | Khả dụng khi tắt *Passthrough hệ thống* | Thử kiểm tra lại ngõ ra IEC 61937 sau khi đổi cổng HDMI hoặc đầu thu mới. |
| **Quên các định dạng âm thanh bị từ chối (`Forget learned audio rejections`)** | Nút bấm | — | Bật được khi có định dạng bị nhớ lỗi | Cho phép app thử passthrough lại những codec từng bị TV/AVR từ chối. |
| **Quên lỗi đứng khung hình Tunneling (`Forget tunnel stalls`)** | Nút bấm | — | Bật được khi có lỗi bị nhớ | Cho phép video tiếp theo thử bật lại Tunneled Playback. |

##### 5) Tìm kiếm (`Search` — Nguồn tìm kiếm)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Tìm kiếm`*
- **Tìm trên tất cả tiện ích (`Search all addons`):** Toggle tổng bật/tắt nhanh tất cả danh mục tìm kiếm.
- **Danh sách từng Addon:** Từng addon có danh mục tìm kiếm được phép bật/tắt riêng (nếu addon có nhiều danh mục tìm kiếm sẽ mở rộng được để bật/tắt từng danh mục). *Không ảnh hưởng tới Trang chủ, Khám phá, Chi tiết hay Luồng phát.*

##### 6) DNS tùy chỉnh (DoH) (`Custom DNS (DoH)`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → DNS tùy chỉnh (DoH)`*
- **Nhà cung cấp DNS (`DNS`):** Chọn 1 trong 6: **Hệ thống (`System` — mặc định)**, **Cloudflare**, **Google**, **Quad9**, **AdGuard** *(có cảnh báo AdGuard có thể chặn nhầm 1 số tracker/addon)*, **Tùy chỉnh (`Custom`)** (nhập URL `https://...` DNS-over-HTTPS).
- **Kiểm tra DNS (`Test DNS`):** *(Hiện khi chọn khác Hệ thống)* Đo thời gian phản hồi thực tế tới `api.themoviedb.org` và `v3-cinemeta.strem.io`.

##### 7) Chế độ chờ phát Trailer (`Ambient Trailer Mode`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Chế độ chờ phát Trailer`* *(Hiện khi `inAppTrailerPlaybackEnabled == true`)*.
- **Kiểu hiển thị (`Display Mode`):** Chọn 1 trong 2: **Phông nền (`Backdrops`)** hoặc **Trailer (`Trailers` — mặc định của fork)** *(tự phát trailer toàn màn hình khi TV ở chế độ chờ, không có trailer thì chuyển sang ảnh nền)*.
- **Âm thanh trailer (`Trailer Audio`):** Toggle *(Mặc định của fork: `Bật (true)`)* — Hiện khi chọn *Trailer*. Bật/tắt tiếng khi phát trailer ở chế độ chờ.

##### 8) Giao diện nhanh & Tùy biến (`Fast UI & Tweaks`)
*Đường dẫn: `Cài đặt → Tiện ích mở rộng → Giao diện nhanh & Tùy biến`*
| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Tắt toàn bộ hiệu ứng chuyển động (`Disable animations`)** | Toggle *(ngược với `animationsEnabled`)* | `Tắt (false)` *(tức hiệu ứng đang bật)* | Luôn hiện | Tắt hết animation chuyển trang và phóng to khi focus để TV Box cấu hình yếu chạy nhanh tối đa. |
| **Kiểu viền (`Border style` / `Poster Border`)** | Chọn 1 trong 8: **Theo chủ đề (Mặc định) (`Theme accent`)**, **Theo màu poster (`Poster Color`)**, **Cầu vồng (`Rainbow`)**, **Trắng trơn (`Solid White`)**, **Đỏ trơn (`Solid Red`)**, **Xanh lam trơn (`Solid Blue`)**, **Vàng kim trơn (`Solid Gold`)**, **Không có viền (`None`)** | `Theo chủ đề` | Luôn hiện | Đổi màu/kiểu khung viền sáng khi chọn poster. |
| **Chỉ hiển thị 1 hàng poster (`Single Poster Row`)** | Toggle | `Tắt (false)` | Luôn hiện | Hạ hàng poster xuống sát đáy màn hình để chỉ thấy 1 hàng và mở rộng vùng ảnh nền phía trên (Modern Home). |
| **Tab khởi động mặc định (`Default Startup Tab`)** | Chọn 1 trong 5: **Trang chủ (`Home`)**, **Live TV**, **Khám phá (`Discover`)**, **Tìm kiếm (`Search`)**, **Thư viện (`Library`)** | `Trang chủ (Home)` | Luôn hiện | Chọn màn hình mở thẳng khi vừa khởi động app *(nếu chọn `Live TV` / `Discover` thì mục đó phải đang được bật hiển thị)*. |
| **Thanh tìm kiếm nguồn (`Search bar`)** | Toggle | `Tắt (false)` | Luôn hiện | Hiện ô lọc/tìm kiếm bằng từ khóa ngay phía trên danh sách nguồn phát (lọc theo 4K, Vietsub, codec, nhóm...). |
| **Bộ đệm GPU Offscreen (`Offscreen GPU Compositing`)** | Toggle | `Tắt (false — khuyên dùng)` | Luôn hiện | Bật bộ đệm texture GPU ngoài màn hình cho lớp phủ. Nên để **Tắt** để đạt 60 FPS mượt nhất trên TV. |
| **Làm mờ Thanh bên Hiện đại (`Modern Sidebar Blur`)** | Toggle | `Tắt (false)` | Chỉ hiện ở đây trên **Android < 12** *(Android 12+ nằm ở `Bố cục → Thanh bên`)* | Bật làm mờ nền khi mở Thanh bên hiện đại trên Android TV bản cũ. |

---

#### C. Theo dõi (`Tracking`)
- **Đường dẫn:** `Cài đặt (Settings) → Theo dõi (Tracking)`
- **Điều kiện hiển thị:** Luôn hiển thị.

| Nhóm | Tên mục (VI / EN) | Loại & Tùy chọn | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Tài khoản (`Accounts`)** | **Trakt**, **Simkl**, **MDBList** | Bấm mở hộp thoại QR/Mã kích hoạt, nút **Đồng bộ ngay (`Sync`)**, **Ngắt kết nối (`Disconnect`)** | Luôn hiện | Kết nối tài khoản theo dõi lịch sử xem & danh sách cá nhân. |
| **Nguồn dữ liệu (`Sources`)** | **Nguồn thư viện (`Library Source`)** | Chọn 1: `Nuvio (Local)`, `Trakt`, `Simkl`, `MDBList` *(tùy dịch vụ đã kết nối)* | Luôn hiện | Chọn nơi lưu trữ Thư viện/Watchlist chính của hồ sơ. |
| **Nguồn dữ liệu** | **Nguồn tiến độ xem (`Watch Progress Source`)** | Chọn 1: `Nuvio Sync`, `Trakt`, `Simkl`, `MDBList` | Luôn hiện | Chọn nguồn đồng bộ tiến độ xem dở (*Continue Watching*) và đánh dấu đã xem. |
| **Nguồn dữ liệu** | **Nguồn Nội dung tương tự (`More Like This Source`)** | Chọn 1: `Trakt`, `TMDB`, `Simkl` | Hiện khi kết nối *Trakt* hoặc *Simkl* | Chọn nguồn lấy danh sách phim tương tự ở trang Chi tiết. |
| **Nguồn dữ liệu** | **Nguồn điểm đánh giá (`Ratings Source`)** | Chọn 1: `Tắt (Off)`, `Trakt`, `Simkl`, `MDBList` | Hiện khi có ít nhất 1 nguồn khả dụng | Nguồn điểm đánh giá hiển thị khi xem chi tiết. |
| **Tính năng Trakt** | **Cửa sổ Tiếp tục xem (`Continue Watching Window`)** | Chọn: `14, 30, 60, 90, 180, 365 ngày` hoặc `Tất cả lịch sử (All history)` | Hiện khi đã kết nối **Trakt** *(chỉ bấm được khi Nguồn tiến độ = Trakt)* | Giới hạn số ngày lịch sử gần nhất để lấy vào hàng Tiếp tục xem. |
| **Tính năng Trakt** | **Bình luận (`Comments`)** | Toggle | Hiện khi đã kết nối **Trakt** | Hiện bình luận cộng đồng Trakt trên trang Chi tiết phim. |
| **Tính năng Simkl** | **Ưu tiên ID Anime (`Anime ID Preference`)** | Chọn 1: `IMDb`, `MAL`, `Kitsu`, `TVDB` | Hiện khi đã kết nối **Simkl** | ID ưu tiên khi khớp anime với Simkl. |
| **Tính năng Simkl** | **Ngưỡng hoàn thành (`Completion Threshold`)** | Thanh trượt `%` | Hiện khi đã kết nối **Simkl** | Phần trăm đã xem để tự đánh dấu tập/phim là đã xem xong trên Simkl. |
| **Tính năng Simkl** | **Chế độ xem lại (`Rewatch Mode`)** | Chọn 1: `Tắt (Off)`, `Bán tự động (Semi-automatic)`, `Tự động (Automatic)` | Hiện khi đã kết nối **Simkl** | Cách ghi nhận lượt xem lại một phim đã từng hoàn thành. |
| **Tính năng MDBList** | **Danh sách Thư viện (`Library Lists`)** | Chọn bật/tắt các danh sách MDBList hiện trong Thư viện | Hiện khi đã kết nối **MDBList** | Chọn danh sách cá nhân từ MDBList đưa vào mục Thư viện. |

---

### 4.5 Nhóm `SYSTEM` (Hệ thống, Giới thiệu & Gỡ lỗi)

#### A. Nâng cao (`Advanced`)
- **Đường dẫn:** `Cài đặt (Settings) → Nâng cao (Advanced)`
- **Khi đang ở chế độ Cơ bản (`Essential`):** Chỉ hiển thị duy nhất 1 mục:
  - **Chuyển sang Nâng cao (`Switch to Advanced`):** Giá trị hiện tại `Cơ bản (Essential)` → Bấm mở hộp thoại xác nhận **Chuyển sang Nâng cao? (`Switch to Advanced?`)** để mở khóa toàn bộ cài đặt đầy đủ.
- **Khi đang ở chế độ Nâng cao (`Advanced`):** Hiển thị đầy đủ 7 nhóm sau:

| Nhóm con | Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Chế độ trải nghiệm (`Experience mode`)** | **Chuyển sang Cơ bản (`Switch to Essential`)** | Nút mở xác nhận | `Nâng cao` | Advanced mode | Thu gọn giao diện Cài đặt về chế độ Cơ bản **mà không xóa** các giá trị đã lưu ở Nâng cao. |
| **Hiệu năng & điều hướng (`Performance & navigation`)** | **Điều hướng ngang nhanh (`Fast Horizontal Navigation`)** | Toggle | `Tắt (false)` | Advanced mode | Tăng tốc độ di chuyển ngang khi giữ phím Trái/Phải trong các hàng poster. |
| **Hiệu năng & điều hướng** | **Cuộn theo tiêu điểm Nuvio (`Nuvio Focus Scrolling`)** | Toggle | `Bật (true)` | Advanced mode | Dùng hiệu ứng cuộn & căn vị trí tiêu điểm tùy chỉnh của Nuvio (nếu TV Box yếu thấy khựng khi cuộn, có thể tắt). |
| **Hiệu năng & điều hướng** | **Giải mã hình ảnh RGB565 (`RGB565 image decoding`)** | Toggle *(Đổi sẽ tự khởi động lại app)* | `Bật (true)` | Advanced mode | Dùng màu 16-bit cho ảnh poster/nền để giảm mạnh RAM tiêu thụ. |
| **Hiệu năng & điều hướng** | **Giải mã hình ảnh bằng phần cứng (`Hardware image decoding`)** | Toggle | `Bật` trên Android ≤ 11; `Tắt` trên Android 12+ | Advanced mode | Giữ ảnh giải mã trong bộ nhớ GPU để tiết kiệm RAM (tắt nếu GPU box yếu bị giật khi tải ảnh). |
| **Khởi động & thoát (`Startup & exit`)** | **Màn hình chờ khởi động (`Startup Splash`)** | Toggle | `Bật (true)` | Advanced mode | Hiện logo & vòng xoay tải dữ liệu sau khi chọn hồ sơ. |
| **Khởi động & thoát** | **Nhớ hồ sơ gần nhất (`Remember Last Profile`)** | Toggle | `Tắt (false)` | Advanced mode | Bỏ qua màn hình "Ai đang xem?" khi mở app, vào thẳng hồ sơ dùng gần nhất (trừ khi hồ sơ có PIN). |
| **Khởi động & thoát** | **Thoát hoàn toàn khi đóng (`Full exit on close`)** | Toggle | `Tắt (false)` | Advanced mode | Bấm Back 2 lần khi thoát app sẽ tắt hẳn tiến trình và giải phóng RAM (rất tốt cho TV Box ít RAM). |
| **Chẩn đoán (`Diagnostics`)** | **Báo cáo sự cố Sentry (`Sentry crash reports`)** | Toggle *(Mở hộp thoại giải thích)* | `Bật (true)` | Advanced mode | Gửi báo cáo crash/treo app (ANR) ẩn danh để dev sửa lỗi (không gửi mật khẩu, token hay URL nguồn phim đầy đủ). |
| **Chẩn đoán** | **Báo cáo vấn đề phát lại (`Playback issue reports`)** | Toggle | `Tắt (false)` | Advanced mode | Hiện nút **Báo lỗi (`Report`)** ngay trên trình phát, màn hình tải lâu và màn hình lỗi để gửi log lấy **Report ID** gửi CSKH. |
| **Chẩn đoán** | **Lớp phủ thống kê phát lại (`Playback stats overlay`)** | Toggle | `Tắt (false)` | Advanced mode | Hiện nút bật bảng **HUD** (CPU, RAM, bộ đệm, bitrate, nhiệt độ) trong mục *Thông tin luồng* của trình phát. |
| **Kiểm tra mạng (`Network tests`)** | **Chạy Kiểm tra Tốc độ (`Run Speed Test`)** | Hành động | — | Advanced mode | Đo ping tới Cloudflare và tốc độ tải xuống 10 giây qua `fast.com`. |
| **Kiểm tra mạng** | **Chạy kiểm tra tốc độ luồng đã phát gần nhất (`Run Last Played Stream Speed Test`)** | Hành động | — | Cần đã phát 1 luồng từ server ngoài (không phải localhost/P2P) | Đo trực tiếp tốc độ tải từ máy chủ phim vừa xem ở `1`, `4`, `8`, `16` kết nối song song kèm bitrate trung bình của phim. |
| **Bộ nhớ đệm (`Cache`)** | **Xóa bộ nhớ đệm Tiếp tục xem (`Clear Continue Watching Cache`)** | Hành động | — | Advanced mode | Xóa cache ảnh thu nhỏ/tiêu đề của hàng Tiếp tục xem và làm mới Lịch phát sóng. |
| **DV Diagnostics** | **Conversion mode** | Chọn: `None (-1)`, `Mode 0 — Copy`, `Mode 1 — MEL`, `Mode 2 — 8.1`, `Mode 3 — Profile 5 to 8.1`, `Mode 4 — 8.4` | `None (-1)` | Hiện khi lõi là ExoPlayer/Auto; chỉ bấm được khi *DV7 Handling = Convert to DV 8.1* | Ép chế độ chuyển đổi libdovi (mặc định giữ `None`, chỉ đổi khi kỹ thuật hướng dẫn). |
| **DV Diagnostics** | **Chẩn đoán phát lại gần nhất (`Last Playback Diagnostics`)** | 3 thẻ thông tin chỉ đọc | — | Khi dùng ExoPlayer/Auto | Hiển thị thiết bị, màn hình, bộ giải mã DV/HDR, cài đặt buffer/cache đã dùng và kết quả phát của video gần nhất. |

#### B. Giới thiệu (`About`)
- **Đường dẫn:** `Cài đặt (Settings) → Giới thiệu (About)`
- **Hiển thị sẵn:** Logo, dòng giới thiệu, **Phiên bản (`Version`)**.

| Tên mục (VI / EN) | Loại & Tùy chọn | Mặc định | Điều kiện hiển thị | Tác dụng & Tư vấn CSKH |
| :--- | :--- | :--- | :--- | :--- |
| **Kênh cập nhật (`Update channel`)** | Chọn 1: **Ổn định (`Stable`)**, **Thử nghiệm (`Beta`)** | Tự theo bản đang cài | Chỉ bản **`full`** | Chọn nhận bản ổn định hay bản Beta thử nghiệm sớm. |
| **Bảng thông báo cập nhật tự động (`Automatic update banner`)** | Toggle | `Bật (true)` | Chỉ bản **`full`** | Tự hiện popup báo có bản cập nhật khi mở app. |
| **Tối ưu hóa bản cập nhật khi cài đặt (`Optimize updates during install`)** | Toggle | `Tắt (false)` | Bản `full` + thiết bị hỗ trợ `DexMetadata` | Biên dịch tối ưu lúc cài để mở app sau update nhanh hơn (app đóng ~1 phút lúc cài). |
| **Tự động cài đặt bản cập nhật (`Install updates automatically`)** | Toggle | `Tắt (false)` | Bản `full` + **Android 12+** | Tự tải ngầm và cài bản mới khi thiết bị rảnh. |
| **Thông báo sau khi tự động cập nhật (`Notify after automatic updates`)** | Toggle | `Bật (true)` | Bản `full` + Android 12+ + bật *Tự động cài đặt* | Báo cho người dùng biết sau khi app vừa tự cập nhật xong. |
| **Kiểm tra cập nhật (`Check for updates`)** | Hành động | — | Chỉ bản **`full`** | Kiểm tra thủ công xem có bản cập nhật mới chưa. |
| **Ép tải lại bản cập nhật (`Force re-download update`)** | Hành động | — | Chỉ bản **`full`** | Tải lại và cài đè bản APK mới nhất ngay cả khi cùng số phiên bản (dùng khi file tải bị lỗi hoặc hotfix). |
| **Chính sách quyền riêng tư (`Privacy Policy`)** | Mở trình duyệt | — | Luôn hiện | Mở trang chính sách quyền riêng tư (`nuvio.tv/privacy-policy`). |
| **Tài trợ Nuvio (`Support Nuvio`)** | Mở màn hình phụ *(3 tab: Người tài trợ / Nhà tài trợ / Người đóng góp)* | Tab `Contributors` | Chỉ bản **`full`** | Xem trạng thái thành viên Patreon Supporter, quét QR ủng hộ, xem danh sách cộng tác viên. |
| **Giấy phép & Ghi công (`Licenses & Attribution`)** | Mở màn hình phụ | — | Luôn hiện | Xem thông tin bản quyền mã nguồn mở (Media3 ExoPlayer, libmpv, Silero VAD / sherpa-onnx, Haze...) và nguồn dữ liệu. |

#### C. Gỡ lỗi (`Debug`)
- **Đường dẫn:** `Cài đặt (Settings) → Gỡ lỗi (Debug)`
- **Điều kiện hiển thị:** **Chỉ bản `debug` / `benchmark` + chế độ `Advanced`** (hoàn toàn không có trên bản `release`).
- **Nội dung:** Test popup lỗi `HTTP 503` (*Playback Error Screen*), xem trước loading indicator, bật/tắt cờ test (*Account Tab, Sync Code Features, Simulate Supporter Tier `None/Supporter/Supporter+`, Compose Highlighter, Enable BUFFER Logs*), *Generate Library Items* (tạo dữ liệu test), *Manual Sign In* (đăng nhập email/mật khẩu Supabase).

---

## 5. Cài đặt nhanh ngay trong Trình phát (Player Quick Settings & Phím tắt)

### 5.1 Phím tắt Remote khi đang xem video
- **Khi thanh điều khiển đang ẩn:**
  - **OK / Enter:** Phát / Tạm dừng.
  - **Lên / Xuống:** Hiện thanh điều khiển & thanh tiến trình.
  - **Trái / Phải:** Tua xem trước nhanh (thả phím để nhảy tới vị trí đó).
- **Phím chuyên dụng trên Remote Media:**
  - **INFO (`KEYCODE_INFO`):** Bật/tắt bảng *Thông tin luồng*.
  - **CAPTIONS / SUBTITLE (`KEYCODE_CAPTIONS`):** Mở bảng *Phụ đề*.
  - **AUDIO (`KEYCODE_MEDIA_AUDIO_TRACK`):** Mở bảng *Âm thanh*.
  - **CH+ / CH- / NEXT / PREV:** Chuyển Chương (Chapter) nếu video có chapter.
- **Nút Quay lại (`Back`):** Đóng lần lượt lớp phủ/bảng đang mở từ trên xuống dưới; khi mọi bảng đã đóng mới thoát trình phát.

### 5.2 Các nút cài đặt trên Thanh điều khiển Trình phát
*(Từ trái sang phải; một số nút chỉ hiện khi có dữ liệu tương ứng)*

| Nút (VI / EN) | Thao tác | Các cài đặt nhanh bên trong |
| :--- | :--- | :--- |
| **Phát / Tạm dừng (`Play` / `Pause`)** | Nhấn OK | Phát hoặc tạm dừng video. |
| **Tập tiếp (`Next`)** | Nhấn OK *(khi có tập kế tiếp đã chiếu)* | Chuyển thẳng sang tập tiếp theo. |
| **Phụ đề (`Subtitles`)** | **Nhấn giữ:** Bật/Tắt nhanh phụ đề.<br>**Nhấn OK:** Mở bảng 3 cột *Phụ đề*. | - **Cột 1 — Ngôn ngữ:** Chọn **Không có (`None`)** để tắt hoặc lọc theo ngôn ngữ.<br>- **Cột 2 — Phụ đề:** Chọn phụ đề nhúng hoặc từ Addon. **Nhấn giữ vào phụ đề addon đang chọn** *(khi bật Tự động đồng bộ)* để mở bảng **Đồng bộ phụ đề (`Subtitle sync`)**: *Đồng bộ theo âm thanh*, *Đồng bộ theo phụ đề nhúng*, *Bật/Tắt tự động đồng bộ* và xem độ lệch.<br>- **Cột 3 — Kiểu phụ đề (`Subtitle Style`):** Chỉnh **Độ trễ (`Delay`: `-180s` đến `+180s`, bước `100ms`)**, **Đồng bộ dòng (`Sync Line`)** *(bấm đồng bộ trực tiếp theo câu thoại đang nghe)*, **Khôi phục mốc thời gian gốc**, *Tùy chỉnh kiểu ASS/SSA (MPV)*, *Cỡ chữ*, *Phông chữ*, *In đậm*, *Màu chữ*, *Độ mờ*, *Độ sáng (HDR)*, *Màu/Độ mờ/Bo góc nền*, *Viền chữ*, *Đổ bóng*, *Khoảng cách lề dưới*, *Đặt lại mặc định*. |
| **Âm thanh (`Audio`)** | Nhấn OK *(khi có track âm thanh)* | - Chọn rãnh âm thanh (ngôn ngữ, codec, số kênh).<br>- **Độ trễ âm thanh (`Audio Delay`):** `-60.00s` đến `+60.00s`, bước `25 ms` (giữ phím để tăng tốc).<br>- **Khuếch đại PCM (`Amplification (PCM)`):** `0` đến `+10 dB` (tăng âm lượng phần mềm cho âm thanh PCM).<br>- **Hạ kênh: Mức trộn kênh trung tâm (`Center Mix Level`):** `-10` đến `+30 dB` *(khi đang bật Downmix FFmpeg — tăng rõ lời thoại)*.<br>- **Chế độ ban đêm (`Night mode`):** Xoay vòng `Tắt / Nhẹ / Vừa / Mạnh` *(ExoPlayer)*.<br>- **Lưu giữa các phiên (`Persist between sessions`):** Bật/Tắt lưu lại mức khuếch đại/kênh trung tâm cho lần xem sau. |
| **Thuyết minh phụ đề (`Subtitle Narration`)** | Nhấn OK | Bật/tắt nhanh Google TTS ngay trong khi xem + chỉnh nhanh Giọng đọc, Âm lượng phim/kênh vòm 5.1, Âm lượng giọng đọc, Tốc độ, Cao độ, Tự động tăng tốc, Đợi đọc xong câu, Ẩn phụ đề, Trộn AC-3 5.1, Nghe thử, Cài giọng đọc. |
| **Chương (`Chapters`)** | Nhấn OK *(khi video có chapter & không phải Live)* | Danh sách các chương để nhảy nhanh tới đoạn mong muốn. |
| **Nguồn (`Sources`)** | Nhấn OK | Bảng bên chọn lại nguồn/link phát khác mà không cần thoát trình phát (có lọc theo addon và ô tìm kiếm nếu đã bật). |
| **Player (`Player`)** | Nhấn OK | Đổi nhanh lõi phát giữa **ExoPlayer** và **Libmpv** cho video đang xem. |
| **Nội dung đĩa (`Disc titles`)** | Nhấn OK *(khi đĩa Blu-ray/ISO có > 1 title trên ExoPlayer)* | Chọn luồng phim chính hoặc phần mở rộng (extras) trong cấu trúc đĩa. |
| **Tập phim (`Episodes`)** | Nhấn OK *(khi đang xem phim bộ)* | Duyệt mùa/tập ngay trong trình phát để chuyển tập nhanh. |
| **Thông tin (`Info`)** | Nhấn OK *(hoặc phím INFO)* | Xem thông số video/audio/nguồn phát; nếu đã bật *Lớp phủ thống kê phát lại* trong `Nâng cao`, có nút bật/tắt bảng **HUD** thời gian thực. |
| **Thống kê (`Stats`)** | Nhấn OK | Bật/tắt lớp phủ thông số trực tiếp (*Playback, Source, Video, Audio, Network, System* — đầy đủ nhất trên ExoPlayer). |
| **Xem chung (`Watch party`)** | Nhấn OK *(khi server hỗ trợ)* | Tạo phòng mới để làm chủ phòng, mời bạn bè qua mã 6 ký tự, bật *Chỉ tôi điều khiển* / *Chia sẻ luồng*, hoặc đồng bộ đuổi kịp phòng (*Catch up*). |
| **Tốc độ (`Speed`)** | Nhấn OK | Chọn tốc độ phát: `0.25x, 0.5x, 0.75x, Bình thường (1x), 1.25x, 1.5x, 1.75x, 2x`. |
| **Tỷ lệ (`Aspect`)** | Nhấn OK | Xoay vòng tỷ lệ khung hình: **Vừa vặn (Gốc) (`Fit`)** → **Kéo giãn (`Stretch`)** → **Cắt xén (`Crop`)** → **Vừa chiều rộng (`Fit Width`)** → **Vừa chiều cao (`Fit Height`)** *(trên Libmpv có thêm Thu phóng nhẹ / Thu phóng điện ảnh; khóa đổi khi dùng Tunneled Playback)*. |
| **App ngoài (`External`)** | Nhấn OK | Chuyển luồng hiện tại sang trình phát bên ngoài trên máy. |
| **Báo lỗi (`Report`)** | Nhấn OK *(khi bật `Báo cáo vấn đề phát lại`)* | Gửi log chẩn đoán lỗi và hiển thị **Report ID** để gửi cho bộ phận hỗ trợ. |

---

## 6. Bảng tra cứu Tình huống CSKH thường gặp → Đường dẫn xử lý

| Vấn đề của người dùng | Hướng dẫn đường dẫn cho Bot |
| :--- | :--- |
| **"Cài đặt của tôi ít quá, không thấy mục Bộ sưu tập / Plugins / Bố cục chi tiết?"** | Đang ở chế độ *Cơ bản (Essential)*. Vào **`Cài đặt → Nâng cao → Chuyển sang Nâng cao (Switch to Advanced)`**. |
| **"Làm sao cài đặt tiện ích (Addon) mới / quét QR cài từ điện thoại?"** | Vào **`Cài đặt → Nội dung & Khám phá → Tiện ích`**, nhập URL rồi bấm **Cài đặt**, hoặc chọn **Quản lý từ điện thoại** để quét mã QR. *(Nếu bị khóa chỉ đọc, hãy chuyển về **Hồ sơ chính**).* |
| **"Phim 4K bị giật / load chậm dù mạng nhà rất nhanh?"** | 1) Kiểm tra tốc độ server phim vừa xem tại **`Cài đặt → Nâng cao → Kiểm tra mạng → Chạy kiểm tra tốc độ luồng đã phát gần nhất`**.<br>2) Nếu chạy 4–16 kết nối nhanh hơn hẳn 1 kết nối, vào **`Cài đặt → Cài đặt Player → Bộ đệm & Mạng → Cài đặt mạng tùy chỉnh → Bật Kết nối đồng thời (Parallel Connections)`** (thử `4` kết nối) hoặc bật **Chế độ Hiệu năng Nuvio**. |
| **"Xem phim bị mất tiếng / chỉ có tiếng nhạc không nghe rõ lời thoại?"** | 1) Vào **`Cài đặt → Cài đặt Player → Âm thanh → Thứ tự ưu tiên bộ giải mã`**, đổi sang **`Ưu tiên bộ giải mã ứng dụng (FFmpeg)`**.<br>2) Nếu dùng loa TV, bật **Hạ kênh âm thanh (`Enable downmix`)** chọn `2.0`, hoặc ngay trong trình phát bấm **`Âm thanh`** tăng **Khuếch đại (PCM)** / **Mức trộn kênh trung tâm** hoặc bật **Chế độ ban đêm**. |
| **"Cắm loa Soundbar/Ampli qua dây quang Optical hoặc HDMI ARC không ra tiếng 5.1 / bị rè?"** | Vào **`Cài đặt → Tiện ích mở rộng → Âm thanh vòm & IEC 61937`**:<br>- Dùng dây quang Optical: Bật **Buộc chuyển mã AC-3 (Cổng quang/SPDIF)** trong *Cài đặt Player → Âm thanh*.<br>- Loa thanh qua HDMI ARC: Bật **Âm thanh đi qua TV tới loa thanh (ARC)**.<br>- Mất tiếng/rè ở TrueHD/DTS-HD: Thử bật **Dùng Passthrough hệ thống (`System Passthrough`)** hoặc chuyển sang chế độ **Thủ công** để tắt codec loa không hỗ trợ. |
| **"Phim Dolby Vision bị màn hình đen hoặc ám màu tím/xanh lá?"** | 1) Vào **`Cài đặt → Cài đặt Player → Video → Xử lý DV Profile 7`**, thử đổi từ `Tự động` sang **`Chuyển sang DV 8.1`** hoặc **`Lớp nền HDR10`** / **`Bỏ lớp DV`**.<br>2) Hoặc đổi ngay trong trình phát bằng nút **`Player`** sang **Libmpv**. |
| **"Phụ đề bị lệch thời gian nhanh/chậm hơn tiếng?"** | 1) Kiểm tra đã bật **`Cài đặt → Cài đặt Player → Phụ đề → Tự động đồng bộ phụ đề`** chưa.<br>2) Khi đang xem, bấm nút **`Phụ đề` → `Kiểu phụ đề` → `Độ trễ`** để chỉnh tay, hoặc bấm **`Đồng bộ dòng`** để khớp theo câu thoại đang nghe; hoặc **nhấn giữ** vào phụ đề addon đang chọn để chọn **Đồng bộ theo âm thanh / phụ đề nhúng**. |
| **"Phụ đề tiếng Việt bị lỗi font / chữ bé / chói mắt khi xem HDR?"** | Vào **`Cài đặt → Cài đặt Player → Phụ đề → Giao diện phụ đề`** (hoặc bấm **`Phụ đề → Kiểu phụ đề`** khi đang xem): đổi **Phông chữ** sang **`PhimMoi`** hoặc nhập file `.ttf` từ điện thoại, tăng **Cỡ chữ**. Nếu bị chói khi xem HDR, bật **Kiểu riêng cho HDR / Dolby Vision**. |
| **"Bật đọc thuyết minh phụ đề tiếng Việt tự động ở đâu?"** | Vào **`Cài đặt → Tiện ích mở rộng → Thuyết minh phụ đề (Google TTS) → Bật Đọc phụ đề thành tiếng`** (hoặc bấm trực tiếp biểu tượng **`Thuyết minh phụ đề`** trên thanh điều khiển trình phát). |
| **"Xem Truyền hình trực tiếp (Live TV / IPTV) & cài list kênh M3U ở đâu?"** | Vào **`Cài đặt → Tiện ích mở rộng → Live TV`**, chọn **Cài đặt từ điện thoại (QR)** hoặc **Thêm Playlist M3U / Nhập tệp M3U / Xtream Codes / Stalker**. Đảm bảo bật **Hiện Truyền hình trên thanh bên**. |
| **"Cấu hình TorrServer / đổi DNS vượt chặn (DoH) ở đâu?"** | - TorrServer: **`Cài đặt → Tiện ích mở rộng → TorrServer`**.<br>- DNS DoH (Cloudflare/Google/Quad9/AdGuard/Custom): **`Cài đặt → Tiện ích mở rộng → DNS tùy chỉnh (DoH)`**. |
| **"TV Box cấu hình yếu bị giật/lag giao diện hoặc tràn RAM?"** | 1) Vào **`Cài đặt → Tiện ích mở rộng → Giao diện nhanh & Tùy biến`**: bật **Tắt toàn bộ hiệu ứng chuyển động**, giữ **Tắt Bộ đệm GPU Offscreen**.<br>2) Vào **`Cài đặt → Bố cục → Thanh bên`**: tắt **Làm mờ Thanh bên Hiện đại**.<br>3) Vào **`Cài đặt → Nâng cao`**: bật **Giải mã hình ảnh RGB565**, bật **Thoát hoàn toàn khi đóng**. |
| **"Hàng Tiếp tục xem bị kẹt ảnh/tập cũ không cập nhật?"** | Vào **`Cài đặt → Nâng cao → Bộ nhớ đệm → Xóa bộ nhớ đệm Tiếp tục xem`**. |
