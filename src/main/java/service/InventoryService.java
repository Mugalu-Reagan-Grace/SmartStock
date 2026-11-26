package service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.SaleReceipt;
import model.StockTransaction;
import repository.ProductRepository;

/** Business rules for adding products, changing stock, and creating reports. */
public class InventoryService {
    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ProductRepository repository;
    private final Path reportDirectory;
    private final String locationScope;

    public InventoryService(ProductRepository repository, Path reportDirectory) {
        this(repository, reportDirectory, null);
    }

    private InventoryService(ProductRepository repository, Path reportDirectory, String locationScope) {
        this.repository = repository;
        this.reportDirectory = reportDirectory;
        this.locationScope = locationScope == null || locationScope.isBlank() ? null : locationScope.trim();
    }

    /** Returns a branch-scoped service; a null scope is reserved for administrators. */
    public InventoryService scopedTo(String location) {
        if (location == null || location.isBlank()) {
            throw new ValidationException("This account has no assigned branch.");
        }
        return new InventoryService(repository, reportDirectory, location);
    }

    public List<Product> getProducts() {
        return repository.findAll().stream().filter(this::canAccess).toList();
    }

    public Product findById(int id) {
        return repository.findById(id).filter(this::canAccess).orElse(null);
    }

    public Product findByBarcode(String barcode) {
        if (barcode == null) {
            return null;
        }
        return repository.findAll().stream().filter(this::canAccess)
                .filter(product -> product.getBarcode().equalsIgnoreCase(barcode.trim()))
                .findFirst().orElse(null);
    }

    public boolean isUniqueId(int id, int ignoredId) {
        return repository.findById(id).isEmpty() || id == ignoredId;
    }

    public boolean isUniqueBarcode(String barcode, int ignoredId) {
        if (barcode == null || barcode.isBlank()) {
            return true;
        }
        return repository.findAll().stream().noneMatch(product ->
                product.getBarcode().equalsIgnoreCase(barcode.trim()) && product.getId() != ignoredId);
    }

    public void addProduct(Product product) {
        validate(product);
        requireAccessibleLocation(product.getLocation());
        if (!isUniqueId(product.getId(), -1)) {
            throw new ValidationException("Product ID already exists.");
        }
        if (!isUniqueBarcode(product.getBarcode(), -1)) {
            throw new ValidationException("Barcode already exists.");
        }
        repository.save(product);
        recordTransaction(product, "ADD", product.getQuantity(), product.getQuantity());
        recordPurchase(product, product.getQuantity());
    }

    public void updateProduct(Product product) {
        validate(product);
        requireAccessibleLocation(product.getLocation());
        if (repository.findById(product.getId()).filter(this::canAccess).isEmpty()) {
            throw new ValidationException("Product not found.");
        }
        if (!isUniqueBarcode(product.getBarcode(), product.getId())) {
            throw new ValidationException("Barcode already exists.");
        }
        repository.save(product);
    }

    public void deleteProduct(int id) {
        Product product = repository.findById(id)
                .orElseThrow(() -> new ValidationException("Product not found."));
        recordTransaction(product, "DELETE", product.getQuantity(), 0);
        repository.deleteById(id);
    }

    public void restockProduct(int id, int quantity, String supplierName, String supplierContact) {
        if (quantity < 1) {
            throw new ValidationException("Restock quantity must be greater than zero.");
        }
        Product product = requireProduct(id);
        product.setQuantity(addStock(product.getQuantity(), quantity));
        if (supplierName != null && !supplierName.isBlank()) {
            product.setSupplierName(supplierName);
        }
        if (supplierContact != null && !supplierContact.isBlank()) {
            product.setSupplierContact(supplierContact);
        }
        repository.save(product);
        recordTransaction(product, "RESTOCK", quantity, product.getQuantity());
        recordPurchase(product, quantity);
    }

    public void sellProduct(int id, int quantity) {
        if (quantity < 1) {
            throw new ValidationException("Sale quantity must be greater than zero.");
        }
        Product product = requireProduct(id);
        if (quantity > product.getQuantity()) {
            throw new ValidationException("Not enough stock. Available quantity: "
                    + product.getQuantity() + " " + product.getUnitOfMeasure() + ".");
        }
        product.setQuantity(product.getQuantity() - quantity);
        repository.save(product);
        repository.appendTransaction(new StockTransaction(LocalDateTime.now(), product.getId(),
                product.getName(), "SALE", quantity, product.getUnitOfMeasure(),
                product.getQuantity(), product.getLocation(), product.getPrice() * quantity));
    }

