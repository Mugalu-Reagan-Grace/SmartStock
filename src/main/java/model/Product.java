package model;

import java.util.Objects;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** One inventory item, matching the fields in the original C++ project. */
public class Product {
    private int id;
    private String name = "";
    private String barcode = "";
    private String location = "";
    private int quantity;
    private String unitOfMeasure = "units";
    private String category = "Uncategorized";
    private double price;
    private double costPrice;
    private boolean costPriceKnown;
    private int reorderLevel = 5;
    private String supplierName = "";
    private String supplierContact = "";
    private LocalDate expiryDate;
    private int expiryAlertDays = 30;

    public Product() {
    }

    public Product(Product source) {
        id = source.id;
        name = source.name;
        barcode = source.barcode;
        location = source.location;
        quantity = source.quantity;
        unitOfMeasure = source.unitOfMeasure;
        category = source.category;
        price = source.price;
        costPrice = source.costPrice;
        costPriceKnown = source.costPriceKnown;
        reorderLevel = source.reorderLevel;
        supplierName = source.supplierName;
        supplierContact = source.supplierContact;
        expiryDate = source.expiryDate;
        expiryAlertDays = source.expiryAlertDays;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = clean(name); }
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = clean(barcode); }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = clean(location); }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public String getUnitOfMeasure() { return unitOfMeasure; }
    public void setUnitOfMeasure(String unitOfMeasure) { this.unitOfMeasure = clean(unitOfMeasure); }
    public String getCategory() { return category; }
    public void setCategory(String category) {
        this.category = clean(category).isEmpty() ? "Uncategorized" : clean(category);
    }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public double getCostPrice() { return costPrice; }
    public void setCostPrice(double costPrice) { this.costPrice = costPrice; }
    public boolean isCostPriceKnown() { return costPriceKnown; }
    public void setCostPriceKnown(boolean costPriceKnown) { this.costPriceKnown = costPriceKnown; }
    public int getReorderLevel() { return reorderLevel; }
    public void setReorderLevel(int reorderLevel) { this.reorderLevel = reorderLevel; }
    public String getSupplierName() { return supplierName; }
    public void setSupplierName(String supplierName) { this.supplierName = clean(supplierName); }
    public String getSupplierContact() { return supplierContact; }
    public void setSupplierContact(String supplierContact) { this.supplierContact = clean(supplierContact); }
    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
    public int getExpiryAlertDays() { return expiryAlertDays; }
    public void setExpiryAlertDays(int expiryAlertDays) { this.expiryAlertDays = expiryAlertDays; }

    public boolean isLowStock() { return quantity <= reorderLevel; }
    public boolean isExpiryAlertDue(LocalDate today) {
        return expiryDate != null && expiryAlertDays >= 0
                && ChronoUnit.DAYS.between(today, expiryDate) <= expiryAlertDays;
    }
    public boolean isExpired(LocalDate today) {
        return expiryDate != null && expiryDate.isBefore(today);
    }
    public Product copy() { return new Product(this); }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Product product && id > 0 && id == product.id;
    }

    @Override
    public int hashCode() {
        return id > 0 ? Objects.hash(id) : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return "Product{id=" + id + ", name='" + name + "', quantity="
                + quantity + " " + unitOfMeasure + "}";
    }
}
