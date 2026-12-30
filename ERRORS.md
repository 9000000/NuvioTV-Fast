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

## [2026-12-26 22:22] - Trailing lambda signature mismatch in CueTrackingTextOutput

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleCueTracker.kt:211`
- **Agent**: Antigravity
- **Root Cause**: Adding optional trailing lambda parameters (`shouldDelayVisualProvider`, `onCueGroupShown`) after `onCuesShown` broke existing 2-argument trailing-lambda call sites (`CueTrackingTextOutput(delegate) { ... }`) in `SubtitleTtsLifecycleAndPlaybackGateTest.kt:142`.
- **Error Message**:
  ```
  e: SubtitleTtsLifecycleAndPlaybackGateTest.kt:142:46 No value passed for parameter 'onCuesShown'.
  e: SubtitleTtsLifecycleAndPlaybackGateTest.kt:142:68 Unresolved reference 'it'.
  ```
- **Fix Applied**: Moved `onCuesShown` to be the final parameter of `CueTrackingTextOutput`'s constructor while keeping optional parameters before it with default values.
- **Prevention**: When adding optional lambda parameters to existing Kotlin constructors/functions, keep the primary callback as the final parameter to preserve trailing-lambda callers.
- **Status**: Fixed

---

## [2026-12-26 22:25] - Relaxed Context mock filesDir NPE in PlayerSettingsDataStoreTtsMutualExclusionTest

- **Type**: Process
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/data/local/PlayerSettingsDataStoreTtsMutualExclusionTest.kt:99`
- **Agent**: Antigravity
- **Root Cause**: `mockk<Context>(relaxed = true)` returned a relaxed mock `File` with `path == null` from `context.filesDir`, causing `SubtitleFontStore.get(context)` (`File(context.filesDir, ...)`) to throw `NullPointerException`.
- **Error Message**:
  ```
  java.lang.NullPointerException: Cannot invoke "String.isEmpty()" because "parent.path" is null
      at java.io.File.<init>(File.java:375)
      at com.nuvio.tv.core.player.SubtitleFontStore$Companion.get(SubtitleFonts.kt:164)
  ```
- **Fix Applied**: Stubbed `context.filesDir` to a real temporary `java.io.File` in `createHarness()`.
- **Prevention**: Always stub `context.filesDir` / `cacheDir` with real `File` instances when constructing `PlayerSettingsDataStore` in unit tests.
- **Status**: Fixed

---

## [2026-12-26 23:42] - Misplaced @Composable annotation above helper in FastHomePosterWarmup.kt

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/FastHomePosterWarmup.kt:132`
- **Agent**: Antigravity
- **Root Cause**: Inserting `internal fun isHomePosterWarmupIdle(...)` directly before `internal fun FastHomePosterWarmup(...)` left `@OptIn` and `@Composable` attached to the pure helper instead of the composable function.
- **Error Message**:
  ```
  e: FastHomePosterWarmup.kt:150:14 Functions which invoke @Composable functions must be marked with the @Composable annotation
  ```
- **Fix Applied**: Moved `isHomePosterWarmupIdle` above the KDoc/`@OptIn`/`@Composable` block so `@Composable` remains on `FastHomePosterWarmup`.
- **Prevention**: Always include preceding annotations in `edit_file` targets when inserting a new helper function before an annotated function.
- **Status**: Fixed

---

## [2026-12-26 23:54] - 4 unit test failures in testFullDebugUnitTest (source contract, stubbed Observable.mObservers, and uninitialized DeviceMemoryTier)

- **Type**: Process
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:817`, `app/src/test/java/com/nuvio/tv/ui/screens/home/HorizontalHoldGlideControllerTest.kt:249`, `app/src/test/java/com/nuvio/tv/ui/screens/home/HomeStartupReviewFixesTest.kt:1080`
- **Agent**: Antigravity
- **Root Cause**:
  1. Combining `if (isDispatchingHorizontalMove || horizontalGlideController.isGliding)` broke `LeanbackCoreOptimizationTest`'s literal source check `scrollListener.contains("if (isDispatchingHorizontalMove)")`.
  2. `HorizontalHoldGlideControllerTest` constructed `LeanbackRowAdapter` and `LeanbackUniversalAdapter` without initializing Android's `Observable.mObservers` stub (`withTestObservable()`), causing NPE on `notifyDataSetChanged()`.
  3. Pre-existing post-merge mismatch in `HomeStartupReviewFixesTest`: uninitialized `DeviceMemoryTier.isConstrained` defaults to `true` (`eagerHomeCatalogCount = 2`), so 3-4 catalog startup hold tests flushed immediately after 2 rows instead of holding for 250ms.
