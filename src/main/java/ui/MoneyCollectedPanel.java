package ui;

import java.awt.BorderLayout;
import java.awt.Font;
import java.util.List;
import service.ReportFilter;
import service.ValidationException;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import model.StockTransaction;

/** Sales-only view for the cashier's recorded money collected. */
public final class MoneyCollectedPanel extends JPanel {
    private final JLabel total = new JLabel("UGX 0.00");
    private final DateTimeRangeFilter dateRange = new DateTimeRangeFilter();
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Date", "Product", "Quantity", "Amount collected (UGX)"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private List<StockTransaction> sales = List.of();

    public MoneyCollectedPanel() {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 20, 26));
        total.setFont(total.getFont().deriveFont(Font.BOLD, 24f));
        JPanel summary = new JPanel(new BorderLayout(0, 6));
        summary.add(new JLabel("Total money collected from recorded sales"), BorderLayout.NORTH);
        summary.add(total, BorderLayout.CENTER);
        summary.add(new JLabel("Older sales recorded before revenue tracking show UGX 0.00."),
                BorderLayout.SOUTH);
        summary.setBorder(BorderFactory.createEmptyBorder(8, 8, 16, 8));
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.add(summary, BorderLayout.NORTH);
        top.add(dateRange, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        table.setRowHeight(32);
        table.setAutoCreateRowSorter(true);
        TableFilterBar tableFilters = new TableFilterBar(table);
        JPanel tableArea = new JPanel(new BorderLayout(0, 6));
        tableArea.add(tableFilters, BorderLayout.NORTH);
        tableArea.add(new JScrollPane(table), BorderLayout.CENTER);
        add(tableArea, BorderLayout.CENTER);
        dateRange.setChangeListener(this::renderTransactions);
    }

    public void setTransactions(List<StockTransaction> transactions) {
        sales = transactions.stream()
                .filter(tx -> "SALE".equalsIgnoreCase(tx.action())).toList();
        renderTransactions();
    }

    private void renderTransactions() {
        ReportFilter filter;
        try {
            filter = ReportFilter.withDateTimes(null, dateRange.fromValue(), dateRange.throughValue());
        } catch (ValidationException e) {
            total.setText("Invalid date/time range");
            model.setRowCount(0);
            return;
        }
        List<StockTransaction> filtered = sales.stream()
                .filter(tx -> filter.includesTimestamp(tx.timestamp())).toList();
        double sum = filtered.stream().mapToDouble(StockTransaction::amountCollected).sum();
        total.setText("UGX " + String.format(java.util.Locale.US, "%,.2f", sum));
        model.setRowCount(0);
        for (StockTransaction tx : filtered) {
            model.addRow(new Object[] {tx.timestamp().toString().replace('T', ' '),
                tx.productName(), tx.quantity() + " " + tx.unitOfMeasure(),
                String.format(java.util.Locale.US, "%,.2f", tx.amountCollected())});
        }
    }

    DateTimeRangeFilter dateRangeFilter() { return dateRange; }
    JTable salesTable() { return table; }
    String totalValue() { return total.getText(); }
}
