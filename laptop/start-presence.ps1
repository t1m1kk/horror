#Requires -Version 5.1
<#
    Запуск «связи» для The Presence на ноутбуке (Alienware).

    Поднимает три вещи:
      1. Qwen 2.5 1.5B (llama.cpp, Vulkan)  -> 127.0.0.1:49381
      2. whisper-server (ggml-base.bin, ru) -> 127.0.0.1:49382
      3. bridge8.py (TLS для Minecraft)     -> 192.168.1.104:48731

    Положи этот файл рядом с bridge8.py и сертификатами
    (pc.pem, alienware.pem, alienware.key) и запускай start-presence.bat.

    Пути можно не настраивать: скрипт сам ищет llama-server.exe,
    whisper-server.exe, .gguf и ggml-base.bin в папке скрипта и на D:\PresenceLaptop.
#>

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$logDir = Join-Path $here 'logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

$LlmPort = 49381
$LocalLlmPort = 49381
$WhisperPort = 49382
$BridgePort = 48731
$ExpectedIp = '192.168.1.104'

function Write-Step($text) { Write-Host "[*] $text" -ForegroundColor Cyan }
function Write-Ok($text) { Write-Host "[+] $text" -ForegroundColor Green }
function Write-Warn2($text) { Write-Host "[!] $text" -ForegroundColor Yellow }
function Write-Err($text) { Write-Host "[x] $text" -ForegroundColor Red }

function Find-Exe([string]$name) {
    $direct = Join-Path $here $name
    if (Test-Path -LiteralPath $direct) { return $direct }
    $fromPath = Get-Command $name -ErrorAction SilentlyContinue
    if ($fromPath) { return $fromPath.Source }
    $dirs = @(
        'D:\PresenceLaptop',
        'D:\PresenceLaptop\llama.cpp',
        'D:\PresenceLaptop\whisper.cpp',
        'D:\llama.cpp',
        'D:\whisper.cpp',
        (Join-Path $env:USERPROFILE 'llama.cpp'),
        (Join-Path $env:USERPROFILE 'Downloads')
    ) | Where-Object { Test-Path -LiteralPath $_ }
    foreach ($dir in $dirs) {
        $found = Get-ChildItem -LiteralPath $dir -Filter $name -Recurse -Depth 3 -File -ErrorAction SilentlyContinue |
            Sort-Object FullName | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    return $null
}

function Find-ExeLike([string]$pattern) {
    $dirs = @('D:\PresenceLaptop', 'D:\PresenceLaptop\whisper.cpp', (Join-Path $here '.')) |
        Where-Object { Test-Path -LiteralPath $_ }
    foreach ($dir in $dirs) {
        $found = Get-ChildItem -LiteralPath $dir -Filter $pattern -Recurse -Depth 3 -File -ErrorAction SilentlyContinue |
            Sort-Object FullName | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    return $null
}

function Find-File([string]$pattern, [string[]]$preferred) {
    foreach ($path in $preferred) {
        if ($path -and (Test-Path -LiteralPath $path)) { return $path }
    }
    $dirs = @('D:\PresenceLaptop', (Join-Path $here '.')) | Where-Object { Test-Path -LiteralPath $_ }
    foreach ($dir in $dirs) {
        $found = Get-ChildItem -LiteralPath $dir -Filter $pattern -Recurse -Depth 3 -File -ErrorAction SilentlyContinue |
            Sort-Object Length | Select-Object -First 1
        if ($found) { return $found.FullName }
    }
    return $null
}

function Test-Port([int]$port, [string]$hostName = '127.0.0.1', [int]$timeoutMs = 900) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $task = $client.ConnectAsync($hostName, $port)
        if ($task.Wait($timeoutMs)) { return $client.Connected }
        return $false
    } catch { return $false } finally { $client.Dispose() }
}

function Wait-Port([int]$port, [int]$seconds, [string]$title) {
    Write-Step "Жду $title на порту $port (до $seconds с)…"
    $deadline = (Get-Date).AddSeconds($seconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Port $port) { Write-Ok "$title готов"; return $true }
        Start-Sleep -Milliseconds 700
    }
    return $false
}

function Get-ProcessByCommand([string]$needle) {
    Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -and $_.CommandLine -like "*$needle*" }
}

# --- проверки ---------------------------------------------------------------

Write-Host ''
Write-Host 'The Presence • запуск связи на ноутбуке' -ForegroundColor White
Write-Host "Папка: $here" -ForegroundColor DarkGray

$bridge = $null
foreach ($name in 'bridge9.py', 'bridge8.py', 'bridge7.py', 'bridge6.py', 'bridge5.py') {
    if (Test-Path -LiteralPath (Join-Path $here $name)) { $bridge = Join-Path $here $name; break }
}
if (-not $bridge) {
    Write-Err 'Рядом со скриптом нет bridge8.py (или bridge9.py).'
    Write-Warn2 'Распакуй архив Presence-8-Alienware.zip (bridge8.py, lines.json, lore.json) в эту папку — туда, где лежат pc.pem, alienware.pem и alienware.key.'
    exit 1
}
Write-Ok "Мост: $(Split-Path -Leaf $bridge)"
if ('bridge8.py','bridge9.py' -notcontains (Split-Path -Leaf $bridge)) {
    Write-Warn2 'Это не bridge8.py: мод ждёт протокол presence/8 chat, старый мост не ответит на реплики.'
}

