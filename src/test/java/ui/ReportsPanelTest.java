package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import service.ReportType;
import service.InventorySummary;
import java.util.List;
import model.Product;

class ReportsPanelTest {
    @Test
    void dateRangeIsAvailableForTheDefaultHistoricalReport() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ReportsPanel panel = new ReportsPanel();
            assertEquals(ReportType.STOCK_TRANSACTIONS, panel.selectedReport());
            assertTrue(panel.fromDateField().isEnabled());
            assertTrue(panel.throughDateField().isEnabled());
        });
    }

    @Test
    void periodPresetSelectsTheCurrentWeek() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ReportsPanel panel = new ReportsPanel();
            panel.dateRangeFilter().periodSelector().setSelectedItem("This week");
            LocalDate today = LocalDate.now();
            assertEquals(java.time.DayOfWeek.MONDAY,
                    panel.fromDateField().getValue().getDayOfWeek());
            assertEquals(today, panel.throughDateField().getValue().toLocalDate());
            assertEquals("This week", panel.dateRangeFilter().periodSelector().getSelectedItem());
        });
    }

    @Test
    void viewReportAppliesInclusiveDateFilterAndInvokesPreviewHandler() throws Exception {
        AtomicBoolean previewRequested = new AtomicBoolean();
        AtomicBoolean rangeEnabled = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            ReportsPanel panel = new ReportsPanel();
            panel.setReportRequestHandler(() -> previewRequested.set(true));
            panel.reportTypeSelector().setSelectedItem(ReportType.STOCK_TRANSACTIONS);
            assertTrue(panel.viewReportButton().isVisible());
            panel.fromDateField().setValue(LocalDateTime.of(2026, 11, 23, 8, 30));
            panel.throughDateField().setValue(LocalDateTime.of(2026, 11, 25, 17, 15));
            var filter = panel.selectedFilter();
            assertEquals(LocalDate.of(2026, 11, 23), filter.fromDate());
            assertEquals(LocalDate.of(2026, 11, 25), filter.throughDate());
            assertEquals(LocalDateTime.of(2026, 11, 23, 8, 30), filter.fromDateTime());
            assertEquals(LocalDateTime.of(2026, 11, 25, 17, 15), filter.throughDateTime());
            panel.viewReportButton().doClick();
            rangeEnabled.set(panel.fromDateField().isEnabled() && panel.throughDateField().isEnabled());
        });

        assertTrue(previewRequested.get());
        assertTrue(rangeEnabled.get());
    }

    @Test
    void nonAdminReportFilterIsLockedToAssignedBranch() throws Exception {
        java.util.concurrent.atomic.AtomicReference<String> selectedBranch =
                new java.util.concurrent.atomic.AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            ReportsPanel panel = new ReportsPanel();
            Product branchProduct = new Product();
            branchProduct.setLocation("East");
            InventorySummary summary = new InventorySummary(1, 1, 100, 0,
                    List.of(), 1, java.util.Map.of("East (units)", 1L), 0, 0);
            panel.setData(List.of(branchProduct), summary);
            panel.setBranchAccess(false, "East");
            selectedBranch.set(panel.selectedFilter().location());
        });
        assertEquals("East", selectedBranch.get());
    }
}
