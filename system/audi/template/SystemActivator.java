/* SPDX-License-Identifier: GPL-3.0-or-later */
package de.audi.tghu.system.hmi;

import de.audi.atip.activator.AbstractHMIActivator;
import de.audi.atip.hmi.HMIConditionBank;
import de.audi.atip.hmi.view.AbstractScreenFactory;
import de.audi.atip.model.SystemModelBank;
import de.audi.tghu.system.hmi.@PKG@.SystemConditionBank;
import de.audi.tghu.system.hmi.@PKG@.SystemScreenFactory;
import org.mibsettings.audi.AddonSystemFactory;
import org.mibsettings.audi.UiLog;

/**
 * Takes the place of the system module's activator, as Activator does for the settings module. The only difference to
 * the factory one is our screen factory, a subclass of the factory's. If it can't be made, the factory's own is used.
 */
public class Activator extends AbstractHMIActivator {
    private SystemScreenFactory instance = null;
    private SystemConditionBank conditionBank;

    public Activator() {
        super(0, "System", System.getProperty("variant.skin", "@SKIN@"), new SystemModelBank());
    }

    protected synchronized AbstractScreenFactory getScreenFactory() {
        if (instance == null) {
            try {
                instance = new AddonSystemFactory(getFramework());
            } catch (Throwable error) {
                UiLog.log("SYSTEM_FACTORY_FAILED the main menu stays factory:", error);
                instance = new SystemScreenFactory(getFramework());
            }
        }
        return instance;
    }

    public HMIConditionBank getConditionBank() {
        if (conditionBank == null) {
            conditionBank = new SystemConditionBank((SystemScreenFactory) getScreenFactory());
        }
        return conditionBank;
    }
}
