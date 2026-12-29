/* SPDX-License-Identifier: GPL-3.0-or-later. Host test, never installed on the unit. */
package org.mibsettings.porsche;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.event.EventDispatcher;
import de.audi.atip.hmi.event.RunnableEvent;
import de.audi.atip.hmi.view.Screen;
import de.esolutions.hmi.widgets.core.controllers.AbstractWidget;
import de.esolutions.hmi.widgets.pgen2.menu.MenuItemController;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * The car's real System screen, built by its real factory through ours, then worked with presses. The screen is not
 * connected to a terminal here: what is drawn, the cursor and the scrolling can only be checked in the car.
 */
public final class TestPorsche {
    static int checks;
    static int told;
    static final List<Runnable> queue = new ArrayList<>();
    /** The car's service is one object with both faces: the framework's and the widgets'. */
    static final Object SERVICE = stub(de.audi.atip.hmi.HMIService.class, de.audi.tghu.hmi.core.IHMIServiceCore.class);

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new IllegalStateException("FAIL " + what);
    }

    static Object value(Class<?> r) {
        if (r == boolean.class) return false;
        if (r == int.class) return 0;
        if (r == long.class) return 0L;
        if (r == short.class) return (short) 0;
        if (r == byte.class) return (byte) 0;
        if (r == char.class) return (char) 0;
        if (r == float.class) return 0f;
        if (r == double.class) return 0d;
        return r.isInterface() ? stub(r) : null;
    }

    static Object stub(Class<?>... types) {
        return Proxy.newProxyInstance(TestPorsche.class.getClassLoader(), types, (p, m, a) -> {
            if (m.getName().equals("hashCode")) return System.identityHashCode(p);
            if (m.getName().equals("equals")) return p == a[0];
            if (m.getName().equals("toString")) return "stub " + types[0].getName();
            if (p instanceof EventDispatcher && m.getName().equals("postEvent")) {
                queue.add(((RunnableEvent) a[0]).getRunnable());
                return null;
            }
            if (m.getReturnType() == de.audi.atip.log.LogChannel.class) return new Quiet();
            if (m.getReturnType() == de.audi.atip.hmi.HMIService.class) return SERVICE;
            if (m.getReturnType() == de.audi.atip.i18n.Language.class) return language();
            return value(m.getReturnType());
        });
    }

    /** A silent log channel. */
    static final class Quiet extends de.audi.atip.log.LogChannel {
        public void log(int l, String t, Object a, Object b, Object c, Object d, long e, long f, long g, int h,
                Throwable x) {
        }

        public void log(int l, int t, Object a, Object b, Object c, Object d, long e, long f, long g, int h,
                Throwable x) {
        }
    }

    /** Any of the firmware's own language objects. */
    static Object language() throws Exception {
        Class<?> c = de.audi.atip.i18n.Language.class;
        for (Field f : c.getDeclaredFields()) {
            if (f.getType() == c && Modifier.isStatic(f.getModifiers())) {
                f.setAccessible(true);
                if (f.get(null) != null) return f.get(null);
            }
        }
        for (Constructor<?> k : c.getDeclaredConstructors()) {
            Class<?>[] t = k.getParameterTypes();
            Object[] a = new Object[t.length];
            for (int i = 0; i < t.length; i++) a[i] = t[i] == String.class ? "en_GB" : value(t[i]);
            k.setAccessible(true);
            return k.newInstance(a);
        }
        return null;
    }

    static void run() {
        while (!queue.isEmpty()) queue.remove(0).run();
    }

    /** The press as the row's own touch and knob code ends in it; the row is not on a screen here, so ask the page. */
    static void press(SettingsPage p, int row) {
        p.pressed(p.row(row));
        run();
    }

    static boolean seen(SettingsPage p, int row) {
        return p.row(row).isVisible();
    }

    static int visibleRows(SettingsPage p) {
        int n = 0;
        for (int i = 0; i < SettingsPage.ROWS; i++) if (seen(p, i)) n++;
        return n;
    }

    static int find(SettingsPage p, String title) {
        for (int i = 0; i < SettingsPage.ROWS; i++) if (seen(p, i) && p.row(i).title().equals(title)) return i;
        throw new IllegalStateException("no row " + title);
    }

    static int factoryShown(SettingsPage p) {
        int n = 0;
        for (Object o : p.factoryRows()) if (((MenuItemController) o).isVisible()) n++;
        return n;
    }

    static void closed(SettingsPage p, int factory, String when) {
        check(!p.isOpen() && visibleRows(p) == 0 && !seen(p, SettingsPage.BACK_ROW) && seen(p, SettingsPage.ENTRY)
                && factoryShown(p) == factory, when + ": the factory list and the entry, factory rows " + factoryShown(p));
    }

    /**
     * The setter's shell on this computer: the real mset.sh, but with a "sync" that does nothing (it flushes every
     * disk here: 11 s during a backup, longer than a save may take) and its lock and log in the test's own folder,
     * so that builds can run side by side. Saver gives the script a fixed environment, so it is set here.
     */
    static void hostShell(Path tmp) throws Exception {
        Path bin = Files.createDirectories(tmp.resolve("hostbin"));
        Path sync = bin.resolve("sync");
        Path sh = bin.resolve("unit-sh");
        Files.write(sync, "#!/bin/sh\nexit 0\n".getBytes(StandardCharsets.UTF_8));
        Files.write(sh, ("#!/bin/sh\nPATH=" + bin + ":$PATH MSET_LOCKDIR=" + bin + " MSET_LOG=" + bin
                + "/mset.log exec /bin/sh \"$@\"\n").getBytes(StandardCharsets.UTF_8));
        if (!sync.toFile().setExecutable(true) || !sh.toFile().setExecutable(true)) {
            throw new IllegalStateException("cannot make the test shell executable");
        }
        Saver.shell = sh.toString();
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("mset-porsche");
        UiLog.path = tmp.resolve("ui.log").toString();
        hostShell(tmp);
        Path repo = Paths.get(System.getProperty("mset.repo"));
        Path root = tmp.resolve("mibsettings");
        Path apps = root.resolve("apps");
        Files.createDirectories(apps);
        Path store = tmp.resolve("conf");
        Files.write(store, "A=1\nB=2\nC=x\n".getBytes());
        String app = "demo" + ProcessHandle.current().pid(); // mset.sh locks per app: two builds may run at once
        // an action: its own script and a warning
        Path go = tmp.resolve("go.sh");
        Files.write(go, "#!/bin/sh\necho It went.\n".getBytes(StandardCharsets.UTF_8));
        String msd = "app " + app + "\n    title \"Demo\"\n    store kv \"" + store + "\"\n\n"
                + "switch A\n    label \"Switch A\"\n    on 1\n    off 0\n\n"
                + "switch B\n    label \"Only on the card\"\n    on 1\n    off 2\n    apply install\n"
                + "\naction go\n    label \"Do a thing\"\n    run \"" + go + "\"\n    confirm \"It takes a moment.\"\n";
        Files.write(apps.resolve(app + ".msd"), msd.getBytes(StandardCharsets.UTF_8));
        Process idx = new ProcessBuilder("python3", "-I", repo + "/tools/msd.py", apps.resolve(app + ".msd").toString(),
                apps.toString()).redirectErrorStream(true).start();
        String said = new String(idx.getInputStream().readAllBytes());
        check(idx.waitFor() == 0, "index: " + said);
        Files.copy(repo.resolve("core/sh/mset.sh"), root.resolve("mset.sh"));
        SettingsPage.appsDir = apps.toString();
        SettingsPage.offSwitch = tmp.resolve("off").toString();
        Saver.inlineForTest = true;

        IFrameworkAccess fw = (IFrameworkAccess) stub(IFrameworkAccess.class);
        AbstractWidget.setFrameworkAccess(fw);
        AbstractWidget.setHMIService((de.audi.tghu.hmi.core.IHMIServiceCore) SERVICE);
        // a new screen asks the graphics manager one thing (show debug information?): an empty one says no
        Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        Field manager = de.esolutions.hmi.widgets.core.HMITerminalImplCore.class.getDeclaredField("ealManager");
        manager.setAccessible(true);
        manager.set(null, ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(
                de.esolutions.hmi.widgets.pgen2.EALManagerPGen2.class));
        AddonScreenFactory f = new AddonScreenFactory(fw);
        check(f.createScreen(AddonScreenFactory.SYSTEM_SETTINGS, 0) != null, "screen built");
        SettingsPage p = f.page;
        check(p != null, "page attached: " + new String(Files.readAllBytes(Paths.get(UiLog.path))));
        int all = p.factoryRows().size();
        System.out.println("SYSTEM_SCREEN factory rows " + all);
        check(all >= SettingsPage.FEWEST_FACTORY_ROWS, "factory rows found");
        check(p.row(SettingsPage.ENTRY).title().equals("Add-on settings"), "our entry");
        closed(p, all, "at first");
        // every rebuild of the list must come after the rows are switched, once, and never find an empty list
        int[] built = new int[2];
        p.menuForTest().setInterceptor(new de.esolutions.hmi.widgets.core.scrollable.container.table.TableInterceptorAdapter() {
            public boolean interceptInitializeContent() {
                built[0]++;
                built[1] = visibleRows(p) + factoryShown(p) + (seen(p, SettingsPage.BACK_ROW) ? 1 : 0)
                        + (seen(p, SettingsPage.ENTRY) ? 1 : 0);
                return true;
            }

            public boolean interceptOnCellStateChange(
                    de.esolutions.hmi.widgets.core.scrollable.container.table.content.cell.TableCellController c,
                    boolean a, boolean b) {
                told++;
                return true;
            }
        });
        // the car hides one of its rows, and that row stays hidden through all of this
        MenuItemController one = (MenuItemController) p.factoryRows().elementAt(2);
        one.setVisible(false);
        closed(p, all - 1, "one hidden by the car");
        press(p, 0);
        check(!p.isOpen(), "a hidden row of ours does nothing");

        told = 0;
        press(p, SettingsPage.ENTRY);
        check(built[0] == 1 && built[1] == 2 && told == 0, "one rebuild, with Back and the app: " + built[1]);
        check(p.isOpen() && factoryShown(p) == 0 && !seen(p, SettingsPage.ENTRY) && seen(p, SettingsPage.BACK_ROW)
                && visibleRows(p) == 1 && p.row(0).title().equals("Demo"), "app list");
        // the car switches rows while the page is up: not on screen now, right afterwards
        one.setVisible(true);
        ((MenuItemController) p.factoryRows().elementAt(3)).setVisible(false);
        check(factoryShown(p) == 0, "rows the car switches meanwhile stay hidden");
        press(p, 0);
        check(visibleRows(p) == 3, "the app's settings");
        int a = find(p, "Switch A");
        int b = find(p, "Only on the card");
        String was = p.row(a).second();
        press(p, b);
        check(visibleRows(p) == 3 && p.row(b).second().endsWith(MsdSetting.INSTALL_TIME), "an install-time setting says why");

        press(p, a);
        int now = -1;
        int other = -1;
        for (int i = 0; i < 2; i++) if (p.row(i).second().equals("Set now")) now = i; else other = i;
        check(visibleRows(p) == 2 && now >= 0 && other >= 0, "choices, the saved one marked");
        check(p.row(SettingsPage.BACK_ROW).second().equals("Switch A"), "Back says what is being chosen");
        press(p, SettingsPage.BACK_ROW);
        check(p.row(a).title().equals("Switch A") && p.row(a).second().equals(was), "Back from the choices");

        press(p, a);
        press(p, other);
        check(p.row(a).second().endsWith(MsdSetting.SAVING), "saving is shown: " + p.row(a).second());
        Saver.awaitForTest();
        Saver.runPendingForTest();
        check(new String(Files.readAllBytes(store)).contains("A=0"), "saved to the file");
        check(!p.row(a).second().startsWith(was) && p.row(a).second().contains("Saved"),
                "new value and result: " + p.row(a).second());

        // an action: only its name; pressed again beside its warning, it runs
        int g0 = find(p, "Do a thing");
        check(p.row(g0).second().equals(""), "no value: " + p.row(g0).second());
        press(p, g0);
        check(visibleRows(p) == 1 && p.row(0).title().equals("Do a thing") && p.row(0).second().equals("")
                && p.row(SettingsPage.BACK_ROW).second().equals("It takes a moment."), "its name to press, and its warning: "
                + p.row(SettingsPage.BACK_ROW).second());
        press(p, 0);
        check(p.row(g0).second().equals(MsdSetting.RUNNING), "running is shown: " + p.row(g0).second());
        Saver.awaitForTest();
        Saver.runPendingForTest();
        check(p.row(g0).title().equals("Do a thing") && p.row(g0).second().equals("It went."), "what its script said: "
                + p.row(g0).second());

        // two presses before the first is handled: the second belongs to a list that is gone
        p.pressed(p.row(a));
        p.pressed(p.row(a));
        run();
        Saver.awaitForTest();
        check(new String(Files.readAllBytes(store)).contains("A=0"), "a double press does not choose anything");
        press(p, SettingsPage.BACK_ROW);
        press(p, SettingsPage.BACK_ROW);
        check(p.isOpen() && p.row(0).title().equals("Demo"), "Back to the app list");
        press(p, SettingsPage.BACK_ROW);
        check(built[1] == all, "rebuilt with the factory rows and the entry: " + built[1]);
        closed(p, all - 1, "Back at the top, with the car's last word on its rows");
        check(one.isVisible(), "the row the car switched on is there");

        // leaving the screen with the car's own Back while the page is open
        press(p, SettingsPage.ENTRY);
        press(p, 0);
        SettingsPage.onScreenForTest = true;
        p.rowLeft();
        run();
        check(p.isOpen(), "a row scrolled off does not close the page");
        p.rowCame();
        run();
        check(p.isOpen(), "nor does one that scrolls in");
        SettingsPage.onScreenForTest = false;
        p.rowLeft();
        run();
        p.rowCame();
        run();
        closed(p, all - 1, "left with the car's Back");
        press(p, SettingsPage.ENTRY);
        check(p.isOpen() && p.row(0).title().equals("Demo"), "opens at the first level again");

        // an error inside our part: the factory list is back, ours is gone
        Field broken = SettingsPage.class.getDeclaredField("shown");
        broken.setAccessible(true);
        broken.set(p, null);
        press(p, 0);
        check(!p.isOpen() && factoryShown(p) == all - 1 && !seen(p, SettingsPage.ENTRY)
                && !seen(p, SettingsPage.BACK_ROW) && visibleRows(p) == 0, "after an error the factory list is complete");
        press(p, SettingsPage.ENTRY);
        check(!p.isOpen(), "and ours stays away");

        // no apps, other terminal, off switch
        Files.delete(apps.resolve(app + ".msd"));
        AddonScreenFactory g = new AddonScreenFactory(fw);
        g.createScreen(AddonScreenFactory.SYSTEM_SETTINGS, 0);
        press(g.page, SettingsPage.ENTRY);
        check(visibleRows(g.page) == 1 && g.page.row(0).title().startsWith("No add-ons"),
                "no apps: says so: " + g.page.row(0).title());
        press(g.page, 0);
        press(g.page, SettingsPage.BACK_ROW);
        closed(g.page, all, "Back without apps");
        AddonScreenFactory rear = new AddonScreenFactory(fw);
        rear.createScreen(AddonScreenFactory.SYSTEM_SETTINGS, 1);
        check(rear.page == null, "other terminal untouched");
        Files.createFile(root.resolve("OFF"));
        AddonScreenFactory off = new AddonScreenFactory(fw);
        check(off.createScreen(AddonScreenFactory.SYSTEM_SETTINGS, 0) != null && off.page == null, "Page off: factory screen");
        check(new de.audi.tghu.settings.hmi.Activator() != null, "activator loads");
        System.out.println("PORSCHE_HOST_PASS " + checks);
        System.exit(0);
    }
}
