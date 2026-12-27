/* SPDX-License-Identifier: GPL-3.0-or-later */
package de.audi.tghu.hmi.view.d4;

/** The main menu's list of layouts (text numbers of their file names), which it only shows to its own package. */
public final class MibSettingsLayouts {
    private MibSettingsLayouts() {
    }

    public static int[] names(WizardWidgetD4 menu) {
        return menu.getLayoutConfigurationNames();
    }
}