    public SaleReceipt checkout(List<SaleLine> lines, PaymentMethod paymentMethod,
            double amountTendered) {
        if (lines == null || lines.isEmpty()) {
            throw new ValidationException("Add at least one product to the sale.");
        }
        if (paymentMethod == null) {
            throw new ValidationException("Select a payment method.");
        }
        if (!Double.isFinite(amountTendered) || amountTendered < 0) {
            throw new ValidationException("Enter a valid amount paid.");
        }
        for (SaleLine line : lines) {
            if (line == null || line.productId() < 1 || line.quantity() < 1) {
                throw new ValidationException("Cart quantities must be positive whole numbers.");
            }
            requireProduct(line.productId());
        }
        try {
            return repository.checkout(lines, paymentMethod, amountTendered, LocalDateTime.now());
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }
    }

    public List<SaleReceipt> salesHistory() {
        return repository.findSales().stream()
                .filter(sale -> canAccessLocation(sale.location())).toList();
    }

    private static int addStock(int current, int addition) {
        long result = (long) current + addition;
        if (result > Integer.MAX_VALUE) {
            throw new ValidationException("Stock quantity is too large.");
        }
        return (int) result;
    }

    private Product requireProduct(int id) {
        return repository.findById(id)
                .filter(this::canAccess)
                .orElseThrow(() -> new ValidationException("Product not found."));
    }

    private boolean canAccess(Product product) {
        return locationScope == null || canAccessLocation(product.getLocation());
    }

    private boolean canAccessLocation(String location) {
        return locationScope == null
                || locationScope.equalsIgnoreCase(location == null ? "" : location.trim());
    }

    private void requireAccessibleLocation(String location) {
        if (!canAccessLocation(location)) {
            throw new ValidationException("Your account is limited to branch " + locationScope + ".");
        }
    }

    private void recordTransaction(Product product, String action, int quantity, int balanceAfter) {
        repository.appendTransaction(new StockTransaction(LocalDateTime.now(), product.getId(),
                product.getName(), action, quantity, product.getUnitOfMeasure(),
                balanceAfter, product.getLocation()));
    }

    private void recordPurchase(Product product, int quantity) {
        if (!product.isCostPriceKnown()) {
            return;
        }
        repository.appendPurchase(new PurchaseRecord(LocalDateTime.now(), product.getId(),
                product.getName(), product.getSupplierName(), product.getSupplierContact(),
                quantity, product.getUnitOfMeasure(), product.getCostPrice(),
                product.getCostPrice() * quantity, product.getLocation()));
    }

    private static void validate(Product product) {
        if (product == null) {
            throw new ValidationException("Product details are required.");
        }
        if (product.getId() < 1) {
            throw new ValidationException("Product ID must be greater than zero.");
        }
        if (product.getName().isBlank() || product.getBarcode().isBlank()
                || product.getLocation().isBlank() || product.getUnitOfMeasure().isBlank()
                || product.getSupplierName().isBlank() || product.getCategory().isBlank()
                || product.getSupplierContact().isBlank()) {
            throw new ValidationException(
                    "Name, barcode, location, unit of measure, supplier, supplier contact, and category are required.");
        }
        if (product.getQuantity() < 0 || product.getReorderLevel() < 0
                || product.getExpiryAlertDays() < 0) {
            throw new ValidationException("Quantity, reorder level, and expiry alert days cannot be negative.");
        }
        if (!Double.isFinite(product.getPrice()) || product.getPrice() < 0) {
            throw new ValidationException("Price must be a valid amount of zero or more.");
        }
        if (!Double.isFinite(product.getCostPrice()) || product.getCostPrice() < 0) {
            throw new ValidationException("Cost price must be a valid amount of zero or more.");
        }
        for (String value : List.of(product.getName(), product.getBarcode(), product.getLocation(),
                product.getUnitOfMeasure(), product.getSupplierName(), product.getSupplierContact(),
                product.getCategory())) {
            if (value.contains("|") || value.contains("\n") || value.contains("\r")) {
                throw new ValidationException("Product fields cannot contain a pipe or a line break.");
            }
        }
    }

