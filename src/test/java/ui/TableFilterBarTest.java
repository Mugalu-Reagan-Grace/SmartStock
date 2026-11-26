package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;
import org.junit.jupiter.api.Test;

class TableFilterBarTest {
    @Test
    void searchesEveryColumnAndFiltersBySelectedColumnValue() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DefaultTableModel model = new DefaultTableModel(
                    new Object[] {"Username", "Role", "Branch"}, 0);
            JTable table = new JTable(model);
            TableFilterBar filters = new TableFilterBar(table);
            model.addRow(new Object[] {"alex", "Cashier", "East"});
            model.addRow(new Object[] {"blair", "HR", "West"});

            filters.searchField().setText("east");
            assertEquals(1, filters.visibleRowCount());
            filters.searchField().setText("");
            filters.columnSelector().setSelectedItem("Role");
            filters.valueSelector().setSelectedItem("Cashier");

            assertEquals(1, filters.visibleRowCount());
            assertEquals("alex", table.getValueAt(table.convertRowIndexToView(0), 0));
        });
    }
}
