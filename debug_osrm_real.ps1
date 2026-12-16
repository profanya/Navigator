$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$UA = "NavigatorApp/2.0 (Android; contact: nav.tester.2026@gmail.com)"

# Маршрут по Карла Маркса
$fromLat = 45.0432; $fromLon = 41.9400
$toLat   = 45.0432; $toLon   = 41.9850

$osrmUrl = "https://router.project-osrm.org/route/v1/driving/$fromLon,$fromLat;$toLon,$toLat" +
           "?overview=false&geometries=geojson&steps=true&alternatives=false&annotations=true"

$raw = Join-Path $OutDir "osrm_raw_debug.json"
Write-Host "POST $osrmUrl" -ForegroundColor Cyan
$r = Invoke-WebRequest $osrmUrl -UserAgent $UA -TimeoutSec 30
$r.Content | Set-Content $raw -Encoding UTF8
Write-Host "Raw JSON: $raw ($([math]::Round($r.RawContentLength/1KB,1))KB)" -ForegroundColor Green

# ═══ 1. Поиск "lanes" во всём JSON ═══
Write-Host ""
Write-Host "═══ 1. Поиск 'lanes' в сыром JSON ═══" -ForegroundColor Yellow
$json = $r.Content
$cnt_lanes = ([regex]::Matches($json, '"lanes"')).Count
$cnt_turn  = ([regex]::Matches($json, '"turn_lanes"')).Count
$cnt_ix    = ([regex]::Matches($json, '"intersections"')).Count
Write-Host "  Вхождений 'lanes':       $cnt_lanes" -ForegroundColor $(if ($cnt_lanes -gt 0) { "Green" } else { "Red" })
Write-Host "  Вхождений 'turn_lanes':  $cnt_turn" -ForegroundColor $(if ($cnt_turn -gt 0) { "Green" } else { "Red" })
Write-Host "  Вхождений 'intersections': $cnt_ix" -ForegroundColor $(if ($cnt_ix -gt 0) { "Green" } else { "Red" })

# ═══ 2. Структура первого шага ═══
Write-Host ""
Write-Host "═══ 2. Структура первого шага ═══" -ForegroundColor Yellow
$j = $r.Content | ConvertFrom-Json
$step0 = $j.routes[0].legs[0].steps[0]
Write-Host "  Keys шага: $($step0.PSObject.Properties.Name -join ', ')" -ForegroundColor Gray
Write-Host ""
Write-Host "  intersection[0] keys: $($step0.intersections[0].PSObject.Properties.Name -join ', ')" -ForegroundColor Gray
$hasLanes = $step0.intersections[0].PSObject.Properties.Name -contains "lanes"
Write-Host "  intersection[0].lanes присутствует: $hasLanes" -ForegroundColor $(if ($hasLanes) { "Green" } else { "Red" })
if ($hasLanes) {
    $l = $step0.intersections[0].lanes
    if ($null -eq $l) { Write-Host "    → null" -ForegroundColor Red }
    elseif (@($l).Count -eq 0) { Write-Host "    → пустой массив" -ForegroundColor Red }
    else {
        Write-Host "    → массив [$(@($l).Count)]" -ForegroundColor Green
        $l | ForEach-Object {
            Write-Host "       valid=$($_.valid) indications=$($_.indications -join ',')" -ForegroundColor Green
        }
    }
}

# ═══ 3. Пройти по ВСЕМ шагам и собрать какие поля есть в intersections ═══
Write-Host ""
Write-Host "═══ 3. Все шаги маршрута — есть ли lanes хоть где-то ═══" -ForegroundColor Yellow
$steps = $j.routes[0].legs[0].steps
$i = 0
$anyLanes = $false
$allIxKeys = [System.Collections.Generic.HashSet[string]]::new()
foreach ($s in $steps) {
    $i++
    $name = if ($s.name) { $s.name } else { "(без имени)" }
    $type = $s.maneuver.type
    $mod = $s.maneuver.modifier
    $mStr = "$type" + $(if ($mod) { " $mod" } else { "" })
    $ixCount = if ($s.intersections) { @($s.intersections).Count } else { 0 }
    $lanesCount = 0
    $laneStr = ""
    if ($ixCount -gt 0) {
        foreach ($ix in $s.intersections) {
            foreach ($k in $ix.PSObject.Properties.Name) { [void]$allIxKeys.Add($k) }
            if ($ix.PSObject.Properties.Name -contains "lanes" -and $null -ne $ix.lanes) {
                $l = @($ix.lanes)
                if ($l.Count -gt 0) {
                    $lanesCount += $l.Count
                    $laneStr = (@($l | ForEach-Object { ($_.indications -join "/") }) -join " | ")
                    $anyLanes = $true
                }
            }
        }
    }
    $col = if ($lanesCount -gt 0) { "Green" } else { "Gray" }
    Write-Host ("  #{0,-2} {1,-35} {2,-15} ix={3,-2} lanes={4,-2} {5}" -f $i, $name.Substring(0,[Math]::Min(35,$name.Length)), $mStr, $ixCount, $lanesCount, $laneStr) -ForegroundColor $col
}

