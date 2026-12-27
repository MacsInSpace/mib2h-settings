/* SPDX-License-Identifier: GPL-3.0-or-later. Host test, never installed on the unit. */
package org.mibsettings.audi;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.view.Screen;
import de.esolutions.hmi.widgets.audi.base.AbstractWidget;
import de.esolutions.hmi.widgets.audi.evo.widgets.MainWizardController;
import de.esolutions.hmi.widgets.audi.evo.widgets.menu.MenuItemController;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;

/** The car's real main menu, built by its real factory through ours. Drawing and the car's own reaction need the car. */
public final class TestMainMenu {
    static final List<Integer> events = new ArrayList<>();

    static MainWizardController menu(Object root) {
        Deque<Object> todo = new ArrayDeque<>();
        todo.add(root);
        while (!todo.isEmpty()) {
            Object w = todo.remove();
            if (w instanceof MainWizardController) return (MainWizardController) w;
            List<?> c = w instanceof AbstractWidget ? ((AbstractWidget) w).getChildren() : null;
            if (c != null) for (Object x : c) if (x != null) todo.add(x);
        }
        throw new IllegalStateException("no main menu");
    }

    static String log() throws Exception {
        return new String(Files.readAllBytes(Paths.get(UiLog.path)));
    }

    /** A terminal object without running its constructor (which needs the unit's graphics): terminal 0. */
    static void terminal(MenuItemController item) throws Exception {
        Field own = AbstractWidget.class.getDeclaredField("terminal");
        Class<?> type = own.getType();
        if (Modifier.isAbstract(type.getModifiers())) type = Class.forName("de.esolutions.hmi.widgets.audi.evo.high.HMITerminalImplMIB2High");
        own.setAccessible(true);
        own.set(item, empty(type));
    }

    static Object empty(Class<?> type) throws Exception {
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
    }

    static KeyEvent press(MenuItemController item, int code) {
        KeyEvent e = new KeyEvent(null, KeyEvent.KEY_PRESSED, code, 0);
        item.keyPressed(e);
        TestAudi.run();
        return e;
    }

