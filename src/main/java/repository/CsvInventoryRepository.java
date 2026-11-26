package repository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.SaleReceipt;
import model.SaleReceiptItem;
import model.StockTransaction;
import service.ValidationException;

/** Reads and writes the pipe-delimited inventory and CSV history files. */
public class CsvInventoryRepository implements ProductRepository {
    private static final Logger LOGGER = Logger.getLogger(CsvInventoryRepository.class.getName());
    private static final String PRODUCT_HEADER =
            "id|name|barcode|location|quantity|unitOfMeasure|price|reorderLevel|supplierName|supplierContact|category|costPrice|costPriceKnown|expiryDate|expiryAlertDays";
    private static final String SALE_HEADER =
            "receiptNumber,timestamp,paymentMethod,receiptLocation,subtotal,total,amountTendered,changeDue,"
            + "productId,productName,barcode,quantity,unitOfMeasure,unitPrice,unitCost,costKnown,lineTotal,lineCost,location";
    private static final String TRANSACTION_HEADER =
            "timestamp,productId,productName,action,quantity,unitOfMeasure,balanceAfter,location,amountCollected";
    private static final String PURCHASE_HEADER =
            "timestamp,productId,productName,supplierName,supplierContact,quantity,unitOfMeasure,unitCostUGX,totalCostUGX,location";
    private static final DateTimeFormatter CURRENT_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter PREVIOUS_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Path productFile;
    private final Path simpleFile;
    private final Path oldTextFile;
    private final Path transactionFile;
    private final Path purchaseFile;
    private final Path salesFile;
    private final List<Product> products = new ArrayList<>();
    private final List<SaleReceipt> sales = new ArrayList<>();

    public CsvInventoryRepository(Path dataDirectory) {
        productFile = dataDirectory.resolve("inventory_data.csv");
        simpleFile = dataDirectory.resolve("simple_inventory_data.csv");
        oldTextFile = dataDirectory.resolve("inventory.txt");
        transactionFile = dataDirectory.resolve("transactions.csv");
        purchaseFile = dataDirectory.resolve("purchase_history.csv");
        salesFile = dataDirectory.resolve("sales_receipts.csv");
        loadProducts();
        loadSales();
    }

