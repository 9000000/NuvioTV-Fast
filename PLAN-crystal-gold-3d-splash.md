# PLAN: Crystal Gold Style, 3D GPU Crystal Splash & Larger Splash Typography

> **Status**: Draft — Ready for Review  
> **Scope**: NuvioTV-Fast Android TV App (`app/`)  
> **Created**: 2026-12-28  
> **Design Decisions Locked**:
> 1. **2nd Crystal Style**: **Pha lê Hoàng Kim / Golden Diamond (`CRYSTAL_GOLD`)** — champagne gold & diamond sparkle aesthetic alongside existing prismatic cyan-violet `CRYSTAL`.
> 2. **3D Splash Engine**: **Real GPU 3D Perspective (Jetpack Compose `graphicsLayer` with `cameraDistance`, `rotationY`/`rotationX`, volumetric halo, 3D crystal particles & 3D wordmark reveal at 60fps)** applied to **both** Crystal styles (`CRYSTAL` and `CRYSTAL_GOLD`).
> 3. **Splash Scaling & Default**: Enlarge Splash Icon & Wordmark by **~22–25%** globally across all app icon styles, and set Startup Splash **ON (`true`) by default**.

---

## 1. Clear Goals

1. **Add 8th App Icon & TV Banner Option (`CRYSTAL_GOLD` — "Pha lê Hoàng Kim" / "Golden Crystal")**:
   - Luxury champagne-gold & white-diamond faceted Play emblem matching Nuvio's exact silhouette.
   - Matching 16:9 Android TV banner (`320×180` launcher PNG + `640×360` crisp WebP preview) featuring golden crystal Play emblem + luminous champagne-frosted `nuvio` wordmark.
   - Synchronized animated golden-diamond shimmer & 4-point twinkling star glints in `AppIconPickerDialog`.
   - Matching transparent `ic_splash_logo_crystal_gold.webp` (`770×770`) and fallback Lottie `splash_crystal_gold.json`.
2. **Build Real-Time 3D Perspective Crystal Splash Renderer (`Crystal3DSplashAnimation`)**:
   - Triggered automatically on cold start whenever either **Crystal** (`AppIconCrystal`) or **Golden Crystal** (`AppIconCrystalGold`) is active.
   - Runs at silky 60fps via GPU-accelerated Compose `graphicsLayer` (true 3D perspective `cameraDistance`, `rotationY`, `rotationX`, `translationZ`/scale depth curve) + zero-allocation `Canvas` volumetric prismatic/golden light rays, orbiting diamond dust particles, and diagonal specular facet sweep.
   - Preserves clean fallback to existing `LaunchAnimation` (`SurfaceLaunchAnimation` / `WindowLaunchAnimation`) for the other 6 styles and honors system `MotionDurationScale` (`0f` = reduced motion).
3. **Increase Splash Icon & Wordmark Size (~22–25% larger across all styles)**:
   - Scale up `LaunchAnimation.kt` constants (`IconSize`, `OpeningSize`, `WordmarkSize`, `SpinnerOffset`) and `StartupSplashScreen.kt` (`BrandWordmark` height) so the logo & text command strong living-room TV presence from 3 meters away without colliding with the loading spinner.
4. **Enable Startup Splash by Default (`true`)**:
   - Flip the default value consistently across **all 5 state/storage layers** so first cold launch plays the splash immediately without requiring users to hunt through Advanced Settings.

---

## 2. Technical Risks & Guardrails

> [!IMPORTANT]
> **Critical Cold-Start Race Condition (Startup Splash Default)**  
> `MainActivity` reads `SharedPreferences("startup_splash")` synchronously in `onCreate()`, while Compose immediately collects `profileManager.startupSplashEnabled` whose `stateIn(...)` initial value is currently `false` (`ProfileManager.kt:89`). If `ProfileManager` or `LocalStartupSplashEnabled` stays `false` on frame 1, `val intro = launchAnimation?.takeIf { startupSplashEnabled ... }` will immediately set `launchAnimation?.playing = false` and **abort the splash animation on the very first frame**!  
> **Mitigation**: All 5 layers MUST be flipped to `true` together:
> 1. `ProfileDataStore.kt` (`prefs[startupSplashEnabledKey] ?: true`)
> 2. `ProfileManager.kt` (`stateIn(scope, SharingStarted.Eagerly, true)`)
> 3. `LayoutPreferenceDataStore.kt` (`prefs[startupSplashEnabledKey] ?: true`)
> 4. `StartupLoadingState.kt` (`compositionLocalOf { true }`)
> 5. `MainActivity.kt` (`getSharedPreferences("startup_splash", MODE_PRIVATE).getBoolean("enabled", true)`)