    static void check(boolean ok, String what) {
        TestAudi.check(ok, what);
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("mset-main");
        UiLog.path = tmp.resolve("ui.log").toString();
        Path root = Files.createDirectories(tmp.resolve("mibsettings"));
        SettingsPage.appsDir = Files.createDirectories(root.resolve("apps")).toString();
        SettingsPage.offSwitch = tmp.resolve("off").toString();
        IFrameworkAccess fw = (IFrameworkAccess) TestAudi.stub(IFrameworkAccess.class);
        AbstractWidget.setFrameworkAccess(fw);
        Class<?> service = AbstractWidget.class.getMethod("setHMIService", hmiType()).getParameterTypes()[0];
        Object hmi = Proxy.newProxyInstance(TestMainMenu.class.getClassLoader(), new Class<?>[] {service}, (p, m, a) -> {
            if (m.getName().equals("fireSMEvent")) events.add((Integer) a[1]);
            return TestAudi.value(m.getReturnType());
        });
        AbstractWidget.class.getMethod("setHMIService", service).invoke(null, hmi);

        AddonSystemFactory f = new AddonSystemFactory(fw);
        int plain = menu(f.createScreen(MainMenu.SCREEN, 0)).getChildren().size();
        check(log().contains("MAIN_MENU_OFF") && !SettingsPage.mainMenuOn(), "off until switched on");
        Path conf = root.resolve("mib-settings.conf");
        Files.write(conf, "# x\nMAIN_MENU_ITEM=0\n".getBytes());
        check(!SettingsPage.mainMenuOn(), "0 is off");
        Files.write(conf, "# x\nMAIN_MENU_ITEM=1\n".getBytes());
        Files.createFile(root.resolve("OFF"));
        List<?> stock = menu(f.createScreen(MainMenu.SCREEN, 0)).getChildren();
        check(stock.size() == plain, "page off: factory main menu, whatever the other switch says");
        Files.delete(root.resolve("OFF"));
        List<?> rear = menu(f.createScreen(MainMenu.SCREEN, 1)).getChildren();
        check(rear.size() == stock.size(), "other terminal untouched");

        List<?> items = menu(f.createScreen(MainMenu.SCREEN, 0)).getChildren();
        check(items.size() == stock.size() + 1, "one item more: " + stock.size() + " -> " + items.size() + "\n" + log());
        MainMenu ours = (MainMenu) items.get(items.size() - 1);
        MenuItemController settings = null;
        for (int i = 0; i < stock.size(); i++) {
            MenuItemController a = (MenuItemController) stock.get(i);
            MenuItemController b = (MenuItemController) items.get(i);
            check(a.getEvent() == b.getEvent() && a.getLabelId() == b.getLabelId() && a.getWidgetID() == b.getWidgetID(),
                    "factory item " + i + " unchanged");
            check(b.getLabelId() != MainMenu.TEXT, "our text id is free");
            check(b.getWidgetID() != MainMenu.ENTRY && b.getWidgetID() >= 0, "no factory item uses our picture entry");
            if (b.getEvent() == 1534) settings = b;
        }
        check(settings != null && ours.getEvent() == 1534 && ours.getWidgetID() == -1
                && lockable(ours).equals(lockable(settings)) && ours.getType() == settings.getType()
                && Arrays.equals(ours.getColorIndices(), settings.getColorIndices()) && ours.isVisible(), "like Settings");
        check(f.getText(ours.getLabelId(), 0).equals("Add-on settings")
                && f.getText(ours.getLabelId(), 1).equals("Add-on settings"), "its text");
        check(f.getText(settings.getLabelId()) != null && !f.getText(settings.getLabelId()).equals("Add-on settings"),
                "the others keep theirs");

        // the picture, with the table of every screen layout in this firmware
        check(Arrays.equals(ours.getBitmapIndices(), new int[] {9, 9}), "no table yet: the picture of Settings");
        int spanners = 0;
        for (String layout : new String[] {"HighScale", "HighQ7", "HighB9", "High", "MMICombiTT", "MMICombiR8", "HighMMICombi", "Std"}) {
            Class<?> type;
            try {
                type = Class.forName("de.esolutions.hmi.widgets.audi.evo.high.LayoutMIB2" + layout);
            } catch (ClassNotFoundException none) {
                continue;
            }
            int[][] t = (int[][]) type.getMethod("getMainWizardIconDecoratorMapping").invoke(empty(type));
            int[][] was = new int[t.length][];
            for (int i = 0; i < t.length; i++) was[i] = t[i].clone();
            boolean spanner = MainMenu.spanner(t);
            boolean free = !layout.equals("Std"); // and not where the car's own table shows the spanner (K1074, K1075)
            // layouts share one table: entry 11 may be ours already
            for (int i = 0; i < was.length; i++) free &= was[i][0] != 16 || i == MainMenu.ENTRY;
            check(spanner == free && MainMenu.spanner(t) == spanner, "spanner in " + layout);
            for (int i = 0; i < t.length; i++) {
                check(Arrays.equals(t[i], spanner && i == MainMenu.ENTRY ? new int[] {16, 9} : was[i]), layout + " entry " + i);
            }
            if (spanner) spanners++;
        }
        System.out.println("PICTURE " + (spanners > 0 ? "spanner" : "gears, as Settings"));
        check(!MainMenu.spanner(null) && !MainMenu.spanner(new int[3][2]), "layouts with the spanner");

        terminal(ours);
        terminal(settings);
        // the settings screen never comes: the car's event is sent, the search ends
        press(ours, 17);
        check(events.equals(Arrays.asList(1534)) && log().contains("MAIN_MENU_NO_PAGE") && !SettingsPage.isWanted(),
                "event sent, given up: " + events);
        press(ours, 15);
        check(events.size() == 1 && TestAudi.queue.isEmpty(), "other keys do nothing here");

        AddonScreenFactory s = new AddonScreenFactory(fw);
        TestAudi.mmi(s, 0);
        SettingsPage p = TestAudi.pageOf(s);
        // the screen comes up after the press: it tells the page, nothing looks for it
        p.connected(p.row(-1));
        TestAudi.run();
        check(!p.isOpen(), "the screen alone opens nothing");
        ours.keyPressed(new KeyEvent(null, KeyEvent.KEY_PRESSED, 17, 0));
        p.connected(p.row(0));
        check(SettingsPage.isWanted() && !p.isOpen(), "only the row that is always there counts");
        p.connected(p.row(-1));
        check(!p.isOpen(), "not while the screen is being put up");
        TestAudi.run();
        check(p.isOpen() && !SettingsPage.isWanted() && TestAudi.visibleRows(p) == 1, "opens once the screen is up");
        TestAudi.key(p.row(0), 15);
        check(!p.isOpen(), "and closes");
        events.remove(events.size() - 1);
        // it was up all the time: opened when the waiting ends
        SettingsPage.onScreenForTest = true;
        press(settings, 17);
        check(events.size() == 2 && !p.isOpen(), "the factory's Settings opens the factory list");
        press(ours, 17);
        check(p.isOpen() && TestAudi.visibleRows(p) == 1, "our item opens the page");
        check(TestAudi.count(TestAudi.factoryState(p)) == 0, "factory rows hidden");
        // left with a menu key and opened again: the factory rows must not be forgotten
        press(ours, 17);
        check(p.isOpen(), "open again");
        KeyEvent back = TestAudi.key(p.row(0), 15);
        check(!back.isConsumed() && !p.isOpen(), "Back at the top is the car's, and the page closes");
        KeyEvent up = new KeyEvent(null, KeyEvent.KEY_RELEASED, 15, 0);
        p.row(0).keyReleased(up);
        check(!up.isConsumed(), "its release too");
        check(TestAudi.count(TestAudi.factoryState(p)) == 9 && p.row(-1).isVisible(), "factory rows are back");
        TestAudi.key(p.row(-1), 17);
        check(p.isOpen() && TestAudi.key(p.row(0), 15).isConsumed() && !p.isOpen(), "opened from the row: Back stays there");
        check(new de.audi.tghu.system.hmi.Activator() != null, "system activator loads");
        // @ROCKET@ begin
        paths(f);
        // @ROCKET@ end
        System.out.println("AUDI_MAIN_MENU_PASS " + TestAudi.checks + " factory items " + stock.size());
        System.exit(0);
    }

