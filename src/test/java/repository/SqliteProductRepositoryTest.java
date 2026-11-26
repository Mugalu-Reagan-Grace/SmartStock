package repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import model.AppUser;
import model.AppPermission;
import model.CatalogEntry;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.StockTransaction;
import model.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import service.AuthenticationService;
import service.BackupService;
import service.RolePermissionService;
import service.ValidationException;

class SqliteProductRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void upgradesOlderSqliteProductSchemaWithDefaultExpirySettings() throws Exception {
        Path database = temporaryDirectory.resolve("smartstock.db");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + database);
                var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE products (
                        id INTEGER PRIMARY KEY, name TEXT NOT NULL, barcode TEXT NOT NULL UNIQUE,
                        location TEXT NOT NULL, quantity INTEGER NOT NULL,
                        unit_of_measure TEXT NOT NULL, price REAL NOT NULL, cost_price REAL NOT NULL,
                        cost_price_known INTEGER NOT NULL, reorder_level INTEGER NOT NULL,
                        supplier_name TEXT NOT NULL, supplier_contact TEXT NOT NULL, category TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    INSERT INTO products VALUES(1,'Old stock','OLD-1','MainStore',4,'units',
                        20,0,0,1,'Supplier','555','General')
                    """);
        }

        Product migrated = new SqliteProductRepository(temporaryDirectory)
                .findById(1).orElseThrow();

        assertNull(migrated.getExpiryDate());
        assertEquals(30, migrated.getExpiryAlertDays());
    }

    @Test
    void importsLegacyInventoryAndHistoriesOnlyOnceWithoutDeletingCsv() throws Exception {
        Files.writeString(temporaryDirectory.resolve("simple_inventory_data.csv"),
                "id|name|quantity|price\n1|Blue Pen|7|125.5\n");
        Files.writeString(temporaryDirectory.resolve("transactions.csv"),
                "timestamp,productId,productName,action,quantity,balanceAfter,location\n"
                + "2025-01-02 10:30:00,1,Blue Pen,ADD,7,7,Main Store\n");
        Files.writeString(temporaryDirectory.resolve("purchase_history.csv"),
                "timestamp,productId,productName,supplierName,supplierContact,quantity,unitCost,totalCost,location\n"
                + "2025-01-02 10:30:00,1,Blue Pen,Paper Co,555,7,125.5,878.5,Main Store\n");

        SqliteProductRepository firstRun = new SqliteProductRepository(temporaryDirectory);
        assertEquals(7, firstRun.findById(1).orElseThrow().getQuantity());
        assertFalse(firstRun.findById(1).orElseThrow().isCostPriceKnown());
        assertEquals(1, firstRun.findTransactions().size());
        assertEquals(1, firstRun.findPurchases().size());
        assertEquals("Unknown", firstRun.findSuppliers().get(0).name());
        assertEquals("Uncategorized", firstRun.findCategories().get(0).name());
        assertTrue(Files.exists(temporaryDirectory.resolve("simple_inventory_data.csv")));

        Files.writeString(temporaryDirectory.resolve("simple_inventory_data.csv"),
                "id|name|quantity|price\n1|Blue Pen|7|125.5\n2|New row|3|9.0\n");
        SqliteProductRepository laterRun = new SqliteProductRepository(temporaryDirectory);
        assertEquals(1, laterRun.findAll().size());
        assertEquals(1, laterRun.findTransactions().size());
        assertEquals(1, laterRun.findPurchases().size());
    }

    @Test
    void savesCategoriesSuppliersAndSaltedAdminCredentials() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        repository.saveCategory(new CatalogEntry(0, "Stationery", "", "Writing supplies"));
        repository.saveSupplier(new CatalogEntry(0, "Paper Co.", "555-0100", "Local supplier"));
        assertEquals("Stationery", repository.findCategories().get(0).name());
        assertEquals("Paper Co.", repository.findSuppliers().get(0).name());

        AuthenticationService authentication = new AuthenticationService(repository);
        assertFalse(authentication.hasUsers());
        authentication.createFirstAdmin("admin", "secure-password".toCharArray());
        assertThrows(ValidationException.class,
                () -> authentication.deleteUser("admin", "admin"));
        assertThrows(ValidationException.class,
                () -> authentication.updateUserRole("admin", UserRole.STAFF, "admin"));
        authentication.createUser("staff", "staff-password".toCharArray(), UserRole.STAFF);
        assertEquals("MainStore", repository.findUser("staff").orElseThrow().branch());
        authentication.updateUserBranch("staff", "Branch East", "admin");
        assertEquals("Branch East", repository.findUser("staff").orElseThrow().branch());
        assertThrows(ValidationException.class,
                () -> authentication.createUser("admin", "replacement-password".toCharArray(), UserRole.STAFF));
        Optional<AppUser> authenticated = authentication.authenticate(
                "admin", "secure-password".toCharArray());
        assertTrue(authenticated.isPresent());
        assertEquals(UserRole.ADMIN, authenticated.orElseThrow().role());
        assertEquals(UserRole.STAFF, authentication.authenticate(
                "staff", "staff-password".toCharArray()).orElseThrow().role());
        AppUser stored = repository.findUser("admin").orElseThrow();
        assertNotEquals("secure-password", stored.passwordHash());
        assertFalse(stored.salt().isBlank());
        assertTrue(authentication.authenticate("admin", "wrong-password".toCharArray()).isEmpty());

        authentication.createUser("admin2", "another-secure-password".toCharArray(), UserRole.ADMIN);
        authentication.updateUserRole("staff", UserRole.MANAGER, "admin");
        assertEquals(UserRole.MANAGER, repository.findUser("staff").orElseThrow().role());
        assertEquals("Branch East", repository.findUser("staff").orElseThrow().branch());
        authentication.resetPassword("staff", "reset-secure-password".toCharArray(), "admin");
        assertTrue(authentication.authenticate("staff", "reset-secure-password".toCharArray()).isPresent());
        authentication.deleteUser("staff", "admin");
        assertTrue(repository.findUser("staff").isEmpty());
    }

    @Test
    void backupCanRestoreDatabaseAfterInventoryChange() throws Exception {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        Product product = new Product();
        product.setId(8);
        product.setName("Box");
        product.setBarcode("BOX-8");
        product.setLocation("Store");
        product.setQuantity(5);
        product.setUnitOfMeasure("boxes");
        product.setPrice(20);
        product.setReorderLevel(1);
        product.setSupplierName("Supplier");
        product.setSupplierContact("555");
        product.setCategory("Packaging");
        product.setExpiryDate(LocalDate.of(2027, 6, 15));
        product.setExpiryAlertDays(60);
        repository.save(product);

        Path backup = temporaryDirectory.resolve("backup.db");
        BackupService backups = new BackupService(repository);
        backups.createBackup(backup);
        Path invalidBackup = temporaryDirectory.resolve("not-a-backup.db");
        Files.writeString(invalidBackup, "not a database");
        assertThrows(ValidationException.class, () -> backups.restoreBackup(invalidBackup));
        repository.deleteById(8);
        assertTrue(repository.findAll().isEmpty());

        backups.restoreBackup(backup);
        assertEquals("Packaging", repository.findById(8).orElseThrow().getCategory());
        assertEquals(LocalDate.of(2027, 6, 15), repository.findById(8).orElseThrow().getExpiryDate());
        assertEquals(60, repository.findById(8).orElseThrow().getExpiryAlertDays());
    }

    @Test
    void historyRecordsHaveStableIdsAndCanBeDeletedIndividually() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        LocalDateTime timestamp = LocalDateTime.now().withNano(0);
        repository.appendTransaction(new StockTransaction(timestamp, 1, "Pen",
                "SALE", 1, "boxes", 4, "Store"));
        repository.appendTransaction(new StockTransaction(timestamp, 2, "Book",
                "SALE", 1, "units", 3, "Store"));
        repository.appendPurchase(new PurchaseRecord(timestamp, 1, "Pen", "Supplier",
                "555", 2, "boxes", 10, 20, "Store"));

        StockTransaction transaction = repository.findTransactions().get(0);
        PurchaseRecord purchase = repository.findPurchases().get(0);
        assertTrue(transaction.recordId() > 0);
        assertTrue(purchase.recordId() > 0);
        repository.deleteTransaction(transaction);
        repository.deletePurchase(purchase);

        assertEquals(1, repository.findTransactions().size());
        assertTrue(repository.findPurchases().isEmpty());
    }

    @Test
    void persistsCheckoutReceiptCostSnapshotAndStockAtomically() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        Product product = new Product();
        product.setId(41);
        product.setName("Coffee");
        product.setBarcode("COFFEE-41");
        product.setLocation("Branch East");
        product.setQuantity(5);
        product.setPrice(2500);
        product.setCostPrice(1700);
        product.setCostPriceKnown(true);
        product.setSupplierName("Supplier");
        product.setSupplierContact("555");
        repository.save(product);

        assertThrows(IllegalArgumentException.class, () -> repository.checkout(
                java.util.List.of(new SaleLine(41, 2)), PaymentMethod.CASH, 1000, LocalDateTime.now()));
        assertEquals(5, repository.findById(41).orElseThrow().getQuantity());
        assertTrue(repository.findSales().isEmpty());

        var receipt = repository.checkout(java.util.List.of(new SaleLine(41, 2)),
                PaymentMethod.MOBILE_MONEY, 0, LocalDateTime.now());
        assertEquals(5000, receipt.total());
        assertEquals(3400, receipt.costOfGoodsSold());
        assertEquals(1600, receipt.grossProfit());

        SqliteProductRepository reopened = new SqliteProductRepository(temporaryDirectory);
        assertEquals(3, reopened.findById(41).orElseThrow().getQuantity());
        assertEquals(receipt.receiptNumber(), reopened.findSales().get(0).receiptNumber());
        assertEquals(1, reopened.findTransactions().stream()
                .filter(transaction -> "SALE".equals(transaction.action())).count());
    }

    @Test
    void seedsRoleDefaultsOnceAndPersistsConfigurableAndCustomGrants() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        assertTrue(repository.findPermissions(UserRole.CASHIER)
                .contains(AppPermission.VIEW_MONEY_COLLECTED.key()));
        assertTrue(repository.findPermissions(UserRole.MANAGER)
                .contains(AppPermission.MANAGE_CATALOGS.key()));

        RolePermissionService permissions = new RolePermissionService(repository);
        permissions.setRolePermissions(UserRole.STAFF, java.util.Set.of());
        permissions.addCustomPermission("CUSTOM_STOCK_AUDIT", "Stock audit", "View stock audit notes.");
        permissions.setRolePermissions(UserRole.HR, java.util.Set.of("CUSTOM_STOCK_AUDIT"));
        assertThrows(ValidationException.class,
                () -> permissions.setRolePermissions(UserRole.ADMIN, java.util.Set.of()));

        SqliteProductRepository reopened = new SqliteProductRepository(temporaryDirectory);
        assertTrue(reopened.findPermissions(UserRole.STAFF).isEmpty());
        assertEquals(java.util.Set.of("CUSTOM_STOCK_AUDIT"),
                reopened.findPermissions(UserRole.HR));
        assertTrue(reopened.findPermissions(UserRole.MANAGER)
                .contains(AppPermission.MANAGE_CATALOGS.key()));
        assertTrue(reopened.findPermissions().stream()
                .anyMatch(permission -> permission.key().equals("CUSTOM_STOCK_AUDIT")));
    }

    @Test
    void createsCustomRolesPersistsPermissionsAndAssignsThemToUsers() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        RolePermissionService permissions = new RolePermissionService(repository);
        UserRole finance = permissions.addRole("Finance Clerk");

        assertTrue(finance.isCustom());
        assertTrue(UserRole.HR.canAssignRole(finance));
        assertFalse(finance.canAssignRole(UserRole.ADMIN));
        assertTrue(permissions.permissions(finance).isEmpty());
        assertThrows(ValidationException.class, () -> permissions.addRole("Finance Clerk"));

        permissions.setRolePermissions(finance,
                java.util.Set.of(AppPermission.VIEW_REPORTS.key()));
        AuthenticationService authentication = new AuthenticationService(repository);
        authentication.createUser("finance1", "finance-password".toCharArray(), finance, "East");

        SqliteProductRepository reopened = new SqliteProductRepository(temporaryDirectory);
        AppUser loaded = reopened.findUser("finance1").orElseThrow();
        assertEquals(finance.name(), loaded.role().name());
        assertEquals("Finance Clerk", loaded.role().displayName());
        assertEquals("East", loaded.branch());
        assertTrue(reopened.findPermissions(loaded.role())
                .contains(AppPermission.VIEW_REPORTS.key()));
        assertTrue(reopened.findRoles().contains(finance));
    }

    @Test
    void persistsSaleRevenueAndDefaultsOldTransactionsToZero() {
        SqliteProductRepository repository = new SqliteProductRepository(temporaryDirectory);
        LocalDateTime timestamp = LocalDateTime.now().withNano(0);
        repository.appendTransaction(new StockTransaction(timestamp, 1, "Old sale",
                "SALE", 2, "units", 3, "Store"));
        repository.appendTransaction(new StockTransaction(timestamp.plusSeconds(1), 2, "New sale",
                "SALE", 3, "boxes", 4, "Store", 42.5));

        assertEquals(42.5, repository.findTransactions().get(0).amountCollected());
        assertEquals(0.0, repository.findTransactions().get(1).amountCollected());
    }
}
