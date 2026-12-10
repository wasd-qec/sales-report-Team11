Software
 Engineering Concepts · Chapter 05


 

# Lab-05: Threads communication and synchronization


 

In Lab-04 every task of the Angkor Mart report engine had its own result. In this
 lab the threads **share** data. You first see, with numbers, that shared totals
 lose updates. Then you fix them with `synchronized`, with atomic variables and with
 `ConcurrentHashMap.merge`. You build `SharedTotalsReportEngine`, where all
 file tasks write into one thread-safe total per branch, a `CountDownLatch` waits for
 the tasks and a `Semaphore` limits open files, and you prove with a stress test that
 it always equals the sequential report. Finally you cause a deadlock, read it in a thread dump
 and fix it.


 
 synchronized · atomics · latch · semaphore 
 JDK 25 · Maven 3.9 · JUnit 6.1.3 
 one 3-hour lab session + about 3 hours of homework ·
 pairs 
 5 tasks + 1 challenge 
 
 

 
 **
 **How to work through this lab.** Work in pairs. Do the tasks in order: each one
 uses the previous one. Read the *Goal*, follow the *Steps*, compare with the
 *Expected output*, and tick the *Acceptance checklist* (it is saved in your
 browser). Keep the [chapter slides](Chapter-05.html) open: every task points to the
 slides it uses. Open a hint only when you are stuck for more than 10 minutes. Both partners
 commit under their own name; the Git history shows who did what. Plan: Setup and Tasks 1 to 3 in
 the lab session, Tasks 4 and 5 at home. 
 

 
 
 
 0 
 

## Setup


 20 min 
 
 
 
 
- **Tools.** Check the tools. `jcmd` comes with the JDK; you need
 it in Task 5. Write down your CPU model and the number of cores: every timing table in
 this lab starts with this line.
 

```bash
java -version     # openjdk version "25.0.x"
mvn -v            # Apache Maven 3.9.x
jcmd -h           # prints the jcmd help: it is installed

# your hardware, for the timing tables
# Windows (PowerShell):
Get-CimInstance Win32_Processor | Select Name, NumberOfCores, NumberOfLogicalProcessors
# Linux: lscpu      macOS: sysctl -n machdep.cpu.brand_string hw.ncpu

cd sales-report
git switch -c lab-05
```


 
 
- **Case-study brief.** Everything you need to know about the product for
 this lab.
 
 ** Case-study
 brief: Angkor Mart monthly sales report 
 
 
 
- **Company**: Angkor Mart, a retail chain with three
 branches: `PNH` (Phnom Penh), `REP` (Siem Reap),
 `BTB` (Battambang). Each branch's point-of-sale system
 exports one CSV file per day; head office needs a monthly sales report
 per branch and for the chain.
 
- **Data files**: 
 `data/ / - .csv`,
 UTF-8, comma separated, header
 `branch,date,receipt_no,sku,product_name,category,quantity,unit_price,discount,payment_method`.
 Example:
 `PNH,2026-09-01,PNH-000123,SKU-1001,Jasmine Rice 5kg,Grocery,2,6.50,0.00,KHQR`.
 
 
