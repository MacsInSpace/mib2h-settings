/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audiold;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.view.HMIView;
import de.audi.atip.hmi.view.Screen;
import de.audi.tghu.system.hmi.mibhigh3d.SystemScreenFactory;

/** The factory's system screens, with our item in the main menu (the 3D carousel). Only used while that is on. */
public class AddonSystemFactory extends SystemScreenFactory {
    private MainMenu item;

    public AddonSystemFactory(IFrameworkAccess framework) {
        super(framework);
        Hmi.use(framework);
    }

    public static boolean wanted() {
        return SettingsPage.mainMenuOn();
    }

    protected Screen createScreen(int id, int terminal) {
        Screen screen = super.createScreen(id, terminal);
        if (id == MainMenu.SCREEN && terminal == 0) {
            item = MainMenu.attach(screen, this);
        }
        return screen;
    }

    /** The car shows and hides its items and picks the layout here: first the car, then ours on top. */
    public void executeCondition(int condition, int screenId, HMIView[] views, int terminal) {
        boolean menu = screenId == MainMenu.SCREEN && terminal == 0 && item != null;
        if (menu) {
            item.replaceIn(views);
        }
        super.executeCondition(condition, screenId, views, terminal);
        if (menu) {
            item.fit();
        }
    }
}