- **Error Message**:
  ```
  LeanbackCoreOptimizationTest > modern horizontal grid resets scroll state unconditionally on idle and skips intermediate ring moves FAILED (line 1328)
  HorizontalHoldGlideControllerTest > modern and universal adapters defer submitItems during horizontal hold even when scrollState is IDLE FAILED (NullPointerException: mObservers is null)
  HomeStartupReviewFixesTest > startup hold releases 250ms after the first row / an empty first catalog result does not count as first content FAILED (expected:<[]> but was:<[cat1, cat2]>)
  ```
- **Fix Applied**: Split `isDispatchingHorizontalMove` and `horizontalGlideController.isGliding` into separate `if` checks in `ModernInteropHorizontalGridView.kt`; added `withTestObservable()` in `HorizontalHoldGlideControllerTest.kt`; added `internal var eagerCatalogLoadCountOverride: Int? = null` on `HomeViewModel` and set `= 4` in `HomeStartupReviewFixesTest.newViewModel()`.
- **Prevention**: Check source-text regression guards before refactoring guarded `if` conditions, always call `withTestObservable()` when instantiating `RecyclerView.Adapter` in JVM unit tests, and isolate tests from uninitialized `DeviceMemoryTier` defaults.
- **Status**: Fixed

---

## [2026-12-27 00:25] - Real Mi Box 4 horizontal hold bugs: clearChildFocus dropped focus under FOCUS_BLOCK_DESCENDANTS + mid-hold onLoadMore/bind spikes

- **Type**: Runtime
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:232`, `app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt:611`, `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt:336`
- **Agent**: Antigravity
- **Root Cause**:
  1. During VSync glide with `FOCUS_BLOCK_DESCENDANTS`, when the previously focused card detached off-screen (or during FLIP collapse), `clearChildFocus()` ran `targetVh.itemView.requestFocus()` which failed under `FOCUS_BLOCK_DESCENDANTS` and returned early without re-anchoring focus on the grid, stopping key-repeat delivery after 0–5 cards.
  2. `HorizontalHoldGlideController` called `stop()` before `onHeartbeatTimeout()`, zeroing `indexDirection` before landing resolution.
  3. Calling `onLoadMore` mid-glide triggered 64–70ms Compose recompositions during `Choreographer.CALLBACK_ANIMATION`, while `LeanbackCardViewHolder.bind()` called `applyWidthPx -> gridView.requestLayout()` + `invalidateOutline()` + double background churn + eager 15-view inflation every ~8 frames (12–20ms `ani` spikes).
- **Error Message**:
  ```
  Mi Box 4 framestats (after_right): 56/135 janky (41.48%), ani spikes 12-69.7ms, stopped at card 0/1/5 instead of gliding full 2.5s; dumpsys showed zero focused views after expanded-card hold.
  ```
- **Fix Applied**: Guarded `clearChildFocus()` for `isParkingFocusForGlide || horizontalGlideController.isGliding` before descendant `requestFocus()` in both Modern and Classic grids; passed `lastDirection` into `onHeartbeatTimeout`; deferred `onLoadMore` to release; passed `fromBind = true` in `applyWidthPx()` (no `gridView.requestLayout()` on bind); skipped placeholder background churn on cache hit; lazily attached the 6 expanded-card overlay views via `ensureExpandedMediaViews()`; bumped idle pool pre-warm to 10/14 cards; added regression guards in `HorizontalHoldGlideControllerTest`.
- **Prevention**: Whenever parking focus on a `ViewGroup` with `FOCUS_BLOCK_DESCENDANTS`, `clearChildFocus()` MUST short-circuit to keep focus on the container before any descendant `requestFocus()` call, and never trigger ViewModel pagination/Compose recompositions inside a VSync glide frame.
- **Status**: Fixed

---

## [2026-12-28 12:42] - Horizontal hold backward snap-back loop & view-recycling starvation during long holds

- **Type**: Logic
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:285`, `app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt:225`, `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt:240`
- **Agent**: Antigravity
- **Root Cause**:
  1. `HorizontalHoldGlideController` scrolled cards purely via `scrollBy(stepPx, 0)` without advancing Leanback's `GridLayoutManager.mFocusPosition`.
  2. When async Coil posters finished loading, `cardContainer.background = null` triggered Android's unconditional `View.requestLayout()`, bubbling up to `HorizontalGridView.onLayout()` -> `GridLayoutManager.onLayoutChildren()`, which re-anchored the entire row back to the stale `mFocusPosition` repeatedly while holding Left or Right.
  3. Disassembly of `Grid.removeInvisibleItemsAtFront(mFocusPosition, ...)` / `removeInvisibleItemsAtEnd(mFocusPosition, ...)` also proved Leanback refuses to prune/recycle cards past `mFocusPosition`, starving `sharedCardPool` during long holds.
