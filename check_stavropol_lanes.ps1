$ErrorActionPreference = "Stop"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$S = 44.94; $W = 41.85; $N = 45.15; $E = 42.10
$Bbox = "$S,$W,$N,$E"

$hw = 'motorway|trunk|primary|secondary|tertiary|residential|unclassified|living_street|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link'
$q1 = '[out:json][timeout:600];' + "`n" +
      'way["highway"~"^(' + $hw + ')$"](' + $Bbox + ');' + "`n" +
      'out body;'

$q2 = '[out:json][timeout:600];' + "`n" +
      '(' + "`n" +
      'way["turn:lanes"](' + $Bbox + ');' + "`n" +
      'way["turn:lanes:forward"](' + $Bbox + ');' + "`n" +
      'way["turn:lanes:backward"](' + $Bbox + ');' + "`n" +
      ');' + "`n" +
      'out body;'

$Servers = @(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter"
)

function Post-Overpass([string]$Q, [string]$Cache, [string]$Label) {
    if ((Test-Path $Cache) -and (Get-Item $Cache).Length -gt 500) {
        Write-Host "  [cache] $Cache" -ForegroundColor DarkGray
        return (Get-Content $Cache -Raw -Encoding UTF8 | ConvertFrom-Json)
    }
    foreach ($srv in $Servers) {
        try {
            Write-Host "  POST -> $srv" -ForegroundColor DarkGray
            $r = Invoke-WebRequest -Uri $srv -Method Post `
                -Body @{ data = $Q } `
                -ContentType "application/x-www-form-urlencoded" `
                -TimeoutSec 600 -UseBasicParsing
            if ($r.StatusCode -eq 200 -and $r.Content.Length -gt 100) {
                $r.Content | Set-Content $Cache -Encoding UTF8 -NoNewline
                return ($r.Content | ConvertFrom-Json)
            }
        } catch { Write-Host "  x $srv : $($_.Exception.Message)" -ForegroundColor Yellow }
    }
    throw "All Overpass servers failed for $Label"
}

$t0 = Get-Date
Write-Host "ПОКРЫТИЕ ПОЛОСАМИ — СТАВРОПОЛЬ  bbox=$Bbox" -ForegroundColor Cyan

Write-Host "`n=== 1/3. Дороги ===" -ForegroundColor Cyan
$roads = Post-Overpass $q1 (Join-Path $OutDir "roads_raw.json") "roads"
$roadEls = @($roads.elements)
Write-Host "  Дорог: $($roadEls.Count)" -ForegroundColor Green
Start-Sleep -Milliseconds 500

Write-Host "`n=== 2/3. Дороги с turn:lanes ===" -ForegroundColor Cyan
$lanes = Post-Overpass $q2 (Join-Path $OutDir "lanes_raw.json") "lanes"
$waysWithLanes = [System.Collections.Generic.HashSet[long]]::new()
foreach ($w in @($lanes.elements)) { [void]$waysWithLanes.Add([long]$w.id) }
Write-Host "  С полосами: $($waysWithLanes.Count)" -ForegroundColor Green

Write-Host "`n=== 3/3. Граф дорог ===" -ForegroundColor Cyan
$nodeDegree = [System.Collections.Generic.Dictionary[long,int]]::new()
$nodeWays   = [System.Collections.Generic.Dictionary[long,System.Collections.Generic.HashSet[long]]]::new()

$i = 0
foreach ($w in $roadEls) {
    $i++
    if (($i % 3000) -eq 0) { Write-Host "  ...$i / $($roadEls.Count)" -ForegroundColor DarkGray }
    $wid = [long]$w.id
    $nodes = @($w.nodes)
    if ($nodes.Count -lt 2) { continue }
    foreach ($n in $nodes) {
        $nid = [long]$n
        if (-not $nodeDegree.ContainsKey($nid)) { $nodeDegree[$nid] = 0 }
        if (-not $nodeWays.ContainsKey($nid)) {
            $nodeWays[$nid] = [System.Collections.Generic.HashSet[long]]::new()
        }
        [void]$nodeWays[$nid].Add($wid)
    }
    for ($k = 0; $k -lt $nodes.Count - 1; $k++) {
        $nodeDegree[[long]$nodes[$k]]++
        $nodeDegree[[long]$nodes[$k+1]]++
    }
}
Write-Host "  Уникальных узлов: $($nodeDegree.Count)" -ForegroundColor Green

$ixNodeIds = [System.Collections.Generic.List[long]]::new()
foreach ($kv in $nodeDegree.GetEnumerator()) {
    if ($kv.Value -ge 3) { $ixNodeIds.Add($kv.Key) }
}
Write-Host "  Перекрёстков (degree >= 3): $($ixNodeIds.Count)" -ForegroundColor Green

Write-Host "  Загрузка координат..." -ForegroundColor DarkGray
$nodeCoords = [System.Collections.Generic.Dictionary[long,System.Tuple[double,double]]]::new()
$chunkSize = 800
$chunks = [int][math]::Ceiling([double]$ixNodeIds.Count / $chunkSize)
for ($ci = 0; $ci -lt $chunks; $ci++) {
    $start = $ci * $chunkSize
    $end = [math]::Min($start + $chunkSize - 1, $ixNodeIds.Count - 1)
    $idSlice = New-Object System.Collections.Generic.List[string]
    for ($z = $start; $z -le $end; $z++) { $idSlice.Add([string]$ixNodeIds[$z]) }
    $idList = $idSlice -join ","
    $q3 = '[out:json][timeout:120];node(id:' + $idList + ');out body;'
    try {
        Write-Host "    chunk $($ci+1)/$chunks ($($end-$start+1) ids)" -ForegroundColor DarkGray
        $r = Invoke-WebRequest -Uri $Servers[0] -Method Post `
            -Body @{ data = $q3 } `
            -ContentType "application/x-www-form-urlencoded" `
            -TimeoutSec 120 -UseBasicParsing
        $j = $r.Content | ConvertFrom-Json
        foreach ($n in @($j.elements)) {
            if ($n.type -eq "node" -and $null -ne $n.lat) {
                $nodeCoords[[long]$n.id] = [System.Tuple]::Create([double]$n.lat, [double]$n.lon)
            }
        }
    } catch { Write-Host "    x chunk $($ci+1): $($_.Exception.Message)" -ForegroundColor Yellow }
    Start-Sleep -Milliseconds 400
}
Write-Host "  Координат: $($nodeCoords.Count) / $($ixNodeIds.Count)" -ForegroundColor Green

Write-Host "  Анализ..." -ForegroundColor DarkGray
$rows = [System.Collections.Generic.List[object]]::new()
foreach ($nid in $ixNodeIds) {
    $lat = $null; $lon = $null
    if ($nodeCoords.ContainsKey($nid)) {
        $c = $nodeCoords[$nid]
        $lat = [math]::Round($c.Item1, 6)
        $lon = [math]::Round($c.Item2, 6)
    }
    if ($nodeWays.ContainsKey($nid)) { $wids = $nodeWays[$nid] } else { $wids = @() }
    $totalW = @($wids).Count
    $withLanes = 0
    foreach ($wid in $wids) { if ($waysWithLanes.Contains([long]$wid)) { $withLanes++ } }
    $state = "NONE"
    if ($withLanes -gt 0 -and $withLanes -eq $totalW) { $state = "FULL" }
    elseif ($withLanes -gt 0) { $state = "PARTIAL" }
    $pct = 0
    if ($totalW -gt 0) { $pct = [math]::Round($withLanes * 100.0 / $totalW, 0) }
    $rows.Add([PSCustomObject]@{
        NodeId        = $nid
        Lat           = $lat
        Lon           = $lon
        Degree        = $nodeDegree[$nid]
        WaysAtIx      = $totalW
        WaysWithLanes = $withLanes
        CoveragePct   = $pct
        State         = $state
        OSM_Link      = "https://www.openstreetmap.org/node/$nid"
    })
}

$csv = Join-Path $OutDir "intersections_lanes.csv"
$rows | Export-Csv -Path $csv -Encoding UTF8

$total = $rows.Count
$full = @($rows | Where-Object { $_.State -eq "FULL" }).Count
$partial = @($rows | Where-Object { $_.State -eq "PARTIAL" }).Count
$none = @($rows | Where-Object { $_.State -eq "NONE" }).Count
$pctFull = if ($total -gt 0) { [math]::Round($full * 100.0 / $total, 1) } else { 0 }
$pctPart = if ($total -gt 0) { [math]::Round($partial * 100.0 / $total, 1) } else { 0 }
$pctNone = if ($total -gt 0) { [math]::Round($none * 100.0 / $total, 1) } else { 0 }
$dt = (Get-Date) - $t0

Write-Host ""
Write-Host "═══ ИТОГИ — СТАВРОПОЛЬ ═══" -ForegroundColor Yellow
Write-Host "  Перекрёстков:         $total"
Write-Host "  ПОЛНОСТЬЮ:            $full ($pctFull%)" -ForegroundColor Green
Write-Host "  ЧАСТИЧНО:             $partial ($pctPart%)" -ForegroundColor Yellow
Write-Host "  БЕЗ полос:            $none ($pctNone%)" -ForegroundColor Red
Write-Host "  Дорог с turn:lanes:   $($waysWithLanes.Count)"
Write-Host "  Время:                $([math]::Round($dt.TotalSeconds,1)) с" -ForegroundColor DarkGray
Write-Host "  CSV:                  $csv" -ForegroundColor Cyan
Write-Host ""

$top = @($rows | Where-Object { $_.State -eq "NONE" -and $_.Degree -ge 4 } | Sort-Object Degree -Descending | Select-Object -First 15)
if ($top.Count -gt 0) {
    Write-Host "═══ ТОП-15 крупных (degree >= 4) БЕЗ полос ═══" -ForegroundColor Red
    $top | Format-Table Lat, Lon, Degree, WaysAtIx, OSM_Link -AutoSize | Out-String | Write-Host
    $topCsv = Join-Path $OutDir "top_uncovered.csv"
    $top | Export-Csv -Path $topCsv -Encoding UTF8
}

try { Start-Process $csv } catch {}
