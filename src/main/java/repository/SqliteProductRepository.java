package repository;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import model.AppUser;
import model.AppPermission;
import model.CatalogEntry;
import model.PermissionDefinition;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.SaleReceipt;
import model.SaleReceiptItem;
import model.StockTransaction;
import model.UserRole;

/** SQLite storage for inventory, history, catalogs, and local user accounts. */
public class SqliteProductRepository implements ProductRepository, CatalogRepository,
        UserRepository, RolePermissionRepository {
    private static final Logger LOGGER = Logger.getLogger(SqliteProductRepository.class.getName());
    private final Path databaseFile;
    private final String jdbcUrl;

    public SqliteProductRepository(Path dataDirectory) {
        try {
            java.nio.file.Files.createDirectories(dataDirectory);
            databaseFile = dataDirectory.resolve("smartstock.db").toAbsolutePath();
            jdbcUrl = "jdbc:sqlite:" + databaseFile;
            initialize();
            importLegacyFiles(dataDirectory);
        } catch (Exception e) {
            throw new IllegalStateException("Could not initialize the SmartStock database.", e);
        }
    }

    public Path databaseFile() {
        return databaseFile;
    }

    public void ensureCurrentSchema() {
        try {
            initialize();
        } catch (SQLException e) {
            throw new IllegalStateException("Could not upgrade the SmartStock database schema.", e);
        }
    }

    private Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        return connection;
    }

    private void initialize() throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS products (
                        id INTEGER PRIMARY KEY,
                        name TEXT NOT NULL,
                        barcode TEXT NOT NULL UNIQUE,
                        location TEXT NOT NULL,
                        quantity INTEGER NOT NULL CHECK(quantity >= 0),
                        unit_of_measure TEXT NOT NULL DEFAULT 'units',
                        price REAL NOT NULL CHECK(price >= 0),
                        cost_price REAL NOT NULL DEFAULT 0,
                        cost_price_known INTEGER NOT NULL DEFAULT 0,
                        reorder_level INTEGER NOT NULL CHECK(reorder_level >= 0),
                        supplier_name TEXT NOT NULL,
                        supplier_contact TEXT NOT NULL,
                        category TEXT NOT NULL DEFAULT 'Uncategorized',
                        expiry_date TEXT,
                        expiry_alert_days INTEGER NOT NULL DEFAULT 30
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS stock_transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp TEXT NOT NULL,
                        product_id INTEGER NOT NULL, product_name TEXT NOT NULL, action TEXT NOT NULL,
                        quantity INTEGER NOT NULL, unit_of_measure TEXT NOT NULL,
                        balance_after INTEGER NOT NULL, location TEXT NOT NULL,
                        amount_collected REAL NOT NULL DEFAULT 0
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS purchase_history (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp TEXT NOT NULL,
                        product_id INTEGER NOT NULL, product_name TEXT NOT NULL,
                        supplier_name TEXT NOT NULL, supplier_contact TEXT NOT NULL,
                        quantity INTEGER NOT NULL, unit_of_measure TEXT NOT NULL,
                        unit_cost REAL NOT NULL, total_cost REAL NOT NULL, location TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sale_receipts (
                        receipt_number TEXT PRIMARY KEY, timestamp TEXT NOT NULL,
                        payment_method TEXT NOT NULL, location TEXT NOT NULL,
                        subtotal REAL NOT NULL, total REAL NOT NULL,
                        amount_tendered REAL NOT NULL, change_due REAL NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sale_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, receipt_number TEXT NOT NULL,
                        product_id INTEGER NOT NULL, product_name TEXT NOT NULL,
                        barcode TEXT NOT NULL, quantity INTEGER NOT NULL,
                        unit_of_measure TEXT NOT NULL, unit_price REAL NOT NULL,
                        unit_cost REAL NOT NULL, cost_known INTEGER NOT NULL DEFAULT 0,
                        line_total REAL NOT NULL, line_cost REAL NOT NULL,
                        location TEXT NOT NULL,
                        FOREIGN KEY(receipt_number) REFERENCES sale_receipts(receipt_number)
                            ON DELETE CASCADE
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS suppliers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE,
                        contact TEXT NOT NULL DEFAULT '', details TEXT NOT NULL DEFAULT ''
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE,
                        contact TEXT NOT NULL DEFAULT '', details TEXT NOT NULL DEFAULT ''
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        username TEXT PRIMARY KEY COLLATE NOCASE, role TEXT NOT NULL,
                        salt TEXT NOT NULL, password_hash TEXT NOT NULL,
                        branch TEXT NOT NULL DEFAULT ''
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS app_metadata (
                        name TEXT PRIMARY KEY, value TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS permission_definitions (
                        permission_key TEXT PRIMARY KEY, name TEXT NOT NULL,
                        description TEXT NOT NULL DEFAULT '', built_in INTEGER NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS role_definitions (
                        role_key TEXT PRIMARY KEY, display_name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                        built_in INTEGER NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS role_permissions (
                        role TEXT NOT NULL, permission_key TEXT NOT NULL,
                        PRIMARY KEY(role, permission_key),
                        FOREIGN KEY(permission_key) REFERENCES permission_definitions(permission_key)
                            ON DELETE CASCADE
                    )
                    """);
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS role_permission_defaults (
                        role TEXT PRIMARY KEY, initialized_at TEXT NOT NULL
                    )
                    """);
            statement.execute("PRAGMA journal_mode = DELETE");
        }
        ensureProductColumn("category", "TEXT NOT NULL DEFAULT 'Uncategorized'");
        ensureProductColumn("cost_price", "REAL NOT NULL DEFAULT 0");
        ensureProductColumn("cost_price_known", "INTEGER NOT NULL DEFAULT 0");
        ensureProductColumn("expiry_date", "TEXT");
        ensureProductColumn("expiry_alert_days", "INTEGER NOT NULL DEFAULT 30");
        ensureColumn("stock_transactions", "amount_collected", "REAL NOT NULL DEFAULT 0");
        ensureColumn("users", "branch", "TEXT NOT NULL DEFAULT ''");
        String defaultBranch = withConnection(connection -> {
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT location FROM products WHERE trim(location) <> '' "
                    + "ORDER BY location COLLATE NOCASE LIMIT 1");
                    ResultSet row = query.executeQuery()) {
                return row.next() ? row.getString(1) : "MainStore";
            }
        });
        withConnection(connection -> {
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE users SET branch=? WHERE role <> 'ADMIN' AND trim(branch) = ''")) {
                update.setString(1, defaultBranch);
                update.executeUpdate();
            }
            return null;
        });
        seedPermissions();
    }

    private void seedPermissions() throws SQLException {
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try {
                for (UserRole role : UserRole.values()) {
                    try (PreparedStatement insert = connection.prepareStatement("""
                            INSERT OR IGNORE INTO role_definitions(role_key,display_name,built_in)
                            VALUES(?,?,1)
                            """)) {
                        insert.setString(1, role.name());
                        insert.setString(2, role.displayName());
                        insert.executeUpdate();
                    }
                }
                for (AppPermission permission : AppPermission.values()) {
                    try (PreparedStatement insert = connection.prepareStatement("""
                            INSERT OR IGNORE INTO permission_definitions(permission_key,name,description,built_in)
                            VALUES(?,?,?,1)
                            """)) {
                        insert.setString(1, permission.key());
                        insert.setString(2, permission.displayName());
                        insert.setString(3, permission.description());
                        insert.executeUpdate();
                    }
                }
                for (UserRole role : UserRole.values()) {
                    boolean initialized;
                    try (PreparedStatement query = connection.prepareStatement(
                            "SELECT 1 FROM role_permission_defaults WHERE role=?")) {
                        query.setString(1, role.name());
                        try (ResultSet row = query.executeQuery()) {
                            initialized = row.next();
                        }
                    }
                    if (!initialized) {
                        try (PreparedStatement grant = connection.prepareStatement(
                                "INSERT OR IGNORE INTO role_permissions(role,permission_key) VALUES(?,?)")) {
                            for (String key : role.defaultPermissions()) {
                                grant.setString(1, role.name());
                                grant.setString(2, key);
                                grant.addBatch();
                            }
                            grant.executeBatch();
                        }
                        try (PreparedStatement marker = connection.prepareStatement(
                                "INSERT INTO role_permission_defaults(role,initialized_at) VALUES(?,?)")) {
                            marker.setString(1, role.name());
                            marker.setString(2, java.time.LocalDateTime.now().toString());
                            marker.executeUpdate();
                        }
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private void ensureProductColumn(String name, String definition) throws SQLException {
        ensureColumn("products", name, definition);
    }

    private void ensureColumn(String table, String name, String definition) throws SQLException {
        try (Connection connection = connect();
                ResultSet columns = connection.getMetaData().getColumns(null, null, table, null)) {
            while (columns.next()) {
                if (name.equalsIgnoreCase(columns.getString("COLUMN_NAME"))) {
                    return;
                }
            }
        }
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + name + " " + definition);
        }
    }

    private void importLegacyFiles(Path directory) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement check = connection.prepareStatement(
                        "SELECT value FROM app_metadata WHERE name = 'legacy_csv_imported'");
                ResultSet result = check.executeQuery()) {
            if (result.next()) {
                return;
            }
        }
        // The CSV repository remains available for one-time, backward-compatible loading.
        CsvInventoryRepository legacy = new CsvInventoryRepository(directory);
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try {
                for (Product product : legacy.findAll()) {
                    insertProduct(connection, product);
                }
                for (StockTransaction tx : legacy.findTransactions()) {
                    insertTransaction(connection, tx);
                }
                for (PurchaseRecord purchase : legacy.findPurchases()) {
                    insertPurchase(connection, purchase);
                }
                try (PreparedStatement mark = connection.prepareStatement(
                        "INSERT INTO app_metadata(name, value) VALUES('legacy_csv_imported', ?)")) {
                    mark.setString(1, LocalDateTime.now().toString());
                    mark.executeUpdate();
                }
                connection.commit();
                LOGGER.info("Imported existing inventory and history CSV files into SQLite.");
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    @Override
    public List<Product> findAll() {
        return withConnection(connection -> {
            List<Product> products = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT * FROM products ORDER BY id"); ResultSet rows = query.executeQuery()) {
                while (rows.next()) products.add(readProduct(rows));
            }
            return products;
        });
    }

    @Override
    public Optional<Product> findById(int id) {
        return withConnection(connection -> {
            try (PreparedStatement query = connection.prepareStatement("SELECT * FROM products WHERE id = ?")) {
                query.setInt(1, id);
                try (ResultSet row = query.executeQuery()) {
                    return row.next() ? Optional.of(readProduct(row)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public void save(Product product) {
        withConnection(connection -> {
            insertProduct(connection, product);
            return null;
        });
    }

    private static void insertProduct(Connection connection, Product p) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO products(id,name,barcode,location,quantity,unit_of_measure,price,
                    reorder_level,supplier_name,supplier_contact,category,cost_price,cost_price_known,
                    expiry_date,expiry_alert_days)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(id) DO UPDATE SET name=excluded.name, barcode=excluded.barcode,
                    location=excluded.location, quantity=excluded.quantity,
                    unit_of_measure=excluded.unit_of_measure, price=excluded.price,
                    reorder_level=excluded.reorder_level, supplier_name=excluded.supplier_name,
                    supplier_contact=excluded.supplier_contact, category=excluded.category,
                    cost_price=excluded.cost_price, cost_price_known=excluded.cost_price_known,
                    expiry_date=excluded.expiry_date, expiry_alert_days=excluded.expiry_alert_days
                """)) {
            statement.setInt(1, p.getId());
            statement.setString(2, p.getName());
            statement.setString(3, p.getBarcode());
            statement.setString(4, p.getLocation());
            statement.setInt(5, p.getQuantity());
            statement.setString(6, p.getUnitOfMeasure());
            statement.setDouble(7, p.getPrice());
            statement.setInt(8, p.getReorderLevel());
            statement.setString(9, p.getSupplierName());
            statement.setString(10, p.getSupplierContact());
            statement.setString(11, p.getCategory());
            statement.setDouble(12, p.getCostPrice());
            statement.setInt(13, p.isCostPriceKnown() ? 1 : 0);
            if (p.getExpiryDate() == null) statement.setNull(14, java.sql.Types.VARCHAR);
            else statement.setString(14, p.getExpiryDate().toString());
            statement.setInt(15, p.getExpiryAlertDays());
            statement.executeUpdate();
        }
        try (PreparedStatement supplier = connection.prepareStatement(
                    "INSERT OR IGNORE INTO suppliers(name,contact) VALUES(?,?)");
                PreparedStatement category = connection.prepareStatement(
                    "INSERT OR IGNORE INTO categories(name) VALUES(?)")) {
            supplier.setString(1, p.getSupplierName());
            supplier.setString(2, p.getSupplierContact());
            supplier.executeUpdate();
            category.setString(1, p.getCategory());
            category.executeUpdate();
        }
    }

    private static Product readProduct(ResultSet row) throws SQLException {
        Product p = new Product();
        p.setId(row.getInt("id"));
        p.setName(row.getString("name"));
        p.setBarcode(row.getString("barcode"));
        p.setLocation(row.getString("location"));
        p.setQuantity(row.getInt("quantity"));
        p.setUnitOfMeasure(row.getString("unit_of_measure"));
        p.setPrice(row.getDouble("price"));
        p.setReorderLevel(row.getInt("reorder_level"));
        p.setSupplierName(row.getString("supplier_name"));
        p.setSupplierContact(row.getString("supplier_contact"));
        p.setCategory(row.getString("category"));
        p.setCostPrice(row.getDouble("cost_price"));
        p.setCostPriceKnown(row.getInt("cost_price_known") != 0);
        String expiryDate = row.getString("expiry_date");
        p.setExpiryDate(expiryDate == null || expiryDate.isBlank()
                ? null : java.time.LocalDate.parse(expiryDate));
        p.setExpiryAlertDays(row.getInt("expiry_alert_days"));
        return p;
    }

    @Override
    public void deleteById(int id) {
        executeUpdate("DELETE FROM products WHERE id = ?", id);
    }

    @Override
    public void appendTransaction(StockTransaction tx) {
        withConnection(connection -> {
            insertTransaction(connection, tx);
            return null;
        });
    }

    private static void insertTransaction(Connection connection, StockTransaction tx) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO stock_transactions(timestamp,product_id,product_name,action,quantity,
                    unit_of_measure,balance_after,location,amount_collected) VALUES(?,?,?,?,?,?,?,?,?)
                """)) {
            statement.setString(1, tx.timestamp().toString());
            statement.setInt(2, tx.productId());
            statement.setString(3, tx.productName());
            statement.setString(4, tx.action());
            statement.setInt(5, tx.quantity());
            statement.setString(6, tx.unitOfMeasure());
            statement.setInt(7, tx.balanceAfter());
            statement.setString(8, tx.location());
            statement.setDouble(9, tx.amountCollected());
            statement.executeUpdate();
        }
    }

    @Override
    public List<StockTransaction> findTransactions() {
        return withConnection(connection -> {
            List<StockTransaction> records = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT * FROM stock_transactions ORDER BY timestamp DESC, id DESC");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) records.add(new StockTransaction(rows.getLong("id"),
                        LocalDateTime.parse(rows.getString("timestamp")), rows.getInt("product_id"),
                        rows.getString("product_name"), rows.getString("action"), rows.getInt("quantity"),
                        rows.getString("unit_of_measure"), rows.getInt("balance_after"), rows.getString("location"),
                        rows.getDouble("amount_collected")));
            }
            return records;
        });
    }

    @Override
    public void deleteTransaction(StockTransaction transaction) {
        deleteHistoryRecord("stock_transactions", transaction.recordId());
    }

    @Override
    public void appendPurchase(PurchaseRecord purchase) {
        withConnection(connection -> {
            insertPurchase(connection, purchase);
            return null;
        });
    }

    private static void insertPurchase(Connection connection, PurchaseRecord p) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO purchase_history(timestamp,product_id,product_name,supplier_name,supplier_contact,
                    quantity,unit_of_measure,unit_cost,total_cost,location) VALUES(?,?,?,?,?,?,?,?,?,?)
                """)) {
            statement.setString(1, p.timestamp().toString());
            statement.setInt(2, p.productId());
            statement.setString(3, p.productName());
            statement.setString(4, p.supplierName());
            statement.setString(5, p.supplierContact());
            statement.setInt(6, p.quantity());
            statement.setString(7, p.unitOfMeasure());
            statement.setDouble(8, p.unitCost());
            statement.setDouble(9, p.totalCost());
            statement.setString(10, p.location());
            statement.executeUpdate();
        }
    }

    @Override
    public List<PurchaseRecord> findPurchases() {
        return withConnection(connection -> {
            List<PurchaseRecord> records = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT * FROM purchase_history ORDER BY timestamp DESC, id DESC");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) records.add(new PurchaseRecord(rows.getLong("id"),
                        LocalDateTime.parse(rows.getString("timestamp")), rows.getInt("product_id"),
                        rows.getString("product_name"), rows.getString("supplier_name"),
                        rows.getString("supplier_contact"), rows.getInt("quantity"),
                        rows.getString("unit_of_measure"), rows.getDouble("unit_cost"),
                        rows.getDouble("total_cost"), rows.getString("location")));
            }
            return records;
        });
    }

    @Override
    public void deletePurchase(PurchaseRecord purchase) {
        deleteHistoryRecord("purchase_history", purchase.recordId());
    }

    @Override
    public SaleReceipt checkout(List<SaleLine> lines, PaymentMethod paymentMethod,
            double amountTendered, LocalDateTime timestamp) {
        if (lines == null || lines.isEmpty() || paymentMethod == null || timestamp == null
                || !Double.isFinite(amountTendered) || amountTendered < 0) {
            throw new IllegalArgumentException("A valid cart, payment method, and payment amount are required.");
        }
        return withConnection(connection -> {
            connection.setAutoCommit(false);
            try {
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

                List<SaleReceiptItem> items = new ArrayList<>();
                String location = null;
                boolean multipleLocations = false;
                double subtotal = 0;
                for (var entry : quantities.entrySet()) {
                    Product product;
                    try (PreparedStatement query = connection.prepareStatement(
                            "SELECT * FROM products WHERE id=?")) {
                        query.setInt(1, entry.getKey());
                        try (ResultSet row = query.executeQuery()) {
                            if (!row.next()) throw new IllegalArgumentException("A cart product no longer exists.");
                            product = readProduct(row);
                        }
                    }
                    int quantity = entry.getValue();
                    if (quantity > product.getQuantity()) {
                        throw new IllegalArgumentException("Not enough stock for " + product.getName()
                                + ". Available quantity: " + product.getQuantity() + ".");
                    }
                    double lineTotal = Math.round(product.getPrice() * quantity * 100.0) / 100.0;
                    double lineCost = Math.round(product.getCostPrice() * quantity * 100.0) / 100.0;
                    if (!Double.isFinite(lineTotal) || !Double.isFinite(lineCost)) {
                        throw new IllegalArgumentException("A cart total is too large to process.");
                    }
                    subtotal += lineTotal;
                    location = location == null ? product.getLocation()
                            : location.equals(product.getLocation()) ? location : "Multiple locations";
                    multipleLocations |= "Multiple locations".equals(location);
                    items.add(new SaleReceiptItem(product.getId(), product.getName(), product.getBarcode(),
                            quantity, product.getUnitOfMeasure(), product.getPrice(), product.getCostPrice(),
                            product.isCostPriceKnown(), lineTotal, lineCost, product.getLocation()));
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
                String receiptNumber = "SS-" + java.time.format.DateTimeFormatter
                        .ofPattern("yyyyMMdd-HHmmss").format(timestamp) + "-"
                        + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
                SaleReceipt receipt = new SaleReceipt(receiptNumber, timestamp, paymentMethod,
                        location == null ? "" : location, items, subtotal, total, paid, change);

                try (PreparedStatement header = connection.prepareStatement("""
                        INSERT INTO sale_receipts(receipt_number,timestamp,payment_method,location,
                            subtotal,total,amount_tendered,change_due) VALUES(?,?,?,?,?,?,?,?)
                        """)) {
                    header.setString(1, receiptNumber);
                    header.setString(2, timestamp.toString());
                    header.setString(3, paymentMethod.name());
                    header.setString(4, receipt.location());
                    header.setDouble(5, subtotal);
                    header.setDouble(6, total);
                    header.setDouble(7, paid);
                    header.setDouble(8, change);
                    header.executeUpdate();
                }
                for (SaleReceiptItem item : items) {
                    int quantity = quantities.get(item.productId());
                    int balance = findProductQuantity(connection, item.productId()) - quantity;
                    try (PreparedStatement update = connection.prepareStatement(
                            "UPDATE products SET quantity=? WHERE id=?")) {
                        update.setInt(1, balance);
                        update.setInt(2, item.productId());
                        update.executeUpdate();
                    }
                    try (PreparedStatement insert = connection.prepareStatement("""
                            INSERT INTO sale_items(receipt_number,product_id,product_name,barcode,quantity,
                                unit_of_measure,unit_price,unit_cost,cost_known,line_total,line_cost,location)
                            VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                            """)) {
                        insert.setString(1, receiptNumber);
                        insert.setInt(2, item.productId());
                        insert.setString(3, item.name());
                        insert.setString(4, item.barcode());
                        insert.setInt(5, item.quantity());
                        insert.setString(6, item.unitOfMeasure());
                        insert.setDouble(7, item.unitPrice());
                        insert.setDouble(8, item.unitCost());
                        insert.setInt(9, item.costKnown() ? 1 : 0);
                        insert.setDouble(10, item.lineTotal());
                        insert.setDouble(11, item.lineCost());
                        insert.setString(12, item.location());
                        insert.executeUpdate();
                    }
                    insertTransaction(connection, new StockTransaction(timestamp, item.productId(),
                            item.name(), "SALE", item.quantity(), item.unitOfMeasure(), balance,
                            item.location(), item.lineTotal()));
                }
                connection.commit();
                return receipt;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        });
    }

    private static int findProductQuantity(Connection connection, int productId) throws SQLException {
        try (PreparedStatement query = connection.prepareStatement(
                "SELECT quantity FROM products WHERE id=?")) {
            query.setInt(1, productId);
            try (ResultSet row = query.executeQuery()) {
                if (!row.next()) throw new IllegalArgumentException("A cart product no longer exists.");
                return row.getInt(1);
            }
        }
    }

    @Override
    public List<SaleReceipt> findSales() {
        return withConnection(connection -> {
            List<SaleReceipt> receipts = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT * FROM sale_receipts ORDER BY timestamp DESC");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    String receiptNumber = rows.getString("receipt_number");
                    List<SaleReceiptItem> items = new ArrayList<>();
                    try (PreparedStatement itemQuery = connection.prepareStatement(
                            "SELECT * FROM sale_items WHERE receipt_number=? ORDER BY id")) {
                        itemQuery.setString(1, receiptNumber);
                        try (ResultSet itemRows = itemQuery.executeQuery()) {
                            while (itemRows.next()) items.add(new SaleReceiptItem(
                                    itemRows.getInt("product_id"), itemRows.getString("product_name"),
                                    itemRows.getString("barcode"), itemRows.getInt("quantity"),
                                    itemRows.getString("unit_of_measure"), itemRows.getDouble("unit_price"),
                                    itemRows.getDouble("unit_cost"), itemRows.getInt("cost_known") != 0,
                                    itemRows.getDouble("line_total"), itemRows.getDouble("line_cost"),
                                    itemRows.getString("location")));
                        }
                    }
                    receipts.add(new SaleReceipt(receiptNumber,
                            LocalDateTime.parse(rows.getString("timestamp")),
                            PaymentMethod.valueOf(rows.getString("payment_method")),
                            rows.getString("location"), items, rows.getDouble("subtotal"),
                            rows.getDouble("total"), rows.getDouble("amount_tendered"),
                            rows.getDouble("change_due")));
                }
            }
            return receipts;
        });
    }

    private void deleteHistoryRecord(String table, long id) {
        if (id < 1) throw new IllegalArgumentException("The selected history record cannot be identified.");
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM " + table + " WHERE id=?")) {
                statement.setLong(1, id);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("The selected history record no longer exists.");
                }
            }
            return null;
        });
    }

    @Override
    public List<CatalogEntry> findSuppliers() {
        return findCatalog("suppliers");
    }

    @Override
    public void saveSupplier(CatalogEntry supplier) {
        saveCatalog("suppliers", supplier);
    }

    @Override
    public void deleteSupplier(int id) {
        deleteCatalog("suppliers", id);
    }

    @Override
    public List<CatalogEntry> findCategories() {
        return findCatalog("categories");
    }

    @Override
    public void saveCategory(CatalogEntry category) {
        saveCatalog("categories", category);
    }

    @Override
    public void deleteCategory(int id) {
        deleteCatalog("categories", id);
    }

    private List<CatalogEntry> findCatalog(String table) {
        return withConnection(connection -> {
            List<CatalogEntry> entries = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT id,name,contact,details FROM " + table + " ORDER BY name COLLATE NOCASE");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) entries.add(new CatalogEntry(rows.getInt("id"),
                        rows.getString("name"), rows.getString("contact"), rows.getString("details")));
            }
            return entries;
        });
    }

    private void saveCatalog(String table, CatalogEntry entry) {
        withConnection(connection -> {
            String sql = entry.id() == 0
                    ? "INSERT INTO " + table + "(name,contact,details) VALUES(?,?,?)"
                    : "UPDATE " + table + " SET name=?,contact=?,details=? WHERE id=?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, entry.name());
                statement.setString(2, entry.contact() == null ? "" : entry.contact());
                statement.setString(3, entry.details() == null ? "" : entry.details());
                if (entry.id() != 0) statement.setInt(4, entry.id());
                if (statement.executeUpdate() == 0 && entry.id() != 0) {
                    throw new IllegalArgumentException("Catalog entry no longer exists.");
                }
            }
            return null;
        });
    }

    private void deleteCatalog(String table, int id) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM " + table + " WHERE id=?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public boolean hasUsers() {
        return withConnection(connection -> {
            try (PreparedStatement query = connection.prepareStatement("SELECT 1 FROM users LIMIT 1");
                    ResultSet rows = query.executeQuery()) {
                return rows.next();
            }
        });
    }

    @Override
    public Optional<AppUser> findUser(String username) {
        return withConnection(connection -> {
            try (PreparedStatement query = connection.prepareStatement(
                    """
                    SELECT u.username,u.role,r.display_name,u.salt,u.password_hash,u.branch
                    FROM users u JOIN role_definitions r ON r.role_key=u.role WHERE u.username=?
                    """)) {
                query.setString(1, username);
                try (ResultSet row = query.executeQuery()) {
                    return row.next() ? Optional.of(new AppUser(row.getString("username"),
                            model.UserRole.fromStorage(row.getString("role"), row.getString("display_name")),
                            row.getString("salt"),
                            row.getString("password_hash"), row.getString("branch"))) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<AppUser> findUsers() {
        return withConnection(connection -> {
            List<AppUser> users = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement(
                    """
                    SELECT u.username,u.role,r.display_name,u.salt,u.password_hash,u.branch
                    FROM users u JOIN role_definitions r ON r.role_key=u.role ORDER BY u.username
                    """);
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) users.add(new AppUser(rows.getString("username"),
                        model.UserRole.fromStorage(rows.getString("role"), rows.getString("display_name")),
                        rows.getString("salt"),
                        rows.getString("password_hash"), rows.getString("branch")));
            }
            return users;
        });
    }

    @Override
    public boolean roleExists(UserRole role) {
        return role != null && withConnection(connection -> {
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT 1 FROM role_definitions WHERE role_key=?")) {
                query.setString(1, role.name());
                try (ResultSet row = query.executeQuery()) {
                    return row.next();
                }
            }
        });
    }

    @Override
    public void saveUser(AppUser user) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO users(username,role,salt,password_hash,branch) VALUES(?,?,?,?,?)
                    ON CONFLICT(username) DO UPDATE SET role=excluded.role,
                        salt=excluded.salt,password_hash=excluded.password_hash,branch=excluded.branch
                    """)) {
                statement.setString(1, user.username());
                statement.setString(2, user.role().name());
                statement.setString(3, user.salt());
                statement.setString(4, user.passwordHash());
                statement.setString(5, user.branch());
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public void deleteUser(String username) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM users WHERE username=?")) {
                statement.setString(1, username);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("The selected user account no longer exists.");
                }
            }
            return null;
        });
    }

    @Override
    public List<PermissionDefinition> findPermissions() {
        return withConnection(connection -> {
            List<PermissionDefinition> permissions = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement("""
                    SELECT permission_key,name,description,built_in
                    FROM permission_definitions ORDER BY built_in DESC,name COLLATE NOCASE
                    """); ResultSet rows = query.executeQuery()) {
                while (rows.next()) permissions.add(new PermissionDefinition(rows.getString("permission_key"),
                        rows.getString("name"), rows.getString("description"),
                        rows.getInt("built_in") != 0));
            }
            return permissions;
        });
    }

    @Override
    public List<UserRole> findRoles() {
        return withConnection(connection -> {
            List<UserRole> roles = new ArrayList<>();
            try (PreparedStatement query = connection.prepareStatement("""
                    SELECT role_key,display_name FROM role_definitions
                    ORDER BY built_in DESC,display_name COLLATE NOCASE
                    """); ResultSet rows = query.executeQuery()) {
                while (rows.next()) roles.add(UserRole.fromStorage(
                        rows.getString("role_key"), rows.getString("display_name")));
            }
            return roles;
        });
    }

    @Override
    public void saveRole(UserRole role) {
        if (role == null || role.isBuiltIn()) {
            throw new IllegalArgumentException("Only a new custom role can be added.");
        }
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO role_definitions(role_key,display_name,built_in) VALUES(?,?,0)")) {
                statement.setString(1, role.name());
                statement.setString(2, role.displayName());
                statement.executeUpdate();
            } catch (SQLException e) {
                if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                    throw new IllegalArgumentException("That role name or key already exists.", e);
                }
                throw e;
            }
            return null;
        });
    }

    @Override
    public java.util.Set<String> findPermissions(UserRole role) {
        return withConnection(connection -> {
            java.util.Set<String> permissions = new java.util.LinkedHashSet<>();
            try (PreparedStatement query = connection.prepareStatement(
                    "SELECT permission_key FROM role_permissions WHERE role=?")) {
                query.setString(1, role.name());
                try (ResultSet rows = query.executeQuery()) {
                    while (rows.next()) permissions.add(rows.getString(1));
                }
            }
            return java.util.Set.copyOf(permissions);
        });
    }

    @Override
    public void savePermission(PermissionDefinition permission) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO permission_definitions(permission_key,name,description,built_in)
                    VALUES(?,?,?,?)
                    ON CONFLICT(permission_key) DO UPDATE SET name=excluded.name,
                        description=excluded.description
                    """)) {
                statement.setString(1, permission.key());
                statement.setString(2, permission.name());
                statement.setString(3, permission.description());
                statement.setInt(4, permission.builtIn() ? 1 : 0);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public void deletePermission(String key) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM permission_definitions WHERE permission_key=? AND built_in=0")) {
                statement.setString(1, key);
                if (statement.executeUpdate() == 0) {
                    throw new IllegalArgumentException("Only a custom permission can be removed.");
                }
            }
            return null;
        });
    }

    @Override
    public void setRolePermissions(UserRole role, java.util.Set<String> permissionKeys) {
        withConnection(connection -> {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement remove = connection.prepareStatement(
                        "DELETE FROM role_permissions WHERE role=?")) {
                    remove.setString(1, role.name());
                    remove.executeUpdate();
                }
                try (PreparedStatement grant = connection.prepareStatement(
                        "INSERT INTO role_permissions(role,permission_key) VALUES(?,?)")) {
                    for (String key : permissionKeys) {
                        grant.setString(1, role.name());
                        grant.setString(2, key);
                        grant.addBatch();
                    }
                    grant.executeBatch();
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
            return null;
        });
    }

    private void executeUpdate(String sql, int value) {
        withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, value);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private <T> T withConnection(SqlOperation<T> operation) {
        try (Connection connection = connect()) {
            return operation.apply(connection);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "SQLite operation failed.", e);
            throw new IllegalStateException("Could not access SmartStock data: " + e.getMessage(), e);
        }
    }

    @FunctionalInterface
    private interface SqlOperation<T> {
        T apply(Connection connection) throws SQLException;
    }
}
