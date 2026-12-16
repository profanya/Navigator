$ErrorActionPreference = "Continue"
$UA = "NavigatorApp/2.0 (android-check; contact: dev@example.com)"

function Test-Curl([string]$Method, [string]$Url, [string]$Body = "", [string]$Extra = "") {
    $of = [System.IO.Path]::GetTempFileName()
    $a = @("-4","-sS","-m","20","--http1.1","-A",$UA,"-o",$of,"-w","%{http_code}")
    if ($Method -eq "POST-FORM") { $a += @("-X","POST","--data-urlencode",$Body) }
    if ($Method -eq "POST-JSON") { $a += @("-X","POST","-H","Content-Type: application/json","-d",$Body) }
    if ($Extra) { $a += ($Extra -split " ") }
    $a += $Url
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $code = (& curl.exe @a 2>&1) -join " "
    $sw.Stop()
    $code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
    $size = if ((Test-Path $of) -and ((Get-Item $of).Length -gt 0)) { (Get-Item $of).Length } else { 0 }
    $sample = ""
    if ($size -gt 0 -and $size -lt 50000) {
        try { $sample = (Get-Content $of -Raw -Encoding UTF8).Substring(0, [Math]::Min(80, $size)) } catch {}
    }
    Remove-Item $of -ErrorAction SilentlyContinue
    return @{ Code=$code; Ms=[int]$sw.ElapsedMilliseconds; Size=$size; Sample=$sample }
}

function Show([string]$Label, [string]$Url, $r, [bool]$ok) {
    $col = if ($ok) { "Green" } else { "Red" }
    $st = if ($ok) { "OK" } else { "FAIL" }
    Write-Host ("  {0,-6} {1,-9} {2,5}ms {3,7}B  {4}" -f $st, "HTTP$($r.Code)", $r.Ms, $r.Size, $Url) -ForegroundColor $col
    if (-not $ok -and $r.Sample) { Write-Host ("         > $($r.Sample)") -ForegroundColor DarkGray }
}

Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  СЕРВЕРЫ ИЗ КОДА NAVIGATOR 2.0-elite" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Cyan

# ═══════════════════════════════════════════════════════
# 1. OVERPASS (OverpassEnricher + HousesProvider + KraiDownloader + LanesPrefetcher)
# ═══════════════════════════════════════════════════════
$Q = "[out:json][timeout:10];node(45.03,41.95,45.05,41.99);out 1;"
$overpass = @(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.openstreetmap.fr/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass.osm.jp/api/interpreter"
)
Write-Host ""
Write-Host "── 1. OVERPASS (5 servers) ──" -ForegroundColor Cyan
$okOverpass = @()
foreach ($u in $overpass) {
    $extra = if ($u -match "osm\.jp") { "-k" } else { "" }
    $r = Test-Curl "POST-FORM" $u "data=$Q" $extra
    $ok = ($r.Code -eq "200" -and $r.Size -gt 30 -and $r.Sample -match '"elements"')
    Show "" $u $r $ok
    if ($ok) { $okOverpass += $u }
}

# ═══════════════════════════════════════════════════════
# 2. OSRM (RoutingEngine + RouteDistanceHelper)
# ═══════════════════════════════════════════════════════
$osrmPath = "/route/v1/driving/41.97,45.04;41.98,45.05?overview=false"
$osrm = @(
    "https://router.project-osrm.org",
    "https://routing.openstreetmap.de/routed-car"
)
Write-Host ""
Write-Host "── 2. OSRM (2 servers) ──" -ForegroundColor Cyan
$okOsrm = @()
foreach ($u in $osrm) {
    $r = Test-Curl "GET" ($u + $osrmPath)
    $ok = ($r.Code -eq "200" -and $r.Sample -match '"code"\s*:\s*"Ok"')
    Show "" $u $r $ok
    if ($ok) { $okOsrm += $u }
}

# ═══════════════════════════════════════════════════════
# 3. VALHALLA (RoutingEngine.tryValhalla)
# ═══════════════════════════════════════════════════════
$valhallaJson = '{"locations":[{"lat":45.04,"lon":41.97},{"lat":45.05,"lon":41.98}],"costing":"auto"}'
$valhalla = @(
    "https://valhalla1.openstreetmap.de/route",
    "https://valhalla.openstreetmap.de/route"
)
Write-Host ""
Write-Host "── 3. VALHALLA (2 servers) ──" -ForegroundColor Cyan
$okValhalla = @()
foreach ($u in $valhalla) {
    $r = Test-Curl "POST-JSON" $u $valhallaJson
    $ok = ($r.Code -eq "200" -and $r.Sample -match '"trip"')
    Show "" $u $r $ok
    if ($ok) { $okValhalla += $u }
}