> [!WARNING]
> **Android TV GPU Performance & BlendMode Safety**  
> Low-end Android TV SoCs (Amlogic S905X, MediaTek MT96xx) drop frames if Compose `Canvas` allocates `Path`/`Paint` objects per frame or relies on offscreen `BlendMode.Screen` compositing layers.  
> **Mitigation**:
> - Pre-allocate `Path()` via `remember { Path() }` and immutable particle/glint specs in top-level constants.
> - Use standard `SrcOver` luminous translucent alpha gradients instead of `BlendMode.Screen`.
> - Cap total animated 3D particles to ≤ 18 and star glints to ≤ 6.
> - Keep `cameraDistance = 12f * density` (explicitly scaled by density so perspective depth stays uniform across 720p/1080p/4K TVs).

> [!TIP]
> **Fast Mode (`NuvioTheme.animationsEnabled == false`) Behavior**  
> Notice `MainActivity.kt:1595`: `val effectiveIntro = if (NuvioTheme.animationsEnabled) intro else null`. When Fast Mode is active, users explicitly disable animations for snappy navigation; keep respecting `NuvioTheme.animationsEnabled` and `motionScale?.scaleFactor != 0f` (the static enlarged `StartupSplashScreen` / icon still renders cleanly).

---

## 3. Architecture & Dependency Chain

```mermaid
flowchart TD
    A["Phase 1: Generate Golden Crystal Artwork<br/>(Icon 1:1 + Banner 16:9)"] --> B["Phase 2: Build Android Resources<br/>(5x mipmap PNG, banner 320x180, preview 640x360 WebP,<br/>splash_logo WebP, splash_crystal_gold.json)"]
    B --> C["Phase 3: Register AppIconOption.CRYSTAL_GOLD<br/>(AppIconOption, AppIconActivities, AppIconManager,<br/>AndroidManifest, themes.xml, strings.xml)"]
    C --> D["Phase 4: Upgrade AppIconPicker UI<br/>(Golden Crystal Shimmer + Prismatic Shimmer)"]
    B --> E["Phase 5: Build Crystal3DSplashAnimation<br/>(GPU 3D Perspective + Enlarged Splash Metrics)"]
    C --> E
    E --> F["Phase 6: Enable Startup Splash Default ON<br/>(5-layer sync + MainActivity 3D routing)"]
    D --> G["Phase 7: Verification<br/>(Gradle Compile + Unit Tests + TV Checklist)"]
    F --> G
```

---

## 4. Phase-by-Phase Implementation Blueprint

### Phase 1 — Generate Golden Diamond Crystal Artwork
- **Owner**: `image-generator` subagent (2 parallel jobs)
- **Task `T1.1` — Square Golden Crystal Icon (`1024×1024`)**:
  - Reference `ic_launcher.png` & `crystal_icon_raw_*.jpg` for identical Nuvio rounded Play silhouette (~54% canvas height, inner dark triangle cutout, luminous diamond center triangle).
  - Palette: Warm champagne gold (`#FFE69A`), liquid honey amber (`#E5A93B`), radiant rose-gold edge caustics (`#FFB86C`), pure diamond white highlights (`#FFFDF5`) on deep obsidian-espresso dark background (`#0E0B07` → `#17120A`).
- **Task `T1.2` — Widescreen Golden Crystal Banner (`16:9`)**:
  - Reference `tv_banner.png` & `crystal_banner_raw_*.jpg` for identical lockup proportions and dotless-`i` geometric `nuvio` wordmark.
  - Left: faceted golden diamond Play emblem with 4-point star glints. Right: luminous champagne-diamond frosted `nuvio` wordmark with golden specular bevels and diagonal warm golden-amber light caustics.

