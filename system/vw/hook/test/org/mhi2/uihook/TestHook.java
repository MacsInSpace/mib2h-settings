/* SPDX-License-Identifier: GPL-3.0-or-later. Host test, never installed on the unit. */
package org.mhi2.uihook;

import de.vw.mib.view.internal.AbstractViewHandler;
import java.nio.file.Files;
import java.nio.file.Path;

/** The shared hook with several mods on it. Usage: TestHook <empty folder> */
public final class TestHook {
    static final StringBuilder SEEN = new StringBuilder();
    static int checks;

    public static final class A {
        public static void attach(AbstractViewHandler h) { SEEN.append("A+ "); }
        public static void refresh(AbstractViewHandler h) { SEEN.append("Ar "); }
        public static void detach(AbstractViewHandler h) { SEEN.append("A- "); }
        public static void failure(AbstractViewHandler h, RuntimeException e) { SEEN.append("Af "); }
    }

    public static final class B {
        static boolean mine;
        static boolean broken;
        public static boolean owns(AbstractViewHandler h) { return mine; }
        public static void attach(AbstractViewHandler h) { SEEN.append("B+ "); }
        public static void refresh(AbstractViewHandler h) {
            if (broken) throw new NoClassDefFoundError("test");
            SEEN.append("Br ");
        }
        public static void detach(AbstractViewHandler h) { SEEN.append("B- "); }
        public static void failure(AbstractViewHandler h, RuntimeException e) { SEEN.append("Bf "); }
    }

    /** One method missing: not a page. */
    public static final class Half {
        public static void attach(AbstractViewHandler h) { SEEN.append("H+ "); }
    }

    static void life(String want, String what) {
        SEEN.setLength(0);
        Hook.attach(null);
        Hook.refresh(null);
        Hook.detach(null);
        check(SEEN.toString().equals(want), what + ": " + SEEN);
    }

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new IllegalStateException("FAIL " + what);
        }
        checks++;
    }

    static void ext(Path dir, String name, String text) throws Exception {
        Files.write(dir.resolve(name), text.getBytes("US-ASCII"));
    }

    public static void main(String[] args) throws Exception {
        Path lsd = Path.of(args[0]);
        Path dir = Files.createDirectories(lsd.resolve("mhi2-ui.d"));
        Hook.logFile = lsd.resolve("hook.log").toString();
        System.setProperty("de.vw.mib.resources.directory", lsd + "/Resources/");
        String me = "org.mhi2.uihook.TestHook$";
        ext(dir, "b.ext", "# second\napi 1\nview " + me + "B\n");
        ext(dir, "a.ext", "view " + me + "A\r\napi 1\r\n");
        ext(dir, "c.ext", "api 2\nview " + me + "A\n");
        ext(dir, "d.ext", "api 1\nview no.such.Page\n");
        ext(dir, "e.ext", "api 1\nmsd /mnt/app/x/x.msd\n");
        ext(dir, "f.ext", "api 1\nview " + me + "Half\n");
        ext(dir, "a.ext.old", "api 1\nview " + me + "A\n");
        life("A+ B+ Ar Br B- A- ", "file order in, the other way out; bad registrations and other files skipped");
        B.mine = true;
        life("B+ Ar Br B- A- ", "a mod's own view is attached by that mod only");
        B.mine = false;
        SEEN.setLength(0);
        Hook.failure(null, new IllegalStateException("x"));
        check(SEEN.toString().equals("Af Bf "), "failure reaches all: " + SEEN);
        B.broken = true;
        life("A+ B+ Ar B- A- ", "a mod that throws still gets its detach, the other goes on");
        B.broken = false;
        life("A+ Ar B- A- ", "and stays off until the next start");
        String log = new String(Files.readAllBytes(Path.of(Hook.logFile)));
        for (String s : new String[] {"c.ext skipped", "d.ext skipped", "e: no view line", "f.ext skipped", "b off until the next start"}) {
            check(log.indexOf(s) >= 0, "log says: " + s);
        }
        System.out.println("UI_HOOK_PASS " + checks);
    }
}
