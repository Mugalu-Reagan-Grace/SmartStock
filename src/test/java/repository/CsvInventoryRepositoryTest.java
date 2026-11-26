package repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import model.Product;
import model.PurchaseRecord;
import model.StockTransaction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvInventoryRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void loadsFullCPlusPlusInventoryAndSavesChangesInTheSameFormat() throws Exception {
        Path products = temporaryDirectory.resolve("inventory_data.csv");
        Files.writeString(products, "id|name|barcode|location|quantity|price|reorderLevel|supplierName|supplierContact\n"
                + "1001|Notebook A5|NBK-1001|MainStore|40|4500.00|10|Bright Supplies|+256-700-111111\n");
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);

        Product loaded = repository.findById(1001).orElseThrow();
        assertEquals("NBK-1001", loaded.getBarcode());
        assertEquals(4500.0, loaded.getPrice());
        assertEquals("MainStore", loaded.getLocation());
        assertEquals("units", loaded.getUnitOfMeasure());

        loaded.setQuantity(35);
        loaded.setUnitOfMeasure("boxes");
        repository.save(loaded);
        CsvInventoryRepository reopened = new CsvInventoryRepository(temporaryDirectory);
        assertEquals(35, reopened.findById(1001).orElseThrow().getQuantity());
        assertEquals("boxes", reopened.findById(1001).orElseThrow().getUnitOfMeasure());
        assertEquals(true, Files.readString(products).startsWith(
                "id|name|barcode|location|quantity|unitOfMeasure|price|reorderLevel"));
    }

    @Test
    void readsAndMigratesTheOriginalFourColumnDataFormat() throws Exception {
        Path oldFile = temporaryDirectory.resolve("simple_inventory_data.csv");
        Files.writeString(oldFile, "1001|pens|50|500\n");

        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);

        Product product = repository.findById(1001).orElseThrow();
        assertEquals("pens", product.getName());
        assertEquals(50, product.getQuantity());
        assertEquals(500.0, product.getPrice());
        assertEquals("MainStore", product.getLocation());
        assertEquals("B1001", product.getBarcode());
        assertEquals("units", product.getUnitOfMeasure());
        assertEquals(true, Files.exists(temporaryDirectory.resolve("inventory_data.csv")));
    }

    @Test
    void loadsProductsWithAnExplicitUnitOfMeasure() throws Exception {
        Files.writeString(temporaryDirectory.resolve("inventory_data.csv"),
                "id|name|barcode|location|quantity|unitOfMeasure|price|reorderLevel|supplierName|supplierContact\n"
                + "1002|Sugar|SUG-02|MainStore|12|packets|9000.00|3|Market|555\n");

        Product product = new CsvInventoryRepository(temporaryDirectory).findById(1002).orElseThrow();

        assertEquals(12, product.getQuantity());
        assertEquals("packets", product.getUnitOfMeasure());
        assertEquals(9000.0, product.getPrice());
        assertEquals(3, product.getReorderLevel());
    }

    @Test
    void persistsExpiryDateAndPerProductAlertWindow() {
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);
        Product product = new Product();
        product.setId(1003);
        product.setName("Milk");
        product.setBarcode("MILK-03");
        product.setLocation("MainStore");
        product.setQuantity(8);
        product.setPrice(1500);
        product.setReorderLevel(2);
        product.setSupplierName("Dairy Co.");
        product.setSupplierContact("555");
        product.setExpiryDate(LocalDate.of(2027, 2, 1));
        product.setExpiryAlertDays(7);
        repository.save(product);

        Product reopened = new CsvInventoryRepository(temporaryDirectory)
                .findById(1003).orElseThrow();

        assertEquals(LocalDate.of(2027, 2, 1), reopened.getExpiryDate());
        assertEquals(7, reopened.getExpiryAlertDays());
    }

    @Test
    void ignoresRepeatedHistoryHeadersAndPreservesQuotedCommas() throws Exception {
        Files.writeString(temporaryDirectory.resolve("transactions.csv"),
                "timestamp,productId,productName,action,quantity,balanceAfter,location\n"
                + "30/03/2026 08:38,1,\"Blue, Pen\",SALE,2,3,MainStore\n"
                + "timestamp,productId,productName,action,quantity,balanceAfter,location\n");
        Files.writeString(temporaryDirectory.resolve("purchase_history.csv"),
                "timestamp,productId,productName,supplierName,supplierContact,quantity,unitCost,totalCost,location\n"
                + "2026-03-30 08:38:22,1,\"Blue, Pen\",Supplier,555,2,10.00,20.00,MainStore\n"
                + "timestamp,productId,productName,supplierName,supplierContact,quantity,unitCost,totalCost,location\n");
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);

        assertEquals(1, repository.findTransactions().size());
        assertEquals("Blue, Pen", repository.findTransactions().get(0).productName());
        assertEquals("units", repository.findTransactions().get(0).unitOfMeasure());
        assertEquals(1, repository.findPurchases().size());
        assertEquals("Blue, Pen", repository.findPurchases().get(0).productName());
        assertEquals("units", repository.findPurchases().get(0).unitOfMeasure());

        repository.appendTransaction(new StockTransaction(LocalDateTime.now(), 1, "Blue, Pen",
                "RESTOCK", 4, "boxes", 7, "MainStore"));
        repository.appendPurchase(new PurchaseRecord(LocalDateTime.now(), 1, "Blue, Pen",
                "Supplier", "555", 4, "boxes", 10.00, 40.00, "MainStore"));
        assertEquals(2, repository.findTransactions().size());
        assertEquals(2, repository.findPurchases().size());
        assertEquals("boxes", repository.findTransactions().get(0).unitOfMeasure());
        assertEquals(0.0, repository.findTransactions().get(0).amountCollected());
        assertEquals("boxes", repository.findPurchases().get(0).unitOfMeasure());
        assertEquals(true, Files.readString(temporaryDirectory.resolve("transactions.csv"))
                .startsWith("timestamp,productId,productName,action,quantity,unitOfMeasure"));
        assertEquals(true, Files.readString(temporaryDirectory.resolve("purchase_history.csv"))
                .startsWith("timestamp,productId,productName,supplierName,supplierContact,quantity,unitOfMeasure"));
    }

    @Test
    void readsAndWritesSaleRevenueInTheExtendedTransactionFormat() throws Exception {
        Files.writeString(temporaryDirectory.resolve("transactions.csv"),
                "timestamp,productId,productName,action,quantity,unitOfMeasure,balanceAfter,location\n"
                + "2026-03-30 08:38:22,1,Old sale,SALE,2,units,3,MainStore\n");
        CsvInventoryRepository repository = new CsvInventoryRepository(temporaryDirectory);
        assertEquals(0.0, repository.findTransactions().get(0).amountCollected());

        repository.appendTransaction(new StockTransaction(LocalDateTime.now(), 2, "New sale",
                "SALE", 3, "boxes", 4, "MainStore", 42.5));

        assertEquals(42.5, repository.findTransactions().get(0).amountCollected());
        assertEquals(true, Files.readString(temporaryDirectory.resolve("transactions.csv"))
                .startsWith("timestamp,productId,productName,action,quantity,unitOfMeasure,balanceAfter,location,amountCollected"));
    }
}
