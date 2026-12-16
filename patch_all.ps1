$ErrorActionPreference = "Continue"
$enc = New-Object System.Text.UTF8Encoding $false
$app = "D:\Apps\NavigatorSetup\Navigator\app\src\main\java\org\example\navigator"
$ok = @(); $fail = @()
function NL([string]$s) { if ($s.Contains("`r`n")) { "`r`n" } else { "`n" } }

# ═══ 1. OverpassEnricher.kt ═══
$p = "$app\data\OverpassEnricher.kt"
$c = [IO.File]::ReadAllText($p, $enc); $nl = NL $c

# 1a. enrichFromCacheOnly
$anchor = '    suspend fun enrichAll(routes: List<RouteResult>): List<RouteResult> = withContext(Dispatchers.IO) {'
if ($c.Contains($anchor) -and -not $c.Contains('enrichFromCacheOnly')) {
    $m = (@(
        '    /** Cache-only enrich. Never touches network. */',
        '    suspend fun enrichFromCacheOnly(route: RouteResult): RouteResult? = withContext(Dispatchers.IO) {',
        '        try {',
        '            if (route.points.size < 2) return@withContext null',
        '            if (route.steps.isNotEmpty() && route.steps.all { it.lanes.isNotEmpty() }) return@withContext route',
        '            val minLat = route.points.minOf { it.lat } - 0.001',
        '            val maxLat = route.points.maxOf { it.lat } + 0.001',
        '            val minLon = route.points.minOf { it.lon } - 0.001',
        '            val maxLon = route.points.maxOf { it.lon } + 0.001',
        '            val cached = org.example.navigator.data.offline.LanesCache.queryByBBox(minLat, minLon, maxLat, maxLon)',
        '            if (cached.isEmpty()) return@withContext null',
        '            val usable = cached.filter { w -> parseTurnLanes(w.turnLanes.ifBlank { w.turnFwd.ifBlank { w.turnBwd } }).isNotEmpty() }',
        '            if (usable.isEmpty()) return@withContext null',
        '            var filled = 0',
        '            val steps = route.steps.map { st ->',
        '                if (st.lanes.isNotEmpty()) { filled++; return@map st }',
        '                val best = usable',
        '                    .map { w -> w to haversine(st.point.lat, st.point.lon, (w.minLat + w.maxLat) / 2.0, (w.minLon + w.maxLon) / 2.0) }',
        '                    .filter { it.second < 600.0 }',
        '                    .minByOrNull { it.second }',
        '                if (best == null) return@map st',
        '                val tl = best.first.turnLanes.ifBlank { best.first.turnFwd.ifBlank { best.first.turnBwd } }',
        '                val lanes = parseTurnLanes(tl)',
        '                if (lanes.isNotEmpty()) { filled++; st.copy(lanes = lanes) } else st',
        '            }',
        '            if (filled == 0) return@withContext null',
        '            android.util.Log.d("Overpass", "CACHE-ONLY: $filled/${steps.size} in ${usable.size} ways")',
        '            route.copy(steps = steps)',
        '        } catch (e: Throwable) { null }',
        '    }',
        '', ''
    ) -join $nl)
    $c = $c.Replace($anchor, $m + $anchor); $ok += "enrichFromCacheOnly"
} else { $fail += "enrichFromCacheOnly" }

# 1b. parseLanes: drop lanes=N synthesis
$startA = '    private fun parseLanes(tags: JSONObject): List<LaneInfo> {'
$endA   = '    private fun parseTurnLanes(tl: String): List<LaneInfo> {'
$si = $c.IndexOf($startA); $ei = $c.IndexOf($endA, [Math]::Max(0,$si))
if ($si -ge 0 -and $ei -gt $si) {
    $newPL = (@(
        '    private fun parseLanes(tags: JSONObject): List<LaneInfo> {',
        '        val turn = tags.optString("turn:lanes", "")',
        '            .ifBlank { tags.optString("turn:lanes:forward", "") }',
        '            .ifBlank { tags.optString("turn:lanes:backward", "") }',
        '        if (turn.isBlank()) return emptyList()',
        '        return parseTurnLanes(turn)',
        '    }'
    ) -join $nl)
    $c = $c.Substring(0, $si) + $newPL + $nl + $nl + $c.Substring($ei); $ok += "parseLanes real-only"
} else { $fail += "parseLanes" }

