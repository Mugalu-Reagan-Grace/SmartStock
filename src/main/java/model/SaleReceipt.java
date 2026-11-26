package model;

import java.time.LocalDateTime;
import java.util.List;

/** Completed sale with immutable price/cost snapshots and payment information. */
public record SaleReceipt(String receiptNumber, LocalDateTime timestamp, PaymentMethod paymentMethod,
        String location, List<SaleReceiptItem> items, double subtotal, double total,
        double amountTendered, double changeDue) {
    public SaleReceipt {
        items = List.copyOf(items);
    }

    public double costOfGoodsSold() {
        return items.stream().filter(SaleReceiptItem::costKnown)
                .mapToDouble(SaleReceiptItem::lineCost).sum();
    }

    public boolean hasCompleteCostData() {
        return items.stream().allMatch(SaleReceiptItem::costKnown);
    }

    public double grossProfit() {
        return total - costOfGoodsSold();
    }

    public double grossLoss() {
        return Math.max(0, -grossProfit());
    }
}
