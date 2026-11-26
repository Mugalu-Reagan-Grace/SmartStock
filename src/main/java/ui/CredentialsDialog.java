package ui;

import java.awt.GridLayout;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import model.UserRole;

/** Small modal form used for first-admin setup, sign-in, and user creation. */
public final class CredentialsDialog {
    public record Credentials(String username, char[] password, UserRole role, String branch) {
        public Credentials(String username, char[] password, UserRole role) {
            this(username, password, role, "");
        }
    }

    private CredentialsDialog() { }

    public static Credentials show(java.awt.Component owner, String title, UserRole[] assignableRoles) {
        return show(owner, title, assignableRoles, List.of("MainStore"));
    }

    public static Credentials show(java.awt.Component owner, String title,
            UserRole[] assignableRoles, List<String> availableBranches) {
        JTextField username = new JTextField(20);
        JPasswordField password = new JPasswordField(20);
        boolean includeRole = assignableRoles != null;
        JComboBox<UserRole> role = new JComboBox<>(
                includeRole ? assignableRoles : new UserRole[] {UserRole.ADMIN});
        List<String> branches = new ArrayList<>(availableBranches == null ? List.of() : availableBranches);
        if (branches.isEmpty()) branches.add("MainStore");
        JComboBox<String> branch = new JComboBox<>(branches.toArray(String[]::new));
        if (includeRole) {
            role.addActionListener(event -> {
                boolean branchRequired = role.getSelectedItem() != UserRole.ADMIN;
                branch.setEnabled(branchRequired);
            });
            branch.setEnabled(role.getSelectedItem() != UserRole.ADMIN);
        }
        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Username"));
        form.add(username);
        form.add(new JLabel("Password"));
        form.add(password);
        if (includeRole) {
            form.add(new JLabel("Role"));
            form.add(role);
            form.add(new JLabel("Assigned branch"));
            form.add(branch);
        }
        JOptionPane optionPane = new JOptionPane(form, JOptionPane.PLAIN_MESSAGE,
                JOptionPane.OK_CANCEL_OPTION);
        javax.swing.JDialog dialog = optionPane.createDialog(owner, title);
        dialog.setModal(true);
        dialog.setAlwaysOnTop(true);
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        dialog.setAlwaysOnTop(false);
        Object answer = optionPane.getValue();
        if (!(answer instanceof Integer choice) || choice != JOptionPane.OK_OPTION) {
            Arrays.fill(password.getPassword(), '\0');
            return null;
        }
        UserRole selectedRole = includeRole ? (UserRole) role.getSelectedItem() : UserRole.ADMIN;
        return new Credentials(username.getText(), password.getPassword(), selectedRole,
                selectedRole == UserRole.ADMIN ? "" : (String) branch.getSelectedItem());
    }
}
