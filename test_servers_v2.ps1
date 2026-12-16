$ErrorActionPreference = "Continue"
$Q = "[out:json][timeout:10];node(45.03,41.95,45.05,41.99);out 1;"
$UA = "NavigatorLanesTest/1.0 (contact: your-email@example.com)"

# (url, extra-args)
$servers = @(
    @{ Url="https://overpass.openstreetmap.fr/api/interpreter"; Extra=@("-A", $UA) },
    @{ Url="https://overpass.kumi.systems/api/interpreter";      Extra=@("-A", $UA) },
    @{ Url="https://overpass.private.coffee/api/interpreter";    Extra=@("-A", $UA) },
    @{ Url="https://overpass-api.de/api/interpreter";            Extra=@("-A", $UA) },
    @{ Url="https://lz4.overpass-api.de/api/interpreter";        Extra=@("-A", $UA) },
    @{ Url="https://overpass.osm.jp/api/interpreter";            Extra=@("-k", "-A", $UA) },
    @{ Url="https://overpass.osm.ch/api/interpreter";            Extra=@("-A", $UA) }
)

Write-Host "=== ТЕСТ $($servers.Count) СЕРВЕРОВ (curl -4, UA, 20s) ===" -ForegroundColor Cyan

$ok = [System.Collections.Generic.List[object]]::new()
foreach ($s in $servers) {
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $of = [System.IO.Path]::GetTempFileName()
    $args = @("-4","-sS","-m","20","--http1.1") + $s.Extra + @("-X","POST","--data-urlencode","data=$Q","-o",$of,"-w","%{http_code}",$s.Url)
    $code = (& curl.exe @args 2>&1) -join " "
    $sw.Stop()
    $code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
    $nodes = 0; $err = ""
    if ($code -eq "200" -and (Test-Path $of) -and ((Get-Item $of).Length -gt 10)) {
        try {
            $j = Get-Content $of -Raw -Encoding UTF8 | ConvertFrom-Json
            if ($j.PSObject.Properties.Name -contains "elements") { $nodes = @($j.elements).Count }
        } catch { $err = "bad-json" }
    } elseif ($code -eq "000") {
        $err = (& curl.exe -4 -sS -m 5 -o NUL -w "%{errormsg}" $s.Url 2>&1) -join " "
        $err = $err.Substring(0, [Math]::Min(60, $err.Length))
    }
    Remove-Item $of -ErrorAction SilentlyContinue
    $col = if ($code -eq "200" -and $nodes -ge 1) { "Green" } else { "Red" }
    Write-Host ("  {0,-52} HTTP {1,-4} {2,5}ms  nodes={3}" -f $s.Url, $code, $sw.ElapsedMilliseconds, $nodes) -ForegroundColor $col
    if ($code -eq "200" -and $nodes -ge 1) {
        $ok.Add([PSCustomObject]@{ Url=$s.Url; Ms=[int]$sw.ElapsedMilliseconds; Extra=$s.Extra })
    }
}

Write-Host ""
Write-Host "════ РАБОЧИЕ: $($ok.Count)/$($servers.Count) ════" -ForegroundColor Cyan
if ($ok.Count -gt 0) {
    $ok | Sort-Object Ms | Format-Table Ms, Url -AutoSize | Out-String | Write-Host
    Write-Host "=== ДЛЯ ВСТАВКИ в check_stavropol_lanes.ps1 ===" -ForegroundColor Cyan
    Write-Host '$Servers = @('
    foreach ($x in $ok | Sort-Object Ms) { Write-Host "    `"$($x.Url)`"," }
    Write-Host ')'
    Write-Host ""
    Write-Host "ВАЖНО: в Post-Overpass добавь header User-Agent:" -ForegroundColor Yellow
    Write-Host '  -Headers @{ "User-Agent" = "NavigatorLanesTest/1.0 (contact: your-email@example.com)" }' -ForegroundColor DarkGray
} else {
    Write-Host "Все Overpass-хосты недоступны. Переходи к Части 2." -ForegroundColor Red
}
