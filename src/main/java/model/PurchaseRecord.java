package model;

import java.time.LocalDateTime;

/** One purchase or restock with its quantity unit captured in purchase_history.csv. */
public record PurchaseRecord(long recordId, LocalDateTime timestamp, int productId, String productName,
        String supplierName, String supplierContact, int quantity, String unitOfMeasure,
        double unitCost, double totalCost, String location) {
    public PurchaseRecord(LocalDateTime timestamp, int productId, String productName,
            String supplierName, String supplierContact, int quantity, String unitOfMeasure,
            double unitCost, double totalCost, String location) {
        this(0, timestamp, productId, productName, supplierName, supplierContact, quantity,
                unitOfMeasure, unitCost, totalCost, location);
    }
}
