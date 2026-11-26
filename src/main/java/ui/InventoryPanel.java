package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.print.PrinterException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import model.Product;
import service.ExportFormat;
import service.TabularData;

/** Searchable product list with the core inventory actions. */
public class InventoryPanel extends JPanel {
    private final ProductTableModel model = new ProductTableModel();
    private final JTable table = new JTable(model);
    private final TableRowSorter<ProductTableModel> sorter = new TableRowSorter<>(model);
    private final JTextField search = new JTextField(22);
    private final JComboBox<String> locationFilter = new JComboBox<>();
    private final JComboBox<String> status = new JComboBox<>(
            new String[] {"All stock", "In Stock", "Low Stock", "Out of Stock"});
    private final JLabel count = new JLabel("0 products");
    private final JLabel emptyState = new JLabel(
            "<html><div style='text-align:center'><b>No products yet</b><br>"
            + "Choose Add Product to start your inventory.</div></html>", JLabel.CENTER);
    private final JPanel tableHost = new JPanel(new BorderLayout());
    private final JScrollPane tableScroll = new JScrollPane(table);
    private boolean expiryAlertOnly;
    private final JButton add = new JButton("Add Product");
    private final JButton edit = new JButton("Edit");
    private final JButton delete = new JButton("Delete");
    private final JButton restock = new JButton("Restock");
    private final JButton sell = new JButton("Sell");
    private final JButton exportExcel = new JButton("Excel");
    private final JButton exportPdf = new JButton("PDF");
    private final JButton exportWord = new JButton("Word");
    private final JButton print = new JButton("Print");
    private BiConsumer<TabularData, ExportFormat> exportHandler;

