package ui;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import javax.swing.table.AbstractTableModel;
import model.Product;

/** Displays inventory product fields and stock status. */
public class ProductTableModel extends AbstractTableModel {
    private static final String[] COLUMNS = {
        "ID", "Product name", "Barcode", "Quantity", "Unit", "Price (UGX / unit)",
        "Category", "Expiry date", "Expiry status", "Stock status"
    };

    private List<Product> products = new ArrayList<>();

    public void setProducts(List<Product> products) {
        this.products = new ArrayList<>(products);
        fireTableDataChanged();
    }

    public Product getProductAt(int row) {
        return products.get(row);
    }

    @Override public int getRowCount() { return products.size(); }
    @Override public int getColumnCount() { return COLUMNS.length; }
    @Override public String getColumnName(int column) { return COLUMNS[column]; }

    @Override
    public Class<?> getColumnClass(int column) {
        return switch (column) {
            case 0, 3 -> Integer.class;
            case 5 -> Double.class;
            default -> String.class;
        };
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Product product = products.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> product.getId();
            case 1 -> product.getName();
            case 2 -> product.getBarcode();
            case 3 -> product.getQuantity();
            case 4 -> product.getUnitOfMeasure();
            case 5 -> product.getPrice();
            case 6 -> product.getCategory();
            case 7 -> product.getExpiryDate() == null ? "" : product.getExpiryDate().toString();
            case 8 -> product.getExpiryDate() == null ? "Not set"
                    : product.isExpired(LocalDate.now()) ? "Expired"
                    : product.isExpiryAlertDue(LocalDate.now()) ? "Expiring soon" : "In date";
            case 9 -> product.getQuantity() == 0 ? "Out of Stock"
                    : product.isLowStock() ? "Low Stock" : "In Stock";
            default -> "";
        };
    }
}
