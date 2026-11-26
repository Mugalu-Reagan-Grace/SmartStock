package ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import model.Product;
import model.StockTransaction;
import service.InventoryService;
import service.InventorySummary;

/** Simple overview based on product, location, and low-stock data. */
public class DashboardPanel extends JPanel {
    private final JLabel products = new JLabel("0");
    private final JLabel stockedProducts = new JLabel("0");
    private final JLabel valuation = new JLabel("0.00");
    private final JLabel lowStock = new JLabel("0");
    private final JButton alert = new JButton(" ");
    private final JButton expiryAlert = new JButton(" ");
    private final LocationChart locationChart = new LocationChart();
    private final JList<String> latestActivity = new JList<>();

    public DashboardPanel() {
        super(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        JPanel alerts = new JPanel(new java.awt.GridLayout(0, 1, 0, 6));
        styleAlert(alert, "Show products that need reordering");
        styleAlert(expiryAlert, "Show expired and nearly expiring products");
        alerts.add(alert);
        alerts.add(expiryAlert);
        add(alerts, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(0, 16));
        JPanel cards = new JPanel(new java.awt.GridLayout(1, 4, 12, 0));
        cards.add(card("TOTAL PRODUCTS", products, new Color(65, 105, 225)));
        cards.add(card("IN-STOCK PRODUCTS", stockedProducts, new Color(36, 155, 110)));
        cards.add(card("STOCK VALUE (UGX)", valuation, new Color(49, 125, 170)));
        cards.add(card("LOW-STOCK ITEMS", lowStock, new Color(219, 148, 42)));
        body.add(cards, BorderLayout.NORTH);

        JPanel lower = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
        lower.add(titled("Stock by location", locationChart));
        latestActivity.setVisibleRowCount(10);
        lower.add(titled("Recent stock activity", new JScrollPane(latestActivity)));
        body.add(lower, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    private static void styleAlert(JButton button, String tooltip) {
        button.setOpaque(true);
        button.setHorizontalAlignment(JLabel.LEFT);
        button.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        button.setFocusPainted(false);
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        button.setToolTipText(tooltip);
    }

    private static JPanel card(String title, JLabel value, Color accent) {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
                new Color(228, 232, 238)), BorderFactory.createEmptyBorder(15, 17, 15, 17)));
        JLabel heading = new JLabel(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 11f));
        value.setFont(value.getFont().deriveFont(Font.BOLD, 24f));
        value.setForeground(accent);
        panel.add(heading, BorderLayout.NORTH);
        panel.add(value, BorderLayout.CENTER);
        return panel;
    }

    private static JPanel titled(String title, java.awt.Component content) {
        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(
                new Color(228, 232, 238)), BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        panel.add(new JLabel(title), BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    public void setData(List<Product> inventory, List<StockTransaction> transactions,
            InventoryService service) {
        setData(inventory, transactions, service.summarize(inventory, transactions));
    }

    public void setData(List<Product> inventory, List<StockTransaction> transactions,
            InventorySummary summary) {
        products.setText(Integer.toString(summary.productCount()));
        stockedProducts.setText(Long.toString(summary.stockedProductCount()));
        valuation.setText(InventoryService.displayMoney(summary.totalStockValue()));
        List<Product> low = summary.lowStockProducts();
        lowStock.setText(Integer.toString(low.size()));
        alert.setEnabled(!low.isEmpty());
        if (low.isEmpty()) {
            alert.setText("  No products are at or below their reorder levels.");
            alert.setForeground(new Color(30, 120, 83));
            alert.setBackground(new Color(226, 246, 237));
        } else {
            alert.setText("  Reorder alert: " + low.size() + " product(s) need attention.");
            alert.setForeground(new Color(143, 88, 8));
            alert.setBackground(new Color(255, 246, 222));
        }
        List<Product> expiryAlerts = inventory.stream()
                .filter(product -> product.isExpiryAlertDue(LocalDate.now())).toList();
        long expiredCount = expiryAlerts.stream().filter(product -> product.isExpired(LocalDate.now())).count();
        expiryAlert.setEnabled(!expiryAlerts.isEmpty());
        if (expiryAlerts.isEmpty()) {
            expiryAlert.setText("  No products are expired or within their expiry alert period.");
            expiryAlert.setForeground(new Color(30, 120, 83));
            expiryAlert.setBackground(new Color(226, 246, 237));
        } else {
            expiryAlert.setText("  Expiry alert: " + expiryAlerts.size() + " item(s) need attention"
                    + (expiredCount == 0 ? "." : " (" + expiredCount + " expired)."));
            expiryAlert.setForeground(expiredCount == 0
                    ? new Color(143, 88, 8) : new Color(150, 35, 44));
            expiryAlert.setBackground(expiredCount == 0
                    ? new Color(255, 246, 222) : new Color(253, 232, 234));
        }
        locationChart.setData(summary.stockByLocation());
        List<String> activity = new ArrayList<>();
        for (StockTransaction tx : transactions.stream().limit(10).toList()) {
            activity.add(tx.timestamp().toLocalDate() + "  " + tx.action() + "  "
                    + tx.productName() + "  (" + tx.quantity() + " " + tx.unitOfMeasure() + ")");
        }
        if (activity.isEmpty()) {
            activity.add("No stock transactions have been recorded.");
        }
        latestActivity.setListData(activity.toArray(String[]::new));
    }

    public void setLowStockAlertAction(Runnable action) {
        alert.addActionListener(event -> action.run());
    }

    public void setExpiryAlertAction(Runnable action) {
        expiryAlert.addActionListener(event -> action.run());
    }

    JButton lowStockAlertButton() {
        return alert;
    }

    JButton expiryAlertButton() {
        return expiryAlert;
    }

    private static final class LocationChart extends JPanel {
        private Map<String, Long> locations = Map.of();

        LocationChart() {
            setPreferredSize(new Dimension(400, 270));
        }

        void setData(Map<String, Long> stock) {
            locations = Map.copyOf(stock);
            repaint();
        }

        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            super.paintComponent(graphics);
            java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int left = 115;
            int top = 18;
            int gap = Math.max(28, Math.min(42, (getHeight() - top - 12) / Math.max(1, locations.size())));
            long largest = locations.values().stream().mapToLong(Long::longValue).max().orElse(1);
            int index = 0;
            for (Map.Entry<String, Long> entry : locations.entrySet()) {
                int y = top + index * gap;
                String name = entry.getKey().length() > 15
                        ? entry.getKey().substring(0, 14) + "…" : entry.getKey();
                g.setColor(javax.swing.UIManager.getColor("Label.foreground"));
                g.drawString(name, 5, y + 15);
                int width = (int) ((getWidth() - left - 65) * entry.getValue() / (double) largest);
                g.setColor(new Color(65, 105, 225));
                g.fillRoundRect(left, y, Math.max(width, 2), 21, 7, 7);
                g.setColor(javax.swing.UIManager.getColor("Label.foreground"));
                g.drawString(Long.toString(entry.getValue()), left + width + 8, y + 15);
                index++;
            }
            if (locations.isEmpty()) {
                g.setColor(javax.swing.UIManager.getColor("Label.disabledForeground"));
                g.drawString("Add products to see location totals.", 16, getHeight() / 2);
            }
            g.dispose();
        }
    }
}