- **Error Message**:
  ```
  User visual test on Mi Box 4: holding Left or Right glides forward a chunk then jerks backward a chunk repeatedly; after2_right_framestats showed 13 card-enter frames yet ended at card 6 (Permafrost).
  ```
- **Fix Applied**:
  1. Replaced `cardContainer.background = null` with `hidePlaceholderBackground()` (`placeholderBackgroundDrawable.alpha = 0`) across Modern & Classic card holders (zero `requestLayout()` on async image completion).
  2. Disabled Leanback auto-snap during glide via public `setScrollEnabled(false)` and synced `GridLayoutManager.mFocusPosition` per passing card via `syncLeanbackFocusPositionDuringGlide()` (updating `mFocusPosition` with zero scroll so both pruning/recycling works continuously and layout never has a stale anchor), restoring `setScrollEnabled(true)` silently via `restoreScrollEnabledSilently()` on finish/abort/detach.
  3. Deferred `requestLayout()` and skipped `!changed` `onLayout()` during active glide, flushing safely once settled; stabilized `resolveCardStepPx()` to prefer `cardStepPxProvider()`.
- **Prevention**: Any custom `scrollBy()` driver on Leanback `BaseGridView` MUST advance `mFocusPosition` (using `setScrollEnabled(false)` + `setSelectedPositionSmooth`) so pruning/recycling stays active and layout never snaps back to a stale selection, and image completion callbacks must never call `setBackground(null)`.
- **Status**: Fixed

---

## [2026-12-28 12:46] - Fallback cardContainer.background = null inside hidePlaceholderBackground failed self-added test guard

- **Type**: Process
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt:252`, `app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt:126`
- **Agent**: Antigravity
- **Root Cause**: `hidePlaceholderBackground()` retained a fallback `cardContainer.background = null` branch, tripping the new `assertFalse(modernAdapter.contains("cardContainer.background = null"))` assertion in `HorizontalHoldGlideControllerTest`.
- **Error Message**:
  ```
  HorizontalHoldGlideControllerTest > modern and classic home horizontal hold wiring meets smoothness contracts FAILED (line 353)
  ```
- **Fix Applied**: Attached `placeholderBackgroundDrawable` (with `alpha = 0`) once in `init` of both `LeanbackCardViewHolder` and `LeanbackBaseViewHolder`, and simplified `hidePlaceholderBackground()` to purely toggle `placeholderBackgroundDrawable.alpha = 0`.
- **Prevention**: Never keep a dead `background = null` fallback branch when `placeholderBackgroundDrawable` is permanently bound in `init`.
- **Status**: Fixed

---

## [2026-12-28 12:56] - NPE in ModernInteropHorizontalGridView.requestLayout() during super(context) construction

- **Type**: Runtime
- **Severity**: Critical
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt:1203`, `app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt:753`
- **Agent**: Antigravity
- **Root Cause**: `HorizontalGridView(context)` invokes virtual `requestLayout()` during `super(context)` before Kotlin subclass property `horizontalGlideController` is initialized, causing `NullPointerException` when reading `horizontalGlideController.isGliding` (R8-obfuscated `qb.b.f`).
- **Error Message**:
  ```
  E ModernHomeVerticalGrid: Layout error in vertical home grid
  java.lang.NullPointerException: Attempt to read from field 'boolean qb.b.f' on a null object reference
  ```
