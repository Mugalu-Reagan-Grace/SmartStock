package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import model.PaymentMethod;
import model.Product;
import model.SaleReceipt;
import model.SaleReceiptItem;
import org.junit.jupiter.api.Test;
import service.ReportFilter;

class SalesProfitPanelTest {
    @Test
    void periodPresetSelectsTheCurrentMonth() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SalesProfitPanel panel = new SalesProfitPanel();
            panel.dateRangeFilter().periodSelector().setSelectedItem("This month");
            assertEquals(1, panel.fromDateField().getValue().getDayOfMonth());
            assertEquals(LocalDate.now(), panel.throughDateField().getValue().toLocalDate());
            assertTrue(panel.throughDateField().getValue().getHour() <= LocalDateTime.now().getHour());
        });
    }

    @Test
    void filtersSalesByInclusiveDatesAndBranchAndCalculatesProfitAndLoss() throws Exception {
        AtomicReference<ReportFilter> requestedFilter = new AtomicReference<>();
        AtomicReference<SalesProfitPanel> panelReference = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            SalesProfitPanel panel = new SalesProfitPanel();
            panel.setBranchAccess(true, null);
            panel.setData(List.of(product(1, "East"), product(2, "West")),
                    List.of(
                            receipt("R-EAST-PROFIT", LocalDate.of(2026, 11, 24),
                                    "East", 150, 100, true),
                            receipt("R-EAST-LOSS", LocalDate.of(2026, 11, 25),
                                    "East", 80, 100, true),
                            receipt("R-WEST", LocalDate.of(2026, 11, 25),
                                    "West", 500, 300, true),
                            receipt("R-UNKNOWN", LocalDate.of(2026, 11, 25),
                                    "East", 60, 0, false)));
            panel.branchSelector().setSelectedItem("East");
            panel.fromDateField().setValue(LocalDateTime.of(2026, 11, 24, 0, 0));
            panel.throughDateField().setValue(LocalDateTime.of(2026, 11, 25, 23, 59));
            panel.setHandlers(requestedFilter::set, ignored -> { });
            panel.viewButton().doClick();
            panelReference.set(panel);
        });

        assertEquals(ReportFilter.withDateTimes("East",
                LocalDateTime.of(2026, 11, 24, 0, 0),
                LocalDateTime.of(2026, 11, 25, 23, 59)), requestedFilter.get());
        SwingUtilities.invokeAndWait(() -> {
            SalesProfitPanel panel = panelReference.get();
            panel.setData(List.of(product(1, "East"), product(2, "West")),
                    List.of(
                            receipt("R-EAST-PROFIT", LocalDate.of(2026, 11, 24),
                                    "East", 150, 100, true),
                            receipt("R-EAST-LOSS", LocalDate.of(2026, 11, 25),
                                    "East", 80, 100, true),
                            receipt("R-WEST", LocalDate.of(2026, 11, 25),
                                    "West", 500, 300, true),
                            receipt("R-UNKNOWN", LocalDate.of(2026, 11, 25),
                                    "East", 60, 0, false)));
        });

        assertEquals(3, panelReference.get().salesTable().getRowCount());
        assertEquals("290.00", panelReference.get().revenueValue());
        assertEquals("200.00", panelReference.get().knownCostValue());
        assertEquals("50.00", panelReference.get().grossProfitValue());
        assertEquals("20.00", panelReference.get().grossLossValue());
        assertEquals("1", panelReference.get().unknownCostValue());
    }

    private static Product product(int id, String branch) {
        Product product = new Product();
        product.setId(id);
        product.setName("Product " + id);
        product.setBarcode("SKU-" + id);
        product.setLocation(branch);
        product.setQuantity(5);
        product.setPrice(10);
        product.setSupplierName("Supplier");
        product.setSupplierContact("555");
        return product;
    }

    private static SaleReceipt receipt(String number, LocalDate date, String branch,
            double revenue, double cost, boolean costKnown) {
        SaleReceiptItem item = new SaleReceiptItem(1, "Product", "SKU-1", 1,
                "unit", revenue, cost, costKnown, revenue, cost, branch);
        return new SaleReceipt(number, LocalDateTime.of(date, java.time.LocalTime.NOON),
                PaymentMethod.CASH, branch, List.of(item), revenue, revenue,
                revenue, 0);
    }
}