---

### Phase 2 — Asset Pipeline (Mipmaps, Splash Cutout, Lottie Fallback)
- **Owner**: Asset Pipeline Script (Python + Pillow/NumPy in scratch)
- **Task `T2.1` — Launcher Mipmaps (`ic_launcher_crystal_gold.png`)**:
  - Generate Lanczos-resized PNGs (with subtle sharpening for `≤ 96px`):
    - `app/src/main/res/mipmap-mdpi/ic_launcher_crystal_gold.png` (`48×48`)
    - `app/src/main/res/mipmap-hdpi/ic_launcher_crystal_gold.png` (`72×72`)
    - `app/src/main/res/mipmap-xhdpi/ic_launcher_crystal_gold.png` (`96×96`)
    - `app/src/main/res/mipmap-xxhdpi/ic_launcher_crystal_gold.png` (`144×144`)
    - `app/src/main/res/mipmap-xxxhdpi/ic_launcher_crystal_gold.png` (`192×192`)
- **Task `T2.2` — TV Banner & High-Res Preview**:
  - `app/src/main/res/mipmap-xhdpi/banner_crystal_gold.png` (`320×180` RGB PNG for Android TV Launcher).
  - `app/src/main/res/drawable-nodpi/banner_crystal_gold_preview.webp` (`640×360` WebP for animated UI preview).
- **Task `T2.3` — Transparent Splash Emblem (`ic_splash_logo_crystal_gold.webp`)**:
  - `770×770` RGBA WebP with razor-clean zero-halo cutout matching `ic_splash_logo.webp` bounding box (`(201,171)→(590,598)`), visually verified via `read_file`.
- **Task `T2.4` — Golden Crystal Wordmark Cutout & Lottie Fallback**:
  - Extract/ensure crisp golden crystal wordmark asset (or reuse `app_logo_wordmark_gold.png` with 3D shimmer overlay — already exists at `app/src/main/res/drawable-nodpi/app_logo_wordmark_gold.png`!).
  - Generate `app/src/main/res/raw/splash_crystal_gold.json` (golden diamond gradients + 6 animated 4-point warm gold/white diamond star glints) as clean Lottie fallback.

---

### Phase 3 — Register `CRYSTAL_GOLD` Launcher Style
- **Owner**: Core Android / Manifest Engineer
- **Task `T3.1` — Domain & Launcher Registration**:
  - `app/src/main/java/com/nuvio/tv/domain/model/AppIconOption.kt`: add `CRYSTAL_GOLD("crystal_gold")`.
  - `app/src/main/java/com/nuvio/tv/launcher/AppIconActivities.kt`: add `class AppIconCrystalGold : MainActivity()`.
  - `app/src/main/java/com/nuvio/tv/launcher/AppIconManager.kt`: map `AppIconOption.CRYSTAL_GOLD to "com.nuvio.tv.launcher.AppIconCrystalGold"`.
- **Task `T3.2` — Manifest, Theme & Localized Strings**:
  - `app/src/main/res/values/themes.xml`:
    - Add custom theme attribute `<attr name="launchSplashStyle" format="enum">` (or integer/string attr: `standard`, `crystal_prism`, `crystal_gold`) so `MainActivity.onCreate()` detects the active 3D Crystal splash style with **zero extra I/O** directly from `theme.obtainStyledAttributes(...)`!
    - Add `Theme.MyApplication.Launcher.CrystalGold` pointing to `@drawable/ic_splash_logo_crystal_gold`, `@raw/splash_crystal_gold`, and `launchSplashStyle = crystal_gold`.
    - Set `launchSplashStyle = crystal_prism` on `Theme.MyApplication.Launcher.Crystal`.
  - `app/src/main/AndroidManifest.xml`: register `<activity android:name=".launcher.AppIconCrystalGold" ...>` with `android:enabled="false"`, `android:icon="@mipmap/ic_launcher_crystal_gold"`, `android:banner="@mipmap/banner_crystal_gold"`, `android:theme="@style/Theme.MyApplication.Launcher.CrystalGold"`.
  - `app/src/main/res/values/strings.xml`: `<string name="appearance_app_icon_crystal_gold">Golden Crystal</string>`.
  - `app/src/main/res/values-vi/strings.xml`: `<string name="appearance_app_icon_crystal_gold">Pha lê Hoàng Kim</string>`.

