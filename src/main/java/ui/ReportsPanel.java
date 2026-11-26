package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.TreeSet;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import model.Product;
import service.InventoryService;
import service.InventorySummary;
import service.ReportFilter;
import service.ReportType;
import service.TabularData;

/** Report selection, location/date filters, preview, and export controls. */
public class ReportsPanel extends JPanel {
    private final JLabel productCount = new JLabel("0");
    private final JLabel stockedProducts = new JLabel("0");
    private final JLabel stockValue = new JLabel("0.00");
    private final JLabel lowStockCount = new JLabel("0");
    private final JLabel salesQuantity = new JLabel("0");
    private final JLabel restockQuantity = new JLabel("0");
    private final JLabel outOfStockCount = new JLabel("0");
    private final JLabel locationCount = new JLabel("0");
    private final JComboBox<ReportType> reportType = new JComboBox<>(ReportType.values());
    private final JComboBox<String> location = new JComboBox<>();
    private final DateTimeRangeFilter dateRange = new DateTimeRangeFilter();
    private final JLabel dateFilterNote = new JLabel();
    private final JButton applyFilters = new JButton("View report");
    private final JButton exportButton = new JButton("Export selected report");
    private final JLabel previewTitle = new JLabel("Select a report to preview");
    private final DefaultTableModel previewModel = new DefaultTableModel() {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable previewTable = new JTable(previewModel);
    private Runnable reportRequestHandler = () -> { };
    private String fixedBranch;
    private boolean canViewAllBranches = true;

    public ReportsPanel() {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));

        JPanel top = new JPanel(new BorderLayout(0, 12));
        JPanel summary = new JPanel(new GridLayout(2, 4, 10, 10));
        summary.add(card("Products", productCount));
        summary.add(card("Products with stock", stockedProducts));
        summary.add(card("Stock valuation (UGX)", stockValue));
        summary.add(card("Low-stock products", lowStockCount));
        summary.add(card("Sales recorded", salesQuantity));
        summary.add(card("Restocks recorded", restockQuantity));
        summary.add(card("Out-of-stock products", outOfStockCount));
        summary.add(card("Stock locations", locationCount));
        top.add(summary, BorderLayout.NORTH);

