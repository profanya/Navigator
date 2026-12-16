$ErrorActionPreference = "Continue"
$OutDir = "D:\Apps\NavigatorSetup\Navigator\lanes_report"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# Реальный User-Agent — france требует contact
$UA = "NavigatorLanesCheck/1.0 (personal OSM contributor; contact: your-email@example.com)"
$Q  = "[out:json][timeout:15];node(45.03,41.95,45.05,41.99);out 1;"

# (name, url, needs-user-agent, needs-tls-skip)
$servers = @(
    # ── Основной кластер ──
    @{ N="main";        U="https://overpass-api.de/api/interpreter";           UA=$true;  K=$false }
    @{ N="lz4";         U="https://lz4.overpass-api.de/api/interpreter";       UA=$true;  K=$false }
    @{ N="z";           U="https://z.overpass-api.de/api/interpreter";         UA=$true;  K=$false }

    # ── Известные миражи ──
    @{ N="kumi";        U="https://overpass.kumi.systems/api/interpreter";     UA=$true;  K=$false }
    @{ N="kumi2";       U="https://overpass.osm.kumi.systems/api/interpreter"; UA=$true;  K=$false }
    @{ N="france";      U="https://overpass.openstreetmap.fr/api/interpreter"; UA=$true;  K=$false }
    @{ N="private";     U="https://overpass.private.coffee/api/interpreter";   UA=$true;  K=$false }
    @{ N="japan";       U="https://overpass.osm.jp/api/interpreter";           UA=$true;  K=$true  }
    @{ N="swiss";       U="https://overpass.osm.ch/api/interpreter";           UA=$true;  K=$false }
    @{ N="monicz";      U="https://overpass.monicz.dev/api/interpreter";       UA=$true;  K=$false }
    @{ N="v-col";       U="https://overpass.osm.v-colo.ch/api/interpreter";    UA=$true;  K=$true  }
    @{ N="valverde";    U="https://overpass.vincent-valverde.fr/api/interpreter"; UA=$true; K=$false }

    # ── Мёртвые/спорные (проверяем на всякий случай) ──
    @{ N="russia";      U="https://overpass.openstreetmap.ru/api/interpreter"; UA=$false; K=$false }
    @{ N="rambler";     U="https://overpass.osm.rambler.ru/cgi/interpreter";   UA=$false; K=$false }
    @{ N="taiwan";      U="https://overpass.nchc.org.tw/api/interpreter";      UA=$false; K=$false }
    @{ N="wheelmap";    U="https://overpass.osm.wheelmap.org/api/interpreter"; UA=$false; K=$false }

    # ── Relay/Proxy ──
    @{ N="turbo";       U="https://overpass-turbo.eu/api/interpreter";         UA=$true;  K=$false }
    @{ N="mail.ru";     U="https://maps.mail.ru/osm/tools/overpass/api/interpreter"; UA=$true; K=$false }
    @{ N="osm4you";     U="https://overpass.osm4you.ch/api/interpreter";       UA=$true;  K=$false }
)

function Test-DNS([string]$host_) {
    try {
        $a = Resolve-DnsName $host_ -Type A -ErrorAction Stop | Where-Object { $_.IPAddress }
        $aaaa = Resolve-DnsName $host_ -Type AAAA -ErrorAction SilentlyContinue | Where-Object { $_.IPAddress }
        return @{ A=@($a).Count; AAAA=@($aaaa).Count; IPs=(@($a.IPAddress) -join ",") }
    } catch { return @{ A=0; AAAA=0; IPs=""; Err=$_.Exception.Message } }
}

function Test-Status([string]$base, [bool]$ua, [bool]$tlsSkip) {
    $url = $base -replace "/interpreter$", "/status"
    $args = @("-4","-sS","-m","15","--http1.1","-o","NUL","-w","%{http_code}")
    if ($ua)    { $args += @("-A", $UA) }
    if ($tlsSkip) { $args += @("-k") }
    $args += $url
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $code = (& curl.exe @args 2>&1) -join " "
    $sw.Stop()
    $code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
    return @{ Code=$code; Ms=[int]$sw.ElapsedMilliseconds }
}

