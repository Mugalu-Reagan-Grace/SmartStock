package ui;

import java.awt.BorderLayout;
import java.awt.BasicStroke;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.Icon;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.KeyStroke;
import javax.swing.filechooser.FileNameExtensionFilter;
import model.Product;
import model.PaymentMethod;
import model.SaleReceipt;
import model.AppPermission;
import model.UserRole;
import model.PurchaseRecord;
import model.StockTransaction;
import model.AppUser;
import model.CatalogEntry;
import model.SaleLine;
import repository.SqliteProductRepository;
import service.AuthenticationService;
import service.BackupService;
import service.CatalogService;
import service.InventorySummary;
import service.RolePermissionService;
import service.ExportFormat;
import service.ExportFileNames;
import service.InventoryService;
import service.ReportFilter;
import service.ReportType;
import service.TabularData;
import service.TabularExportService;

/** Navigation and screen coordination for the SmartStock Swing application. */
public class SmartStockFrame extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(SmartStockFrame.class.getName());
    private static final String DASHBOARD = "Dashboard";
    private static final String INVENTORY = "Inventory";
    private static final String HISTORY = "Stock & Purchase History";
    private static final String REPORTS = "Reports";
    private static final String SALES_PROFIT = "Sales & Profit";
    private static final String SUPPLIERS = "Suppliers";
    private static final String CATEGORIES = "Categories";
    private static final String SETTINGS = "Settings";
    private static final String MONEY_COLLECTED = "Money Collected";
    private static final String STAFF_DIRECTORY = "Staff Directory";
    private static final String POINT_OF_SALE = "Point of Sale";
    private static final Color SIDEBAR_COLOR = new Color(24, 35, 54);
    private static final Color SIDEBAR_HOVER = new Color(39, 55, 79);
    private static final Color SIDEBAR_ACTIVE = new Color(48, 69, 99);
    private static final Color ACCENT_COLOR = new Color(113, 160, 255);

    private final InventoryService inventory;
    private final SqliteProductRepository repository;
    private final AuthenticationService authentication;
    private final AppUser signedInUser;
    private final Runnable signOutAction;
    private final CatalogService catalogs;
    private final BackupService backups;
    private final RolePermissionService rolePermissions;
    private final java.util.Set<String> assignedPermissions;
    private final TabularExportService tabularExport = new TabularExportService();
    private final AtomicLong reportRequestSequence = new AtomicLong();
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final JLabel pageTitle = new JLabel(DASHBOARD);
    private final JLabel pageSubtitle = new JLabel("Your inventory at a glance");
    private final JLabel status = new JLabel("Ready");
    private final JButton signOutButton = new JButton("Sign out");
    private JPanel sidebarPanel;
    private final Map<String, JButton> navigationButtons = new LinkedHashMap<>();
    private JPanel sidebarFooter;
    private final DashboardPanel dashboard = new DashboardPanel();
    private final InventoryPanel inventoryPanel = new InventoryPanel();
    private final PointOfSalePanel pointOfSalePanel = new PointOfSalePanel();
    private final MovementPanel historyPanel = new MovementPanel();
    private final ReportsPanel reportsPanel = new ReportsPanel();
    private final SalesProfitPanel salesProfitPanel = new SalesProfitPanel();
    private final CatalogPanel supplierPanel = new CatalogPanel("Supplier");
    private final CatalogPanel categoryPanel = new CatalogPanel("Category");
    private final MoneyCollectedPanel moneyCollectedPanel = new MoneyCollectedPanel();
    private final StaffDirectoryPanel staffDirectoryPanel = new StaffDirectoryPanel();
    private final SettingsPanel settingsPanel;
    private List<Product> products = List.of();
    private List<CatalogEntry> supplierEntries = List.of();
    private List<CatalogEntry> categoryEntries = List.of();
    private String currentPage = DASHBOARD;

    public SmartStockFrame(InventoryService inventory, SqliteProductRepository repository,
            AuthenticationService authentication, AppUser signedInUser, Runnable signOutAction) {
        super("SmartStock | Inventory Management");
        this.inventory = signedInUser.role() == UserRole.ADMIN
                ? inventory : inventory.scopedTo(signedInUser.branch());
        this.repository = repository;
        this.authentication = authentication;
        this.signedInUser = signedInUser;
        this.signOutAction = signOutAction;
        catalogs = new CatalogService(repository);
        backups = new BackupService(repository);
        rolePermissions = new RolePermissionService(repository);
        assignedPermissions = signedInUser.role() == UserRole.ADMIN
                ? java.util.Set.of()
                : rolePermissions.permissions(signedInUser.role());
        boolean administrator = signedInUser.role() == UserRole.ADMIN;
        settingsPanel = new SettingsPanel(administrator && hasPermission(AppPermission.MANAGE_BACKUPS),
                hasPermission(AppPermission.MANAGE_USERS), administrator,
                administrator && hasPermission(AppPermission.MANAGE_PERMISSIONS),
                administrator || signedInUser.role() == UserRole.HR);
        pointOfSalePanel.setBranchAccess(administrator, signedInUser.branch());
        salesProfitPanel.setBranchAccess(administrator, signedInUser.branch());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1000, 650));
        setSize(1280, 790);
        setLocationByPlatform(true);

        add(buildNavigation(), BorderLayout.WEST);
        JPanel content = new JPanel(new BorderLayout());
        content.add(buildHeader(), BorderLayout.NORTH);
        cards.add(dashboard, DASHBOARD);
        cards.add(inventoryPanel, INVENTORY);
        cards.add(pointOfSalePanel, POINT_OF_SALE);
        cards.add(historyPanel, HISTORY);
        cards.add(reportsPanel, REPORTS);
        cards.add(salesProfitPanel, SALES_PROFIT);
        cards.add(supplierPanel, SUPPLIERS);
        cards.add(categoryPanel, CATEGORIES);
        cards.add(moneyCollectedPanel, MONEY_COLLECTED);
        cards.add(staffDirectoryPanel, STAFF_DIRECTORY);
        cards.add(settingsPanel, SETTINGS);
        for (var definition : rolePermissions.definitions()) {
            if (!definition.builtIn() && hasPermission(definition.key())) {
                cards.add(new CustomPermissionPanel(definition), definition.key());
            }
        }
        content.add(cards, BorderLayout.CENTER);
        content.add(buildStatusBar(), BorderLayout.SOUTH);
        add(content, BorderLayout.CENTER);
        applyNavigationTheme();
        connectActions();
        installShortcuts();
        String initialPage = hasPermission(AppPermission.VIEW_DASHBOARD) ? DASHBOARD
                : hasPermission(AppPermission.RECORD_SALE) ? POINT_OF_SALE : INVENTORY;
        showPage(initialPage);
        refreshData();
    }

    private JPanel buildNavigation() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebarPanel = sidebar;
        sidebar.setBackground(navigationBackground());
        sidebar.setPreferredSize(new Dimension(250, 650));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, navigationBorder()));

        JPanel navigation = new JPanel();
        navigation.setBackground(navigationBackground());
        navigation.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        navigation.setLayout(new javax.swing.BoxLayout(navigation, javax.swing.BoxLayout.Y_AXIS));

        JPanel brand = new JPanel();
        brand.setBackground(navigationBackground());
        brand.setBorder(BorderFactory.createEmptyBorder(24, 20, 24, 16));
        brand.setLayout(new javax.swing.BoxLayout(brand, javax.swing.BoxLayout.Y_AXIS));
        JLabel brandName = new JLabel("SmartStock");
        brandName.setAlignmentX(Component.LEFT_ALIGNMENT);
        brandName.setForeground(navigationForeground());
        brandName.setFont(brandName.getFont().deriveFont(java.awt.Font.BOLD, 22f));
        JLabel brandSubtitle = new JLabel("INVENTORY MANAGEMENT");
        brandSubtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        brandSubtitle.setForeground(navigationMutedForeground());
        brandSubtitle.setFont(brandSubtitle.getFont().deriveFont(java.awt.Font.BOLD, 9.5f));
        brandSubtitle.setBorder(BorderFactory.createEmptyBorder(5, 1, 0, 0));
        brand.add(brandName);
        brand.add(brandSubtitle);

        JLabel section = new JLabel("WORKSPACE");
        section.setForeground(navigationMutedForeground());
        section.setFont(section.getFont().deriveFont(java.awt.Font.BOLD, 10f));
        section.setBorder(BorderFactory.createEmptyBorder(0, 14, 10, 0));
        navigation.add(section);

        List<String> pages = new java.util.ArrayList<>();
        addPageIfAllowed(pages, DASHBOARD, AppPermission.VIEW_DASHBOARD);
        addPageIfAllowed(pages, INVENTORY, AppPermission.VIEW_INVENTORY);
        addPageIfAllowed(pages, POINT_OF_SALE, AppPermission.RECORD_SALE);
        addPageIfAllowed(pages, HISTORY, AppPermission.VIEW_HISTORY);
        addPageIfAllowed(pages, REPORTS, AppPermission.VIEW_REPORTS);
        addPageIfAllowed(pages, SALES_PROFIT, AppPermission.VIEW_REPORTS);
        addPageIfAllowed(pages, SUPPLIERS, AppPermission.MANAGE_CATALOGS);
        addPageIfAllowed(pages, CATEGORIES, AppPermission.MANAGE_CATALOGS);
        addPageIfAllowed(pages, MONEY_COLLECTED, AppPermission.VIEW_MONEY_COLLECTED);
        addPageIfAllowed(pages, STAFF_DIRECTORY, AppPermission.MANAGE_HR);
        rolePermissions.definitions().stream()
                .filter(definition -> !definition.builtIn() && hasPermission(definition.key()))
                .map(model.PermissionDefinition::key).forEach(pages::add);
        pages.add(SETTINGS);
        for (String page : pages) {
            String label = navigationLabel(page);
            JButton button = new NavigationButton(page, label, iconFor(page));
            button.setAlignmentX(Component.LEFT_ALIGNMENT);
            button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
            button.setPreferredSize(new Dimension(220, 48));
            button.setToolTipText(page);
            button.addActionListener(event -> showPage(page));
            navigationButtons.put(page, button);
            navigation.add(button);
            navigation.add(javax.swing.Box.createVerticalStrut(5));
        }

        JPanel footer = new JPanel();
        sidebarFooter = footer;
        footer.setBackground(navigationBackground());
        footer.setLayout(new javax.swing.BoxLayout(footer, javax.swing.BoxLayout.Y_AXIS));
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, navigationBorder()),
                BorderFactory.createEmptyBorder(14, 20, 18, 12)));
        JLabel storageTitle = new JLabel("LOCAL DATA");
        storageTitle.setForeground(navigationMutedForeground());
        storageTitle.setFont(storageTitle.getFont().deriveFont(java.awt.Font.BOLD, 9.5f));
        String branchDescription = signedInUser.role() == UserRole.ADMIN
                ? "All branches" : signedInUser.branch();
        JLabel storageDescription = new JLabel(signedInUser.username() + " · "
                + signedInUser.role().displayName() + " · " + branchDescription);
        storageDescription.setForeground(navigationForeground());
        storageDescription.setFont(storageDescription.getFont().deriveFont(11f));
        storageDescription.setBorder(BorderFactory.createEmptyBorder(5, 0, 0, 0));
        footer.add(storageTitle);
        footer.add(storageDescription);
        signOutButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        signOutButton.setToolTipText("Sign out of the current SmartStock account");
        signOutButton.addActionListener(event -> signOut());
        footer.add(javax.swing.Box.createVerticalStrut(10));
        footer.add(signOutButton);

        sidebar.add(brand, BorderLayout.NORTH);
        sidebar.add(navigation, BorderLayout.CENTER);
        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private void addPageIfAllowed(List<String> pages, String page, AppPermission permission) {
        if (hasPermission(permission)) pages.add(page);
    }

    private String navigationLabel(String page) {
        if (page.equals(HISTORY)) return "Stock & Purchases";
        if (page.startsWith("CUSTOM_")) {
            return rolePermissions.definitions().stream()
                    .filter(definition -> definition.key().equals(page))
                    .map(model.PermissionDefinition::name).findFirst().orElse(page);
        }
        return page;
    }

    private boolean hasPermission(AppPermission permission) {
        return hasPermission(permission.key());
    }

    private boolean hasPermission(String permission) {
        return signedInUser.role() == UserRole.ADMIN || assignedPermissions.contains(permission);
    }

    void applyNavigationTheme() {
        if (sidebarPanel == null) return;
        Color background = navigationBackground();
        Color foreground = navigationForeground();
        applySidebarColors(sidebarPanel, background, foreground);
        sidebarPanel.setBorder(BorderFactory.createMatteBorder(
                0, 0, 0, 1, navigationBorder()));
        if (sidebarFooter != null) {
            sidebarFooter.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(1, 0, 0, 0, navigationBorder()),
                    BorderFactory.createEmptyBorder(14, 20, 18, 12)));
        }
        for (JButton button : navigationButtons.values()) {
            button.repaint();
        }
    }

    private static void applySidebarColors(Component component, Color background, Color foreground) {
        if (component instanceof JPanel panel) panel.setBackground(background);
        if (component instanceof JLabel label) label.setForeground(foreground);
        if (component instanceof JButton button && !(button instanceof NavigationButton)) {
            button.setForeground(foreground);
        }
        if (component instanceof java.awt.Container container) {
            for (Component child : container.getComponents()) {
                applySidebarColors(child, background, foreground);
            }
        }
    }

    private static Color navigationBackground() {
        return ThemeManager.isDark() ? SIDEBAR_COLOR : new Color(245, 248, 252);
    }

    private static Color navigationHover() {
        return ThemeManager.isDark() ? SIDEBAR_HOVER : new Color(232, 239, 249);
    }

    private static Color navigationActive() {
        return ThemeManager.isDark() ? SIDEBAR_ACTIVE : new Color(220, 232, 250);
    }

    private static Color navigationForeground() {
        return ThemeManager.isDark() ? new Color(224, 232, 243) : new Color(35, 49, 69);
    }

    private static Color navigationMutedForeground() {
        return ThemeManager.isDark() ? new Color(169, 185, 207) : new Color(103, 119, 140);
    }

    private static Color navigationBorder() {
        return ThemeManager.isDark() ? new Color(55, 70, 91) : new Color(220, 227, 236);
    }

    private static String iconFor(String page) {
        return switch (page) {
            case DASHBOARD -> "dashboard";
            case INVENTORY -> "inventory";
            case HISTORY -> "history";
            case SALES_PROFIT -> "reports";
            default -> "reports";
        };
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(226, 231, 238)),
                BorderFactory.createEmptyBorder(15, 26, 13, 22)));
        JPanel titleBlock = new JPanel();
        titleBlock.setOpaque(false);
        titleBlock.setLayout(new javax.swing.BoxLayout(titleBlock, javax.swing.BoxLayout.Y_AXIS));
        pageTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        pageTitle.setFont(pageTitle.getFont().deriveFont(java.awt.Font.BOLD, 23f));
        pageSubtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        pageSubtitle.setFont(pageSubtitle.getFont().deriveFont(12.5f));
        pageSubtitle.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 0));
        titleBlock.add(pageTitle);
        titleBlock.add(pageSubtitle);
        header.add(titleBlock, BorderLayout.WEST);
        return header;
    }

    private JPanel buildStatusBar() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(
                1, 0, 0, 0, new Color(230, 234, 239)),
                BorderFactory.createEmptyBorder(7, 16, 7, 16)));
        panel.add(status, BorderLayout.WEST);
        JLabel storage = new JLabel("Saved to local SQLite database");
        panel.add(storage, BorderLayout.EAST);
        return panel;
    }

    private void connectActions() {
        UserRole role = signedInUser.role();
        inventoryPanel.addButton().setEnabled(hasPermission(AppPermission.ADD_PRODUCT));
        inventoryPanel.editButton().setEnabled(hasPermission(AppPermission.EDIT_PRODUCT));
        inventoryPanel.deleteButton().setEnabled(hasPermission(AppPermission.DELETE_PRODUCT));
        inventoryPanel.restockButton().setEnabled(hasPermission(AppPermission.RESTOCK));
        inventoryPanel.sellButton().setEnabled(hasPermission(AppPermission.RECORD_SALE));
        inventoryPanel.addButton().addActionListener(event -> addProduct());
        inventoryPanel.editButton().addActionListener(event -> editProduct());
        inventoryPanel.deleteButton().addActionListener(event -> deleteProduct());
        inventoryPanel.restockButton().addActionListener(event -> restockProduct());
        inventoryPanel.sellButton().addActionListener(event -> sellProduct());
        pointOfSalePanel.setScanHandler(request -> {
            Product product = products.stream()
                    .filter(item -> item.getBarcode().equalsIgnoreCase(request.barcode()))
                    .findFirst().orElse(null);
            if (product == null) {
                pointOfSalePanel.setMessage("No product was found for barcode " + request.barcode() + ".");
            } else if (!product.getLocation().equals(pointOfSalePanel.selectedLocation())) {
                pointOfSalePanel.setMessage("That barcode belongs to a different branch.");
            } else {
                pointOfSalePanel.addProduct(product, request.quantity());
            }
        });
        pointOfSalePanel.setCheckoutHandler(this::completePointOfSale);
        inventoryPanel.setExportHandler(this::exportTable);
        historyPanel.refreshButton().addActionListener(event -> refreshData());
        reportsPanel.exportButton().addActionListener(event -> exportSelectedReport());
        reportsPanel.setReportRequestHandler(this::previewSelectedReport);
        salesProfitPanel.setHandlers(this::previewSalesProfit, this::exportSalesProfit);
        historyPanel.setExportHandler(this::exportTable);
        dashboard.setLowStockAlertAction(() -> {
            showPage(INVENTORY);
            inventoryPanel.showLowStockOnly();
        });
        dashboard.setExpiryAlertAction(() -> {
            showPage(INVENTORY);
            inventoryPanel.showExpiryAlertsOnly();
        });
        supplierPanel.addButton().addActionListener(event -> editCatalogEntry(true, false));
        supplierPanel.editButton().addActionListener(event -> editCatalogEntry(true, true));
        supplierPanel.deleteButton().addActionListener(event -> deleteCatalogEntry(true));
        categoryPanel.addButton().addActionListener(event -> editCatalogEntry(false, false));
        categoryPanel.editButton().addActionListener(event -> editCatalogEntry(false, true));
        categoryPanel.deleteButton().addActionListener(event -> deleteCatalogEntry(false));
        settingsPanel.darkTheme().addActionListener(event ->
                {
                    ThemeManager.setDark(settingsPanel.darkTheme().isSelected(), this);
                    applyNavigationTheme();
                });
        if (signedInUser.role() == UserRole.ADMIN
                && hasPermission(AppPermission.MANAGE_BACKUPS)) {
            settingsPanel.backupButton().addActionListener(event -> chooseBackupDestination());
            settingsPanel.restoreButton().addActionListener(event -> chooseBackupToRestore());
        }
        if (hasPermission(AppPermission.MANAGE_USERS)) {
            settingsPanel.addUserButton().addActionListener(event -> createUser());
        }
        if (role == UserRole.ADMIN || role == UserRole.HR) {
            settingsPanel.createRoleButton().addActionListener(event -> createRole());
        }
        if (role == UserRole.ADMIN) {
            settingsPanel.manageStaffButton().addActionListener(event ->
                    new UserManagementDialog(this, authentication, signedInUser.username(),
                            availableBranches(), rolePermissions.roles()).setVisible(true));
        }
        if (role == UserRole.ADMIN && hasPermission(AppPermission.MANAGE_PERMISSIONS)
                || role == UserRole.HR) {
            settingsPanel.managePermissionsButton().addActionListener(event ->
                    new RolePermissionsDialog(this, rolePermissions,
                            role == UserRole.ADMIN && hasPermission(AppPermission.MANAGE_PERMISSIONS))
                            .setVisible(true));
        }
        inventoryPanel.setExportsEnabled(hasPermission(AppPermission.VIEW_REPORTS));
        historyPanel.setExportsEnabled(hasPermission(AppPermission.VIEW_REPORTS));
        historyPanel.setPurchaseHistoryVisible(hasPermission(AppPermission.VIEW_PURCHASE_HISTORY));
        historyPanel.setHistoryDeleteEnabled(hasPermission(AppPermission.DELETE_HISTORY));
        historyPanel.setDeleteHandler(this::deleteHistoryRecord);
    }

    private void installShortcuts() {
        var input = getRootPane().getInputMap(JPanel.WHEN_IN_FOCUSED_WINDOW);
        var actions = getRootPane().getActionMap();
        input.put(KeyStroke.getKeyStroke(KeyEvent.VK_N, InputEvent.CTRL_DOWN_MASK), "newProduct");
        input.put(KeyStroke.getKeyStroke(KeyEvent.VK_F, InputEvent.CTRL_DOWN_MASK), "searchProduct");
        input.put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "deleteProduct");
        actions.put("newProduct", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { addProduct(); }
        });
        actions.put("searchProduct", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) {
                showPage(INVENTORY);
                inventoryPanel.focusSearch();
            }
        });
        actions.put("deleteProduct", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { deleteProduct(); }
        });
    }

    private void showPage(String page) {
        AppPermission required = switch (page) {
            case DASHBOARD -> AppPermission.VIEW_DASHBOARD;
            case INVENTORY -> AppPermission.VIEW_INVENTORY;
            case POINT_OF_SALE -> AppPermission.RECORD_SALE;
            case HISTORY -> AppPermission.VIEW_HISTORY;
            case REPORTS -> AppPermission.VIEW_REPORTS;
            case SALES_PROFIT -> AppPermission.VIEW_REPORTS;
            case SUPPLIERS, CATEGORIES -> AppPermission.MANAGE_CATALOGS;
            case MONEY_COLLECTED -> AppPermission.VIEW_MONEY_COLLECTED;
            case STAFF_DIRECTORY -> AppPermission.MANAGE_HR;
            default -> null;
        };
        if (required != null && !hasPermission(required)
                || required == null && page.startsWith("CUSTOM_") && !hasPermission(page)) {
            showError("Your role does not have access to that screen.");
            return;
        }
        currentPage = page;
        cardLayout.show(cards, page);
        if (POINT_OF_SALE.equals(page)) pointOfSalePanel.focusScanner();
        String title = navigationLabel(page);
        pageTitle.setText(title);
        pageSubtitle.setText(switch (page) {
            case DASHBOARD -> "Your inventory at a glance";
            case INVENTORY -> "Search, review, and update your products";
            case POINT_OF_SALE -> "Scan items, take payment, and print customer receipts";
            case HISTORY -> "Review stock changes and supplier purchases";
            case REPORTS -> "Inventory totals, reorder needs, and exports";
            case SALES_PROFIT -> "Review completed sales, cost, gross profit, and gross loss";
            case SUPPLIERS -> "Manage supplier names and contact details";
            case CATEGORIES -> "Organize products with reusable categories";
            case SETTINGS -> "Appearance, accounts, and database maintenance";
            case MONEY_COLLECTED -> "Review recorded sales and money collected";
            case STAFF_DIRECTORY -> "View the staff directory and assigned roles";
            default -> page.startsWith("CUSTOM_") ? "Custom access granted for your role" : "";
        });
        navigationButtons.values().forEach(JButton::repaint);
    }

    private void signOut() {
        int answer = JOptionPane.showConfirmDialog(this,
                "Sign out " + signedInUser.username() + " and return to the sign-in screen?",
                "Confirm sign out", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        dispose();
        signOutAction.run();
    }

    private final class NavigationButton extends JButton {
        private final String page;
        private boolean hovered;

        NavigationButton(String page, String label, String iconName) {
            super(label, new SidebarIcon(iconName));
            this.page = page;
            setHorizontalAlignment(JButton.LEFT);
            setIconTextGap(13);
            setMargin(new Insets(0, 14, 0, 12));
            setFont(getFont().deriveFont(java.awt.Font.BOLD, 13.5f));
            setForeground(navigationForeground());
            setContentAreaFilled(false);
            setOpaque(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            getAccessibleContext().setAccessibleName(label);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseEntered(java.awt.event.MouseEvent event) {
                    hovered = true;
                    repaint();
                }
                @Override public void mouseExited(java.awt.event.MouseEvent event) {
                    hovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D background = (Graphics2D) graphics.create();
            background.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean selected = page.equals(currentPage);
            background.setColor(selected ? navigationActive()
                    : hovered ? navigationHover() : navigationBackground());
            background.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
            if (selected) {
                background.setColor(ThemeManager.isDark() ? ACCENT_COLOR : new Color(65, 112, 190));
                background.fillRoundRect(0, 8, 3, getHeight() - 16, 3, 3);
            }
            if (hasFocus()) {
                background.setColor(ThemeManager.isDark()
                        ? new Color(179, 205, 255) : new Color(65, 112, 190));
                background.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 8, 8);
            }
            background.dispose();
            setForeground(selected && ThemeManager.isDark() ? Color.WHITE : navigationForeground());
            super.paintComponent(graphics);
        }
    }

    private static final class SidebarIcon implements Icon {
        private final String name;

        SidebarIcon(String name) {
            this.name = name;
        }

        @Override public int getIconWidth() { return 18; }
        @Override public int getIconHeight() { return 18; }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(component.getForeground());
            g.setStroke(new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (name) {
                case "dashboard" -> {
                    g.drawRoundRect(1, 1, 6, 6, 2, 2);
                    g.drawRoundRect(11, 1, 6, 6, 2, 2);
                    g.drawRoundRect(1, 11, 6, 6, 2, 2);
                    g.drawRoundRect(11, 11, 6, 6, 2, 2);
                }
                case "inventory" -> {
                    g.drawRoundRect(2, 2, 14, 14, 2, 2);
                    g.drawLine(2, 7, 16, 7);
                    g.drawLine(9, 7, 9, 16);
                    g.drawLine(5, 4, 5, 5);
                    g.drawLine(12, 4, 12, 5);
                }
                case "history" -> {
                    g.drawOval(1, 1, 16, 16);
                    g.drawLine(9, 4, 9, 9);
                    g.drawLine(9, 9, 13, 11);
                }
                default -> {
                    g.drawLine(2, 16, 16, 16);
                    g.drawRoundRect(3, 9, 3, 7, 1, 1);
                    g.drawRoundRect(8, 5, 3, 11, 1, 1);
                    g.drawRoundRect(13, 2, 3, 14, 1, 1);
                }
            }
            g.dispose();
        }
    }

    private void refreshData() {
        runTask("Loading inventory...", this::loadAppData, data -> {
            products = data.products();
            supplierEntries = data.suppliers();
            categoryEntries = data.categories();
            inventoryPanel.setProducts(products);
            pointOfSalePanel.setProducts(products);
            dashboard.setData(products, data.transactions(), data.summary());
            historyPanel.setTransactions(data.transactions());
            historyPanel.setPurchases(data.purchases());
            moneyCollectedPanel.setTransactions(data.transactions());
            salesProfitPanel.setData(products, data.sales());
            staffDirectoryPanel.setUsers(data.users());
            reportsPanel.setData(products, data.summary());
            reportsPanel.setBranchAccess(signedInUser.role() == UserRole.ADMIN, signedInUser.branch());
            previewSelectedReport();
            supplierPanel.setEntries(supplierEntries);
            categoryPanel.setEntries(categoryEntries);
            status.setText(products.size() + " products loaded");
        });
    }

    private AppData loadAppData() {
        List<Product> loadedProducts = inventory.getProducts();
        List<StockTransaction> transactions = inventory.transactionHistory();
        List<PurchaseRecord> purchases = inventory.purchaseHistory();
        List<SaleReceipt> sales = inventory.salesHistory();
        List<AppUser> visibleUsers = authentication.users();
        if (signedInUser.role() != UserRole.ADMIN) {
            visibleUsers = visibleUsers.stream()
                    .filter(user -> user.branch().equalsIgnoreCase(signedInUser.branch())).toList();
        }
        return new AppData(loadedProducts, transactions, purchases, sales,
                inventory.summarize(loadedProducts, transactions),
                catalogs.suppliers(), catalogs.categories(), visibleUsers);
    }

    private List<String> availableBranches() {
        if (signedInUser.role() != UserRole.ADMIN) {
            return signedInUser.branch().isBlank() ? List.of() : List.of(signedInUser.branch());
        }
        return repository.findAll().stream().map(Product::getLocation)
                    .filter(location -> location != null && !location.isBlank()).distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private void addProduct() {
        if (!hasPermission(AppPermission.ADD_PRODUCT)) {
            showError("Your role does not allow creating products.");
            return;
        }
        Product product = new ProductDialog(this, products, null).showDialog();
        if (product != null) {
            runTask("Adding product...", () -> {
                inventory.addProduct(product);
                return null;
            }, ignored -> refreshData());
        }
    }

    private Product selectedProduct() {
        Product product = inventoryPanel.selectedProduct();
        if (product == null) {
            showError("Select a product in the inventory table first.");
        }
        return product;
    }

    private void editProduct() {
        if (!hasPermission(AppPermission.EDIT_PRODUCT)) {
            showError("Your role does not allow editing products.");
            return;
        }
        Product selected = selectedProduct();
        if (selected == null) {
            return;
        }
        Product updated = new ProductDialog(this, products, selected).showDialog();
        if (updated != null) {
            runTask("Updating product...", () -> {
                inventory.updateProduct(updated);
                return null;
            }, ignored -> refreshData());
        }
    }

    private void deleteProduct() {
        if (!hasPermission(AppPermission.DELETE_PRODUCT)) {
            showError("Your role does not allow deleting products.");
            return;
        }
        Product selected = selectedProduct();
        if (selected == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete \"" + selected.getName() + "\"?",
                "Confirm product deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        runTask("Deleting product...", () -> {
            inventory.deleteProduct(selected.getId());
            return null;
        }, ignored -> refreshData());
    }

    private void editCatalogEntry(boolean suppliers, boolean editing) {
        if (!hasPermission(AppPermission.MANAGE_CATALOGS)) {
            showError("Your role does not allow managing supplier or category catalogs.");
            return;
        }
        CatalogPanel panel = suppliers ? supplierPanel : categoryPanel;
        List<CatalogEntry> entries = suppliers ? supplierEntries : categoryEntries;
        CatalogEntry existing = null;
        if (editing) {
            int row = panel.selectedModelRow();
            if (row < 0 || row >= entries.size()) {
                showError("Select a " + (suppliers ? "supplier" : "category") + " first.");
                return;
            }
            existing = entries.get(row);
        }
        CatalogEntry changed = panel.promptForEntry(existing);
        if (changed == null) return;
        runTask("Saving catalog...", () -> {
            if (suppliers) catalogs.saveSupplier(changed);
            else catalogs.saveCategory(changed);
            return null;
        }, ignored -> refreshData());
    }

    private void deleteCatalogEntry(boolean suppliers) {
        if (!hasPermission(AppPermission.MANAGE_CATALOGS)) return;
        CatalogPanel panel = suppliers ? supplierPanel : categoryPanel;
        List<CatalogEntry> entries = suppliers ? supplierEntries : categoryEntries;
        int row = panel.selectedModelRow();
        if (row < 0 || row >= entries.size()) {
            showError("Select a " + (suppliers ? "supplier" : "category") + " first.");
            return;
        }
        CatalogEntry selected = entries.get(row);
        int answer = JOptionPane.showConfirmDialog(this, "Delete \"" + selected.name() + "\"?",
                "Confirm deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        runTask("Deleting catalog entry...", () -> {
            if (suppliers) catalogs.deleteSupplier(selected.id());
            else catalogs.deleteCategory(selected.id());
            return null;
        }, ignored -> refreshData());
    }

    private void deleteHistoryRecord(Object record) {
        if (!hasPermission(AppPermission.DELETE_HISTORY)) {
            showError("Your role does not allow deleting history records.");
            return;
        }
        if (record == null) {
            showError("Select a history record first.");
            return;
        }
        String description;
        if (record instanceof StockTransaction transaction) {
            description = transaction.action() + " for " + transaction.productName()
                    + " on " + transaction.timestamp();
        } else if (record instanceof PurchaseRecord purchase) {
            description = "Purchase of " + purchase.productName() + " from "
                    + purchase.supplierName() + " on " + purchase.timestamp();
        } else {
            showError("The selected history record type is not supported.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Permanently delete this history record?\n" + description,
                "Confirm history deletion", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        runTask("Deleting history record...", () -> {
            if (record instanceof StockTransaction transaction) {
                inventory.deleteTransaction(transaction);
            } else {
                inventory.deletePurchase((PurchaseRecord) record);
            }
            return null;
        }, ignored -> refreshData());
    }

    private void createUser() {
        if (!hasPermission(AppPermission.MANAGE_USERS)) {
            showError("Your role does not allow managing user accounts.");
            return;
        }
        UserRole[] assignableRoles = signedInUser.role() == UserRole.ADMIN
                ? rolePermissions.roles().toArray(UserRole[]::new)
                : signedInUser.role() == UserRole.HR
                ? rolePermissions.roles().stream().filter(signedInUser.role()::canAssignRole)
                        .toArray(UserRole[]::new)
                : signedInUser.role().assignableRoles();
        CredentialsDialog.Credentials credentials = CredentialsDialog.show(
                this, "Create user", assignableRoles, availableBranches());
        if (credentials == null) return;
        runTask("Creating user account...", () -> {
            if (signedInUser.role() != UserRole.ADMIN
                    && !signedInUser.role().canAssignRole(credentials.role())) {
                throw new IllegalArgumentException("Your role cannot create that account type.");
            }
            authentication.createUser(credentials.username(), credentials.password(),
                    credentials.role(), credentials.branch());
            return null;
        }, ignored -> {
            status.setText("Ready");
            JOptionPane.showMessageDialog(this, "User account created.",
                    "Users", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private void createRole() {
        if (signedInUser.role() != UserRole.ADMIN && signedInUser.role() != UserRole.HR) {
            showError("Only Admin and HR can create roles.");
            return;
        }
        String roleName = JOptionPane.showInputDialog(this,
                "Enter a name for the new role:", "Create role", JOptionPane.PLAIN_MESSAGE);
        if (roleName == null) return;
        try {
            model.UserRole created = rolePermissions.addRole(roleName);
            status.setText("Created role: " + created.displayName());
            JOptionPane.showMessageDialog(this,
                    "Role \"" + created.displayName() + "\" was created.\n"
                    + (signedInUser.role() == UserRole.ADMIN
                    ? "You can now assign permissions and staff accounts to it."
                    : "Admin can configure its permissions; you can assign it to staff."),
                    "Role created", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException e) {
            showError("Could not create role: " + e.getMessage());
        }
    }

    private void chooseBackupDestination() {
        if (signedInUser.role() != UserRole.ADMIN || !hasPermission(AppPermission.MANAGE_BACKUPS)) {
            showError("Only an administrator can create backups containing all branch data.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("smartstock-backup-" + java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".db"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path destination = chooser.getSelectedFile().toPath();
        runTask("Creating database backup...", () -> {
            backups.createBackup(destination);
            return null;
        }, ignored -> JOptionPane.showMessageDialog(this, "Backup saved to:\n" + destination,
                "Backup complete", JOptionPane.INFORMATION_MESSAGE));
    }

    private void chooseBackupToRestore() {
        if (signedInUser.role() != UserRole.ADMIN || !hasPermission(AppPermission.MANAGE_BACKUPS)) {
            showError("Only an administrator can restore the database containing all branch data.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("SQLite database (*.db)", "db"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path source = chooser.getSelectedFile().toPath();
        int answer = JOptionPane.showConfirmDialog(this,
                "Replace the current SmartStock data with this backup? This cannot be undone.",
                "Confirm database restore", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        runTask("Restoring database...", () -> {
            backups.restoreBackup(source);
            return null;
        }, ignored -> refreshData());
    }

    private void restockProduct() {
        if (!hasPermission(AppPermission.RESTOCK)) {
            showError("Your role does not allow recording stock received.");
            return;
        }
        Product product = selectedProduct();
        if (product == null) {
            return;
        }
        String quantityText = JOptionPane.showInputDialog(this,
                "Quantity received for " + product.getName() + " ("
                        + product.getUnitOfMeasure() + "):", "Restock", JOptionPane.QUESTION_MESSAGE);
        if (quantityText == null) {
            return;
        }
        try {
            int amount = Integer.parseInt(quantityText.trim());
            String supplier = JOptionPane.showInputDialog(this, "Supplier name:",
                    product.getSupplierName());
            if (supplier == null) {
                return;
            }
            String contact = JOptionPane.showInputDialog(this, "Supplier contact:",
                    product.getSupplierContact());
            if (contact == null) {
                return;
            }
            runTask("Recording restock...", () -> {
                inventory.restockProduct(product.getId(), amount, supplier, contact);
                return null;
            }, ignored -> refreshData());
        } catch (NumberFormatException e) {
            showError("Enter a whole-number quantity greater than zero.");
        }
    }

    private void sellProduct() {
        if (!hasPermission(AppPermission.RECORD_SALE)) {
            showError("Your role does not allow recording sales.");
            return;
        }
        showPage(POINT_OF_SALE);
    }

    private void completePointOfSale(PointOfSalePanel.CheckoutRequest request) {
        if (!hasPermission(AppPermission.RECORD_SALE)) {
            showError("Your role does not allow recording sales.");
            return;
        }
        runTask("Saving sale and receipt...", () -> inventory.checkout(request.lines(),
                request.paymentMethod(), request.amountTendered()), receipt -> {
            pointOfSalePanel.clearCart();
            new SaleReceiptDialog(this, receipt).setVisible(true);
            refreshData();
        });
    }

    private void exportSelectedReport() {
        ReportType report = reportsPanel.selectedReport();
        if (report == null) {
            showError("Select a report to export.");
            return;
        }
        ReportFilter filter;
        try {
            filter = reportsPanel.selectedFilter();
        } catch (RuntimeException e) {
            showError(e.getMessage());
            return;
        }
        String filterName = filter.location() == null ? "all_locations"
                : fileBaseName(filter.location());
        String baseName = fileBaseName(report.fileName().replaceFirst("\\.csv$", ""))
                + "_" + filterName;
        Path destination = chooseExportDestination(report.displayName(),
                baseName, ".csv", "CSV report (*.csv)", "csv");
        if (destination == null || !confirmOverwrite(destination)) {
            return;
        }
        runTask("Exporting " + report.displayName() + "...",
                () -> {
                    inventory.exportReport(report, destination, filter);
                    return destination;
                }, path -> JOptionPane.showMessageDialog(this,
                        "Created:\n" + path.toAbsolutePath(),
                        "Report exported", JOptionPane.INFORMATION_MESSAGE));
    }

    private void previewSelectedReport() {
        ReportType report = reportsPanel.selectedReport();
        if (report == null) return;
        ReportFilter filter;
        try {
            filter = reportsPanel.selectedFilter();
        } catch (RuntimeException e) {
            reportsPanel.setReportError(e.getMessage());
            return;
        }
        long requestId = reportRequestSequence.incrementAndGet();
        reportsPanel.setReportLoading(report, filter);
        status.setText("Preparing report preview...");
        new SwingWorker<TabularData, Void>() {
            @Override
            protected TabularData doInBackground() {
                return inventory.createReportData(report, filter);
            }

            @Override
            protected void done() {
                if (requestId != reportRequestSequence.get()) return;
                try {
                    reportsPanel.setReportData(get(), filter, report);
                    status.setText("Ready");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    reportsPanel.setReportError("The operation was interrupted.");
                    status.setText("Report failed");
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    LOGGER.log(Level.WARNING, "Preparing report preview", cause);
                    String message = cause.getMessage() == null
                            ? "The report could not be prepared." : cause.getMessage();
                    reportsPanel.setReportError(message);
                    status.setText("Report failed");
                }
            }
        }.execute();
    }

    private void previewSalesProfit(ReportFilter filter) {
        salesProfitPanel.setLoading(filter);
        status.setText("Loading sales and profit/loss...");
        new SwingWorker<List<SaleReceipt>, Void>() {
            @Override
            protected List<SaleReceipt> doInBackground() {
                return inventory.salesHistory();
            }

            @Override
            protected void done() {
                try {
                    salesProfitPanel.setData(products, get());
                    status.setText("Sales and profit/loss ready");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    salesProfitPanel.setError("The operation was interrupted.");
                    status.setText("Sales report failed");
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    LOGGER.log(Level.WARNING, "Loading sales and profit/loss", cause);
                    salesProfitPanel.setError(cause.getMessage() == null
                            ? "Sales could not be loaded." : cause.getMessage());
                    status.setText("Sales report failed");
                }
            }
        }.execute();
    }

    private void exportSalesProfit(ReportFilter filter) {
        String filterName = filter.location() == null ? "all_branches"
                : fileBaseName(filter.location());
        Path destination = chooseExportDestination("Sales and profit/loss",
                "sales_profit_loss_" + filterName, ".csv", "CSV report (*.csv)", "csv");
        if (destination == null || !confirmOverwrite(destination)) return;
        runTask("Exporting sales and profit/loss...", () -> {
            inventory.exportReport(ReportType.PROFIT_LOSS, destination, filter);
            return destination;
        }, path -> JOptionPane.showMessageDialog(this, "Created:\n" + path.toAbsolutePath(),
                "Sales report exported", JOptionPane.INFORMATION_MESSAGE));
    }

    private void exportTable(TabularData data, ExportFormat format) {
        Path destination = chooseExportDestination(data.title(), fileBaseName(data.title()),
                format.fileExtension(), format.displayName() + " (*" + format.fileExtension() + ")",
                format.fileExtension().substring(1));
        if (destination == null || !confirmOverwrite(destination)) {
            return;
        }
        runTask("Exporting " + data.title() + "...", () -> {
            tabularExport.export(data, destination, format);
            return destination;
        }, path -> JOptionPane.showMessageDialog(this, "Created:\n" + path.toAbsolutePath(),
                "Export complete", JOptionPane.INFORMATION_MESSAGE));
    }

    private Path chooseExportDestination(String title, String baseName, String extension,
            String filterDescription, String filterExtension) {
        JFileChooser chooser = new JFileChooser(Path.of(System.getProperty("user.home")).toFile());
        chooser.setDialogTitle("Choose where to save " + title);
        chooser.setFileFilter(new FileNameExtensionFilter(filterDescription, filterExtension));
        LocalDateTime exportTime = LocalDateTime.now();
        chooser.setSelectedFile(new File(
                ExportFileNames.timestampedName(baseName, extension, exportTime)));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        return ExportFileNames.timestampedPath(
                chooser.getSelectedFile().toPath(), extension, exportTime);
    }

    private boolean confirmOverwrite(Path destination) {
        if (!java.nio.file.Files.exists(destination)) {
            return true;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Replace the existing file \"" + destination.getFileName() + "\"?",
                "Confirm overwrite", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        return answer == JOptionPane.YES_OPTION;
    }

    private static String fileBaseName(String title) {
        return title.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_|_$", "");
    }

    private <T> void runTask(String busyText, Callable<T> operation, Consumer<T> success) {
        status.setText(busyText);
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return operation.call(); }

            @Override
            protected void done() {
                setCursor(java.awt.Cursor.getDefaultCursor());
                try {
                    T result = get();
                    status.setText("Ready");
                    success.accept(result);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    showError("The operation was interrupted. Please try again.");
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    LOGGER.log(Level.WARNING, busyText, cause);
                    showError(cause.getMessage() == null ? "The operation could not be completed."
                            : cause.getMessage());
                    status.setText("Operation failed");
                }
            }
        }.execute();
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "SmartStock", JOptionPane.ERROR_MESSAGE);
    }

    private record AppData(List<Product> products,
            List<StockTransaction> transactions, List<PurchaseRecord> purchases, List<SaleReceipt> sales,
            InventorySummary summary, List<CatalogEntry> suppliers, List<CatalogEntry> categories,
            List<AppUser> users) {
    }
}
