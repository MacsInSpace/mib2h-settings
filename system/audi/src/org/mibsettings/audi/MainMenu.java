/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audi;

import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.view.Screen;
import de.esolutions.hmi.widgets.audi.base.AbstractWidget;
import de.esolutions.hmi.widgets.audi.evo.widgets.MainWizardController;
import de.esolutions.hmi.widgets.audi.evo.widgets.menu.MenuItemController;
import java.util.List;
import java.util.Vector;

/**
 * "Add-on settings" in the car's main menu (the carousel), after the factory items. It sends the event of the
 * factory's own Settings item, so the car goes where it always goes: Settings starts on MMI settings, the screen our
 * page is on. The page is opened there as soon as that screen is up.
 */
final class MainMenu extends MenuItemController {
    static final int SCREEN = 46;
    /** Far above the system module's own texts; it has another screen factory than Texts' ids. */
    static final int TEXT = 90000;
    private static final int SETTINGS_EVENT = 1534;
    private static final int SETTINGS_ID = 9;
    private static final int PRESS = 17;
    /**
     * The car's strip of menu pictures has a spanner (cell 16) that no item uses: Audi's table (item number -> picture,
     * background) leaves it out. Our item borrows entry 11 (a night road), which no item uses either. Only the table in
     * memory changes. The background is the one of Settings.
     */
    static final int ENTRY = 11;
    static final int SPANNER = 16;
    /** Looks for the settings screen this often (ms), this many times. */
    static final long STEP = 100L;
    static final int STEPS = 50;

    static SettingsPage page;
    private static int number;

    /** false: the menu is as the factory made it. */
    static boolean attach(Screen screen) {
        try {
            if (SettingsPage.switchedOff()) {
                UiLog.log("MAIN_MENU_OFF the main menu stays factory");
                return false;
            }
            MainWizardController menu = findMenu(screen);
            MenuItemController settings = menu == null ? null : findSettings(menu);
            if (settings == null) {
                UiLog.log(menu == null ? "NO_MAIN_MENU" : "NO_SETTINGS_ITEM", "the main menu stays factory");
                return false;
            }
            menu.add(new MainMenu(settings));
            UiLog.log("MAIN_MENU_ATTACHED");
            return true;
        } catch (Throwable error) {
            UiLog.log("MAIN_MENU_FAILED", error);
            return false;
        }
    }

    /**
     * Like the factory's Settings item but for the text and the picture. No number of its own (-1, the car's "none"):
     * the car remembers the number of the last item. Without one it asks getBitmapIndices for the picture.
     */
    private MainMenu(MenuItemController settings) {
        setEvent(settings.getEvent());
        setKeyHandler(settings.getKeyHandler());
        setLabelId(TEXT);
        setColorIndices(settings.getColorIndices());
        setGlassplateInsetsBottom(settings.getGlassplateInsetsBottom());
        setGlassplateInsetsTop(settings.getGlassplateInsetsTop());
        setInternalID(settings.getInternalID());
        // @LOCKABLE@ (only firmwares that have it)
        setType(settings.getType());
        setWidgetID(-1);
    }

    /** Asked for when the menu is drawn: only then is the car's table there. */
    public int[] getBitmapIndices() {
        int[][] table = null;
        try {
            if (getParent() instanceof MainWizardController) {
                table = ((MainWizardController) getParent()).getMainWizardIconDecoratorMapping();
            }
        } catch (Throwable error) {
            UiLog.log("MAIN_MENU_PICTURE", error);
        }
        int entry = spanner(table) ? ENTRY : SETTINGS_ID;
        return new int[] {entry, entry};
    }

    /** false: a table we don't know, then the picture of Settings is used. */
    static boolean spanner(int[][] table) {
        if (table == null || table.length <= ENTRY || table[ENTRY].length != 2 || table[SETTINGS_ID].length != 2) {
            return false;
        }
        if (table[ENTRY][0] == SPANNER) {
            return true;
        }
        if (table[ENTRY][0] != ENTRY || table[SETTINGS_ID][0] != SETTINGS_ID) {
            return false;
        }
        for (int i = 0; i < table.length; i++) {
            if (table[i][0] == SPANNER) {
                return false;
            }
        }
        table[ENTRY] = new int[] {SPANNER, table[SETTINGS_ID][1]};
        return true;
    }

    private static MainWizardController findMenu(Object root) {
        Vector todo = new Vector();
        todo.addElement(root);
        for (int at = 0; at < todo.size(); at++) {
            Object widget = todo.elementAt(at);
            if (widget instanceof MainWizardController) {
                return (MainWizardController) widget;
            }
            List children = widget instanceof AbstractWidget ? ((AbstractWidget) widget).getChildren() : null;
            for (int i = 0; children != null && i < children.size(); i++) {
                todo.addElement(children.get(i));
            }
        }
        return null;
    }

    private static MenuItemController findSettings(MainWizardController menu) {
        List children = menu.getChildren();
        for (int i = 0; children != null && i < children.size(); i++) {
            if (children.get(i) instanceof MenuItemController) {
                MenuItemController item = (MenuItemController) children.get(i);
                if (item.getEvent() == SETTINGS_EVENT && item.getWidgetID() == SETTINGS_ID) {
                    return item;
                }
            }
        }
        return null;
    }

    public void keyPressed(KeyEvent event) {
        boolean press = event.getKeyCode() == PRESS;
        super.keyPressed(event);
        if (press) {
            try {
                look(++number, 0);
            } catch (Throwable error) {
                // the car opens its settings all the same
                UiLog.log("MAIN_MENU_JUMP_FAILED", error);
            }
        }
    }

    /** A newer press ends an older search. */
    private static void look(final int press, final int step) {
        Hmi.later(new Runnable() {
            public void run() {
                try {
                    if (press != number) {
                        return;
                    }
                    if (page != null && page.onScreen()) {
                        page.openFromMainMenu();
                    } else if (step < STEPS) {
                        look(press, step + 1);
                    } else {
                        UiLog.log("MAIN_MENU_NO_PAGE the settings screen did not come up");
                    }
                } catch (Throwable error) {
                    UiLog.log("MAIN_MENU_JUMP_FAILED", error);
                }
            }
        }, STEP);
    }
}
