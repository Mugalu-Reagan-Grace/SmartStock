package ui;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import model.AppUser;
import model.UserRole;

/** HR-friendly staff directory that exposes account names and assigned roles only. */
public final class StaffDirectoryPanel extends JPanel {
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Staff username", "Assigned role", "Assigned branch"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final TableFilterBar filters = new TableFilterBar(table);

    public StaffDirectoryPanel() {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));
        add(new JLabel("Staff directory · account details only; passwords are never displayed."),
                BorderLayout.NORTH);
        table.setRowHeight(32);
        JPanel tableArea = new JPanel(new BorderLayout(0, 6));
        tableArea.add(filters, BorderLayout.NORTH);
        tableArea.add(new JScrollPane(table), BorderLayout.CENTER);
        add(tableArea, BorderLayout.CENTER);
    }

    public void setUsers(List<AppUser> users) {
        model.setRowCount(0);
        users.stream().sorted(java.util.Comparator.comparing(AppUser::username,
                String.CASE_INSENSITIVE_ORDER)).forEach(user -> model.addRow(new Object[] {
                    user.username(), user.role().displayName(),
                    user.role() == UserRole.ADMIN ? "All branches" : user.branch()
                }));
    }

    JTable staffTable() { return table; }
    javax.swing.JTextField searchField() { return filters.searchField(); }
    javax.swing.JComboBox<String> columnFilter() { return filters.columnSelector(); }
    javax.swing.JComboBox<String> valueFilter() { return filters.valueSelector(); }
}
