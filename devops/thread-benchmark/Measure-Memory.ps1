
param(
    [string]$ThreadType = "platform",
    [int]$TaskCount = 500
)

$javaPath = (Get-Command java).Source
$javaFile = "ThreadBenchmark"

Write-Host "Starting $ThreadType thread benchmark..."
Write-Host "Tasks: $TaskCount"

$outputFile = Join-Path $env:TEMP "gridweaver-benchmark-output.txt"
$errorFile = Join-Path $env:TEMP "gridweaver-benchmark-error.txt"

$process = Start-Process -FilePath $javaPath `
    -ArgumentList "$javaFile $ThreadType $TaskCount" `
    -WorkingDirectory $PSScriptRoot `
    -RedirectStandardOutput $outputFile `
    -RedirectStandardError $errorFile `
    -PassThru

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

$benchmarkOutput = Get-Content $outputFile -Raw
$errorOutput = Get-Content $errorFile -Raw

Write-Host ""
Write-Host $benchmarkOutput

$process.Refresh()

if ($null -ne $process.ExitCode -and $process.ExitCode -ne 0) {
    Write-Host "Java benchmark failed:"
    Write-Host $errorOutput
    exit 1
}

function Get-Metric {
    param([string]$Pattern)

    $match = [regex]::Match($benchmarkOutput, $Pattern)

    if ($match.Success) {
        return $match.Groups[1].Value
    }

    return ""
}

$executionTime = Get-Metric 'Execution Time\s*:\s*([0-9.]+)'
$cpuTime = Get-Metric 'CPU Time\s*:\s*([0-9.]+)'
$heapBefore = Get-Metric 'Heap Before\s*:\s*([0-9.]+)'
$heapAfter = Get-Metric 'Heap After\s*:\s*([0-9.]+)'
$peakTasks = Get-Metric 'Peak Active Tasks\s*:\s*(\d+)'
$throughput = Get-Metric 'Throughput\s*:\s*([0-9.]+)'

if ([string]::IsNullOrWhiteSpace($executionTime)) {
    Write-Host "Could not read benchmark results."
    exit 1
}

$resultsFolder = Join-Path $PSScriptRoot "results"

New-Item -ItemType Directory -Path $resultsFolder -Force | Out-Null

$csvPath = Join-Path $resultsFolder "thread-benchmark-results.csv"

$result = [PSCustomObject]@{
    Timestamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    ThreadType = $ThreadType
    TaskCount = $TaskCount
    ExecutionTimeSeconds = $executionTime
    CPUTimeSeconds = $cpuTime
    HeapBeforeMB = $heapBefore
    HeapAfterMB = $heapAfter
    PeakActiveTasks = $peakTasks
    ThroughputTasksPerSecond = $throughput
    PeakProcessMemoryMB = [math]::Round($peakMemoryMB, 2)
    MeasurementDurationSeconds = [math]::Round($duration, 2)
}

if (Test-Path $csvPath) {
    $result | Export-Csv -Path $csvPath -Append -NoTypeInformation
} else {
    $result | Export-Csv -Path $csvPath -NoTypeInformation
}

Write-Host ""
Write-Host "===== CSV RESULTS SAVED ====="
Write-Host "File: $csvPath"
Write-Host "Peak Process Memory: $($result.PeakProcessMemoryMB) MB"
Write-Host "============================="

Remove-Item $outputFile, $errorFile -ErrorAction SilentlyContinue