# 1c. parseTurnLanes: fail-closed + delete synthesizeLanesFor (glued to _estLen)
$startB = '    private fun parseTurnLanes(tl: String): List<LaneInfo> {'
$endB   = '}private fun _estLen'
$si = $c.IndexOf($startB); $ei = $c.IndexOf($endB, [Math]::Max(0,$si))
if ($si -ge 0 -and $ei -gt $si) {
    $newPTL = (@(
        '    private fun parseTurnLanes(tl: String): List<LaneInfo> {',
        '        if (tl.isBlank()) return emptyList()',
        '        val result = mutableListOf<LaneInfo>()',
        '        for (part in tl.split("|")) {',
        '            val raw = part.trim()',
        '            if (raw.isBlank() || raw == "none") {',
        '                result.add(LaneInfo(true, listOf("straight")))',
        '                continue',
        '            }',
        '            if (raw == "nan") return emptyList()',
        '            val ind = raw.split(";").mapNotNull { r ->',
        '                when (r.trim().lowercase()) {',
        '                    "left" -> "left"',
        '                    "slight_left", "slight left" -> "slight left"',
        '                    "sharp_left", "sharp left" -> "sharp left"',
        '                    "right" -> "right"',
        '                    "slight_right", "slight right" -> "slight right"',
        '                    "sharp_right", "sharp right" -> "sharp right"',
        '                    "through", "straight" -> "straight"',
        '                    "reverse", "uturn", "u_turn" -> "uturn"',
        '                    "merge_to_left", "merge_left" -> "slight left"',
        '                    "merge_to_right", "merge_right" -> "slight right"',
        '                    else -> null',
        '                }',
        '            }',
        '            if (ind.isEmpty()) return emptyList()',
        '            result.add(LaneInfo(true, ind))',
        '        }',
        '        return result',
        '    }'
    ) -join $nl)
    $c = $c.Substring(0, $si) + $newPTL + $nl + $nl + '    ' + $c.Substring($ei + 1); $ok += "parseTurnLanes fail-closed"
} else { $fail += "parseTurnLanes" }

# 1d. delete synthesizeLanesOffline
$si = $c.IndexOf('    private fun synthesizeLanesOffline(')
$ei = $c.IndexOf('    private fun findBestWay(', [Math]::Max(0,$si))
if ($si -ge 0 -and $ei -gt $si) {
    $c = $c.Substring(0, $si) + $c.Substring($ei); $ok += "synthesizeLanesOffline removed"
} else { $fail += "synthesizeLanesOffline" }
[IO.File]::WriteAllText($p, $c, $enc)

# ═══ 2. RoutingEngine.kt ═══
$p = "$app\data\RoutingEngine.kt"; $c = [IO.File]::ReadAllText($p, $enc); $nl = NL $c
$start = '    private fun parseLanes(intersections: JSONArray?): List<LaneInfo> {'
$end   = '    private fun buildInstruction(step: JSONObject): String {'
$si = $c.IndexOf($start); $ei = $c.IndexOf($end, [Math]::Max(0,$si))
if ($si -ge 0 -and $ei -gt $si) {
    $new = (@(
        '    private fun parseLanes(intersections: JSONArray?): List<LaneInfo> {',
        '        if (intersections == null || intersections.length() == 0) return emptyList()',
        '        val lanesArr = intersections.getJSONObject(0).optJSONArray("lanes") ?: return emptyList()',
        '        if (lanesArr.length() == 0) return emptyList()',
        '        val result = mutableListOf<LaneInfo>()',
        '        for (i in 0 until lanesArr.length()) {',
        '            val l = lanesArr.getJSONObject(i)',
        '            val ind = l.optJSONArray("indications") ?: return emptyList()',
        '            if (ind.length() == 0) return emptyList()',
        '            val indications = (0 until ind.length()).map { ind.getString(it) }',
        '            result.add(LaneInfo(l.optBoolean("valid", true), indications))',
        '        }',
        '        return result',
        '    }'
    ) -join $nl)
    $c = $c.Substring(0, $si) + $new + $nl + $nl + $c.Substring($ei); $ok += "RoutingEngine.parseLanes fail-closed"
} else { $fail += "RoutingEngine.parseLanes" }
[IO.File]::WriteAllText($p, $c, $enc)

# ═══ 3. LanesRow.kt ═══
$p = "$app\ui\nav\LanesRow.kt"; $c = [IO.File]::ReadAllText($p, $enc); $nl = NL $c
$anchor = '    if (lanes.isEmpty()) return'
if ($c.Contains($anchor) -and -not $c.Contains('indications.isEmpty() })) return')) {
    $c = $c.Replace($anchor, $anchor + $nl + '    if (lanes.any { it.indications.isEmpty() }) return')
    $ok += "LanesRow guard"
} else { $fail += "LanesRow" }
[IO.File]::WriteAllText($p, $c, $enc)