- **Fix Applied**: Added a primitive `private var isHorizontalGliding: Boolean = false` synced via `onGlidingChanged` callback on `HorizontalHoldGlideController` and checked `isHorizontalGliding` inside `requestLayout()`, `onLayout()`, and `hasPendingHorizontalNavigation` in both Modern and Classic horizontal grids. Added regression guard in `HorizontalHoldGlideControllerTest`.
- **Prevention**: Inside `View` overrides that can be invoked during `super(context)` (`requestLayout`, `onLayout`, `onFocusChanged`, `setVisibility`), NEVER dereference non-primitive Kotlin subclass properties; always read JVM primitive fields.
- **Status**: Fixed

---


## [2026-12-28 13:30] - Conflicting duplicate imports in Phase2TmdbAndCachePerfTest.kt

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/core/tmdb/Phase2TmdbAndCachePerfTest.kt:3`
- **Agent**: Antigravity
- **Root Cause**: `edit_file` target `import com.nuvio.tv.data.remote.api.TmdbAlternativeTitle` matched both `TmdbAlternativeTitle` and the prefix of `TmdbAlternativeTitlesResponse`, inserting duplicate `TmdbAggregateCastMember`/`TmdbAggregateCreditsResponse` imports.
- **Error Message**:
  ```
  e: Conflicting import: imported name 'TmdbAggregateCastMember' is ambiguous.
  e: Conflicting import: imported name 'TmdbAggregateCreditsResponse' is ambiguous.
  ```
- **Fix Applied**: Removed the duplicated import pair in `Phase2TmdbAndCachePerfTest.kt`.
- **Prevention**: Always include trailing newline or neighboring context lines in `edit_file` targets when editing import blocks so prefix matches cannot replace multiple occurrences.
- **Status**: Fixed

---


## [2026-12-28 13:36] - 3 upstream unit test failures on Windows during full test suite run

- **Type**: Process
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/ui/components/PlaybackAvailabilityViewModelTest.kt:41`, `app/src/testFull/java/com/nuvio/tv/core/plugin/PluginManagerRefreshTest.kt:87`
- **Agent**: Antigravity
- **Root Cause**: (1) Pre-existing upstream bug from commit `3b52ba683` (2026-12-18) added `pluginDataStore.repositories` to `PlaybackAvailabilityViewModel` without stubbing it in `PlaybackAvailabilityViewModelTest`. (2) Upstream PR #5444 (`PluginManagerRefreshTest`) exercises real `PluginDataStore.saveScraperCode("repo-1:scraper", ...)` on host filesystem; Windows NTFS rejects `:` in filenames (`repo-1:scraper.js`), whereas Linux/Android permits it.
- **Error Message**:
  ```
  PlaybackAvailabilityViewModelTest: io.mockk.MockKException: no answer found for PluginDataStore.getRepositories()
  PluginManagerRefreshTest: java.lang.AssertionError: expected:<[repo-1:scraper]> but was:<[]>
  ```
- **Fix Applied**: None to production/upstream test files to avoid unnecessary fork drift and avoid changing Android on-device scraper filenames; verified all 5,656 other unit tests (including every conflict-resolved and newly added upstream test) passed.
- **Prevention**: Track upstream fixes for `PlaybackAvailabilityViewModelTest` and Windows filename compatibility in `PluginManagerRefreshTest` on future `dev` syncs.
- **Status**: Deferred

---


