/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.porsche;

import de.audi.atip.hmi.view.Screen;
import de.audi.atip.hmi.IHMIColorConstantsSystem;
import de.esolutions.hmi.widgets.core.controllers.AbstractWidget;
import de.esolutions.hmi.widgets.pgen2.menu.MenuController;
import de.esolutions.hmi.widgets.pgen2.menu.MenuItemController;
import java.io.File;
import java.util.Iterator;
import java.util.List;
import java.util.Vector;

/**
 * "Add-on settings" at the bottom of the System list (PCM, POG24), and the pages behind it, in that same list: all our
 * rows are put in before the screen is first shown, hidden. Opening shows them and hides the factory rows.
 *
 * Every level starts with a row "Back". The car's own Back (the arrow on the screen, the key) stays the car's: it
 * leaves the System screen, and the factory list is there again next time.
 *
 * The factory rows are hidden by a flag of their own (Row.show), so the car can go on switching its rows on and off
 * while our page is open; nothing has to be remembered.
 */
final class SettingsPage {
    /** Pages.ROWS is the longest level. */
    static final int ROWS = Pages.ROWS;
    static final int MAX_CHOICES = 12;
    /** The rows that are not a setting: ROWS is "Back", ROWS + 1 the entry in the factory list. */
    static final int BACK_ROW = ROWS;
    static final int ENTRY = ROWS + 1;
    static final int FEWEST_FACTORY_ROWS = 5;
    static String appsDir = "/mnt/app/eso/hmi/lsd/mibsettings/apps";
    static String offSwitch = "/tmp/mib-settings-ui-off";

    private final MenuController menu;
    private final Vector factory = new Vector();
    private final Row[] rows = new Row[ROWS + 2];
    private final Pages pages = new Pages(new File(appsDir));
    private final Vector cameFrom = new Vector();
    private Setting choosing;
    private String choosingKey;
    private int choosingRow;
    /** The row of the last press: a save's result is written there. */
    private int lastRow;
    private Setting[] shown = new Setting[0];
    private boolean open;
    private boolean failed;
    private boolean left;
    /** Goes up with every change of what the rows mean: a press queued before it is dropped. */
    private int generation;

    static boolean switchedOff() {
        return new File(offSwitch).exists() || new File(new File(appsDir).getParentFile(), "OFF").exists();
    }

    /** Adds our rows to the screen; null (screen untouched) when switched off or when it isn't as expected. */
    static SettingsPage attach(Screen screen, int terminal) {
        try {
            if (switchedOff()) {
                UiLog.log("PAGE_OFF the settings menu stays factory");
                return null;
            }
            MenuController menu = findMenu(screen);
            if (menu == null) {
                UiLog.log("NO_MENU the settings menu stays factory");
                return null;
            }
            if (Saver.mset == null) {
                Saver.mset = new File(new File(appsDir).getParentFile(), "mset.sh").getPath();
                UiLog.log(Saver.available() ? "SAVER" : "SAVER_MISSING values only:", Saver.mset);
            }
            // everything that can fail before the first change to the menu
            SettingsPage page = new SettingsPage(menu, terminal);
            page.addRows();
            UiLog.log(new StringBuffer("PAGE_ATTACHED factory rows=").append(page.factory.size()).toString());
            return page;
        } catch (Throwable error) {
            UiLog.log("ATTACH_FAILED", error);
            return null;
        }
    }

    private SettingsPage(MenuController target, int terminal) {
        menu = target;
        collect(menu, factory);
        for (int i = 0; i < rows.length; i++) {
            rows[i] = new Row(this, i, terminal, IHMIColorConstantsSystem.LABEL_LISTSECONDLINE_COLORSET);
            Row.show(rows[i], i == ENTRY);
        }
        rows[ENTRY].text(Pages.TITLE, "Settings of the add-ons on this unit");
        rows[BACK_ROW].text("Back", null);
    }

    private void addRows() {
        menu.add(rows[ENTRY]);
        menu.add(rows[BACK_ROW]);
        for (int i = 0; i < ROWS; i++) {
            menu.add(rows[i]);
        }
    }

    /** The list keeps its rows in a table of its own, not among its child widgets. */
    private static void collect(MenuController from, Vector into) {
        Iterator all = from.getTableData().iterator();
        while (all.hasNext()) {
            Object row = all.next();
            if (row instanceof MenuItemController) {
                into.addElement(row);
            }
        }
    }

    /** The list with the settings rows: the one with the most rows on the screen (its popups have lists too). */
    private static MenuController findMenu(Object root) {
        MenuController best = null;
        int most = FEWEST_FACTORY_ROWS - 1;
        Vector todo = new Vector();
        todo.addElement(root);
        for (int at = 0; at < todo.size(); at++) {
            Object widget = todo.elementAt(at);
            if (!(widget instanceof AbstractWidget)) {
                continue;
            }
            List children = ((AbstractWidget) widget).getChildren();
            for (int i = 0; children != null && i < children.size(); i++) {
                todo.addElement(children.get(i));
            }
            if (widget instanceof MenuController) {
                Vector items = new Vector();
                collect((MenuController) widget, items);
                if (items.size() > most) {
                    best = (MenuController) widget;
                    most = items.size();
                }
            }
        }
        return best;
    }

