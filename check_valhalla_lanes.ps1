$ErrorActionPreference = "Stop"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$S=44.94; $W=41.85; $N=45.15; $E=42.10
$Nx=5; $Ny=5
$MAXPERREQ = 10

function Decode-Polyline6([string]$encoded) {
    $coords = New-Object System.Collections.Generic.List[object]
    $index = 0; $lat = 0; $lon = 0
    while ($index -lt $encoded.Length) {
        $shift = 0; $result = 0
        do {
            $b = [int][char]$encoded[$index] - 63
            $index++
            $result = $result -bor (($b -band 0x1f) -shl $shift)
            $shift += 5
        } while ($b -ge 0x20)
        $dLat = if (($result -band 1) -ne 0) { -bnot ($result -shr 1) } else { $result -shr 1 }
        $lat += $dLat
        $shift = 0; $result = 0
        do {
            $b = [int][char]$encoded[$index] - 63
            $index++
            $result = $result -bor (($b -band 0x1f) -shl $shift)
            $shift += 5
        } while ($b -ge 0x20)
        $dLon = if (($result -band 1) -ne 0) { -bnot ($result -shr 1) } else { $result -shr 1 }
        $lon += $dLon
        $coords.Add([PSCustomObject]@{ lat = $lat / 1e6; lon = $lon / 1e6 })
    }
    return ,$coords
}

# Сетка
$pts = New-Object System.Collections.Generic.List[object]
for ($i=0; $i -lt $Ny; $i++) {
    $row = @(0..($Nx-1)); if ($i % 2 -eq 1) { [array]::Reverse($row) }
    foreach ($j in $row) {
        $pts.Add(@{
            lat = [math]::Round($S + ($N-$S) * $i / ($Ny-1), 6)
            lon = [math]::Round($W + ($E-$W) * $j / ($Nx-1), 6)
        })
    }
}
Write-Host "Сетка: $($pts.Count) точек (лимит Valhalla: $MAXPERREQ)" -ForegroundColor Cyan

# Чанки
$chunks = New-Object System.Collections.Generic.List[object]
$start = 0
while ($start -lt $pts.Count) {
    $end = [math]::Min($start + $MAXPERREQ - 1, $pts.Count - 1)
    $chunks.Add($pts[$start..$end])
    if ($end -ge $pts.Count - 1) { break }
    $start = $end
}
Write-Host "Чанков: $($chunks.Count)" -ForegroundColor Cyan

