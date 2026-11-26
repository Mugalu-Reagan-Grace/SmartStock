package ui;

import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import model.Product;

/** Entry and edit form for inventory product details. */
public class ProductDialog extends JDialog {
    private static final String[] KEYS = {
        "id", "name", "barcode", "location", "quantity", "unit", "price",
        "reorder", "supplier", "contact", "category", "costPrice", "expiryDate", "expiryAlertDays"
    };
    private static final String[] LABELS = {
        "Product ID", "Product name", "Barcode", "Location", "Quantity",
        "Unit of measure", "Price (UGX per unit)", "Reorder level (same unit)",
        "Supplier name", "Supplier contact", "Category", "Cost price (UGX per unit; blank if unknown)",
        "Expiry date (YYYY-MM-DD; blank if not applicable)",
        "Alert before expiry (days; e.g., 7, 30, or 60)"
    };

    private final List<Product> products;
    private final Product existing;
    private final JTextField[] fields = new JTextField[KEYS.length];
    private final JLabel error = new JLabel(" ");
    private Product result;

    public ProductDialog(Frame owner, List<Product> products, Product existing) {
        super(owner, existing == null ? "Add product" : "Update product", true);
        this.products = List.copyOf(products);
        this.existing = existing;
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(18, 22, 12, 22));

        for (int i = 0; i < KEYS.length; i++) {
            fields[i] = new JTextField(22);
            if (i == 12) fields[i].setToolTipText("Enter an ISO date such as 2027-03-15, or leave blank.");
            if (i == 13) fields[i].setToolTipText(
                    "This product's alert lead time in days. Use 7 for a week or 60 for about two months.");
            addRow(form, i, LABELS[i], fields[i]);
        }
        error.setForeground(new java.awt.Color(180, 40, 45));
        GridBagConstraints errorConstraints = new GridBagConstraints();
        errorConstraints.gridx = 1;
        errorConstraints.gridy = KEYS.length;
        errorConstraints.anchor = GridBagConstraints.WEST;
        form.add(error, errorConstraints);
        if (existing != null) {
            fillExisting();
            fields[0].setEditable(false);
        } else {
            fields[4].setText("0");
            fields[5].setText("units");
            fields[6].setText("0.00");
            fields[7].setText("5");
            fields[10].setText("Uncategorized");
            fields[11].setText("");
            fields[12].setText("");
            fields[13].setText("30");
        }

        JButton save = new JButton(existing == null ? "Add product" : "Save changes");
        JButton cancel = new JButton("Cancel");
        save.addActionListener(event -> saveProduct());
        cancel.addActionListener(event -> dispose());
        JPanel actions = new JPanel();
        actions.add(save);
        actions.add(cancel);
        setLayout(new BorderLayout());
        add(new JScrollPane(form), BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(save);
        setSize(500, 570);
        setLocationRelativeTo(owner);
    }

    private static void addRow(JPanel panel, int row, String name, JTextField field) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(6, 5, 6, 10);
        constraints.gridx = 0;
        constraints.gridy = row;
        constraints.anchor = GridBagConstraints.WEST;
        panel.add(new JLabel(name), constraints);
        constraints.gridx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        panel.add(field, constraints);
    }

    private void fillExisting() {
        fields[0].setText(String.valueOf(existing.getId()));
        fields[1].setText(existing.getName());
        fields[2].setText(existing.getBarcode());
        fields[3].setText(existing.getLocation());
        fields[4].setText(String.valueOf(existing.getQuantity()));
        fields[5].setText(existing.getUnitOfMeasure());
        fields[6].setText(String.valueOf(existing.getPrice()));
        fields[7].setText(String.valueOf(existing.getReorderLevel()));
        fields[8].setText(existing.getSupplierName());
        fields[9].setText(existing.getSupplierContact());
        fields[10].setText(existing.getCategory());
        fields[11].setText(existing.isCostPriceKnown() ? String.valueOf(existing.getCostPrice()) : "");
        fields[12].setText(existing.getExpiryDate() == null ? "" : existing.getExpiryDate().toString());
        fields[13].setText(String.valueOf(existing.getExpiryAlertDays()));
    }

    private void saveProduct() {
        try {
            int id = integer(0);
            int quantity = integer(4);
            double price = Double.parseDouble(fields[6].getText().trim());
            String costText = fields[11].getText().trim();
            double costPrice = costText.isEmpty() ? 0 : Double.parseDouble(costText);
            int reorder = integer(7);
            int expiryAlertDays = integer(13);
            if (id < 1 || quantity < 0 || reorder < 0 || expiryAlertDays < 0
                    || !Double.isFinite(price) || price < 0
                    || !Double.isFinite(costPrice) || costPrice < 0) {
                throw new IllegalArgumentException(
                        "ID must be positive; quantity, reorder level, alert days, and prices cannot be negative.");
            }
            for (int index : new int[] {1, 2, 3, 5, 8, 9, 10}) {
                if (fields[index].getText().isBlank()) {
                    throw new IllegalArgumentException(LABELS[index] + " is required.");
                }
            }
            if (products.stream().anyMatch(product ->
                    product.getId() == id && (existing == null || product.getId() != existing.getId()))) {
                throw new IllegalArgumentException("Product ID already exists.");
            }
            String barcode = fields[2].getText().trim();
            if (!barcode.isBlank() && products.stream().anyMatch(product ->
                    product.getBarcode().equalsIgnoreCase(barcode)
                            && (existing == null || product.getId() != existing.getId()))) {
                throw new IllegalArgumentException("Barcode already exists.");
            }
            LocalDate expiryDate = parseExpiryDate(fields[12].getText());

            Product product = new Product();
            product.setId(id);
            product.setName(fields[1].getText());
            product.setBarcode(barcode);
            product.setLocation(fields[3].getText());
            product.setQuantity(quantity);
            product.setUnitOfMeasure(fields[5].getText());
            product.setPrice(price);
            product.setCostPrice(costPrice);
            product.setCostPriceKnown(!costText.isEmpty());
            product.setReorderLevel(reorder);
            product.setSupplierName(fields[8].getText());
            product.setSupplierContact(fields[9].getText());
            product.setCategory(fields[10].getText());
            product.setExpiryDate(expiryDate);
            product.setExpiryAlertDays(expiryAlertDays);
            result = product;
            dispose();
        } catch (NumberFormatException e) {
            error.setText("Enter valid whole numbers for ID, stock levels, and expiry alert days.");
        } catch (IllegalArgumentException e) {
            error.setText(e.getMessage());
        }
    }

    private int integer(int index) {
        return Integer.parseInt(fields[index].getText().trim());
    }

    private static LocalDate parseExpiryDate(String text) {
        if (text.isBlank()) return null;
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Expiry date must use YYYY-MM-DD, or be left blank.");
        }
    }

    public Product showDialog() {
        setVisible(true);
        return result;
    }
}
