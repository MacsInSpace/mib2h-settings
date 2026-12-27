/* SPDX-License-Identifier: GPL-3.0-or-later. Host test, never installed on the unit. */
package org.mibsettings.audiold;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.view.*;
import de.audi.atip.sysapp.SysConst;
import de.audi.tghu.hmi.view.*;
import de.audi.tghu.hmi.view.mibhigh.integration3d.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

/**
 * The car's real main menu, built by its real factory through ours, with every combination of its items. The layouts'
 * file names come from the car's text files, which are not in lsd.jxe: -Dlang=<lang_data.zip of this firmware>.
 */
public final class TestMainMenu {
    static final int[] IDS = {1002, 1003, 1004, 1005, 1006, 1007, 1008, 1009, 1010, 1011, 1012, 1013, 1014, 1015};
    static final Set<Integer> SEVEN = new TreeSet<>(Arrays.asList(1003, 1004, 1005, 1007, 1008, 1009, 1010));

    static void check(boolean ok, String what) {
        TestAudiOld.check(ok, what);
    }

    static Field field(Class<?> c, String n) throws Exception {
        Field f = c.getDeclaredField(n);
        f.setAccessible(true);
        return f;
    }

    static WizardWidget3D wizard(Object root) {
        Deque<Object> todo = new ArrayDeque<>();
        todo.add(root);
        while (!todo.isEmpty()) {
            Object w = todo.poll();
            if (w instanceof WizardWidget3D) return (WizardWidget3D) w;
            List<?> c = w instanceof AbstractWidget ? MibSettingsTree.children((AbstractWidget) w) : null;
            if (c != null) for (Object x : c) if (x != null) todo.add(x);
        }
        return null;
    }

    static int id(AbstractButtonWidget b) {
        return ((ButtonWidget) b).getFunctionID();
    }

    static Set<Integer> visible(WizardWidget3D w) {
        Set<Integer> r = new TreeSet<>();
        for (AbstractButtonWidget b : MibSettingsWizard.buttons(w)) if (b.isVisible()) r.add(id(b));
        return r;
    }

