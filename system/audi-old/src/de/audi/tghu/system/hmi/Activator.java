/* SPDX-License-Identifier: GPL-3.0-or-later */
package de.audi.tghu.system.hmi;

import de.audi.atip.activator.AbstractHMIActivator;
import de.audi.atip.hmi.view.AbstractScreenFactory;
import de.audi.atip.hmi.view.Screen;
import de.audi.tghu.system.hmi.mibhigh3d.SystemScreenFactory;
import org.mibsettings.audiold.AddonSystemFactory;
import org.mibsettings.audiold.UiLog;

/**
 * Takes the place of the system module's activator (main menu, pop-ups). The only difference to the factory one is our
 * screen factory, a subclass of the factory's, and only while the main menu item is switched on.
 */
public class Activator extends AbstractHMIActivator {
    private SystemScreenFactory instance = null;

    public Activator() {
        super(0, "System", System.getProperty("variant.skin", "MIBHigh3D"));
    }

    protected AbstractScreenFactory getScreenFactory() {
        if (instance == null) {
            try {
                instance = AddonSystemFactory.wanted() ? new AddonSystemFactory(getFramework())
                        : new SystemScreenFactory(getFramework());
            } catch (Throwable error) {
                UiLog.log("SYSTEM_FACTORY_FAILED the main menu stays factory:", error);
                instance = new SystemScreenFactory(getFramework());
            }
        }
        return instance;
    }

    public Screen[] getPartialPopupStubs(int terminal) {
        return ((SystemScreenFactory) getScreenFactory()).getPartialPopupStubs(terminal);
    }

    public Screen getPartialPopup(int id, int terminal) {
        SystemScreenFactory factory = (SystemScreenFactory) getScreenFactory();
        return factory.getPartialPopup(id, terminal, factory);
    }
}
