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