    static void language(AbstractScreenFactory f) throws Exception {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(System.getProperty("lang"))) {
            java.util.zip.ZipEntry e = null;
            for (Enumeration<? extends java.util.zip.ZipEntry> all = z.entries(); all.hasMoreElements();) {
                java.util.zip.ZipEntry x = all.nextElement();
                if (x.getName().startsWith("resources/HMISystemMIBHigh3D/strings_en_")) e = x;
            }
            field(AbstractScreenFactory.class, "stringResources").set(f, Class.forName(
                    "de.esolutions.fw.util.commons.ByteArrayData").getConstructor(java.io.InputStream.class)
                    .newInstance(z.getInputStream(e)));
        }
    }

    static void sysConst(int index, int value) {
        SysConst.getSysConstData()[index] = value;
    }

    static Screen build(AddonSystemFactory f) throws Exception {
        language(f);
        Screen s = f.createScreen(MainMenu.SCREEN, 0);
        field(AbstractWidget.class, "screenFactory").set(s, f);
        field(AbstractWidget.class, "terminal").set(s, Dummy.of(HMITerminalImpl.class));
        return s;
    }

    /** Every place in the screen that still points at this widget. */
    static List<String> uses(Screen s, Object old) throws Exception {
        List<String> r = new ArrayList<>();
        for (String n : new String[] {"views", "conditionWidgets", "replacementWidgets"}) {
            Object[][] all = (Object[][]) field(ScreenWidget.class, n).get(s);
            for (int i = 0; all != null && i < all.length; i++) {
                for (int j = 0; all[i] != null && j < all[i].length; j++) if (all[i][j] == old) r.add(n);
            }
        }
        return r;
    }

    static MainMenu itemOf(AddonSystemFactory f) throws Exception {
        return (MainMenu) field(AddonSystemFactory.class, "item").get(f);
    }

    static String log() throws Exception {
        return new String(Files.readAllBytes(Paths.get(UiLog.path)));
    }

    /** page: the real Setup MMI page of the other test, closed, on screen. */
    static void run(IFrameworkAccess fw, SettingsPage page, Path root) throws Exception {
        Path conf = root.resolve("mib-settings.conf");
        check(!AddonSystemFactory.wanted(), "off without a settings file");
        Files.write(conf, "# x\nMAIN_MENU_ITEM=0\n".getBytes());
        check(!AddonSystemFactory.wanted(), "off after the install");
        Files.write(conf, "# x\nMAIN_MENU_ITEM=1\n".getBytes());
        check(AddonSystemFactory.wanted(), "on when switched on");
        Files.createFile(root.resolve("OFF"));
        check(!AddonSystemFactory.wanted(), "Page off switches it off too");
        Files.delete(root.resolve("OFF"));
        check(new de.audi.tghu.system.hmi.Activator() != null, "system activator loads");

        // China: the car's own call stays
        boolean china = Boolean.getBoolean("china");
        sysConst(29, 2);
        AddonSystemFactory cn = new AddonSystemFactory(fw);
        build(cn);
        check(itemOf(cn) == null && log().contains("MAIN_MENU_NOT_HERE"), "not in China");
        if (china) return;
        sysConst(29, 0);

        AddonSystemFactory f = new AddonSystemFactory(fw);
        Screen s = build(f);
        MainMenu item = itemOf(f);
        check(item != null, "attached: " + log());
        WizardWidget3D w = wizard(s);
        AbstractButtonWidget[] all = MibSettingsWizard.buttons(w);
        check(Arrays.asList(all).contains(item) && MibSettingsTree.children(w).contains(item), "in the menu");
        ButtonWidget3D old = (ButtonWidget3D) field(MainMenu.class, "factory").get(item);
        check(!Arrays.asList(all).contains(old) && !MibSettingsTree.children(w).contains(old), "the car's call is out");
        check(id(item) == 1011 && Arrays.equals(item.getBitmapIndices(), old.getBitmapIndices()), "its looks");
        check(item.getText().equals("Add-on settings"), "its name");
        check(field(AbstractWidget.class, "event").getInt(item) == 131, "its event");

        // the car's own conditions on the real screen: only they may still name the car's button, and they get ours
        Set<String> uses = new TreeSet<>(uses(s, old));
        check(uses.isEmpty() || uses.equals(Collections.singleton("conditionWidgets")), "nothing else uses the old one: " + uses);
        Method conditions = ScreenWidget.class.getDeclaredMethod("executeAllConditions");
        conditions.setAccessible(true);
        conditions.invoke(s);
        check(uses(s, old).isEmpty(), "the car's list has ours now");
        check(!log().contains("MAIN_MENU_FAILED"), "no failure: " + log());

        // every combination of the car's items
        int[] names = de.audi.tghu.hmi.view.d4.MibSettingsLayouts.names(w);
        Field selected = field(de.audi.tghu.hmi.view.d4.WizardWidgetD4.class, "layoutSelectedIndex");
        List<ButtonWidget3D> car = new ArrayList<>();
        for (AbstractButtonWidget b : all) if (b != item) car.add((ButtonWidget3D) b);
        int shown = 0;
        for (int mask = 0; mask < 1 << car.size(); mask++) {
            Set<Integer> want = new TreeSet<>();
            for (int i = 0; i < car.size(); i++) {
                car.get(i).setVisible((mask >> i & 1) == 1);
                if ((mask >> i & 1) == 1) want.add(id(car.get(i)));
            }
            w.setLayoutSelectedIndex(3);
            item.fit();
            Set<Integer> rest = new TreeSet<>(want);
            rest.removeAll(SEVEN);
            boolean full = want.containsAll(SEVEN) && rest.size() == 1;
            int one = rest.size() == 1 ? rest.iterator().next() : 0;
            String layout = !full ? null : one == 1006 ? "mainGroups10.wlc"
                    : one >= 1012 && one <= 1014 ? "mainGroups9AsiaCnASI.wlc" : null;
            check(item.isVisible() == (layout != null), "shown only where the scene has a place for it: " + want);
            check(visible(w).size() == want.size() + (layout != null ? 1 : 0), "the car's items as the car wants them");
            check(layout == null ? selected.getInt(w) == 3 : f.getText(names[selected.getInt(w)]).equals(layout),
                    "layout for " + want);
            if (layout != null) shown++;
        }
        check(shown == (car.size() > 9 ? 4 : 1), "combinations with our item: " + shown);
        check(log().contains("MAIN_MENU_SHOWN") && log().contains("MAIN_MENU_NO_ROOM"), "both in the log");
        System.out.println("MAIN_MENU items " + IDS.length + " of the car " + car.size() + ", shown in " + shown);

        // the press: the page opens when its screen comes up, once
        SettingsPage.want(false);
        for (ButtonWidget3D b : car) b.setVisible(SEVEN.contains(id(b)) || id(b) == 1006);
        item.fit();
        field(AbstractWidget.class, "terminal").set(item, Dummy.of(HMITerminalImpl.class));
        item.fireSMEvent(0, 131);
        check(SettingsPage.isWanted(), "a press asks for the page");
        page.connected(page.row(0));
        check(SettingsPage.isWanted() && !page.isOpen(), "another row does not open it");
        page.connected(page.row(-1));
        TestAudiOld.run();
        check(!SettingsPage.isWanted() && page.isOpen(), "the page opens with its screen");
        check(!TestAudiOld.key(page, 15).isConsumed() && !page.isOpen(), "Back on its first list is the car's, the rows are back");
        TestAudiOld.up(page, 15);
        page.connected(page.row(-1));
        TestAudiOld.run();
        check(!page.isOpen(), "the next visit to Setup MMI is the car's list");

        // the settings screen was up all the time: after the wait. Two presses count once.
        MainMenu.page = page;
        item.fireSMEvent(0, 131);
        item.fireSMEvent(0, 131);
        Thread.sleep(MainMenu.GIVE_UP + 400);
        TestAudiOld.run();
        check(page.isOpen() && !SettingsPage.isWanted(), "opens after the wait");
        TestAudiOld.key(page, 15);
        TestAudiOld.up(page, 15);

        // our part breaks: the car's menu is complete without ours
        field(MainMenu.class, "menu").set(item, null);
        item.fit();
        check(!item.isVisible() && log().contains("MAIN_MENU_FAILED"), "an error hides our item");
    }
}
