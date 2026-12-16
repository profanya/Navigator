$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# Минимальный, но настоящий запрос: 1 node в центре Ставрополя
$Q = "[out:json][timeout:10];node(45.03,41.95,45.05,41.99);out 1;"

$Servers = @(
    @{ Name="main";       Url="https://overpass-api.de/api/interpreter" },
    @{ Name="main-lz4";   Url="https://lz4.overpass-api.de/api/interpreter" },
    @{ Name="main-z";     Url="https://z.overpass-api.de/api/interpreter" },
    @{ Name="kumi";       Url="https://overpass.kumi.systems/api/interpreter" },
    @{ Name="france";     Url="https://overpass.openstreetmap.fr/api/interpreter" },
    @{ Name="russia";     Url="https://overpass.openstreetmap.ru/api/interpreter" },
    @{ Name="japan";      Url="https://overpass.osm.jp/api/interpreter" },
    @{ Name="swiss";      Url="https://overpass.osm.ch/api/interpreter" },
    @{ Name="private";    Url="https://overpass.private.coffee/api/interpreter" },
    @{ Name="rambler";    Url="https://overpass.osm.rambler.ru/cgi/interpreter" },
    @{ Name="taiwan";     Url="https://overpass.nchc.org.tw/api/interpreter" }
)

Write-Host "=== ТЕСТ $($Servers.Count) OVERPASS СЕРВЕРОВ ===" -ForegroundColor Cyan
Write-Host "  Запрос: $Q" -ForegroundColor DarkGray
Write-Host ""

$results = [System.Collections.Generic.List[object]]::new()
foreach ($srv in $Servers) {
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $status = "?"
    $reason = ""
    $nodes  = 0
    try {
        $r = Invoke-WebRequest -Uri $srv.Url -Method Post `
            -Body @{ data = $Q } `
            -ContentType "application/x-www-form-urlencoded" `
            -TimeoutSec 25 -UseBasicParsing -ErrorAction Stop
        $sw.Stop()
        if ($r.StatusCode -eq 200 -and $r.Content.Length -gt 10) {
            try {
                $j = $r.Content | ConvertFrom-Json
                if ($j.PSObject.Properties.Name -contains "elements") {
                    $nodes = @($j.elements).Count
                    $status = "OK"
                } else {
                    $status = "BAD-JSON"
                    $reason = "no 'elements' field"
                }
            } catch {
                $status = "BAD-JSON"
                $m = $_.Exception.Message
                $reason = $m.Substring(0, [Math]::Min(60, $m.Length))
            }
        } else {
            $status = "HTTP-$($r.StatusCode)"
        }
    } catch {
        $sw.Stop()
        $m = $_.Exception.Message
        if     ($m -match "timed out|timeout|TaskCanceled") { $status = "TIMEOUT" }
        elseif ($m -match "429")                             { $status = "429-RATE" }
        elseif ($m -match "(50[0-9])")                       { $status = "HTTP-$($Matches[1])" }
        elseif ($m -match "resolve|refused|unreachable")     { $status = "DEAD" }
        else                                                 { $status = "FAIL" }
        $reason = $m.Substring(0, [Math]::Min(70, $m.Length))
    }
    $col = if ($status -eq "OK") { "Green" }
           elseif ($status -match "429|50[0-9]") { "Yellow" }
           else { "Red" }
    Write-Host ("  {0,-10} {1,-12} {2,6} ms  {3}" -f $srv.Name, $status, $sw.ElapsedMilliseconds, $reason) -ForegroundColor $col
    $results.Add([PSCustomObject]@{
        Name   = $srv.Name
        Url    = $srv.Url
        Status = $status
        Ms     = [int]$sw.ElapsedMilliseconds
        Nodes  = $nodes
        Reason = $reason
    })
}

$ok      = @($results | Where-Object { $_.Status -eq "OK" } | Sort-Object Ms)
$slow    = @($results | Where-Object { $_.Status -match "429|50[0-9]" })
$dead    = @($results | Where-Object { $_.Status -in @("TIMEOUT","DEAD","FAIL","BAD-JSON") })

Write-Host ""
Write-Host "════ ИТОГИ ════" -ForegroundColor Cyan
Write-Host ("  OK:       {0}" -f $ok.Count)   -ForegroundColor Green
Write-Host ("  Сбои:     {0}" -f $slow.Count) -ForegroundColor Yellow
Write-Host ("  Мёртвые:  {0}" -f $dead.Count) -ForegroundColor Red
Write-Host ""

if ($ok.Count -gt 0) {
    Write-Host "=== РАБОЧИЕ (отсортированы по скорости) ===" -ForegroundColor Green
    $ok | Format-Table Name, Ms, Url -AutoSize | Out-String | Write-Host

    $cfg = Join-Path $OutDir "servers_working.json"
    $ok | Select-Object Name, Url, Ms | ConvertTo-Json -Depth 3 | Set-Content $cfg -Encoding UTF8
    Write-Host "Сохранено: $cfg" -ForegroundColor Cyan
    Write-Host ""

    Write-Host "=== ГОТОВЫЙ МАССИВ — скопируй в check_stavropol_lanes.ps1 ===" -ForegroundColor Cyan
    Write-Host '$Servers = @('
    foreach ($s in $ok) { Write-Host "    `"$($s.Url)`"," }
    Write-Host ')'
} else {
    Write-Host "Все серверы недоступны — проверь интернет / VPN / файрвол" -ForegroundColor Red
}

Write-Host ""
Write-Host "Кэш/отчёт: $OutDir" -ForegroundColor DarkGray
