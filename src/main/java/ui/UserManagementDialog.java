package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import model.AppUser;
import model.UserRole;
import service.AuthenticationService;

/** Administrator screen for creating, changing, resetting, and removing staff accounts. */
public final class UserManagementDialog extends JDialog {
    private final AuthenticationService authentication;
    private final String administrator;
    private final List<String> branches;
    private final List<UserRole> availableRoles;
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] {"Username", "Role", "Branch"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JButton add = new JButton("Add staff");
    private final JButton changeRole = new JButton("Change role");
    private final JButton changeBranch = new JButton("Assign branch");
    private final JButton resetPassword = new JButton("Reset password");
    private final JButton delete = new JButton("Remove staff");
    private final JButton close = new JButton("Close");
    private final List<JButton> actions = List.of(add, changeRole, resetPassword, delete);

    public UserManagementDialog(java.awt.Frame owner, AuthenticationService authentication,
            String administrator) {
        this(owner, authentication, administrator, List.of("MainStore"));
    }

    public UserManagementDialog(java.awt.Frame owner, AuthenticationService authentication,
            String administrator, List<String> branches) {
        this(owner, authentication, administrator, branches, List.of(UserRole.values()));
    }

    public UserManagementDialog(java.awt.Frame owner, AuthenticationService authentication,
            String administrator, List<String> branches, List<UserRole> availableRoles) {
        super(owner, "Manage staff accounts", true);
        this.authentication = authentication;
        this.administrator = administrator;
        this.branches = branches == null || branches.isEmpty()
                ? List.of("MainStore") : List.copyOf(branches);
        this.availableRoles = List.copyOf(availableRoles == null
                ? List.of(UserRole.values()) : availableRoles);
        setLayout(new BorderLayout(0, 12));
        JPanel header = new JPanel(new BorderLayout(0, 5));
        header.add(new JLabel("  Create staff accounts, assign roles, reset passwords, or remove accounts."),
                BorderLayout.NORTH);
        header.add(new TableFilterBar(table), BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        table.setRowHeight(30);
        table.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(event -> updateSelectionActions());
        add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add);
        buttons.add(changeRole);
        buttons.add(changeBranch);
        buttons.add(resetPassword);
        buttons.add(delete);
        buttons.add(close);
        add(buttons, BorderLayout.SOUTH);
        add.addActionListener(event -> createAccount());
        changeRole.addActionListener(event -> changeSelectedRole());
        changeBranch.addActionListener(event -> assignSelectedBranch());
        resetPassword.addActionListener(event -> resetSelectedPassword());
        delete.addActionListener(event -> removeSelectedAccount());
        close.addActionListener(event -> dispose());
        setSize(780, 450);
        setLocationRelativeTo(owner);
        reload();
    }

    private void assignSelectedBranch() {
        AppUser user = selectedUser();
        if (user == null) return;
        if (user.role() == UserRole.ADMIN) {
            JOptionPane.showMessageDialog(this, "Administrator accounts have access to every branch.",
                    "Assign branch", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<String> options = new ArrayList<>(branches);
        if (user.branch() != null && !user.branch().isBlank() && !options.contains(user.branch())) {
            options.add(user.branch());
        }
        JComboBox<String> branch = new JComboBox<>(options.toArray(String[]::new));
        branch.setSelectedItem(user.branch());
        int answer = JOptionPane.showConfirmDialog(this, branch,
                "Assign " + user.username() + " to a branch", JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) return;
        String selectedBranch = (String) branch.getSelectedItem();
        runOperation("Assigning branch...", () -> {
            authentication.updateUserBranch(user.username(), selectedBranch, administrator);
            return null;
        });
    }

    private void reload() {
        model.setRowCount(0);
        authentication.users().stream()
                .sorted(java.util.Comparator.comparing(AppUser::username, String.CASE_INSENSITIVE_ORDER))
                .forEach(user -> model.addRow(new Object[] {
                    user.username(), user.role().displayName(),
                    user.role() == UserRole.ADMIN ? "All branches" : user.branch()
                }));
        updateSelectionActions();
    }

    private void updateSelectionActions() {
        boolean selected = table.getSelectedRow() >= 0;
        changeRole.setEnabled(selected);
        changeBranch.setEnabled(selected);
        resetPassword.setEnabled(selected);
        delete.setEnabled(selected);
    }

    private AppUser selectedUser() {
        int selected = table.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Select a staff account first.",
                    "Manage staff", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        int row = table.convertRowIndexToModel(selected);
        String username = String.valueOf(model.getValueAt(row, 0));
        return authentication.users().stream()
                .filter(user -> user.username().equalsIgnoreCase(username))
                .findFirst().orElse(null);
    }

    private void createAccount() {
        CredentialsDialog.Credentials credentials = CredentialsDialog.show(
                this, "Add staff account", availableRoles.toArray(UserRole[]::new), branches);
        if (credentials == null) return;
        runOperation("Creating account...", () -> {
            authentication.createUser(credentials.username(), credentials.password(),
                    credentials.role(), credentials.branch());
            return null;
        });
    }

    private void changeSelectedRole() {
        AppUser user = selectedUser();
        if (user == null) return;
        JComboBox<UserRole> roles = new JComboBox<>(availableRoles.toArray(UserRole[]::new));
        roles.setSelectedItem(user.role());
        List<String> options = new ArrayList<>(branches);
        if (!user.branch().isBlank() && !options.contains(user.branch())) options.add(user.branch());
        JComboBox<String> branch = new JComboBox<>(options.toArray(String[]::new));
        if (!user.branch().isBlank()) branch.setSelectedItem(user.branch());
        roles.addActionListener(event -> branch.setEnabled(roles.getSelectedItem() != UserRole.ADMIN));
        branch.setEnabled(user.role() != UserRole.ADMIN);
        JPanel form = new JPanel(new java.awt.GridLayout(0, 2, 8, 8));
        form.add(new JLabel("Role"));
        form.add(roles);
        form.add(new JLabel("Assigned branch"));
        form.add(branch);
        int answer = JOptionPane.showConfirmDialog(this, form,
                "Change role for " + user.username(), JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) return;
        UserRole selectedRole = (UserRole) roles.getSelectedItem();
        String selectedBranch = selectedRole == UserRole.ADMIN ? ""
                : (String) branch.getSelectedItem();
        runOperation("Updating role...", () -> {
            authentication.updateUserRole(user.username(), selectedRole, selectedBranch, administrator);
            return null;
        });
    }

    private void resetSelectedPassword() {
        AppUser user = selectedUser();
        if (user == null) return;
        JPasswordField password = new JPasswordField(20);
        int answer = JOptionPane.showConfirmDialog(this,
                new Object[] {"New password for " + user.username() + " (at least 8 characters):", password},
                "Reset staff password", JOptionPane.OK_CANCEL_OPTION);
        if (answer != JOptionPane.OK_OPTION) {
            java.util.Arrays.fill(password.getPassword(), '\0');
            return;
        }
        char[] newPassword = password.getPassword();
        runOperation("Resetting password...", () -> {
            authentication.resetPassword(user.username(), newPassword, administrator);
            return null;
        });
    }

    private void removeSelectedAccount() {
        AppUser user = selectedUser();
        if (user == null) return;
        int answer = JOptionPane.showConfirmDialog(this,
                "Permanently remove account \"" + user.username() + "\"?",
                "Confirm account removal", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) return;
        runOperation("Removing account...", () -> {
            authentication.deleteUser(user.username(), administrator);
            return null;
        });
    }

    private <T> void runOperation(String description, Callable<T> operation) {
        actions.forEach(button -> button.setEnabled(false));
        close.setEnabled(false);
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override protected void done() {
                setCursor(java.awt.Cursor.getDefaultCursor());
                actions.forEach(button -> button.setEnabled(true));
                close.setEnabled(true);
                try {
                    get();
                    reload();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    JOptionPane.showMessageDialog(UserManagementDialog.this,
                            "The operation was interrupted.", description, JOptionPane.ERROR_MESSAGE);
                } catch (java.util.concurrent.ExecutionException e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    JOptionPane.showMessageDialog(UserManagementDialog.this,
                            cause.getMessage() == null ? "The operation failed." : cause.getMessage(),
                            description, JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }
}
