

# GridWeaver – Java Thread Benchmark Report

## 1. Objective

The objective of this benchmark is to compare Java Platform Threads and Virtual Threads based on execution time, throughput, and process memory usage.

This experiment supports the GridWeaver DevOps task of evaluating Java concurrency approaches for handling large numbers of IoT tasks.

## 2. Testing Environment

- Operating System: Windows
- Programming Language: Java
- Java Version: 21.0.13
- Benchmark Tool: Custom Java ThreadBenchmark program
- Memory Measurement: PowerShell process monitoring
- Results Storage: CSV file

## 3. Benchmark Configuration

| Parameter | Value |
|---|---|
| Platform thread implementation | Fixed thread pool |
| Virtual thread implementation | New virtual thread per task |
| Number of tasks | 500 |
| Task delay | 200 milliseconds |
| Warm-up tasks | 100 |
| Measured runs | 5 per thread type |
| Test execution | Alternating platform and virtual |

Each Java benchmark process performs warm-up tasks before the actual measurement.

## 4. Benchmark Results

### Execution Time

| Metric | Platform Threads | Virtual Threads |
|---|---:|---:|
| Average | 0.3255 seconds | 0.2243 seconds |
| Median | 0.3307 seconds | 0.2249 seconds |

Virtual threads achieved approximately 32% lower median execution time in this experiment.

### Process Memory Usage

| Metric | Platform Threads | Virtual Threads |
|---|---:|---:|
| Average | 73.29 MB | 46.92 MB |
| Median | 73.32 MB | 46.84 MB |

Virtual threads showed approximately 36.1% lower median process memory usage.

## 5. Observations

1. Both thread implementations successfully completed all 500 tasks.
2. Virtual threads achieved lower execution times in the measured runs.
3. Virtual threads showed lower process memory usage in this experiment.
4. The benchmark successfully recorded results automatically in CSV format.
5. The JVM warm-up phase runs inside each benchmark process before measurement.

## 6. Limitations

- Results depend on the hardware, operating system, JVM, and workload.
- The workload uses a 200-millisecond sleep and primarily represents blocking tasks.
- Process memory is measured using Windows Working Set sampling and is not the same as Java heap memory.
- Memory sampling can miss brief peaks.
- Platform threads use a fixed thread pool sized to the task count.
- The benchmark uses five measured runs, so additional repetitions would improve confidence.
- Test order alternates consistently but is not randomized.
- These results should not be treated as production performance guarantees.

## 7. Conclusion

In the tested 500-task workload, Java Virtual Threads achieved lower median execution time and lower measured process memory usage than Platform Threads.

Virtual threads are therefore promising for GridWeaver workloads involving many concurrent blocking operations.

Further testing with larger workloads and the integrated GridWeaver backend is required before making production architecture decisions.

## 8. Generated Results

Raw benchmark measurements are stored in:

`results/thread-benchmark-results.csv`

The benchmark can be executed using:

```powershell
.\Run-RepeatedTests.ps1 -TaskCount 500 -Runs 5
```