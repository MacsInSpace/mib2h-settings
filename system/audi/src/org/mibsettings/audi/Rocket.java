/* SPDX-License-Identifier: GPL-3.0-or-later */
package org.mibsettings.audi;

import de.esolutions.hmi.widgets.audi.base.HMITerminalImpl;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The rocket for our item in the main menu. The menu's pictures are one strip inside the car's scene file. This makes
 * a copy of that file in memory (/dev/shmem, gone at the next start) with the rocket in place of the spanner no item
 * uses, and names the copy when the car asks for the file. The car's own file is only read.
 *
 * Never in the way: it is made in the background, and only used if it is complete when the car asks. If the car asks a
 * second time it didn't like our copy (it asks once when all is well), and gets its own file.
 */
final class Rocket implements Runnable {
    private static final int WIZARD = 9;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    static long wait = 2000L; // shorter in the host test
    private static final int TRIES = 150;
    static String folder = "/dev/shmem";
    static final String NAME = "mib-settings-menu.kzb";
    static String root = System.getProperty("KzbRoot");

    private static AddonSystemFactory factory;
    private static String madeFor;
    private static boolean asked;
    private static boolean given;
    private static boolean told;

    private Rocket() {
    }

    static void start(AddonSystemFactory from) {
        factory = from;
        Thread t = new Thread(new Rocket(), "mib-settings-rocket");
        t.setPriority(Thread.MIN_PRIORITY);
        t.setDaemon(true);
        t.start();
    }

    /** The scene file depends on the car's coding, which may come after us: look every 2 s until the menu was shown. */
    public void run() {
        try {
            String last = null;
            for (int i = 0; i < TRIES && !wasAsked(); i++) {
                String now = null;
                try {
                    HMITerminalImpl terminal = terminal(true);
                    if (terminal != null && terminal.getKzbMappingHelper() != null && terminal.getLayout() != null) {
                        if (!MainMenu.spanner(terminal.getLayout().getMainWizardIconDecoratorMapping())) {
                            UiLog.log("ROCKET_NONE this car's menu uses the spanner itself");
                            return;
                        }
                        now = factory.factoryKzbPath(terminal.getKzbMappingHelper().get(WIZARD));
                    }
                } catch (Exception early) { // the car is still starting: look again
                    if (!told) {
                        told = true;
                        UiLog.log("ROCKET_WAITS", early);
                    }
                }
                if (now != null && !now.equals(last)) {
                    last = now;
                    prepare(now);
                }
                Thread.sleep(wait);
            }
        } catch (Throwable error) {
            UiLog.log("ROCKET_FAILED", error);
        }
    }

    /**
     * The main screen's terminal, or null while there is none. Only looked up in the car's list: its own getTerminal
     * reports an error to the car if asked too early, and would start the terminal from our thread.
     */
    private static HMITerminalImpl terminal(boolean started) throws Exception {
        Object registry = Hmi.terminals();
        if (registry == null) {
            return null;
        }
        Object skin = field(registry, "currentSkin");
        Object all = skin == null ? null : ((Map) field(registry, "allTerminals")).get(skin);
        Object t = all == null ? null : ((Object[]) all)[0];
        return t instanceof HMITerminalImpl && (!started || ((HMITerminalImpl) t).isStarted()) ? (HMITerminalImpl) t : null;
    }