# ═══════════════════════════════════════════════════════
# 4. TILES (TileProvider + RegionDownloader + TilePrefetcher)
# ═══════════════════════════════════════════════════════
$tilePath = "/14/10102/5892.png"    # Ставрополь, z=14
$tiles = @(
    "https://tile.openstreetmap.org",
    "https://a.tile.openstreetmap.org",
    "https://b.tile.openstreetmap.org",
    "https://c.tile.openstreetmap.org"
)
Write-Host ""
Write-Host "── 4. TILES (4 servers) ──" -ForegroundColor Cyan
$okTiles = @()
foreach ($u in $tiles) {
    $r = Test-Curl "GET" ($u + $tilePath)
    $ok = ($r.Code -eq "200" -and $r.Size -gt 1000)   # PNG минимум ~1 КБ
    Show "" $u $r $ok
    if ($ok) { $okTiles += $u }
}

# ═══════════════════════════════════════════════════════
# 5. NOMINATIM (RoutingEngine.search + reverse)
# ═══════════════════════════════════════════════════════
Write-Host ""
Write-Host "── 5. NOMINATIM (1 server) ──" -ForegroundColor Cyan
$nom = "https://nominatim.openstreetmap.org/search?format=jsonv2&q=Ставрополь&limit=1"
$r = Test-Curl "GET" $nom
$okNom = ($r.Code -eq "200" -and $r.Sample -match '^\s*\[')
Show "" $nom $r $okNom

# ═══════════════════════════════════════════════════════
# ИТОГ
# ═══════════════════════════════════════════════════════
Write-Host ""
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  ИТОГИ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host ("  Overpass:   {0}/{1}" -f $okOverpass.Count, $overpass.Count) -ForegroundColor $(if ($okOverpass.Count -gt 0) { "Green" } else { "Red" })
Write-Host ("  OSRM:       {0}/{1}" -f $okOsrm.Count,     $osrm.Count)     -ForegroundColor $(if ($okOsrm.Count -gt 0)     { "Green" } else { "Red" })
Write-Host ("  Valhalla:   {0}/{1}" -f $okValhalla.Count, $valhalla.Count) -ForegroundColor $(if ($okValhalla.Count -gt 0) { "Green" } else { "Red" })
Write-Host ("  Tiles:      {0}/{1}" -f $okTiles.Count,    $tiles.Count)    -ForegroundColor $(if ($okTiles.Count -gt 0)    { "Green" } else { "Red" })
Write-Host ("  Nominatim:  {0}/1"   -f $(if ($okNom) { 1 } else { 0 }))    -ForegroundColor $(if ($okNom) { "Green" } else { "Red" })
Write-Host ""

Write-Host "── ЧТО РАБОТАЕТ В ПРИЛОЖЕНИИ ──" -ForegroundColor Cyan
$laneOk  = $okOverpass.Count -gt 0
$routeOk = ($okOsrm.Count + $okValhalla.Count) -gt 0
Write-Host ("  Маршруты:        {0}" -f $(if ($routeOk) { "OK" } else { "FAIL" })) -ForegroundColor $(if ($routeOk) { "Green" } else { "Red" })
Write-Host ("  Полосы (OSM):    {0}" -f $(if ($laneOk)  { "OK" } else { "FAIL" })) -ForegroundColor $(if ($laneOk)  { "Green" } else { "Red" })
Write-Host ("  POI (Overpass):  {0}" -f $(if ($laneOk)  { "OK" } else { "FAIL" })) -ForegroundColor $(if ($laneOk)  { "Green" } else { "Red" })
Write-Host ("  Поиск адресов:   {0}" -f $(if ($okNom)   { "OK" } else { "FAIL" })) -ForegroundColor $(if ($okNom)   { "Green" } else { "Red" })
Write-Host ("  Карта (tiles):   {0}" -f $(if ($okTiles.Count -gt 0) { "OK" } else { "FAIL" })) -ForegroundColor $(if ($okTiles.Count -gt 0) { "Green" } else { "Red" })
Write-Host ""

if ($okOverpass.Count -gt 0) {
    Write-Host "── OVERPASS — вставить в код (заменить в 4 файлах) ──" -ForegroundColor Cyan
    Write-Host '$servers = listOf('
    foreach ($u in $okOverpass) { Write-Host "    `"$u`"," }
    Write-Host ')'
    Write-Host ""
}
if ($okOsrm.Count -gt 0 -and $okOsrm.Count -lt 2) {
    Write-Host "── OSRM — только 1 работает, вставить как первый ──" -ForegroundColor Cyan
    Write-Host "  $($okOsrm[0])"
    Write-Host ""
}
if ($okValhalla.Count -gt 0 -and $okValhalla.Count -lt 2) {
    Write-Host "── VALHALLA — только 1 работает ──" -ForegroundColor Cyan
    Write-Host "  $($okValhalla[0])"
    Write-Host ""
}