---

### Phase 4 — Animated Golden Crystal Preview in `AppIconPicker.kt`
- **Owner**: Compose UI Engineer
- **Task `T4.1` — Generalize `CrystalShimmerPalette`**:
  - Refactor `AnimatedCrystalBannerPreview` & `AnimatedCrystalIconPreview` in `app/src/main/java/com/nuvio/tv/ui/screens/settings/AppIconPicker.kt` to accept a `CrystalShimmerPalette` data class (`sweepStops`, `sparkleTints`, `iconSweepStops`) instead of hardcoding cyan-violet:
    - `CRYSTAL`: Prismatic cyan (`#6AEBFF`) → white → orchid violet (`#E08CFF`).
    - `CRYSTAL_GOLD`: Warm gold (`#FFD66B`) → diamond white (`#FFFDF5`) → champagne amber (`#FFAE42`).
  - Wire `AppIconOption.CRYSTAL_GOLD` into `iconResource`, `bannerResource`, `bannerPreviewResource`, and `localizedName()`.
  - Grid check: 8 items in `chunked(3)` = 3 rows (`3 + 3 + 2 + 1 Spacer`), scrolling smoothly inside `NuvioDialog`.

---

### Phase 5 — True 3D GPU Crystal Splash & Enlarged Splash Sizing
- **Owner**: Compose Animation & Graphics Engineer
- **Task `T5.1` — Global Splash Enlargement (~22–25% larger)**:
  - `app/src/main/java/com/nuvio/tv/ui/components/LaunchAnimation.kt`:
    | Constant | Current | New (~+23%) | Purpose |
    | --- | --- | --- | --- |
    | `IconSize` | `288.dp` | `352.dp` | Cold-start icon before animation starts |
    | `OpeningSize` | `220.dp` | `272.dp` | Initial emblem scale before slide-reveal |
    | `WordmarkSize` | `352.dp` | `436.dp` | Final full Lottie/3D lockup width |
    | `SpinnerOffset` | `96.dp` | `124.dp` | Extra vertical clearance below larger logo |
  - `app/src/main/java/com/nuvio/tv/ui/components/StartupSplashScreen.kt`:
    - `BrandWordmark` height: `48.dp` → **`62.dp`** (~+29%, crisp & proportional on 55"–75" TVs).
- **Task `T5.2` — Dedicated `Crystal3DSplashAnimation.kt` (New File)**:
  - Path: `app/src/main/java/com/nuvio/tv/ui/components/Crystal3DSplashAnimation.kt`
  - Clean modular architecture (no function > 50 lines per `code-quality.md`), parameterized by `CrystalSplashStyle` (`PRISM` vs `GOLD`):
    - **Palette**:
      - `PRISM`: Deep obsidian `#070A14`, cyan `#66F0FF`, sapphire `#4B8CFF`, electric violet `#C47BFF`, emblem `@drawable/ic_splash_logo_crystal`, wordmark `@drawable/app_logo_wordmark`.
      - `GOLD`: Deep obsidian-amber `#0C0904`, champagne `#FFE89E`, gold `#F5B942`, warm ivory `#FFFDF5`, emblem `@drawable/ic_splash_logo_crystal_gold`, wordmark `@drawable/app_logo_wordmark_gold`.
    - **Timeline Choreography (~1.55s total, 60fps)**:
      1. **Phase A — 3D Crystal Emerge & Spin (`0ms → 520ms`)**:
         - Crystal gem scales from `0.62f → 1.08f → 1.0f` (`FastOutSlowInEasing`) while executing a smooth 3D perspective turn (`rotationY: -55° → +14° → 0°`, `rotationX: +18° → -4° → 0°`, `cameraDistance = 12f * density`).
         - Volumetric radial crystal bloom pulses behind the emblem; 14 pre-allocated 3D parallax crystal dust particles drift outward in depth layers.
      2. **Phase B — 3D Lockup Slide & Wordmark Reveal (`480ms → 1080ms`)**:
         - Crystal emblem glides smoothly left (`translationX: 0 → -wordmarkOffset`) with subtle 3D yaw banking (`rotationY: 0° → -14° → 0°`).
         - Enlarged `nuvio` wordmark (`~76.dp` height / proportional to `436.dp` lockup) sweeps in from depth (`translationX`, `alpha`, `rotationY: +26° → 0°`, `scale: 0.88f → 1.0f`) right beside the crystal emblem.
      3. **Phase C — Prismatic Specular Sweep & Diamond Glint Finale (`950ms → 1550ms`)**:
         - A diagonal luminous specular light ribbon sweeps across both the crystal emblem and `nuvio` wordmark.
         - 6 sharp 4-point diamond star glints twinkle and rotate at key facet vertices & wordmark corners.
         - Smooth handoff (`state.playing = false`) into Home or loading spinner (`SpinnerOffset = 124.dp`).
