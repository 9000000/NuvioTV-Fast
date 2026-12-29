# PLAN: Blender 3D Raytraced Animated WebP Splash (Pha lê Ngũ sắc & Pha lê Hoàng Kim)

> **Status**: Draft — Ready for Review  
> **Scope**: Blender 5.3.1 3D Scene + Animated WebP Pipeline + Android TV Splash Player (`app/`)  
> **Created**: 2026-12-29  
> **Hardware & Tooling Verified**:
> - **Blender**: `5.3.1` connected live via official Blender Lab MCP (`Cycles` + **NVIDIA GeForce RTX 2060 OptiX** GPU raytracing)
> - **WebP Encoder**: Google `img2webp` (`C:\msys64\ucrt64\bin\img2webp.exe`) + `ffmpeg`
> - **Android SDK**: `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`

---

## 1. Clear Goals

1. **Build Authentic 3D Crystal Nuvio Geometry in Blender 5.3.1**:
   - Extract exact official vector curves of the Nuvio Play emblem and lowercase geometric `nuvio` wordmark (including dotless `i`) from `app/src/main/res/raw/splash.json` — guaranteeing 100% brand-faithful silhouettes in real 3D.
   - Sculpt faceted precision-cut diamond geometry for the Play emblem (outer faceted crystal ring + inner sparkling cut-diamond Play core) and thick beveled frosted-crystal 3D `nuvio` letters, sized boldly and prominently for living-room TV viewing.
2. **Render Two Cinema-Grade Raytraced 3D Sequences (Cycles OptiX on RTX 2060)**:
   - **Style 1 — Pha lê Ngũ sắc (`CRYSTAL` / `PRISM`)**: Real optical glass/diamond shader (`IOR = 2.417`) with RGB chromatic dispersion (cyan, sapphire, electric violet, orchid highlights), sweeping volumetric studio lights, dark obsidian backdrop, and Compositor Glare (Fog Glow + 4-point diamond streaks).
   - **Style 2 — Pha lê Hoàng Kim (`CRYSTAL_GOLD` / `GOLD`)**: Same precision diamond geometry re-lit with warm champagne-gold & honey-amber dispersion shader, warm ivory-diamond `nuvio` letters, and golden specular glare streaks.
3. **Encode Compact, Silky Animated WebP Assets**:
   - Target **`1280×720` @ 30fps, 66 frames (`2.2s`)** encoded via `img2webp` (`-loop 1`, `33ms/frame`, `-mixed -m 6`) to keep each asset compact (**target ~550–950 KB** per file) while looking razor-sharp on 1080p/4K TVs:
     - `app/src/main/res/raw/splash_crystal_3d.webp`
     - `app/src/main/res/raw/splash_crystal_gold_3d.webp`
4. **Upgrade Android Splash Player for Instant 1-Shot Animated WebP Playback**:
   - On **Android 9+ (API 28+)**: decode `@RawRes` Animated WebP asynchronously on `Dispatchers.IO` via native `ImageDecoder` → `AnimatedImageDrawable` with `repeatCount = 0`, exact completion callback (`Animatable2.AnimationCallback.onAnimationEnd`), and a hard safety timeout (`3200ms`).
   - On **Android 7.0–8.1 (API 24–27)** or decode error: seamlessly fall back to our existing GPU Compose `Crystal3DSplashAnimation` with zero crashes.

---

## 2. Technical Risks & Guardrails

> [!IMPORTANT]
> **Blender MCP Session Safety (`read_factory_settings()` Forbidden)**  
> Calling `bpy.ops.wm.read_factory_settings()` inside Blender unloads the official Blender Lab MCP add-on and severs the connection.  
> **Mitigation**: Always clear the scene safely by unlinking/removing objects and orphan datablocks via `bpy.data` (never `read_factory_settings()`), and save the master scene cleanly to `design/blender/nuvio_crystal_splash.blend` (outside `app/src/main/res/` so the `.blend` file is never packaged into the APK).

> [!WARNING]
> **APK Size & TV Memory Budget for Animated WebP**  
> Full `1920×1080` @ 60fps Animated WebP can easily balloon to `4–8 MB` per file and spike heap/decode latency on budget Android TV boxes (1–2 GB RAM).  
> **Mitigation**:
> - Render at **`1280×720` @ 30fps, 66 frames (`2.2s`)** — dark obsidian backgrounds compress extremely well in WebP (inter-frame delta + `-mixed`), keeping each file within **`550–950 KB`** and decoding smoothly in real time on every Android TV SoC.
> - Decode in `res/raw/` (not `drawable/`) via `ImageDecoder.createSource(resources, rawResId)` on `Dispatchers.IO` so Android never pre-scales the file across density buckets and never blocks the UI thread on cold start.
> - Stop and release the `AnimatedImageDrawable` cleanly in `DisposableEffect` on exit so zero frame buffers leak after Home loads.