$missing = @('pc.pem', 'alienware.pem', 'alienware.key') |
    Where-Object { -not (Test-Path -LiteralPath (Join-Path $here $_)) }
if ($missing) {
    Write-Err ("Нет файлов сертификатов: " + ($missing -join ', '))
    Write-Warn2 'Они должны лежать рядом с bridge8.py (папка этапа 4). Без них Minecraft не подключится.'
    exit 1
}

$ips = @()
try {
    $ips = @(Get-NetIPAddress -AddressFamily IPv4 -ErrorAction Stop |
        Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
        Select-Object -ExpandProperty IPAddress)
} catch {
    $ips = @([System.Net.Dns]::GetHostAddresses([System.Net.Dns]::GetHostName()) |
        Where-Object { $_.AddressFamily -eq 'InterNetwork' } |
        ForEach-Object { $_.IPAddressToString })
}
if ($ips -notcontains $ExpectedIp) {
    Write-Warn2 "Адрес ноутбука сейчас: $($ips -join ', '). Мод ждёт $ExpectedIp."
    Write-Warn2 'Если Wi-Fi сменил адрес, связь не заработает: проверь IP или поправь мод.'
}

$python = $null
$pyLauncher = Get-Command py -ErrorAction SilentlyContinue
$pythonCmd = Get-Command python -ErrorAction SilentlyContinue
if ($pyLauncher) { $python = @($pyLauncher.Source, '-3') }
elseif ($pythonCmd) { $python = @($pythonCmd.Source) }
else {
    Write-Err 'Не найден Python. Установи Python 3 с python.org (галочка Add to PATH).'
    exit 1
}
Write-Ok "Python: $($python -join ' ')"

# Мост bridge8 умеет только выбирать готовую реплику. bridge9 добавляет
# presence/9 say — существо придумывает фразу само. Строим его один раз.
if ((Split-Path -Leaf $bridge) -eq 'bridge8.py' -and (Test-Path -LiteralPath (Join-Path $here 'patch-bridge.py'))) {
    Write-Step 'Достраиваю мост: он сможет придумывать фразы сам (presence/9 say)'
    $patchArgs = @((Join-Path $here 'patch-bridge.py'))
    if ($python.Count -gt 1) { $patchArgs = @($python[1]) + $patchArgs }
    try {
        & $python[0] @patchArgs | ForEach-Object { Write-Host "    $_" }
    } catch {
        Write-Warn2 'Не удалось достроить мост, остаёмся на bridge8.py'
    }
    if (Test-Path -LiteralPath (Join-Path $here 'bridge9.py')) {
        $bridge = Join-Path $here 'bridge9.py'
        Write-Ok "Мост: bridge9.py"
    }
}

# --- уже запущенное ----------------------------------------------------------

$already = @(Get-ProcessByCommand 'bridge9.py') + @(Get-ProcessByCommand 'bridge8.py')
if ($already.Count -gt 0) {
    Write-Warn2 "Мост уже запущен (PID $($already.ProcessId -join ', ')). Останавливаю старый."
    $already | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 1
}

# --- Qwen --------------------------------------------------------------------

# Облачная модель включается только если рядом лежат llm.ini (enabled=1) и llm.key.
$remote = $false
$iniPath = Join-Path $here 'llm.ini'
$keyPath = Join-Path $here 'llm.key'
if (Test-Path -LiteralPath $iniPath) {
    $enabled = (Get-Content -LiteralPath $iniPath | Where-Object { $_ -match '^\s*enabled\s*=' } | Select-Object -First 1)
    $enabled = if ($enabled) { ($enabled -split '=', 2)[1].Trim() } else { '0' }
    if ($enabled -eq '1') {
        if ((Test-Path -LiteralPath $keyPath) -and ((Get-Content -LiteralPath $keyPath -Raw).Trim().Length -ge 10)) {
            $remote = $true
        } else {
            Write-Warn2 'llm.ini просит облако, но ключа в llm.key нет — работаю на локальной модели.'
        }
    }
}
if ($remote) {
    $LocalLlmPort = 49391
    Write-Ok 'Облачная модель включена: локальная на 127.0.0.1:49391, прокси на 127.0.0.1:49381'
}

$llamaExe = Find-Exe 'llama-server.exe'
# Если рядом лежит 3B — она умнее 1.5B при той же скорости на этом ноутбуке.
$qwenModel = Find-File 'qwen2.5-3b-instruct-q4_k_m.gguf' @()
if (-not $qwenModel) {
    $qwenModel = Find-File 'qwen2.5-1.5b-instruct-q4_k_m.gguf' @('D:\PresenceLaptop\qwen2.5-1.5b-instruct-q4_k_m.gguf')
}

