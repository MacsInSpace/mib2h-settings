/* SPDX-License-Identifier: GPL-3.0-or-later. Host test, never installed on the unit. */
package org.mibsettings.audi;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** The rocket in a copy of real scene files: our cell is the rocket, every other pixel and byte is the car's. */
public final class TestRocket {
    static void check(boolean ok, String what) {
        TestAudi.check(ok, what);
    }

    static int find(byte[] b, String name) {
        byte[] n = name.getBytes();
        for (int i = 0; i < 65536 - n.length; i++) {
            if (b[i] == 0 && b[i + 1] == n.length && Arrays.equals(Arrays.copyOfRange(b, i + 2, i + 2 + n.length), n)) return i - 16;
        }
        return -1;
    }

    static BufferedImage image(byte[] b, int record) throws Exception {
        ByteBuffer v = ByteBuffer.wrap(b);
        int at = v.getInt(record) + 4;
        return ImageIO.read(new ByteArrayInputStream(b, at, v.getInt(record + 4)));
    }

    static void same(byte[] car, byte[] copy, String name, BufferedImage rocket, int cell) throws Exception {
        BufferedImage a = image(car, find(car, name));
        BufferedImage b = image(copy, find(copy, name));
        check(a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight() && a.getType() == b.getType(), name + " size");
        int changed = 0;
        for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
            boolean ours = x / cell == MainMenu.SPANNER;
            int want = ours && rocket != null ? rocket.getRGB(x % cell, y) : a.getRGB(x, y);
            if (ours && a.getRGB(x, y) != b.getRGB(x, y)) changed++;
            if ((!ours || rocket != null) && b.getRGB(x, y) != want) check(false, name + " pixel " + x + "," + y);
        }
        check(changed > 500, name + ": our cell is new");
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("mset-rocket");
        UiLog.path = tmp.resolve("ui.log").toString();
        Path icons = Paths.get(System.getProperty("mset.repo"), "system/audi/icons");
        for (String t : new String[] {RocketData.BIG, RocketData.SMALL, RocketData.MIRROR}) {
            check(Arrays.equals(Rocket.decode(t), Base64.getDecoder().decode(t)), "our own base64");
        }
        Rocket.root = "/mnt/app/eso/hmi/lsd/kzbs";
        check(Rocket.fromRoot().equals("../../../../../../dev/shmem/mib-settings-menu.kzb"), "path: " + Rocket.fromRoot());
        check(Paths.get(Rocket.root + "/" + Rocket.fromRoot()).normalize().toString().equals("/dev/shmem/mib-settings-menu.kzb"), "path ends in memory");
        Rocket.root = "/ramdisk/kzbs/";
        check(Paths.get(Rocket.root + "/" + Rocket.fromRoot()).normalize().toString().equals("/dev/shmem/mib-settings-menu.kzb"), "from the ramdisk too");

        String dir = System.getProperty("mset.kzb", "");
        int files = 0;
        long slowest = 0;
        File copy = tmp.resolve("copy.kzb").toFile();
        byte[] last = null;
        if (dir.length() > 0) {
            for (File f : Objects.requireNonNull(new File(dir).listFiles())) {
                if (!f.getName().endsWith(".kzb")) continue;
                byte[] car = Files.readAllBytes(f.toPath());
                long from = System.nanoTime();
                Rocket.build(f, copy);
                slowest = Math.max(slowest, System.nanoTime() - from);
                byte[] now = Files.readAllBytes(copy.toPath());
                check(Arrays.equals(car, Files.readAllBytes(f.toPath())), "the car's file is only read");
                String icon = find(car, "iconAtlas.png") < 0 ? "iconAtlas_g24.png" : "iconAtlas.png";
                int a = find(car, icon);
                int b = find(car, "iconAtlas_reflex.png");
                check(ByteBuffer.wrap(now).getInt(4) == now.length, "size in the header");
                for (int i = 0; i < car.length; i++) {
                    boolean ours = i >= 4 && i < 8 || i >= a && i < a + 8 || i >= b && i < b + 8;
                    if (!ours && car[i] != now[i]) check(false, f.getName() + " byte " + i);
                }
                int cell = image(car, a).getHeight() / 2;
                same(car, now, icon, ImageIO.read(icons.resolve("rocket-" + cell + ".png").toFile()), cell);
                same(car, now, "iconAtlas_reflex.png", null, 88);
                last = car;
                files++;
            }
            check(files > 0, "scene files in " + dir);
            // files we don't know, or broken ones: no copy
            String icon = find(last, "iconAtlas.png") < 0 ? "iconAtlas_g24.png" : "iconAtlas.png";
            for (int cut : new int[] {100, 70000, last.length - 1}) refused(tmp, copy, Arrays.copyOf(last, cut), "cut at " + cut);
            byte[] other = last.clone();
            other[find(last, icon) + 20] = 'x';
            refused(tmp, copy, other, "another name");
            other = last.clone();
            int data = ByteBuffer.wrap(last).getInt(find(last, icon)) + 4;
            for (int i = 0; i < 400; i++) other[data + 4000 + i] = (byte) i;
            refused(tmp, copy, other, "broken picture");
        }
        System.out.println("AUDI_ROCKET_PASS " + TestAudi.checks + " scene files " + files + " slowest ms " + slowest / 1000000);
        System.exit(0);
    }

    static void refused(Path tmp, File copy, byte[] bytes, String what) throws Exception {
        Path bad = tmp.resolve("bad.kzb");
        Files.write(bad, bytes);
        try {
            Rocket.build(bad.toFile(), copy);
        } catch (java.io.IOException expected) {
            check(!copy.exists(), "nothing left: " + what);
            return;
        }
        check(false, "must be refused: " + what);
    }
}
