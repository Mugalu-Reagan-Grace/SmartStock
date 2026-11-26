package model;

import java.time.LocalDateTime;

/** One stock event with its quantity unit captured in transactions.csv. */
public record StockTransaction(long recordId, LocalDateTime timestamp, int productId, String productName,
        String action, int quantity, String unitOfMeasure, int balanceAfter, String location,
        double amountCollected) {
    public StockTransaction(long recordId, LocalDateTime timestamp, int productId, String productName,
            String action, int quantity, String unitOfMeasure, int balanceAfter, String location) {
        this(recordId, timestamp, productId, productName, action, quantity, unitOfMeasure,
                balanceAfter, location, 0);
    }

    public StockTransaction(LocalDateTime timestamp, int productId, String productName,
            String action, int quantity, String unitOfMeasure, int balanceAfter, String location) {
        this(0, timestamp, productId, productName, action, quantity, unitOfMeasure, balanceAfter, location, 0);
    }

    public StockTransaction(LocalDateTime timestamp, int productId, String productName,
            String action, int quantity, String unitOfMeasure, int balanceAfter, String location,
            double amountCollected) {
        this(0, timestamp, productId, productName, action, quantity, unitOfMeasure,
                balanceAfter, location, amountCollected);
    }
}