    // @ROCKET@ begin
    static void set(Object on, Class<?> in, String field, Object value) throws Exception {
        Field x = in.getDeclaredField(field);
        x.setAccessible(true);
        x.set(on, value);
    }

    static String ask(AddonSystemFactory f, Object id) throws Exception {
        return id instanceof String ? (String) AddonSystemFactory.class.getMethod("getKzbPath", String.class).invoke(f, id)
                : (String) AddonSystemFactory.class.getMethod("getKzbPath", int.class, int.class).invoke(f, id, 0);
    }

    /** The A4 (K3346) of cluster-map issue 169: we look before the car has its terminals. Then it comes up step by step. */
    static void early(AddonSystemFactory f, Object registry, Object terminal) throws Exception {
        Class<?> base = de.esolutions.hmi.widgets.audi.base.HMITerminalImpl.class;
        Rocket.root = Files.createTempDirectory("mset-kzb").toString();
        Rocket.wait = 20L;
        set(null, Rocket.class, "asked", false);
        set(registry, registry.getClass(), "currentSkin", null);
        String before = log();
        Rocket.start(f);
        Thread.sleep(100);
        set(registry, registry.getClass(), "currentSkin", "x");
        Thread.sleep(100);
        Field all = registry.getClass().getDeclaredField("allTerminals");
        all.setAccessible(true);
        Object[] list = (Object[]) java.lang.reflect.Array.newInstance(de.audi.atip.hmi.HMITerminal.class, 8);
        @SuppressWarnings("unchecked") Map<Object, Object> map = (Map<Object, Object>) all.get(registry);
        map.put("x", list);
        Thread.sleep(100);
        list[0] = terminal;
        Thread.sleep(100);
        check(!((de.audi.atip.hmi.HMITerminal) terminal).isStarted() && log().equals(before), "waits for the car, starts nothing: " + log());
        set(terminal, base, "started", true);
        Thread.sleep(100);
        check(log().equals(before), "no layout yet: still waits: " + log());
        Object layout = null;
        for (String n : new String[] {"HighScale", "HighQ7", "High", "MMICombiTT", "HighMMICombi"}) {
            try {
                layout = empty(Class.forName("de.esolutions.hmi.widgets.audi.evo.high.LayoutMIB2" + n));
                break;
            } catch (ClassNotFoundException none) {
                continue;
            }
        }
        for (Field x : base.getDeclaredFields()) {
            if (x.getType().getName().endsWith(".Layout")) {
                x.setAccessible(true);
                x.set(terminal, layout);
            }
        }
        for (int i = 0; i < 100 && !log().contains("ROCKET_NO"); i++) Thread.sleep(20);
        check(log().contains("ROCKET_NO_FILE"), "goes to work once the car is up: " + log());
        set(null, Rocket.class, "asked", true); // ends the thread
        Thread.sleep(100);
    }

