$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$UA = "NavigatorApp/2.0 (Android; contact: your-email@example.com)"

# Маршрут через Карла Маркса (там точно есть разметка в OSM)
$fromLat = 45.0432; $fromLon = 41.9400   # запад
$toLat   = 45.0432; $toLon   = 41.9850   # восток

# ═══════════════════════════════════════════════════════════════════
# ИСТОЧНИК 1: OSRM (тот же вызов, что в RoutingEngine.tryOne)
# ═══════════════════════════════════════════════════════════════════
Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  ИСТОЧНИК 1: OSRM (как в приложении)" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  URL: router.project-osrm.org/route/v1/driving/..." -ForegroundColor DarkGray

# Точно как в tryOne():
$osrmUrl = "https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat" +
           "?overview=full&geometries=geojson&steps=true&alternatives=true&annotations=true&continue_straight=false"
$of = [System.IO.Path]::GetTempFileName()
$sw = [System.Diagnostics.Stopwatch]::StartNew()
$code = (& curl.exe -4 -sS -m 30 -A $UA -o $of -w "%{http_code}" $osrmUrl 2>&1) -join " "
$sw.Stop()
$code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
$size = if ((Test-Path $of) -and ((Get-Item $of).Length -gt 0)) { (Get-Item $of).Length } else { 0 }
Write-Host "  HTTP $code  $($sw.ElapsedMilliseconds)ms  $([math]::Round($size/1KB,1))KB" -ForegroundColor $(if ($code -eq "200") { "Green" } else { "Red" })

$osrmStepsWithLanes = 0
$osrmTotalSteps = 0
$osrmRows = New-Object System.Collections.Generic.List[object]

if ($code -eq "200" -and $size -gt 100) {
    $j = Get-Content $of -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($j.code -ne "Ok") {
        Write-Host "  OSRM code=$($j.code) — не построил маршрут" -ForegroundColor Red
    } else {
        $route = $j.routes[0]
        $steps = $route.legs[0].steps
        $osrmTotalSteps = @($steps).Count
        Write-Host "  Маршрут: $([math]::Round($route.distance/1000,2)) км, $([math]::Round($route.duration/60,1)) мин, $osrmTotalSteps шагов" -ForegroundColor Gray
        Write-Host ""

        # Парсим ровно как parseLanes() в RoutingEngine.kt
        foreach ($s in $steps) {
            $ix = $s.intersections
            $lanes = $null
            if ($ix -and @($ix).Count -gt 0) {
                $lanes = $ix[0].lanes
            }
            $hasLanes = ($null -ne $lanes -and @($lanes).Count -gt 0)
            $laneStr = ""
            $laneCount = 0
            if ($hasLanes) {
                $laneCount = @($lanes).Count
                $laneStr = (@($lanes | ForEach-Object {
                    if ($_.indications) { ($_.indications -join "/") } else { "(empty)" }
                }) -join " | ")
                $osrmStepsWithLanes++
            }
            $name = if ($s.name) { $s.name } else { "" }
            $instr = if ($s.maneuver.type) {
                "$($s.maneuver.type)" + $(if ($s.maneuver.modifier) { " $($s.maneuver.modifier)" } else { "" })
            } else { "" }
            $osrmRows.Add([PSCustomObject]@{
                Step        = $osrmRows.Count + 1
                Street      = $name
                Maneuver    = $instr
                HasLanes    = $hasLanes
                LaneCount   = $laneCount
                Lanes       = $laneStr
            })
        }

        Write-Host "── Шаги с полосами из OSRM ──" -ForegroundColor $(if ($osrmStepsWithLanes -gt 0) { "Green" } else { "Yellow" })
        if ($osrmStepsWithLanes -gt 0) {
            $osrmRows | Where-Object { $_.HasLanes } | ForEach-Object {
                Write-Host ("  #{0,-2} {1,-35} {2}" -f $_.Step, $_.Street.Substring(0,[Math]::Min(35,$_.Street.Length)), $_.Lanes) -ForegroundColor Green
            }
        } else {
            Write-Host "  ❌ OSRM НЕ отдал lanes ни для одного шага" -ForegroundColor Red
            Write-Host "  (это ответ на вопрос «что показывает приложение прямо сейчас»)" -ForegroundColor DarkGray
        }
    }
}
Remove-Item $of -ErrorAction SilentlyContinue

# ═══════════════════════════════════════════════════════════════════
# ИСТОЧНИК 2: Overpass france (как в OverpassEnricher.enrich)
# ═══════════════════════════════════════════════════════════════════
Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  ИСТОЧНИК 2: Overpass france (enrich)" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  URL: overpass.openstreetmap.fr/api/interpreter" -ForegroundColor DarkGray

