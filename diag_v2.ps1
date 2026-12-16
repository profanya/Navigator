$ErrorActionPreference = "Continue"

function Get-TurnLanesCount([string]$routeBody) {
    $r = Invoke-WebRequest "https://valhalla1.openstreetmap.de/route" -Method POST `
        -Body $routeBody -ContentType "application/json" -TimeoutSec 60
    return ([regex]::Matches($r.Content, '"turn_lanes"')).Count
}

# ═══ ТЕСТ 1: FOSSGIS на Берлине (Unter den Linden — там turn:lanes в OSM 100%) ═══
Write-Host "═══ ТЕСТ 1: FOSSGIS на Берлине (эталон) ═══" -ForegroundColor Cyan
$berlinBody = @{
    locations = @(
        @{ lat = 52.5163; lon = 13.3777 },
        @{ lat = 52.5170; lon = 13.3887 }
    )
    costing = "auto"
    directions_options = @{ units = "kilometers"; language = "en-US"; verbose = $true }
} | ConvertTo-Json -Depth 10 -Compress

try {
    $cnt = Get-TurnLanesCount $berlinBody
    if ($cnt -gt 0) {
        Write-Host "  ✅ turn_lanes вхождений: $cnt" -ForegroundColor Green
        Write-Host "     FOSSGIS отдаёт turn_lanes. Значит проблема в OSM Ставрополя — там нет разметки." -ForegroundColor Green
        $fossgisOk = $true
    } else {
        Write-Host "  ❌ turn_lanes вхождений: 0" -ForegroundColor Red
        Write-Host "     FOSSGIS НЕ отдаёт turn_lanes даже в Берлине." -ForegroundColor Red
        Write-Host "     → FOSSGIS отключил это поле в конфиге." -ForegroundColor Yellow
        $fossgisOk = $false
    }
} catch { Write-Host "  FAIL: $($_.Exception.Message)" -ForegroundColor Red; $fossgisOk = $false }

# ═══ ТЕСТ 2: OSM API — прямой bbox вокруг Карла Маркса в Ставрополе ═══
Write-Host ""
Write-Host "═══ ТЕСТ 2: OSM API — bbox центра Ставрополя ═══" -ForegroundColor Cyan
# bbox: 41.970-41.980 / 45.042-45.045 — кусок Карла Маркса в центре
$osmUrl = "https://api.openstreetmap.org/api/0.6/map.json?bbox=41.970,45.042,41.980,45.045"
try {
    $r = Invoke-WebRequest $osmUrl -TimeoutSec 30
    Write-Host "  HTTP $($r.StatusCode)  $([math]::Round($r.RawContentLength/1KB,1)) КБ" -ForegroundColor Green
    $j = $r.Content | ConvertFrom-Json
    $ways = @($j.elements | Where-Object { $_.type -eq "way" })
    $waysWithLanes = @($ways | Where-Object {
        $_.tags -and ($_.tags.PSObject.Properties.Name -contains "turn:lanes" -or
                      $_.tags.PSObject.Properties.Name -contains "turn:lanes:forward" -or
                      $_.tags.PSObject.Properties.Name -contains "turn:lanes:backward")
    })
    Write-Host "  Way в bbox:        $($ways.Count)"
    Write-Host "  С turn:lanes:      $($waysWithLanes.Count)" -ForegroundColor $(if ($waysWithLanes.Count -gt 0) { "Green" } else { "Red" })
    if ($waysWithLanes.Count -gt 0) {
        Write-Host ""
        $waysWithLanes | Select-Object -First 5 | ForEach-Object {
            $name = if ($_.tags.name) { $_.tags.name } else { "(без имени)" }
            $tl = if ($_.tags."turn:lanes") { $_.tags."turn:lanes" }
            elseif ($_.tags."turn:lanes:forward") { "fwd: " + $_.tags."turn:lanes:forward" }
            else { "bwd: " + $_.tags."turn:lanes:backward" }
            Write-Host ("    way/{0}  {1,-30}  {2}" -f $_.id, $name.Substring(0, [Math]::Min(30, $name.Length)), $tl) -ForegroundColor DarkGray
        }
        $osmHasLanes = $true
    } else {
        Write-Host "  → В этом bbox реально НЕТ way с turn:lanes" -ForegroundColor Yellow
        $osmHasLanes = $false
    }
} catch {
    Write-Host "  FAIL: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "  (OSM API может быть заблокирован в РФ — не критично)" -ForegroundColor DarkGray
    $osmHasLanes = $null
}

# ═══ ВЕРДИКТ ═══
Write-Host ""
Write-Host "═══ ВЕРДИКТ ═══" -ForegroundColor Yellow
if ($fossgisOk -and $osmHasLanes -eq $true) {
    Write-Host "  🎯 FOSSGIS работает, OSM данные ЕСТЬ." -ForegroundColor Green
    Write-Host "     Твой bbox 44.94-45.15 / 41.85-42.10 — пригород без разметки." -ForegroundColor Yellow
    Write-Host "     Используй bbox ЦЕНТРА: 45.00-45.08 / 41.93-42.02" -ForegroundColor Yellow
}
elseif ($fossgisOk -and $osmHasLanes -eq $false) {
    Write-Host "  ⚠️  FOSSGIS отдаёт, но в OSM на Карла Маркса turn:lanes нет." -ForegroundColor Yellow
    Write-Host "     → Данных нет. Нужно рисовать в OSM или искать другие улицы." -ForegroundColor Yellow
}
elseif (-not $fossgisOk) {
    Write-Host "  ❌ FOSSGIS НЕ отдаёт turn_lanes даже в Берлине." -ForegroundColor Red
    Write-Host "     → FOSSGIS отключил поле в конфиге." -ForegroundColor Yellow
    Write-Host "     Решение: ЛОКАЛЬНЫЙ Valhalla в Docker (без зависимости от FOSSGIS)." -ForegroundColor Cyan
}