- **Task `T5.3` — Integrate into `LaunchAnimationState` & `LaunchAnimation.kt`**:
  - Extend `LaunchAnimationState` with `val crystalSplashStyle: CrystalSplashStyle? = null`.
  - In `LaunchAnimation(...)`: if `state.crystalSplashStyle != null`, invoke `Crystal3DSplashAnimation(state, style, fadingOut, modifier)` directly (bypassing 2D Lottie `SurfaceLaunchAnimation`); otherwise keep existing `SurfaceLaunchAnimation` / `WindowLaunchAnimation` untouched for all 6 classic styles!

---

### Phase 6 — Enable Startup Splash Default ON (`true`)
- **Owner**: Core State & Lifecycle Engineer
- **Task `T6.1` — Synchronize All 5 Default Layers**:
  1. `app/src/main/java/com/nuvio/tv/data/local/ProfileDataStore.kt`: `prefs[startupSplashEnabledKey] ?: true`
  2. `app/src/main/java/com/nuvio/tv/core/profile/ProfileManager.kt`: `.stateIn(scope, SharingStarted.Eagerly, true)`
  3. `app/src/main/java/com/nuvio/tv/data/local/LayoutPreferenceDataStore.kt`: `prefs[startupSplashEnabledKey] ?: true`
  4. `app/src/main/java/com/nuvio/tv/ui/components/StartupLoadingState.kt`: `compositionLocalOf { true }`
  5. `app/src/main/java/com/nuvio/tv/MainActivity.kt`:
     - `getSharedPreferences("startup_splash", MODE_PRIVATE).getBoolean("enabled", true)`
     - Read `R.attr.launchSplashStyle` alongside `R.attr.launchAnimation` and `windowSplashScreenAnimatedIcon` in `onCreate()` and pass `crystalSplashStyle` into `LaunchAnimationState(...)`.

> [!NOTE]
> Users who previously toggled Startup Splash manually (or want to disable it later) still retain full control via **Cài đặt → Nâng cao → Khởi động & thoát → Màn hình chờ khởi động** — flipping the fallback default only enables it when the preference has never been explicitly turned off (or for fresh installs).

---

### Phase 7 — Verification Plan

#### Automated Verification
1. **Unit Tests (Existing + New)**:
   - Run existing suite: `ThemeSettingsViewModelTest`, `StartupLoadingPolicyTest`, `LaunchAnimationGpuTest`, `ProfileManagerActiveProfileReadyTest`, `ProfileManagerRemovedProfileDataTest`.
   - Add unit test covering:
     - `CrystalSplashStyle` theme attribute mapping (`standard` → `null`, `crystal_prism` → `PRISM`, `crystal_gold` → `GOLD`).
     - `AppIconOption` completeness (`CRYSTAL_GOLD` registered in `AppIconManager`, `AppIconOption.entries.size == 8`).
     - `ProfileDataStore` default `startupSplashEnabled` emits `true` when key absent.
