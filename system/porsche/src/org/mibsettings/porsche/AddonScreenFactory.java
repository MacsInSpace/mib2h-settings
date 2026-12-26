/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.porsche;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.view.Screen;
import de.audi.tghu.settings.hmi.pgen2high.SettingsScreenFactory;

/** The factory's settings screens, with our rows added to one of them (System) before it is first shown. */
public class AddonScreenFactory extends SettingsScreenFactory {
    static final int SYSTEM_SETTINGS = 1100089;
    SettingsPage page;

    public AddonScreenFactory(IFrameworkAccess framework) {
        super(framework);
        Hmi.use(framework);
    }

    protected Screen createScreen(int id, int terminal) {
        Screen screen = super.createScreen(id, terminal);
        if (id == SYSTEM_SETTINGS && terminal == 0) {
            SettingsPage added = SettingsPage.attach(screen, terminal);
            if (added != null) {
                page = added;
            }
        }
        return screen;
    }
}