$llama = $null
if (-not $llamaExe) {
    Write-Warn2 'llama-server.exe не найден — пропускаю Qwen. Диалоги будут локальными, без модели.'
} elseif (-not $qwenModel) {
    Write-Warn2 'Файл qwen2.5-1.5b-instruct-q4_k_m.gguf не найден — пропускаю Qwen.'
} elseif (Test-Port $LocalLlmPort) {
    Write-Ok "Qwen уже слушает 127.0.0.1:$LocalLlmPort"
} else {
    Write-Step "Запускаю Qwen: $llamaExe"
    $llamaArgs = @(
        '-m', "`"$qwenModel`"",
        '--host', '127.0.0.1',
        '--port', "$LocalLlmPort",
        '-c', '2048',
        '-ngl', '99'
    )
    $llamaLog = Join-Path $logDir 'qwen.log'
    $llama = Start-Process -FilePath $llamaExe -ArgumentList $llamaArgs -PassThru -WindowStyle Hidden `
        -WorkingDirectory (Split-Path -Parent $llamaExe) `
        -RedirectStandardOutput $llamaLog -RedirectStandardError (Join-Path $logDir 'qwen.err.log')
    if (-not (Wait-Port $LocalLlmPort 120 'Qwen')) {
        Write-Warn2 "Qwen не поднялся. Смотри $llamaLog"
    }
}

# --- прокси облачной модели ---------------------------------------------------

$proxy = $null
if ($remote) {
    if (Test-Port $LlmPort) {
        Write-Ok "Порт $LlmPort уже занят — считаю, что прокси запущен"
    } else {
        Write-Step 'Запускаю прокси облака и локальной модели'
        $proxyLog = Join-Path $logDir 'llm.log'
        $proxy = Start-Process -FilePath $python[0] -ArgumentList (@($python[1], 'llm-proxy.py', '--port', "$LlmPort", '--local-port', "$LocalLlmPort") | Where-Object { $_ }) `
            -PassThru -WindowStyle Hidden -WorkingDirectory $here `
            -RedirectStandardOutput $proxyLog -RedirectStandardError (Join-Path $logDir 'llm.err.log')
        if (-not (Wait-Port $LlmPort 40 'Прокси')) {
            Write-Warn2 "Прокси не поднялся. Смотри $proxyLog"
        }
    }
}

# --- Whisper -----------------------------------------------------------------

$whisperExe = Find-Exe 'whisper-server.exe'
if (-not $whisperExe) { $whisperExe = Find-ExeLike '*whisper*server*.exe' }
$whisperModel = Find-File 'ggml-base.bin' @()

$whisper = $null
if (-not $whisperExe -or -not $whisperModel) {
    Write-Warn2 'whisper-server.exe или ggml-base.bin не найдены — распознавание речи будет недоступно.'
} elseif (Test-Port $WhisperPort) {
    Write-Ok "Whisper уже слушает 127.0.0.1:$WhisperPort"
} else {
    Write-Step "Запускаю Whisper: $whisperExe"
    $whisperArgs = @(
        '-m', "`"$whisperModel`"",
        '--host', '127.0.0.1',
        '--port', "$WhisperPort",
        '-t', '4',
        '-l', 'ru'
    )
    $whisperLog = Join-Path $logDir 'whisper.log'
    $whisper = Start-Process -FilePath $whisperExe -ArgumentList $whisperArgs -PassThru -WindowStyle Hidden `
        -WorkingDirectory (Split-Path -Parent $whisperExe) `
        -RedirectStandardOutput $whisperLog -RedirectStandardError (Join-Path $logDir 'whisper.err.log')
    if (-not (Wait-Port $WhisperPort 90 'Whisper')) {
        Write-Warn2 "Whisper не поднялся. Смотри $whisperLog"
    }
}

# --- мост --------------------------------------------------------------------

Write-Host ''
Write-Step "Запускаю мост $([System.IO.Path]::GetFileName($bridge)) (TLS :$BridgePort)"
Write-Warn2 'Окно должно оставаться открытым, пока играешь. Ctrl+C — остановить всё.'
Write-Host ''

$bridgeLog = Join-Path $logDir 'bridge.log'
$exitCode = -1
Push-Location $here
try {
    if ($python.Count -gt 1) {
        & $python[0] $python[1] $bridge 2>&1 | Tee-Object -FilePath $bridgeLog
    } else {
        & $python[0] $bridge 2>&1 | Tee-Object -FilePath $bridgeLog
    }
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
    foreach ($process in @($llama, $whisper, $proxy)) {
        if ($process -and -not $process.HasExited) {
            Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
        }
    }
}

Write-Host ''
Write-Warn2 "Мост завершился (код $exitCode). Логи: $logDir"
