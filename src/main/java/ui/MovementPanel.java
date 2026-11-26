package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.print.PrinterException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JOptionPane;
import javax.swing.table.DefaultTableModel;
import model.PurchaseRecord;
import model.StockTransaction;
import service.ExportFormat;
import service.TabularData;

/** Displays the transaction and purchase logs written by the C++ application. */
public class MovementPanel extends JPanel {
    private final DefaultTableModel transactionModel = model(
            "Timestamp", "Product ID", "Product", "Action", "Quantity",
            "Unit", "Balance after", "Location");
    private final DefaultTableModel purchaseModel = model(
            "Timestamp", "Product ID", "Product", "Supplier", "Contact",
            "Quantity", "Unit", "Unit cost (UGX / unit)", "Total cost (UGX)", "Location");
    private final HistoryTablePanel transactionHistory =
            new HistoryTablePanel("Stock transactions", transactionModel);
    private final HistoryTablePanel purchaseHistory =
            new HistoryTablePanel("Purchase history", purchaseModel);
    private final JButton refreshButton = new JButton("Refresh history");
    private final JButton deleteRecordButton = new JButton("Delete selected record");
    private final JLabel message = new JLabel("Stock and purchase history is stored in the local database.");
    private final JTabbedPane tabs = new JTabbedPane();
    private BiConsumer<TabularData, ExportFormat> exportHandler;
    private Consumer<Object> deleteHandler;
    private List<StockTransaction> transactions = List.of();
    private List<PurchaseRecord> purchases = List.of();

    public MovementPanel() {
        super(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));
        tabs.addTab("Stock transactions", transactionHistory);
        tabs.addTab("Purchase history", purchaseHistory);
        add(tabs, BorderLayout.CENTER);
        JPanel footer = new JPanel(new BorderLayout());
        footer.add(message, BorderLayout.WEST);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.add(deleteRecordButton);
        actions.add(refreshButton);
        footer.add(actions, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
        transactionHistory.setExportAction(this::export);
        purchaseHistory.setExportAction(this::export);
        deleteRecordButton.addActionListener(event -> {
            if (deleteHandler == null) {
                throw new IllegalStateException("History deletion has not been connected.");
            }
            deleteHandler.accept(selectedHistoryRecord());
        });
    }

    private static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    public void setTransactions(List<StockTransaction> transactions) {
        this.transactions = List.copyOf(transactions);
        transactionModel.setRowCount(0);
        for (StockTransaction tx : this.transactions) {
            transactionModel.addRow(new Object[] {tx.timestamp().toString().replace('T', ' '),
                tx.productId(), tx.productName(), tx.action(), tx.quantity(), tx.unitOfMeasure(),
                tx.balanceAfter() + " " + tx.unitOfMeasure(), tx.location()});
        }
    }

    public void setPurchases(List<PurchaseRecord> purchases) {
        this.purchases = List.copyOf(purchases);
        purchaseModel.setRowCount(0);
        for (PurchaseRecord purchase : this.purchases) {
            purchaseModel.addRow(new Object[] {purchase.timestamp().toString().replace('T', ' '),
                purchase.productId(), purchase.productName(), purchase.supplierName(),
                purchase.supplierContact(), purchase.quantity(), purchase.unitOfMeasure(),
                String.format(java.util.Locale.US, "%,.2f", purchase.unitCost()),
                String.format(java.util.Locale.US, "%,.2f", purchase.totalCost()), purchase.location()});
        }
    }

    public void showMessage(String text) {
        message.setText(text);
    }

    public void setExportHandler(BiConsumer<TabularData, ExportFormat> handler) {
        exportHandler = handler;
    }

    private void export(TabularData data, ExportFormat format) {
        if (exportHandler == null) {
            throw new IllegalStateException("History export has not been connected.");
        }
        exportHandler.accept(data, format);
    }

    public JButton refreshButton() { return refreshButton; }

    public void setExportsEnabled(boolean enabled) {
        transactionHistory.setExportsEnabled(enabled);
        purchaseHistory.setExportsEnabled(enabled);
    }