function Test-Post([string]$url, [string]$body, [bool]$ua, [bool]$tlsSkip) {
    $of = [System.IO.Path]::GetTempFileName()
    $args = @("-4","-sS","-m","25","--http1.1","-X","POST","--data-urlencode",$body,"-o",$of,"-w","%{http_code}")
    if ($ua)      { $args += @("-A", $UA) }
    if ($tlsSkip) { $args += @("-k") }
    $args += $url
    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $code = (& curl.exe @args 2>&1) -join " "
    $sw.Stop()
    $code = if ($code -match '(\d{3})\s*$') { $Matches[1] } else { "000" }
    $size = if ((Test-Path $of) -and ((Get-Item $of).Length -gt 0)) { (Get-Item $of).Length } else { 0 }
    $hasElements = $false
    $err = ""
    if ($size -gt 0 -and $size -lt 100000) {
        try {
            $txt = Get-Content $of -Raw -Encoding UTF8
            if ($txt -match '"elements"') { $hasElements = $true }
            elseif ($size -lt 2000) { $err = $txt.Substring(0, [Math]::Min(80, $txt.Length)) }
        } catch {}
    } elseif ($code -eq "000") {
        $err = (& curl.exe -4 -sS -m 5 -o NUL -w "%{errormsg}" $url 2>&1) -join " "
        $err = $err.Substring(0, [Math]::Min(60, $err.Length))
    }
    Remove-Item $of -ErrorAction SilentlyContinue
    return @{ Code=$code; Ms=[int]$sw.ElapsedMilliseconds; Size=$size; HasElements=$hasElements; Err=$err }
}

Write-Host ""
Write-Host "══════════════════════════════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  ТЕСТ $($servers.Count) OVERPASS-ИНСТАНСОВ (curl -4, UA, TLS, 25s)" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════════════════════════════" -ForegroundColor Cyan

$results = [System.Collections.Generic.List[object]]::new()
foreach ($s in $servers) {
    Write-Host ""
    Write-Host "── $($s.N) ──" -ForegroundColor Cyan
    Write-Host "   $($s.U)" -ForegroundColor DarkGray

    $host_ = ([uri]$s.U).Host
    $dns = Test-DNS $host_
    $dnsStr = "A=$($dns.A) AAAA=$($dns.AAAA) IPs=$($dns.IPs)"
    if ($dns.A -eq 0 -and $dns.AAAA -eq 0) {
        Write-Host "   DNS:  ❌ $dnsStr" -ForegroundColor Red
        $results.Add([PSCustomObject]@{ Name=$s.N; Url=$s.U; DNS="FAIL"; Status="—"; Post="—"; Ms=0; Elements=$false })
        continue
    }
    Write-Host "   DNS:  ✓ $dnsStr" -ForegroundColor DarkGray

    $st = Test-Status $s.U $s.UA $s.K
    $stCol = if ($st.Code -eq "200") { "Green" } else { "Red" }
    Write-Host "   /status:  HTTP $($st.Code)  $($st.Ms)ms" -ForegroundColor $stCol

    $po = Test-Post $s.U "data=$Q" $s.UA $s.K
    $poOk = ($po.Code -eq "200" -and $po.HasElements)
    $poCol = if ($poOk) { "Green" } else { "Red" }
    $poExtra = if ($po.Err) { "  > $($po.Err)" } else { "" }
    Write-Host "   POST:     HTTP $($po.Code)  $($po.Ms)ms  $($po.Size)B  elements=$($po.HasElements)$poExtra" -ForegroundColor $poCol

    $results.Add([PSCustomObject]@{
        Name=$s.N; Url=$s.U; DNS="OK"
        Status=$st.Code; Post=$po.Code; Ms=$po.Ms; Elements=$po.HasElements
    })
}

# ═══════════════════════════════════════════════════════════════════
# ИТОГ
# ═══════════════════════════════════════════════════════════════════
$working = @($results | Where-Object { $_.Elements -eq $true } | Sort-Object Ms)
$dnsOk   = @($results | Where-Object { $_.DNS -eq "OK" })
$dnsFail = @($results | Where-Object { $_.DNS -eq "FAIL" })

Write-Host ""
Write-Host "══════════════════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  ИТОГ" -ForegroundColor Yellow
Write-Host "══════════════════════════════════════════════════════════════════" -ForegroundColor Yellow
Write-Host "  Всего серверов:      $($servers.Count)"
Write-Host "  DNS резолвится:      $($dnsOk.Count)" -ForegroundColor $(if ($dnsOk.Count -gt 0) { "Green" } else { "Red" })
Write-Host "  DNS не резолвится:   $($dnsFail.Count)" -ForegroundColor $(if ($dnsFail.Count -gt 0) { "Yellow" } else { "Green" })
Write-Host "  РАБОЧИХ (elements):  $($working.Count)" -ForegroundColor $(if ($working.Count -gt 0) { "Green" } else { "Red" })
Write-Host ""