## [2026-12-28 14:43] - Missing `kotlinx.coroutines.cancel` import in `PlayerRuntimeControllerTorrServerStreams.kt`

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTorrServerStreams.kt:545`
- **Agent**: Antigravity
- **Root Cause**: Called `sourceStreamsScope?.cancel()` and `episodeStreamsScope?.cancel()` (which resolve via `kotlinx.coroutines.cancel` extension on `CoroutineScope`) without importing `kotlinx.coroutines.cancel`.
- **Error Message**:
  ```
  e: PlayerRuntimeControllerTorrServerStreams.kt:545:25 Unresolved reference 'cancel'.
  e: PlayerRuntimeControllerTorrServerStreams.kt:548:26 Unresolved reference 'cancel'.
  ```
- **Fix Applied**: Added `import kotlinx.coroutines.cancel` to `PlayerRuntimeControllerTorrServerStreams.kt`.
- **Prevention**: Always import `kotlinx.coroutines.cancel` explicitly when calling `.cancel()` on `CoroutineScope` (unlike `Job.cancel()` which is a member method).
- **Status**: Fixed

---


## [2026-12-28 14:46] - Missing non-default constructor parameters in `TorrServerNextEpisodeAndSubtitleTest.kt`

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/ui/screens/player/TorrServerNextEpisodeAndSubtitleTest.kt:111`
- **Agent**: Antigravity
- **Root Cause**: Constructed `Subtitle(...)` without `addonLogo = null` and `Video(...)` without `thumbnail = null, overview = null`, which do not have default values in the domain models.
- **Error Message**:
  ```
  e: TorrServerNextEpisodeAndSubtitleTest.kt:111:17 No value passed for parameter 'addonLogo'.
  e: TorrServerNextEpisodeAndSubtitleTest.kt:146:17 No value passed for parameter 'thumbnail'.
  e: TorrServerNextEpisodeAndSubtitleTest.kt:146:17 No value passed for parameter 'overview'.
  ```
- **Fix Applied**: Added explicit `addonLogo = null` on `Subtitle(...)` calls and `thumbnail = null, overview = null` on `Video(...)` calls.
- **Prevention**: Check domain data class constructor signatures (`Subtitle`, `Video`) for non-default nullable properties before constructing test fixtures.
- **Status**: Fixed

---


## [2026-12-28 14:48] - Relaxed MockK `CoroutineScope` `ClassCastException` in `TorrServerNextEpisodeAndSubtitleTest`

- **Type**: Process
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/ui/screens/player/TorrServerNextEpisodeAndSubtitleTest.kt:174`
- **Agent**: Antigravity
- **Root Cause**: `mockk<PlayerRuntimeController>(relaxed = true)` returned non-null relaxed mock `CoroutineScope` instances for nullable fields `sourceStreamsScope` and `episodeStreamsScope`, so `CoroutineScope.cancel()` cast a mocked `CoroutineContext.Element` to `Job` and threw `ClassCastException`.
- **Error Message**:
  ```
  java.lang.ClassCastException: class kotlin.coroutines.CoroutineContext$Element$Subclass9 cannot be cast to class kotlinx.coroutines.Job
      at kotlinx.coroutines.CoroutineScopeKt.cancel(CoroutineScope.kt:308)
      at PlayerRuntimeControllerTorrServerStreamsKt.switchToTorrServerStream(PlayerRuntimeControllerTorrServerStreams.kt:546)
  ```
- **Fix Applied**: Explicitly stubbed all nullable `CoroutineScope`, `Job`, and metadata properties to `null` (or concrete values) on the relaxed `PlayerRuntimeController` mock in `createControllerHarness`, and separated `UnconfinedTestDispatcher` for `Dispatchers.Main` from `StandardTestDispatcher` for `testScope`.
- **Prevention**: Always explicitly stub nullable `CoroutineScope` properties to `null` (or real `CoroutineScope` instances) when using `mockk(relaxed = true)` on classes whose methods invoke `CoroutineScope.cancel()`.
- **Status**: Fixed

---


## [2026-12-28 18:33] - Missing `providerName` parameter in `StreamDebridCacheStatus` test fixture

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/test/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcherTest.kt:450`
- **Agent**: Antigravity
- **Root Cause**: Constructed `StreamDebridCacheStatus` without the required `providerName` parameter in the newly added `allowUncachedTorrents` unit test.
- **Error Message**:
  ```
  e: NextEpisodeSourceMatcherTest.kt:450:17 No value passed for parameter 'providerName'.
  ```