$all = New-Object System.Collections.Generic.List[object]
$idx = 0
foreach ($slice in $chunks) {
    $idx++
    $locations = @($slice | ForEach-Object { @{ lat = [double]$_.lat; lon = [double]$_.lon } })
    $body = @{
        locations = $locations
        costing = "auto"
        directions_options = @{ units = "kilometers"; language = "ru-RU" }
    } | ConvertTo-Json -Depth 10 -Compress
    Write-Host "  [$idx/$($chunks.Count)] $($locations.Count) точек, $($body.Length) байт" -ForegroundColor DarkGray
    try {
        $sw = [System.Diagnostics.Stopwatch]::StartNew()
        $r = Invoke-WebRequest "https://valhalla1.openstreetmap.de/route" -Method POST `
            -Body $body -ContentType "application/json" -TimeoutSec 60
        $sw.Stop()
        Write-Host "     HTTP $($r.StatusCode)  $($sw.ElapsedMilliseconds) мс  $([math]::Round($r.RawContentLength/1KB,1)) КБ" -ForegroundColor Green
        $j = $r.Content | ConvertFrom-Json
        if (-not $j.trip) { Write-Host "     НЕТ trip: $($r.Content)" -ForegroundColor Yellow; continue }

        $legIdx = 0
        foreach ($leg in $j.trip.legs) {
            $legIdx++
            $shape = Decode-Polyline6 ([string]$leg.shape)
            $mIdx = 0
            foreach ($m in $leg.maneuvers) {
                $mIdx++

                # Координаты: сначала maneuver.location, иначе из shape[begin_shape_index]
                $lat = $null; $lon = $null
                if ($null -ne $m.location -and $null -ne $m.location.lat) {
                    $lat = [double]$m.location.lat
                    $lon = [double]$m.location.lon
                } else {
                    $si = if ($m.PSObject.Properties.Name -contains "begin_shape_index") { [int]$m.begin_shape_index } else { 0 }
                    if ($si -ge 0 -and $si -lt $shape.Count) {
                        $lat = $shape[$si].lat
                        $lon = $shape[$si].lon
                    }
                }

                # turn_lanes — может быть null
                $tl = $m.turn_lanes
                $hasLanes = ($null -ne $tl -and @($tl).Count -gt 0)
                $laneStr = if ($hasLanes) { (($tl | ForEach-Object { ($_.indications -join "/") }) -join " | ") } else { "" }
                $activeStr = if ($hasLanes) { (@($tl | Where-Object { $_.is_active }) | ForEach-Object { "Y" }) -join "" } else { "" }

                $street = if ($m.PSObject.Properties.Name -contains "street_names" -and $m.street_names) {
                    (@($m.street_names) -join " / ")
                } else { "" }

                $all.Add([PSCustomObject]@{
                    Chunk       = $idx
                    Leg         = $legIdx
                    MIdx        = $mIdx
                    Lat         = if ($null -ne $lat) { [math]::Round($lat, 6) } else { $null }
                    Lon         = if ($null -ne $lon) { [math]::Round($lon, 6) } else { $null }
                    Street      = $street
                    Instruction = [string]$m.instruction
                    HasLanes    = $hasLanes
                    LaneCount   = if ($hasLanes) { @($tl).Count } else { 0 }
                    Lanes       = $laneStr
                    ActiveFlags = $activeStr
                })
            }
        }
    } catch {
        $em = $_.Exception.Message
        Write-Host "     FAIL: $em" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 400
}

# Дедуп: по (Lat, Lon, Instruction) — убирает стыковые arrive/depart
$seen = [System.Collections.Generic.HashSet[string]]::new()
$rows = New-Object System.Collections.Generic.List[object]
foreach ($x in $all) {
    $key = "$($x.Lat)|$($x.Lon)|$($x.Instruction)"
    if ($seen.Add($key)) { $rows.Add($x) }
}

Write-Host ""
Write-Host "Манёвров: $($all.Count) -> после дедупа: $($rows.Count)" -ForegroundColor Cyan

$csv = Join-Path $OutDir "valhalla_lanes_stavropol.csv"
$rows | Export-Csv -Path $csv -Encoding UTF8

$total     = $rows.Count
$withLanes = @($rows | Where-Object { $_.HasLanes }).Count
$without   = $total - $withLanes
$pct       = if ($total -gt 0) { [math]::Round($withLanes*100.0/$total, 1) } else { 0 }

Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  VALHALLA — ПОЛОСЫ В СТАВРОПОЛЕ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  Всего манёвров:        $total"
Write-Host "  С turn_lanes:          $withLanes ($pct%)" -ForegroundColor Green
Write-Host "  БЕЗ turn_lanes:        $without" -ForegroundColor Red
Write-Host "  CSV:                   $csv" -ForegroundColor Cyan
Write-Host ""

if ($withLanes -gt 0) {
    Write-Host "── С ПОЛОСАМИ (перв. 20) ──" -ForegroundColor Cyan
    $rows | Where-Object { $_.HasLanes } | Select-Object -First 20 |
        Format-Table Lat, Lon, Street, LaneCount, Lanes -AutoSize | Out-String | Write-Host
}

if ($without -gt 0) {
    Write-Host "── БЕЗ ПОЛОС (перв. 15) ──" -ForegroundColor Yellow
    $rows | Where-Object { -not $_.HasLanes } | Select-Object -First 15 |
        Format-Table Lat, Lon, Street, Instruction -AutoSize | Out-String | Write-Host
}

# Диагностика первого манёвра
if ($rows.Count -gt 0) {
    Write-Host "── DEBUG: первый манёвр ──" -ForegroundColor DarkGray
    $rows[0] | Format-List | Out-String | Write-Host
}

try { Start-Process $csv } catch {}