    public List<Product> getLowStockProducts() {
        return getProducts().stream().filter(Product::isLowStock).toList();
    }

    public double totalStockValue() {
        return getProducts().stream().mapToDouble(product ->
                product.getQuantity() * product.getPrice()).sum();
    }

    public long stockedProductCount() {
        return getProducts().stream().filter(product -> product.getQuantity() > 0).count();
    }

    public long outOfStockProductCount() {
        return getProducts().stream().filter(product -> product.getQuantity() == 0).count();
    }

    public long locationCount() {
        return getProducts().stream().map(Product::getLocation).distinct().count();
    }

    public Map<String, Long> stockByLocation() {
        return stockByLocation(getProducts());
    }

    private static Map<String, Long> stockByLocation(List<Product> products) {
        Map<String, Long> stock = new LinkedHashMap<>();
        products.stream().sorted(Comparator
                .comparing(Product::getLocation, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Product::getUnitOfMeasure, String.CASE_INSENSITIVE_ORDER))
                .forEach(product -> stock.merge(locationAndUnit(product),
                        (long) product.getQuantity(), Long::sum));
        return stock;
    }

    public InventorySummary summarize(List<Product> products, List<StockTransaction> transactions) {
        List<Product> low = products.stream().filter(Product::isLowStock).toList();
        Map<String, Long> locations = stockByLocation(products);
        long sales = transactions.stream().filter(tx -> "SALE".equalsIgnoreCase(tx.action())).count();
        long restocks = transactions.stream().filter(tx -> "RESTOCK".equalsIgnoreCase(tx.action())).count();
        return new InventorySummary(products.size(),
                products.stream().filter(product -> product.getQuantity() > 0).count(),
                products.stream().mapToDouble(product -> product.getQuantity() * product.getPrice()).sum(),
                products.stream().filter(product -> product.getQuantity() == 0).count(),
                low, locations.size(), locations, sales, restocks);
    }

    private static String locationAndUnit(Product product) {
        return product.getLocation() + " (" + product.getUnitOfMeasure() + ")";
    }

    public List<StockTransaction> transactionHistory() {
        return repository.findTransactions().stream()
                .filter(tx -> canAccessLocation(tx.location())).toList();
    }

    public List<PurchaseRecord> purchaseHistory() {
        return repository.findPurchases().stream()
                .filter(purchase -> canAccessLocation(purchase.location())).toList();
    }

    public void deleteTransaction(StockTransaction transaction) {
        if (transaction == null) {
            throw new ValidationException("Select a stock transaction first.");
        }
        requireAccessibleLocation(transaction.location());
        repository.deleteTransaction(transaction);
    }

    public void deletePurchase(PurchaseRecord purchase) {
        if (purchase == null) {
            throw new ValidationException("Select a purchase record first.");
        }
        requireAccessibleLocation(purchase.location());
        repository.deletePurchase(purchase);
    }

    public long[] transactionCounts() {
        long sales = 0;
        long restocks = 0;
        for (StockTransaction tx : transactionHistory()) {
            if ("SALE".equalsIgnoreCase(tx.action())) {
                sales++;
            } else if ("RESTOCK".equalsIgnoreCase(tx.action())) {
                restocks++;
            }
        }
        return new long[] {sales, restocks};
    }

    public String exportReport(ReportType reportType) {
        String fileName = ExportFileNames.timestampedName(reportType.fileName(),
                ".csv", LocalDateTime.now());
        Path destination = reportDirectory.resolve(fileName);
        exportReport(reportType, destination);
        return fileName;
    }

    public void exportReport(ReportType reportType, Path destination) {
        exportReport(reportType, destination, ReportFilter.all());
    }

    public void exportReport(ReportType reportType, Path destination, ReportFilter filter) {
        String contents = csvContents(createReportData(reportType, filter));
        writeReport(destination, contents);
    }

