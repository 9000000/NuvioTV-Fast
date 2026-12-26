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

## [2026-12-25 15:18] - Source-inspection test in `LeanbackCoreOptimizationTest` failed after deleting `LeanbackModernRow.kt`

- **Type**: Process
- **Severity**: Medium
- **File**: `app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt:1332`
- **Agent**: Antigravity
- **Root Cause**: Removed the fork-only `LeanbackModernRow.kt` during Phase 1 migration to `ModernHomeRowsAdapter.kt` without checking source-text inspection tests in `app/src/test/` that read `LeanbackModernRow.kt` via `java.io.File`.
- **Error Message**:
  ```
  LeanbackCoreOptimizationTest > modern horizontal grid resets scroll state unconditionally on idle and skips intermediate ring moves FAILED
      java.io.FileNotFoundException at LeanbackCoreOptimizationTest.kt:1332
  ```
- **Fix Applied**: Tightened `ModernHomeRowsAdapter.applyRowConfigAndItems` to only restore horizontal `selectedPosition` when `rowKeyChanged == true` (never rewinding a live bound row on in-place updates) and updated `LeanbackCoreOptimizationTest.kt:1332` to inspect `ModernHomeRowsAdapter.kt` for that invariant and zero `HScrollTrace` logs.
- **Prevention**: Before deleting any source file, grep `app/src/test` for its filename (`.kt`) in addition to symbol names so source-inspection tests are updated together.
- **Status**: Fixed

---

## [2026-12-25 15:32] - Unresolved reference `CollectionFolder.posterShape` (actual property is `tileShape`)

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt:546`, `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeRowModels.kt:234`
- **Agent**: Antigravity
- **Root Cause**: Assumed `CollectionFolder` used `posterShape` like `MetaPreview` / `ModernPayload.CollectionFolder`, whereas `CollectionFolder` in `Collection.kt:127` defines `tileShape: PosterShape`.
- **Error Message**:
  ```
  e: ClassicHomeContent.kt:546:80 Unresolved reference 'posterShape'.
  e: ClassicHomeRowModels.kt:234:34 Unresolved reference 'posterShape'.
  ```
- **Fix Applied**: Changed both sites to `tileShape`.
- **Prevention**: Always inspect domain model definitions (`Collection.kt`) before accessing properties across different model classes.
- **Status**: Fixed

---

## [2026-12-25 18:08] - Missing extension imports & non-inline lambda for `@Composable` `stringResource` in `FastSettingsBuilders.kt`

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt:168`, `app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsModels.kt:275`
- **Agent**: Antigravity
- **Root Cause**: `FastSettingsBuilders.kt` lived in subpackage `settings.nativeengine`, so extension functions `PartyMedia.displayTitle()` and `LayoutSettingsUiState.focusedPosterHasOptions()` required explicit imports; additionally `buildFlatCollapsibleSettingsRows` was non-`inline`, preventing `@Composable` `stringResource()` calls inside its `children` lambda.
- **Error Message**:
  ```
  e: FastSettingsBuilders.kt:168:37 Unresolved reference 'displayTitle'.
  e: FastSettingsBuilders.kt:1094:43 Unresolved reference 'focusedPosterHasOptions'.
  e: FastSettingsBuilders.kt:907:45 @Composable invocations can only happen from the context of a @Composable function
  ```
- **Fix Applied**: Marked `buildFlatCollapsibleSettingsRows` as `inline` in `FastSettingsModels.kt` and added explicit imports for `displayTitle` and `focusedPosterHasOptions` in `FastSettingsBuilders.kt`.
- **Prevention**: Mark pure builder helpers that may be called from `@Composable` scopes with `inline`, and always verify package-scoped extension imports when placing files in subpackages.
- **Status**: Fixed

---

---

## [2026-12-25 19:41] - Modern Home horizontal RIGHT-hold freeze at poster #7+ caused by `ModernHomeVerticalGridView.onChildViewHolderSelected` resetting `selectedPosition` & orphaning `PFLAG_FORCE_LAYOUT` during `onLoadMore`

