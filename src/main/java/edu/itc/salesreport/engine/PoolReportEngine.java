package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.CsvTransactionParser;
import edu.itc.salesreport.ingest.InvalidRowException;
import edu.itc.salesreport.ingest.TransactionParser;
import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Lab-04 output: one task per file. Each task fills its OWN accumulator
 * (nothing is shared), the results are merged after all futures complete.
 */
public final class PoolReportEngine implements ReportEngine {
    private final TransactionParser parser = new CsvTransactionParser();
    private final int threads;

    public PoolReportEngine(int threads) {
        this.threads = threads;
    }

    /** The partial result of one file. */
    record FileResult(String branch, BranchAccumulator totals,
                      List<String> invalidRows) {}

    @Override
    public MonthlyReport generate(YearMonth month, Path dataDir) {
        List<Path> files = MonthFiles.files(month, dataDir);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<FileResult>> futures = new ArrayList<>();
            for (Path file : files) {
                futures.add(pool.submit(() -> readFile(file)));
            }
            var branches = new TreeMap<String, BranchAccumulator>();
            var invalidRows = new ArrayList<String>();
            for (Future<FileResult> future : futures) {
                FileResult r = future.get();      // waits for this task
                branches.computeIfAbsent(r.branch(),
                        b -> new BranchAccumulator()).merge(r.totals());
                invalidRows.addAll(r.invalidRows());
            }
            return ReportAssembler.assemble(month, branches, invalidRows);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        } finally {
            pool.shutdown();
        }
    }

    private FileResult readFile(Path file) {
        String name = file.getFileName().toString();
        var acc = new BranchAccumulator();
        var invalid = new ArrayList<String>();
        List<String> lines = MonthFiles.readLines(file);
        for (int i = 1; i < lines.size(); i++) {
            try {
                acc.add(parser.parse(lines.get(i)));
            } catch (InvalidRowException e) {
                invalid.add("invalid row " + name + ":" + (i + 1));
            }
        }
        return new FileResult(name.substring(0, name.indexOf('-')), acc,
                invalid);
    }
}
