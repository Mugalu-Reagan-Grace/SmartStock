package model;

/** Built-in SmartStock actions controlled by the role-permission matrix. */
public enum AppPermission {
    VIEW_DASHBOARD("View dashboard", "Open inventory KPIs and recent activity."),
    VIEW_INVENTORY("View inventory", "Open the product inventory table."),
    ADD_PRODUCT("Add products", "Create inventory product records."),
    EDIT_PRODUCT("Edit products", "Change product details."),
    DELETE_PRODUCT("Delete products", "Permanently remove a product."),
    RESTOCK("Record stock received", "Increase stock and record a restock."),
    RECORD_SALE("Record sales", "Reduce stock and record a sale."),
    VIEW_HISTORY("View stock transactions", "View stock movement history."),
    VIEW_PURCHASE_HISTORY("View purchase history", "View received-stock purchase history."),
    DELETE_HISTORY("Delete history records", "Permanently remove a stock or purchase history entry."),
    VIEW_REPORTS("View and export reports", "Open reports and export table or CSV data."),
    MANAGE_CATALOGS("Manage suppliers and categories", "Add, edit, or remove supplier and category records."),
    MANAGE_USERS("Manage user accounts", "Create, update, and remove permitted staff accounts."),
    MANAGE_PERMISSIONS("Manage role permissions", "Change role grants and add custom permission definitions."),
    MANAGE_BACKUPS("Manage database backups", "Create or restore local database backups."),
    VIEW_MONEY_COLLECTED("View money collected", "View recorded sales value and sales history."),
    MANAGE_HR("Manage staff directory", "View staff accounts and manage HR workflows.");

    private final String name;
    private final String description;

    AppPermission(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String key() { return name(); }
    public String displayName() { return name; }
    public String description() { return description; }
}
