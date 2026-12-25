# ERRORS.md — Error Tracking & Learning Log

## [2026-12-22 14:12] - Stale `activeHeroItemKeyState` capture & blank HeroTitleBlock during enrichment

- **Type**: Logic
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt:955`
- **Agent**: Antigravity
- **Root Cause**: `heroSceneStateLambda` used `remember { ... }` without keys and directly captured `activeHeroItemKeyState` (which is re-allocated whenever `carouselRows` updates), causing `activeKey` to read stale `null` so `isSettling` stayed permanently `false`. Additionally, when `HomeViewModel` started TMDB enrichment (`enrichmentActive = true`), `HeroTitleBlock` cleared `stablePreview = null` and blanked out the title/description while the new backdrop faded in.
- **Error Message**:
  ```
  Visual verification on Sony BRAVIA (192.168.7.139):
  - warm_2_during_settle.png showed new item description immediately before 1s elapsed.
  - warm_3_after_settle.png showed blank HeroTitleBlock while enrichment was active.
  ```
- **Fix Applied**: Wrapped `activeHeroItemKeyState` in `rememberUpdatedState(activeHeroItemKeyState)` before reading inside `heroSceneStateLambda`, treated placeholder keys as immediately replaceable, and held `stableHeroRef[0]` during in-flight enrichment (`holdStableDuringEnrichment`) so neither backdrop nor title/description blanks or mismatches.
- **Prevention**: Any `State<T>` recreated inside `remember(deps)` MUST be wrapped with `rememberUpdatedState` before being captured by a keyless `remember { ... }` lambda, and live visual verification on target hardware must always inspect before/during/after screenshots.
- **Status**: Fixed

---

## [2026-12-22 23:54] - Kotlin unresolved reference calling `@Composable` extension `prismFocusRing` as qualified non-extension

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt:833`
- **Agent**: Antigravity
- **Root Cause**: Called `com.nuvio.tv.ui.theme.prismFocusRing(Modifier, ...)` with explicit receiver argument instead of importing the extension function and calling `Modifier.prismFocusRing(...)`.
- **Error Message**:
  ```
  e: file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt:833:55 Unresolved reference 'prismFocusRing'.
  ```
- **Fix Applied**: Added `import com.nuvio.tv.ui.theme.prismFocusRing` and changed the call site to `Modifier.prismFocusRing(...)`.
- **Prevention**: Always import Kotlin extension functions and invoke them with receiver dot syntax (`Modifier.ext(...)`) instead of package-qualified receiver-as-first-arg calls.
- **Status**: Fixed

---

## [2026-12-23 08:23] - Horizontal hold-scroll snap-back regression from duplicate `if (isReturningToFirstActive())` in `onScrollStateChanged`

- **Type**: Logic
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:532`
- **Agent**: Antigravity
- **Root Cause**: Commit `0bc5e7b4c` replaced `if (newState == RecyclerView.SCROLL_STATE_IDLE)` with a duplicate nested `if (isReturningToFirstActive())`, trapping `isHoldingHorizontalKey = false`, `pendingTargetPosition = RecyclerView.NO_POSITION`, `syncHorizontalScrollSignal(false)`, `flushPendingFocusedItem()`, `ensureChildFocusAndRing()`, `rowAdapter?.onScrollSettled()`, and `floatingRingView?.onScrollSettled()` behind `isReturningToFirstActive() == true`. In addition, `onChildViewHolderSelected` moved `floatingRingView` onto intermediate positions while `isIntermediateWhilePending == true`, and `LeanbackModernRowAdapter.applyItemsInternal` restored stale `prevSelectedPos` inside `rv.post`.
- **Error Message**:
  ```
  User report on MuMu (127.0.0.1:16416, com.nuvio.tv.debug v1.9.17):
  Holding D-pad Left/Right moves a bit then snaps back.
  ```
- **Fix Applied**: Removed the duplicate `if (isReturningToFirstActive())` wrapper in `ModernInteropHorizontalGridView.onScrollStateChanged` so idle settlement always resets `isHoldingHorizontalKey`, clears `pendingTargetPosition`, stops `HomePosterScroll`, flushes pending focus, and triggers `onScrollSettled()`. Guarded `floatingRingView?.moveToTarget` and `onFocusedPositionChanged` behind `!isIntermediateWhilePending`, and resolved live `activePendingTargetPosition()`/`selectedPosition` in `LeanbackModernRowAdapter.applyItemsInternal`.
- **Prevention**: Added regression test in `LeanbackCoreOptimizationTest` verifying `onScrollStateChanged` has no nested `isReturningToFirstActive()` wrapping idle cleanup and always clears horizontal scroll state on `SCROLL_STATE_IDLE`.
- **Status**: Fixed

---


## [2026-12-23 09:08] - Horizontal hold-scroll reverse `-189px` snap & `PF_FORCE_FULL_LAYOUT` stutter during poster loads

- **Type**: Logic
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:820`, `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt:1794`
- **Agent**: Antigravity
- **Root Cause**: Two compounding Leanback `GridLayoutManager` interactions occurred during sustained D-pad Left/Right holds: (1) Plain `ImageView.setImageDrawable(...)` (from async Coil decodes) and `View.GONE ↔ VISIBLE` overlay toggles inside `LeanbackCardViewHolder` bubbled `requestLayout()` up to `ModernInteropHorizontalGridView`, making `isLayoutRequested() == true` every 2–3 cards; calling `setSelectedPositionSmooth(target)` while `isLayoutRequested == true` caused `GridLayoutManager.scrollToSelection()` (line 278) to abort smooth scrolling and set `PF_FORCE_FULL_LAYOUT`, snapping/stuttering the row. (2) During those layout passes (`isBusyLayout == true`), `requestChildFocus(oldCard)` deferred `super.requestChildFocus(oldCard)` via `post {}`; when the lambda ran after the user had already advanced to `oldCard + 1`, `GridLayoutManager.onRequestChildFocus(oldCard)` called `smoothScrollBy(-189, 0)` and physically scrolled the row backwards by 1 full poster.
- **Error Message**:
  ```
  CALL_REVERSE_SMOOTH_BY dx=-189 dy=0 sel=6 activeTarget=7 dir=1
    at GridLayoutManager.scrollGrid(GridLayoutManager.java:3180)
    at GridLayoutManager.onRequestChildFocus(GridLayoutManager.java:2955)
    at ModernInteropHorizontalGridView.requestChildFocus$lambda$0(ModernInteropHorizontalGridView.kt:820)
  ```
