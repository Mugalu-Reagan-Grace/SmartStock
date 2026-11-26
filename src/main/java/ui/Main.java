package ui;

import java.awt.Font;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.JDialog;
import javax.swing.JLabel;
import java.awt.BorderLayout;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import repository.SqliteProductRepository;
import service.AuthenticationService;
import service.InventoryService;
import model.AppUser;

/** Starts the desktop app and loads its local database before showing the window. */
public final class Main {
    private static final Logger LOGGER = Logger.getLogger(Main.class.getName());

    private Main() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                ThemeManager.applySavedTheme();
                applyVisualDefaults();
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Could not apply the system look and feel.", e);
            }
            new StartupWorker().execute();
        });
    }

    private static void applyVisualDefaults() {
        Font regular = new Font("Segoe UI", Font.PLAIN, 13);
        Font bold = regular.deriveFont(Font.BOLD);
        UIManager.put("defaultFont", regular);
        UIManager.put("Label.font", regular);
        UIManager.put("Button.font", regular);
        UIManager.put("TextField.font", regular);
        UIManager.put("ComboBox.font", regular);
        UIManager.put("Table.font", regular);
        UIManager.put("TableHeader.font", bold);
        UIManager.put("TabbedPane.font", regular);
        UIManager.put("List.font", regular);
    }

    private record StartupContext(SqliteProductRepository repository,
            InventoryService inventory, AuthenticationService authentication) { }

    private static void openSession(StartupContext context) {
        AppUser user = StartupWorker.signIn(context.authentication());
        if (user == null) {
            LOGGER.info("Sign-in was cancelled; no SmartStock session was opened.");
            return;
        }
        SmartStockFrame frame = new SmartStockFrame(context.inventory(), context.repository(),
                context.authentication(), user,
                () -> SwingUtilities.invokeLater(() -> openSession(context)));
        frame.setVisible(true);
    }

    private static final class StartupWorker extends javax.swing.SwingWorker<StartupContext, Void> {
        @Override
        protected StartupContext doInBackground() {
            java.nio.file.Path dataDirectory = java.nio.file.Path.of(".");
            SqliteProductRepository repository = new SqliteProductRepository(dataDirectory);
            InventoryService inventory = new InventoryService(repository, dataDirectory);
            AuthenticationService authentication = new AuthenticationService(repository);
            return new StartupContext(repository, inventory, authentication);
        }

        @Override
        protected void done() {
            try {
                StartupContext context = get();
                openSession(context);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                showError("Startup was interrupted.", e);
            } catch (java.util.concurrent.ExecutionException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                showError(cause.getMessage(), cause);
            }
        }

        private static AppUser signIn(AuthenticationService authentication) {
            while (!runInBackground(authentication::hasUsers)) {
                CredentialsDialog.Credentials firstAdmin = CredentialsDialog.show(
                        null, "First-run administrator setup", null);
                if (firstAdmin == null) return null;
                try {
                    runInBackground(() -> {
                        authentication.createFirstAdmin(firstAdmin.username(), firstAdmin.password());
                        return null;
                    });
                } catch (RuntimeException e) {
                    JOptionPane.showMessageDialog(null, rootMessage(e),
                            "Administrator setup", JOptionPane.ERROR_MESSAGE);
                }
            }
            while (true) {
                CredentialsDialog.Credentials credentials = CredentialsDialog.show(
                        null, "Sign in to SmartStock", null);
                if (credentials == null) return null;
                java.util.Optional<AppUser> user;
                try {
                    user = runInBackground(() -> authentication.authenticate(
                            credentials.username(), credentials.password()));
                } catch (RuntimeException e) {
                    JOptionPane.showMessageDialog(null, rootMessage(e),
                            "Sign-in error", JOptionPane.ERROR_MESSAGE);
                    return null;
                }
                if (user.isPresent()) return user.get();
                JOptionPane.showMessageDialog(null, "Username or password is incorrect.",
                        "Sign-in failed", JOptionPane.ERROR_MESSAGE);
            }
        }

        private static <T> T runInBackground(Callable<T> operation) {
            JDialog waiting = new JDialog((java.awt.Frame) null, "Please wait", true);
            waiting.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
            waiting.add(new JLabel("  Connecting to the local SmartStock database...  "),
                    BorderLayout.CENTER);
            waiting.pack();
            waiting.setLocationRelativeTo(null);
            AtomicReference<T> result = new AtomicReference<>();
            AtomicReference<Throwable> failure = new AtomicReference<>();
            new javax.swing.SwingWorker<T, Void>() {
                @Override protected T doInBackground() throws Exception { return operation.call(); }
                @Override protected void done() {
                    try {
                        result.set(get());
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        failure.set(e);
                    } catch (java.util.concurrent.ExecutionException e) {
                        failure.set(e.getCause() == null ? e : e.getCause());
                    } finally {
                        waiting.dispose();
                    }
                }
            }.execute();
            waiting.setVisible(true);
            if (failure.get() != null) {
                throw new IllegalStateException("Could not complete the database operation.", failure.get());
            }
            return result.get();
        }

        private static String rootMessage(Throwable error) {
            Throwable cause = error;
            while (cause.getCause() != null) cause = cause.getCause();
            return cause.getMessage() == null ? "The operation failed." : cause.getMessage();
        }

        private static void showError(String message, Throwable cause) {
            LOGGER.log(Level.SEVERE, "SmartStock could not start.", cause);
            JOptionPane.showMessageDialog(null,
                    message == null ? "SmartStock could not start." : message,
                    "SmartStock startup error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