    /** Builds the same filtered table used by the report preview and CSV export. */
    public TabularData createReportData(ReportType reportType, ReportFilter filter) {
        if (reportType == null || filter == null) {
            throw new ValidationException("Select a report and valid filters.");
        }
        ReportFilter effectiveFilter = effectiveFilter(filter);
        List<Product> products = repository.findAll().stream()
                .filter(product -> effectiveFilter.includesLocation(product.getLocation())).toList();
        return switch (reportType) {
            case SUMMARY -> summaryData(products, repository.findTransactions().stream()
                    .filter(tx -> effectiveFilter.includesLocation(tx.location())).toList());
            case LOW_STOCK -> lowStockData(products.stream().filter(Product::isLowStock).toList());
            case STOCK_BY_LOCATION -> locationData(stockByLocation(products));
            case STOCK_TRANSACTIONS -> transactionData(repository.findTransactions().stream()
                    .filter(tx -> effectiveFilter.includesLocation(tx.location()))
                    .filter(tx -> effectiveFilter.includesTimestamp(tx.timestamp())).toList());
            case PURCHASE_HISTORY -> purchaseData(repository.findPurchases().stream()
                    .filter(purchase -> effectiveFilter.includesLocation(purchase.location()))
                    .filter(purchase -> effectiveFilter.includesTimestamp(purchase.timestamp())).toList());
            case PROFIT_LOSS -> profitLossData(repository.findSales().stream()
                    .filter(sale -> effectiveFilter.includesLocation(sale.location()))
                    .filter(sale -> effectiveFilter.includesTimestamp(sale.timestamp())).toList());
        };
    }

    private ReportFilter effectiveFilter(ReportFilter requested) {
        if (locationScope == null) return requested;
        if (requested.location() != null && !locationScope.equalsIgnoreCase(requested.location())) {
            throw new ValidationException("Your account can only view reports for branch " + locationScope + ".");
        }
        return ReportFilter.withDateTimes(locationScope,
                requested.fromDateTime(), requested.throughDateTime());
    }

    private static TabularData profitLossData(List<SaleReceipt> sales) {
        double revenue = sales.stream().mapToDouble(SaleReceipt::total).sum();
        double cost = sales.stream().mapToDouble(SaleReceipt::costOfGoodsSold).sum();
        List<SaleReceipt> complete = sales.stream().filter(SaleReceipt::hasCompleteCostData).toList();
        double completeProfit = complete.stream().mapToDouble(SaleReceipt::grossProfit).sum();
        double completeGrossProfit = complete.stream().mapToDouble(sale ->
                Math.max(0, sale.grossProfit())).sum();
        double completeGrossLoss = complete.stream().mapToDouble(sale ->
                Math.max(0, -sale.grossProfit())).sum();
        double completeRevenue = complete.stream().mapToDouble(SaleReceipt::total).sum();
        double completeCost = complete.stream().mapToDouble(SaleReceipt::costOfGoodsSold).sum();
        List<List<Object>> rows = new java.util.ArrayList<>();
        rows.add(List.of("receiptCount", sales.size()));
        rows.add(List.of("salesRevenueUGX", money(revenue)));
        rows.add(List.of("knownCostOfGoodsSoldUGX", money(cost)));
        rows.add(List.of("grossProfitCompleteCostSalesUGX", money(completeGrossProfit)));
        rows.add(List.of("grossLossCompleteCostSalesUGX", money(completeGrossLoss)));
        rows.add(List.of("netProfitCompleteCostSalesUGX", money(completeProfit)));
        rows.add(List.of("revenueWithCompleteCostDataUGX", money(completeRevenue)));
        rows.add(List.of("costWithCompleteCostDataUGX", money(completeCost)));
        rows.add(List.of("receiptsMissingCostData", sales.size() - complete.size()));
        sales.stream().sorted(Comparator.comparing(SaleReceipt::timestamp)).forEach(sale -> {
            rows.add(List.of(TIMESTAMP.format(sale.timestamp()), sale.receiptNumber(), sale.location(),
                    sale.paymentMethod().displayName(), money(sale.total()), money(sale.costOfGoodsSold()),
                    sale.hasCompleteCostData() ? money(sale.grossProfit()) : "Unknown",
                    sale.hasCompleteCostData() ? "Complete" : "Missing item cost"));
        });
        return new TabularData("Sales profit and loss",
                List.of("timestampOrMetric", "receiptOrValue", "location", "paymentMethod",
                        "salesRevenueUGX", "knownCostOfGoodsSoldUGX",
                        "grossProfitForCompleteCostSalesUGX", "costDataStatus"), rows);
    }