2. **Build & Resource Validation**:
   - `.\gradlew.bat :app:processFullDebugResources :app:compileFullDebugKotlin :app:testFullDebugUnitTest` (and `playstore` flavor resource merge check `:app:processPlaystoreDebugResources`) — must pass with **0 errors and 0 new warnings**.

#### Manual Verification on Android TV / Emulator
1. **Fresh cold start (default settings)**: Confirm Startup Splash plays automatically without changing settings; confirm Icon & Wordmark look ~22–25% larger and clearly separated from spinner.
2. **Settings → Giao diện → Biểu tượng ứng dụng & Ảnh biểu ngữ**:
   - Confirm 8 cards render cleanly in 3 scrollable rows (`3 + 3 + 2`).
   - Confirm **Pha lê** shows cyan-violet animated crystal shimmer & **Pha lê Hoàng Kim** shows warm champagne-gold animated crystal shimmer at smooth 60fps.
   - Verify D-pad navigation reaches all 8 cards smoothly without clipping.
3. **Switch to "Pha lê Hoàng Kim" → OK → Re-launch**:
   - Confirm Android TV Launcher displays the Golden Crystal banner (`320×180`) & square icon.
   - Confirm cold start plays the **3D Golden Crystal Splash** (3D rotation/perspective turn → slide reveal of larger golden `nuvio` wordmark → diagonal golden light sweep & 4-point star sparkles → smooth fade to Home).
4. **Switch to "Pha lê" → OK → Re-launch**:
   - Confirm cold start plays the **3D Prismatic Crystal Splash** (cyan-violet 3D rotation + prismatic sparkles).
5. **Toggle OFF "Màn hình chờ khởi động"** in **Cài đặt → Nâng cao → Khởi động & thoát** → restart app → confirm splash is cleanly skipped.

---

## 5. Surgical Task Breakdown & Specialist Assignment

| Task ID | Phase | Specialist | Primary Files |
| --- | --- | --- | --- |
| `T1.1`–`T1.2` | Artwork | `image-generator` | Scratch raw icon (`1024×1024`) & banner (`16:9`) |
| `T2.1`–`T2.4` | Assets | Asset Pipeline | `mipmap-*/ic_launcher_crystal_gold.png`, `mipmap-xhdpi/banner_crystal_gold.png`, `drawable-nodpi/banner_crystal_gold_preview.webp`, `drawable-nodpi/ic_splash_logo_crystal_gold.webp`, `raw/splash_crystal_gold.json` |
| `T3.1`–`T3.2` | Manifest/Theme | Android Core | `AppIconOption.kt`, `AppIconActivities.kt`, `AppIconManager.kt`, `AndroidManifest.xml`, `themes.xml`, `strings.xml`, `values-vi/strings.xml` |
| `T4.1` | Picker UI | Compose UI | `AppIconPicker.kt` |
| `T5.1`–`T5.3` | 3D Splash & Sizing | Compose Graphics | `Crystal3DSplashAnimation.kt` (new), `LaunchAnimation.kt`, `StartupSplashScreen.kt` |
| `T6.1` | Default ON & Wiring | Core Lifecycle | `ProfileDataStore.kt`, `ProfileManager.kt`, `LayoutPreferenceDataStore.kt`, `StartupLoadingState.kt`, `MainActivity.kt` |
| `T7.1`–`T7.2` | Verification | QA / Test | New unit tests + Gradle `fullDebug` & `playstoreDebug` compile/test |

---

## 6. Quality Sign-off (`code-quality.md` Compliance)
- **No magic numbers**: All animation durations, 3D angles, `cameraDistance` multiplier, particle coordinates, and enlarged `dp` dimensions defined as named constants.
- **Modular functions (≤ 50 lines)**: `Crystal3DSplashAnimation` split cleanly into focused helpers (`Crystal3DBackdropCanvas`, `Crystal3DEmblem`, `Crystal3DWordmark`, `Crystal3DSpecularOverlay`).
- **Zero per-frame allocations**: Reused `Path`, immutable spec lists, standard `SrcOver` blending for TV GPU stability.
- **No silent failures**: Unknown/unset `launchSplashStyle` safely falls back to `null` (standard Lottie launch animation).