    private void loadProducts() {
        Path source = Files.isRegularFile(productFile) ? productFile
                : Files.isRegularFile(simpleFile) ? simpleFile : oldTextFile;
        if (!Files.isRegularFile(source)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(source, StandardCharsets.UTF_8);
            boolean needsMigration = !source.equals(productFile);
            if (source.equals(oldTextFile)) {
                loadOldTextProducts(lines, source);
                saveAll();
                return;
            }
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty() || line.toLowerCase(java.util.Locale.ROOT).startsWith("id|")) {
                    continue;
                }
                Product product;
                try {
                    product = parseProduct(line);
                    if (line.split("\\|", -1).length != 15) {
                        needsMigration = true;
                    }
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "Skipping invalid inventory row " + (i + 1)
                            + " in " + source + ".", e);
                    continue;
                }
                if (findLoaded(product.getId()).isPresent()) {
                    LOGGER.warning("Skipping duplicate product ID " + product.getId()
                            + " in " + source + ":" + (i + 1));
                    continue;
                }
                products.add(product);
            }
            products.sort(Comparator.comparingInt(Product::getId));
            if (needsMigration) {
                saveAll();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read inventory file " + source + ".", e);
        }
    }

    private void loadOldTextProducts(List<String> lines, Path source) {
        for (int i = 0; i + 2 < lines.size(); i += 3) {
            try {
                String[] balance = lines.get(i + 2).trim().split("\\s+");
                if (balance.length < 2) {
                    throw new IllegalArgumentException("Expected quantity and price.");
                }
                Product product = new Product();
                product.setId(Integer.parseInt(lines.get(i).trim()));
                product.setName(lines.get(i + 1));
                product.setQuantity(Integer.parseInt(balance[0]));
                product.setPrice(Double.parseDouble(balance[1]));
                product.setBarcode("B" + product.getId());
                product.setLocation("MainStore");
                product.setReorderLevel(5);
                product.setSupplierName("Unknown");
                product.setSupplierContact("N/A");
                if (product.getId() > 0 && !product.getName().isBlank()
                        && product.getQuantity() >= 0 && product.getPrice() >= 0
                        && Double.isFinite(product.getPrice()) && findLoaded(product.getId()).isEmpty()) {
                    products.add(product);
                } else {
                    LOGGER.warning("Skipping invalid legacy text record at " + source + ":" + (i + 1));
                }
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Skipping invalid legacy text record at " + source + ":" + (i + 1), e);
            }
        }
    }

    private static Product parseProduct(String line) {
        String[] fields = line.split("\\|", -1);
        Product product = new Product();
        if (fields.length == 4) {
            product.setId(Integer.parseInt(fields[0].trim()));
            product.setName(fields[1]);
            product.setQuantity(Integer.parseInt(fields[2].trim()));
            product.setPrice(Double.parseDouble(fields[3].trim()));
            product.setBarcode("B" + product.getId());
            product.setLocation("MainStore");
            product.setReorderLevel(5);
            product.setSupplierName("Unknown");
            product.setSupplierContact("N/A");
        } else if (fields.length == 7 || fields.length == 9 || fields.length == 10
                || fields.length == 11 || fields.length == 12 || fields.length == 13
                || fields.length == 14 || fields.length == 15) {
            product.setId(Integer.parseInt(fields[0].trim()));
            product.setName(fields[1]);
            product.setBarcode(fields[2]);
            product.setLocation(fields[3]);
            product.setQuantity(Integer.parseInt(fields[4].trim()));
            boolean hasUnit = fields.length >= 10;
            int priceIndex = hasUnit ? 6 : 5;
            int reorderIndex = hasUnit ? 7 : 6;
            product.setUnitOfMeasure(hasUnit ? fields[5] : "units");
            product.setPrice(Double.parseDouble(fields[priceIndex].trim()));
            product.setReorderLevel(Integer.parseInt(fields[reorderIndex].trim()));
            product.setSupplierName(fields.length >= 9 ? fields[hasUnit ? 8 : 7] : "Unknown");
            product.setSupplierContact(fields.length >= 9 ? fields[hasUnit ? 9 : 8] : "N/A");
            if (fields.length >= 11) {
                product.setCategory(fields[10]);
            }
            if (fields.length >= 12) {
                product.setCostPrice(Double.parseDouble(fields[11].trim()));
            }
            if (fields.length >= 13) product.setCostPriceKnown(Boolean.parseBoolean(fields[12]));
            if (fields.length >= 14 && !fields[13].isBlank()) {
                product.setExpiryDate(java.time.LocalDate.parse(fields[13].trim()));
            }
            if (fields.length == 15) product.setExpiryAlertDays(Integer.parseInt(fields[14].trim()));
        } else {
            throw new IllegalArgumentException("Expected 4, 7, 9, or 10 fields separated by |.");
        }
        if (product.getId() < 1 || product.getName().isBlank() || product.getQuantity() < 0
                || product.getReorderLevel() < 0 || !Double.isFinite(product.getPrice())
                || product.getPrice() < 0 || !Double.isFinite(product.getCostPrice())
                || product.getCostPrice() < 0 || product.getExpiryAlertDays() < 0) {
            throw new IllegalArgumentException("Product values are outside the allowed range.");
        }
        return product;
    }

    @Override
    public synchronized List<Product> findAll() {
        return products.stream().map(Product::copy).toList();
    }

    @Override
    public synchronized Optional<Product> findById(int id) {
        return findLoaded(id).map(Product::copy);
    }

    private Optional<Product> findLoaded(int id) {
        return products.stream().filter(product -> product.getId() == id).findFirst();
    }

    @Override
    public synchronized void save(Product product) {
        List<Product> before = products.stream().map(Product::copy).toList();
        Optional<Product> existing = findLoaded(product.getId());
        if (existing.isPresent()) {
            products.set(products.indexOf(existing.get()), product.copy());
        } else {
            products.add(product.copy());
        }
        try {
            saveAll();
        } catch (RuntimeException e) {
            products.clear();
            products.addAll(before);
            throw e;
        }
    }

    @Override
    public synchronized void deleteById(int id) {
        List<Product> before = products.stream().map(Product::copy).toList();
        products.removeIf(product -> product.getId() == id);
        try {
            saveAll();
        } catch (RuntimeException e) {
            products.clear();
            products.addAll(before);
            throw e;
        }
    }

    private void saveAll() {
        StringBuilder text = new StringBuilder(PRODUCT_HEADER).append(System.lineSeparator());
        products.stream().sorted(Comparator.comparingInt(Product::getId)).forEach(product -> {
            requirePipeSafe(product);
            text.append(product.getId()).append('|').append(product.getName()).append('|')
                    .append(product.getBarcode()).append('|').append(product.getLocation()).append('|')
                    .append(product.getQuantity()).append('|').append(product.getUnitOfMeasure()).append('|')
                    .append(String.format(java.util.Locale.US, "%.2f", product.getPrice())).append('|')
                    .append(product.getReorderLevel()).append('|').append(product.getSupplierName()).append('|')
                    .append(product.getSupplierContact()).append('|').append(product.getCategory()).append('|')
                    .append(String.format(java.util.Locale.US, "%.2f", product.getCostPrice())).append('|')
                    .append(product.isCostPriceKnown()).append('|')
                    .append(product.getExpiryDate() == null ? "" : product.getExpiryDate()).append('|')
                    .append(product.getExpiryAlertDays()).append(System.lineSeparator());
        });
        writeAtomically(productFile, text.toString());
    }

    private void loadSales() {
        if (!Files.isRegularFile(salesFile)) return;
        try {
            java.util.Map<String, List<String[]>> grouped = new java.util.LinkedHashMap<>();
            for (String line : Files.readAllLines(salesFile, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("receiptNumber,")) continue;
                String[] row = parseCsv(line);
                if (row.length == 19) grouped.computeIfAbsent(row[0], ignored -> new ArrayList<>()).add(row);
            }
            for (List<String[]> rows : grouped.values()) {
                String[] header = rows.get(0);
                List<SaleReceiptItem> items = rows.stream().map(row -> new SaleReceiptItem(
                        Integer.parseInt(row[8]), row[9], row[10], Integer.parseInt(row[11]),
                        row[12], Double.parseDouble(row[13]), Double.parseDouble(row[14]),
                        Boolean.parseBoolean(row[15]), Double.parseDouble(row[16]),
                        Double.parseDouble(row[17]), row[18])).toList();
                sales.add(new SaleReceipt(header[0], LocalDateTime.parse(header[1]),
                        PaymentMethod.valueOf(header[2]), header[3], items,
                        Double.parseDouble(header[4]), Double.parseDouble(header[5]),
                        Double.parseDouble(header[6]), Double.parseDouble(header[7])));
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Could not read sale receipts from " + salesFile + ".", e);
        }
    }

    @Override
    public synchronized SaleReceipt checkout(List<SaleLine> lines, PaymentMethod paymentMethod,
            double amountTendered, LocalDateTime timestamp) {
        if (lines == null || lines.isEmpty() || paymentMethod == null || timestamp == null
                || !Double.isFinite(amountTendered) || amountTendered < 0) {
            throw new IllegalArgumentException("A valid cart, payment method, and payment amount are required.");
        }
        java.util.Map<Integer, Integer> quantities = new java.util.LinkedHashMap<>();
        for (SaleLine line : lines) {
            if (line == null || line.productId() < 1 || line.quantity() < 1) {
                throw new IllegalArgumentException("Cart quantities must be positive whole numbers.");
            }
            int previous = quantities.getOrDefault(line.productId(), 0);
            if (previous > Integer.MAX_VALUE - line.quantity()) {
                throw new IllegalArgumentException("The requested quantity is too large.");
            }
            quantities.put(line.productId(), previous + line.quantity());
        }
        List<Product> before = products.stream().map(Product::copy).toList();
        List<SaleReceiptItem> items = new ArrayList<>();
        double subtotal = 0;
        String location = null;
        boolean multipleLocations = false;
        for (var entry : quantities.entrySet()) {
            Product product = findLoaded(entry.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("A cart product no longer exists."));
            if (entry.getValue() > product.getQuantity()) {
                throw new IllegalArgumentException("Not enough stock for " + product.getName() + ".");
            }
            double lineTotal = Math.round(product.getPrice() * entry.getValue() * 100.0) / 100.0;
            double lineCost = Math.round(product.getCostPrice() * entry.getValue() * 100.0) / 100.0;
            subtotal += lineTotal;
            location = location == null ? product.getLocation()
                    : location.equals(product.getLocation()) ? location : "Multiple locations";
            multipleLocations |= "Multiple locations".equals(location);
            items.add(new SaleReceiptItem(product.getId(), product.getName(), product.getBarcode(),
                    entry.getValue(), product.getUnitOfMeasure(), product.getPrice(),
                    product.getCostPrice(), product.isCostPriceKnown(), lineTotal, lineCost,
                    product.getLocation()));
        }
        if (multipleLocations) {
            throw new IllegalArgumentException("A single sale must contain products from one branch.");
        }
        double total = Math.round(subtotal * 100.0) / 100.0;
        double paid = paymentMethod == PaymentMethod.CASH ? amountTendered : total;
        if (!Double.isFinite(total) || paid < total) {
            throw new IllegalArgumentException("Amount paid must cover the sale total.");
        }
        double change = Math.round((paid - total) * 100.0) / 100.0;
        String receiptNumber = "SS-" + java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
                .format(timestamp) + "-" + java.util.UUID.randomUUID().toString().substring(0, 8)
                .toUpperCase(java.util.Locale.ROOT);
        SaleReceipt receipt = new SaleReceipt(receiptNumber, timestamp, paymentMethod,
                location == null ? "" : location, items, subtotal, total, paid, change);
        try {
            for (var entry : quantities.entrySet()) {
                Product product = findLoaded(entry.getKey()).orElseThrow();
                product.setQuantity(product.getQuantity() - entry.getValue());
            }
            sales.add(receipt);
            saveAll();
            saveSales();
            List<StockTransaction> transactions = new ArrayList<>(findTransactions());
            for (SaleReceiptItem item : items) {
                int balance = findLoaded(item.productId()).orElseThrow().getQuantity();
                transactions.add(new StockTransaction(timestamp, item.productId(), item.name(),
                        "SALE", item.quantity(), item.unitOfMeasure(), balance,
                        item.location(), item.lineTotal()));
            }
            saveTransactions(transactions);
            return receipt;
        } catch (RuntimeException e) {
            products.clear();
            products.addAll(before);
            sales.remove(receipt);
            saveAll();
            throw e;
        }
    }

    private void saveSales() {
        StringBuilder text = new StringBuilder(SALE_HEADER).append(System.lineSeparator());
        for (SaleReceipt receipt : sales) {
            for (SaleReceiptItem item : receipt.items()) {
                text.append(String.join(",",
                        csv(receipt.receiptNumber()), csv(receipt.timestamp().toString()),
                        csv(receipt.paymentMethod().name()), csv(receipt.location()),
                        Double.toString(receipt.subtotal()), Double.toString(receipt.total()),
                        Double.toString(receipt.amountTendered()), Double.toString(receipt.changeDue()),
                        Integer.toString(item.productId()), csv(item.name()), csv(item.barcode()),
                        Integer.toString(item.quantity()), csv(item.unitOfMeasure()),
                        Double.toString(item.unitPrice()), Double.toString(item.unitCost()),
                        Boolean.toString(item.costKnown()),
                        Double.toString(item.lineTotal()), Double.toString(item.lineCost()),
                        csv(item.location()))).append(System.lineSeparator());
            }
        }
        writeAtomically(salesFile, text.toString());
    }

    private void saveTransactions(List<StockTransaction> transactions) {
        StringBuilder text = new StringBuilder(TRANSACTION_HEADER).append(System.lineSeparator());
        for (StockTransaction tx : transactions) {
            text.append(String.join(",",
                    csv(formatTime(tx.timestamp())), Integer.toString(tx.productId()), csv(tx.productName()),
                    csv(tx.action()), Integer.toString(tx.quantity()), csv(tx.unitOfMeasure()),
                    Integer.toString(tx.balanceAfter()), csv(tx.location()),
                    String.format(java.util.Locale.US, "%.2f", tx.amountCollected())))
                    .append(System.lineSeparator());
        }
        writeAtomically(transactionFile, text.toString());
    }

    @Override
    public synchronized List<SaleReceipt> findSales() {
        return List.copyOf(sales);
    }

    private static void requirePipeSafe(Product product) {
        for (String value : List.of(product.getName(), product.getBarcode(), product.getLocation(),
                product.getUnitOfMeasure(), product.getSupplierName(), product.getSupplierContact())) {
            if (value.contains("|") || value.contains("\n") || value.contains("\r")) {
                throw new ValidationException("Product fields cannot contain a pipe or a line break.");
            }
        }
    }

    @Override
    public synchronized void appendTransaction(StockTransaction tx) {
        migrateTransactionHistory();
        appendLine(transactionFile, TRANSACTION_HEADER, String.join(",",
                csv(formatTime(tx.timestamp())), Integer.toString(tx.productId()), csv(tx.productName()),
                csv(tx.action()), Integer.toString(tx.quantity()), csv(tx.unitOfMeasure()),
                Integer.toString(tx.balanceAfter()), csv(tx.location()),
                String.format(java.util.Locale.US, "%.2f", tx.amountCollected())));
    }

    private void migrateTransactionHistory() {
        if (hasCurrentHeader(transactionFile, 9)) {
            return;
        }
        List<StockTransaction> records = findTransactions();
        StringBuilder contents = new StringBuilder(TRANSACTION_HEADER).append(System.lineSeparator());
        for (StockTransaction tx : records) {
            contents.append(String.join(",",
                    csv(formatTime(tx.timestamp())), Integer.toString(tx.productId()), csv(tx.productName()),
                    csv(tx.action()), Integer.toString(tx.quantity()), csv(tx.unitOfMeasure()),
                    Integer.toString(tx.balanceAfter()), csv(tx.location()),
                    String.format(java.util.Locale.US, "%.2f", tx.amountCollected()))).append(System.lineSeparator());
        }
        writeAtomically(transactionFile, contents.toString());
    }

    @Override
    public List<StockTransaction> findTransactions() {
        List<StockTransaction> records = new ArrayList<>();
        for (String[] row : readCsvRows(transactionFile, 7, 8, 9)) {
            try {
                boolean hasUnit = row.length >= 8;
                records.add(new StockTransaction(parseTime(row[0]), Integer.parseInt(row[1]),
                        row[2], row[3], Integer.parseInt(row[4]), hasUnit ? row[5] : "units",
                        Integer.parseInt(row[hasUnit ? 6 : 5]), row[hasUnit ? 7 : 6],
                        row.length == 9 ? Double.parseDouble(row[8]) : 0));
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Skipping invalid transaction record.", e);
            }
        }
        records.sort(Comparator.comparing(StockTransaction::timestamp).reversed());
        return records;
    }

    @Override
    public synchronized void deleteTransaction(StockTransaction transaction) {
        List<StockTransaction> records = new ArrayList<>(findTransactions());
        if (!records.remove(transaction)) {
            throw new IllegalArgumentException("The selected transaction no longer exists.");
        }
        StringBuilder contents = new StringBuilder(TRANSACTION_HEADER).append(System.lineSeparator());
        for (StockTransaction tx : records) {
            contents.append(String.join(",",
                    csv(formatTime(tx.timestamp())), Integer.toString(tx.productId()), csv(tx.productName()),
                    csv(tx.action()), Integer.toString(tx.quantity()), csv(tx.unitOfMeasure()),
                    Integer.toString(tx.balanceAfter()), csv(tx.location()),
                    String.format(java.util.Locale.US, "%.2f", tx.amountCollected()))).append(System.lineSeparator());
        }
        writeAtomically(transactionFile, contents.toString());
    }

    @Override
    public synchronized void appendPurchase(PurchaseRecord purchase) {
        migratePurchaseHistory();
        appendLine(purchaseFile, PURCHASE_HEADER, String.join(",",
                csv(formatTime(purchase.timestamp())), Integer.toString(purchase.productId()),
                csv(purchase.productName()), csv(purchase.supplierName()), csv(purchase.supplierContact()),
                Integer.toString(purchase.quantity()), csv(purchase.unitOfMeasure()),
                String.format(java.util.Locale.US, "%.2f", purchase.unitCost()),
                String.format(java.util.Locale.US, "%.2f", purchase.totalCost()), csv(purchase.location())));
    }

    private void migratePurchaseHistory() {
        if (hasCurrentHeader(purchaseFile, 10)) {
            return;
        }
        List<PurchaseRecord> records = findPurchases();
        StringBuilder contents = new StringBuilder(PURCHASE_HEADER).append(System.lineSeparator());
        for (PurchaseRecord purchase : records) {
            contents.append(String.join(",",
                    csv(formatTime(purchase.timestamp())), Integer.toString(purchase.productId()),
                    csv(purchase.productName()), csv(purchase.supplierName()), csv(purchase.supplierContact()),
                    Integer.toString(purchase.quantity()), csv(purchase.unitOfMeasure()),
                    String.format(java.util.Locale.US, "%.2f", purchase.unitCost()),
                    String.format(java.util.Locale.US, "%.2f", purchase.totalCost()),
                    csv(purchase.location()))).append(System.lineSeparator());
        }
        writeAtomically(purchaseFile, contents.toString());
    }

    private static boolean hasCurrentHeader(Path file, int expectedColumns) {
        if (!Files.isRegularFile(file)) {
            return true;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    return line.toLowerCase(java.util.Locale.ROOT).startsWith("timestamp,")
                            && parseCsv(line).length == expectedColumns;
                }
            }
            return false;
        } catch (IOException e) {
            throw new IllegalStateException("Could not inspect history file " + file + ".", e);
        }
    }

    @Override
    public List<PurchaseRecord> findPurchases() {
        List<PurchaseRecord> records = new ArrayList<>();
        for (String[] row : readCsvRows(purchaseFile, 9, 10)) {
            try {
                boolean hasUnit = row.length == 10;
                records.add(new PurchaseRecord(parseTime(row[0]), Integer.parseInt(row[1]), row[2],
                        row[3], row[4], Integer.parseInt(row[5]), hasUnit ? row[6] : "units",
                        Double.parseDouble(row[hasUnit ? 7 : 6]),
                        Double.parseDouble(row[hasUnit ? 8 : 7]), row[hasUnit ? 9 : 8]));
            } catch (RuntimeException e) {
                LOGGER.log(Level.WARNING, "Skipping invalid purchase record.", e);
            }
        }
        records.sort(Comparator.comparing(PurchaseRecord::timestamp).reversed());
        return records;
    }

    @Override
    public synchronized void deletePurchase(PurchaseRecord purchase) {
        List<PurchaseRecord> records = new ArrayList<>(findPurchases());
        if (!records.remove(purchase)) {
            throw new IllegalArgumentException("The selected purchase record no longer exists.");
        }
        StringBuilder contents = new StringBuilder(PURCHASE_HEADER).append(System.lineSeparator());
        for (PurchaseRecord record : records) {
            contents.append(String.join(",",
                    csv(formatTime(record.timestamp())), Integer.toString(record.productId()),
                    csv(record.productName()), csv(record.supplierName()), csv(record.supplierContact()),
                    Integer.toString(record.quantity()), csv(record.unitOfMeasure()),
                    String.format(java.util.Locale.US, "%.2f", record.unitCost()),
                    String.format(java.util.Locale.US, "%.2f", record.totalCost()),
                    csv(record.location()))).append(System.lineSeparator());
        }
        writeAtomically(purchaseFile, contents.toString());
    }

    private static List<String[]> readCsvRows(Path file, int... acceptedColumnCounts) {
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            List<String[]> rows = new ArrayList<>();
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.isBlank() || line.toLowerCase(java.util.Locale.ROOT).startsWith("timestamp,")) {
                    continue;
                }
                String[] row = parseCsv(line);
                if (java.util.Arrays.stream(acceptedColumnCounts).noneMatch(count -> count == row.length)) {
                    LOGGER.warning("Skipping invalid history row " + (i + 1) + " in " + file + ".");
                    continue;
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read history file " + file + ".", e);
        }
    }

    private static String[] parseCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            if (current == '"' && quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                field.append('"');
                i++;
            } else if (current == '"') {
                quoted = !quoted;
            } else if (current == ',' && !quoted) {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(current);
            }
        }
        fields.add(field.toString());
        return fields.toArray(String[]::new);
    }

    private static void appendLine(Path file, String header, String row) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            boolean needsHeader = !Files.exists(file) || Files.size(file) == 0;
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
                if (needsHeader) {
                    writer.write(header);
                    writer.newLine();
                }
                writer.write(row);
                writer.newLine();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not append history to " + file + ".", e);
        }
    }

    private static void writeAtomically(Path file, String contents) {
        Path absolute = file.toAbsolutePath();
        Path temporary = null;
        try {
            Files.createDirectories(absolute.getParent());
            temporary = Files.createTempFile(absolute.getParent(), "smartstock-", ".tmp");
            Files.writeString(temporary, contents, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not save inventory file " + file + ".", e);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // Best effort cleanup after the inventory write.
                }
            }
        }
    }

    private static String csv(String value) {
        return "\"" + (value == null ? "" : value.replace("\"", "\"\"")) + "\"";
    }

    private static String formatTime(LocalDateTime timestamp) {
        return CURRENT_TIME.format(timestamp);
    }

    private static LocalDateTime parseTime(String value) {
        try {
            return LocalDateTime.parse(value, CURRENT_TIME);
        } catch (DateTimeParseException first) {
            try {
                return LocalDateTime.parse(value, PREVIOUS_TIME);
            } catch (DateTimeParseException second) {
                throw new IllegalStateException("Invalid history timestamp: " + value, second);
            }
        }
    }
}
