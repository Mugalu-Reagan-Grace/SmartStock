package service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.StockTransaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.CsvInventoryRepository;
import service.ReportType;

class InventoryServiceTest {
    @TempDir
    Path temporaryDirectory;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        service = new InventoryService(new CsvInventoryRepository(temporaryDirectory), temporaryDirectory);
    }

    @Test
    void supportsUniqueIdsRestockingSellingAndLowStockAlerts() {
        Product product = product(11, 3);
        service.addProduct(product);
        assertThrows(ValidationException.class, () -> service.addProduct(product(11, 2)));
        assertEquals(1, service.getLowStockProducts().size());

        service.restockProduct(11, 4, "Paper Co.", "555-0100");
        service.sellProduct(11, 2);

        assertEquals(5, service.findById(11).getQuantity());
        assertEquals(1, service.transactionCounts()[0]);
        assertEquals(1, service.transactionCounts()[1]);
        assertEquals(2, service.purchaseHistory().size());
        assertEquals(3000.0, service.transactionHistory().stream()
                .filter(transaction -> "SALE".equals(transaction.action()))
                .findFirst().orElseThrow().amountCollected());
    }

    @Test
    void checkoutCreatesReceiptUpdatesStockAndReportsKnownProfit() {
        Product product = product(14, 5);
        product.setCostPrice(800);
        product.setCostPriceKnown(true);
        service.addProduct(product);

        var receipt = service.checkout(List.of(new SaleLine(14, 2)),
                PaymentMethod.CASH, 4000);

        assertEquals(3000, receipt.total());
        assertEquals(4000, receipt.amountTendered());
        assertEquals(1000, receipt.changeDue());
        assertEquals(1600, receipt.costOfGoodsSold());
        assertEquals(1400, receipt.grossProfit());
        assertTrue(receipt.hasCompleteCostData());
        assertEquals(3, service.findById(14).getQuantity());
        assertEquals(receipt.receiptNumber(), service.salesHistory().get(0).receiptNumber());
        assertEquals(1, service.transactionCounts()[0]);

        var report = service.createReportData(ReportType.PROFIT_LOSS,
                new ReportFilter("MainStore", LocalDate.now(), LocalDate.now()));
        assertTrue(report.rows().stream().anyMatch(row -> row.get(0).equals("grossProfitCompleteCostSalesUGX")
                && row.get(1).equals("1400.00")));
    }

    @Test
    void checkoutRejectsUnderpaymentWithoutChangingStock() {
        Product product = product(15, 2);
        service.addProduct(product);

        assertThrows(ValidationException.class, () -> service.checkout(
                List.of(new SaleLine(15, 1)), PaymentMethod.CASH, 1));

        assertEquals(2, service.findById(15).getQuantity());
        assertTrue(service.salesHistory().isEmpty());
    }

    @Test
    void reportsMissingLegacyCostAsUnknownInsteadOfCalculatingProfit() {
        Product legacyItem = product(16, 3);
        legacyItem.setCostPriceKnown(false);
        service.addProduct(legacyItem);

        var receipt = service.checkout(List.of(new SaleLine(16, 1)),
                PaymentMethod.CASH, 1500);
        var report = service.createReportData(ReportType.PROFIT_LOSS,
                new ReportFilter("MainStore", LocalDate.now(), LocalDate.now()));

        assertTrue(!receipt.hasCompleteCostData());
        assertTrue(report.rows().stream().anyMatch(row -> row.get(0).equals("receiptsMissingCostData")
                && row.get(1).equals(1)));
        assertTrue(report.rows().stream().anyMatch(row -> row.get(1).equals(receipt.receiptNumber())
                && row.get(6).equals("Unknown") && row.get(7).equals("Missing item cost")));
    }

    @Test
    void branchScopedServiceCannotViewOrOperateOnAnotherBranch() {
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);
        InventoryService administratorView = new InventoryService(repository, temporaryDirectory);
        Product east = product(17, 4);
        east.setLocation("East");
        administratorView.addProduct(east);
        Product west = product(18, 5);
        west.setLocation("West");
        administratorView.addProduct(west);

        InventoryService eastView = administratorView.scopedTo("East");
        assertEquals(List.of(17), eastView.getProducts().stream().map(Product::getId).toList());
        assertEquals(null, eastView.findById(18));
        assertThrows(ValidationException.class,
                () -> eastView.restockProduct(18, 1, "Supplier", "555"));
        assertThrows(ValidationException.class, () -> eastView.checkout(
                List.of(new SaleLine(18, 1)), PaymentMethod.CASH, 1500));
        assertThrows(ValidationException.class, () -> eastView.createReportData(
                ReportType.SUMMARY, new ReportFilter("West", null, null)));
        assertEquals(List.of("East"), eastView.createReportData(
                ReportType.STOCK_BY_LOCATION, ReportFilter.all()).rows().stream()
                .map(row -> ((String) row.get(0)).split(" \\(")[0]).toList());
    }

    @Test
    void preventsSellingMoreThanAvailableAndExportsReports() {
        service.addProduct(product(12, 3));
        assertThrows(ValidationException.class, () -> service.sellProduct(12, 4));
        assertEquals(3, service.findById(12).getQuantity());

        String summaryFile = service.exportReport(ReportType.SUMMARY);
        assertTrue(summaryFile.matches("report_summary_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2}-\\d{3}\\.csv"));
        assertTrue(java.nio.file.Files.exists(temporaryDirectory.resolve(summaryFile)));

        String lowStockFile = service.exportReport(ReportType.LOW_STOCK);
        assertTrue(lowStockFile.startsWith("report_low_stock_"));
        assertTrue(java.nio.file.Files.exists(temporaryDirectory.resolve(lowStockFile)));

        String locationFile = service.exportReport(ReportType.STOCK_BY_LOCATION);
        assertTrue(locationFile.startsWith("report_stock_by_location_"));
        assertTrue(java.nio.file.Files.exists(temporaryDirectory.resolve(locationFile)));
    }

    @Test
    void totalsStockByLocationWithoutIntegerOverflow() {
        service.addProduct(product(21, Integer.MAX_VALUE));
        service.addProduct(product(22, Integer.MAX_VALUE));

        assertEquals(2L * Integer.MAX_VALUE, service.stockByLocation().get("MainStore (units)"));
    }

    @Test
    void doesNotCombineDifferentUnitsInLocationTotals() {
        Product boxes = product(31, 4);
        boxes.setUnitOfMeasure("boxes");
        Product dozens = product(32, 3);
        dozens.setUnitOfMeasure("dozens");
        service.addProduct(boxes);
        service.addProduct(dozens);

        assertEquals(4L, service.stockByLocation().get("MainStore (boxes)"));
        assertEquals(3L, service.stockByLocation().get("MainStore (dozens)"));
    }

    @Test
    void exportsSelectedReportToChosenLocation() throws Exception {
        Path chosenDirectory = temporaryDirectory.resolve("chosen-folder");
        Path destination = chosenDirectory.resolve("my_inventory_2026-11-24_21-20-16-123.csv");

        service.exportReport(ReportType.SUMMARY, destination);

        assertTrue(Files.exists(destination));
        assertTrue(Files.readString(destination).contains("productCount,0"));
        assertEquals(false, Files.exists(temporaryDirectory.resolve("report_summary.csv")));
    }

    @Test
    void previewsAndExportsTransactionsAndPurchasesForInclusiveDateAndLocationFilters()
            throws Exception {
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);
        InventoryService filteredService = new InventoryService(repository, temporaryDirectory);
        Product branchAProduct = product(11, 2);
        branchAProduct.setLocation("Branch A");
        repository.save(branchAProduct);
        Product branchBProduct = product(12, 1);
        branchBProduct.setLocation("Branch B");
        repository.save(branchBProduct);
        LocalDateTime monday = LocalDateTime.of(2026, 11, 23, 9, 0);
        repository.appendTransaction(new StockTransaction(monday, 1, "Monday sale",
                "SALE", 2, "boxes", 8, "Branch A", 100));
        repository.appendTransaction(new StockTransaction(monday.plusDays(1), 2, "Tuesday restock",
                "RESTOCK", 4, "units", 14, "Branch B"));
        repository.appendTransaction(new StockTransaction(monday.plusDays(2), 3, "Wednesday sale",
                "SALE", 1, "boxes", 7, "Branch A", 50));
        repository.appendTransaction(new StockTransaction(monday.plusDays(3), 4, "Thursday sale",
                "SALE", 1, "boxes", 6, "Branch A", 50));
        repository.appendPurchase(new PurchaseRecord(monday, 1, "Monday sale", "Supplier A",
                "555-0101", 2, "boxes", 20, 40, "Branch A"));
        repository.appendPurchase(new PurchaseRecord(monday.plusDays(1), 2, "Tuesday restock",
                "Supplier B", "555-0102", 4, "units", 5, 20, "Branch B"));
        repository.appendPurchase(new PurchaseRecord(monday.plusDays(2), 3, "Wednesday sale",
                "Supplier A", "555-0101", 1, "boxes", 20, 20, "Branch A"));

        ReportFilter filter = new ReportFilter("Branch A",
                LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 25));
        var transactions = filteredService.createReportData(ReportType.STOCK_TRANSACTIONS, filter);
        var purchases = filteredService.createReportData(ReportType.PURCHASE_HISTORY, filter);
        assertEquals(2, transactions.rows().size());
        assertEquals(Set.of("Monday sale", "Wednesday sale"), transactions.rows().stream()
                .map(row -> (String) row.get(2)).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, purchases.rows().size());

        var lowStock = filteredService.createReportData(ReportType.LOW_STOCK,
                new ReportFilter("Branch A", null, null));
        assertEquals(1, lowStock.rows().size());
        assertEquals(11, lowStock.rows().get(0).get(0));
        var branchStock = filteredService.createReportData(ReportType.STOCK_BY_LOCATION,
                new ReportFilter("Branch A", null, null));
        assertEquals(List.of("Branch A (units)", 2L), branchStock.rows().get(0));

        Path output = temporaryDirectory.resolve("branch-a-mon-to-wed.csv");
        filteredService.exportReport(ReportType.STOCK_TRANSACTIONS, output, filter);
        String csv = Files.readString(output);
        assertTrue(csv.contains("Monday sale"));
        assertTrue(csv.contains("Wednesday sale"));
        assertTrue(!csv.contains("Thursday sale"));
        assertTrue(!csv.contains("Tuesday restock"));
    }

    @Test
    void reportFilterIncludesBoundaryDatesAndRejectsReversedRange() {
        ReportFilter filter = new ReportFilter(null,
                LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 25));
        assertTrue(filter.includesDate(LocalDate.of(2026, 11, 23)));
        assertTrue(filter.includesDate(LocalDate.of(2026, 11, 25)));
        assertTrue(!filter.includesDate(LocalDate.of(2026, 11, 26)));
        assertThrows(ValidationException.class, () -> new ReportFilter("Branch A",
                LocalDate.of(2026, 11, 26), LocalDate.of(2026, 11, 25)));
    }

    @Test
    void reportFilterIncludesExactDateTimeBoundsAndExcludesOutsideTimes() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 25, 9, 30);
        LocalDateTime end = LocalDateTime.of(2026, 11, 25, 16, 45);
        ReportFilter filter = ReportFilter.withDateTimes("Branch A", start, end);

        assertTrue(filter.includesTimestamp(start));
        assertTrue(filter.includesTimestamp(end));
        assertTrue(filter.includesTimestamp(LocalDateTime.of(2026, 11, 25, 12, 0)));
        assertTrue(!filter.includesTimestamp(start.minusMinutes(1)));
        assertTrue(!filter.includesTimestamp(end.plusMinutes(1)));
        assertThrows(ValidationException.class, () -> ReportFilter.withDateTimes(
                "Branch A", end, start));
    }

    @Test
    void historicalReportsIncludeExactDateTimeBoundariesOnly() {
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);
        InventoryService reportService = new InventoryService(repository, temporaryDirectory);
        LocalDateTime start = LocalDateTime.of(2026, 11, 25, 9, 30);
        LocalDateTime end = LocalDateTime.of(2026, 11, 25, 16, 45);
        repository.appendTransaction(new StockTransaction(start, 1, "At start",
                "RESTOCK", 1, "units", 1, "MainStore"));
        repository.appendTransaction(new StockTransaction(end, 2, "At end",
                "RESTOCK", 1, "units", 1, "MainStore"));
        repository.appendTransaction(new StockTransaction(start.minusMinutes(1), 3, "Before",
                "RESTOCK", 1, "units", 1, "MainStore"));
        repository.appendTransaction(new StockTransaction(end.plusMinutes(1), 4, "After",
                "RESTOCK", 1, "units", 1, "MainStore"));

        var report = reportService.createReportData(ReportType.STOCK_TRANSACTIONS,
                ReportFilter.withDateTimes("MainStore", start, end));

        assertEquals(2, report.rows().size());
        assertEquals(Set.of("At start", "At end"), report.rows().stream()
                .map(row -> (String) row.get(2)).collect(java.util.stream.Collectors.toSet()));
    }

    private static Product product(int id, int quantity) {
        Product product = new Product();
        product.setId(id);
        product.setName("Item " + id);
        product.setBarcode("CODE-" + id);
        product.setLocation("MainStore");
        product.setQuantity(quantity);
        product.setPrice(1500.0);
        product.setCostPrice(800);
        product.setCostPriceKnown(true);
        product.setReorderLevel(5);
        product.setSupplierName("Paper Co.");
        product.setSupplierContact("555-0100");
        return product;
    }
}
