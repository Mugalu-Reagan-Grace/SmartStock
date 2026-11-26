package model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class UserRoleTest {
    @Test
    void inventoryStaffCanWorkWithStockButCannotDeleteOrAdminister() {
        assertTrue(UserRole.STAFF.canCreateProduct());
        assertTrue(UserRole.STAFF.canEditProduct());
        assertTrue(UserRole.STAFF.canRestock());
        assertTrue(UserRole.STAFF.canSell());
        assertFalse(UserRole.STAFF.canDeleteProduct());
        assertFalse(UserRole.STAFF.canManageCatalogs());
        assertFalse(UserRole.STAFF.canManageUsers());
        assertFalse(UserRole.STAFF.canManageBackups());
    }

    @Test
    void cashierCanRecordSalesButCannotChangeInventorySetup() {
        assertTrue(UserRole.CASHIER.canSell());
        assertFalse(UserRole.CASHIER.canCreateProduct());
        assertFalse(UserRole.CASHIER.canEditProduct());
        assertFalse(UserRole.CASHIER.canRestock());
        assertFalse(UserRole.CASHIER.canDeleteProduct());
        assertFalse(UserRole.CASHIER.canViewReports());
    }

    @Test
    void adminManagerAndHrHaveDifferentAdministrativeScopes() {
        assertTrue(UserRole.ADMIN.canAssignRole(UserRole.ADMIN));
        assertTrue(UserRole.ADMIN.canDeleteProduct());
        assertTrue(UserRole.ADMIN.canDeleteHistory());
        assertTrue(UserRole.MANAGER.canDeleteProduct());
        assertFalse(UserRole.MANAGER.canDeleteHistory());
        assertTrue(UserRole.MANAGER.canManageCatalogs());
        assertTrue(UserRole.MANAGER.canManageBackups());
        assertFalse(UserRole.MANAGER.canAssignRole(UserRole.ADMIN));
        assertFalse(UserRole.MANAGER.canAssignRole(UserRole.MANAGER));
        assertTrue(UserRole.HR.canManageUsers());
        assertTrue(UserRole.HR.canAssignRole(UserRole.STAFF));
        assertFalse(UserRole.HR.canManageCatalogs());
        assertFalse(UserRole.HR.canManageBackups());
        assertFalse(Arrays.asList(UserRole.HR.assignableRoles()).contains(UserRole.ADMIN));
    }
}
