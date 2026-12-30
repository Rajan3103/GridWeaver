
param(
    [int]$TaskCount = 500,
    [int]$Runs = 5
)

$results = @()

$threadTypes = @("platform", "virtual")

foreach ($threadType in $threadTypes) {

    Write-Host ""
    Write-Host "Testing $threadType threads..."

    for ($i = 1; $i -le $Runs; $i++) {

        Write-Host ""
        Write-Host "Run $i of $Runs"

        & "$PSScriptRoot\Measure-Memory.ps1" `
            -ThreadType $threadType `
            -TaskCount $TaskCount

        if ($LASTEXITCODE -ne 0) {
            Write-Host "Benchmark failed. Stopping tests."
            exit 1
        }
    }
}

$csvPath = Join-Path $PSScriptRoot "results\thread-benchmark-results.csv"

$allResults = Import-Csv $csvPath

foreach ($threadType in $threadTypes) {

    $runsForType = @(
        $allResults |
        Where-Object {
            $_.ThreadType -eq $threadType -and
            [int]$_.TaskCount -eq $TaskCount
        } |
        Select-Object -Last $Runs
    )

    if ($runsForType.Count -ne $Runs) {
        Write-Host "Expected $Runs results for $threadType, found $($runsForType.Count)."
        exit 1
    }

    $times = @($runsForType | ForEach-Object {
        [double]$_.ExecutionTimeSeconds
    } | Sort-Object)

    $memories = @($runsForType | ForEach-Object {
        [double]$_.PeakProcessMemoryMB
    } | Sort-Object)

    $middle = [math]::Floor($Runs / 2)

    if ($Runs % 2 -eq 1) {
        $medianTime = $times[$middle]
        $medianMemory = $memories[$middle]
    } else {
        $medianTime = ($times[$middle - 1] + $times[$middle]) / 2
        $medianMemory = ($memories[$middle - 1] + $memories[$middle]) / 2
    }

    Write-Host ""
    Write-Host "===== $threadType SUMMARY ====="
    Write-Host "Runs: $Runs"
    Write-Host ("Average execution time: {0:N4} seconds" -f (($times | Measure-Object -Average).Average))
    Write-Host ("Median execution time: {0:N4} seconds" -f $medianTime)
    Write-Host ("Median peak memory: {0:N2} MB" -f $medianMemory)
}

Write-Host ""
Write-Host "Repeated benchmark testing completed."