    public void setHistoryDeleteEnabled(boolean enabled) {
        deleteRecordButton.setEnabled(enabled);
        deleteRecordButton.setVisible(enabled);
    }

    public void setDeleteHandler(Consumer<Object> handler) {
        deleteHandler = handler;
    }

    private Object selectedHistoryRecord() {
        if (tabs.getSelectedComponent() == transactionHistory) {
            int row = transactionHistory.selectedModelRow();
            return row < 0 || row >= transactions.size() ? null : transactions.get(row);
        }
        int row = purchaseHistory.selectedModelRow();
        return row < 0 || row >= purchases.size() ? null : purchases.get(row);
    }

    public void setPurchaseHistoryVisible(boolean visible) {
        if (visible && tabs.indexOfComponent(purchaseHistory) < 0) {
            tabs.addTab("Purchase history", purchaseHistory);
        } else if (!visible && tabs.indexOfComponent(purchaseHistory) >= 0) {
            tabs.remove(purchaseHistory);
        }
    }

    private static final class HistoryTablePanel extends JPanel {
        private final String title;
        private final JTable table;
        private final List<JButton> exportButtons = new ArrayList<>();
        private BiConsumer<TabularData, ExportFormat> exportAction;

        HistoryTablePanel(String title, DefaultTableModel model) {
            super(new BorderLayout(0, 8));
            this.title = title;
            table = new JTable(model);
            table.setAutoCreateRowSorter(true);
            table.setFillsViewportHeight(true);
            table.setRowHeight(30);
            JPanel top = new JPanel(new BorderLayout(0, 5));
            top.add(new TableFilterBar(table), BorderLayout.NORTH);
            top.add(buildToolbar(), BorderLayout.SOUTH);
            add(top, BorderLayout.NORTH);
            add(new JScrollPane(table), BorderLayout.CENTER);
        }

        private JPanel buildToolbar() {
            JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0));
            toolbar.add(new JLabel("Export table:"));
            addExportButton(toolbar, "Excel", ExportFormat.EXCEL);
            addExportButton(toolbar, "PDF", ExportFormat.PDF);
            addExportButton(toolbar, "Word", ExportFormat.WORD);
            JButton print = new JButton("Print");
            exportButtons.add(print);
            print.setToolTipText("Print this table");
            print.addActionListener(event -> printTable());
            toolbar.add(print);
            return toolbar;
        }

        private void addExportButton(JPanel toolbar, String label, ExportFormat format) {
            JButton button = new JButton(label);
            exportButtons.add(button);
            button.setToolTipText("Export " + title + " as " + format.displayName());
            button.addActionListener(event -> {
                if (exportAction == null) {
                    throw new IllegalStateException("History export has not been connected.");
                }
                exportAction.accept(snapshot(), format);
            });
            toolbar.add(button);
        }

        private TabularData snapshot() {
            List<String> headers = new ArrayList<>();
            for (int column = 0; column < table.getColumnCount(); column++) {
                headers.add(String.valueOf(table.getColumnModel().getColumn(column).getHeaderValue()));
            }
            List<List<Object>> rows = new ArrayList<>();
            for (int row = 0; row < table.getRowCount(); row++) {
                List<Object> values = new ArrayList<>();
                for (int column = 0; column < table.getColumnCount(); column++) {
                    Object value = table.getValueAt(row, column);
                    values.add(value == null ? "" : value);
                }
                rows.add(values);
            }
            return new TabularData(title, headers, rows);
        }

        private void printTable() {
            try {
                table.print(JTable.PrintMode.FIT_WIDTH);
            } catch (PrinterException e) {
                JOptionPane.showMessageDialog(this, "Could not print " + title + ":\n" + e.getMessage(),
                        "Print error", JOptionPane.ERROR_MESSAGE);
            }
        }

        int selectedModelRow() {
            int selected = table.getSelectedRow();
            return selected < 0 ? -1 : table.convertRowIndexToModel(selected);
        }

        void setExportAction(BiConsumer<TabularData, ExportFormat> action) {
            exportAction = action;
        }

        void setExportsEnabled(boolean enabled) {
            exportButtons.forEach(button -> button.setEnabled(enabled));
        }
    }
}
