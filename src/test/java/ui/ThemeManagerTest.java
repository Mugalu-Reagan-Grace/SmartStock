package ui;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import org.junit.jupiter.api.Test;
import javax.swing.UIManager;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import com.formdev.flatlaf.FlatLightLaf;

class ThemeManagerTest {
    @Test
    void existingSwingPanelsAdoptTheLightDefaultsAfterDarkTheme() throws Exception {
        boolean wasDark = ThemeManager.isDark();
        try {
            SwingUtilities.invokeAndWait(() -> {
                ThemeManager.setDark(true, null);
                JPanel panel = new JPanel();
                Color darkBackground = panel.getBackground();

                ThemeManager.setDark(false, null);
                SwingUtilities.updateComponentTreeUI(panel);

                assertNotEquals(darkBackground, panel.getBackground());
                assertEquals(UIManager.getColor("Panel.background"), panel.getBackground());
            });
        } finally {
            ThemeManager.setDark(wasDark, null);
        }
    }

    @Test
    void switchingFromCustomDarkPaletteBackToLightRestoresLightUiDefaults() {
        boolean wasDark = ThemeManager.isDark();
        try {
            ThemeManager.setDark(true, null);
            assertEquals(new Color(24, 35, 54), UIManager.getColor("Panel.background"));

            ThemeManager.setDark(false, null);

            assertNotEquals(new Color(24, 35, 54), UIManager.getColor("Panel.background"));
            assertNotEquals(new Color(32, 46, 69), UIManager.getColor("TextField.background"));
            assertTrue(UIManager.getLookAndFeel() instanceof FlatLightLaf);
        } finally {
            ThemeManager.setDark(wasDark, null);
        }
    }
}
