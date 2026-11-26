package model;

/** Immutable product and price snapshot for one line on a receipt. */
public record SaleReceiptItem(int productId, String name, String barcode, int quantity,
        String unitOfMeasure, double unitPrice, double unitCost, boolean costKnown,
        double lineTotal, double lineCost, String location) {
    public double grossProfit() {
        return lineTotal - lineCost;
    }
}
