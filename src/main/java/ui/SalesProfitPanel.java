package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import model.Product;
import model.SaleReceipt;
import service.InventoryService;
import service.ReportFilter;
import service.ValidationException;

/** Receipt-level sales, gross profit, and gross loss analysis. */
public final class SalesProfitPanel extends JPanel {
    private final JLabel receiptCount = new JLabel("0");
    private final JLabel revenue = new JLabel("UGX 0.00");
    private final JLabel knownCost = new JLabel("UGX 0.00");
    private final JLabel grossProfit = new JLabel("UGX 0.00");
    private final JLabel grossLoss = new JLabel("UGX 0.00");
    private final JLabel unknownCostCount = new JLabel("0");
    private final JComboBox<String> branch = new JComboBox<>();
    private final JLabel branchLabel = new JLabel("Branch:");
    private final DateTimeRangeFilter dateRange = new DateTimeRangeFilter();
    private final JButton viewButton = new JButton("View sales");
    private final JButton exportButton = new JButton("Export CSV");
    private final JLabel status = new JLabel("Select a period and view sales.");
    private final DefaultTableModel tableModel = new DefaultTableModel(new Object[] {
        "Date and time", "Receipt", "Branch", "Payment", "Revenue (UGX)",
        "Known cost (UGX)", "Gross result (UGX)", "Cost data"
    }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable salesTable = new JTable(tableModel);
    private List<SaleReceipt> sales = List.of();
    private List<Product> products = List.of();
    private boolean canViewAllBranches = true;
    private String fixedBranch;
    private Consumer<ReportFilter> viewHandler = ignored -> { };
    private Consumer<ReportFilter> exportHandler = ignored -> { };

    public SalesProfitPanel() {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));

