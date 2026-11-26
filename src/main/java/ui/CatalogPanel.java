package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import model.CatalogEntry;

/** Reusable display for supplier and category records. */
public class CatalogPanel extends JPanel {
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Name", "Contact", "Details"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JButton add = new JButton("Add");
    private final JButton edit = new JButton("Edit");
    private final JButton delete = new JButton("Delete");
    private final String label;

    public CatalogPanel(String label) {
        super(new BorderLayout(0, 12));
        this.label = label;
        setBorder(javax.swing.BorderFactory.createEmptyBorder(22, 26, 20, 26));
        table.setRowHeight(34);
        JPanel tableArea = new JPanel(new BorderLayout(0, 6));
        tableArea.add(new TableFilterBar(table), BorderLayout.NORTH);
        tableArea.add(new JScrollPane(table), BorderLayout.CENTER);
        add(tableArea, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        actions.add(add);
        actions.add(edit);
        actions.add(delete);
        add(actions, BorderLayout.NORTH);
    }

    public void setEntries(List<CatalogEntry> entries) {
        model.setRowCount(0);
        entries.forEach(entry -> model.addRow(new Object[] {
            entry.name(), entry.contact(), entry.details()
        }));
    }

    public JButton addButton() { return add; }
    public JButton editButton() { return edit; }
    public JButton deleteButton() { return delete; }

    public int selectedModelRow() {
        int selected = table.getSelectedRow();
        return selected < 0 ? -1 : table.convertRowIndexToModel(selected);
    }

    public CatalogEntry promptForEntry(CatalogEntry current) {
        String title = current == null ? "Add " + label : "Edit " + label;
        javax.swing.JTextField name = new javax.swing.JTextField(current == null ? "" : current.name(), 24);
        javax.swing.JTextField contact = new javax.swing.JTextField(current == null ? "" : current.contact(), 24);
        javax.swing.JTextField details = new javax.swing.JTextField(current == null ? "" : current.details(), 24);
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 8, 8));
        form.add(new javax.swing.JLabel("Name"));
        form.add(name);
        if (label.equals("Supplier")) {
            form.add(new javax.swing.JLabel("Contact"));
            form.add(contact);
        }
        form.add(new javax.swing.JLabel("Details"));
        form.add(details);
        int choice = JOptionPane.showConfirmDialog(this, form, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return null;
        return new CatalogEntry(current == null ? 0 : current.id(),
                name.getText().trim(), label.equals("Supplier") ? contact.getText().trim() : "",
                details.getText().trim());
    }
}