        JPanel filters = new JPanel(new BorderLayout(0, 3));
        filters.setBorder(BorderFactory.createTitledBorder("Report filters"));
        dateFilterNote.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        filters.add(dateFilterNote, BorderLayout.NORTH);
        JPanel filterControls = new JPanel(new GridLayout(2, 1, 0, 0));
        JPanel reportControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        reportControls.add(new JLabel("Report:"));
        reportControls.add(reportType);
        reportControls.add(new JLabel("Location / branch:"));
        reportControls.add(location);
        JPanel dateControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        dateControls.add(dateRange);
        dateControls.add(applyFilters);
        filterControls.add(reportControls);
        filterControls.add(dateControls);
        filters.add(filterControls, BorderLayout.CENTER);
        top.add(filters, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JPanel preview = new JPanel(new BorderLayout(0, 6));
        previewTitle.setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
        preview.add(previewTitle, BorderLayout.NORTH);
        previewTable.setFillsViewportHeight(true);
        previewTable.setAutoCreateRowSorter(true);
        TableFilterBar tableFilters = new TableFilterBar(previewTable);
        JPanel tableArea = new JPanel(new BorderLayout(0, 6));
        tableArea.add(tableFilters, BorderLayout.NORTH);
        tableArea.add(new JScrollPane(previewTable), BorderLayout.CENTER);
        preview.add(tableArea, BorderLayout.CENTER);
        add(preview, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.add(exportButton);
        add(footer, BorderLayout.SOUTH);

        location.addItem("All locations / branches");
        reportType.addActionListener(event -> {
            updateDateControls();
            previewTitle.setText("Choose dates and select View report.");
        });
        applyFilters.addActionListener(event -> reportRequestHandler.run());
        reportType.setSelectedItem(ReportType.STOCK_TRANSACTIONS);
        updateDateControls();
    }

    private static JPanel card(String title, JLabel value) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
                new java.awt.Color(228, 232, 238)), BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        panel.add(new JLabel(title), BorderLayout.NORTH);
        value.setFont(value.getFont().deriveFont(java.awt.Font.BOLD, 19f));
        panel.add(value, BorderLayout.CENTER);
        return panel;
    }

    private void updateDateControls() {
        ReportType selected = selectedReport();
        boolean usesDateRange = selected != null && selected.usesDateRange();
        dateRange.setEnabled(usesDateRange);
        dateFilterNote.setText(usesDateRange
                ? "Date bounds are inclusive and filter historical records. Leave blank for an open-ended range."
                : "This report is a current inventory snapshot; date ranges apply to transactions, purchases, and profit/loss.");
    }

    public void setData(List<Product> products, InventorySummary summary) {
        productCount.setText(Integer.toString(summary.productCount()));
        stockedProducts.setText(Long.toString(summary.stockedProductCount()));
        stockValue.setText(InventoryService.displayMoney(summary.totalStockValue()));
        lowStockCount.setText(Integer.toString(summary.lowStockProducts().size()));
        salesQuantity.setText(Long.toString(summary.salesRecorded()));
        restockQuantity.setText(Long.toString(summary.restocksRecorded()));
        outOfStockCount.setText(Long.toString(summary.outOfStockProductCount()));
        locationCount.setText(Long.toString(summary.locationCount()));

        String selectedLocation = (String) location.getSelectedItem();
        refreshLocationOptions(products, selectedLocation);
    }

    private void refreshLocationOptions() {
        refreshLocationOptions(List.of(), (String) location.getSelectedItem());
    }

    private void refreshLocationOptions(List<Product> products, String selectedLocation) {
        if (!canViewAllBranches) return;
        TreeSet<String> sortedLocations = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        products.stream().map(Product::getLocation).filter(value -> value != null && !value.isBlank())
                .forEach(sortedLocations::add);
        location.removeAllItems();
        location.addItem("All locations / branches");
        sortedLocations.forEach(location::addItem);
        if (selectedLocation != null) location.setSelectedItem(selectedLocation);
        if (location.getSelectedIndex() < 0) location.setSelectedIndex(0);
    }

    public void setBranchAccess(boolean canViewAllBranches, String assignedBranch) {
        this.canViewAllBranches = canViewAllBranches;
        fixedBranch = canViewAllBranches ? null : assignedBranch;
        boolean branchFilterVisible = canViewAllBranches;
        for (java.awt.Component component : ((JPanel) location.getParent()).getComponents()) {
            if (component == location || component instanceof JLabel label
                    && label.getText().equals("Location / branch:")) {
                component.setVisible(branchFilterVisible);
            }
        }
        if (!canViewAllBranches) {
            location.removeAllItems();
            location.addItem(assignedBranch);
            location.setSelectedIndex(0);
        }
    }

    /** Returns the selected branch and optional inclusive date/time bounds. */
    public ReportFilter selectedFilter() {
        ReportType selectedReport = selectedReport();
        String selected = (String) location.getSelectedItem();
        String locationFilter = fixedBranch != null ? fixedBranch
                : selected == null || selected.startsWith("All locations")
                ? null : selected;
        java.time.LocalDateTime start = selectedReport != null && selectedReport.usesDateRange()
                ? dateRange.fromValue() : null;
        java.time.LocalDateTime end = selectedReport != null && selectedReport.usesDateRange()
                ? dateRange.throughValue() : null;
        return ReportFilter.withDateTimes(locationFilter, start, end);
    }

    public void setReportData(TabularData data, ReportFilter filter) {
        setReportData(data, filter, selectedReport());
    }

    public void setReportData(TabularData data, ReportFilter filter, ReportType type) {
        previewTitle.setText(data.title() + "  ·  " + locationDescription(filter)
                + dateDescription(filter, type));
        previewModel.setDataVector(data.rows().stream().map(row -> row.toArray())
                .toArray(Object[][]::new), data.headers().toArray());
    }

    public void setReportLoading(ReportType type, ReportFilter filter) {
        previewTitle.setText("Preparing " + type.displayName() + " for "
                + locationDescription(filter) + dateDescription(filter, type) + "...");
        previewModel.setRowCount(0);
        previewModel.setColumnCount(0);
    }

    public void setReportError(String message) {
        previewTitle.setText("Report could not be prepared: " + message);
        previewModel.setRowCount(0);
        previewModel.setColumnCount(0);
    }

    private static String locationDescription(ReportFilter filter) {
        return filter.location() == null ? "All locations / branches" : filter.location();
    }

    private static String dateDescription(ReportFilter filter, ReportType type) {
        if (type == null || !type.usesDateRange()) return "  ·  current inventory snapshot";
        String from = filter.fromDateTime() == null ? "beginning"
                : filter.fromDateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String through = filter.throughDateTime() == null ? "present"
                : filter.throughDateTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        return "  ·  " + from + " through " + through + " (inclusive)";
    }

    public void setReportRequestHandler(Runnable handler) {
        reportRequestHandler = handler == null ? () -> { } : handler;
    }

    public JButton exportButton() { return exportButton; }
    public JButton viewReportButton() { return applyFilters; }
    public ReportType selectedReport() { return (ReportType) reportType.getSelectedItem(); }
    JComboBox<ReportType> reportTypeSelector() { return reportType; }
    DateTimePicker fromDateField() { return dateRange.fromPicker(); }
    DateTimePicker throughDateField() { return dateRange.throughPicker(); }
    DateTimeRangeFilter dateRangeFilter() { return dateRange; }
}
