$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$UA = "NavigatorLanesCheck/1.0 (personal OSM contributor; contact: your-email@example.com)"
$ENDPOINT = "https://overpass.openstreetmap.fr/api/interpreter"

# Bbox Ставрополя: центр + пригороды (админ. граница примерно)
$S=44.94; $W=41.85; $N=45.15; $E=42.10
$GRID = 3

function Post-Overpass([string]$Q, [string]$Cache, [string]$Label, [int]$Timeout=120) {
    if ((Test-Path $Cache) -and (Get-Item $Cache).Length -gt 500) {
        Write-Host "    [cache] $(Split-Path $Cache -Leaf)" -ForegroundColor DarkGray
        return (Get-Content $Cache -Raw -Encoding UTF8 | ConvertFrom-Json)
    }
    $of = [System.IO.Path]::GetTempFileName()
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $raw = (& curl.exe -4 -sS -m $Timeout --http1.1 -A $UA -X POST `
        --data-urlencode "data=$Q" -o $of -w "%{http_code}" $ENDPOINT 2>&1) -join " "
    $sw.Stop()
    $code = if ($raw -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
    if ($code -ne "200") {
        $err = if ((Test-Path $of) -and (Get-Item $of).Length -gt 0 -and (Get-Item $of).Length -lt 2000) {
            (Get-Content $of -Raw -Encoding UTF8) -replace "`r?`n", " "
        } else { $raw.Substring(0, [Math]::Min(120, $raw.Length)) }
        Remove-Item $of -ErrorAction SilentlyContinue
        throw "HTTP $code ($($sw.ElapsedMilliseconds)ms): $err"
    }
    $size = (Get-Item $of).Length
    if ($size -lt 100) {
        Remove-Item $of -ErrorAction SilentlyContinue
        throw "Response too small: $size bytes"
    }
    Copy-Item $of $Cache -Force
    $j = Get-Content $Cache -Raw -Encoding UTF8 | ConvertFrom-Json
    Remove-Item $of -ErrorAction SilentlyContinue
    Write-Host "    OK  $($sw.ElapsedMilliseconds)ms  $([math]::Round($size/1KB,1))KB" -ForegroundColor DarkGray
    return $j
}

# Сетка
$cells = @()
for ($i=0; $i -lt $GRID; $i++) {
    for ($j=0; $j -lt $GRID; $j++) {
        $cells += @{
            S = $S + ($N-$S) * $i / $GRID
            N = $S + ($N-$S) * ($i+1) / $GRID
            W = $W + ($E-$W) * $j / $GRID
            E = $W + ($E-$W) * ($j+1) / $GRID
        }
    }
}

$t0 = Get-Date
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  ВСЕ ПЕРЕКРЁСТКИ СТАВРОПОЛЯ  bbox=$S,$W,$N,$E  grid=$GRID" -ForegroundColor Cyan
Write-Host "  Endpoint: $ENDPOINT" -ForegroundColor DarkGray
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan

# ═══ 1. Все дороги ═══
Write-Host "`n=== 1/4. Дороги ($($cells.Count) ячеек) ===" -ForegroundColor Cyan
$hw = 'motorway|trunk|primary|secondary|tertiary|residential|unclassified|living_street|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link'
$allRoads = @()
$ci = 0
foreach ($c in $cells) {
    $ci++
    $bbox = "$($c.S),$($c.W),$($c.N),$($c.E)"
    $q = "[out:json][timeout:90];way[`"highway`"~`"^($hw)$`"]($bbox);out body;"
    $cache = Join-Path $OutDir ("roads_cell_{0:D2}.json" -f $ci)
    Write-Host "  [$ci/$($cells.Count)] bbox=$bbox"
    try {
        $r = Post-Overpass $q $cache "roads_$ci"
        $allRoads += @($r.elements)
        Write-Host "    way: $(@($r.elements).Count)" -ForegroundColor Gray
    } catch {
        Write-Host "    FAIL: $($_.Exception.Message)" -ForegroundColor Red
    }
    Start-Sleep -Seconds 1
}
Write-Host "  Всего way: $($allRoads.Count)" -ForegroundColor Green

# ═══ 2. Ways с turn:lanes ═══
Write-Host "`n=== 2/4. Дороги с turn:lanes ($($cells.Count) ячеек) ===" -ForegroundColor Cyan
$allLanes = @()
$ci = 0
foreach ($c in $cells) {
    $ci++
    $bbox = "$($c.S),$($c.W),$($c.N),$($c.E)"
    $q = "[out:json][timeout:60];(way[`"turn:lanes`"]($bbox);way[`"turn:lanes:forward`"]($bbox);way[`"turn:lanes:backward`"]($bbox););out body;"
    $cache = Join-Path $OutDir ("lanes_cell_{0:D2}.json" -f $ci)
    Write-Host "  [$ci/$($cells.Count)] bbox=$bbox"
    try {
        $r = Post-Overpass $q $cache "lanes_$ci"
        $allLanes += @($r.elements)
        Write-Host "    way: $(@($r.elements).Count)" -ForegroundColor Gray
    } catch {
        Write-Host "    FAIL: $($_.Exception.Message)" -ForegroundColor Red
    }
    Start-Sleep -Seconds 1
}
$lanesSet = [System.Collections.Generic.HashSet[long]]::new()
foreach ($w in $allLanes) { [void]$lanesSet.Add([long]$w.id) }
Write-Host "  Уникальных way с turn:lanes: $($lanesSet.Count)" -ForegroundColor Green

# ═══ 3. Граф ═══
Write-Host "`n=== 3/4. Граф дорог ===" -ForegroundColor Cyan
$nodeDegree = [System.Collections.Generic.Dictionary[long,int]]::new()
$nodeWays   = [System.Collections.Generic.Dictionary[long,System.Collections.Generic.HashSet[long]]]::new()

$i = 0
foreach ($w in $allRoads) {
    $i++
    if (($i % 2000) -eq 0) { Write-Host "  ...$i / $($allRoads.Count)" -ForegroundColor DarkGray }
    $wid = [long]$w.id
    $nds = @($w.nodes)
    if ($nds.Count -lt 2) { continue }
    foreach ($n in $nds) {
        $nid = [long]$n
        if (-not $nodeDegree.ContainsKey($nid)) { $nodeDegree[$nid] = 0 }
        if (-not $nodeWays.ContainsKey($nid)) {
            $nodeWays[$nid] = [System.Collections.Generic.HashSet[long]]::new()
        }
        [void]$nodeWays[$nid].Add($wid)
    }
    for ($k = 0; $k -lt $nds.Count - 1; $k++) {
        $nodeDegree[[long]$nds[$k]]++
        $nodeDegree[[long]$nds[$k+1]]++
    }
}

$ixIds = [System.Collections.Generic.List[long]]::new()
foreach ($kv in $nodeDegree.GetEnumerator()) {
    if ($kv.Value -ge 3) { $ixIds.Add($kv.Key) }
}
Write-Host "  Уникальных узлов: $($nodeDegree.Count)"
Write-Host "  Перекрёстков (degree >= 3): $($ixIds.Count)" -ForegroundColor Green

# ═══ 4. Координаты перекрёстков ═══
Write-Host "`n=== 4/4. Координаты ($($ixIds.Count) узлов) ===" -ForegroundColor Cyan
$nodeCoords = [System.Collections.Generic.Dictionary[long,System.Tuple[double,double]]]::new()
$CHUNK = 500
$totalChunks = [int][math]::Ceiling([double]$ixIds.Count / $CHUNK)
for ($ci=0; $ci -lt $totalChunks; $ci++) {
    $start = $ci * $CHUNK
    $end = [math]::Min($start + $CHUNK - 1, $ixIds.Count - 1)
    $slice = New-Object System.Collections.Generic.List[string]
    for ($z=$start; $z -le $end; $z++) { $slice.Add([string]$ixIds[$z]) }
    $ids = $slice -join ","
    $q = "[out:json][timeout:60];node(id:$ids);out body;"
    $cache = Join-Path $OutDir ("nodes_chunk_{0:D3}.json" -f $ci)
    Write-Host "  [$($ci+1)/$totalChunks] $($end-$start+1) узлов"
    try {
        $r = Post-Overpass $q $cache "nodes_$ci"
        foreach ($n in @($r.elements)) {
            if ($n.type -eq "node" -and $null -ne $n.lat) {
                $nodeCoords[[long]$n.id] = [System.Tuple]::Create([double]$n.lat, [double]$n.lon)
            }
        }
        Write-Host "    коорд: $($nodeCoords.Count) / $($ixIds.Count)" -ForegroundColor Gray
    } catch {
        Write-Host "    FAIL: $($_.Exception.Message)" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 800
}

# ═══ Анализ + отчёт ═══
Write-Host "`n=== Анализ ===" -ForegroundColor Cyan
$rows = New-Object System.Collections.Generic.List[object]
foreach ($nid in $ixIds) {
    $lat = $null; $lon = $null
    if ($nodeCoords.ContainsKey($nid)) {
        $c = $nodeCoords[$nid]
        $lat = [math]::Round($c.Item1, 6)
        $lon = [math]::Round($c.Item2, 6)
    }
    $wids = if ($nodeWays.ContainsKey($nid)) { $nodeWays[$nid] } else { @() }
    $totalW = @($wids).Count
    $wl = 0
    foreach ($wid in $wids) { if ($lanesSet.Contains([long]$wid)) { $wl++ } }
    $state = if ($wl -eq 0) { "NONE" } elseif ($wl -eq $totalW) { "FULL" } else { "PARTIAL" }
    $pct = if ($totalW -gt 0) { [math]::Round($wl * 100.0 / $totalW, 0) } else { 0 }
    $rows.Add([PSCustomObject]@{
        NodeId        = $nid
        Lat           = $lat
        Lon           = $lon
        Degree        = $nodeDegree[$nid]
        WaysAtIx      = $totalW
        WaysWithLanes = $wl
        CoveragePct   = $pct
        State         = $state
        OSM_Link      = "https://www.openstreetmap.org/node/$nid"
    })
}

$csv = Join-Path $OutDir "all_intersections_stavropol.csv"
$rows | Export-Csv -Path $csv -Encoding UTF8

$total   = $rows.Count
$full    = @($rows | Where-Object { $_.State -eq "FULL" }).Count
$partial = @($rows | Where-Object { $_.State -eq "PARTIAL" }).Count
$none    = @($rows | Where-Object { $_.State -eq "NONE" }).Count
$pctF = if ($total -gt 0) { [math]::Round($full*100.0/$total, 1) } else { 0 }
$pctP = if ($total -gt 0) { [math]::Round($partial*100.0/$total, 1) } else { 0 }
$pctN = if ($total -gt 0) { [math]::Round($none*100.0/$total, 1) } else { 0 }
$dt = (Get-Date) - $t0

Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  ИТОГ — ВСЕ ПЕРЕКРЁСТКИ СТАВРОПОЛЯ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  Всего перекрёстков:    $total"
Write-Host "  ПОЛНОСТЬЮ полосы:      $full ($pctF%)" -ForegroundColor Green
Write-Host "  ЧАСТИЧНО полосы:       $partial ($pctP%)" -ForegroundColor Yellow
Write-Host "  БЕЗ полос:             $none ($pctN%)" -ForegroundColor Red
Write-Host "  Дорог с turn:lanes:    $($lanesSet.Count)"
Write-Host "  Время:                 $([math]::Round($dt.TotalSeconds,1)) с"
Write-Host "  CSV:                   $csv" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host ""

# Топ крупных без разметки
$topCsv = Join-Path $OutDir "top_uncovered_stavropol.csv"
$top = @($rows | Where-Object { $_.State -eq "NONE" -and $_.Degree -ge 4 -and $null -ne $_.Lat } |
    Sort-Object Degree -Descending | Select-Object -First 50)
if ($top.Count -gt 0) {
    Write-Host "═══ ТОП-50 крупных (degree >= 4) БЕЗ полос ═══" -ForegroundColor Red
    $top | Select-Object -First 15 |
        Format-Table Lat, Lon, Degree, WaysAtIx, OSM_Link -AutoSize | Out-String | Write-Host
    $top | Export-Csv -Path $topCsv -Encoding UTF8
    Write-Host "  Все 50: $topCsv" -ForegroundColor Cyan
}

Write-Host ""
Write-Host "═══ КАК ИСПОЛЬЗОВАТЬ CSV ═══" -ForegroundColor Cyan
Write-Host "  1. Открой $csv в Excel" -ForegroundColor White
Write-Host "  2. Фильтр State=NONE + сортировка Degree убыв. → важные перекрёстки без разметки" -ForegroundColor White
Write-Host "  3. Для каждой строки копируй Lat,Lon → https://www.openstreetmap.org/?mlat=LAT&mlon=LON&zoom=19" -ForegroundColor White
Write-Host "  4. Правь turn:lanes в iD/JOSM → через 1-2 часа france увидит изменения" -ForegroundColor White

try { Start-Process $csv } catch {}