    // ---- presses (HMI thread, in the middle of the car's own handling: act after it) ----

    void pressed(final Row row) {
        if (failed || !(open || row.index == ENTRY)) {
            return;
        }
        final int when = generation;
        later(new Runnable() {
            public void run() {
                if (when == generation) {
                    press(row.index);
                }
            }
        });
    }

    /** A row of ours went off the screen: only scrolled away, or the whole list with the car's own Back? */
    void rowLeft() {
        if (!open || failed) {
            return;
        }
        later(new Runnable() {
            public void run() {
                if (!onScreen()) {
                    left = true;
                }
            }
        });
    }

    /** The screen is up again after that: back to the factory list (a list can only be rebuilt on the screen). */
    void rowCame() {
        if (!open || failed || !left) {
            return;
        }
        later(new Runnable() {
            public void run() {
                if (open && left) {
                    close();
                }
            }
        });
    }

    static boolean onScreenForTest;

    boolean onScreen() {
        return menu.isConnected() || onScreenForTest;
    }

    private void later(final Runnable work) {
        try {
            Hmi.later(new Runnable() {
                public void run() {
                    try {
                        work.run();
                    } catch (Throwable error) {
                        giveUp(error);
                    }
                }
            });
        } catch (Throwable error) {
            UiLog.log("KEY_QUEUE_FAILED", error);
        }
    }

    private void press(int i) {
        if (i == ENTRY) {
            open();
            return;
        }
        if (i == BACK_ROW) {
            back();
            return;
        }
        if (choosing != null) {
            choose(i);
            return;
        }
        if (i >= shown.length) {
            return;
        }
        lastRow = i;
        Setting setting = shown[i];
        if (setting.isLink()) {
            cameFrom.addElement(new Integer(i));
            pages.follow(setting);
            showLevel(0, null, pages.hint());
            return;
        }
        String reason = ((MsdSetting) setting).readOnlyReason();
        if (reason != null) {
            rows[i].text(rows[i].title(), join(setting.valueText(), reason));
            return;
        }
        choosing = setting;
        choosingKey = ((MsdSetting) setting).key();
        choosingRow = i;
        showChoices();
    }

    private void open() {
        cameFrom.removeAllElements();
        choosing = null;
        pages.reload();
        Saver.listener = saved;
        open = true;
        left = false;
        showLevel(0, null, pages.hint());
        UiLog.log(new StringBuffer("PAGE_OPEN rows=").append(shown.length).toString());
    }

    private void back() {
        if (choosing != null) {
            choosing = null;
            showLevel(choosingRow, null, null);
            return;
        }
        if (!pages.back()) {
            close();
            return;
        }
        int row = 0;
        if (cameFrom.size() > 0) {
            row = ((Integer) cameFrom.lastElement()).intValue();
            cameFrom.removeElementAt(cameFrom.size() - 1);
        }
        showLevel(row, null, null);
    }

    private void close() {
        generation++;
        choosing = null;
        open = false;
        showFactory(true);
        Row.show(rows[ENTRY], true);
        for (int i = 0; i < ENTRY; i++) {
            Row.show(rows[i], false);
        }
        rebuild(rows[ENTRY]);
        UiLog.log("PAGE_CLOSE");
    }

    private void choose(int i) {
        if (i >= choosing.count()) {
            return;
        }
        String reason = choosing.blocked(i);
        if (reason != null) {
            rows[i].text(rows[i].title(), reason);
            return;
        }
        String line;
        try {
            line = choosing.select(i);
        } catch (Exception refused) {
            line = refused.getMessage();
        }
        choosing = null;
        showLevel(choosingRow, line, null);
    }

    // ---- drawing ----

    private static String join(String value, String line) {
        if (line == null || line.length() == 0) {
            return value;
        }
        return value == null || value.length() == 0 ? line
                : new StringBuffer(value).append(" - ").append(line).toString();
    }

    private void showLevel(int row, String line) {
        showLevel(row, line, null);
    }

    /** line: what just happened to that row, under it. hint: about the whole level, under "Back". */
    private void showLevel(int row, String line, String hint) {
        shown = pages.rows();
        String[] text = new String[shown.length];
        String[] below = new String[shown.length];
        for (int i = 0; i < text.length; i++) {
            text[i] = shown[i].label();
            below[i] = i == row ? join(shown[i].valueText(), line) : shown[i].valueText();
        }
        if (text.length == 0) {
            text = new String[] {hint == null || hint.length() == 0 ? "Nothing to show." : hint};
            below = new String[] {line};
            hint = null;
        }
        show(text, below, row, hint);
    }