    private TabularData summaryData(List<Product> products, List<StockTransaction> transactions) {
        InventorySummary summary = summarize(products, transactions);
        return new TabularData("Inventory summary", List.of("metric", "value"), List.of(
                List.of("generatedAt", TIMESTAMP.format(LocalDateTime.now())),
                List.of("productCount", summary.productCount()),
                List.of("stockValuationUGX", money(summary.totalStockValue())),
                List.of("productsWithStock", summary.stockedProductCount()),
                List.of("productsOutOfStock", summary.outOfStockProductCount()),
                List.of("salesRecorded", summary.salesRecorded()),
                List.of("restocksRecorded", summary.restocksRecorded()),
                List.of("lowStockItems", summary.lowStockProducts().size())));
    }

    private static TabularData lowStockData(List<Product> products) {
        List<List<Object>> rows = products.stream().map(product -> List.<Object>of(
                product.getId(), product.getName(), product.getLocation(), product.getQuantity(),
                product.getUnitOfMeasure(), product.getReorderLevel(),
                product.getSupplierName(), product.getSupplierContact())).toList();
        return new TabularData("Low-stock products",
                List.of("id", "name", "location", "quantity", "unitOfMeasure",
                        "reorderLevel", "supplierName", "supplierContact"), rows);
    }

    private static TabularData locationData(Map<String, Long> locations) {
        List<List<Object>> rows = locations.entrySet().stream()
                .map(entry -> List.<Object>of(entry.getKey(), entry.getValue())).toList();
        return new TabularData("Stock by location",
                List.of("locationAndUnit", "totalQuantity"), rows);
    }

    private static TabularData transactionData(List<StockTransaction> transactions) {
        List<List<Object>> rows = transactions.stream().map(tx -> List.<Object>of(
                TIMESTAMP.format(tx.timestamp()), tx.productId(), tx.productName(), tx.action(),
                tx.quantity(), tx.unitOfMeasure(), tx.balanceAfter(), tx.location(),
                money(tx.amountCollected()))).toList();
        return new TabularData("Stock transactions",
                List.of("timestamp", "productId", "productName", "action", "quantity",
                        "unitOfMeasure", "balanceAfter", "location", "amountCollectedUGX"), rows);
    }

    private static TabularData purchaseData(List<PurchaseRecord> purchases) {
        List<List<Object>> rows = purchases.stream().map(purchase -> List.<Object>of(
                TIMESTAMP.format(purchase.timestamp()), purchase.productId(), purchase.productName(),
                purchase.supplierName(), purchase.supplierContact(), purchase.quantity(),
                purchase.unitOfMeasure(), money(purchase.unitCost()), money(purchase.totalCost()),
                purchase.location())).toList();
        return new TabularData("Purchase history",
                List.of("timestamp", "productId", "productName", "supplierName", "supplierContact",
                        "quantity", "unitOfMeasure", "unitCost", "totalCost", "location"), rows);
    }

    private static String csvContents(TabularData data) {
        StringBuilder text = new StringBuilder();
        text.append(String.join(",", data.headers())).append('\n');
        for (List<Object> row : data.rows()) {
            text.append(row.stream().map(value -> value instanceof Number
                            ? String.valueOf(value) : csv(String.valueOf(value)))
                    .collect(java.util.stream.Collectors.joining(","))).append('\n');
        }
        return text.toString();
    }

    private static void writeReport(Path destination, String contents) {
        try {
            Path absoluteDestination = destination.toAbsolutePath();
            Files.createDirectories(absoluteDestination.getParent());
            Files.writeString(absoluteDestination, contents, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not export report to " + destination + ".", e);
        }
    }

    public static String displayMoney(double amount) {
        return String.format(Locale.US, "%,.2f", amount);
    }

    private static String money(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }

    private static String csv(String value) {
        String normalized = value == null ? "" : value;
        if (normalized.contains(",") || normalized.contains("\"")
                || normalized.contains("\n") || normalized.contains("\r")) {
            return "\"" + normalized.replace("\"", "\"\"") + "\"";
        }
        return normalized;
    }
}
