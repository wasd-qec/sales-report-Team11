package edu.itc.salesreport.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import edu.itc.salesreport.ingest.SalesDataGenerator;
import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Path;
import java.time.Duration;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BoundedBufferTest {
    static final int PRODUCERS = 4;
    static final int CONSUMERS = 4;
    static final int ITEMS = 25_000;          // per producer
    static final long POISON = -1L;

    @RepeatedTest(10)
    void everyItemArrivesExactlyOnce() {
        BoundedBuffer<Long> buffer = new BoundedBuffer<>(16);
        AtomicLong received = new AtomicLong();
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            List<Thread> threads = new ArrayList<>();
            for (int p = 0; p < PRODUCERS; p++) {
                threads.add(Thread.ofPlatform().start(() -> {
                    try {
                        for (long i = 1; i <= ITEMS; i++) {
                            buffer.put(i);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            List<Thread> consumers = new ArrayList<>();
            for (int c = 0; c < CONSUMERS; c++) {
                consumers.add(Thread.ofPlatform().start(() -> {
                    try {
                        for (Long x = buffer.take(); x != POISON;
                                x = buffer.take()) {
                            received.addAndGet(x);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            for (Thread t : threads) {
                t.join();
            }
            for (int c = 0; c < CONSUMERS; c++) {
                buffer.put(POISON);          // one poison pill each
            }
            for (Thread t : consumers) {
                t.join();
            }
        });
        long perProducer = (long) ITEMS * (ITEMS + 1) / 2;
        assertEquals(PRODUCERS * perProducer, received.get());
    }

    @RepeatedTest(10)
    void conditionBufferEveryItemArrivesExactlyOnce() {
        ConditionBuffer<Long> buffer = new ConditionBuffer<>(16);
        AtomicLong received = new AtomicLong();
        assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
            List<Thread> threads = new ArrayList<>();
            for (int p = 0; p < PRODUCERS; p++) {
                threads.add(Thread.ofPlatform().start(() -> {
                    try {
                        for (long i = 1; i <= ITEMS; i++) {
                            buffer.put(i);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            List<Thread> consumers = new ArrayList<>();
            for (int c = 0; c < CONSUMERS; c++) {
                consumers.add(Thread.ofPlatform().start(() -> {
                    try {
                        for (Long x = buffer.take(); x != POISON;
                                x = buffer.take()) {
                            received.addAndGet(x);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            for (Thread t : threads) {
                t.join();
            }
            for (int c = 0; c < CONSUMERS; c++) {
                buffer.put(POISON);
            }
            for (Thread t : consumers) {
                t.join();
            }
        });
        long perProducer = (long) ITEMS * (ITEMS + 1) / 2;
        assertEquals(PRODUCERS * perProducer, received.get());
    }

    @Test
    void producerConsumerEngineMatchesSequential(@TempDir Path dataDir) {
        YearMonth month = YearMonth.of(2026, 9);
        new SalesDataGenerator().generate(month, 300, 42L, dataDir);
        MonthlyReport expected = new SequentialReportEngine().generate(month, dataDir);
        MonthlyReport actual = new ProducerConsumerReportEngine(4, 64).generate(month, dataDir);
        assertEquals(expected, actual);
    }
}