> [!IMPORTANT]
> **Android API 24–27 Compatibility (`minSdk = 24`)**  
> `android.graphics.ImageDecoder` and `AnimatedImageDrawable` were introduced in **API 28 (Android 9)**.  
> **Mitigation**: Guard native `AnimatedImageDrawable` playback with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.P`, and route API 24–27 (or any decode exception) automatically to the existing Compose GPU `Crystal3DSplashAnimation`.

> [!TIP]
> **Visual Quality Gate Before Full Batch Rendering**  
> Rendering 132 total Cycles frames (`66 × 2`) without previewing first wastes time if camera framing or glare strength needs tuning.  
> **Mitigation**: Render and visually inspect **3 hero keyframes** (Frame 14: 3D crystal spin, Frame 38: lockup reveal, Frame 58: finale glare) for **both** Prism and Gold presets via `read_file` BEFORE kicking off the full 66-frame renders.

---

## 3. Architecture & Dependency Chain

```mermaid
flowchart TD
    A["Phase 1: Extract Exact Nuvio SVG/Bezier Geometry<br/>(from app/src/main/res/raw/splash.json)"] --> B["Phase 2: Build Master 3D Scene in Blender 5.3.1<br/>(Faceted Diamond Play + 3D Beveled nuvio +<br/>Prism & Gold Shaders + OptiX Lighting + Glare)"]
    B --> C["Visual Gate: Render & Inspect Keyframes<br/>(Frames 14, 38, 58 for Prism & Gold)"]
    C --> D["Phase 3: Render 66-Frame Sequences on RTX 2060<br/>& Encode Animated WebP via img2webp"]
    D --> E["Phase 4: Upgrade Crystal3DSplashAnimation.kt<br/>(API 28+ ImageDecoder AnimatedImageDrawable +<br/>API 24-27 Fallback + 1-Shot Callback)"]
    E --> F["Phase 5: Wire Raw WebP Resources & Unit Tests<br/>(CrystalSplashStyle -> R.raw.splash_crystal*_3d)"]
    F --> G["Phase 6: Verification<br/>(Gradle Compile fullDebug/playstoreDebug +<br/>Unit Tests + Visual & TV Checklist)"]
```

---

## 4. Phase-by-Phase Implementation Blueprint

### Phase 1 — Extract Exact Nuvio Vector Geometry for Blender 3D
- **Owner**: Asset / Geometry Pipeline Script (Python)
- **Task `B1.1` — Parse `splash.json` Curves to Blender-Ready Polylines/SVG**:
  - Extract the exact outer Play contour, inner rounded triangle cutout, center Play triangle, and all 5 geometric letters (`n`, `u`, `v`, `i`, `o`) from `app/src/main/res/raw/splash.json` into a clean JSON/SVG geometry spec in scratch so Blender imports pixel-exact Nuvio shapes rather than guessing typography.

---

### Phase 2 — Build Master 3D Crystal Splash Scene in Blender 5.3.1
- **Owner**: Blender 3D Technical Artist (`blender_blender` MCP)
- **Task `B2.1` — Sculpt 3D Diamond Crystal Play Emblem & 3D `nuvio` Wordmark**:
  - **Play Emblem**:
    - Convert exact outer ring + inner cutout into a thick extruded 3D mesh, apply **multi-angle precision crystal bevels + faceted triangulation / Decimate-style diamond cut planes** with crisp flat-shaded facet normals (real gem brilliance!) and an independent faceted inner white-diamond Play core.
  - **3D `nuvio` Wordmark**:
    - Convert exact `n`, `u`, `v`, `i`, `o` curves into thick extruded 3D meshes with smooth polished bevel rims (frosted translucent crystal-glass shader with crisp edge specular highlights).
    - Scale the full lockup generously so the Play emblem + `nuvio` wordmark fill ~68% of the `1280×720` frame width (bold, commanding TV presence!).
- **Task `B2.2` — Dual Physically-Based Shaders, Studio Lighting & Compositor Glare**:
  - Configure **Cycles + OptiX** on **NVIDIA GeForce RTX 2060** (`32–48 samples`, OptiX AI Denoiser enabled, `max_bounces = 8`, `transmission_bounces = 8`, `transparent_max_bounces = 8`, `AgX` High Contrast view transform).
  - **Preset 1 (`PRISM`)**:
    - Chromatic dispersion crystal shader (3-channel RGB Glass BSDF with offset IORs `2.38 / 2.42 / 2.47` + glossy diamond coat) tinted cyan-sapphire-violet + deep obsidian-indigo backdrop (`#05070F`) + cyan/violet/white moving rim Area lights.
  - **Preset 2 (`GOLD`)**:
    - Warm champagne-gold diamond shader (dispersive Glass + subtle warm metallic gold fresnel reflection, IOR `2.38 / 2.42 / 2.46`) + deep obsidian-espresso backdrop (`#0A0704`) + champagne-gold/honey-amber/ivory moving rim Area lights.
  - **Compositor**: Add Blender **Glare (Fog Glow)** + **Glare (Streaks, 4 streaks, angle offset 0°/45°)** so bright diamond facet highlights emit authentic optical 4-point star flares automatically as the crystal rotates!
