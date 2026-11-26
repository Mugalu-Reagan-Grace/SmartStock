package repository;

import java.util.List;
import java.util.Optional;
import model.Product;
import model.PaymentMethod;
import model.PurchaseRecord;
import model.SaleLine;
import model.SaleReceipt;
import model.StockTransaction;
import java.time.LocalDateTime;

/** Storage contract for products, stock history, purchases, and completed sales. */
public interface ProductRepository {
    List<Product> findAll();
    Optional<Product> findById(int id);
    void save(Product product);
    void deleteById(int id);
    void appendTransaction(StockTransaction transaction);
    List<StockTransaction> findTransactions();
    void deleteTransaction(StockTransaction transaction);
    void appendPurchase(PurchaseRecord purchase);
    List<PurchaseRecord> findPurchases();
    void deletePurchase(PurchaseRecord purchase);
    SaleReceipt checkout(java.util.List<SaleLine> lines, PaymentMethod paymentMethod,
            double amountTendered, LocalDateTime timestamp);
    java.util.List<SaleReceipt> findSales();
}
