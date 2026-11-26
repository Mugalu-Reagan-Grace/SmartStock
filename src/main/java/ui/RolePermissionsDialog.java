package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import model.PermissionDefinition;
import model.UserRole;
import service.RolePermissionService;

/** Lets Admin configure permissions and lets Admin or HR create custom roles. */
public final class RolePermissionsDialog extends javax.swing.JDialog {
    private final RolePermissionService permissions;
    private final boolean canEditPermissions;
    private final JComboBox<UserRole> role = new JComboBox<>();
    private final JPanel permissionList = new JPanel();
    private final Map<String, JCheckBox> checks = new LinkedHashMap<>();
    private final JButton save = new JButton("Save role permissions");

    public RolePermissionsDialog(java.awt.Frame owner, RolePermissionService permissions) {
        this(owner, permissions, true);
    }

    public RolePermissionsDialog(java.awt.Frame owner, RolePermissionService permissions,
            boolean canEditPermissions) {
        super(owner, canEditPermissions ? "Manage roles and permissions" : "Manage roles", true);
        this.permissions = permissions;
        this.canEditPermissions = canEditPermissions;
        setLayout(new BorderLayout(10, 10));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Role:"));
        top.add(role);
        top.add(new JLabel(canEditPermissions
                ? "Select permissions to grant to users with this role."
                : "Create roles for staff; only Admin can change their permissions."));
        add(top, BorderLayout.NORTH);
        permissionList.setLayout(new javax.swing.BoxLayout(permissionList, javax.swing.BoxLayout.Y_AXIS));
        permissionList.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        add(new JScrollPane(permissionList), BorderLayout.CENTER);
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton addRole = new JButton("Create role");
        JButton addCustom = new JButton("Add custom permission");
        JButton close = new JButton("Close");
        bottom.add(addRole);
        if (canEditPermissions) bottom.add(addCustom);
        bottom.add(save);
        bottom.add(close);
        add(bottom, BorderLayout.SOUTH);
        role.addActionListener(event -> refreshChecks());
        save.addActionListener(event -> savePermissions());
        addRole.addActionListener(event -> addRole());
        addCustom.addActionListener(event -> addCustomPermission());
        save.setEnabled(canEditPermissions);
        close.addActionListener(event -> dispose());
        setSize(850, 620);
        setLocationRelativeTo(owner);
        refreshRoles(null);
        refreshChecks();
    }

    private void refreshChecks() {
        permissionList.removeAll();
        checks.clear();
        UserRole selectedRole = (UserRole) role.getSelectedItem();
        if (selectedRole == null) {
            permissionList.revalidate();
            permissionList.repaint();
            return;
        }
        Set<String> granted = permissions.permissions(selectedRole);
        for (PermissionDefinition definition : permissions.definitions()) {
            JCheckBox check = new JCheckBox(definition.name() + "  —  " + definition.description(),
                    granted.contains(definition.key()));
            check.setEnabled(canEditPermissions);
            check.setAlignmentX(LEFT_ALIGNMENT);
            checks.put(definition.key(), check);
            permissionList.add(check);
        }
        permissionList.revalidate();
        permissionList.repaint();
    }

    private void refreshRoles(UserRole selectedRole) {
        role.removeAllItems();
        permissions.roles().stream().filter(value -> !value.equals(UserRole.ADMIN))
                .forEach(role::addItem);
        if (selectedRole != null) role.setSelectedItem(selectedRole);
        if (role.getSelectedIndex() < 0 && role.getItemCount() > 0) role.setSelectedIndex(0);
    }

    private void addRole() {
        JTextField name = new JTextField(22);
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Role name"));
        form.add(name);
        int answer = JOptionPane.showConfirmDialog(this, form,
                "Create custom role", JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) return;
        try {
            UserRole created = permissions.addRole(name.getText());
            refreshRoles(created);
            refreshChecks();
            JOptionPane.showMessageDialog(this, canEditPermissions
                    ? "Role created. Select its permissions and save when ready."
                    : "Role created. Admin can configure its permissions.",
                    "Role created", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Could not create role", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void savePermissions() {
        Set<String> selected = checks.entrySet().stream()
                .filter(entry -> entry.getValue().isSelected())
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toSet());
        try {
            permissions.setRolePermissions((UserRole) role.getSelectedItem(), selected);
            JOptionPane.showMessageDialog(this,
                    "Saved. The new permissions apply the next time users sign in.",
                    "Permissions saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Could not save permissions", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void addCustomPermission() {
        javax.swing.JTextField name = new javax.swing.JTextField(22);
        javax.swing.JTextField key = new javax.swing.JTextField("CUSTOM_", 22);
        javax.swing.JTextField description = new javax.swing.JTextField(22);
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Permission name"));
        form.add(name);
        form.add(new JLabel("Key (CUSTOM_ prefix)"));
        form.add(key);
        form.add(new JLabel("Description"));
        form.add(description);
        int answer = JOptionPane.showConfirmDialog(this, form,
                "Add custom permission", JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) return;
        try {
            permissions.addCustomPermission(key.getText(), name.getText(), description.getText());
            refreshChecks();
        } catch (RuntimeException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(),
                    "Could not add permission", JOptionPane.ERROR_MESSAGE);
        }
    }
}
