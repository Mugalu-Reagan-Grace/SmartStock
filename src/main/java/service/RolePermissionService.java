package service;

import java.util.List;
import java.util.Set;
import model.PermissionDefinition;
import model.UserRole;
import repository.RolePermissionRepository;

/** Reads and updates the permissions granted to each SmartStock role. */
public class RolePermissionService {
    private final RolePermissionRepository repository;

    public RolePermissionService(RolePermissionRepository repository) {
        this.repository = repository;
    }

    public boolean has(UserRole role, String permission) {
        return role == UserRole.ADMIN || repository.findPermissions(role).contains(permission);
    }

    public List<PermissionDefinition> definitions() {
        return repository.findPermissions();
    }

    public List<UserRole> roles() {
        return repository.findRoles();
    }

    public UserRole addRole(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Enter a name for the new role.");
        }
        String cleanName = name.trim();
        if (cleanName.length() < 2 || cleanName.length() > 40) {
            throw new ValidationException("Role names must be 2–40 characters long.");
        }
        String suffix = cleanName.toUpperCase(java.util.Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (suffix.length() < 2 || suffix.length() > 40) {
            throw new ValidationException("Role name must include at least two letters or numbers.");
        }
        UserRole role = UserRole.custom("CUSTOM_ROLE_" + suffix, cleanName);
        if (roles().stream().anyMatch(existing -> existing.name().equals(role.name()))) {
            throw new ValidationException("A role with that name already exists.");
        }
        repository.saveRole(role);
        return role;
    }

    public Set<String> permissions(UserRole role) {
        return repository.findPermissions(role);
    }

    public void addCustomPermission(String key, String name, String description) {
        String normalized = key == null ? "" : key.trim().toUpperCase(java.util.Locale.ROOT)
                .replaceAll("[^A-Z0-9_]", "_");
        if (!normalized.matches("CUSTOM_[A-Z0-9_]{2,40}")) {
            throw new ValidationException("Permission key must start with CUSTOM_ and contain 2–40 letters, numbers, or underscores.");
        }
        if (name == null || name.isBlank()) {
            throw new ValidationException("Permission name is required.");
        }
        repository.savePermission(new PermissionDefinition(normalized, name.trim(),
                description == null ? "" : description.trim(), false));
    }

    public void setRolePermissions(UserRole role, Set<String> keys) {
        if (role == null || keys == null) throw new ValidationException("Select a role and its permissions.");
        if (!roles().contains(role)) throw new ValidationException("Select an existing role.");
        Set<String> knownKeys = definitions().stream().map(PermissionDefinition::key)
                .collect(java.util.stream.Collectors.toSet());
        if (!knownKeys.containsAll(keys)) {
            throw new ValidationException("The selected permissions include an unknown permission.");
        }
        if (role == UserRole.ADMIN) {
            throw new ValidationException("Administrator permissions are fixed and cannot be reduced.");
        }
        repository.setRolePermissions(role, Set.copyOf(keys));
    }
}