- **Values**: Categories `Grocery`,
 `Beverages`, `Household`,
 `Personal Care`, `Electronics`,
 `Stationery`. Payment `CASH`, `CARD`,
 `KHQR` (Cambodia's national QR payment). Currency USD. Line
 revenue = `quantity × unit_price − discount` as
 `BigDecimal`, scale 2, `RoundingMode.HALF_UP`.
 Receipts are counted as distinct `receipt_no`.
 
- **Report**: Per branch and for the chain: total revenue,
 total discounts, number of receipts, revenue by category, top 10
 products, revenue by payment method, and anomalies (invalid rows, and
 days more than 3 standard deviations from the branch's daily mean).
 
- **Java names**: Maven `edu.itc:sales-report`, Java
 25, root package `edu.itc.salesreport` with
 `model`, `ingest`, `engine`. Records
 `SaleTransaction` (with `revenue()`),
 `ProductTotal`, `BranchSummary`,
 `MonthlyReport`; `enum PaymentMethod`;
 `ReportEngine`
 (`MonthlyReport generate(YearMonth month, Path dataDir)`)
 with `SequentialReportEngine` and
 `PoolReportEngine` from Lab-04;
 `SalesDataGenerator.generate(YearMonth month, int rowsPerDay, long seed, Path dataDir)`.
 
 
- **Data sizes**: September 2026 (30 days, 90 files), seed 42:
 **50** rows per file (4,500 rows) to see races,
 **300** rows per file in the engine test,
 **2,000** rows per file (180,000 rows) for timings. The
 programs generate the data themselves into
 `data/rows- /`.
 
- **The oracle**: "Correct" always means "equal to the
 single-threaded result". For 50 rows per file the chain has 4,500 valid
 rows and revenue `47043.42`.
 
 
 
 
 
- **Inputs from earlier labs.** If an input is missing or broken, use the
 fallback and continue; do not stop to repair the earlier lab.
 
 

| Input | From | What Lab-05 uses | Fallback if missing |
| --- | --- | --- | --- |
| Maven project `sales-report` with the starter kit | Lab-04 | model records, `CsvTransactionParser`,
 `SalesDataGenerator`,
 `SequentialReportEngine`, `ReportEngine` | Copy the fallback kit below into an empty project. |
| `BranchAccumulator` (per-branch totals, not thread-safe) | Lab-04 kit | Wrapped by `SharedBranchTotals` in Task 4 | Copy it from the fallback kit (it does not clash with other Lab-04
 classes). |
| `PoolReportEngine` | Lab-04 output | The "no sharing" engine you compare with in Task 4 | Copy it from the fallback kit. |
| Timing method (1 warm-up, 5 runs, median) | Lab-04 | The timing tables of Tasks 3 and 4 | `TotalsTiming` and `EngineTiming` are given in
 full in this lab. |
| Team repository and roles | Lab-01 | Who leads which task | Agree now and fill the table in step 6. |


 
 **
 **New in Lab-05, copy it even if your Lab-04 is complete:**
 `MonthFiles` (lists and reads the month's files) and
 `ReportAssembler` (turns branch totals into a
 `MonthlyReport`). Both are in the kit below. 
 
 
- **Fallback kit and Lab-05 support classes.** [** Show the kit](#fallbackCode)
 
 `pom.xml` 
 

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <groupId>edu.itc</groupId>
  <artifactId>sales-report</artifactId>
  <version>0.5.0-SNAPSHOT</version>

  <properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.junit</groupId>
        <artifactId>junit-bom</artifactId>
        <version>6.1.3</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <dependencies>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
        <version>3.15.0</version>
      </plugin>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-surefire-plugin</artifactId>
        <version>3.5.6</version>
      </plugin>
    </plugins>
  </build>
</project>
```


 
 `src/main/java/edu/itc/salesreport/model/PaymentMethod.java` 
 

```java
package edu.itc.salesreport.model;

public enum PaymentMethod { CASH, CARD, KHQR }
```


 
 `src/main/java/edu/itc/salesreport/model/SaleTransaction.java` 
 

```java
package edu.itc.salesreport.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public record SaleTransaction(String branch, LocalDate date, String receiptNo,
        String sku, String productName, String category, int quantity,
        BigDecimal unitPrice, BigDecimal discount,
        PaymentMethod paymentMethod) {

    /** quantity x unit_price - discount, scale 2, HALF_UP. */
    public BigDecimal revenue() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity))
                .subtract(discount)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
```


 
 `src/main/java/edu/itc/salesreport/model/ProductTotal.java` 
 

```java
package edu.itc.salesreport.model;

import java.math.BigDecimal;

public record ProductTotal(String sku, String productName,
        BigDecimal revenue, long quantity) {}
```


 
 `src/main/java/edu/itc/salesreport/model/BranchSummary.java` 
 

```java
package edu.itc.salesreport.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record BranchSummary(String branch, BigDecimal revenue,
        BigDecimal discounts, long receipts,
        Map<String, BigDecimal> revenueByCategory,
        List<ProductTotal> topProducts,
        Map<PaymentMethod, BigDecimal> revenueByPayment) {}
```


 
 `src/main/java/edu/itc/salesreport/model/MonthlyReport.java` 
 

```java
package edu.itc.salesreport.model;

import java.time.YearMonth;
import java.util.List;

public record MonthlyReport(YearMonth month, List<BranchSummary> branches,
        BranchSummary chain, List<String> anomalies) {}
```


 
 `src/main/java/edu/itc/salesreport/ingest/InvalidRowException.java`
 
 

```java
package edu.itc.salesreport.ingest;

public class InvalidRowException extends Exception {
    public InvalidRowException(String message) { super(message); }
}
```


 
 `src/main/java/edu/itc/salesreport/ingest/TransactionParser.java` 
 

```java
package edu.itc.salesreport.ingest;

import edu.itc.salesreport.model.SaleTransaction;

public interface TransactionParser {
    SaleTransaction parse(String line) throws InvalidRowException;
}
```


 
 `src/main/java/edu/itc/salesreport/ingest/CsvTransactionParser.java`
 
 

```java
package edu.itc.salesreport.ingest;

import edu.itc.salesreport.model.PaymentMethod;
import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Stateless, therefore safe to share between threads. */
public final class CsvTransactionParser implements TransactionParser {
    @Override
    public SaleTransaction parse(String line) throws InvalidRowException {
        String[] f = line.split(",", -1);
        if (f.length != 10) {
            throw new InvalidRowException("expected 10 fields: " + line);
        }
        try {
            var t = new SaleTransaction(f[0], LocalDate.parse(f[1]), f[2],
                    f[3], f[4], f[5], Integer.parseInt(f[6]),
                    new BigDecimal(f[7]), new BigDecimal(f[8]),
                    PaymentMethod.valueOf(f[9]));
            if (t.quantity() <= 0 || t.unitPrice().signum() < 0
                    || t.discount().signum() < 0) {
                throw new InvalidRowException("bad amounts: " + line);
            }
            return t;
        } catch (RuntimeException e) {
            throw new InvalidRowException(e.getMessage() + ": " + line);
        }
    }
}
```


 
 `src/main/java/edu/itc/salesreport/ingest/SalesDataGenerator.java`
 
 

```java
package edu.itc.salesreport.ingest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Seeded: the same (month, rowsPerDay, seed) always gives the same files. */
public final class SalesDataGenerator {
    static final String HEADER = "branch,date,receipt_no,sku,product_name,"
            + "category,quantity,unit_price,discount,payment_method";
    static final List<String> BRANCHES = List.of("PNH", "REP", "BTB");
    // sku, name, category, unit price in cents
    static final String[][] CATALOG = {
        {"SKU-1001", "Jasmine Rice 5kg", "Grocery", "650"},
        {"SKU-1002", "Fish Sauce 700ml", "Grocery", "185"},
        {"SKU-1003", "Palm Sugar 1kg", "Grocery", "240"},
        {"SKU-1004", "Instant Noodles x30", "Grocery", "520"},
        {"SKU-2001", "Angkor Beer 6-pack", "Beverages", "480"},
        {"SKU-2002", "Drinking Water 1.5l", "Beverages", "55"},
        {"SKU-2003", "Iced Coffee Can", "Beverages", "95"},
        {"SKU-2004", "Coconut Juice 1l", "Beverages", "150"},
        {"SKU-3001", "Laundry Powder 3kg", "Household", "790"},
        {"SKU-3002", "Dish Soap 750ml", "Household", "210"},
        {"SKU-3003", "Mosquito Coil x10", "Household", "125"},
        {"SKU-4001", "Shampoo 400ml", "Personal Care", "450"},
        {"SKU-4002", "Toothpaste 150g", "Personal Care", "175"},
        {"SKU-4003", "Sunscreen SPF50", "Personal Care", "1290"},
        {"SKU-5001", "USB-C Cable 1m", "Electronics", "390"},
        {"SKU-5002", "Power Bank 10000mAh", "Electronics", "1990"},
        {"SKU-5003", "LED Bulb 9W", "Electronics", "260"},
        {"SKU-6001", "Notebook A5", "Stationery", "120"},
        {"SKU-6002", "Ballpoint Pen x10", "Stationery", "200"},
        {"SKU-6003", "Stapler", "Stationery", "340"},
    };
    static final String[] PAY = {"CASH", "CASH", "CARD", "KHQR", "KHQR"};

    public List<Path> generate(YearMonth month, int rowsPerDay, long seed,
                               Path dataDir) {
        Path dir = dataDir.resolve(month.toString());
        List<Path> written = new ArrayList<>();
        try {
            Files.createDirectories(dir);
            for (int b = 0; b < BRANCHES.size(); b++) {
                String branch = BRANCHES.get(b);
                var rnd = new Random(seed * 31 + b);
                int receipt = 0;
                for (int d = 1; d <= month.lengthOfMonth(); d++) {
                    LocalDate date = month.atDay(d);
                    Path file = dir.resolve(branch + "-" + date + ".csv");
                    var lines = new ArrayList<String>(rowsPerDay + 1);
                    lines.add(HEADER);
                    int left = 0;
                    String receiptNo = null, pay = null;
                    for (int r = 0; r < rowsPerDay; r++) {
                        if (left == 0) {
                            left = 1 + rnd.nextInt(5);
                            receiptNo = String.format("%s-%06d",
                                    branch, ++receipt);
                            pay = PAY[rnd.nextInt(PAY.length)];
                        }
                        left--;
                        lines.add(row(rnd, branch, date, receiptNo, pay));
                    }
                    Files.write(file, lines, StandardCharsets.UTF_8);
                    written.add(file);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return written;
    }

    private static String row(Random rnd, String branch, LocalDate date,
                              String receiptNo, String pay) {
        if (rnd.nextInt(10_000) == 0) {
            // roughly one invalid row in 10,000: too few fields
            return branch + "," + date + "," + receiptNo + ",SKU-0000";
        }
        String[] p = CATALOG[rnd.nextInt(CATALOG.length)];
        int qty = 1 + rnd.nextInt(4);
        long cents = Long.parseLong(p[3]);
        long disc = rnd.nextInt(10) == 0 ? cents * qty / 10 : 0;
        return String.join(",", branch, date.toString(), receiptNo, p[0],
                p[1], p[2], String.valueOf(qty), money(cents), money(disc),
                pay);
    }

    private static String money(long cents) {
        return String.format("%d.%02d", cents / 100, cents % 100);
    }

    public static void main(String[] args) {
        var month = YearMonth.parse(args.length > 0 ? args[0] : "2026-09");
        int rows = args.length > 1 ? Integer.parseInt(args[1]) : 2_000;
        var files = new SalesDataGenerator()
                .generate(month, rows, 42L, Path.of("data"));
        System.out.println("wrote " + files.size() + " files, "
                + (long) files.size() * rows + " rows");
    }
}
```


 
 `src/main/java/edu/itc/salesreport/engine/ReportEngine.java` 
 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Path;
import java.time.YearMonth;

public interface ReportEngine {
    MonthlyReport generate(YearMonth month, Path dataDir);
}
```


 
 `src/main/java/edu/itc/salesreport/engine/BranchAccumulator.java` 
 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.BranchSummary;
import edu.itc.salesreport.model.PaymentMethod;
import edu.itc.salesreport.model.ProductTotal;
import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Mutable and NOT thread-safe: confine one instance to one thread. */
public final class BranchAccumulator {
    private BigDecimal revenue = BigDecimal.ZERO;
    private BigDecimal discounts = BigDecimal.ZERO;
    private final Set<String> receipts = new HashSet<>();
    private final Map<String, BigDecimal> byCategory = new TreeMap<>();
    private final Map<String, ProductTotal> byProduct = new HashMap<>();
    private final Map<PaymentMethod, BigDecimal> byPayment =
            new EnumMap<>(PaymentMethod.class);
    private final Map<LocalDate, BigDecimal> byDay = new TreeMap<>();

    public void add(SaleTransaction t) {
        BigDecimal r = t.revenue();
        revenue = revenue.add(r);
        discounts = discounts.add(t.discount());
        receipts.add(t.receiptNo());
        byCategory.merge(t.category(), r, BigDecimal::add);
        byPayment.merge(t.paymentMethod(), r, BigDecimal::add);
        byDay.merge(t.date(), r, BigDecimal::add);
        byProduct.merge(t.sku(),
                new ProductTotal(t.sku(), t.productName(), r, t.quantity()),
                BranchAccumulator::sum);
    }

    public BranchAccumulator merge(BranchAccumulator o) {
        revenue = revenue.add(o.revenue);
        discounts = discounts.add(o.discounts);
        receipts.addAll(o.receipts);
        o.byCategory.forEach((k, v) -> byCategory.merge(k, v, BigDecimal::add));
        o.byPayment.forEach((k, v) -> byPayment.merge(k, v, BigDecimal::add));
        o.byDay.forEach((k, v) -> byDay.merge(k, v, BigDecimal::add));
        o.byProduct.forEach((k, v) ->
                byProduct.merge(k, v, BranchAccumulator::sum));
        return this;
    }

    private static ProductTotal sum(ProductTotal a, ProductTotal b) {
        return new ProductTotal(a.sku(), a.productName(),
                a.revenue().add(b.revenue()), a.quantity() + b.quantity());
    }

    public Map<LocalDate, BigDecimal> dailyRevenue() {
        return Map.copyOf(byDay);
    }

    public BranchSummary toSummary(String branch) {
        List<ProductTotal> top = byProduct.values().stream()
                .sorted(Comparator.comparing(ProductTotal::revenue)
                        .reversed()
                        .thenComparing(ProductTotal::sku))
                .limit(10)
                .toList();
        return new BranchSummary(branch, revenue, discounts, receipts.size(),
                Map.copyOf(byCategory), top, Map.copyOf(byPayment));
    }
}
```


 
 `src/main/java/edu/itc/salesreport/engine/SequentialReportEngine.java`
 
 

```java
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
```


 
 `src/main/java/edu/itc/salesreport/engine/PoolReportEngine.java` 
 

```java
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
```


 
 `src/main/java/edu/itc/salesreport/engine/MonthFiles.java` new in Lab-05 
 

```java
package edu.itc.salesreport.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

/** Small file helpers shared by the Lab-05 engines. */
public final class MonthFiles {
    private MonthFiles() {}

    /** data/2026-09/*.csv in sorted order. */
    public static List<Path> files(YearMonth month, Path dataDir) {
        try (Stream<Path> s = Files.list(dataDir.resolve(month.toString()))) {
            return s.filter(p -> p.toString().endsWith(".csv"))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** "PNH-2026-09-01.csv" gives "PNH". */
    public static String branchOf(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.indexOf('-'));
    }
}
```


 
 `src/main/java/edu/itc/salesreport/engine/ReportAssembler.java` new in Lab-05 
 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.BranchSummary;
import edu.itc.salesreport.model.MonthlyReport;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The last step of every engine: branch totals to a MonthlyReport.
 * Same steps as the end of SequentialReportEngine.generate.
 * Call it only after all worker threads have finished.
 */
public final class ReportAssembler {
    private ReportAssembler() {}

    public static MonthlyReport assemble(YearMonth month,
            Map<String, BranchAccumulator> branches,
            List<String> invalidRows) {
        var anomalies = new ArrayList<String>(invalidRows);
        var chain = new BranchAccumulator();
        var summaries = new ArrayList<BranchSummary>();
        new TreeMap<>(branches).forEach((branch, acc) -> {
            summaries.add(acc.toSummary(branch));
            anomalies.addAll(dayAnomalies(branch, acc.dailyRevenue()));
            chain.merge(acc);
        });
        return new MonthlyReport(month, List.copyOf(summaries),
                chain.toSummary("CHAIN"), List.copyOf(anomalies));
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
```


 Check: `mvn -q compile` prints nothing
 (success). 
 
 
 
- **Deliverables.** Code goes into the existing packages; your written
 answers and tables go into `lab05/`.
 

```plaintext
sales-report/
├── src/main/java/edu/itc/salesreport/engine/
│   ├── MonthFiles.java, ReportAssembler.java                   # Setup (new)
│   ├── RunningTotals.java, UnsafeRunningTotals.java            # Task 1
│   ├── LostUpdateExperiment.java                               # Task 1, extended in 2 and 3
│   ├── SynchronizedRunningTotals.java                          # Task 2
│   ├── AtomicRunningTotals.java, TotalsTiming.java             # Task 3
│   ├── SharedBranchTotals.java, SharedTotalsReportEngine.java  # Task 4 (Lab-05 output)
│   ├── EngineTiming.java                                       # Task 4
│   ├── BranchLedger.java, RevenueCorrections.java              # Task 5
│   ├── DeadlockDemo.java                                       # Task 5
│   └── BoundedBuffer.java                                      # Challenge
├── src/test/java/edu/itc/salesreport/engine/
│   ├── RunningTotalsTest.java                                  # Tasks 2 and 3
│   ├── SharedTotalsReportEngineTest.java                       # Task 4 (stress test)
│   ├── RevenueCorrectionsTest.java                             # Task 5
│   └── BoundedBufferTest.java                                  # Challenge
└── lab05/
    ├── lost-update.md       # Task 1: table + one timeline
    ├── fixes.md             # Tasks 2 and 3: answers + timing table
    ├── engine.md            # Task 4: timing table, peak open files
    ├── deadlock-dump.txt    # Task 5: jcmd output
    ├── deadlock.md          # Task 5: who holds what, the fix
    ├── guarded-by.md        # Task 5: one row per shared field
    ├── README.md            # Task 5: record what changed
    └── challenge.md         # Challenge (optional)
```


 
 
- **Who leads what.** Each partner leads some tasks and reviews the other's
 work before it is merged.
 
 

| Partner | Leads | Reviews |
| --- | --- | --- |
| A | Task 1, Task 3, Task 4 tests and timing | Tasks 2, 5 |
| B | Task 2, Task 4 engine, Task 5 | Tasks 1, 3 |
| Both | `lab05/README.md` and the challenge | each other |


 
 
 
 
 

 
 
 
 1 
 

## See the lost update


 Easy 
 30 min 
 
 
 

### Goal


 

Show with numbers that shared totals without a guard lose updates. The same code is correct
 with one thread and wrong with two or more. Slides: [5 and 6](Chapter-05.html#5).
 



 

### Steps


 
 
- Create the three files of the starter below in
 `src/main/java/edu/itc/salesreport/engine/`: `RunningTotals.java`,
 `UnsafeRunningTotals.java` and `LostUpdateExperiment.java`. Run
 `mvn -q compile`: it must print nothing.
 
- Run the baseline with **one** thread:
 `java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment unsafe 20 1 50`
 (arguments: version, runs, threads, rows per file). Expect `0 wrong`.
 
- Run the same with **2** threads, then **8** threads, then 8
 threads and **500** rows per file (`unsafe 20 8 500`).
 
- Create `lab05/lost-update.md`. Write your CPU and core count on the first
 line, then a table with one row per run: threads, rows per file, wrong runs out of 20,
 lowest rows seen, expected rows.
 
- In `UnsafeRunningTotals.add`, the comments mark three unsafe places. In
 `lost-update.md`, draw one timeline as a two-column table (T1 | T2) that
 shows how `rows++` loses one row, like slide 6. Use the values 41 and 42.
 
 
- Answer in two sentences: why is the result correct with one thread, and why do more
 threads lose more updates?
 
- Commit: `git add . && git commit -m "lab05: task 1, lost update"`.
 
 

 

### Starter code


 

`src/main/java/edu/itc/salesreport/engine/RunningTotals.java`


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Live totals for the whole chain, updated by many worker threads.
 * add() is called from many threads at the same time; the getters
 * are called after all workers have finished.
 */
public interface RunningTotals {
    void add(SaleTransaction t);

    long rows();

    BigDecimal revenue();

    Map<String, BigDecimal> revenueByCategory();
}
```


 


 `src/main/java/edu/itc/salesreport/engine/UnsafeRunningTotals.java` (complete,
 broken on purpose)


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** BROKEN on purpose: correct with one thread, wrong with many. */
public final class UnsafeRunningTotals implements RunningTotals {
    private long rows;
    private BigDecimal revenue = BigDecimal.ZERO;
    private final Map<String, BigDecimal> byCategory = new HashMap<>();

    @Override
    public void add(SaleTransaction t) {
        BigDecimal r = t.revenue();
        // 1. read-modify-write: read rows, add 1, write rows
        rows++;
        // 2. read-modify-write on a BigDecimal field
        revenue = revenue.add(r);
        // 3. check-then-act: read the old value, then put a new one
        BigDecimal old = byCategory.getOrDefault(t.category(),
                BigDecimal.ZERO);
        byCategory.put(t.category(), old.add(r));
    }

    @Override
    public long rows() {
        return rows;
    }

    @Override
    public BigDecimal revenue() {
        return revenue;
    }

    @Override
    public Map<String, BigDecimal> revenueByCategory() {
        return Map.copyOf(byCategory);
    }
}
```


 


 `src/main/java/edu/itc/salesreport/engine/LostUpdateExperiment.java` (complete;
 Tasks 2 and 3 add one line each to `create`)


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.CsvTransactionParser;
import edu.itc.salesreport.ingest.InvalidRowException;
import edu.itc.salesreport.ingest.SalesDataGenerator;
import edu.itc.salesreport.model.SaleTransaction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Runs one RunningTotals implementation many times from many threads
 * and counts the runs whose totals differ from the one-thread baseline.
 *
 * Usage: LostUpdateExperiment unsafe|sync|atomic runs threads rowsPerFile
 */
public final class LostUpdateExperiment {
    static final YearMonth MONTH = YearMonth.of(2026, 9);

    public static void main(String[] args) throws Exception {
        String impl = args.length > 0 ? args[0] : "unsafe";
        int runs = args.length > 1 ? Integer.parseInt(args[1]) : 20;
        int threads = args.length > 2 ? Integer.parseInt(args[2]) : 8;
        int rowsPerFile = args.length > 3 ? Integer.parseInt(args[3]) : 50;

        List<List<SaleTransaction>> files = loadFiles(rowsPerFile);
        RunningTotals expected = baseline(files);
        System.out.println("baseline (1 thread): rows=" + expected.rows()
                + " revenue=" + expected.revenue());

        int wrong = 0;
        int hangs = 0;
        long lowestRows = Long.MAX_VALUE;
        for (int run = 1; run <= runs; run++) {
            RunningTotals totals = create(impl);
            boolean finished = runOnce(totals, files, threads);
            if (!finished) {
                hangs++;
                System.out.println("run " + run + ": HANG, no result"
                        + " after 10 s: take a thread dump");
                continue;
            }
            if (!sameTotals(expected, totals)) {
                wrong++;
                if (wrong <= 3) {
                    System.out.println("run " + run + ": rows="
                            + totals.rows() + " revenue="
                            + totals.revenue() + "  WRONG");
                }
            }
            lowestRows = Math.min(lowestRows, totals.rows());
        }
        System.out.println(impl + ", " + threads + " threads, " + runs
                + " runs: " + wrong + " wrong, " + hangs + " hangs,"
                + " lowest rows " + lowestRows + " of " + expected.rows());
    }

    /** A fresh totals object for each run. */
    static RunningTotals create(String impl) {
        if (impl.equals("unsafe")) {
            return new UnsafeRunningTotals();
        }
        // Task 2: add "sync"   -> new SynchronizedRunningTotals()
        // Task 3: add "atomic" -> new AtomicRunningTotals()
        throw new IllegalArgumentException("unknown: " + impl);
    }

    /** Generates the month once and parses every file into a list. */
    public static List<List<SaleTransaction>> loadFiles(int rowsPerFile)
            throws Exception {
        Path dataDir = Path.of("data", "rows-" + rowsPerFile);
        if (!Files.isDirectory(dataDir.resolve(MONTH.toString()))) {
            new SalesDataGenerator().generate(MONTH, rowsPerFile, 42L,
                    dataDir);
        }
        CsvTransactionParser parser = new CsvTransactionParser();
        List<List<SaleTransaction>> files = new ArrayList<>();
        for (Path file : MonthFiles.files(MONTH, dataDir)) {
            List<String> lines = Files.readAllLines(file);
            List<SaleTransaction> rows = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                try {
                    rows.add(parser.parse(lines.get(i)));
                } catch (InvalidRowException e) {
                    // invalid rows are not part of the totals
                }
            }
            files.add(rows);
        }
        return files;
    }

    /** With one thread even the unsafe version is correct. */
    public static RunningTotals baseline(List<List<SaleTransaction>> files) {
        RunningTotals totals = new UnsafeRunningTotals();
        for (List<SaleTransaction> file : files) {
            file.forEach(totals::add);
        }
        return totals;
    }

    /** One task per file. Returns false if the tasks hang. */
    public static boolean runOnce(RunningTotals totals,
            List<List<SaleTransaction>> files, int threads)
            throws InterruptedException {
        // daemon threads: a stuck thread cannot keep the JVM alive
        ExecutorService pool = Executors.newFixedThreadPool(threads,
                Thread.ofPlatform().daemon().factory());
        for (List<SaleTransaction> file : files) {
            pool.submit(() -> file.forEach(totals::add));
        }
        pool.shutdown();
        return pool.awaitTermination(10, TimeUnit.SECONDS);
    }

    public static boolean sameTotals(RunningTotals a, RunningTotals b) {
        return a.rows() == b.rows()
                && a.revenue().compareTo(b.revenue()) == 0
                && a.revenueByCategory().equals(b.revenueByCategory());
    }
}
```



 

### Expected output


 

Reference run (Intel i7-13700F, 24 hardware threads, JDK 25.0.3). Your
 numbers will be different, but with 2 or more threads almost every run must be wrong:


 

```plaintext
$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment unsafe 20 1 50
baseline (1 thread): rows=4500 revenue=47043.42
unsafe, 1 threads, 20 runs: 0 wrong, 0 hangs, lowest rows 4500 of 4500

$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment unsafe 20 2 50
baseline (1 thread): rows=4500 revenue=47043.42
run 1: rows=4167 revenue=37059.83  WRONG
run 2: rows=3646 revenue=34765.26  WRONG
run 3: rows=3689 revenue=34481.81  WRONG
unsafe, 2 threads, 20 runs: 20 wrong, 0 hangs, lowest rows 3317 of 4500

$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment unsafe 20 8 50
...
unsafe, 8 threads, 20 runs: 20 wrong, 0 hangs, lowest rows 1330 of 4500

$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment unsafe 20 8 500
baseline (1 thread): rows=44987 revenue=485522.33
...
unsafe, 8 threads, 20 runs: 20 wrong, 0 hangs, lowest rows 7329 of 44987
```


 ** With 500
 rows per file there are 44,987 valid rows, not 45,000: the generator writes about one
 invalid row in 10,000 on purpose, and invalid rows are not counted. 

 

[** Show hints](#hint1)


 
 
 
 
- If `java` says `ClassNotFoundException`, run the command
 from the folder that contains `pom.xml`, after
 `mvn -q compile`.
 
- The first run creates the data folder `data/rows-50/2026-09/` with 90
 files. Add `data/` to `.gitignore`: generated data is not
 committed.
 
- For the timeline: T1 reads 41, T2 reads 41, T1 writes 42, T2 writes 42. Two rows
 were added but the value grew by one.
 
- `runOnce` uses daemon threads and waits at most 10 seconds, so a
 broken run can never block your terminal forever.
 
 
 

 

### Acceptance checklist


 
 * The project compiles and
 `LostUpdateExperiment unsafe 20 1 50` prints
 `0 wrong`. 
 `lab05/lost-update.md` has the CPU
 line and a table with the four runs (1, 2, 8 threads; 8 threads with 500
 rows). 
 The T1 | T2 timeline shows how
 `rows++` loses an update. 
 The two-sentence answer explains "correct with
 one thread, wrong with many". 
 
 
 

 
 
 
 2 
 

## Fix it with `synchronized`


 Easy 
 40 min 
 
 
 

### Goal


 

Make the totals thread-safe with one lock, and prove it with a test that runs 50 times. Learn
 why every access must use the *same* lock. Slides: [7 and
 8](Chapter-05.html#7).



 

### Steps


 
 
- Create `SynchronizedRunningTotals.java` from the starter and do
 `TODO 1` and `TODO 2`: one `synchronized (this)` block
 in `add`, and `synchronized` on the three getters.
 
- In `LostUpdateExperiment.create`, add the line for `"sync"` (see
 the comment). Run `mvn -q compile`, then
 `java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment sync 20 8 50`.
 Expect `0 wrong`.
 
- Create the test
 `src/test/java/edu/itc/salesreport/engine/RunningTotalsTest.java` from the
 starter. Run `mvn -q test`: 1 test, 0 failures (with `-q` Maven
 prints nothing when everything passes).
 
- **Experiment 1, the wrong lock.** Replace `synchronized (this)`
 with `synchronized (new Object())`, compile and run the experiment again.
 Write the result and the reason in `lab05/fixes.md`, then undo the change.
 
 
- **Experiment 2, `volatile`.** Copy
 `UnsafeRunningTotals.java` to `VolatileRunningTotals.java` (rename
 the class), add `volatile` to the `rows` and `revenue`
 fields (no lock), add a `"volatile"` line to `create` and run
 `LostUpdateExperiment volatile 20 8 50`. In `fixes.md`, explain in
 one sentence why `volatile` is not enough (slide 10). Then delete the class
 and the line.
 
- Answer in `fixes.md`: why is `t.revenue()` computed
 *before* the `synchronized` block?
 
- Commit: `git commit -am "lab05: task 2, synchronized totals"` (use
 `git add` first for new files).
 

 

### Starter code


 


 `src/main/java/edu/itc/salesreport/engine/SynchronizedRunningTotals.java`


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Fix 1: every access to the three fields holds the lock of "this". */
public final class SynchronizedRunningTotals implements RunningTotals {
    // all three fields: guarded by "this"
    private long rows;
    private BigDecimal revenue = BigDecimal.ZERO;
    private final Map<String, BigDecimal> byCategory = new HashMap<>();

    @Override
    public void add(SaleTransaction t) {
        BigDecimal r = t.revenue();          // no shared data: outside
        // TODO 1: put the next three lines inside synchronized (this) { }
        rows++;
        revenue = revenue.add(r);
        byCategory.merge(t.category(), r, BigDecimal::add);
    }

    // TODO 2: readers need the same lock: make the three getters
    //         synchronized methods
    @Override
    public long rows() {
        return rows;
    }

    @Override
    public BigDecimal revenue() {
        return revenue;
    }

    @Override
    public Map<String, BigDecimal> revenueByCategory() {
        return Map.copyOf(byCategory);
    }
}
```


 

`LostUpdateExperiment.create`: add these lines in place of the
 matching `// Task` comment


 

```java
if (impl.equals("sync")) {
            return new SynchronizedRunningTotals();
        }
```


 

`src/test/java/edu/itc/salesreport/engine/RunningTotalsTest.java`
 


 

```java
package edu.itc.salesreport.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.itc.salesreport.model.SaleTransaction;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RunningTotalsTest {
    static List<List<SaleTransaction>> files;
    static RunningTotals expected;

    @BeforeAll
    static void load() throws Exception {
        files = LostUpdateExperiment.loadFiles(50);
        expected = LostUpdateExperiment.baseline(files);
    }

    @Test
    void synchronizedTotalsAreAlwaysRight() throws Exception {
        checkFiftyRuns("sync");
    }

    // Task 3: add a test atomicTotalsAreAlwaysRight() here

    private void checkFiftyRuns(String impl) throws Exception {
        int wrong = 0;
        for (int run = 0; run < 50; run++) {
            RunningTotals totals = LostUpdateExperiment.create(impl);
            assertTrue(LostUpdateExperiment.runOnce(totals, files, 8),
                    "run " + run + " did not finish");
            if (!LostUpdateExperiment.sameTotals(expected, totals)) {
                wrong++;
            }
        }
        assertEquals(0, wrong, impl + ": wrong runs out of 50");
    }
}
```



 

### Expected output


 

```plaintext
$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment sync 20 8 50
baseline (1 thread): rows=4500 revenue=47043.42
sync, 8 threads, 20 runs: 0 wrong, 0 hangs, lowest rows 4500 of 4500

$ mvn test
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.213 s -- in edu.itc.salesreport.engine.RunningTotalsTest

# Experiment 1, synchronized (new Object()), reference run:
#   20 of 20 runs wrong, lowest rows 2028 of 4500
# Experiment 2, volatile rows and revenue, reference run:
#   20 of 20 runs wrong, lowest rows 1890 of 4500
```



 

[** Show hints](#hint2)


 
 
 
 
- A synchronized getter looks like this:
 `public synchronized long rows() { return rows; }`.
 
- `new Object()` creates a new lock for every call. Two threads never
 hold the same lock, so nobody ever waits.
 
- `volatile` makes each read and each write visible, but
 `rows++` is still three steps that can interleave.
 
- Only code that touches shared fields needs the lock. Less code inside the lock
 means less waiting.
 
 
 

 

### Acceptance checklist


 
 `LostUpdateExperiment sync 20 8 50`
 prints `0 wrong`. 
 `RunningTotalsTest` passes (50 runs, 8
 threads, 0 wrong). 
 `fixes.md` explains the result of the
 "wrong lock" and the `volatile` experiments. 
 All three getters are synchronized and the field
 comment names the guard. 
 
 
 

 
 
 
 3 
 

## Fix it with atomics and `ConcurrentHashMap.merge`


 Medium 
 50 min 
 
 
 

### Goal


 

Make the same totals thread-safe without writing a lock: `LongAdder`,
 `AtomicReference` and `ConcurrentHashMap`. See that a thread-safe map
 is not enough if you use two calls. Then measure both fixes honestly. Slides: [15 to 17](Chapter-05.html#15) and [24](Chapter-05.html#24).



 

### Steps


 
 
- Create `AtomicRunningTotals.java` from the starter. Do `TODO 1`
 and `TODO 2` only. Keep the `getOrDefault` + `put`
 lines for now.
 
- Add the `"atomic"` line to `LostUpdateExperiment.create`, compile,
 and run `LostUpdateExperiment atomic 20 8 50`. The rows and the revenue are
 now right, but the runs are still wrong. Print `revenueByCategory()` of one
 run (or use the debugger) and compare it with the baseline. Write in
 `fixes.md` what is wrong and why.
 
- Do `TODO 4`: replace the two map lines with one `merge` call. Run
 again: expect `0 wrong`.
 
- Add the test method below to `RunningTotalsTest`. Run
 `mvn -q test`: 2 tests pass.
 
- Create `TotalsTiming.java` (given in full) and run
 `java -cp target/classes edu.itc.salesreport.engine.TotalsTiming 2000`. It
 does 1 warm-up run and 5 measured runs for each line and prints the median.
 
- Copy the table into `fixes.md` with your CPU and core count. Answer: do more
 threads make these totals faster? Why or why not? Use the word
 **contention**.
 
- Commit: `git commit -am "lab05: task 3, atomic totals and timing"`.
 

 

### Starter code


 


 `src/main/java/edu/itc/salesreport/engine/AtomicRunningTotals.java`


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

/** Fix 2: no lock of our own, thread-safe building blocks instead. */
public final class AtomicRunningTotals implements RunningTotals {
    private final LongAdder rows = new LongAdder();
    private final AtomicReference<BigDecimal> revenue =
            new AtomicReference<>(BigDecimal.ZERO);
    private final ConcurrentHashMap<String, BigDecimal> byCategory =
            new ConcurrentHashMap<>();

    @Override
    public void add(SaleTransaction t) {
        BigDecimal r = t.revenue();
        // TODO 1: count the row with rows.increment()
        // TODO 2: add r to revenue with
        //         revenue.accumulateAndGet(r, BigDecimal::add)
        // STEP 3 (run it first, then fix it): this is still a race
        BigDecimal old = byCategory.getOrDefault(t.category(),
                BigDecimal.ZERO);
        byCategory.put(t.category(), old.add(r));
        // TODO 4: replace the two lines above with ONE atomic call:
        //         byCategory.merge(t.category(), r, BigDecimal::add)
    }

    @Override
    public long rows() {
        return rows.sum();
    }

    @Override
    public BigDecimal revenue() {
        return revenue.get();
    }

    @Override
    public Map<String, BigDecimal> revenueByCategory() {
        return Map.copyOf(byCategory);
    }
}
```


 

`LostUpdateExperiment.create`: add these lines in place of the
 matching `// Task` comment


 

```java
if (impl.equals("atomic")) {
            return new AtomicRunningTotals();
        }
```


 

`RunningTotalsTest`: the new test method


 

```java
@Test
    void atomicTotalsAreAlwaysRight() throws Exception {
        checkFiftyRuns("atomic");
    }
```


 

`src/main/java/edu/itc/salesreport/engine/TotalsTiming.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;
import java.util.Arrays;
import java.util.List;

/**
 * Times the two thread-safe RunningTotals with 1, 2, 4 and 8 threads:
 * 1 warm-up run, then 5 measured runs, prints the median.
 * Usage: TotalsTiming rowsPerFile
 */
public final class TotalsTiming {
    public static void main(String[] args) throws Exception {
        int rowsPerFile = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        List<List<SaleTransaction>> files =
                LostUpdateExperiment.loadFiles(rowsPerFile);
        RunningTotals expected = LostUpdateExperiment.baseline(files);
        System.out.println("rows=" + expected.rows() + " cores="
                + Runtime.getRuntime().availableProcessors());
        System.out.println("impl     threads  median ms   all runs");
        for (String impl : new String[] {"sync", "atomic"}) {
            for (int threads : new int[] {1, 2, 4, 8}) {
                time(impl, threads, files, expected);
            }
        }
    }

    static void time(String impl, int threads,
            List<List<SaleTransaction>> files, RunningTotals expected)
            throws InterruptedException {
        LostUpdateExperiment.runOnce(LostUpdateExperiment.create(impl),
                files, threads);                        // warm-up
        long[] ms = new long[5];
        for (int i = 0; i < ms.length; i++) {
            RunningTotals totals = LostUpdateExperiment.create(impl);
            long start = System.nanoTime();
            LostUpdateExperiment.runOnce(totals, files, threads);
            ms[i] = (System.nanoTime() - start) / 1_000_000;
            if (!LostUpdateExperiment.sameTotals(expected, totals)) {
                throw new AssertionError(impl + " gave wrong totals");
            }
        }
        Arrays.sort(ms);
        System.out.printf("%-8s %7d %10d   %s%n", impl, threads, ms[2],
                Arrays.toString(ms));
    }
}
```



 

### Expected output


 

```plaintext
# step 2, still get + put on the map (reference run, first of 20 runs, shortened):
rows=4500 revenue=47043.42  (both right)
byCategory={Beverages=4288.77, Electronics=14498.73, Grocery=8726.58, ...}
expected  ={Beverages=4318.67, Electronics=14656.23, Grocery=9010.30, ...}
20 wrong of 20

# step 3, with merge:
$ java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment atomic 20 8 50
baseline (1 thread): rows=4500 revenue=47043.42
atomic, 8 threads, 20 runs: 0 wrong, 0 hangs, lowest rows 4500 of 4500

# step 5, reference machine (i7-13700F, 24 hardware threads, busy):
$ java -cp target/classes edu.itc.salesreport.engine.TotalsTiming 2000
rows=179977 cores=24
impl     threads  median ms   all runs
sync           1         10   [8, 9, 10, 10, 11]
sync           2         26   [22, 24, 26, 27, 30]
sync           4         30   [28, 29, 30, 31, 31]
sync           8         30   [27, 29, 30, 31, 31]
atomic         1         11   [10, 11, 11, 11, 14]
atomic         2         22   [22, 22, 22, 23, 23]
atomic         4         32   [32, 32, 32, 32, 32]
atomic         8         43   [40, 42, 43, 43, 44]
```


 * Yes, one thread is
 the fastest here. Every row updates the same few variables, so the threads spend their time
 waiting for each other or retrying a compare-and-swap. This is honest data, not a mistake:
 write it down and explain it. 

 

[** Show hints](#hint3)


 
 
 
 
- To see the map in step 2, add a temporary line in
 `LostUpdateExperiment.main`:
 `System.out.println(new java.util.TreeMap<>(totals.revenueByCategory()));`.
 A `TreeMap` prints the keys in order.
 
- `getOrDefault` and `put` are each safe, but another thread
 can run between them: a check-then-act (slide 17).
 
- `accumulateAndGet(r, BigDecimal::add)` runs a compare-and-swap loop:
 it may call `add` more than once, which is fine because
 `add` has no side effects.
 
- Timings change from run to run. Close other programs, and report the median of
 5, never one run.
 
 
 

 

### Acceptance checklist


 
 * `AtomicRunningTotals` has no
 `synchronized` and uses `merge` for the map. 
 `LostUpdateExperiment atomic 20 8 50`
 prints `0 wrong` and both tests in `RunningTotalsTest`
 pass. 
 `fixes.md` explains why
 `getOrDefault` + `put` on a `ConcurrentHashMap`
 still loses updates. 
 The timing table (CPU, cores, medians for 1, 2,
 4, 8 threads) is in `fixes.md` with an explanation that uses
 "contention". 
 
 
 

 
 
 
 4 
 

## A shared-totals engine with a latch and a semaphore


 Medium 
 75 min 
 
 
 

### Goal


 

Build the Lab-05 output, `SharedTotalsReportEngine`: one task per file, all tasks
 of a branch add their rows to **one** thread-safe
 `SharedBranchTotals`. A `CountDownLatch` tells the main thread when
 all 90 tasks are done; a `Semaphore(4)` allows at most 4 files to be read at the
 same time. A stress test runs the engine 50 times and compares it with
 `SequentialReportEngine`. Slides: [19 to 21](Chapter-05.html#19) and
 [25](Chapter-05.html#25).


 

```
flowchart LR
  F["90 CSV files"] --> P["pool: 8 threads<br/>one task per file"]
  P --> S{"Semaphore(4)<br/>read the file"}
  S --> T["SharedBranchTotals<br/>PNH · REP · BTB<br/>(synchronized)"]
  P -- "countDown() in finally" --> L["CountDownLatch(90)"]
  L -- "await(60 s) returns" --> M["main thread:<br/>copy totals,<br/>ReportAssembler"]
  T --> M
  M --> R["MonthlyReport"]
```



 

### Steps


 
 
- Check that `MonthFiles` and `ReportAssembler` from the Setup kit
 are in `engine/`. Create `SharedBranchTotals.java` from the
 starter and do its two TODOs.
 
- Create `SharedTotalsReportEngine.java` from the starter. Do
 `TODO 1` to `TODO 3b` (the latch) and `TODO 4` and
 `5` (the semaphore). Run `mvn -q compile`.
 
- Create `SharedTotalsReportEngineTest.java` (given in full) and run
 `mvn -q test`. All tests must pass: the shared engine 50 times, and the
 Lab-04 `PoolReportEngine` once.
 
- **Prove the test can fail.** Remove `synchronized` from
 `SharedBranchTotals.add`, run `mvn -q test`, and copy the failure
 message into `lab05/engine.md`. Put `synchronized` back.
 
- Create `EngineTiming.java` (given in full) and run
 `java -cp target/classes edu.itc.salesreport.engine.EngineTiming 2000 8`.
 Copy the table and the peak open files into `engine.md` with your CPU and
 core count.
 
- In `engine.md`, answer in three to five sentences: why is
 `PoolReportEngine` (no sharing) faster than
 `SharedTotalsReportEngine`? When would you still choose a shared, locked
 total?
 
- Commit:
 `git commit -am "lab05: task 4, SharedTotalsReportEngine + stress test"`.
 
 

 

### Starter code


 


 `src/main/java/edu/itc/salesreport/engine/SharedBranchTotals.java`


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.model.SaleTransaction;

/**
 * Thread-safe wrapper around the (not thread-safe) BranchAccumulator.
 * Guard: every access to "acc" holds the lock of "this".
 */
public final class SharedBranchTotals {
    private final BranchAccumulator acc = new BranchAccumulator();

    // TODO 1: many file tasks call add() at the same time: synchronized
    public void add(SaleTransaction t) {
        acc.add(t);
    }

    // TODO 2: the copy must also hold the lock: synchronized
    /** A private copy: the caller may use it without the lock. */
    public BranchAccumulator copy() {
        return new BranchAccumulator().merge(acc);
    }
}
```


 


 `src/main/java/edu/itc/salesreport/engine/SharedTotalsReportEngine.java`


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.CsvTransactionParser;
import edu.itc.salesreport.ingest.InvalidRowException;
import edu.itc.salesreport.ingest.TransactionParser;
import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lab-05 output: one task per file, all tasks of a branch add their rows
 * to ONE shared, thread-safe SharedBranchTotals.
 * A CountDownLatch tells the main thread that every task is done;
 * a Semaphore allows at most maxOpenFiles files to be read at once.
 */
public final class SharedTotalsReportEngine implements ReportEngine {
    private final TransactionParser parser = new CsvTransactionParser();
    private final int threads;
    private final Semaphore openFiles;
    private final AtomicInteger open = new AtomicInteger();
    private final AtomicInteger peakOpen = new AtomicInteger();

    public SharedTotalsReportEngine(int threads, int maxOpenFiles) {
        this.threads = threads;
        this.openFiles = new Semaphore(maxOpenFiles);
    }

    @Override
    public MonthlyReport generate(YearMonth month, Path dataDir) {
        List<Path> files = MonthFiles.files(month, dataDir);
        Map<String, SharedBranchTotals> branches = new ConcurrentHashMap<>();
        ConcurrentLinkedQueue<String> invalidRows =
                new ConcurrentLinkedQueue<>();
        // TODO 1: create a CountDownLatch called "done" that starts at
        //         files.size()
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (Path file : files) {
                pool.submit(() -> {
                    try {
                        readFile(file, branches, invalidRows);
                    } catch (Exception e) {
                        invalidRows.add("failed " + file.getFileName()
                                + ": " + e);
                    } finally {
                        // TODO 2: count down the latch (always, even
                        //         after an error)
                    }
                });
            }
            // TODO 3: wait for the latch, at most 60 seconds. If await
            //         returns false, throw new IllegalStateException(
            //         "tasks did not finish")
        // TODO 3b: await throws InterruptedException: add this catch
        //   } catch (InterruptedException e) {
        //       Thread.currentThread().interrupt();
        //       throw new IllegalStateException(e);
        } finally {
            pool.shutdown();
        }
        // all tasks are done: copy the shared totals and build the report
        Map<String, BranchAccumulator> copies = new TreeMap<>();
        branches.forEach((b, totals) -> copies.put(b, totals.copy()));
        List<String> sortedInvalid = invalidRows.stream().sorted().toList();
        return ReportAssembler.assemble(month, copies, sortedInvalid);
    }

    private void readFile(Path file, Map<String, SharedBranchTotals> branches,
            ConcurrentLinkedQueue<String> invalidRows)
            throws InterruptedException {
        String name = file.getFileName().toString();
        // one shared object per branch, created only once (atomic)
        SharedBranchTotals totals = branches.computeIfAbsent(
                MonthFiles.branchOf(file), b -> new SharedBranchTotals());
        List<String> lines;
        // TODO 4: take a permit with openFiles.acquire() BEFORE the try
        try {
            int now = open.incrementAndGet();
            peakOpen.accumulateAndGet(now, Math::max);
            lines = MonthFiles.readLines(file);
        } finally {
            open.decrementAndGet();
            // TODO 5: give the permit back with openFiles.release()
        }
        for (int i = 1; i < lines.size(); i++) {
            try {
                totals.add(parser.parse(lines.get(i)));
            } catch (InvalidRowException e) {
                invalidRows.add("invalid row " + name + ":" + (i + 1));
            }
        }
    }

    /** Highest number of files that were open at the same time. */
    public int peakOpenFiles() {
        return peakOpen.get();
    }
}
```


 


 `src/test/java/edu/itc/salesreport/engine/SharedTotalsReportEngineTest.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.itc.salesreport.ingest.SalesDataGenerator;
import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SharedTotalsReportEngineTest {
    static final YearMonth MONTH = YearMonth.of(2026, 9);

    @TempDir
    static Path dataDir;
    static MonthlyReport expected;

    @BeforeAll
    static void generate() {
        new SalesDataGenerator().generate(MONTH, 300, 42L, dataDir);
        expected = new SequentialReportEngine().generate(MONTH, dataDir);
    }

    @Test
    void fiftyRunsEqualTheSequentialReport() {
        for (int run = 1; run <= 50; run++) {
            SharedTotalsReportEngine engine =
                    new SharedTotalsReportEngine(8, 4);
            MonthlyReport actual = engine.generate(MONTH, dataDir);
            assertEquals(expected.branches(), actual.branches(),
                    "branches, run " + run);
            assertEquals(expected.chain(), actual.chain(),
                    "chain, run " + run);
            assertEquals(sorted(expected.anomalies()),
                    sorted(actual.anomalies()), "anomalies, run " + run);
            assertTrue(engine.peakOpenFiles() <= 4,
                    "peak open files " + engine.peakOpenFiles());
        }
    }

    @Test
    void poolEngineFromLab04StillMatches() {
        MonthlyReport actual = new PoolReportEngine(8).generate(MONTH, dataDir);
        assertEquals(expected, actual);
    }

    private static List<String> sorted(List<String> list) {
        return list.stream().sorted().toList();
    }
}
```


 

`src/main/java/edu/itc/salesreport/engine/EngineTiming.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import edu.itc.salesreport.ingest.SalesDataGenerator;
import edu.itc.salesreport.model.MonthlyReport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Arrays;

/**
 * Times three engines on the same month: 1 warm-up run, then 5 measured
 * runs, prints the median. Usage: EngineTiming rowsPerFile threads
 */
public final class EngineTiming {
    public static void main(String[] args) throws Exception {
        int rowsPerFile = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        int threads = args.length > 1 ? Integer.parseInt(args[1]) : 8;
        YearMonth month = YearMonth.of(2026, 9);
        Path dataDir = Path.of("data", "rows-" + rowsPerFile);
        if (!Files.isDirectory(dataDir.resolve(month.toString()))) {
            new SalesDataGenerator().generate(month, rowsPerFile, 42L,
                    dataDir);
        }
        System.out.println("rows=" + 90L * rowsPerFile + " threads="
                + threads + " cores="
                + Runtime.getRuntime().availableProcessors());
        MonthlyReport expected =
                new SequentialReportEngine().generate(month, dataDir);
        SharedTotalsReportEngine shared =
                new SharedTotalsReportEngine(threads, 4);
        ReportEngine[] engines = {
            new SequentialReportEngine(),
            new PoolReportEngine(threads),
            shared
        };
        for (ReportEngine engine : engines) {
            engine.generate(month, dataDir);            // warm-up
            long[] ms = new long[5];
            boolean same = true;
            for (int i = 0; i < ms.length; i++) {
                long start = System.nanoTime();
                MonthlyReport r = engine.generate(month, dataDir);
                ms[i] = (System.nanoTime() - start) / 1_000_000;
                same &= r.chain().equals(expected.chain());
            }
            Arrays.sort(ms);
            System.out.printf("%-26s median %4d ms  runs %s  same=%b%n",
                    engine.getClass().getSimpleName(), ms[2],
                    Arrays.toString(ms), same);
        }
        System.out.println("peak open files (SharedTotalsReportEngine): "
                + shared.peakOpenFiles());
    }
}
```



 

### Expected output


 

```plaintext
$ mvn test
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.738 s -- in edu.itc.salesreport.engine.SharedTotalsReportEngineTest

# step 4, without synchronized on add() (shortened):
[ERROR] SharedTotalsReportEngineTest.fiftyRunsEqualTheSequentialReport:34 branches, run 1 ==>
  expected: <[BranchSummary[branch=BTB, revenue=97786.72, discounts=988.48, receipts=3028, ...
  but was:  <[BranchSummary[branch=BTB, revenue=82942.14, discounts=882.50, receipts=2829, ...

$ java -cp target/classes edu.itc.salesreport.engine.EngineTiming 2000 8
rows=180000 threads=8 cores=24
SequentialReportEngine     median  121 ms  runs [116, 120, 121, 134, 138]  same=true
PoolReportEngine           median   29 ms  runs [27, 28, 29, 34, 39]  same=true
SharedTotalsReportEngine   median  108 ms  runs [96, 105, 108, 122, 131]  same=true
peak open files (SharedTotalsReportEngine): 4
```



 

[** Show hints](#hint4)


 
 
 
 
- The latch: `CountDownLatch done = new CountDownLatch(files.size());`,
 then `done.countDown();` in the task's `finally`, and
 `if (!done.await(60, TimeUnit.SECONDS)) { throw ... }` after the
 loop.
 
- Without the latch, `generate` builds the report while tasks are still
 running: the test fails with wrong totals. That is exactly why the latch exists.
 
 
- `openFiles.acquire()` goes **before** `try`.
 If it is inside and `acquire` is interrupted, the
 `finally` would give back a permit you never took.
 
- `branches.computeIfAbsent(...)` on a `ConcurrentHashMap`
 creates each branch's object exactly once, even when two tasks of the same
 branch start together.
 
- If `peakOpenFiles()` is above 4, the `release()` is
 missing or in the wrong place; if the test hangs, a `countDown()` is
 missing.
 
 
 

 

### Acceptance checklist


 
 `SharedTotalsReportEngineTest` passes:
 50 runs equal to the sequential report, peak open files ≤ 4. 
 `countDown()` and
 `release()` are in `finally` blocks and `await` has
 a timeout. 
 `engine.md` shows the failure message
 of the test without `synchronized`. 
 `engine.md` has the timing table
 (median of 5 after 1 warm-up, CPU and cores) and the answer about sharing versus not
 sharing. 
 
 
 

 
 
 
 5 
 

## Cause, read and fix a deadlock


 Hard 
 60 min 
 
 
 

### Goal


 

Head office corrects revenue that was booked at the wrong branch: it moves an amount from one
 `BranchLedger` to another and must lock both. Two clerks moving in opposite
 directions deadlock. You cause the deadlock, read it in a thread dump with
 `jcmd`, fix it with a global lock order, and record what changed in this lab.
 Slides: [22 and 23](Chapter-05.html#22).



 

### Steps


 
 
- Create `BranchLedger.java`, `RevenueCorrections.java` (starter,
 `move` still calls `moveBroken`) and
 `DeadlockDemo.java`. Run `mvn -q compile`.
 
- Run `java -cp target/classes edu.itc.salesreport.engine.DeadlockDemo broken`.
 After about 4 seconds it prints `clerks still running: deadlock?` and its
 process id (pid). Leave it running.
 
- In a **second terminal** run `jcmd` (it lists the Java
 processes), then
 `jcmd 

 Thread.print > lab05/deadlock-dump.txt`. Stop the demo
 with Ctrl + C .
 
- In `lab05/deadlock.md`: copy the "Found one Java-level deadlock" part and
 write, for each clerk thread, its state, the lock it holds, the lock it waits for, and
 the source line.
 
- Implement `RevenueCorrections.move` with a global lock order (the smaller
 branch code first). Run `DeadlockDemo fixed` (it must finish with the sum
 `2000.00`), then create `RevenueCorrectionsTest` and run
 `mvn -q test`.
 
- Create `lab05/guarded-by.md`: one table row for **every** shared
 changing field of this lab (class, field, guard, why that guard). Start with the rows
 below.
 
- **Record what changed.** Create `lab05/README.md` with: a table
 of this lab's files (path, task, one-line purpose); the earlier-lab inputs you reused
 with their commit or tag (for example `lab-04`) or "fallback kit"; and a
 change-log row (date, who, what). Commit:
 `git commit -am "lab05: task 5, deadlock fix, guards, README"`.
 

 

### Starter code


 `src/main/java/edu/itc/salesreport/engine/BranchLedger.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import java.math.BigDecimal;

/** Revenue booked for one branch. Guard: the lock of "this". */
public final class BranchLedger {
    private final String branch;
    private BigDecimal revenue;

    public BranchLedger(String branch, BigDecimal revenue) {
        this.branch = branch;
        this.revenue = revenue;
    }

    public String branch() {
        return branch;
    }

    public synchronized BigDecimal revenue() {
        return revenue;
    }

    public synchronized void add(BigDecimal amount) {
        revenue = revenue.add(amount);
    }
}
```


 


 `src/main/java/edu/itc/salesreport/engine/RevenueCorrections.java`


 

```java
package edu.itc.salesreport.engine;

import java.math.BigDecimal;

/**
 * Head office moves revenue that was booked at the wrong branch.
 * Both ledgers must change together, so we hold both locks.
 */
public final class RevenueCorrections {

    /** BROKEN: locks "from" first. Two opposite moves can deadlock. */
    public static void moveBroken(BranchLedger from, BranchLedger to,
                                  BigDecimal amount) {
        synchronized (from) {
            synchronized (to) {
                from.add(amount.negate());
                to.add(amount);
            }
        }
    }

    /** FIXED: always lock the branch with the smaller code first. */
    public static void move(BranchLedger from, BranchLedger to,
                            BigDecimal amount) {
        // TODO: choose "first" and "second" so that first.branch() is
        //       alphabetically smaller than second.branch()
        //       (use compareTo), then lock first, then second.
        //       The two add(...) calls stay the same.
        moveBroken(from, to, amount);       // replace this line
    }
}
```


 

`src/main/java/edu/itc/salesreport/engine/DeadlockDemo.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import java.math.BigDecimal;

/**
 * Two head-office clerks correct bookings in opposite directions.
 * Usage: DeadlockDemo broken|fixed
 */
public final class DeadlockDemo {
    public static void main(String[] args) throws InterruptedException {
        boolean broken = args.length == 0 || args[0].equals("broken");
        BranchLedger pnh = new BranchLedger("PNH", new BigDecimal("1000.00"));
        BranchLedger rep = new BranchLedger("REP", new BigDecimal("1000.00"));
        BigDecimal amount = new BigDecimal("1.00");

        Thread clerk1 = new Thread(() -> {
            for (int i = 0; i < 100_000; i++) {
                if (broken) {
                    RevenueCorrections.moveBroken(pnh, rep, amount);
                } else {
                    RevenueCorrections.move(pnh, rep, amount);
                }
            }
        }, "clerk-PNH-to-REP");
        Thread clerk2 = new Thread(() -> {
            for (int i = 0; i < 100_000; i++) {
                if (broken) {
                    RevenueCorrections.moveBroken(rep, pnh, amount);
                } else {
                    RevenueCorrections.move(rep, pnh, amount);
                }
            }
        }, "clerk-REP-to-PNH");

        System.out.println("pid " + ProcessHandle.current().pid()
                + ", mode " + (broken ? "broken" : "fixed"));
        clerk1.start();
        clerk2.start();
        clerk1.join(2_000);                // wait at most 2 s each
        clerk2.join(2_000);
        if (clerk1.isAlive() || clerk2.isAlive()) {
            System.out.println("clerks still running: deadlock?");
            System.out.println("run: jcmd " + ProcessHandle.current().pid()
                    + " Thread.print    (then press Ctrl+C here)");
            clerk1.join();                 // waits forever
        }
        System.out.println("done: PNH " + pnh.revenue() + ", REP "
                + rep.revenue() + ", sum "
                + pnh.revenue().add(rep.revenue()));
    }
}
```


 


 `src/test/java/edu/itc/salesreport/engine/RevenueCorrectionsTest.java` (complete)
 


 

```java
package edu.itc.salesreport.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RevenueCorrectionsTest {

    @Test
    void oppositeMovesFinishAndKeepTheSum() {
        BranchLedger pnh = new BranchLedger("PNH", new BigDecimal("1000.00"));
        BranchLedger rep = new BranchLedger("REP", new BigDecimal("1000.00"));
        BigDecimal one = new BigDecimal("1.00");
        // fails (instead of hanging forever) if the threads deadlock
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            Thread a = new Thread(() -> {
                for (int i = 0; i < 100_000; i++) {
                    RevenueCorrections.move(pnh, rep, one);
                }
            });
            Thread b = new Thread(() -> {
                for (int i = 0; i < 100_000; i++) {
                    RevenueCorrections.move(rep, pnh, one);
                }
            });
            a.setDaemon(true);   // a deadlocked daemon thread cannot
            b.setDaemon(true);   // stop the JVM from exiting
            a.start();
            b.start();
            a.join();
            b.join();
        });
        assertEquals(new BigDecimal("2000.00"),
                pnh.revenue().add(rep.revenue()));
        assertEquals(new BigDecimal("1000.00"), pnh.revenue());
    }
}
```


 

`lab05/guarded-by.md` (start)


 

```markdown
| Class | Field | Guard | Why |
|-------|-------|-------|-----|
| SynchronizedRunningTotals | rows, revenue, byCategory | lock of `this` | all three change together in add() |
| AtomicRunningTotals | rows | LongAdder (atomic) | a counter updated by every row |
| SharedTotalsReportEngine | peakOpen | AtomicInteger | ... |
| BranchLedger | revenue | ... | ... |
```



 

### Expected output


 

```plaintext
$ java -cp target/classes edu.itc.salesreport.engine.DeadlockDemo broken
pid 13960, mode broken
clerks still running: deadlock?
run: jcmd 13960 Thread.print    (then press Ctrl+C here)

$ jcmd 13960 Thread.print        (second terminal, trimmed)
"clerk-PNH-to-REP" #35 [24132] prio=5 os_prio=0 cpu=0.00ms elapsed=7.50s ... waiting for monitor entry
   java.lang.Thread.State: BLOCKED (on object monitor)
	at edu.itc.salesreport.engine.RevenueCorrections.moveBroken(RevenueCorrections.java:16)
	- waiting to lock <0x000000062202a728> (a edu.itc.salesreport.engine.BranchLedger)
	- locked <0x0000000622420880> (a edu.itc.salesreport.engine.BranchLedger)
...
Found one Java-level deadlock:
=============================
"clerk-PNH-to-REP":
  waiting to lock monitor 0x0000023e4c31df20 (object 0x000000062202a728, a edu.itc.salesreport.engine.BranchLedger),
  which is held by "clerk-REP-to-PNH"

"clerk-REP-to-PNH":
  waiting to lock monitor 0x0000023e239006d0 (object 0x0000000622420880, a edu.itc.salesreport.engine.BranchLedger),
  which is held by "clerk-PNH-to-REP"
...
Found 1 deadlock.

$ java -cp target/classes edu.itc.salesreport.engine.DeadlockDemo fixed
pid 10956, mode fixed
done: PNH 1000.00, REP 1000.00, sum 2000.00

$ mvn test
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.056 s -- in edu.itc.salesreport.engine.RevenueCorrectionsTest
```


 

With the starter `move` (still broken) the test does not hang:
 it fails after 10 seconds with `execution timed out after 10000 ms`. That is the
 point of `assertTimeoutPreemptively` and the daemon threads.



 

[** Show hints](#hint5)


 
 
 
 
- The deadlock may need a few tries on some machines; on most it appears in the
 first second. Two threads, each 100,000 moves, give it many chances.
 
- In the dump, the hexadecimal numbers in `locked ` and
 `waiting to lock ` are object addresses: match them to
 see the cycle.
 
- The fix:
 `BranchLedger first = from, second = to; if (from.branch().compareTo(to.branch()) > 0) { first = to; second = from; }`,
 then `synchronized (first) { synchronized (second) { ... } }`.
 
- On Windows, if `jcmd` says "could not find", run both terminals as
 the same user and use the pid printed by the demo.
 
- `guarded-by.md`: also list the fields of
 `SharedBranchTotals`, `SharedTotalsReportEngine`
 (`open`, `peakOpen`, `openFiles`) and, if you
 did the challenge, `BoundedBuffer`.
 
 
 

 

### Acceptance checklist


 
 `lab05/deadlock-dump.txt` contains
 "Found one Java-level deadlock", and `deadlock.md` names the holder and
 the waiter of each lock. 
 `move` uses one global lock order;
 `DeadlockDemo fixed` finishes and `RevenueCorrectionsTest`
 passes. 
 `guarded-by.md` has a row for every
 shared changing field of the lab. 
 `lab05/README.md` lists the files, the
 reused inputs and a change-log row. 
 
 
 

 
 
 
 ★ 
 

## Challenge: your own blocking queue


 Extra credit 
 60 to 90 min 
 
 
 

### Goal


 

Write the queue that Lab-04's producer-consumer used, yourself: a `BoundedBuffer`
 with `wait`/`notifyAll`. Test it with 4 producers and 4 consumers,
 then use it instead of `ArrayBlockingQueue` in your Lab-04 producer-consumer
 engine. Slides: [13 and 14](Chapter-05.html#13).


 

### Steps


 
 
- Create `BoundedBuffer.java` from the starter and do the four TODOs. Use
 `while`, not `if`, around `wait()`.
 
- Create `BoundedBufferTest.java` (given in full) and run
 `mvn -q test`: the test repeats 10 times and every number sent must arrive
 exactly once.
 
- Replace the `ArrayBlockingQueue` in your Lab-04 producer-consumer engine with
 `BoundedBuffer` (keep the poison pill). Show that its report still equals
 `SequentialReportEngine` (add a test).
 
- Write a second version, `ConditionBuffer`, with a `ReentrantLock`
 and two `Condition`s, `notFull` and `notEmpty` (slide
 14), and run the same test on it.
 
- In `lab05/challenge.md`, explain in your own words: why `while`
 and not `if`; why `notifyAll` and not `notify` in the
 first version; why `signal` is enough in the second version.
 
- Optional: compare the speed of `ArrayBlockingQueue`,
 `BoundedBuffer` and `ConditionBuffer` with JMH
 (`org.openjdk.jmh:jmh-core:1.37` and the annotation processor
 `jmh-generator-annprocess:1.37`) or with the timing method of Task 3 (1
 warm-up, 5 runs, median).
 
 

### Starter code


 

`src/main/java/edu/itc/salesreport/engine/BoundedBuffer.java`


 

```java
package edu.itc.salesreport.engine;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A small blocking queue built with wait/notifyAll (challenge).
 * Guard: "items" is only used while holding the lock of "this".
 */
public final class BoundedBuffer<T> {
    private final Deque<T> items = new ArrayDeque<>();
    private final int capacity;

    public BoundedBuffer(int capacity) {
        this.capacity = capacity;
    }

    public synchronized void put(T item) throws InterruptedException {
        // TODO 1: while the buffer is full, wait()
        // TODO 2: add the item at the end, then notifyAll()
    }

    public synchronized T take() throws InterruptedException {
        // TODO 3: while the buffer is empty, wait()
        // TODO 4: remove the first item, notifyAll(), return the item
        return null;
    }
}
```


 

`src/test/java/edu/itc/salesreport/engine/BoundedBufferTest.java`
 (complete)


 

```java
package edu.itc.salesreport.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.RepeatedTest;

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
}
```


 

### Expected output


 

```plaintext
$ mvn test
[INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.306 s -- in edu.itc.salesreport.engine.BoundedBufferTest
```


 

[** Show hints](#hintC)


 
 
 
 
- `put`: `while (items.size() == capacity) { wait(); }`,
 then `items.addLast(item); notifyAll();`.
 
- With one wait set, producers and consumers wait in the same place.
 `notify()` could wake a producer when a consumer was needed, and
 everybody could end up waiting. `notifyAll()` avoids that.
 
- With the starter, the test fails at once (`take` returns
 `null`); a hang means a missing `notifyAll`, and
 `assertTimeoutPreemptively` stops it after 20 seconds.
 
- For `ConditionBuffer`, copy `RowBuffer` from slide 14 and
 make it generic (` `).
 
 
 
 

### Acceptance checklist


 
 `BoundedBuffer` passes
 `BoundedBufferTest` 10 times out of 10. 
 The Lab-04 producer-consumer engine uses
 `BoundedBuffer` and a test shows it still equals the sequential
 report. 
 `ConditionBuffer` (two conditions)
 passes the same test. 
 `lab05/challenge.md` answers the three
 "why" questions (and shows the optional speed table if you made one). 
 
 
 

 
 
 
 

## ** Grading rubric


 
 
 
 

| Component | Points | Full marks when… |
| --- | --- | --- |
| Task 1 · See the lost update | 10 | Four runs recorded with the CPU line; correct T1 \| T2 timeline; clear
 explanation. |
| Task 2 · Fix it with `synchronized` | 15 | 0 wrong runs, test passes 50 runs; both experiments done and explained. |
| Task 3 · Fix it with atomics | 20 | No lock, `merge` used, tests pass; the get + put trap explained;
 honest timing table with a correct "contention" explanation. |
| Task 4 · Shared engine, latch, semaphore | 25 | Stress test passes (50 runs equal to the sequential report, peak open files
 ≤ 4); the test shown to fail without the lock; timing table and the sharing
 answer. |
| Task 5 · Deadlock, guards, README | 20 | Dump read correctly; ordered `move` with a passing test; complete
 `guarded-by.md`; README with files, inputs and change log. |
| Code and Git quality | 10 | Short critical sections,
 `unlock`/`release`/`countDown` in
 `finally`, timeouts on waits, readable commits by both partners. |
| ★ Challenge (extra credit) | +20 | `BoundedBuffer` and `ConditionBuffer` pass the test,
 used in the Lab-04 engine, three answers written. |
| Total | 100 (+20) | |


 
 **Automatic deductions:** −10 if a class
 you call "fixed" (`SynchronizedRunningTotals`, `AtomicRunningTotals`,
 `SharedBranchTotals`) gives a wrong result in the grader's stress run · −10 if
 `SharedTotalsReportEngine` differs from `SequentialReportEngine` · −10
 if the fixed `move` can still deadlock · −5 per shared changing field missing
 from `guarded-by.md` (at most −15) · −5 for an `unlock()`,
 `release()` or `countDown()` that is not in a `finally`
 block · −5 for a timing claim based on a single run (no warm-up, no median) · −5 for
 `Thread.sleep` used to wait for another thread to finish (sleeping to
 *simulate work* is fine). 
 
 

 
 
 
 

## ** Submission


 
 
 
 
- Repository layout:
 

```plaintext
sales-report/
├── pom.xml
├── .gitignore                 # contains data/ and target/
├── src/main/java/edu/itc/salesreport/{model,ingest,engine}/...
├── src/test/java/edu/itc/salesreport/engine/...
└── lab05/                     # lost-update.md, fixes.md, engine.md,
                               # deadlock-dump.txt, deadlock.md,
                               # guarded-by.md, README.md, (challenge.md)
```


 
 
- Self-check from a fresh clone: `mvn -q verify` must pass (all tests green,
 each test class under 30 seconds). Then run
 `java -cp target/classes edu.itc.salesreport.engine.LostUpdateExperiment sync 20 8 50`
 and `... atomic 20 8 50`: both must print `0 wrong`.
 
- Push the branch `lab-05`, add the tag `lab-05`, and open a pull
 request titled `Lab-05 – `. In the description write three
 numbers: wrong runs of the unsafe totals with 8 threads, the median time of
 `SharedTotalsReportEngine`, and the peak open files.
 
 
 [* Back
 to Chapter 05 slides](Chapter-05.html)
 [** Retake the chapter quiz](Chapter-05.html#28)
 [** Lab-04](../04-MultithreadedDesignStructures/Lab-04.html)