- **Task `B2.3` — 66-Frame Cinema Animation Choreography (`30fps`, `2.2s`)**:
  - **Frames 1–24 (`0.0s → 0.8s`)**: Faceted crystal Play emblem emerges from darkness at center screen, executing a cinematic 3D hero spin (`Y: -75° → +12° → 0°`, `X: +18° → 0°`) while a sweeping studio rim light flashes across every diamond facet.
  - **Frames 20–46 (`0.67s → 1.53s`)**: Crystal emblem banks gently and glides smoothly to the left of the lockup while camera dollies slightly back; the 3D beveled `nuvio` letters swing in from 3D depth with staggered letter reveal (`n → u → v → i → o`).
  - **Frames 42–66 (`1.4s → 2.2s`)**: A sweeping specular key light glides horizontally across both the crystal gem and the 3D `nuvio` wordmark, triggering crisp optical 4-point diamond star glints, then settles cleanly on the final hero frame (Frame 66) for seamless handoff to Home/Spinner!
- **Task `B2.4` — Visual Quality Gate & Save Master `.blend`**:
  - Render preview keyframes (Frames `14`, `38`, `58`) for both `PRISM` and `GOLD`, visually inspect via `read_file`, refine lighting/framing/glare if needed, and save master source file at `design/blender/nuvio_crystal_splash.blend`.

---

### Phase 3 — Batch Render & Encode Optimized Animated WebPs
- **Owner**: Blender Render + `img2webp` Pipeline
- **Task `B3.1` — Render Both 66-Frame PNG Sequences (`1280×720`)**:
  - Render `PRISM` frames (`0001.png`–`0066.png`) and `GOLD` frames (`0001.png`–`0066.png`) to scratch directory using RTX 2060 OptiX.
- **Task `B3.2` — Encode & Optimize with `img2webp`**:
  - Assemble each 66-frame sequence using `img2webp` (`-loop 1 -d 33 -mixed -q 82 -m 6` — with final frame held slightly longer `-d 200` for smooth fade-out!).
  - Output directly to:
    - `app/src/main/res/raw/splash_crystal_3d.webp`
    - `app/src/main/res/raw/splash_crystal_gold_3d.webp`
  - Verify each file is **≤ 950 KB** (auto-adjust `-q` between `75–86` if needed to hit the ideal visual-quality-to-size sweet spot) and inspect contact sheets / final frames via `read_file`.

---

### Phase 4 — Native Android Animated WebP Splash Player
- **Owner**: Android / Compose Graphics Engineer
- **Task `B4.1` — Update `Crystal3DSplashAnimation.kt`**:
  - Add `@RawRes val animatedWebpRes: Int` to `CrystalSplashStyle` (or `Crystal3DPalette`):
    - `CrystalSplashStyle.PRISM` → `R.raw.splash_crystal_3d`
    - `CrystalSplashStyle.GOLD` → `R.raw.splash_crystal_gold_3d`
  - Implement `AnimatedWebpCrystalSplash` (`@RequiresApi(Build.VERSION_CODES.P)`):
    - Decode `ImageDecoder.createSource(context.resources, webpRes)` on `Dispatchers.IO` into an `AnimatedImageDrawable`.
    - Configure `drawable.repeatCount = 0` (single clean cinema play) and register `Animatable2.AnimationCallback.onAnimationEnd` to mark `state.playing = false` on the exact last frame.
    - Wait for `Lifecycle.State.RESUMED` + `withTimeoutOrNull(500) { state.windowEntered.await() }` before calling `drawable.start()` so frame 1 is never missed during activity transition.
    - Include a hard safety timeout (`3200ms`) so `state.playing = false` ALWAYS completes even on quirky vendor ROMs that drop `onAnimationEnd`.
    - Render inside a full-screen `Box` with matching obsidian background (`#05070F` / `#0A0704`) + centered `AndroidView(ImageView)` with `ScaleType.FIT_CENTER` (edge-to-edge 16:9 on TV!), showing the static crystal emblem before the first decoded frame is ready so there is zero black flash.
    - Clean up in `DisposableEffect`: call `drawable.stop()` and `clearAnimationCallbacks()`.
    - Fade in `LoadingIndicator` at `CrystalSpinnerOffset = 124.dp` after `!state.playing` if Home is still loading.
  - Keep existing Compose GPU `Crystal3DSplashAnimation` as `LegacyComposeCrystal3DSplash` for **API 24–27** or if `ImageDecoder` returns `null`/throws.