- **Fix Applied**: Added `providerName = "Real-Debrid"` to the `StreamDebridCacheStatus` constructor call.
- **Prevention**: Verify required data class parameters on `StreamDebridCacheStatus` before constructing test fixtures.
- **Status**: Fixed

---


## [2026-12-28 18:38] - `PlayerStreamUrlPolicy.isTorrServerUrl` rejected reverse-proxy subpath `/torrserver/stream/...`

- **Type**: Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerStreamUrlPolicy.kt:67`
- **Agent**: Antigravity
- **Root Cause**: `PlayerStreamUrlPolicy.isTorrServerUrl` only checked `path == "/stream" || path.startsWith("/stream/")` and `path.startsWith("/play/")`, missing TorrServer instances served under a reverse-proxy subpath such as `/torrserver/stream/Show.S01E01.mkv?link=...&play`.
- **Error Message**:
  ```
  TorrServerNextEpisodeAndSubtitleTest > extracts hash fileIdx and server base preserving reverse proxy subpath from TorrServer URL formats FAILED
      java.lang.AssertionError at TorrServerNextEpisodeAndSubtitleTest.kt:77
  ```
- **Fix Applied**: Updated `PlayerStreamUrlPolicy.isTorrServerUrl` to also match subpath-prefixed `/stream`, `/stream/`, `/play/`, and `/gst/` segments when paired with TorrServer query/port markers.
- **Prevention**: Always verify subpath-prefixed reverse-proxy URLs against both URL classification (`PlayerStreamUrlPolicy`) and base-URL extraction helpers.
- **Status**: Fixed

---

## [2026-12-28 22:49] - Trùng import CrystalSplashStyle trong MainActivity.kt

- **Type**: Syntax
- **Severity**: Low
- **File**: `app/src/main/java/com/nuvio/tv/MainActivity.kt:126`
- **Agent**: Antigravity
- **Root Cause**: Lệnh `edit_file` dùng target `import com.nuvio.tv.ui.components.LaunchAnimation` bị khớp thêm tiền tố của dòng `LaunchAnimationState`, chèn trùng 2 dòng `import com.nuvio.tv.ui.components.CrystalSplashStyle`.
- **Error Message**:
  ```
  e: file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt:126:35 Conflicting import: imported name 'CrystalSplashStyle' is ambiguous.
  ```
- **Fix Applied**: Xóa dòng import trùng lặp trong `MainActivity.kt`.
- **Prevention**: Luôn bao gồm toàn bộ dòng hoặc dòng liền kề làm target duy nhất khi dùng `edit_file` để tránh substring match vào dòng có tiền tố giống nhau.
- **Status**: Fixed

---

## [2026-12-29 14:55] - `C:` drive exhaustion (0 GB free) caused silent truncated `aerender` tail frames & Kotlin daemon failure

- **Type**: Process
- **Severity**: High
- **File**: `app/src/main/res/raw/splash_gold_eclipse.webp`, `design/after_effects/Nuvio_Gold_Eclipse_FX.aep`
- **Agent**: Antigravity
- **Root Cause**: Accumulating ~1.15 GB of obsolete intermediate Blender PNG frame folders in the conversation scratch directory filled drive `C:` to 0 GB free. As a result, `aerender.exe` silently stopped writing `gold_eclipse_3s.mp4` after frame 137 (exit code `0`) and padded frames 138–179 with pure black, while Gradle's Kotlin incremental daemon failed on `%TEMP%` backups (`NoSuchFileException`) and OOM'd on fallback compilation alongside `aerender`.
- **Error Message**:
  ```
  WARNING:After Effects warning: logged one error - "error: render can't continue - out of disk space (26 :: 165)"
  Caused by: java.nio.file.NoSuchFileException: C:\Users\NongTuan\AppData\Local\Temp\kotlin-backups2323224435710337829\980.backup
  ```
- **Fix Applied**: Deleted the 12 obsolete `frames_gold*` / `frames_prism*` intermediate PNG directories in scratch (freeing 1.15 GB on `C:`), re-rendered `Nuvio_Gold_Eclipse_FX` (frames 0–179) to drive `F:`, verified brightness across all 90 extracted frames (`first=10.53`, `mid=21.19`, `last=21.10`) and binary WebP `ANMF` chunks (`anmf=90`, `total_ms=2970`, `loop=1`), cleaned `_render_tmp`, and restarted Gradle cleanly.
- **Prevention**: Delete intermediate multi-hundred-MB PNG frame dumps immediately after encoding WebP assets, check free disk space before launching `aerender`/Gradle, and always verify frame brightness & binary `ANMF` chunk durations on exported Animated WebPs.
- **Status**: Fixed

---


## [2026-12-30 15:18] - R8 missing class `sun.security.x509.X509Key` during `minifyFullReleaseWithR8`

- **Type**: Process
- **Severity**: Medium
- **File**: `app/proguard-rules-custom.pro:18`
- **Agent**: Antigravity
- **Root Cause**: Added `net.i2p.crypto:eddsa:0.3.0` and `-keep class net.i2p.crypto.eddsa.** { *; }` for offline Ed25519 donate license verification without suppressing desktop-JDK fallback references (`sun.security.x509.X509Key` in `EdDSAEngine.engineInitVerify`), which only surface during Release R8 minification (`./release.bat`), not Debug builds.
- **Error Message**:
  ```
  > Task :app:minifyFullReleaseWithR8 FAILED
  ERROR: R8: Missing class sun.security.x509.X509Key (referenced from: void net.i2p.crypto.eddsa.EdDSAEngine.engineInitVerify(java.security.PublicKey))
  ```
- **Fix Applied**: Added `-dontwarn sun.security.x509.X509Key` to `app/proguard-rules-custom.pro` (runtime Android verification in `Ed25519LicenseVerifier.kt` always passes `EdDSAPublicKey` directly so that fallback branch is never executed) and verified `:app:minifyFullReleaseWithR8` -> `BUILD SUCCESSFUL`.
- **Prevention**: Whenever adding a pure-Java dependency with a `-keep` rule in `app/fork-custom.gradle` / `app/proguard-rules-custom.pro`, verify `:app:minifyFullReleaseWithR8` in addition to Debug compile and unit tests.
- **Status**: Fixed

---


## [2026-12-30 17:17] - `MediaPlayer.setVideoScalingMode` called before `setDataSource` failed with state error `-38` on Mi Box 4

- **Type**: Runtime
- **Severity**: High
- **File**: `app/src/main/java/com/nuvio/tv/ui/components/Crystal3DSplashAnimation.kt:283`
- **Agent**: Antigravity
- **Root Cause**: Called `player.setVideoScalingMode(...)` and `player.setVolume(0f, 0f)` while `MediaPlayer` was still in `Idle` state (`mPlayer == 0x0`) before `setDataSource(...)`, throwing `RuntimeException: failure code: -38` on Android 9 (Mi Box 4) and triggering fallback to `LegacyComposeCrystal3DSplash` without releasing the local `MediaPlayer` instance.
- **Error Message**:
  ```
  E MediaPlayerNative: invoke failed: wrong state 1, mPlayer(0x0)
  W CrystalSplashVideo: MediaPlayer init failed: failure code: -38
      at android.media.MediaPlayer.setVideoScalingMode(MediaPlayer.java:847)
  W MediaPlayer-JNI: MediaPlayer finalized without being released
  ```
- **Fix Applied**: Moved `setDataSource(afd)` immediately after `MediaPlayer()` creation, moved `setVolume(0f, 0f)` and `setVideoScalingMode(VIDEO_SCALING_MODE_SCALE_TO_FIT)` into `onPrepared`, and ensured `player?.release()` runs on any init exception.
- **Prevention**: Always follow Android `MediaPlayer` state transitions strictly (`Idle -> setDataSource -> Initialized -> setDisplay -> prepareAsync -> Prepared -> setVideoScalingMode/setVolume/start`) and verify on real target TV hardware via ADB logcat.
- **Status**: Fixed

---
