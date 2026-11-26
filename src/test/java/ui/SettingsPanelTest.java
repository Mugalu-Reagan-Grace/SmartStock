package ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SettingsPanelTest {
    @Test
    void adminAndHrBothSeeAnExplicitCreateRoleAction() {
        SettingsPanel adminSettings = new SettingsPanel(true, true, true, true, true);
        SettingsPanel hrSettings = new SettingsPanel(false, true, false, false, true);
        SettingsPanel staffSettings = new SettingsPanel(false, false, false, false, false);

        assertTrue(adminSettings.createRoleButton().isVisible());
        assertTrue(hrSettings.createRoleButton().isVisible());
        assertNotNull(adminSettings.createRoleButton().getParent());
        assertNotNull(hrSettings.createRoleButton().getParent());
        assertFalse(staffSettings.createRoleButton().isVisible());
        assertNull(staffSettings.createRoleButton().getParent());
    }
}