---

### Phase 5 — Wiring & Unit Tests
- **Owner**: Android Core & QA Engineer
- **Task `B5.1` — Verify Routing & Cleanup**:
  - Verify `LaunchAnimation.kt` and `MainActivity.kt` cleanly invoke `Crystal3DSplashAnimation` for both `CrystalSplashStyle.PRISM` and `CrystalSplashStyle.GOLD` (no changes needed to `AndroidManifest.xml` or `themes.xml` since `launchSplashStyle` is already wired!).
- **Task `B5.2` — Update `CrystalSplashAndIconTest.kt`**:
  - Add assertions verifying `CrystalSplashStyle.PRISM` and `CrystalSplashStyle.GOLD` resolve to distinct non-zero raw Animated WebP resources (`R.raw.splash_crystal_3d` and `R.raw.splash_crystal_gold_3d`) and valid backdrop colors.

---

### Phase 6 — Verification Plan

#### Automated Verification
1. **Asset & Resource Checks**:
   - Confirm both `app/src/main/res/raw/splash_crystal_3d.webp` and `app/src/main/res/raw/splash_crystal_gold_3d.webp` exist, are valid animated WebP containers (`ANIM` + `ANMF` chunks verified via Python/`ffprobe`), have `66` frames at `1280×720`, and stay under `950 KB` each.
2. **Gradle Build & Unit Tests**:
   - Run `.\gradlew.bat :app:processFullDebugResources :app:processPlaystoreDebugResources :app:compileFullDebugKotlin :app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.components.CrystalSplashAndIconTest" --tests "com.nuvio.tv.ui.screens.settings.ThemeSettingsViewModelTest" --tests "com.nuvio.tv.ui.components.StartupLoadingPolicyTest" --tests "com.nuvio.tv.ui.components.LaunchAnimationGpuTest"` — **0 errors, 0 new warnings**.

#### Visual & Manual TV Verification
1. Visually inspect rendered keyframe strips (beginning, mid-spin, lockup reveal, finale glare) for both **Pha lê Ngũ sắc** and **Pha lê Hoàng Kim** via `read_file`.
2. Cold-launch on Android TV (API 28+) with **Pha lê** active → verify Blender raytraced 3D diamond splash plays smoothly once (`~2.2s`) and fades cleanly into Home.
3. Switch to **Pha lê Hoàng Kim** → cold-launch → verify Blender raytraced 3D golden diamond splash plays smoothly once and fades cleanly into Home.
4. Confirm toggling **Màn hình chờ khởi động = OFF** in Settings still cleanly skips the splash.

---

## 5. Surgical Task Breakdown & Specialist Assignment

| Task ID | Phase | Specialist | Primary Outputs |
| --- | --- | --- | --- |
| `B1.1` | Geometry | Python Script | Exact Nuvio Play + `nuvio` curve coordinates from `splash.json` |
| `B2.1`–`B2.4` | 3D Scene | Blender MCP (RTX 2060) | `design/blender/nuvio_crystal_splash.blend` + verified hero keyframes |
| `B3.1`–`B3.2` | Render & WebP | Blender Cycles + `img2webp` | `app/src/main/res/raw/splash_crystal_3d.webp`, `app/src/main/res/raw/splash_crystal_gold_3d.webp` |
| `B4.1` | Android Player | Compose / Android Graphics | `app/src/main/java/com/nuvio/tv/ui/components/Crystal3DSplashAnimation.kt` |
| `B5.1`–`B5.2` | Wiring & Tests | Android Core / QA | `app/src/test/java/com/nuvio/tv/ui/components/CrystalSplashAndIconTest.kt` |
| `B6.1`–`B6.2` | Verification | QA / Build | Gradle `fullDebug` + `playstoreDebug` compile & unit test pass |

---

## 6. Quality Sign-off (`code-quality.md` Compliance)
- **No magic numbers**: Frame count, timeout (`3200L`), `SpinnerOffset`, and resource mappings stored as named constants/enum fields.
- **Modular functions (≤ 50 lines)**: Separate `AnimatedWebpCrystalSplash`, `decodeAnimatedWebpDrawable`, and `LegacyComposeCrystal3DSplash` cleanly.
- **Safe error handling**: Wrap `ImageDecoder.decodeDrawable` in `runCatching`, clean fallback to legacy Compose 3D splash on any failure, never leak `AnimatedImageDrawable` callbacks.
- **Clean repo hygiene**: Keep temporary PNG frame sequences strictly in the scratch directory; save only the clean master `.blend` (`design/blender/`) and the two final compact `.webp` assets in `app/src/main/res/raw/`.
