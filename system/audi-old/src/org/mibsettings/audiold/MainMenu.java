/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audiold;

import de.audi.atip.hmi.view.AbstractScreenFactory;
import de.audi.atip.hmi.view.HMIView;
import de.audi.atip.hmi.view.Screen;
import de.audi.atip.sysapp.SysConst;
import de.audi.tghu.hmi.view.AbstractButtonWidget;
import de.audi.tghu.hmi.view.AbstractWidget;
import de.audi.tghu.hmi.view.ButtonWidget;
import de.audi.tghu.hmi.view.MibSettingsTree;
import de.audi.tghu.hmi.view.MibSettingsWizard;
import de.audi.tghu.hmi.view.d4.MibSettingsLayouts;
import de.audi.tghu.hmi.view.mibhigh.integration3d.ButtonWidget3D;
import de.audi.tghu.hmi.view.mibhigh.integration3d.WizardWidget3D;
import java.util.List;
import java.util.Vector;

/**
 * "Add-on settings" in the main menu of the A6/A7 C7.5. That menu is a 3D scene: only objects that are in the scene can
 * be shown, at places the scene has a layout for. So our item is the roadside assistance call (function 1011), which
 * these cars have in China only, with our text; carousel.sh puts a rocket in its picture.
 *
 * The 3D engine takes the first layout with exactly the items that are visible, and a wrong one if there is none. The
 * layouts with the call are, besides the seven items every full car has, the ones for China (one of smartphone, CarPlay,
 * Android Auto) and one with Info. Our item is only shown when it makes one of those; the car's own menu stays otherwise.
 *
 * A press sends the event of the menu's own key for Setup MMI, the list our page is in, and the page opens there.
 */
final class MainMenu extends ButtonWidget3D {
    static final int SCREEN = 1;
    private static final int CALL = 1011;
    private static final int INFO = 1006;
    /** car, telephone, online, navigation, media, radio, sound */
    private static final int[] ALWAYS = {1003, 1004, 1005, 1007, 1008, 1009, 1010};
    /** smartphone, CarPlay, Android Auto */
    private static final int[] PHONE = {1012, 1013, 1014};
    private static final String LAYOUT_PHONE = "mainGroups9AsiaCnASI.wlc";
    private static final String LAYOUT_INFO = "mainGroups10.wlc";
    /** Goes to SETTINGS_SK_NW: Setup MMI. */
    private static final int SETUP_EVENT = 131;
    private static final int REGION = 29;
    private static final int REGION_CHINA = 2;
    /** ms */
    static final long GIVE_UP = 3000L;

    static SettingsPage page;
    private static int number;

    private final WizardWidget3D menu;
    private final ButtonWidget3D factory;
    private final int layoutPhone;
    private final int layoutInfo;
    private boolean told;
    private boolean toldNoRoom;
    private boolean broken;

    /** null: the menu is as the factory made it. */
    static MainMenu attach(Screen screen, AbstractScreenFactory texts) {
        try {
            if (SysConst.getSysConst(REGION) == REGION_CHINA) {
                UiLog.log("MAIN_MENU_NOT_HERE this car uses the call itself");
                return null;
            }
            WizardWidget3D menu = findMenu(screen);
            ButtonWidget3D call = menu == null ? null : findCall(menu);
            int[] names = menu == null ? null : MibSettingsLayouts.names(menu);
            if (call == null || names == null) {
                UiLog.log("NO_MAIN_MENU the main menu stays factory");
                return null;
            }
            int phone = layout(names, texts, LAYOUT_PHONE);
            int info = layout(names, texts, LAYOUT_INFO);
            if (phone < 0 && info < 0) {
                UiLog.log("NO_LAYOUT the main menu stays factory");
                return null;
            }
            MainMenu item = new MainMenu(menu, call, phone, info);
            MibSettingsWizard.swap(menu, call, item);
            UiLog.log("MAIN_MENU_ATTACHED");
            return item;
        } catch (Throwable error) {
            UiLog.log("MAIN_MENU_FAILED", error);
            return null;
        }
    }

    private MainMenu(WizardWidget3D owner, ButtonWidget3D call, int phone, int info) {
        super(58, 132, 71, 1);
        menu = owner;
        factory = call;
        layoutPhone = phone;
        layoutInfo = info;
        setEvent(SETUP_EVENT);
        super.setVisible(false);
    }

    /** The place of a layout in the car's list, by its file name; -1 when it isn't there. */
    private static int layout(int[] names, AbstractScreenFactory texts, String name) {
        for (int i = 0; i < names.length; i++) {
            if (name.equals(texts.getText(names[i]))) {
                return i;
            }
        }
        return -1;
    }