if ($working.Count -gt 0) {
    Write-Host "═══ ГОТОВЫЕ К ИСПОЛЬЗОВАНИЮ (отсортированы по скорости) ═══" -ForegroundColor Green
    $working | Format-Table Name, Ms, Url -AutoSize | Out-String | Write-Host

    $cfg = Join-Path $OutDir "overpass_working.json"
    $working | Select-Object Name, Url, Ms | ConvertTo-Json | Set-Content $cfg -Encoding UTF8
    Write-Host "Сохранено: $cfg" -ForegroundColor Cyan
    Write-Host ""

    Write-Host "═══ ДЛЯ КОДА ПРИЛОЖЕНИЯ (OverpassEnricher, HousesProvider, KraiDownloader, LanesPrefetcher) ═══" -ForegroundColor Cyan
    Write-Host '$servers = listOf('
    foreach ($x in $working) { Write-Host "    `"$($x.Url)`"," }
    Write-Host ')'
    Write-Host ""
    Write-Host "═══ И ДОБАВЬ В Request.Builder() КАЖДОГО ФАЙЛА ═══" -ForegroundColor Cyan
    Write-Host '  .header("User-Agent", "NavigatorApp/2.0 (contact: your-email@example.com)")' -ForegroundColor White
}
else {
    Write-Host "❌ НИ ОДИН сервер не вернул данные." -ForegroundColor Red
    Write-Host ""
    Write-Host "═══ ДИАГНОСТИКА ═══" -ForegroundColor Yellow
    $status200 = @($results | Where-Object { $_.Status -eq "200" })
    $post403   = @($results | Where-Object { $_.Post -eq "403" })
    $post404   = @($results | Where-Object { $_.Post -eq "404" })
    $post429   = @($results | Where-Object { $_.Post -eq "429" })
    $post000   = @($results | Where-Object { $_.Post -eq "000" })

    if ($status200.Count -gt 0) {
        Write-Host "  /status=200, но POST не работает: $($status200.Count) — сервер живой, но блокирует интерпретатор" -ForegroundColor Yellow
    }
    if ($post403.Count -gt 0) {
        Write-Host "  POST=403: $($post403.Count) — нужен whitelist (france требует регистрацию)" -ForegroundColor Yellow
        Write-Host "    Проверь: https://overpass.openstreetmap.fr/ (регистрация через форму)" -ForegroundColor DarkGray
    }
    if ($post404.Count -gt 0) {
        Write-Host "  POST=404: $($post404.Count) — endpoint переехал, нужен новый URL" -ForegroundColor Yellow
    }
    if ($post429.Count -gt 0) {
        Write-Host "  POST=429: $($post429.Count) — rate limit, подожди 5-10 мин и запусти снова" -ForegroundColor Yellow
    }
    if ($post000.Count -gt 0) {
        Write-Host "  POST=000 (timeout/refused): $($post000.Count) — блокировка провайдером или DNS" -ForegroundColor Red
    }
    Write-Host ""
    Write-Host "═══ ПУТИ РЕШЕНИЯ ═══" -ForegroundColor Cyan
    Write-Host "  1) PBF → локально (БЕЗ серверов вообще):" -ForegroundColor White
    Write-Host "     https://download.geofabrik.de/russia/north-caucasus-fed-district-latest.osm.pbf" -ForegroundColor DarkGray
    Write-Host "     + osmium.exe → lanes_seed.csv → в APK" -ForegroundColor DarkGray
    Write-Host "  2) Локальный Overpass в Docker:" -ForegroundColor White
    Write-Host "     docker run -d --name overpass-local -p 12345:80 wiktorn/overpass-api" -ForegroundColor DarkGray
    Write-Host "  3) Whitelist на france (1-3 дня):" -ForegroundColor White
    Write-Host "     overpass@openstreetmap.fr" -ForegroundColor DarkGray
}

# ═══ Детальный лог в CSV ═══
$csv = Join-Path $OutDir "overpass_test_all.csv"
$results | Export-Csv -Path $csv -Encoding UTF8
Write-Host ""
Write-Host "Полный лог: $csv" -ForegroundColor Cyan
try { Start-Process $csv } catch {}