$bbox = "45.0380,41.9350,45.0480,41.9900"   # вокруг Карла Маркса
$q = "[out:json][timeout:30];" +
     "(way[`"turn:lanes`"]($bbox);" +
     "way[`"turn:lanes:forward`"]($bbox);" +
     "way[`"turn:lanes:backward`"]($bbox););" +
     "out body geom;"

$of = [System.IO.Path]::GetTempFileName()
$sw = [System.Diagnostics.Stopwatch]::StartNew()
$code = (& curl.exe -4 -sS -m 60 -A $UA -X POST --data-urlencode "data=$q" -o $of -w "%{http_code}" `
    "https://overpass.openstreetmap.fr/api/interpreter" 2>&1) -join " "
$sw.Stop()
$code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
$size = if ((Test-Path $of) -and ((Get-Item $of).Length -gt 0)) { (Get-Item $of).Length } else { 0 }
Write-Host "  HTTP $code  $($sw.ElapsedMilliseconds)ms  $([math]::Round($size/1KB,1))KB" -ForegroundColor $(if ($code -eq "200") { "Green" } else { "Red" })

$overpassWays = 0
if ($code -eq "200" -and $size -gt 100) {
    $j = Get-Content $of -Raw -Encoding UTF8 | ConvertFrom-Json
    $els = @($j.elements)
    $overpassWays = $els.Count
    Write-Host "  Way с turn:lanes в bbox: $overpassWays" -ForegroundColor $(if ($overpassWays -gt 0) { "Green" } else { "Red" })

    if ($overpassWays -gt 0) {
        Write-Host ""
        Write-Host "── Ways с разметкой (первые 10) ──" -ForegroundColor Green
        $els | Select-Object -First 10 | ForEach-Object {
            $tags = $_.tags
            $name = if ($tags.name) { $tags.name } else { "(без имени)" }
            $tl = if ($tags.'turn:lanes') { $tags.'turn:lanes' }
                  elseif ($tags.'turn:lanes:forward') { "fwd:" + $tags.'turn:lanes:forward' }
                  else { "bwd:" + $tags.'turn:lanes:backward' }
            Write-Host ("  way/{0}  {1,-35} {2}" -f $_.id, $name.Substring(0,[Math]::Min(35,$name.Length)), $tl) -ForegroundColor Gray
        }
    }
}
Remove-Item $of -ErrorAction SilentlyContinue

# ═══════════════════════════════════════════════════════════════════
# ИТОГ: что реально получит приложение на этом маршруте
# ═══════════════════════════════════════════════════════════════════
Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  ЧТО ПОКАЖЕТ ПРИЛОЖЕНИЕ НА ЭТОМ МАРШРУТЕ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  OSRM lanes:              $osrmStepsWithLanes / $osrmTotalSteps шагов" -ForegroundColor $(if ($osrmStepsWithLanes -gt 0) { "Green" } else { "Red" })
Write-Host "  Overpass (france):       $overpassWays way с turn:lanes" -ForegroundColor $(if ($overpassWays -gt 0) { "Green" } else { "Red" })
Write-Host ""

if ($osrmStepsWithLanes -gt 0) {
    Write-Host "  ✅ OSRM отдаёт полосы — приложение их УЖЕ показывает" -ForegroundColor Green
    Write-Host "     (RoutingEngine.parseLanes → step.lanes → LanesRow в UI)" -ForegroundColor DarkGray
}
elseif ($overpassWays -gt 0) {
    Write-Host "  ⚠️  OSRM полосы НЕ отдаёт, но france Overpass их видит." -ForegroundColor Yellow
    Write-Host "     → приложение должно показать их ЧЕРЕЗ OverpassEnricher.enrich()" -ForegroundColor DarkGray
    Write-Host "     → если в UI пусто — значит enrich не вызывается или кэш не отработал" -ForegroundColor DarkGray
}
else {
    Write-Host "  ❌ Ни OSRM, ни Overpass не видят разметки на этом маршруте." -ForegroundColor Red
    Write-Host "     → на этой улице в OSM реально нет turn:lanes" -ForegroundColor DarkGray
}

# ═══ CSV с шагами OSRM ═══
if ($osrmRows.Count -gt 0) {
    $csv = Join-Path $OutDir "osrm_steps_karla_marksa.csv"
    $osrmRows | Export-Csv -Path $csv -Encoding UTF8
    Write-Host ""
    Write-Host "  Детали по шагам: $csv" -ForegroundColor Cyan
}