    private static Object field(Object of, String name) throws Exception {
        Field f = of.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    private static synchronized boolean wasAsked() {
        return asked;
    }

    private static synchronized void made(String path) {
        madeFor = path;
    }

    static void prepare(String path) {
        made(null);
        long from = System.currentTimeMillis();
        try {
            File car = new File(root, path);
            if (!car.isFile()) {
                UiLog.log("ROCKET_NO_FILE", path);
                return;
            }
            build(car, new File(folder, NAME));
            made(path);
            UiLog.log(new StringBuffer("ROCKET_READY ").append(path).append(" ms=")
                    .append(System.currentTimeMillis() - from).toString());
        } catch (Throwable error) {
            UiLog.log("ROCKET_NOT_MADE", error);
        }
    }

    /** The car asks where a scene file is; own = its own answer. */
    static synchronized String path(@KZB@ id, int terminal, String own) {
        try {
            if (factory == null || terminal != 0 || own == null) {
                return own;
            }
            HMITerminalImpl t = terminal(false);
            if (t == null || t.getKzbMappingHelper() == null
                    || !String.valueOf(t.getKzbMappingHelper().get(WIZARD)).equals(String.valueOf(id))) {
                return own;
            }
            if (asked) {
                if (given) {
                    given = false;
                    UiLog.log("ROCKET_REFUSED the car asked again and gets its own file");
                }
                return own;
            }
            asked = true;
            if (!own.equals(madeFor)) {
                UiLog.log("ROCKET_LATE the menu was asked for first: spanner until the next start");
                return own;
            }
            given = true;
            UiLog.log("ROCKET_GIVEN");
            return fromRoot();
        } catch (Throwable error) {
            UiLog.log("ROCKET_PATH_FAILED", error);
            return own;
        }
    }

    /** The car puts its scene folder in front of every name: go up from there. */
    static String fromRoot() {
        StringBuffer up = new StringBuffer();
        for (int i = 0; i < root.length(); i++) {
            if (root.charAt(i) == '/' && i + 1 < root.length() && root.charAt(i + 1) != '/') {
                up.append("../");
            }
        }
        return up.append(folder.substring(1)).append('/').append(NAME).toString();
    }

    /** Row by row: the menu software has 40 MB for everything. */
    static void build(File car, File copy) throws IOException {
        RandomAccessFile in = new RandomAccessFile(car, "r");
        RandomAccessFile out = null;
        boolean done = false;
        try {
            int size = (int) in.length();
            byte[] head = new byte[Math.min(size, 65536)];
            in.readFully(head);
            need(size > 65536 && head[0] == '.' && head[1] == 'K' && head[2] == 'Z' && head[3] == 'B'
                    && number(head, 4) == size, "not a scene file we know");
            int icons = record(head, "iconAtlas.png");
            if (icons < 0) {
                icons = record(head, "iconAtlas_g24.png"); // A3 and the other newer ones
            }
            int mirror = record(head, "iconAtlas_reflex.png");
            need(icons >= 0 && mirror >= 0, "no such picture");
            copy.delete();
            out = new RandomAccessFile(copy, "rw");
            in.seek(0L);
            byte[] block = new byte[16384];
            for (int left = size; left > 0;) {
                int n = in.read(block, 0, Math.min(left, block.length));
                need(n > 0, "short file");
                out.write(block, 0, n);
                left -= n;
            }
            strip(in, out, head, icons, 4);
            strip(in, out, head, mirror, 3);
            int end = (int) out.getFilePointer();
            out.seek(4L);
            out.writeInt(end);
            need(out.length() == end, "copy is not complete");
            done = true;
        } finally {
            in.close();
            if (out != null) {
                out.close();
            }
            if (!done) {
                copy.delete();
            }
        }
    }

    /** place, length, 10, 0, length of the name, name: where this picture is in the file; -1: not there. */
    private static int record(byte[] head, String name) throws IOException {
        int found = -1;
        for (int i = 16; i + 2 + name.length() <= head.length; i++) {
            if (head[i] != 0 || head[i + 1] != name.length()) {
                continue;
            }
            int k = 0;
            while (k < name.length() && head[i + 2 + k] == name.charAt(k)) {
                k++;
            }
            if (k == name.length()) {
                need(found < 0, "picture named twice");
                found = i - 16;
            }
        }
        need(found < 0 || number(head, found + 8) == 10 && number(head, found + 12) == 0, "another kind of record");
        return found;
    }

    /** Writes the strip with our picture in its cell at the end of the copy, and points its record there. */
    private static void strip(RandomAccessFile in, RandomAccessFile out, byte[] head, int record, int bytes)
            throws IOException {
        int at = number(head, record) + 4;
        int length = number(head, record + 4);
        byte[] start = new byte[33];
        in.seek(at);
        in.readFully(start);
        for (int i = 0; i < 8; i++) {
            need(start[i] == PNG[i], "not a picture");
        }
        int width = number(start, 16);
        int height = number(start, 20);
        need(number(start, 8) == 13 && start[24] == 8 && start[25] == (bytes == 4 ? 6 : 2) && start[26] == 0
                && start[27] == 0 && start[28] == 0, "another kind of picture");
        int cell = bytes == 4 ? height / 2 : 88;
        need(bytes == 4 ? height == 176 || height == 156 : height == 140, "another picture size");
        need(width % cell == 0 && width / cell > MainMenu.SPANNER && width / cell < 30, "another number of pictures");
        InputStream ours = new InflaterInputStream(new ByteArrayInputStream(decode(bytes == 3 ? RocketData.MIRROR
                : cell == 88 ? RocketData.BIG : RocketData.SMALL)));

        int place = (int) out.length();
        out.seek(place);
        out.writeInt(0);
        out.write(start);
        InputStream packed = new InflaterInputStream(new Idat(in, at + 33, at + length));
        Deflater fast = new Deflater(Deflater.BEST_SPEED);
        DeflaterOutputStream pack = new DeflaterOutputStream(new Chunks(out), fast, 8192);
        int row = width * bytes;
        byte[] now = new byte[row];
        byte[] above = new byte[row];
        byte[] aboveNew = new byte[row];
        byte[] line = new byte[row + 1];
        byte[] rocket = new byte[cell * bytes];
        for (int y = 0; y < height; y++) {
            int filter = packed.read();
            fill(packed, now, row);
            unfilter(filter, now, above, bytes);
            System.arraycopy(now, 0, above, 0, row);
            fill(ours, rocket, rocket.length);
            System.arraycopy(rocket, 0, now, MainMenu.SPANNER * rocket.length, rocket.length);
            line[0] = 2;
            for (int i = 0; i < row; i++) {
                line[i + 1] = (byte) (now[i] - aboveNew[i]);
            }
            pack.write(line, 0, line.length);
            byte[] swap = aboveNew;
            aboveNew = now;
            now = swap;
        }
        pack.close();
        fast.end();
        chunk(out, "IEND", new byte[0], 0);
        int end = (int) out.getFilePointer();
        out.seek(record);
        out.writeInt(place);
        out.writeInt(end - place - 4);
        out.seek(end);
    }

    static void unfilter(int filter, byte[] now, byte[] above, int bytes) throws IOException {
        need(filter >= 0 && filter <= 4, "unknown picture filter");
        for (int i = 0; filter > 0 && i < now.length; i++) {
            int left = i < bytes ? 0 : now[i - bytes] & 255;
            int up = above[i] & 255;
            int add;
            if (filter == 1) {
                add = left;
            } else if (filter == 2) {
                add = up;
            } else if (filter == 3) {
                add = (left + up) / 2;
            } else {
                int corner = i < bytes ? 0 : above[i - bytes] & 255;
                int a = Math.abs(up - corner);
                int b = Math.abs(left - corner);
                int c = Math.abs(left + up - 2 * corner);
                add = a <= b && a <= c ? left : b <= c ? up : corner;
            }
            now[i] = (byte) (now[i] + add);
        }
    }

    private static void fill(InputStream from, byte[] to, int length) throws IOException {
        for (int have = 0; have < length;) {
            int n = from.read(to, have, length - have);
            need(n > 0, "picture ends early");
            have += n;
        }
    }

    static void chunk(RandomAccessFile out, String kind, byte[] data, int length) throws IOException {
        byte[] name = {(byte) kind.charAt(0), (byte) kind.charAt(1), (byte) kind.charAt(2), (byte) kind.charAt(3)};
        CRC32 sum = new CRC32();
        sum.update(name);
        sum.update(data, 0, length);
        out.writeInt(length);
        out.write(name);
        out.write(data, 0, length);
        out.writeInt((int) sum.getValue());
    }

    static byte[] decode(String text) {
        int length = text.length() / 4 * 3;
        while (text.charAt(text.length() - 1 - (text.length() / 4 * 3 - length)) == '=') {
            length--;
        }
        byte[] out = new byte[length];
        int bits = 0;
        int have = 0;
        int to = 0;
        for (int i = 0; i < text.length() && to < length; i++) {
            char c = text.charAt(i);
            int v = c >= 'a' ? c - 'a' + 26 : c >= 'A' ? c - 'A' : c >= '0' ? c - '0' + 52 : c == '+' ? 62 : 63;
            bits = bits << 6 | v;
            have += 6;
            if (have >= 8) {
                have -= 8;
                out[to++] = (byte) (bits >> have);
            }
        }
        return out;
    }

    static int number(byte[] b, int at) {
        return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
    }

    static void need(boolean ok, String what) throws IOException {
        if (!ok) {
            throw new IOException(what);
        }
    }

    /** What is in the picture's data chunks. */
    private static final class Idat extends InputStream {
        private final RandomAccessFile file;
        private final int end;
        private int at;
        private int left;

        Idat(RandomAccessFile from, int start, int stop) {
            file = from;
            at = start;
            end = stop;
        }

        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 1 ? -1 : one[0] & 255;
        }

        public int read(byte[] to, int from, int length) throws IOException {
            byte[] head = new byte[8];
            while (left == 0) {
                if (at + 12 > end) {
                    return -1;
                }
                file.seek(at);
                file.readFully(head);
                int size = number(head, 0);
                need(size >= 0 && size <= end - at - 12, "broken picture");
                if (head[4] == 'I' && head[5] == 'D') {
                    left = size;
                    at += 8;
                } else {
                    at += 12 + size;
                }
            }
            file.seek(at);
            int n = file.read(to, from, Math.min(length, left));
            need(n > 0, "short file");
            at += n;
            left -= n;
            if (left == 0) {
                at += 4;
            }
            return n;
        }
    }

    private static final class Chunks extends OutputStream {
        private final RandomAccessFile file;

        Chunks(RandomAccessFile to) {
            file = to;
        }

        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        public void write(byte[] data, int from, int length) throws IOException {
            need(from == 0, "whole blocks only");
            chunk(file, "IDAT", data, length);
        }
    }
}