    public InventoryPanel() {
        super(new BorderLayout(0, 14));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));
        add(buildTop(), BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);
        add(buildBottom(), BorderLayout.SOUTH);
        table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(36);
        table.setFillsViewportHeight(true);
        table.setShowVerticalLines(false);
        table.getTableHeader().setReorderingAllowed(false);
        table.setDefaultRenderer(Object.class, new AlternatingRenderer());
        table.setDefaultRenderer(Integer.class, new AlternatingRenderer());
        table.setDefaultRenderer(Double.class, new AlternatingRenderer());
        table.getColumnModel().getColumn(8).setCellRenderer(new StatusRenderer());
        table.getColumnModel().getColumn(9).setCellRenderer(new StatusRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(60);
        table.getColumnModel().getColumn(1).setPreferredWidth(170);
        table.getColumnModel().getColumn(2).setPreferredWidth(105);
        table.getColumnModel().getColumn(6).setPreferredWidth(110);
        table.getColumnModel().getColumn(7).setPreferredWidth(100);
        table.getColumnModel().getColumn(8).setPreferredWidth(105);
        table.getColumnModel().getColumn(9).setPreferredWidth(105);
        search.setToolTipText("Find products by ID, name, barcode, location, or supplier.");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { filterRows(); }
            @Override public void removeUpdate(DocumentEvent event) { filterRows(); }
            @Override public void changedUpdate(DocumentEvent event) { filterRows(); }
        });
        locationFilter.addItem("All locations");
        locationFilter.addActionListener(event -> filterRows());
        status.addActionListener(event -> filterRows());
        installPopupMenu();
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new java.awt.GridLayout(2, 1, 0, 4));
        top.setOpaque(false);
        JPanel searchFilters = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        searchFilters.setOpaque(false);
        searchFilters.add(new JLabel("Search"));
        searchFilters.add(search);
        searchFilters.add(new JLabel("Location"));
        searchFilters.add(locationFilter);
        JPanel stockActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 0));
        stockActions.setOpaque(false);
        stockActions.add(new JLabel("Stock level"));
        stockActions.add(status);
        stockActions.add(add);
        top.add(searchFilters);
        top.add(stockActions);
        return top;
    }

    private JPanel buildTable() {
        emptyState.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        tableScroll.setBorder(BorderFactory.createLineBorder(new Color(228, 232, 238)));
        tableHost.add(tableScroll, BorderLayout.CENTER);
        return tableHost;
    }

    private JPanel buildBottom() {
        JPanel bottom = new JPanel(new BorderLayout(0, 7));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        actions.setOpaque(false);
        actions.add(edit);
        actions.add(delete);
        actions.add(restock);
        actions.add(sell);
        bottom.add(actions, BorderLayout.WEST);
        JPanel exports = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        exports.setOpaque(false);
        exports.add(new JLabel("Export table:"));
        exports.add(exportExcel);
        exports.add(exportPdf);
        exports.add(exportWord);
        exports.add(print);
        JPanel exportRow = new JPanel(new BorderLayout());
        exportRow.setOpaque(false);
        exportRow.add(exports, BorderLayout.CENTER);
        exportRow.add(count, BorderLayout.EAST);
        bottom.add(exportRow, BorderLayout.SOUTH);
        exportExcel.setToolTipText("Export the displayed inventory as an Excel workbook");
        exportPdf.setToolTipText("Export the displayed inventory as a PDF document");
        exportWord.setToolTipText("Export the displayed inventory as a Word document");
        print.setToolTipText("Print the displayed inventory table");
        exportExcel.addActionListener(event -> export(ExportFormat.EXCEL));
        exportPdf.addActionListener(event -> export(ExportFormat.PDF));
        exportWord.addActionListener(event -> export(ExportFormat.WORD));
        print.addActionListener(event -> printTable());
        return bottom;
    }

    private void installPopupMenu() {
        JPopupMenu popup = new JPopupMenu();
        addPopupItem(popup, "Edit", edit);
        addPopupItem(popup, "Delete", delete);
        popup.addSeparator();
        addPopupItem(popup, "Restock", restock);
        addPopupItem(popup, "Sell", sell);
        table.setComponentPopupMenu(popup);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent event) { selectPopupRow(event); }
            @Override public void mouseReleased(java.awt.event.MouseEvent event) { selectPopupRow(event); }
            private void selectPopupRow(java.awt.event.MouseEvent event) {
                if (event.isPopupTrigger()) {
                    int row = table.rowAtPoint(event.getPoint());
                    if (row >= 0) {
                        table.setRowSelectionInterval(row, row);
                    }
                }
            }
        });
    }

    private static void addPopupItem(JPopupMenu popup, String name, JButton action) {
        JMenuItem item = new JMenuItem(name);
        item.addActionListener(event -> action.doClick());
        popup.add(item);
    }

    private void filterRows() {
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        String selectedStatus = (String) status.getSelectedItem();
        sorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends ProductTableModel, ? extends Integer> entry) {
                Product product = model.getProductAt(entry.getIdentifier());
                String searchable = (product.getId() + " " + product.getName() + " "
                        + product.getBarcode() + " " + product.getLocation() + " "
                        + product.getUnitOfMeasure() + " "
                        + product.getSupplierName() + " " + product.getSupplierContact()
                        + " " + product.getCategory() + " "
                        + (product.getExpiryDate() == null ? "" : product.getExpiryDate()))
                        .toLowerCase(Locale.ROOT);
                if (!searchable.contains(query)) {
                    return false;
                }
                String selectedLocation = (String) locationFilter.getSelectedItem();
                if (selectedLocation != null && !selectedLocation.equals("All locations")
                        && !selectedLocation.equalsIgnoreCase(product.getLocation())) {
                    return false;
                }
                if (expiryAlertOnly && !product.isExpiryAlertDue(LocalDate.now())) {
                    return false;
                }
                String productStatus = product.getQuantity() == 0 ? "Out of Stock"
                        : product.isLowStock() ? "Low Stock" : "In Stock";
                return selectedStatus == null || selectedStatus.equals("All stock")
                        || selectedStatus.equals(productStatus);
            }
        });
        count.setText(sorter.getViewRowCount() + " of " + model.getRowCount() + " products");
    }

    public void setProducts(List<Product> products) {
        String selectedLocation = (String) locationFilter.getSelectedItem();
        java.util.TreeSet<String> locations = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        products.stream().map(Product::getLocation)
                .filter(value -> value != null && !value.isBlank()).forEach(locations::add);
        locationFilter.removeAllItems();
        locationFilter.addItem("All locations");
        locations.forEach(locationFilter::addItem);
        if (selectedLocation != null) locationFilter.setSelectedItem(selectedLocation);
        if (locationFilter.getSelectedIndex() < 0) locationFilter.setSelectedIndex(0);
        model.setProducts(products);
        tableHost.removeAll();
        tableHost.add(products.isEmpty() ? emptyState : tableScroll, BorderLayout.CENTER);
        tableHost.revalidate();
        tableHost.repaint();
        filterRows();
    }

    public Product selectedProduct() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.getProductAt(table.convertRowIndexToModel(row));
    }

    JComboBox<String> locationFilter() { return locationFilter; }

    public void showLowStockOnly() {
        expiryAlertOnly = false;
        search.setText("");
        locationFilter.setSelectedIndex(0);
        status.setSelectedItem("Low Stock");
        filterRows();
    }

    public void showExpiryAlertsOnly() {
        expiryAlertOnly = true;
        search.setText("");
        locationFilter.setSelectedIndex(0);
        status.setSelectedItem("All stock");
        filterRows();
    }

    public void setExportHandler(BiConsumer<TabularData, ExportFormat> handler) {
        exportHandler = handler;
    }

    TabularData exportSnapshot() {
        List<String> headers = new ArrayList<>();
        for (int column = 0; column < table.getColumnCount(); column++) {
            headers.add(String.valueOf(table.getColumnModel().getColumn(column).getHeaderValue()));
        }
        List<List<Object>> rows = new ArrayList<>();
        for (int row = 0; row < table.getRowCount(); row++) {
            List<Object> values = new ArrayList<>();
            for (int column = 0; column < table.getColumnCount(); column++) {
                Object value = table.getValueAt(row, column);
                if (value instanceof Double number) {
                    value = String.format(Locale.US, "%,.2f", number);
                }
                values.add(value == null ? "" : value);
            }
            rows.add(values);
        }
        return new TabularData("Inventory", headers, rows);
    }

    private void export(ExportFormat format) {
        if (exportHandler == null) {
            throw new IllegalStateException("Inventory export has not been connected.");
        }
        exportHandler.accept(exportSnapshot(), format);
    }

    private void printTable() {
        try {
            table.print(JTable.PrintMode.FIT_WIDTH);
        } catch (PrinterException e) {
            JOptionPane.showMessageDialog(this, "Could not print the inventory table:\n" + e.getMessage(),
                    "Print error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void focusSearch() { search.requestFocusInWindow(); }
    public JButton addButton() { return add; }
    public JButton editButton() { return edit; }
    public JButton deleteButton() { return delete; }
    public JButton restockButton() { return restock; }
    public JButton sellButton() { return sell; }

    public void setExportsEnabled(boolean enabled) {
        exportExcel.setEnabled(enabled);
        exportPdf.setEnabled(enabled);
        exportWord.setEnabled(enabled);
        print.setEnabled(enabled);
    }

    private static class AlternatingRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focus, int row, int column) {
            Object shown = value instanceof Double number
                    ? String.format(Locale.US, "%,.2f", number) : value;
            super.getTableCellRendererComponent(table, shown, selected, focus, row, column);
            setHorizontalAlignment(value instanceof Number ? SwingConstants.RIGHT : SwingConstants.LEFT);
            if (!selected) {
                Color base = UIManager.getColor("Table.background");
                Color alternate = UIManager.getColor("Table.alternateRowColor");
                setBackground(row % 2 == 0 || alternate == null
                        ? base == null ? Color.WHITE : base : alternate);
            }
            setBorder(BorderFactory.createEmptyBorder(0, 9, 0, 9));
            return this;
        }
    }

    private static final class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focus, int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, selected, focus, row, column);
            label.setHorizontalAlignment(SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(java.awt.Font.BOLD, 11f));
            if (!selected) {
                if ("Expired".equals(value) || "Out of Stock".equals(value)) {
                    label.setBackground(new Color(253, 232, 234));
                    label.setForeground(new Color(174, 38, 48));
                } else if ("Expiring soon".equals(value) || "Low Stock".equals(value)) {
                    label.setBackground(new Color(255, 243, 219));
                    label.setForeground(new Color(179, 110, 0));
                } else {
                    label.setBackground(new Color(226, 246, 237));
                    label.setForeground(new Color(25, 122, 85));
                }
            }
            label.setOpaque(true);
            return label;
        }
    }
}
