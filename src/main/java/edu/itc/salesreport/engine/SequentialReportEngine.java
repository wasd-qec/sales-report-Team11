package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.CsvTransactionParser;
import edu.itc.salesreport.ingest.InvalidRowException;
import edu.itc.salesreport.ingest.TransactionParser;
import edu.itc.salesreport.model.BranchSummary;
import edu.itc.salesreport.model.MonthlyReport;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** Single-threaded baseline: every concurrent engine must match it. */
public final class SequentialReportEngine implements ReportEngine {
    private final TransactionParser parser = new CsvTransactionParser();

    @Override
    public MonthlyReport generate(YearMonth month, Path dataDir) {
        var branches = new TreeMap<String, BranchAccumulator>();
        var anomalies = new ArrayList<String>();
        for (Path file : files(month, dataDir)) {
            String name = file.getFileName().toString();
            String branch = name.substring(0, name.indexOf('-'));
            var acc = branches.computeIfAbsent(branch,
                    b -> new BranchAccumulator());
            List<String> lines = readLines(file);
            for (int i = 1; i < lines.size(); i++) {
                try {
                    acc.add(parser.parse(lines.get(i)));
                } catch (InvalidRowException e) {
                    anomalies.add("invalid row " + name + ":" + (i + 1));
                }
            }
        }
        var chain = new BranchAccumulator();
        var summaries = new ArrayList<BranchSummary>();
        branches.forEach((b, acc) -> {
            summaries.add(acc.toSummary(b));
            anomalies.addAll(dayAnomalies(b, acc.dailyRevenue()));
            chain.merge(acc);
        });
        return new MonthlyReport(month, List.copyOf(summaries),
                chain.toSummary("CHAIN"), List.copyOf(anomalies));
    }

    static List<Path> files(YearMonth month, Path dataDir) {
        try (Stream<Path> s = Files.list(dataDir.resolve(month.toString()))) {
            return s.filter(p -> p.toString().endsWith(".csv"))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Days whose revenue is more than 3 standard deviations from the mean. */
    static List<String> dayAnomalies(String branch,
                                     Map<LocalDate, BigDecimal> days) {
        double[] v = days.values().stream()
                .mapToDouble(BigDecimal::doubleValue).toArray();
        double mean = java.util.Arrays.stream(v).average().orElse(0);
        double sd = Math.sqrt(java.util.Arrays.stream(v)
                .map(x -> (x - mean) * (x - mean)).average().orElse(0));
        return new TreeMap<>(days).entrySet().stream()
                .filter(e -> sd > 0 && Math.abs(
                        e.getValue().doubleValue() - mean) > 3 * sd)
                .map(e -> branch + " " + e.getKey() + " revenue "
                        + e.getValue() + " deviates > 3 sd")
                .toList();
    }
}
