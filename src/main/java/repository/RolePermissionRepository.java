package repository;

import java.util.List;
import java.util.Set;
import model.PermissionDefinition;
import model.UserRole;

/** Persistence contract for permission definitions and role grants. */
public interface RolePermissionRepository {
    List<PermissionDefinition> findPermissions();
    List<UserRole> findRoles();
    Set<String> findPermissions(UserRole role);
    void saveRole(UserRole role);
    void savePermission(PermissionDefinition permission);
    void deletePermission(String key);
    void setRolePermissions(UserRole role, Set<String> permissionKeys);
}
