#Requires -Version 5.1
# Останавливает связь: мост, Qwen и Whisper.

$stopped = 0

Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
    Where-Object {
        ($_.CommandLine -and $_.CommandLine -match 'bridge\d*\.py|llm-proxy\.py') -or
        ($_.Name -in @('llama-server.exe', 'whisper-server.exe'))
    } |
    ForEach-Object {
        try {
            Stop-Process -Id $_.ProcessId -Force -ErrorAction Stop
            Write-Host "[+] Остановлено: $($_.Name) (PID $($_.ProcessId))" -ForegroundColor Green
            $script:stopped++
        } catch {
            Write-Host "[!] Не удалось остановить PID $($_.ProcessId)" -ForegroundColor Yellow
        }
    }

if ($script:stopped -eq 0) {
    Write-Host 'Связь и так не запущена.' -ForegroundColor Yellow
} else {
    Write-Host 'Связь остановлена.' -ForegroundColor Green
}
