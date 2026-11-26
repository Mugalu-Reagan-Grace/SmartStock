package ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import java.awt.Color;
import java.awt.Window;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.plaf.ColorUIResource;

/** Applies and remembers the user's FlatLaf appearance preference. */
public final class ThemeManager {
    private static final String THEME_KEY = "darkTheme";
    private static final Preferences PREFERENCES = Preferences.userNodeForPackage(ThemeManager.class);
    private static final String[] SMARTSTOCK_PALETTE_KEYS = {
        "Panel.background", "control", "window", "Component.background",
        "Component.foreground", "Component.borderColor", "Component.focusColor",
        "Label.foreground", "Button.background", "Button.foreground",
        "Button.hoverBackground", "Button.pressedBackground", "TextField.background",
        "TextField.foreground", "TextField.caretForeground", "TextField.selectionBackground",
        "TextField.selectionForeground", "FormattedTextField.background",
        "FormattedTextField.foreground", "PasswordField.background", "PasswordField.foreground",
        "TextArea.background", "TextArea.foreground", "TextPane.background", "TextPane.foreground",
        "EditorPane.background", "EditorPane.foreground", "ComboBox.background",
        "ComboBox.foreground", "ComboBox.buttonBackground", "List.background", "List.foreground",
        "List.selectionBackground", "List.selectionForeground", "Table.background",
        "Table.foreground", "Table.alternateRowColor", "Table.selectionBackground",
        "Table.selectionForeground", "TableHeader.background", "TableHeader.foreground",
        "ScrollPane.background", "Viewport.background", "Separator.foreground",
        "TitledBorder.titleColor", "ToolTip.background", "ToolTip.foreground",
        "TabbedPane.background", "TabbedPane.foreground", "TabbedPane.selectedBackground",
        "CheckBox.foreground", "RadioButton.foreground", "Spinner.background",
        "Spinner.foreground", "Menu.foreground", "MenuItem.foreground", "PopupMenu.background",
        "OptionPane.background", "OptionPane.messageForeground", "ScrollBar.track",
        "ScrollBar.thumb"
    };

    private ThemeManager() {
    }

    public static boolean isDark() {
        return PREFERENCES.getBoolean(THEME_KEY, false);
    }

    public static void applySavedTheme() {
        apply(isDark(), null);
    }

    public static void setDark(boolean dark, java.awt.Window window) {
        PREFERENCES.putBoolean(THEME_KEY, dark);
        apply(dark, window);
    }

    private static void apply(boolean dark, java.awt.Window window) {
        try {
            for (String key : SMARTSTOCK_PALETTE_KEYS) {
                UIManager.put(key, null);
            }
            UIManager.setLookAndFeel(dark ? new FlatDarkLaf() : new FlatLightLaf());
            if (dark) applySmartStockDarkPalette();
            Runnable refreshWindows = () -> {
                for (Window openWindow : Window.getWindows()) {
                    if (openWindow.isDisplayable() || openWindow == window) {
                        SwingUtilities.updateComponentTreeUI(openWindow);
                        openWindow.invalidate();
                        openWindow.validate();
                        openWindow.repaint();
                    }
                }
            };
            if (SwingUtilities.isEventDispatchThread()) {
                refreshWindows.run();
            } else {
                SwingUtilities.invokeAndWait(refreshWindows);
            }
        } catch (javax.swing.UnsupportedLookAndFeelException e) {
            throw new IllegalStateException("Could not apply the selected appearance.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appearance refresh was interrupted.", e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException("Could not refresh the application appearance.", e.getCause());
        }
    }

    private static void applySmartStockDarkPalette() {
        Color sidebar = new Color(24, 35, 54);
        Color surface = new Color(32, 46, 69);
        Color elevated = new Color(48, 69, 99);
        Color border = new Color(55, 70, 91);
        Color foreground = new Color(224, 232, 243);
        Color secondary = new Color(169, 185, 207);
        Color accent = new Color(113, 160, 255);
        putColor("Panel.background", sidebar);
        putColor("control", sidebar);
        putColor("window", sidebar);
        putColor("Component.background", surface);
        putColor("Component.foreground", foreground);
        putColor("Component.borderColor", border);
        putColor("Component.focusColor", accent);
        putColor("Label.foreground", foreground);
        putColor("Button.background", surface);
        putColor("Button.foreground", foreground);
        putColor("Button.hoverBackground", elevated);
        putColor("Button.pressedBackground", sidebar);
        putColor("TextField.background", surface);
        putColor("TextField.foreground", foreground);
        putColor("TextField.caretForeground", foreground);
        putColor("TextField.selectionBackground", elevated);
        putColor("TextField.selectionForeground", foreground);
        putColor("FormattedTextField.background", surface);
        putColor("FormattedTextField.foreground", foreground);
        putColor("PasswordField.background", surface);
        putColor("PasswordField.foreground", foreground);
        putColor("TextArea.background", surface);
        putColor("TextArea.foreground", foreground);
        putColor("TextPane.background", surface);
        putColor("TextPane.foreground", foreground);
        putColor("EditorPane.background", surface);
        putColor("EditorPane.foreground", foreground);
        putColor("ComboBox.background", surface);
        putColor("ComboBox.foreground", foreground);
        putColor("ComboBox.buttonBackground", elevated);
        putColor("List.background", surface);
        putColor("List.foreground", foreground);
        putColor("List.selectionBackground", elevated);
        putColor("List.selectionForeground", foreground);
        putColor("Table.background", surface);
        putColor("Table.foreground", foreground);
        putColor("Table.alternateRowColor", new Color(39, 55, 79));
        putColor("Table.selectionBackground", elevated);
        putColor("Table.selectionForeground", foreground);
        putColor("TableHeader.background", elevated);
        putColor("TableHeader.foreground", foreground);
        putColor("ScrollPane.background", sidebar);
        putColor("Viewport.background", surface);
        putColor("Separator.foreground", border);
        putColor("TitledBorder.titleColor", secondary);
        putColor("ToolTip.background", elevated);
        putColor("ToolTip.foreground", foreground);
        putColor("TabbedPane.background", sidebar);
        putColor("TabbedPane.foreground", foreground);
        putColor("TabbedPane.selectedBackground", surface);
        putColor("CheckBox.foreground", foreground);
        putColor("RadioButton.foreground", foreground);
        putColor("Spinner.background", surface);
        putColor("Spinner.foreground", foreground);
        putColor("Menu.foreground", foreground);
        putColor("MenuItem.foreground", foreground);
        putColor("PopupMenu.background", surface);
        putColor("OptionPane.background", sidebar);
        putColor("OptionPane.messageForeground", foreground);
        putColor("ScrollBar.track", sidebar);
        putColor("ScrollBar.thumb", elevated);
    }

    private static void putColor(String key, Color color) {
        UIManager.put(key, new ColorUIResource(color));
    }
}
