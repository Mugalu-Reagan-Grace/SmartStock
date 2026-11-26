package service;

import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.LinkedHashMap;
import model.Product;

/** Calculated inventory figures prepared by the service for dashboard and report screens. */
public record InventorySummary(int productCount, long stockedProductCount, double totalStockValue,
        long outOfStockProductCount, List<Product> lowStockProducts, long locationCount,
        Map<String, Long> stockByLocation, long salesRecorded, long restocksRecorded) {
    public InventorySummary {
        lowStockProducts = List.copyOf(lowStockProducts);
        stockByLocation = Collections.unmodifiableMap(new LinkedHashMap<>(stockByLocation));
    }
}
