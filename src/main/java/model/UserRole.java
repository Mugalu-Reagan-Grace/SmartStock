package model;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Built-in or database-defined SmartStock role. */
public final class UserRole {
    public static final UserRole ADMIN = new UserRole("ADMIN", "Administrator", true);
    public static final UserRole MANAGER = new UserRole("MANAGER", "Manager", true);
    public static final UserRole STAFF = new UserRole("STAFF", "Inventory Staff", true);
    public static final UserRole CASHIER = new UserRole("CASHIER", "Cashier", true);
    public static final UserRole HR = new UserRole("HR", "HR / User Administrator", true);

    private static final UserRole[] BUILT_IN_ROLES = {ADMIN, MANAGER, STAFF, CASHIER, HR};

    private final String key;
    private final String displayName;
    private final boolean builtIn;

    private UserRole(String key, String displayName, boolean builtIn) {
        this.key = key;
        this.displayName = displayName;
        this.builtIn = builtIn;
    }

    public static UserRole[] values() {
        return BUILT_IN_ROLES.clone();
    }

    public static UserRole valueOf(String key) {
        for (UserRole role : BUILT_IN_ROLES) {
            if (role.key.equals(key)) return role;
        }
        throw new IllegalArgumentException("Unknown built-in role: " + key);
    }

    public static UserRole fromStorage(String key, String displayName) {
        for (UserRole role : BUILT_IN_ROLES) {
            if (role.key.equals(key)) return role;
        }
        return custom(key, displayName);
    }

    public static UserRole custom(String key, String displayName) {
        String normalizedKey = key == null ? "" : key.trim().toUpperCase(java.util.Locale.ROOT);
        if (!normalizedKey.matches("CUSTOM_ROLE_[A-Z0-9_]{2,40}")) {
            throw new IllegalArgumentException("Invalid custom role key.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Custom role name is required.");
        }
        return new UserRole(normalizedKey, displayName.trim(), false);
    }

    public String name() {
        return key;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public boolean isCustom() {
        return !builtIn;
    }

    @Override
    public String toString() {
        return displayName;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof UserRole role && key.equals(role.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key);
    }

    public boolean canCreateProduct() {
        return this.equals(ADMIN) || this.equals(MANAGER) || this.equals(STAFF);
    }

    public boolean canEditProduct() {
        return canCreateProduct();
    }

    public boolean canDeleteProduct() {
        return this.equals(ADMIN) || this.equals(MANAGER);
    }

    public boolean canDeleteHistory() {
        return this.equals(ADMIN);
    }

    public boolean canRestock() {
        return canCreateProduct();
    }

    public boolean canSell() {
        return canCreateProduct() || this.equals(CASHIER);
    }

    public boolean canManageCatalogs() {
        return this.equals(ADMIN) || this.equals(MANAGER);
    }

    public boolean canViewReports() {
        return !this.equals(CASHIER);
    }

    public boolean canManageUsers() {
        return this.equals(ADMIN) || this.equals(MANAGER) || this.equals(HR);
    }

    public boolean canManageBackups() {
        return this.equals(ADMIN) || this.equals(MANAGER);
    }

    public boolean canAssignRole(UserRole role) {
        if (role == null) return false;
        if (this.equals(ADMIN)) return true;
        if (this.equals(MANAGER)) {
            return role.equals(STAFF) || role.equals(CASHIER) || role.equals(HR);
        }
        if (this.equals(HR)) {
            return role.equals(STAFF) || role.equals(CASHIER) || role.isCustom();
        }
        return false;
    }

    public UserRole[] assignableRoles() {
        return java.util.Arrays.stream(values()).filter(this::canAssignRole)
                .toArray(UserRole[]::new);
    }

    public Set<String> defaultPermissions() {
        EnumSet<AppPermission> permissions = EnumSet.of(
                AppPermission.VIEW_DASHBOARD, AppPermission.VIEW_INVENTORY,
                AppPermission.VIEW_HISTORY, AppPermission.VIEW_PURCHASE_HISTORY,
                AppPermission.VIEW_REPORTS);
        if (equals(ADMIN)) {
            permissions = EnumSet.allOf(AppPermission.class);
        } else if (equals(MANAGER)) {
            permissions.addAll(EnumSet.of(AppPermission.ADD_PRODUCT, AppPermission.EDIT_PRODUCT,
                    AppPermission.DELETE_PRODUCT, AppPermission.RESTOCK, AppPermission.RECORD_SALE,
                    AppPermission.MANAGE_CATALOGS, AppPermission.MANAGE_USERS,
                    AppPermission.MANAGE_BACKUPS));
        } else if (equals(STAFF)) {
            permissions.addAll(EnumSet.of(AppPermission.ADD_PRODUCT, AppPermission.EDIT_PRODUCT,
                    AppPermission.RESTOCK, AppPermission.RECORD_SALE));
        } else if (equals(CASHIER)) {
            permissions = EnumSet.of(AppPermission.VIEW_INVENTORY, AppPermission.VIEW_HISTORY,
                    AppPermission.RECORD_SALE, AppPermission.VIEW_MONEY_COLLECTED);
        } else if (equals(HR)) {
            permissions = EnumSet.of(AppPermission.VIEW_DASHBOARD, AppPermission.MANAGE_USERS,
                    AppPermission.MANAGE_HR);
        } else {
            permissions.clear();
        }
        return permissions.stream().map(AppPermission::key).collect(Collectors.toUnmodifiableSet());
    }
}
