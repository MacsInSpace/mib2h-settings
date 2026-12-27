/* SPDX-License-Identifier: GPL-3.0-or-later */
package de.audi.tghu.settings.hmi;

import de.audi.atip.hmi.HMIConditionBank;
import de.audi.atip.hmi.view.AbstractScreenFactory;
import de.audi.atip.model.SettingsModelBank;
import de.audi.tghu.settings.hmi.pgen2high.SettingsConditionBank;
import de.audi.tghu.settings.hmi.pgen2high.SettingsScreenFactory;
import de.esolutions.atip.activator.pgen2.HMIActivatorPGen2;
import org.mibsettings.porsche.AddonScreenFactory;
import org.mibsettings.porsche.UiLog;

/**
 * Takes the place of the settings module's activator, as on Audi (system/audi/template). The only difference to the
 * factory one is our screen factory, a subclass of the factory's. If it can't be made, the factory's own is used.
 */
public class Activator extends HMIActivatorPGen2 {
    private SettingsScreenFactory instance = null;
    private SettingsConditionBank conditionBank;

    public Activator() {
        super(11, "Settings", System.getProperty("variant.skin", "PGen2High"), new SettingsModelBank());
    }

    protected synchronized AbstractScreenFactory getScreenFactory() {
        if (instance == null) {
            try {
                instance = new AddonScreenFactory(getFramework());
            } catch (Throwable error) {
                UiLog.log("FACTORY_FAILED the settings screens stay factory:", error);
                instance = new SettingsScreenFactory(getFramework());
            }
        }
        return instance;
    }

    public HMIConditionBank getConditionBank() {
        if (conditionBank == null) {
            conditionBank = new SettingsConditionBank((SettingsScreenFactory) getScreenFactory());
        }
        return conditionBank;
    }
}