# ═══ 4. MainActivity.kt ═══
$p = "$app\MainActivity.kt"; $c = [IO.File]::ReadAllText($p, $enc); $nl = NL $c

# 4a. prewarm on start
$anchor = '        try { handleExternalIntent(intent) } catch (_: Throwable) {}'
if ($c.Contains($anchor) -and -not $c.Contains('PRE-WARM')) {
    $pw = (@(
        '',
        '        // PRE-WARM: cache lanes around last known location',
        '        try {',
        '            val _pl = getSharedPreferences("last_location", MODE_PRIVATE)',
        '            val _pLat = _pl.getFloat("lat", 0f).toDouble()',
        '            val _pLon = _pl.getFloat("lon", 0f).toDouble()',
        '            if (_pLat != 0.0 && _pLon != 0.0) {',
        '                lifecycleScope.launch(Dispatchers.IO) {',
        '                    try {',
        '                        org.example.navigator.data.offline.LanesPrefetcher.downloadRegion(',
        '                            applicationContext, _pLat - 0.08, _pLon - 0.08, _pLat + 0.08, _pLon + 0.08, grid = 3',
        '                        ) { _, _ -> }',
        '                    } catch (_: Throwable) {}',
        '                }',
        '            }',
        '        } catch (_: Throwable) {}'
    ) -join $nl)
    $c = $c.Replace($anchor, $anchor + $nl + $pw); $ok += "MainActivity prewarm"
} else { $fail += "MainActivity prewarm" }

# 4b. startRoute - instant
$old = '                    val real = results[0]' + $nl + '                    navState.alternatives = results.map { org.example.navigator.data.LanesOverride.applyTo(it) }'
if ($c.Contains($old)) {
    $new = '                    val real = try { withTimeoutOrNull(300L) { org.example.navigator.data.OverpassEnricher.enrichFromCacheOnly(results[0]) } } catch (_: Throwable) { null } ?: results[0]' + $nl + '                    navState.alternatives = results.map { org.example.navigator.data.LanesOverride.applyTo(it) }'
    $c = $c.Replace($old, $new); $ok += "startRoute instant"
} else { $fail += "startRoute" }

# 4c. preview - instant
$old2 = '                        val msg = buildString {'
if ($c.Contains($old2) -and -not $c.Contains('val instantRoutes')) {
    $ins = '                        val instantRoutes = try { withTimeoutOrNull(400L) { results.map { r -> org.example.navigator.data.OverpassEnricher.enrichFromCacheOnly(r) ?: r } } } catch (_: Throwable) { null } ?: results' + $nl
    $c = $c.Replace($old2, $ins + $old2); $ok += "preview instant"
} else { $fail += "preview instant" }

# 4d. preview publish uses instantRoutes
$old3 = 'NavBus.publishRoutePreview(results, lat, lon, name)'
if ($c.Contains($old3)) {
    $c = $c.Replace($old3, 'NavBus.publishRoutePreview(instantRoutes, lat, lon, name)'); $ok += "preview publish instant"
} else { $fail += "preview publish" }

[IO.File]::WriteAllText($p, $c, $enc)

# ═══ REPORT ═══
Write-Host ""; Write-Host "=== PATCH SUMMARY ===" -ForegroundColor Cyan
$ok | ForEach-Object { Write-Host "  OK  $_" -ForegroundColor Green }
$fail | ForEach-Object { Write-Host "  FAIL $_" -ForegroundColor Red }
if ($fail.Count -gt 0) { Write-Host "Aborting build." -ForegroundColor Red; return }

# ═══ BUILD ═══
Set-Location "D:\Apps\NavigatorSetup\Navigator"
Write-Host "=== Building ===" -ForegroundColor Cyan
& .\gradlew.bat assembleDebug
if ($LASTEXITCODE -ne 0) { Write-Host "BUILD FAILED" -ForegroundColor Red; return }

$apk = "D:\Apps\NavigatorSetup\Navigator\app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apk)) { Write-Host "APK missing" -ForegroundColor Red; return }

# ═══ INSTALL ═══
Write-Host "=== Installing ===" -ForegroundColor Cyan
$dev = (& adb devices 2>&1) -join "`n"
if ($dev -notmatch "device\s") { Write-Host "No ADB device. Enable USB debugging." -ForegroundColor Red; return }
& adb install -r $apk
if ($LASTEXITCODE -ne 0) { Write-Host "ADB install failed" -ForegroundColor Red; return }
& adb shell am start -n org.example.navigator/.MainActivity
Write-Host ""
Write-Host "=== DONE ===" -ForegroundColor Green
