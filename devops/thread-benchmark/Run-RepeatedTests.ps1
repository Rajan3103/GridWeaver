
param(
    [int]$TaskCount = 500,
    [int]$Runs = 5
)

$results = @()
$threadTypes = @("platform", "virtual")

Write-Host "===== WARM-UP TESTS ====="

# One warm-up run for each thread type
foreach ($threadType in $threadTypes) {

    Write-Host ""
    Write-Host "Warm-up: $threadType threads"

    & "$PSScriptRoot\Measure-Memory.ps1" `
        -ThreadType $threadType `
        -TaskCount $TaskCount
}

Write-Host ""
Write-Host "===== MEASURED TESTS ====="

# Alternate platform and virtual thread tests
for ($i = 1; $i -le $Runs; $i++) {

    Write-Host ""
    Write-Host "===== RUN $i OF $Runs ====="

    foreach ($threadType in $threadTypes) {

        Write-Host ""
        Write-Host "Testing $threadType threads"

        & "$PSScriptRoot\Measure-Memory.ps1" `
            -ThreadType $threadType `
            -TaskCount $TaskCount

        if ($LASTEXITCODE -ne 0) {
            Write-Host "Benchmark failed. Stopping tests."
            exit 1
        }
    }
}

# Read saved results
$csvPath = Join-Path $PSScriptRoot "results\thread-benchmark-results.csv"
$allResults = Import-Csv $csvPath

Write-Host ""
Write-Host "===== FINAL BENCHMARK SUMMARY ====="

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

    $times = @(
        $runsForType |
        ForEach-Object { [double]$_.ExecutionTimeSeconds } |
        Sort-Object
    )

    $memories = @(
        $runsForType |
        ForEach-Object { [double]$_.PeakProcessMemoryMB } |
        Sort-Object
    )

    $middle = [math]::Floor($Runs / 2)

    if ($Runs % 2 -eq 1) {
        $medianTime = $times[$middle]
        $medianMemory = $memories[$middle]
    }
    else {
        $medianTime = ($times[$middle - 1] + $times[$middle]) / 2
        $medianMemory = ($memories[$middle - 1] + $memories[$middle]) / 2
    }

    $averageTime = ($times | Measure-Object -Average).Average
    $averageMemory = ($memories | Measure-Object -Average).Average

    Write-Host ""
    Write-Host "----- $threadType THREADS -----"
    Write-Host ("Average execution time: {0:N4} seconds" -f $averageTime)
    Write-Host ("Median execution time: {0:N4} seconds" -f $medianTime)
    Write-Host ("Average peak process memory: {0:N2} MB" -f $averageMemory)
    Write-Host ("Median peak process memory: {0:N2} MB" -f $medianMemory)
}

Write-Host ""
Write-Host "Repeated benchmark testing completed."