Write-Host ""
Write-Host "  Все ключи, встречающиеся в intersections: $($allIxKeys -join ', ')" -ForegroundColor Cyan

# ═══ 4. Тест известной улицы с полосами — найти way с turn:lanes через france ═══
Write-Host ""
Write-Host "═══ 4. Тест с известной разметкой (через france) ═══" -ForegroundColor Yellow
Write-Host "  Ждём 30 сек — фrance rate limit..." -ForegroundColor DarkGray
Start-Sleep -Seconds 30

$q = "[out:json][timeout:30];way[`"turn:lanes`"](45.00,41.93,45.08,42.02);out 5 geom;"
$of = [System.IO.Path]::GetTempFileName()
$curl = (& curl.exe -4 -sS -m 60 -A $UA -X POST --data-urlencode "data=$q" -o $of -w "%{http_code}" `
    "https://overpass.openstreetmap.fr/api/interpreter" 2>&1) -join " "
$code = if ($curl -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
Write-Host "  france HTTP $code" -ForegroundColor $(if ($code -eq "200") { "Green" } else { "Red" })

if ($code -eq "200" -and (Get-Item $of).Length -gt 100) {
    $fr = Get-Content $of -Raw -Encoding UTF8 | ConvertFrom-Json
    $els = @($fr.elements)
    Write-Host "  Ways с turn:lanes в центре: $($els.Count)" -ForegroundColor Green

    if ($els.Count -gt 0) {
        # Взять первую way и её крайние точки → построить маршрут между ними через OSRM
        $w = $els[0]
        $name = if ($w.tags.name) { $w.tags.name } else { "(без имени)" }
        $tl = $w.tags.'turn:lanes'
        if (-not $tl) { $tl = $w.tags.'turn:lanes:forward' }
        if (-not $tl) { $tl = $w.tags.'turn:lanes:backward' }
        Write-Host "  Первая way: '$name' с turn:lanes='$tl'" -ForegroundColor Cyan

        if ($w.geometry -and @($w.geometry).Count -ge 2) {
            $p1 = $w.geometry[0]
            $p2 = $w.geometry[-1]
            Write-Host "  Строю OSRM маршрут через неё: ($($p1.lat),$($p1.lon)) → ($($p2.lat),$($p2.lon))" -ForegroundColor DarkGray

            $url2 = "https://router.project-osrm.org/route/v1/driving/$($p1.lon),$($p1.lat);$($p2.lon),$($p2.lat)?overview=false&steps=true&annotations=true"
            try {
                $r2 = Invoke-WebRequest $url2 -UserAgent $UA -TimeoutSec 30
                $j2 = $r2.Content | ConvertFrom-Json
                $found = $false
                foreach ($s in $j2.routes[0].legs[0].steps) {
                    if ($s.intersections) {
                        foreach ($ix in $s.intersections) {
                            if ($ix.PSObject.Properties.Name -contains "lanes" -and $null -ne $ix.lanes -and @($ix.lanes).Count -gt 0) {
                                $found = $true
                                $ln = @($ix.lanes | ForEach-Object { ($_.indications -join "/") }) -join " | "
                                Write-Host "  ✅ OSRM вернул lanes: $ln" -ForegroundColor Green
                            }
                        }
                    }
                }
                if (-not $found) {
                    Write-Host "  ❌ OSRM всё равно не вернул lanes, хотя в OSM они есть ($($name): $tl)" -ForegroundColor Red
                    Write-Host "  → ПРОБЛЕМА В OSRM public: не отдаёт turn_lanes в intersections" -ForegroundColor Yellow
                }
            } catch {
                Write-Host "  OSRM fail: $($_.Exception.Message)" -ForegroundColor Red
            }
        }
    }
} else {
    $err = if ((Test-Path $of) -and (Get-Item $of).Length -gt 0 -and (Get-Item $of).Length -lt 2000) {
        (Get-Content $of -Raw -Encoding UTF8) -replace "`r?`n"," "
    } else { "" }
    Write-Host "  france fail: $err" -ForegroundColor Red
    Write-Host "  (если 403 — смени email в UA или подожди 5-10 мин)" -ForegroundColor Yellow
}
Remove-Item $of -ErrorAction SilentlyContinue

# ═══ 5. ВЕРДИКТ ═══
Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  ВЕРДИКТ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
if ($cnt_lanes -gt 0 -or $anyLanes) {
    Write-Host "  ✅ OSRM public ОТДАЁТ lanes. Проблема — этот маршрут проходит по дорогам без turn:lanes в OSM." -ForegroundColor Green
} else {
    Write-Host "  ❌ OSRM public НЕ отдаёт lanes для этого маршрута." -ForegroundColor Red
    Write-Host "     Смотри раздел 4 — если там подтверждение, то OSRM public не экспонирует turn_lanes вообще" -ForegroundColor Yellow
}
