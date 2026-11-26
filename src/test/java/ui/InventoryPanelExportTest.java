package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import model.Product;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import repository.CsvInventoryRepository;
import service.InventoryService;
import service.TabularData;

class InventoryPanelExportTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void inventoryExportSnapshotContainsTableColumnsAndFormattedProductValues() throws Exception {
        AtomicReference<TabularData> snapshot = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            InventoryPanel panel = new InventoryPanel();
            Product product = new Product();
            product.setId(42);
            product.setName("Blue Pen");
            product.setBarcode("PEN-42");
            product.setLocation("Main Store");
            product.setQuantity(8);
            product.setUnitOfMeasure("boxes");
            product.setPrice(1250.5);
            product.setReorderLevel(10);
            product.setSupplierName("Paper Co.");
            product.setSupplierContact("555-0100");
            panel.setProducts(List.of(product));
            snapshot.set(panel.exportSnapshot());
        });

        assertEquals("Inventory", snapshot.get().title());
        assertEquals(10, snapshot.get().headers().size());
        assertEquals("Expiry date", snapshot.get().headers().get(7));
        assertEquals("Stock status", snapshot.get().headers().get(9));
        assertEquals(List.of(42, "Blue Pen", "PEN-42", 8, "boxes",
                "1,250.50", "Uncategorized", "", "Not set", "Low Stock"),
                snapshot.get().rows().get(0));
    }

    @Test
    void lowStockFilterClearsSearchAndShowsOnlyReorderItems() throws Exception {
        AtomicReference<TabularData> snapshot = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            InventoryPanel panel = new InventoryPanel();
            Product lowStock = product(1, "Low stock item", 2, 5);
            Product inStock = product(2, "Available item", 20, 5);
            panel.setProducts(List.of(lowStock, inStock));
            panel.showLowStockOnly();
            snapshot.set(panel.exportSnapshot());
        });

        assertEquals(1, snapshot.get().rows().size());
        assertEquals("Low stock item", snapshot.get().rows().get(0).get(1));
    }

    @Test
    void locationFilterLimitsVisibleInventoryRows() throws Exception {
        AtomicReference<TabularData> snapshot = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            InventoryPanel panel = new InventoryPanel();
            panel.setProducts(List.of(productAt(31, "East item", "East"),
                    productAt(32, "West item", "West")));
            panel.locationFilter().setSelectedItem("East");
            snapshot.set(panel.exportSnapshot());
        });

        assertEquals(List.of("East item"), snapshot.get().rows().stream()
                .map(row -> String.valueOf(row.get(1))).toList());
    }

    @Test
    void expiryAlertFilterShowsExpiredAndWithinEachProductsConfiguredWindow() throws Exception {
        AtomicReference<TabularData> snapshot = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            InventoryPanel panel = new InventoryPanel();
            Product nearlyExpired = product(11, "Nearly expired", 20, 2);
            nearlyExpired.setExpiryDate(LocalDate.now().plusDays(20));
            nearlyExpired.setExpiryAlertDays(30);
            Product outsideAlertWindow = product(12, "Not near expiry", 20, 2);
            outsideAlertWindow.setExpiryDate(LocalDate.now().plusDays(20));
            outsideAlertWindow.setExpiryAlertDays(7);
            Product expired = product(13, "Expired", 20, 2);
            expired.setExpiryDate(LocalDate.now().minusDays(1));
            expired.setExpiryAlertDays(0);
            panel.setProducts(List.of(nearlyExpired, outsideAlertWindow, expired));
            panel.showExpiryAlertsOnly();
            snapshot.set(panel.exportSnapshot());
        });

        assertEquals(List.of("Nearly expired", "Expired"),
                snapshot.get().rows().stream().map(row -> String.valueOf(row.get(1))).toList());
    }

    @Test
    void dashboardReorderAlertActivatesItsActionWhenItemsNeedReordering() throws Exception {
        AtomicReference<DashboardPanel> dashboardReference = new AtomicReference<>();
        AtomicReference<Boolean> actionCalled = new AtomicReference<>(false);
        InventoryService service = new InventoryService(
                new CsvInventoryRepository(temporaryDirectory), temporaryDirectory);
        service.addProduct(product(3, "Reorder item", 2, 5));

        SwingUtilities.invokeAndWait(() -> {
            DashboardPanel dashboard = new DashboardPanel();
            dashboard.setLowStockAlertAction(() -> actionCalled.set(true));
            dashboard.setData(service.getProducts(), service.transactionHistory(), service);
            dashboardReference.set(dashboard);
        });

        assertTrue(dashboardReference.get().lowStockAlertButton().isEnabled());
        SwingUtilities.invokeAndWait(() -> dashboardReference.get().lowStockAlertButton().doClick());
        assertEquals(true, actionCalled.get());
    }

    @Test
    void dashboardExpiryAlertActivatesForNearExpiryProducts() throws Exception {
        AtomicReference<DashboardPanel> dashboardReference = new AtomicReference<>();
        AtomicReference<Boolean> actionCalled = new AtomicReference<>(false);
        Product expiring = product(4, "Expiring item", 20, 5);
        expiring.setExpiryDate(LocalDate.now().plusDays(10));
        expiring.setExpiryAlertDays(14);

        SwingUtilities.invokeAndWait(() -> {
            DashboardPanel dashboard = new DashboardPanel();
            dashboard.setExpiryAlertAction(() -> actionCalled.set(true));
            dashboard.setData(List.of(expiring), List.of(),
                    new InventoryService(new CsvInventoryRepository(temporaryDirectory), temporaryDirectory)
                            .summarize(List.of(expiring), List.of()));
            dashboardReference.set(dashboard);
        });

        assertTrue(dashboardReference.get().expiryAlertButton().isEnabled());
        SwingUtilities.invokeAndWait(() -> dashboardReference.get().expiryAlertButton().doClick());
        assertEquals(true, actionCalled.get());
    }

    private static Product product(int id, String name, int quantity, int reorderLevel) {
        Product product = new Product();
        product.setId(id);
        product.setName(name);
        product.setBarcode("CODE-" + id);
        product.setLocation("Main Store");
        product.setQuantity(quantity);
        product.setUnitOfMeasure("boxes");
        product.setPrice(100);
        product.setReorderLevel(reorderLevel);
        product.setSupplierName("Paper Co.");
        product.setSupplierContact("555-0100");
        return product;
    }

    private static Product productAt(int id, String name, String location) {
        Product product = product(id, name, 5, 1);
        product.setLocation(location);
        return product;
    }
}
