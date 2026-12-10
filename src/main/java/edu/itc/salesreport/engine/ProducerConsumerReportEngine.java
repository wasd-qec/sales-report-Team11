package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.CsvTransactionParser;
import edu.itc.salesreport.ingest.InvalidRowException;
import edu.itc.salesreport.ingest.TransactionParser;
import edu.itc.salesreport.model.MonthlyReport;
import edu.itc.salesreport.model.SaleTransaction;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Producer-consumer report engine backed by BoundedBuffer with poison pills.
 */
public final class ProducerConsumerReportEngine implements ReportEngine {
    private record Item(SaleTransaction tx) {}

    private static final Item POISON = new Item(null);
    private final TransactionParser parser = new CsvTransactionParser();
    private final int consumers;
    private final int capacity;

    public ProducerConsumerReportEngine(int consumers, int capacity) {
        this.consumers = consumers;
        this.capacity = capacity;
    }

    @Override
    public MonthlyReport generate(YearMonth month, Path dataDir) {
        List<Path> files = MonthFiles.files(month, dataDir);
        BoundedBuffer<Item> buffer = new BoundedBuffer<>(capacity);
        ConcurrentLinkedQueue<String> invalidRows = new ConcurrentLinkedQueue<>();
        List<Map<String, BranchAccumulator>> consumerMaps = new ArrayList<>(consumers);

        Thread producer = Thread.ofPlatform().name("pc-producer").start(() -> {
            try {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    List<String> lines = MonthFiles.readLines(file);
                    for (int i = 1; i < lines.size(); i++) {
                        try {
                            buffer.put(new Item(parser.parse(lines.get(i))));
                        } catch (InvalidRowException e) {
                            invalidRows.add("invalid row " + name + ":" + (i + 1));
                        }
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                for (int c = 0; c < consumers; c++) {
                    try {
                        buffer.put(POISON);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        });

        List<Thread> workerThreads = new ArrayList<>(consumers);
        for (int c = 0; c < consumers; c++) {
            Map<String, BranchAccumulator> local = new TreeMap<>();
            consumerMaps.add(local);
            workerThreads.add(Thread.ofPlatform().name("pc-consumer-" + c).start(() -> {
                try {
                    for (Item item = buffer.take(); item != POISON; item = buffer.take()) {
                        SaleTransaction tx = item.tx();
                        local.computeIfAbsent(tx.branch(), b -> new BranchAccumulator()).add(tx);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        try {
            producer.join();
            for (Thread worker : workerThreads) {
                worker.join();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }

        Map<String, BranchAccumulator> merged = new TreeMap<>();
        for (Map<String, BranchAccumulator> local : consumerMaps) {
            local.forEach((branch, acc) ->
                    merged.computeIfAbsent(branch, b -> new BranchAccumulator()).merge(acc));
        }
        return ReportAssembler.assemble(month, merged, List.copyOf(invalidRows));
    }
}