    private static WizardWidget3D findMenu(Object root) {
        Vector todo = new Vector();
        todo.addElement(root);
        for (int at = 0; at < todo.size(); at++) {
            Object widget = todo.elementAt(at);
            if (widget instanceof WizardWidget3D) {
                return (WizardWidget3D) widget;
            }
            List children = widget instanceof AbstractWidget ? MibSettingsTree.children((AbstractWidget) widget) : null;
            for (int i = 0; children != null && i < children.size(); i++) {
                todo.addElement(children.get(i));
            }
        }
        return null;
    }

    private static ButtonWidget3D findCall(WizardWidget3D menu) {
        AbstractButtonWidget[] all = MibSettingsWizard.buttons(menu);
        ButtonWidget3D found = null;
        for (int i = 0; i < all.length; i++) {
            if (all[i] instanceof ButtonWidget3D && ((ButtonWidget3D) all[i]).getFunctionID() == CALL) {
                if (found != null) {
                    return null;
                }
                found = (ButtonWidget3D) all[i];
            }
        }
        return found;
    }

    /** The car keeps its own list of the widgets it shows and hides. */
    void replaceIn(HMIView[] views) {
        for (int i = 0; views != null && i < views.length; i++) {
            if (views[i] == factory) {
                views[i] = this;
            }
        }
    }

    /** The car's word about its call is not about ours. */
    public void setVisible(boolean car) {
        // fit() decides
    }

    /** After every change by the car: is there a layout for what it shows now, plus ours? */
    void fit() {
        try {
            int layout = broken ? -1 : layoutFor(MibSettingsWizard.buttons(menu));
            if (layout >= 0) {
                menu.setLayoutSelectedIndex(layout);
            }
            if (isVisible() != layout >= 0) {
                super.setVisible(layout >= 0);
            }
            if (layout >= 0 && !told) {
                told = true;
                UiLog.log("MAIN_MENU_SHOWN");
            } else if (layout < 0 && !toldNoRoom) {
                toldNoRoom = true;
                UiLog.log("MAIN_MENU_NO_ROOM", items());
            }
        } catch (Throwable error) {
            UiLog.log("MAIN_MENU_FAILED", error);
            broken = true;
            try {
                super.setVisible(false);
            } catch (Throwable again) {
                UiLog.log("HIDE_FAILED", again);
            }
        }
    }

    private int layoutFor(AbstractButtonWidget[] all) {
        int always = 0;
        int phone = 0;
        int info = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i] == this || !all[i].isVisible()) {
                continue;
            }
            int id = ((ButtonWidget) all[i]).getFunctionID();
            if (in(ALWAYS, id)) {
                always++;
            } else if (in(PHONE, id)) {
                phone++;
            } else if (id == INFO) {
                info++;
            } else {
                return -1;
            }
        }
        if (always != ALWAYS.length || phone + info != 1) {
            return -1;
        }
        return phone == 1 ? layoutPhone : layoutInfo;
    }

    private static boolean in(int[] list, int id) {
        for (int i = 0; i < list.length; i++) {
            if (list[i] == id) {
                return true;
            }
        }
        return false;
    }

    /** What the car shows, for the log. */
    private String items() {
        AbstractButtonWidget[] all = MibSettingsWizard.buttons(menu);
        StringBuffer text = new StringBuffer();
        for (int i = 0; i < all.length; i++) {
            if (all[i] != this && all[i].isVisible()) {
                text.append(((ButtonWidget) all[i]).getFunctionID()).append(' ');
            }
        }
        return text.toString();
    }

    public String getText() {
        return Pages.TITLE;
    }

    /** The press, after the engine has played its animation. */
    protected void fireSMEvent(int terminal, int event) {
        SettingsPage.want(true);
        super.fireSMEvent(terminal, event);
        try {
            giveUpLater(++number);
        } catch (Throwable error) {
            // the car opens its list all the same
            SettingsPage.want(false);
            UiLog.log("MAIN_MENU_JUMP_FAILED", error);
        }
    }

    /** The settings screen tells our page when it is up. Once, later: was it up all the time, or did it not come? */
    private static void giveUpLater(final int press) {
        Hmi.later(new Runnable() {
            public void run() {
                try {
                    if (press != number || !SettingsPage.isWanted()) {
                        return;
                    }
                    SettingsPage.want(false);
                    if (page != null && page.onScreen()) {
                        page.openFromMainMenu();
                    } else {
                        UiLog.log("MAIN_MENU_NO_PAGE the settings screen did not come up");
                    }
                } catch (Throwable error) {
                    UiLog.log("MAIN_MENU_JUMP_FAILED", error);
                }
            }
        }, GIVE_UP);
    }
}
