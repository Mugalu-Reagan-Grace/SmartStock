package ui;

import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Appearance and administrator maintenance actions. */
public class SettingsPanel extends JPanel {
    private final JCheckBox darkTheme = new JCheckBox("Use dark theme");
    private final JButton backup = new JButton("Back up database");
    private final JButton restore = new JButton("Restore database");
    private final JButton addUser = new JButton("Add user");
    private final JButton manageStaff = new JButton("Manage staff");
    private final JButton createRole = new JButton("Create role");
    private final JButton managePermissions = new JButton("Manage role permissions");

    public SettingsPanel(boolean canManageBackups, boolean canManageUsers,
            boolean administrator, boolean canManagePermissions) {
        this(canManageBackups, canManageUsers, administrator,
                canManagePermissions, canManagePermissions);
    }

    public SettingsPanel(boolean canManageBackups, boolean canManageUsers,
            boolean administrator, boolean canManagePermissions, boolean canManageRoles) {
        super(new java.awt.GridBagLayout());
        setBorder(javax.swing.BorderFactory.createEmptyBorder(24, 28, 24, 28));
        darkTheme.setSelected(ThemeManager.isDark());
        createRole.setVisible(canManageRoles);
        managePermissions.setVisible(canManagePermissions || canManageRoles);
        managePermissions.setText(canManagePermissions
                ? "Manage roles & permissions" : "Manage roles");
        java.awt.GridBagConstraints constraints = new java.awt.GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.anchor = java.awt.GridBagConstraints.WEST;
        constraints.insets = new java.awt.Insets(8, 8, 8, 8);
        add(new JLabel("<html><h2>Appearance</h2>Choose a light or dark display theme.</html>"), constraints);
        constraints.gridy++;
        add(darkTheme, constraints);
        if (canManageBackups || canManageUsers || canManagePermissions || canManageRoles) {
            constraints.gridy++;
            constraints.insets = new java.awt.Insets(24, 8, 8, 8);
            add(new JLabel("<html><h2>Administration</h2>Manage data safeguards and user access.</html>"), constraints);
            constraints.gridy++;
            constraints.insets = new java.awt.Insets(8, 8, 8, 8);
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            if (canManageBackups) {
                actions.add(backup);
                actions.add(restore);
            }
            if (canManageUsers && !administrator) actions.add(addUser);
            if (administrator) actions.add(manageStaff);
            if (canManageRoles) actions.add(createRole);
            if (canManagePermissions || canManageRoles) actions.add(managePermissions);
            add(actions, constraints);
        }
        constraints.gridy++;
        constraints.weighty = 1;
        add(new JPanel(), constraints);
    }

    public JCheckBox darkTheme() { return darkTheme; }
    public JButton backupButton() { return backup; }
    public JButton restoreButton() { return restore; }
    public JButton addUserButton() { return addUser; }
    public JButton manageStaffButton() { return manageStaff; }
    public JButton createRoleButton() { return createRole; }
    public JButton managePermissionsButton() { return managePermissions; }
}
