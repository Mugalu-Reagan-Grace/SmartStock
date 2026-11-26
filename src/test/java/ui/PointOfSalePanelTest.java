package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import model.Product;
import org.junit.jupiter.api.Test;

class PointOfSalePanelTest {
    @Test
    void barcodeListOpensOnClickAndSelectingAnEntryDoesNotAddItToCart() throws Exception {
        AtomicInteger scanRequests = new AtomicInteger();
        AtomicReference<String> selectedBarcode = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            PointOfSalePanel panel = new PointOfSalePanel();
            panel.setBranchAccess(false, "East");
            panel.setProducts(List.of(product(1, "ABC-123", "East"),
                    product(2, "ABC-456", "East")));
            panel.setScanHandler(ignored -> scanRequests.incrementAndGet());

            assertEquals(0, panel.barcodeSuggestions().getModel().getSize());
            for (var listener : panel.barcodeField().getMouseListeners()) {
                listener.mouseClicked(new java.awt.event.MouseEvent(panel.barcodeField(),
                        java.awt.event.MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                        0, 5, 5, 1, false));
            }
            assertEquals(2, panel.barcodeSuggestions().getModel().getSize());
            panel.barcodeField().setText("bc-1");
            assertEquals(1, panel.barcodeSuggestions().getModel().getSize());
            panel.barcodeSuggestions().setSelectedIndex(0);
            panel.chooseSelectedBarcode();
            selectedBarcode.set(panel.barcodeField().getText());
        });

        assertEquals("ABC-123", selectedBarcode.get());
        assertEquals(0, scanRequests.get());
    }

    @Test
    void emptyBarcodeQueryListsEveryBarcodeInAssignedBranch() throws Exception {
        AtomicReference<List<Product>> matches = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            PointOfSalePanel panel = new PointOfSalePanel();
            panel.setBranchAccess(false, "East");
            Product eastOne = product(1, "XYZ-123", "East");
            Product west = product(2, "ABC-456", "West");
            Product eastTwo = product(3, "ABC-123", "East");
            panel.setProducts(List.of(eastOne, west, eastTwo));
            matches.set(panel.matchingBarcodes(""));
        });

        assertEquals(List.of("ABC-123", "XYZ-123"),
                matches.get().stream().map(Product::getBarcode).toList());
    }

    @Test
    void barcodeSuggestionsMatchTypedCharactersAndStayWithinAssignedBranch() throws Exception {
        AtomicReference<List<Product>> matches = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            PointOfSalePanel panel = new PointOfSalePanel();
            panel.setBranchAccess(false, "East");
            Product east = product(1, "ABC-123", "East");
            Product otherBranch = product(2, "ABC-456", "West");
            Product unrelated = product(3, "XYZ-123", "East");
            panel.setProducts(List.of(east, otherBranch, unrelated));
            matches.set(panel.matchingBarcodes("bc-1"));
        });

        assertEquals(List.of("ABC-123"), matches.get().stream().map(Product::getBarcode).toList());
    }

    private static Product product(int id, String barcode, String branch) {
        Product product = new Product();
        product.setId(id);
        product.setName("Product " + id);
        product.setBarcode(barcode);
        product.setLocation(branch);
        product.setQuantity(5);
        product.setPrice(10);
        return product;
    }
}
