package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import javax.swing.SwingUtilities;
import model.AppUser;
import model.UserRole;
import org.junit.jupiter.api.Test;

class StaffDirectoryPanelTest {
    @Test
    void searchesAndFiltersStaffByRoleAndBranch() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            StaffDirectoryPanel panel = new StaffDirectoryPanel();
            panel.setUsers(List.of(
                    new AppUser("alex", UserRole.CASHIER, "", "", "East"),
                    new AppUser("blair", UserRole.HR, "", "", "West")));

            assertEquals(2, panel.staffTable().getRowCount());
            panel.searchField().setText("east");
            assertEquals(1, panel.staffTable().getRowCount());
            panel.searchField().setText("");
            panel.columnFilter().setSelectedItem("Assigned role");
            panel.valueFilter().setSelectedItem("HR / User Administrator");
            assertEquals(1, panel.staffTable().getRowCount());
            assertEquals("blair", panel.staffTable().getValueAt(0, 0));
        });
    }
}