    /** What the car is told when it asks for its scene file. */
    static void paths(AddonSystemFactory f) throws Exception {
        Class<?> impl = Class.forName("de.esolutions.hmi.widgets.audi.evo.high.HMITerminalImplMIB2High");
        Object terminal = empty(impl);
        Field helper = de.esolutions.hmi.widgets.audi.base.HMITerminalImpl.class.getDeclaredField("kzbMappingHelper");
        boolean named = helper.getType().getMethod("get", int.class).getReturnType() == String.class;
        Object menu = named ? (Object) "MAINWIZARD_AU370.kzb" : (Object) Integer.valueOf(124);
        Object other = named ? (Object) "SEAT.kzb" : (Object) Integer.valueOf(7);
        helper.setAccessible(true);
        helper.set(terminal, Proxy.newProxyInstance(TestMainMenu.class.getClassLoader(), new Class<?>[] {helper.getType()},
                (p, m, a) -> m.getName().equals("get") ? ((Integer) a[0] == 9 ? menu : other) : null));
        List<String> car = Collections.synchronizedList(new ArrayList<>()); // what we asked the car: getTerminal has side effects
        IFrameworkAccess plain = (IFrameworkAccess) TestAudi.stub(IFrameworkAccess.class);
        Object registry = Class.forName("de.audi.tghu.fwhmi.HMITerminalRegistry").getConstructor(IFrameworkAccess.class).newInstance(plain);
        IFrameworkAccess up = (IFrameworkAccess) Proxy.newProxyInstance(TestMainMenu.class.getClassLoader(), new Class<?>[] {IFrameworkAccess.class},
                (p, m, a) -> m.getName().equals("getHMITerminalRegistry") ? registry : m.getName().equals("getHMIService") ? Hmi.service
                        : m.invoke(plain, a));
        set(null, Hmi.class, "framework", up);
        Hmi.service = (de.audi.atip.hmi.HMIService) Proxy.newProxyInstance(TestMainMenu.class.getClassLoader(),
                new Class<?>[] {de.audi.atip.hmi.HMIService.class}, (p, m, a) -> {
                    car.add(m.getName());
                    return TestAudi.value(m.getReturnType());
                });
        early(f, registry, terminal);
        Rocket.root = "/mnt/app/eso/hmi/lsd/kzbs";
        set(null, Rocket.class, "factory", null);
        String own = ask(f, menu);
        check(own.endsWith(".kzb") && !own.contains("shmem"), "switched off: the car's own answer: " + own);
        set(null, Rocket.class, "factory", f);
        check(!ask(f, other).contains("shmem"), "other scene files are not ours");
        for (int round = 0; round < 3; round++) {
            set(null, Rocket.class, "asked", false);
            set(null, Rocket.class, "given", false);
            set(null, Rocket.class, "madeFor", round == 0 ? null : round == 1 ? "another car's" : own);
            String first = ask(f, menu);
            check(round == 2 ? first.equals(Rocket.fromRoot()) : first.equals(own), "round " + round + ": " + first);
            check(ask(f, menu).equals(own) && ask(f, menu).equals(own), "asked again: the car's own file, for good");
        }
        check(car.isEmpty(), "never asks the car for its terminal: " + car);
        check(log().contains("ROCKET_LATE") && log().contains("ROCKET_GIVEN") && log().contains("ROCKET_REFUSED"), "said so in the log");
    }
    // @ROCKET@ end

    /** Older firmwares don't have it. */
    static Object lockable(MenuItemController item) throws Exception {
        try {
            return MenuItemController.class.getMethod("isLockable").invoke(item);
        } catch (NoSuchMethodException none) {
            return "none";
        }
    }

    static Class<?> hmiType() {
        for (java.lang.reflect.Method m : AbstractWidget.class.getMethods())
            if (m.getName().equals("setHMIService")) return m.getParameterTypes()[0];
        throw new IllegalStateException();
    }
}
