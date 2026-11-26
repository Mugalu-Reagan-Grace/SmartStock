package service;

/** Individually exportable CSV reports shown on the Reports screen. */
public enum ReportType {
    SUMMARY("Inventory summary", "report_summary.csv"),
    LOW_STOCK("Low-stock products", "report_low_stock.csv"),
    STOCK_BY_LOCATION("Stock by location", "report_stock_by_location.csv"),
    STOCK_TRANSACTIONS("Stock transactions", "report_stock_transactions.csv"),
    PURCHASE_HISTORY("Purchase history", "report_purchase_history.csv"),
    PROFIT_LOSS("Sales profit and loss", "report_profit_loss.csv");

    private final String displayName;
    private final String fileName;

    ReportType(String displayName, String fileName) {
        this.displayName = displayName;
        this.fileName = fileName;
    }

    public String displayName() {
        return displayName;
    }

    public String fileName() {
        return fileName;
    }

    public boolean usesDateRange() {
        return this == STOCK_TRANSACTIONS || this == PURCHASE_HISTORY || this == PROFIT_LOSS;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
