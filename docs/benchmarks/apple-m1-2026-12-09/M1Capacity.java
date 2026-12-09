import com.fredlin.trading.core.TradingCore;
import com.fredlin.trading.engine.MatchingEngine;
import com.fredlin.trading.journal.FileJournal;
import com.fredlin.trading.sim.MarketRegime;
import com.fredlin.trading.sim.MarketWorkload;
import com.fredlin.trading.sim.OrderGenerator;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class M1Capacity {
    private static final String SYMBOL = "DEMO";
    private static final long SECOND = 1_000_000_000L;
    private static final int BATCH = Integer.getInteger("capacity.batch", 256);
    private static final com.sun.management.OperatingSystemMXBean OS =
            (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    private static final java.lang.management.ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private record Sample(long commands, long successful, long checksum, long cpu, long force,
                          long[] latencies, boolean exhausted) {}
    private static final class ForceMeter implements java.util.function.LongConsumer {
        long nanos;
        @Override public void accept(long duration) { nanos += duration; }
    }
    private static final class PostingCounter implements com.fredlin.trading.ledger.PostingSink {
        long count;
        @Override public void accept(com.fredlin.trading.ledger.Posting posting) { count++; }
    }
    private record Shard(FileJournal journal, TradingCore core, ForceMeter meter, PostingCounter postings) implements AutoCloseable {
        @Override public void close() { journal.close(); }
    }

    public static void main(String[] args) throws Exception {
        boolean durable = args[0].equals("durable");
        int threads = Integer.parseInt(args[1]);
        int warmSeconds = Integer.parseInt(args[2]);
        int runSeconds = Integer.parseInt(args[3]);
        var gc = ManagementFactory.getGarbageCollectorMXBeans();
        int steps = durable ? Integer.getInteger("capacity.durableSteps", 700_000) : 75_000;
        var tape = MarketWorkload.generate(MarketRegime.NORMAL, MarketWorkload.Parameters.standard(steps), 1);
        if (!THREADS.isThreadCpuTimeSupported()) throw new IllegalStateException("Thread CPU time unavailable");
        if (!THREADS.isThreadCpuTimeEnabled()) THREADS.setThreadCpuTimeEnabled(true);
        var begin = new CompletableFuture<Long>();
        var ready = new CountDownLatch(threads);
        List<Shard> shards = new ArrayList<>();
        Path journalDirectory = durable ? Files.createTempDirectory(Path.of("."), "capacity-journals-") : null;
        try (var executor = Executors.newFixedThreadPool(threads)) {
            if (durable) {
                for (int i = 0; i < threads; i++) {
                    shards.add(openShard(journalDirectory.resolve("book-" + i + ".journal")));
                }
            }
            List<Future<Sample>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                var shard = durable ? shards.get(i) : null;
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    long first = begin.get();
                    long measure = first + warmSeconds * SECOND;
                    long cutoff = measure + runSeconds * SECOND;
                    return durable ? journaled(shard, tape, measure, cutoff) : match(tape, measure, cutoff);
                }));
            }
            try {
                ready.await();
                String barrier = System.getProperty("capacity.barrier");
                if (barrier != null) {
                    var directory = Path.of(barrier);
                    Files.createFile(directory.resolve("ready-" + System.getProperty("capacity.fork")));
                    long limit = System.nanoTime() + 25 * SECOND;
                    while (!Files.exists(directory.resolve("go"))) {
                        if (System.nanoTime() >= limit) throw new IllegalStateException("Timed out at process barrier");
                        Thread.sleep(1);
                    }
                }
            } catch (Exception failure) {
                begin.completeExceptionally(failure);
                throw failure;
            }
            long measureStart = System.nanoTime() + warmSeconds * SECOND;
            begin.complete(measureStart - warmSeconds * SECOND);
            TimeUnit.NANOSECONDS.sleep(Math.max(0, measureStart - System.nanoTime()));
            long processCpu = OS.getProcessCpuTime();
            long cpuStart = System.nanoTime();
            long gcStart = gc.stream().mapToLong(b -> Math.max(0, b.getCollectionTime())).sum();
            List<Sample> samples = new ArrayList<>();
            for (var future : futures) samples.add(future.get());
            long end = System.nanoTime();
            long elapsed = end - measureStart;
            double processCores = (OS.getProcessCpuTime() - processCpu) / (double) (end - cpuStart);
            long gcMs = gc.stream().mapToLong(b -> Math.max(0, b.getCollectionTime())).sum() - gcStart;
            long commands = samples.stream().mapToLong(Sample::commands).sum();
            long successes = samples.stream().mapToLong(Sample::successful).sum();
            long sum = samples.stream().mapToLong(Sample::checksum).sum();
            double workerCores = samples.stream().mapToLong(Sample::cpu).sum() / (double) elapsed;
            double forceFraction = samples.stream().mapToLong(Sample::force).sum() / (double) elapsed / threads;
            long[] latencies = samples.stream().flatMapToLong(s -> Arrays.stream(s.latencies())).sorted().toArray();
            double p99 = latencies.length == 0 ? 0 : latencies[(int) Math.ceil(latencies.length * .99) - 1] / 1e6;
            long smallest = samples.stream().mapToLong(Sample::commands).min().orElseThrow();
            long biggest = samples.stream().mapToLong(Sample::commands).max().orElseThrow();
            if (commands == 0 || samples.stream().anyMatch(Sample::exhausted) || (durable && sum <= 0)) {
                throw new IllegalStateException("Insufficient workload or no postings");
            }
            for (var shard : shards) {
                long indexed = shard.core.journalSequence();
                if (indexed <= 50 || shard.postings.count <= 200) throw new IllegalStateException("Durable shard did not process trades");
            }
            System.out.printf(Locale.ROOT,
                    "RESULT,%s,%d,%.3f,%.0f,%.0f,%.3f,%.3f,%.3f,%.3f,%d,%d,%d,%d%n",
                    args[0], threads, elapsed / 1e9, commands * 1e9 / elapsed, successes * 1e9 / elapsed,
                    processCores, workerCores, 100 * forceFraction, p99, gcMs, smallest, biggest, sum);
        } finally {
            for (var shard : shards) shard.close();
            if (journalDirectory != null) {
                for (int i = 0; i < threads; i++) {
                    Files.deleteIfExists(journalDirectory.resolve("book-" + i + ".journal"));
                }
                Files.deleteIfExists(journalDirectory);
            }
        }
    }

    private static Shard openShard(Path path) {
        var meter = new ForceMeter();
        var journal = new FileJournal(path, FileJournal.FsyncPolicy.GROUP, meter);
        try {
            var postings = new PostingCounter();
            var core = new TradingCore(SYMBOL, journal, postings);
            for (String client : OrderGenerator.clientIds("C", 50)) core.deposit(client, 10_000_000_000L, 10_000_000L);
            core.flush();
            return new Shard(journal, core, meter, postings);
        } catch (RuntimeException problem) {
            journal.close();
            throw problem;
        }
    }

    private static Sample match(List<MarketWorkload.Command> tape, long measure, long cutoff) {
        long commands = 0, successful = 0, checksum = 0;
        long cpuStart = -1;
        for (long now; (now = System.nanoTime()) < cutoff;) {
            boolean measuring = now >= measure;
            if (measuring && cpuStart < 0) cpuStart = THREADS.getCurrentThreadCpuTime();
            var engine = new MatchingEngine(SYMBOL);
            long passSuccess = 0;
            for (var command : tape) {
                passSuccess += switch (command) {
                    case MarketWorkload.Place p -> engine.place(p.order()).accepted() ? 1 : 0;
                    case MarketWorkload.Cancel c -> engine.cancel(c.orderId(), c.clientId()).cancelled() ? 1 : 0;
                    case MarketWorkload.Modify m -> engine.modify(m.orderId(), m.clientId(), m.newPrice(), m.newQuantity()).modified() ? 1 : 0;
                };
            }
            if (measuring) {
                commands += tape.size();
                successful += passSuccess;
                checksum += engine.lastSequence();
            }
        }
        return new Sample(commands, successful, checksum, THREADS.getCurrentThreadCpuTime() - cpuStart, 0, new long[0], false);
    }

    private static Sample journaled(Shard shard, List<MarketWorkload.Command> tape, long measure, long cutoff) {
        int offset = 0;
        long commands = 0, successful = 0;
        long cpuStart = -1, forceStart = 0;
        long[] latencies = new long[(tape.size() + BATCH - 1) / BATCH];
        int measuredBatches = 0;
        for (long now; (now = System.nanoTime()) < cutoff && offset < tape.size();) {
            boolean measuring = now >= measure;
            if (measuring && cpuStart < 0) {
                cpuStart = THREADS.getCurrentThreadCpuTime();
                forceStart = shard.meter.nanos;
            }
            int stop = Math.min(offset + BATCH, tape.size());
            int count = stop - offset;
            long batchSuccess = 0;
            while (offset < stop) {
                batchSuccess += switch (tape.get(offset++)) {
                    case MarketWorkload.Place p -> shard.core.place(p.order()).accepted() ? 1 : 0;
                    case MarketWorkload.Cancel c -> shard.core.cancel(c.orderId(), c.clientId()).cancelled() ? 1 : 0;
                    case MarketWorkload.Modify m -> shard.core.modify(m.orderId(), m.clientId(), m.newPrice(), m.newQuantity()).modified() ? 1 : 0;
                };
            }
            shard.core.flush();
            if (measuring) {
                commands += count;
                successful += batchSuccess;
                latencies[measuredBatches++] = System.nanoTime() - now;
            }
        }
        return new Sample(commands, successful, shard.core.journalSequence(),
                THREADS.getCurrentThreadCpuTime() - cpuStart, shard.meter.nanos - forceStart,
                Arrays.copyOf(latencies, measuredBatches), offset == tape.size());
    }
}
