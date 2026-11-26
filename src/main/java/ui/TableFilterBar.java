package ui;

import java.awt.FlowLayout;
import java.util.TreeSet;
import java.util.Locale;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

/** Reusable text search and column-value filters for tabular data screens. */
final class TableFilterBar extends JPanel {
    private static final String ALL_COLUMNS = "All columns";
    private static final String ALL_VALUES = "All values";

    private final JTable table;
    private final TableModel model;
    private final TableRowSorter<TableModel> sorter;
    private final JTextField search = new JTextField(20);
    private final JComboBox<String> column = new JComboBox<>();
    private final JComboBox<String> value = new JComboBox<>();
    private boolean updatingOptions;

    TableFilterBar(JTable table) {
        super(new FlowLayout(FlowLayout.LEFT, 8, 2));
        this.table = table;
        model = table.getModel();
        sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);

        search.setToolTipText("Search every column in this table");
        column.setToolTipText("Choose a column to filter");
        value.setToolTipText("Show rows matching the selected column value");
        add(new JLabel("Search:"));
        add(search);
        add(new JLabel("Filter:"));
        add(column);
        add(value);

        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent event) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent event) { applyFilter(); }
        });
        column.addActionListener(event -> {
            if (!updatingOptions) {
                refreshValues();
                applyFilter();
            }
        });
        value.addActionListener(event -> {
            if (!updatingOptions) applyFilter();
        });
        model.addTableModelListener(event -> javax.swing.SwingUtilities.invokeLater(this::refreshOptions));
        refreshOptions();
    }

    private void refreshOptions() {
        String selectedColumn = (String) column.getSelectedItem();
        updatingOptions = true;
        column.removeAllItems();
        column.addItem(ALL_COLUMNS);
        for (int index = 0; index < model.getColumnCount(); index++) {
            column.addItem(model.getColumnName(index));
        }
        if (selectedColumn != null) column.setSelectedItem(selectedColumn);
        if (column.getSelectedIndex() < 0) column.setSelectedIndex(0);
        updatingOptions = false;
        refreshValues();
        applyFilter();
    }

    private void refreshValues() {
        String selectedValue = (String) value.getSelectedItem();
        String selectedColumn = (String) column.getSelectedItem();
        int columnIndex = selectedColumn == null || ALL_COLUMNS.equals(selectedColumn)
                ? -1 : findColumn(selectedColumn);
        TreeSet<String> values = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (columnIndex >= 0) {
            for (int row = 0; row < model.getRowCount(); row++) {
                Object cell = model.getValueAt(row, columnIndex);
                if (cell != null && !cell.toString().isBlank()) values.add(cell.toString());
            }
        }
        updatingOptions = true;
        value.removeAllItems();
        value.addItem(ALL_VALUES);
        values.forEach(value::addItem);
        if (selectedValue != null) value.setSelectedItem(selectedValue);
        if (value.getSelectedIndex() < 0) value.setSelectedIndex(0);
        value.setEnabled(columnIndex >= 0 && !values.isEmpty());
        updatingOptions = false;
    }

    private int findColumn(String name) {
        for (int index = 0; index < model.getColumnCount(); index++) {
            if (model.getColumnName(index).equals(name)) return index;
        }
        return -1;
    }

    private void applyFilter() {
        String query = search.getText().trim().toLowerCase(Locale.ROOT);
        String selectedColumn = (String) column.getSelectedItem();
        String selectedValue = (String) value.getSelectedItem();
        int columnIndex = selectedColumn == null || ALL_COLUMNS.equals(selectedColumn)
                ? -1 : findColumn(selectedColumn);
        boolean filterValue = selectedValue != null && !ALL_VALUES.equals(selectedValue);

        sorter.setRowFilter(new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends TableModel, ? extends Integer> entry) {
                boolean matchesSearch = query.isEmpty();
                for (int index = 0; !matchesSearch && index < entry.getValueCount(); index++) {
                    matchesSearch = entry.getStringValue(index).toLowerCase(Locale.ROOT).contains(query);
                }
                if (!matchesSearch) return false;
                return !filterValue || columnIndex < 0
                        || entry.getStringValue(columnIndex).equalsIgnoreCase(selectedValue);
            }
        });
    }

    JTextField searchField() {
        return search;
    }

    JComboBox<String> columnSelector() {
        return column;
    }

    JComboBox<String> valueSelector() {
        return value;
    }

    int visibleRowCount() {
        return table.getRowCount();
    }
}