    private void showChoices() {
        String[] text = new String[choosing.count()];
        String[] below = new String[text.length];
        int now = choosing.current();
        for (int i = 0; i < text.length; i++) {
            text[i] = choosing.choice(i);
            below[i] = i == now ? "Set now" : "";
        }
        show(text, below, now < 0 ? 0 : now, choosing.heading());
    }

    /** The list is never without a row: show ours, then hide the others. */
    private void show(String[] text, String[] below, int row, String hint) {
        generation++;
        int n = Math.min(text.length, ROWS);
        rows[BACK_ROW].text("Back", hint);
        Row.show(rows[BACK_ROW], true);
        for (int i = 0; i < n; i++) {
            rows[i].text(text[i], below[i]);
            Row.show(rows[i], true);
        }
        Row.show(rows[ENTRY], false);
        showFactory(false);
        for (int i = n; i < ROWS; i++) {
            Row.show(rows[i], false);
        }
        rebuild(row > 0 && row < n ? rows[row] : rows[BACK_ROW]);
    }

    /** The list from the top with the rows shown now, then on to this one. */
    private void rebuild(Row row) {
        menu.initializeContent();
        // where the list stands is never a reason to give the page up
        try {
            if (menu.isConnected() && row != rows[BACK_ROW]) {
                menu.jumpTo(row, -1, false, false);
            }
        } catch (Throwable error) {
            UiLog.log("SCROLL_FAILED", error);
        }
    }

    private void showFactory(boolean yes) {
        for (int i = 0; i < factory.size(); i++) {
            Row.show((MenuItemController) factory.elementAt(i), yes);
        }
    }

    /** Something went wrong in our part: the factory list comes back and our rows stay away until the next start. */
    private void giveUp(Throwable error) {
        failed = true;
        open = false;
        UiLog.log("PAGE_FAILED the factory menu is back:", error);
        try {
            showFactory(true);
        } catch (Throwable again) {
            UiLog.log("RESTORE_FAILED", again);
        }
        for (int i = 0; i < rows.length; i++) {
            try {
                Row.show(rows[i], false);
            } catch (Throwable again) {
                UiLog.log("HIDE_FAILED", again);
            }
        }
        rebuildAnyway();
    }

    private void rebuildAnyway() {
        try {
            menu.initializeContent();
        } catch (Throwable again) {
            UiLog.log("REBUILD_FAILED", again);
        }
    }

    // ---- saving ----

    /** A save ended (HMI thread): read the stores again and say what the file holds now. */
    private final Saver.Done saved = new Saver.Done() {
        public void saved(String key, String value, boolean ok, String message) {
            if (failed) {
                return;
            }
            try {
                pages.refresh();
                if (!open || choosing != null) {
                    if (choosing != null) {
                        replaceChoosing();
                    }
                    return;
                }
                int focus;
                int at = -1;
                Setting[] now = pages.rows();
                for (int i = 0; i < now.length; i++) {
                    if (now[i] instanceof MsdSetting && ((MsdSetting) now[i]).key().equals(key)) {
                        at = i;
                    }
                }
                String line;
                boolean action = at >= 0 && ((MsdSetting) now[at]).isAction();
                if (action) {
                    // an app's script ran: its last line says what happened
                    line = ok ? (message.length() == 0 ? "Done." : message)
                            : new StringBuffer("Not done: ").append(message.length() == 0 ? "the script failed" : message)
                                    .toString();
                } else if (!ok) {
                    line = new StringBuffer("Not saved: ").append(message.length() == 0 ? "setter failed" : message)
                            .toString();
                } else if (at < 0) {
                    line = "Saved.";
                } else if (value.equals(((MsdSetting) now[at]).storedValue())) {
                    line = ((MsdSetting) now[at]).savedText();
                } else {
                    line = new StringBuffer("Not saved: the file reads ").append(((MsdSetting) now[at]).storedValue())
                            .append('.').toString();
                }
                focus = at >= 0 ? at : lastRow;
                showLevel(focus, line);
                UiLog.log(new StringBuffer("SAVE_SHOWN ").append(key).append(" ok=").append(ok).append(' ').append(line)
                        .toString());
            } catch (Throwable error) {
                giveUp(error);
            }
        }
    };

    /** The choices on screen belong to a row from before the refresh: take the new one, so a save sees today's value. */
    private void replaceChoosing() {
        Setting[] now = pages.rows();
        for (int i = 0; i < now.length; i++) {
            if (now[i] instanceof MsdSetting && ((MsdSetting) now[i]).key().equals(choosingKey)) {
                choosing = now[i];
            }
        }
    }

    // ---- host tests ----

    MenuController menuForTest() {
        return menu;
    }

    boolean isOpen() {
        return open;
    }

    Row row(int i) {
        return rows[i];
    }

    Vector factoryRows() {
        return factory;
    }
}
