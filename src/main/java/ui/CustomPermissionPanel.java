package ui;

import java.awt.BorderLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import model.PermissionDefinition;

/** Informational entry point for an admin-defined permission without a built-in module yet. */
public final class CustomPermissionPanel extends JPanel {
    public CustomPermissionPanel(PermissionDefinition permission) {
        super(new BorderLayout(0, 12));
        setBorder(BorderFactory.createEmptyBorder(30, 34, 30, 34));
        add(new JLabel("<html><h2>" + escape(permission.name()) + "</h2><p>"
                + escape(permission.description()) + "</p><p>This custom access grant is active for your role. "
                + "A dedicated workflow can be connected to it as the project grows.</p></html>"),
                BorderLayout.NORTH);
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
