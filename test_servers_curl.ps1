$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$Q = "[out:json][timeout:10];node(45.03,41.95,45.05,41.99);out 1;"

$urls = @(
    "https://overpass.openstreetmap.ru/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass.openstreetmap.fr/api/interpreter",
    "https://overpass-api.de/api/interpreter",
    "https://lz4.overpass-api.de/api/interpreter",
    "https://z.overpass-api.de/api/interpreter",
    "https://overpass.osm.jp/api/interpreter",
    "https://overpass.osm.ch/api/interpreter",
    "https://overpass.nchc.org.tw/api/interpreter"
)

Write-Host "=== ТЕСТ $($urls.Count) СЕРВЕРОВ (curl -4, 15s each) ===" -ForegroundColor Cyan
Write-Host ""

$results = [System.Collections.Generic.List[object]]::new()
foreach ($u in $urls) {
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $of = [System.IO.Path]::GetTempFileName()
    $raw = & curl.exe -4 -sS -m 15 -X POST --data-urlencode "data=$Q" -o $of -w "%{http_code}" $u 2>&1
    $sw.Stop()
    $code = if ($raw -match '^\d{3}$') { $raw } else { "000" }
    $nodes = 0
    $err = ""
    if ($code -eq "000") {
        $err = ($raw -join " ").Substring(0, [Math]::Min(60, ($raw -join " ").Length))
    } elseif (Test-Path $of -and (Get-Item $of).Length -gt 10) {
        try {
            $j = Get-Content $of -Raw -Encoding UTF8 | ConvertFrom-Json
            if ($j.PSObject.Properties.Name -contains "elements") { $nodes = @($j.elements).Count }
        } catch { $err = "bad-json" }
    }
    Remove-Item $of -ErrorAction SilentlyContinue
    $status = if ($code -eq "200" -and $nodes -ge 1) { "OK" }
              elseif ($code -match "^(429|5\d\d)$") { "HTTP-$code" }
              elseif ($code -eq "000") { "DEAD" }
              else { "FAIL-$code" }
    $col = if ($status -eq "OK") { "Green" } else { "Red" }
    Write-Host ("  {0,-52} {1,-9} {2,6}ms  nodes={3}  {4}" -f $u, $status, $sw.ElapsedMilliseconds, $nodes, $err) -ForegroundColor $col
    $results.Add([PSCustomObject]@{ Url=$u; Status=$status; Ms=[int]$sw.ElapsedMilliseconds; Nodes=$nodes })
}

$ok = @($results | Where-Object { $_.Status -eq "OK" } | Sort-Object Ms)
Write-Host ""
Write-Host "════ РАБОЧИЕ: $($ok.Count)/$($urls.Count) ════" -ForegroundColor Cyan
if ($ok.Count -gt 0) {
    $ok | Format-Table Ms, Nodes, Url -AutoSize | Out-String | Write-Host
    $cfg = Join-Path $OutDir "servers_working.json"
    $ok | Select-Object Url, Ms | ConvertTo-Json | Set-Content $cfg -Encoding UTF8
    Write-Host "Сохранено: $cfg" -ForegroundColor Cyan
    Write-Host ""
    Write-Host "=== ГОТОВЫЙ МАССИВ ===" -ForegroundColor Cyan
    Write-Host '$Servers = @('
    foreach ($s in $ok) { Write-Host "    `"$($s.Url)`"," }
    Write-Host ')'
} else {
    Write-Host "Ни один не ответил. Проверь VPN/провайдера." -ForegroundColor Red
}