- **Type**: Logic
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt:158`, `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsAdapter.kt:173`
- **Agent**: Antigravity
- **Root Cause**: When holding D-pad RIGHT past poster #8 (`target >= total - 12`), `onLoadMore` toggled `row.isLoading` and updated `carouselRows`, causing `ModernHomeRowsAdapter.submitRows` to dispatch `notifyItemChanged(activeRow, PAYLOAD_ITEMS)` on `ModernHomeVerticalGridView`. During `ModernHomeVerticalGridView.onLayoutChildren()`, Leanback fired `onChildViewHolderSelected(activeRow)` *after* `fastRelayout()` had already laid out the row child; `ModernHomeVerticalGridView`'s listener unconditionally saw `expectedKey == row.key && hasFocus()`, grabbed stale `savedCardIndexFor(row.key)` (`1`, because horizontal hold defers `dispatchItemFocused`), and synchronously called `grid.setSelectedPosition(1)` inside the parent vertical grid's `onLayout()`. That simultaneously reset `selectedPosition` from `10 -> 1` and called `grid.requestLayout()` mid-parent-layout, orphaning `PFLAG_FORCE_LAYOUT` (`isLayoutRequested == true` permanently stuck across 40+ frames so every subsequent `setSelectedPositionSmooth` aborted scroll).
- **Error Message**:
  ```
  RightHoldDiag trace on MuMuPlayer (127.0.0.1:16416):
  19:38:38.832 scrollState=2 sel=10 pend=-1 hold=true layReq=false
  19:38:38.976 scrollState=0 sel=1 pend=-1 hold=true layReq=true
  19:38:38.983..39.625 KEY_RIGHT tgt=11..15 ss=0 layReq=true (frozen 670ms until ACTION_UP)
  ```
- **Fix Applied**: (1) Guarded `ModernHomeVerticalGridView`'s `onChildViewHolderSelected` via `shouldClaimRowFocusOnVerticalSelect(...)` so dataset re-layouts never interrupt or reset an already-focused or horizontally-navigating row; (2) Deferred `focusRowViewHolderDirect` / `focusRowHolder` via `post { ... }` whenever `isInLayout || isComputingLayout` in both `ModernHomeVerticalGridView` and `ClassicHomeVerticalGridView` so child `setSelectedPosition` / `requestLayout()` can never execute synchronously inside the parent vertical grid's layout pass; (3) Changed `ModernHomeRowsAdapter.submitRows` `areContentsTheSame` from raw `o.isLoading == n.isLoading` to `isPlaceholderRow(o) == isPlaceholderRow(n)` and resolved live focused position in `savedCardIndexFor`; (4) Added `ensureAncestorLayoutPropagation()` defense-in-depth inside `scheduleDeferredSmoothFlush` on both `ModernInteropHorizontalGridView` and `InteropHorizontalGridView`.
- **Prevention**: Added `shouldClaimRowFocusOnVerticalSelect` unit tests and source-contract assertions in `ModernHomeVerticalStepHandoffPolicyTest.kt`.
- **Status**: Fixed

## [2026-12-25 22:50] - `FastSidebarPolicyTest` matched literal `"decorView.draw("` inside a comment

- **Type**: Process
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt:62`, `app/src/test/java/com/nuvio/tv/ui/components/FastSidebarPolicyTest.kt:64`
- **Agent**: Antigravity
- **Root Cause**: A newly added explanatory comment in `LegacySidebarBlurSnapshot.kt` contained the literal substring `decorView.draw(canvas)`, triggering the source-text policy assertion `assertFalse(legacyBlur.contains("decorView.draw("))`.
- **Error Message**:
  ```
  FastSidebarPolicyTest > collapsed pill, legacy blur snapshot, and LiveTV inset avoid layout jank and main-thread stalls FAILED
      java.lang.AssertionError at FastSidebarPolicyTest.kt:64
  ```
- **Fix Applied**: Reworded the comment in `LegacySidebarBlurSnapshot.kt` to describe software canvas capture without duplicating the forbidden API literal.
- **Prevention**: When writing source-text policy tests, either strip comments or avoid writing the exact forbidden API token inside explanatory comments in the inspected file.
- **Status**: Fixed

---

## [2026-12-26 10:42] - Rapid multi-key D-pad burst collapsed to +1 step in `O(1)` focus handler

- **Type**: Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt:515, 650`, `app/src/main/java/com/nuvio/tv/MainActivity.kt:2065, 2860`
- **Agent**: Antigravity
- **Root Cause**: Explicit `O(1)` `onPreviewKeyEvent` focus handlers read `railController.currentFocusedCategory` / `focusedDrawerIndexState.intValue` and called `FocusRequester.requestFocus()` without updating the tracked focus index synchronously; when multiple key events arrived before `onFocusChanged` dispatched, subsequent keys computed the same `currentIdx + 1`.
- **Error Message**:
  ```
  Visual verification on Mi Box 4 (192.168.7.142):
  Sending `input keyevent 20 20 20 20 20 20 20` from item #1 moved only 1 step to item #2.
  ```
- **Fix Applied**: Updated `railController.currentFocusedCategory` (Settings Rail & Horizon TopBar) and `focusedDrawerIndexState.intValue` (Modern & Legacy Sidebar) synchronously immediately before calling `requestFocus()`.
- **Prevention**: Any `onPreviewKeyEvent` handler using tracked index/category for `O(1)` focus jumps MUST mutate the tracked cursor synchronously before calling `requestFocus()`, and must be visually verified with multi-key bursts on real hardware.
- **Status**: Fixed

---
