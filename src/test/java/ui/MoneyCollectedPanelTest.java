package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import javax.swing.SwingUtilities;
import model.StockTransaction;
import org.junit.jupiter.api.Test;

class MoneyCollectedPanelTest {
    @Test
    void dayPresetFiltersSalesAndRecalculatesCollectedTotal() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
            LocalDateTime recentSale = now.isAfter(now.toLocalDate().atStartOfDay())
                    ? now.minusMinutes(1) : now;
            MoneyCollectedPanel panel = new MoneyCollectedPanel();
            panel.setTransactions(List.of(
                    new StockTransaction(recentSale, 1, "Today item", "SALE",
                            1, "unit", 1, "East", 1250),
                    new StockTransaction(recentSale.minusDays(1), 2, "Yesterday item", "SALE",
                            1, "unit", 1, "East", 900)));

            panel.dateRangeFilter().periodSelector().setSelectedItem("Today");

            assertEquals(1, panel.salesTable().getRowCount());
            assertEquals("UGX 1,250.00", panel.totalValue());
        });
    }
}
