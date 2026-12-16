$p = "D:\Apps\NavigatorSetup\Navigator\app\src\main\java\org\example\navigator\ui\offline\OfflineSetupScreen.kt"
$enc = New-Object System.Text.UTF8Encoding $false
$c = [IO.File]::ReadAllText($p, $enc)

if ($c.Contains("Загрузить полосы края")) {
    Write-Host "INFO: кнопка уже есть в файле — пропускаю" -ForegroundColor Yellow
    return
}

$rx = [regex]"(?m)^(\s*)if \(!mandatory\) \{"
$m = $rx.Match($c)
if (-not $m.Success) {
    Write-Host "FAIL: строка 'if (!mandatory) {' не найдена" -ForegroundColor Red
    return
}

$ind  = $m.Groups[1].Value
$in   = $ind + "    "
$nl   = if ($c.Contains("`r`n")) { "`r`n" } else { "`n" }

$lines = @(
"${ind}Spacer(Modifier.height(12.dp))",
"${ind}MorphSurface(",
"${in}onClick = {",
"${in}    scope.launch {",
"${in}        try {",
"${in}            val n = org.example.navigator.data.offline.LanesPrefetcher.downloadRegion(",
"${in}                ctx, 44.0, 40.8, 46.4, 45.5, grid = 8",
"${in}            ) { _, _ -> }",
"${in}            android.widget.Toast.makeText(ctx, ""Полосы: `${n} дорог"", android.widget.Toast.LENGTH_LONG).show()",
"${in}        } catch (e: Throwable) {",
"${in}            android.widget.Toast.makeText(ctx, ""Ошибка: `${e.message}"", android.widget.Toast.LENGTH_LONG).show()",
"${in}        }",
"${in}    }",
"${in}},",
"${in}modifier = Modifier.fillMaxWidth().height(48.dp),",
"${in}containerColor = MaterialTheme.colorScheme.secondaryContainer,",
"${in}contentColor = MaterialTheme.colorScheme.onSecondaryContainer,",
"${in}cornerIdle = 24.dp,",
"${in}cornerPressed = 8.dp",
"${ind}) {",
"${in}Row(",
"${in}    Modifier.fillMaxSize(),",
"${in}    horizontalArrangement = Arrangement.Center,",
"${in}    verticalAlignment = Alignment.CenterVertically",
"${in}) {",
"${in}    Text(",
"${in}        ""🛣 Загрузить полосы края (5 МБ)"",",
"${in}        fontSize = 14.sp,",
"${in}        fontWeight = FontWeight.SemiBold",
"${in}    )",
"${in}}",
"${ind}}"
)

$inject = ($lines -join $nl) + $nl
$c = $c.Substring(0, $m.Index) + $inject + $c.Substring($m.Index)
[IO.File]::WriteAllText($p, $c, $enc)
Write-Host "OK: кнопка «Загрузить полосы края» добавлена" -ForegroundColor Green
