
import java.lang.management.ManagementFactory;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class ThreadBenchmark {

    private static final int DELAY_MS = 200;
    private static final int WARMUP_TASKS = 100;

    public static void main(String[] args) throws Exception {

        if (args.length < 2) {
            System.out.println("Usage: java ThreadBenchmark <platform|virtual> <task-count>");
            return;
        }

        String threadType = args[0];
        int taskCount = Integer.parseInt(args[1]);

        if (taskCount <= 0) {
            System.out.println("Task count must be positive.");
            return;
        }

        if (!threadType.equalsIgnoreCase("platform")
                && !threadType.equalsIgnoreCase("virtual")) {
            System.out.println("Choose platform or virtual.");
            return;
        }

        // JVM warm-up inside the same process
        int warmupCount = Math.min(taskCount, WARMUP_TASKS);

        System.out.println("Starting JVM warm-up...");
        System.out.println("Warm-up tasks: " + warmupCount);

        runTasks(threadType, warmupCount);

        System.out.println("Warm-up completed.");
        System.out.println("Starting actual benchmark...");

        AtomicInteger activeTasks = new AtomicInteger(0);
        AtomicInteger peakTasks = new AtomicInteger(0);

        Runtime runtime = Runtime.getRuntime();

        long memoryBefore = runtime.totalMemory() - runtime.freeMemory();

        com.sun.management.OperatingSystemMXBean osBean =
            (com.sun.management.OperatingSystemMXBean)
            ManagementFactory.getOperatingSystemMXBean();

        long cpuBefore = osBean.getProcessCpuTime();
        long startTime = System.nanoTime();

        ExecutorService executor = createExecutor(threadType, taskCount);

        for (int i = 0; i < taskCount; i++) {
            executor.submit(() -> {

                int active = activeTasks.incrementAndGet();

                peakTasks.accumulateAndGet(active, Math::max);

                try {
                    Thread.sleep(DELAY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    activeTasks.decrementAndGet();
                }
            });
        }

        executor.shutdown();

        boolean completed = executor.awaitTermination(5, TimeUnit.MINUTES);

        long endTime = System.nanoTime();
        long cpuAfter = osBean.getProcessCpuTime();

        long memoryAfter = runtime.totalMemory() - runtime.freeMemory();

        if (!completed) {
            executor.shutdownNow();
            System.out.println("Benchmark timed out.");
            return;
        }

        double executionTime =
            (endTime - startTime) / 1_000_000_000.0;

        double cpuTime =
            (cpuAfter - cpuBefore) / 1_000_000_000.0;

        double throughput = taskCount / executionTime;

        System.out.println("\n===== THREAD BENCHMARK RESULTS =====");
        System.out.println("Thread Type       : " + threadType);
        System.out.println("Total Tasks       : " + taskCount);
        System.out.println("Execution Time    : " + executionTime + " seconds");
        System.out.println("CPU Time          : " + cpuTime + " seconds");
        System.out.println("Heap Before       : " + memoryBefore / (1024 * 1024) + " MB");
        System.out.println("Heap After        : " + memoryAfter / (1024 * 1024) + " MB");
        System.out.println("Peak Active Tasks : " + peakTasks.get());
        System.out.println("Throughput        : " + throughput + " tasks/second");
        System.out.println("====================================\n");
    }

    // Creates the required executor
    private static ExecutorService createExecutor(
            String threadType, int taskCount) {

        if (threadType.equalsIgnoreCase("platform")) {
            return Executors.newFixedThreadPool(taskCount);
        }

        return Executors.newThreadPerTaskExecutor(
            Thread.ofVirtual().factory()
        );
    }

    // Runs warm-up tasks before actual measurement
    private static void runTasks(String threadType, int taskCount)
            throws InterruptedException {

        ExecutorService executor = createExecutor(threadType, taskCount);

        for (int i = 0; i < taskCount; i++) {
            executor.submit(() -> {
                try {
                    Thread.sleep(DELAY_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        executor.shutdown();

        boolean completed = executor.awaitTermination(
            5, TimeUnit.MINUTES
        );

        if (!completed) {
            executor.shutdownNow();
            throw new RuntimeException("Warm-up timed out.");
        }
    }
}