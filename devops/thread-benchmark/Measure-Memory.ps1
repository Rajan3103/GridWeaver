
param(
    [string]$ThreadType = "platform",
    [int]$TaskCount = 500
)

$javaPath = (Get-Command java).Source
$javaFile = "ThreadBenchmark"

Write-Host "Starting $ThreadType thread benchmark..."
Write-Host "Tasks: $TaskCount"

$process = Start-Process -FilePath $javaPath `
    -ArgumentList "$javaFile $ThreadType $TaskCount" `
    -WorkingDirectory $PSScriptRoot `
    -PassThru `
    -NoNewWindow

$peakMemoryMB = 0
$startTime = Get-Date

while (-not $process.HasExited) {
    $process.Refresh()

    if (-not $process.HasExited) {
        $memoryMB = $process.WorkingSet64 / 1MB

        if ($memoryMB -gt $peakMemoryMB) {
            $peakMemoryMB = $memoryMB
        }
    }

    Start-Sleep -Milliseconds 20
}

$process.WaitForExit()
$duration = ((Get-Date) - $startTime).TotalSeconds

Write-Host ""
Write-Host "===== PROCESS MEMORY RESULTS ====="
Write-Host "Thread Type      : $ThreadType"
Write-Host "Tasks            : $TaskCount"
Write-Host ("Peak Memory      : {0:N2} MB" -f $peakMemoryMB)
Write-Host ("Duration         : {0:N2} seconds" -f $duration)
Write-Host "=================================="