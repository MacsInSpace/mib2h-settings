/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mhi2.uihook;

import de.vw.mib.view.internal.AbstractViewHandler;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * The one shared hook in the factory AbstractViewHandler, for every mod that draws in the VW menus (CONTRACT.md part 1,
 * hook/HOOK.md). It draws nothing itself. Each mod registers in <HMI dir>/lsd/mhi2-ui.d/<mod>.ext:
 *
 *   api 1
 *   view com.example.MenuHook
 *
 * The class has these public static methods, called on the HMI thread for every view of the menus:
 *   attach(AbstractViewHandler), refresh(AbstractViewHandler), detach(AbstractViewHandler),
 *   failure(AbstractViewHandler, RuntimeException)
 * and, if it makes views of its own, owns(AbstractViewHandler): true keeps the other mods out of that view.
 *
 * attach and refresh run in the order of the file names, detach the other way round: who changed a view last puts it
 * back first. A mod that throws is off until the next start; the others and the factory screens go on. Other words in an
 * .ext file are for the pages (an .msd file, a com.pmcp.ui.ext extension) and are skipped here.
 */
public final class Hook {
    static final String FOLDER = "mhi2-ui.d";
    static final int API = 1;
    static final int MAX_MODS = 16;
    static String logFile = "/tmp/mhi2-ui-hook.log";
    private static final int MAX_LINES = 200;
    private static final String[] NAMES = {"attach", "refresh", "detach"};
    private static Mod[] mods;
    private static int lines;

    private Hook() {
    }

    private static final class Mod {
        String name;
        boolean off;
        final Method[] calls = new Method[NAMES.length];
        Method failure;
        Method owns;
    }

    public static void attach(AbstractViewHandler handler) {
        Mod[] all = mods();
        Object[] args = {handler};
        Mod owner = null;
        for (int i = 0; i < all.length && owner == null; i++) {
            if (all[i].owns != null && Boolean.TRUE.equals(call(all[i], all[i].owns, args))) {
                owner = all[i];
            }
        }
        for (int i = 0; i < all.length; i++) {
            if (owner == null || owner == all[i]) {
                call(all[i], all[i].calls[0], args);
            }
        }
    }

    public static void refresh(AbstractViewHandler handler) {
        Mod[] all = mods();
        Object[] args = {handler};
        for (int i = 0; i < all.length; i++) {
            call(all[i], all[i].calls[1], args);
        }
    }

    /** Also for a mod that is off: what it put into the view must come out again. */
    public static void detach(AbstractViewHandler handler) {
        Mod[] all = mods();
        Object[] args = {handler};
        for (int i = all.length - 1; i >= 0; i--) {
            run(all[i], all[i].calls[2], args);
        }
    }

    public static void failure(AbstractViewHandler handler, RuntimeException error) {
        Mod[] all = mods();
        Object[] args = {handler, error};
        for (int i = 0; i < all.length; i++) {
            run(all[i], all[i].failure, args);
        }
    }

    private static Object call(Mod mod, Method method, Object[] args) {
        return mod.off ? null : run(mod, method, args);
    }

    private static Object run(Mod mod, Method method, Object[] args) {
        try {
            return method.invoke(null, args);
        } catch (InvocationTargetException thrown) {
            off(mod, thrown.getTargetException());
        } catch (Throwable error) {
            off(mod, error);
        }
        return null;
    }

    private static void off(Mod mod, Throwable error) {
        if (!mod.off) {
            mod.off = true;
            log(new StringBuffer(mod.name).append(" off until the next start: ").append(error).toString());
        }
    }

    private static Mod[] mods() {
        if (mods == null) {
            mods = new Mod[0];      // whatever happens below, it is tried once
            try {
                mods = load(folder());
            } catch (Throwable error) {
                log(new StringBuffer("registrations not read: ").append(error).toString());
            }
        }
        return mods;
    }

    private static File folder() {
        String resources = System.getProperty("de.vw.mib.resources.directory");
        File lsd = resources == null || resources.length() == 0 ? null : new File(resources).getParentFile();
        return lsd == null ? null : new File(lsd, FOLDER);
    }

    private static Mod[] load(File dir) {
        String[] names = dir == null ? null : dir.list();
        if (names == null) {
            log("no registrations");
            return new Mod[0];
        }
        Arrays.sort(names);
        Mod[] found = new Mod[MAX_MODS];
        int n = 0;
        for (int i = 0; i < names.length && n < MAX_MODS; i++) {
            if (!names[i].endsWith(".ext")) {
                continue;
            }
            try {
                Mod mod = read(new File(dir, names[i]), names[i].substring(0, names[i].length() - 4));
                if (mod != null) {
                    found[n++] = mod;
                }
            } catch (Throwable error) {
                log(new StringBuffer(names[i]).append(" skipped: ").append(error).toString());
            }
        }
        Mod[] all = new Mod[n];
        System.arraycopy(found, 0, all, 0, n);
        return all;
    }

    /** Null for a registration that has no view line (it is for one of the pages). */
    private static Mod read(File file, String name) throws Exception {
        String api = null;
        String view = null;
        BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(file), "ISO-8859-1"));
        try {
            String line;
            for (int i = 0; i < 64 && (line = in.readLine()) != null; i++) {
                line = line.trim();
                if (line.startsWith("api ")) {
                    api = line.substring(4).trim();
                } else if (line.startsWith("view ")) {
                    view = line.substring(5).trim();
                }
            }
        } finally {
            in.close();
        }
        if (view == null) {
            log(new StringBuffer(name).append(": no view line, for a page").toString());
            return null;
        }
        if (api == null || Integer.parseInt(api) != API) {
            throw new IllegalArgumentException(new StringBuffer("api ").append(api).toString());
        }
        Class type = Class.forName(view);
        Class[] one = {Class.forName("de.vw.mib.view.internal.AbstractViewHandler")};
        Class[] two = {one[0], Class.forName("java.lang.RuntimeException")};
        Mod mod = new Mod();
        mod.name = name;
        for (int i = 0; i < NAMES.length; i++) {
            mod.calls[i] = type.getMethod(NAMES[i], one);
        }
        mod.failure = type.getMethod("failure", two);
        try {
            mod.owns = type.getMethod("owns", one);
        } catch (NoSuchMethodException none) {
            mod.owns = null;
        }
        log(new StringBuffer(name).append(": ").append(view).toString());
        return mod;
    }

    private static void log(String text) {
        if (lines >= MAX_LINES) {
            return;
        }
        try {
            FileOutputStream out = new FileOutputStream(logFile, lines++ > 0);
            try {
                out.write(new StringBuffer(text).append('\n').toString().getBytes());
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
            // diagnostics only
        }
    }
}
