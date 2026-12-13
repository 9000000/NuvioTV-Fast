# Diff Budget Gate for NuvioTV-Fast Minimal-Touch Fork
$ErrorActionPreference = "Stop"

$base = "upstream/dev"
$deletedSrc = @(git diff --name-only --diff-filter=D "$base...HEAD" -- app/src/)
$otherLocaleStrings = @(git diff --name-only "$base...HEAD" -- "app/src/main/res/values-*/strings.xml" | Where-Object { $_ -ne "app/src/main/res/values-vi/strings.xml" })
$modFiles = @(git diff --name-only --diff-filter=M "$base...HEAD")

Write-Host "=== DIFF BUDGET REPORT ($base...HEAD) ==="
Write-Host "Deleted files under app/src/: $($deletedSrc.Count) (Budget: 0)"
Write-Host "Modified non-VI locale strings.xml: $($otherLocaleStrings.Count) (Budget: 0)"
Write-Host "Total modified upstream files (M): $($modFiles.Count)"

$hotspots = @(
    @{ Path = "app/build.gradle.kts"; Max = 10 },
    @{ Path = "app/proguard-rules.pro"; Max = 0 },
    @{ Path = "compose_stability_config.conf"; Max = 0 },
    @{ Path = "app/src/main/res/values/ids.xml"; Max = 0 },
    @{ Path = "app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt"; Max = 40 },
    @{ Path = "app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt"; Max = 0 },
    @{ Path = "app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt"; Max = 0 }
)

$failed = $false
if ($deletedSrc.Count -gt 0) { Write-Host "FAIL: Deleted upstream source files:" -ForegroundColor Red; $deletedSrc | Write-Host; $failed = $true }
if ($otherLocaleStrings.Count -gt 0) { Write-Host "FAIL: Modified non-VI locale strings:" -ForegroundColor Red; $otherLocaleStrings | Write-Host; $failed = $true }

foreach ($h in $hotspots) {
    $stat = git diff --numstat "$base...HEAD" -- $h.Path
    $total = 0
    if ($stat) {
        $p = $stat -split "`t"
        $total = [int]$p[0] + [int]$p[1]
    }
    $ok = $total -le $h.Max
    $tag = if ($ok) { "OK  " } else { "WARN" }
    Write-Host ("[{0}] {1,-75} {2,4} / {3,4} lines" -f $tag, $h.Path, $total, $h.Max)
    if (-not $ok) { $failed = $true }
}

if ($failed) { exit 1 } else { Write-Host "DIFF BUDGET GATE PASSED!" -ForegroundColor Green }
