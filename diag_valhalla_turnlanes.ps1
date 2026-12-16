$ErrorActionPreference = "Stop"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# Проспект Карла Маркса — от центра к западу (там В OSM ТОЧНО есть turn:lanes)
$locations = @(
    @{ lat = 45.0432; lon = 41.9400 },   # запад
    @{ lat = 45.0432; lon = 41.9550 },   # середина
    @{ lat = 45.0432; lon = 41.9700 },   # центр
    @{ lat = 45.0432; lon = 41.9850 }    # восток
)

$body = @{
    locations = $locations
    costing = "auto"
    directions_options = @{ units = "kilometers"; language = "ru-RU"; verbose = $true }
} | ConvertTo-Json -Depth 10 -Compress

Write-Host "POST https://valhalla1.openstreetmap.de/route" -ForegroundColor Cyan
$r = Invoke-WebRequest "https://valhalla1.openstreetmap.de/route" -Method POST `
    -Body $body -ContentType "application/json" -TimeoutSec 60

$raw = Join-Path $OutDir "valhalla_raw_karla_marksa.json"
$r.Content | Set-Content $raw -Encoding UTF8
Write-Host "Raw JSON: $raw ($([math]::Round($r.RawContentLength/1KB,1)) КБ)" -ForegroundColor Green

$j = $r.Content | ConvertFrom-Json
$leg = $j.trip.legs[0]

Write-Host ""
Write-Host "═══ СТРУКТУРА ПЕРВОГО МАНЁВРА ═══" -ForegroundColor Yellow
$m0 = $leg.maneuvers[0]
$m0.PSObject.Properties | ForEach-Object {
    $val = $_.Value
    if ($null -eq $val) { $val = "<null>" }
    elseif ($val -is [array]) { $val = "[" + $val.Count + " items]" }
    elseif ($val -is [PSCustomObject]) { $val = "{obj}" }
    Write-Host ("  {0,-25} = {1}" -f $_.Name, $val)
}

Write-Host ""
Write-Host "═══ ПОИСК turn_lanes ВО ВСЁМ ОТВЕТЕ ═══" -ForegroundColor Yellow
$json = $r.Content
$count = ([regex]::Matches($json, '"turn_lanes"')).Count
Write-Host "  Вхождений 'turn_lanes' в сыром JSON: $count" -ForegroundColor $(if ($count -gt 0) { "Green" } else { "Red" })

$count2 = ([regex]::Matches($json, '"lanes"')).Count
Write-Host "  Вхождений 'lanes' (любое): $count2" -ForegroundColor $(if ($count2 -gt 0) { "Green" } else { "Red" })

Write-Host ""
Write-Host "═══ МАНЁВРЫ НА КАРЛА МАРКСА ═══" -ForegroundColor Yellow
$i = 0
foreach ($m in $leg.maneuvers) {
    $i++
    $street = if ($m.street_names) { ($m.street_names -join " / ") } else { "—" }
    $tl = $m.turn_lanes
    $hasTl = ($null -ne $tl -and @($tl).Count -gt 0)
    $tlStr = if ($hasTl) { (($tl | ForEach-Object { ($_.indications -join "/") }) -join " | ") } else { "" }
    $hasKey = $m.PSObject.Properties.Name -contains "turn_lanes"
    $hasVal = if ($hasKey) { if ($null -eq $tl) { "null" } else { "arr[$(@($tl).Count)]" } } else { "<no key>" }
    $col = if ($hasTl) { "Green" } else { "Gray" }
    Write-Host ("  #{0,-2} {1,-40} turn_lanes={2,-10} {3}" -f $i, $street.Substring(0, [Math]::Min(40, $street.Length)), $hasVal, $tlStr) -ForegroundColor $col
}

Write-Host ""
Write-Host "═══ ВЕРДИКТ ═══" -ForegroundColor Cyan
if ($count -gt 0) {
    Write-Host "  ✅ Valhalla ОТДАЁТ turn_lanes. В OSM разметка есть." -ForegroundColor Green
    Write-Host "     Значит твой bbox 44.94-45.15 / 41.85-42.10 — пригород БЕЗ разметки." -ForegroundColor Yellow
    Write-Host "     Нужен bbox ЦЕНТРА: 45.00-45.08 / 41.93-42.02" -ForegroundColor Yellow
} else {
    Write-Host "  ❌ Valhalla НЕ отдаёт turn_lanes на Карла Маркса." -ForegroundColor Red
    Write-Host "     Либо (а) FOSSGIS отключил это поле," -ForegroundColor Yellow
    Write-Host "     либо (б) в OSM реально нет разметки на этом участке." -ForegroundColor Yellow
    Write-Host ""
    Write-Host "  Проверь OSM напрямую в браузере:" -ForegroundColor Cyan
    Write-Host "    https://www.openstreetmap.org/?mlat=45.0432&mlon=41.9550&zoom=19" -ForegroundColor White
    Write-Host "  Открой правой кнопкой на way → 'View all tags' → ищи 'turn:lanes'" -ForegroundColor White
}
