package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Dimension;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import model.PaymentMethod;
import model.Product;
import model.SaleLine;
import service.InventoryService;

/** Scanner-friendly cashier cart; checkout rules remain in the inventory service. */
public class PointOfSalePanel extends JPanel {
    public record ScanRequest(String barcode, int quantity) { }
    public record CheckoutRequest(List<SaleLine> lines, PaymentMethod paymentMethod,
            double amountTendered) {
        public CheckoutRequest {
            lines = List.copyOf(lines);
        }
    }

    List<Product> matchingBarcodes(String text) {
        String query = text == null ? "" : text.trim().toLowerCase(java.util.Locale.ROOT);
        return products.stream()
                .filter(item -> item.getBarcode() != null
                        && item.getBarcode().toLowerCase(java.util.Locale.ROOT).contains(query))
                .filter(item -> selectedLocation() == null
                        || item.getLocation().equalsIgnoreCase(selectedLocation()))
                .sorted(java.util.Comparator.comparing(Product::getBarcode,
                        String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private final JComboBox<String> location = new JComboBox<>();
    private final JLabel locationLabel = new JLabel("Branch / location");
    private final JTextField barcode = new JTextField(22);
    private final DefaultListModel<Product> suggestionsModel = new DefaultListModel<>();
    private final JList<Product> suggestions = new JList<>(suggestionsModel);
    private final JPopupMenu suggestionsPopup = new JPopupMenu();
    private final JScrollPane suggestionsScroll = new JScrollPane(suggestions);
    private final JTextField quantity = new JTextField("1", 5);
    private final JComboBox<PaymentMethod> payment = new JComboBox<>(PaymentMethod.values());
    private final JTextField amountTendered = new JTextField(12);
    private final JLabel total = new JLabel("Total: UGX 0.00");
    private final JLabel message = new JLabel("Scan or enter a barcode, then press Enter.");
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[] {"ID", "Product", "Barcode", "Quantity", "Unit price", "Line total"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable cartTable = new JTable(tableModel);
    private final Map<Integer, Integer> cart = new LinkedHashMap<>();
    private List<Product> products = List.of();
    private List<Product> allProducts = List.of();
    private boolean canViewAllBranches = true;
    private boolean barcodeSuggestionsRequested;
    private String assignedBranch;
    private Consumer<ScanRequest> scanHandler = ignored -> { };
    private Consumer<CheckoutRequest> checkoutHandler = ignored -> { };

    public PointOfSalePanel() {
        super(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        JPanel controls = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.anchor = GridBagConstraints.WEST;
        addField(controls, c, 0, locationLabel, location);
        addField(controls, c, 1, new JLabel("Barcode (scanner input)"), barcode);
        addField(controls, c, 2, new JLabel("Quantity"), quantity);
        JButton add = new JButton("Add to cart");
        c.gridx = 2;
        c.gridy = 1;
        c.anchor = GridBagConstraints.WEST;
        controls.add(add, c);

        JPanel paymentBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        paymentBar.add(new JLabel("Payment method"));
        paymentBar.add(payment);
        paymentBar.add(new JLabel("Amount paid (cash)"));
        paymentBar.add(amountTendered);
        JButton complete = new JButton("Complete sale");
        complete.setToolTipText("Save the sale, update stock, and create an itemized receipt");
        paymentBar.add(complete);
        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.NORTH);
        top.add(paymentBar, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        cartTable.setRowHeight(28);
        cartTable.setFillsViewportHeight(true);
        JPanel cartContent = new JPanel(new BorderLayout(6, 6));
        cartContent.add(new JScrollPane(cartTable), BorderLayout.CENTER);
        JPanel cartActions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton remove = new JButton("Remove selected");
        JButton clear = new JButton("Clear cart");
        remove.addActionListener(event -> removeSelectedProduct());
        clear.addActionListener(event -> clearCart());
        cartActions.add(remove);
        cartActions.add(clear);
        cartContent.add(cartActions, BorderLayout.SOUTH);
        add(cartContent, BorderLayout.CENTER);
        JPanel footer = new JPanel(new BorderLayout(8, 8));
        total.setFont(total.getFont().deriveFont(java.awt.Font.BOLD, 18f));
        message.setForeground(new java.awt.Color(88, 101, 120));
        footer.add(message, BorderLayout.CENTER);
        footer.add(total, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        barcode.addActionListener(event -> requestAdd());
        add.addActionListener(event -> requestAdd());
        complete.addActionListener(event -> requestCheckout());
        payment.addActionListener(event -> updatePaymentFields());
        location.addActionListener(event -> barcode.requestFocusInWindow());
        suggestions.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        suggestions.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                Product item = (Product) value;
                String label = item.getBarcode() + "  ·  " + item.getName()
                        + "  ·  " + item.getQuantity() + " " + item.getUnitOfMeasure();
                return super.getListCellRendererComponent(list, label, index, selected, focus);
            }
        });
        suggestions.setFixedCellHeight(26);
        suggestionsPopup.add(suggestionsScroll);
        suggestions.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 1) {
                    int row = suggestions.locationToIndex(event.getPoint());
                    if (row >= 0) suggestions.setSelectedIndex(row);
                    selectSuggestion();
                }
            }
        });
        suggestions.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER) selectSuggestion();
                if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    suggestionsPopup.setVisible(false);
                    barcode.requestFocusInWindow();
                }
            }
        });
        barcode.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent event) { refreshSuggestions(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent event) { refreshSuggestions(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent event) { refreshSuggestions(); }
        });
        barcode.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                showBarcodeSuggestions();
            }
        });
        barcode.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_DOWN && !suggestionsModel.isEmpty()) {
                    suggestions.setSelectedIndex(0);
                    suggestions.requestFocusInWindow();
                    event.consume();
                } else if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    suggestionsPopup.setVisible(false);
                }
            }
        });
        updatePaymentFields();
    }

    private static void addField(JPanel panel, GridBagConstraints c, int row,
            JLabel label, java.awt.Component field) {
        c.gridx = 0;
        c.gridy = row;
        panel.add(label, c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        panel.add(field, c);
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
    }

    private void updatePaymentFields() {
        amountTendered.setEnabled(payment.getSelectedItem() == PaymentMethod.CASH);
        if (payment.getSelectedItem() != PaymentMethod.CASH) amountTendered.setText("");
    }

    private void requestAdd() {
        try {
            int amount = Integer.parseInt(quantity.getText().trim());
            if (amount < 1) throw new NumberFormatException();
            String inputBarcode = barcode.getText().trim();
            String enteredBarcode = inputBarcode;
            boolean exactMatch = products.stream().anyMatch(item ->
                    item.getBarcode().equalsIgnoreCase(inputBarcode)
                            && (selectedLocation() == null
                            || item.getLocation().equalsIgnoreCase(selectedLocation())));
            if (!exactMatch) {
                List<Product> matches = matchingBarcodes(enteredBarcode);
                if (matches.size() == 1) {
                    barcode.setText(matches.get(0).getBarcode());
                    enteredBarcode = matches.get(0).getBarcode();
                } else if (!matches.isEmpty()) {
                    suggestions.setSelectedIndex(0);
                    setMessage("Choose the matching barcode from the dropdown, or keep scanning the full code.");
                    return;
                }
            }
            suggestionsPopup.setVisible(false);
            scanHandler.accept(new ScanRequest(enteredBarcode, amount));
        } catch (NumberFormatException e) {
            setMessage("Enter a quantity that is a positive whole number.");
        }
    }

    private void requestCheckout() {
        if (cart.isEmpty()) {
            setMessage("Add at least one product before completing the sale.");
            return;
        }
        try {
            PaymentMethod selectedPayment = (PaymentMethod) payment.getSelectedItem();
            double tendered = selectedPayment == PaymentMethod.CASH
                    ? Double.parseDouble(amountTendered.getText().trim()) : 0;
            if (!Double.isFinite(tendered) || tendered < 0) throw new NumberFormatException();
            List<SaleLine> lines = cart.entrySet().stream()
                    .map(entry -> new SaleLine(entry.getKey(), entry.getValue())).toList();
            checkoutHandler.accept(new CheckoutRequest(lines, selectedPayment, tendered));
        } catch (NumberFormatException e) {
            setMessage("Enter a valid cash amount paid.");
        }
    }

    public void addProduct(Product product, int amount) {
        if (product == null || amount < 1) {
            setMessage("Product or quantity is invalid.");
            return;
        }
        Product current = products.stream().filter(item -> item.getId() == product.getId()).findFirst()
                .orElse(null);
        long requested = (long) cart.getOrDefault(product.getId(), 0) + amount;
        if (current == null || requested > current.getQuantity()) {
            setMessage("Not enough stock available for " + product.getName() + ".");
            return;
        }
        cart.put(product.getId(), (int) requested);
        updateCartControls();
        barcode.setText("");
        quantity.setText("1");
        setMessage(product.getName() + " added to the cart.");
        renderCart();
        barcode.requestFocusInWindow();
    }

    public void setProducts(List<Product> products) {
        allProducts = List.copyOf(products);
        this.products = visibleProducts();
        refreshLocations();
        updateCartControls();
        refreshSuggestions();
    }

    private List<Product> visibleProducts() {
        return canViewAllBranches ? allProducts : allProducts.stream()
                .filter(item -> item.getLocation().equalsIgnoreCase(
                        assignedBranch == null ? "" : assignedBranch)).toList();
    }

    private void refreshLocations() {
        String selected = (String) location.getSelectedItem();
        java.util.TreeSet<String> locations = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        this.products.stream().map(Product::getLocation).filter(value -> value != null && !value.isBlank())
                .forEach(locations::add);
        location.removeAllItems();
        locations.forEach(location::addItem);
        if (!canViewAllBranches && assignedBranch != null && !assignedBranch.isBlank()
                && location.getItemCount() == 0) {
            location.addItem(assignedBranch);
        }
        if (selected != null) location.setSelectedItem(selected);
        if (location.getSelectedIndex() < 0 && location.getItemCount() > 0) location.setSelectedIndex(0);
    }

    private void renderCart() {
        tableModel.setRowCount(0);
        double sum = 0;
        for (var entry : cart.entrySet()) {
            Product product = products.stream().filter(item -> item.getId() == entry.getKey())
                    .findFirst().orElse(null);
            if (product == null) continue;
            double lineTotal = product.getPrice() * entry.getValue();
            sum += lineTotal;
            tableModel.addRow(new Object[] {product.getId(), product.getName(), product.getBarcode(),
                    entry.getValue() + " " + product.getUnitOfMeasure(),
                    InventoryService.displayMoney(product.getPrice()),
                    InventoryService.displayMoney(lineTotal)});
        }
        total.setText("Total: UGX " + InventoryService.displayMoney(sum));
    }

    public void clearCart() {
        cart.clear();
        updateCartControls();
        renderCart();
        barcode.setText("");
        quantity.setText("1");
        amountTendered.setText("");
        setMessage("Sale completed. Ready for the next customer.");
    }

    private void removeSelectedProduct() {
        int selectedRow = cartTable.getSelectedRow();
        if (selectedRow < 0) {
            setMessage("Select a cart item to remove.");
            return;
        }
        int modelRow = cartTable.convertRowIndexToModel(selectedRow);
        int productId = ((Number) tableModel.getValueAt(modelRow, 0)).intValue();
        cart.remove(productId);
        updateCartControls();
        renderCart();
        setMessage("Selected item removed from the cart.");
    }

    private void updateCartControls() {
        location.setEnabled(cart.isEmpty());
    }

    private void refreshSuggestions() {
        String query = barcode.getText().trim().toLowerCase(java.util.Locale.ROOT);
        suggestionsModel.clear();
        if (!barcodeSuggestionsRequested) {
            suggestionsPopup.setVisible(false);
            return;
        }
        matchingBarcodes(query).forEach(suggestionsModel::addElement);
        if (suggestionsModel.isEmpty()) {
            suggestionsPopup.setVisible(false);
            return;
        }
        int rows = Math.min(8, suggestionsModel.size());
        suggestions.setVisibleRowCount(rows);
        suggestions.setSelectedIndex(-1);
        suggestionsScroll.setPreferredSize(new Dimension(
                Math.max(barcode.getWidth(), barcode.getPreferredSize().width),
                rows * suggestions.getFixedCellHeight() + 4));
        if (barcode.isShowing()) {
            suggestionsPopup.show(barcode, 0, barcode.getHeight());
        }
    }

    private void showBarcodeSuggestions() {
        barcodeSuggestionsRequested = true;
        refreshSuggestions();
    }

    private void selectSuggestion() {
        Product selected = suggestions.getSelectedValue();
        if (selected == null && suggestionsModel.size() == 1) selected = suggestionsModel.get(0);
        if (selected == null) {
            setMessage("Select one barcode from the matching list.");
            return;
        }
        barcodeSuggestionsRequested = false;
        suggestionsPopup.setVisible(false);
        barcode.setText(selected.getBarcode());
        quantity.requestFocusInWindow();
        quantity.selectAll();
        setMessage("Barcode selected. Enter the quantity, then choose Add to cart.");
    }

    public String selectedLocation() {
        return (String) location.getSelectedItem();
    }

    public void setBranchAccess(boolean canViewAllBranches, String assignedBranch) {
        this.canViewAllBranches = canViewAllBranches;
        this.assignedBranch = assignedBranch;
        locationLabel.setVisible(canViewAllBranches);
        location.setVisible(canViewAllBranches);
        if (!canViewAllBranches) {
            location.removeAllItems();
        }
        this.products = visibleProducts();
        refreshLocations();
        updateCartControls();
        refreshSuggestions();
    }

    public void setMessage(String value) {
        message.setText(value);
    }

    JTextField barcodeField() { return barcode; }
    JTextField quantityField() { return quantity; }
    JList<Product> barcodeSuggestions() { return suggestions; }
    void chooseSelectedBarcode() { selectSuggestion(); }

    public void focusScanner() {
        javax.swing.SwingUtilities.invokeLater(barcode::requestFocusInWindow);
    }

    public void setScanHandler(Consumer<ScanRequest> handler) {
        scanHandler = handler == null ? ignored -> { } : handler;
    }

    public void setCheckoutHandler(Consumer<CheckoutRequest> handler) {
        checkoutHandler = handler == null ? ignored -> { } : handler;
    }
}