- **Fix Applied**: (1) Added `FixedSizePosterImageView` in `LeanbackModernRowAdapter.kt` to suppress redundant `requestLayout()` on `setImageDrawable` once laid out and converted fixed card overlays (`fallbackTitleText`, `watchedBadgeView`, `progressBar`, `emojiCoverView`) from `View.GONE` to `View.INVISIBLE`. (2) Guarded deferred `requestChildFocus` lambdas in both `ModernInteropHorizontalGridView` and `InteropHorizontalGridView` to drop stale non-focused/non-target children. (3) Deferred `setSelectedPositionSmooth` via `onLayout` + `postOnAnimation` fallback when `isLayoutRequested == true`, guarded spurious mid-hold `SCROLL_STATE_IDLE` and transient backward selections, and prevented `LeanbackModernRow.update` from rewinding live rows via stale `initialFocusPosition` once `initialScrollApplied == true`.
- **Prevention**: Regression assertions added to `LeanbackCoreOptimizationTest` covering `FixedSizePosterImageView`, `setOverlayVisible`, stale `requestChildFocus` guards, `isLayoutRequested` smooth-scroll deferral, and zero leftover `HScrollTrace` logs.
- **Status**: Fixed

---

## [2026-12-25 09:38] - PowerShell 5.1 `Get-Content -Raw` corrupted UTF-8 chars in `NextEpisodeSourceMatcher.kt`

- **Type**: Process
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt:565`
- **Agent**: Antigravity
- **Root Cause**: Used Windows PowerShell 5.1 `Get-Content -Raw` without explicit UTF-8 encoding when batch-stripping `@Immutable`, which decoded UTF-8 characters as Windows-1252 and corrupted Unicode character literals.
- **Error Message**:
  ```
  e: NextEpisodeSourceMatcher.kt:565:38 Too many characters in a character literal.
  ```
- **Fix Applied**: Restored all 18 files via `git checkout` and re-applied `@Immutable` removal using `[System.IO.File]::ReadAllText($path, [System.Text.UTF8Encoding]::new($false))` and `WriteAllText`.
- **Prevention**: On Windows PowerShell 5.1, ALWAYS read and write source files with `[System.IO.File]::ReadAllText/WriteAllText` and explicit `UTF8Encoding($false)`, or use `edit_file`.
- **Status**: Fixed

---

## [2026-12-25 09:52] - KSP/Hilt rejected `native` as a Java package segment

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/theme/native/NativeThemeController.kt:36`
- **Agent**: Antigravity
- **Root Cause**: Placed `@Singleton class NativeThemeController` in package `com.nuvio.tv.ui.theme.native`, where `native` is a reserved Java keyword rejected by Hilt/KSP Java codegen.
- **Error Message**:
  ```
  e: [ksp] The name 'native' cannot be used as a package name because it is a Java keyword.
  ```
- **Fix Applied**: Moved all pure-Android theme files to `com.nuvio.tv.ui.dpad.theme` and updated all imports.
- **Prevention**: Never use Java reserved keywords (`native`, `default`, `package`, `class`, `interface`) as Kotlin package segments in Hilt/KSP modules.
- **Status**: Fixed

---

## [2026-12-25 10:07] - Kotlin compiler daemon OOM (`GC overhead limit exceeded`) on full Compose IR recompile

- **Type**: Process
- **Severity**: Medium
- **File**: `gradle.properties:9`
- **Agent**: Antigravity
- **Root Cause**: `org.gradle.jvmargs` was set to `-Xmx6144m` but `kotlin.daemon.jvmargs` was unset, leaving the Kotlin compiler daemon at default heap during full Compose IR codegen across 1,370+ files.
- **Error Message**:
  ```
  Caused by: java.lang.OutOfMemoryError: GC overhead limit exceeded
  Not enough memory to run compilation. Try to increase it via 'gradle.properties': kotlin.daemon.jvmargs=-Xmx<size>
  ```
- **Fix Applied**: Added `kotlin.daemon.jvmargs=-Xmx4096m` to `gradle.properties`.
- **Prevention**: Keep `kotlin.daemon.jvmargs=-Xmx4096m` set while Compose IR coexists during Strangler-Fig migration (Phases 1-8).
- **Status**: Fixed

---
