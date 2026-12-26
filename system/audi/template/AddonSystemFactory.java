/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audi;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.view.Screen;
import de.audi.tghu.system.hmi.@PKG@.SystemScreenFactory;

/** The factory's system screens, with one more item in the main menu before it is first shown. */
public class AddonSystemFactory extends SystemScreenFactory {
    public AddonSystemFactory(IFrameworkAccess framework) {
        super(framework);
        Hmi.use(framework);
        if (SettingsPage.mainMenuOn()) {
            Rocket.start(this);
        }
    }

    // @KZB@ int begin: scene files have a number
    public String getKzbPath(int id, int terminal) {
        return Rocket.path(id, terminal, super.getKzbPath(id, terminal));
    }

    String factoryKzbPath(int id) {
        return super.getKzbPath(id, 0);
    }
    // @KZB@ end
    // @KZB@ String begin: scene files have a name
    public String getKzbPath(String id) {
        return Rocket.path(id, 0, super.getKzbPath(id));
    }

    String factoryKzbPath(String id) {
        return super.getKzbPath(id);
    }
    // @KZB@ end

    protected Screen createScreen(int id, int terminal) {
        Screen screen = super.createScreen(id, terminal);
        if (id == MainMenu.SCREEN && terminal == 0) {
            MainMenu.attach(screen);
        }
        return screen;
    }

    public String getText(int id) {
        return id == MainMenu.TEXT ? Pages.TITLE : super.getText(id);
    }

    public String getAltText(int id) {
        return id == MainMenu.TEXT ? Pages.TITLE : super.getAltText(id);
    }

    // @TEXTSTATUS@ begin: as in AddonScreenFactory
    public int getTextStatus(int id) {
        return id == MainMenu.TEXT ? 0 : super.getTextStatus(id);
    }

    public int getAltTextStatus(int id) {
        return id == MainMenu.TEXT ? 0 : super.getAltTextStatus(id);
    }
    // @TEXTSTATUS@ end
}