        JPanel filters = new JPanel(new java.awt.GridLayout(2, 1, 0, 0));
        filters.setBorder(BorderFactory.createTitledBorder("Sales filters"));
        JPanel branchControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 2));
        branchControls.add(branchLabel);
        branchControls.add(branch);
        JPanel dateControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 9, 2));
        dateControls.add(dateRange);
        dateControls.add(viewButton);
        dateControls.add(exportButton);
        filters.add(branchControls);
        filters.add(dateControls);
        viewButton.addActionListener(event -> requestView());
        exportButton.addActionListener(event -> requestExport());

        JPanel metrics = new JPanel(new java.awt.GridLayout(2, 3, 10, 10));
        metrics.add(metric("Completed receipts", receiptCount));
        metrics.add(metric("Sales revenue", revenue));
        metrics.add(metric("Known cost of goods", knownCost));
        metrics.add(metric("Gross profit", grossProfit));
        metrics.add(metric("Gross loss", grossLoss));
        metrics.add(metric("Receipts with unknown cost", unknownCostCount));

        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.add(filters, BorderLayout.NORTH);
        top.add(metrics, BorderLayout.CENTER);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(top, BorderLayout.NORTH);
        salesTable.setAutoCreateRowSorter(true);
        salesTable.setFillsViewportHeight(true);
        TableFilterBar tableFilters = new TableFilterBar(salesTable);
        JPanel tableArea = new JPanel(new BorderLayout(0, 6));
        tableArea.add(tableFilters, BorderLayout.NORTH);
        tableArea.add(new JScrollPane(salesTable), BorderLayout.CENTER);
        content.add(tableArea, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 3));
        content.add(status, BorderLayout.SOUTH);
        add(content, BorderLayout.CENTER);

        branch.addItem("All branches");
        dateRange.setChangeListener(this::renderSales);
    }

    private static JPanel metric(String title, JLabel value) {
        JPanel card = new JPanel(new BorderLayout(0, 5));
        card.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
                new java.awt.Color(228, 232, 238)), BorderFactory.createEmptyBorder(10, 13, 10, 13)));
        card.add(new JLabel(title), BorderLayout.NORTH);
        value.setFont(value.getFont().deriveFont(java.awt.Font.BOLD, 19f));
        card.add(value, BorderLayout.CENTER);
        return card;
    }

    public void setHandlers(Consumer<ReportFilter> viewHandler,
            Consumer<ReportFilter> exportHandler) {
        this.viewHandler = viewHandler == null ? ignored -> { } : viewHandler;
        this.exportHandler = exportHandler == null ? ignored -> { } : exportHandler;
    }

    public void setBranchAccess(boolean canViewAllBranches, String assignedBranch) {
        this.canViewAllBranches = canViewAllBranches;
        fixedBranch = canViewAllBranches ? null : assignedBranch;
        branchLabel.setVisible(canViewAllBranches);
        branch.setVisible(canViewAllBranches);
        refreshBranches();
    }

    public void setData(List<Product> products, List<SaleReceipt> sales) {
        this.products = List.copyOf(products);
        this.sales = List.copyOf(sales);
        refreshBranches();
        renderSales();
    }

    private void refreshBranches() {
        if (!canViewAllBranches) {
            branch.removeAllItems();
            branch.addItem(fixedBranch == null ? "" : fixedBranch);
            return;
        }
        String selected = (String) branch.getSelectedItem();
        TreeSet<String> locations = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        products.stream().map(Product::getLocation)
                .filter(location -> location != null && !location.isBlank()).forEach(locations::add);
        sales.stream().map(SaleReceipt::location)
                .filter(location -> location != null && !location.isBlank()).forEach(locations::add);
        branch.removeAllItems();
        branch.addItem("All branches");
        locations.forEach(branch::addItem);
        if (selected != null) branch.setSelectedItem(selected);
        if (branch.getSelectedIndex() < 0) branch.setSelectedIndex(0);
    }

    private void requestView() {
        try {
            viewHandler.accept(selectedFilter());
        } catch (ValidationException e) {
            setError(e.getMessage());
        }
    }

    private void requestExport() {
        try {
            exportHandler.accept(selectedFilter());
        } catch (ValidationException e) {
            setError(e.getMessage());
        }
    }

    public ReportFilter selectedFilter() {
        String selectedBranch = (String) branch.getSelectedItem();
        String selectedLocation = fixedBranch != null ? fixedBranch
                : selectedBranch == null || selectedBranch.equals("All branches") ? null : selectedBranch;
        LocalDateTime start = dateRange.fromValue();
        LocalDateTime end = dateRange.throughValue();
        return ReportFilter.withDateTimes(selectedLocation, start, end);
    }

    public void setLoading(ReportFilter filter) {
        status.setText("Loading sales for " + period(filter) + "...");
    }

    public void setError(String message) {
        status.setText("Sales could not be loaded: " + message);
    }

    private static String period(ReportFilter filter) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        return (filter.location() == null ? "all branches" : filter.location()) + ", "
                + (filter.fromDateTime() == null ? "beginning" : formatter.format(filter.fromDateTime()))
                + " through "
                + (filter.throughDateTime() == null ? "present" : formatter.format(filter.throughDateTime()));
    }

    private void renderSales() {
        ReportFilter filter;
        try {
            filter = selectedFilter();
        } catch (ValidationException e) {
            setError(e.getMessage());
            return;
        }
        List<SaleReceipt> filtered = sales.stream()
                .filter(sale -> filter.includesLocation(sale.location()))
                .filter(sale -> filter.includesTimestamp(sale.timestamp()))
                .sorted(Comparator.comparing(SaleReceipt::timestamp).reversed()).toList();
        double totalRevenue = filtered.stream().mapToDouble(SaleReceipt::total).sum();
        double totalCost = filtered.stream().mapToDouble(SaleReceipt::costOfGoodsSold).sum();
        List<SaleReceipt> complete = filtered.stream().filter(SaleReceipt::hasCompleteCostData).toList();
        double profit = complete.stream().mapToDouble(sale -> Math.max(0, sale.grossProfit())).sum();
        double loss = complete.stream().mapToDouble(SaleReceipt::grossLoss).sum();
        receiptCount.setText(Integer.toString(filtered.size()));
        revenue.setText(money(totalRevenue));
        knownCost.setText(money(totalCost));
        grossProfit.setText(money(profit));
        grossLoss.setText(money(loss));
        unknownCostCount.setText(Long.toString(filtered.stream()
                .filter(sale -> !sale.hasCompleteCostData()).count()));
        tableModel.setRowCount(0);
        for (SaleReceipt sale : filtered) {
            String result = sale.hasCompleteCostData()
                    ? (sale.grossProfit() < 0 ? "-" : "") + money(Math.abs(sale.grossProfit()))
                    : "Unknown";
            tableModel.addRow(new Object[] {
                sale.timestamp().toString().replace('T', ' '), sale.receiptNumber(), sale.location(),
                sale.paymentMethod().displayName(), money(sale.total()), money(sale.costOfGoodsSold()),
                result, sale.hasCompleteCostData() ? "Complete" : "Missing item cost"
            });
        }
        status.setText(filtered.size() + " receipt(s) for " + period(filter)
                + ". Profit/loss totals exclude receipts with missing item costs.");
    }

    private static String money(double value) {
        return String.format(java.util.Locale.US, "%,.2f", value);
    }

    public JButton viewButton() { return viewButton; }
    public JButton exportButton() { return exportButton; }
    JTable salesTable() { return salesTable; }
    String revenueValue() { return revenue.getText(); }
    String knownCostValue() { return knownCost.getText(); }
    String grossProfitValue() { return grossProfit.getText(); }
    String grossLossValue() { return grossLoss.getText(); }
    String unknownCostValue() { return unknownCostCount.getText(); }
    JComboBox<String> branchSelector() { return branch; }
    DateTimePicker fromDateField() { return dateRange.fromPicker(); }
    DateTimePicker throughDateField() { return dateRange.throughPicker(); }
    DateTimeRangeFilter dateRangeFilter() { return dateRange; }
}
