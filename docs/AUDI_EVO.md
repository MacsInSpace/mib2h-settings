# Newer Audi front-end (A3 8V AU37x, A4 B9 generation AUG22)

Status: test build, 2026-12-20. Host tests pass for both firmwares. **In the car (December 2026, both firmwares):**
the "Add-on settings" row shows in MMI settings and opens the registered apps and their groups, a saved
setting is kept after a restart, and Back returns to the factory menu.
Source: `system/audi/`. Firmwares: `system/audi/CARS` (P5089, K3346). Others are refused.

## What it does

MENU > Settings > MMI settings gets one more row, "Add-on settings". It opens the apps that
registered an `.msd`, then their groups and settings, in the same menu. A setting opens its
choices; a press saves through `mset.sh` and shows what the file holds afterwards. Back goes up.

Since 26 December 2026 also in the main menu if switched on, **not yet tried in a car**: MENU gets "Add-on
settings" as its last item, after Settings, with a rocket.

## Main menu item

- As for the settings screen: our copy-in-function of `de.audi.tghu.system.hmi.Activator` returns a
  subclass of the factory's `SystemScreenFactory`, or the factory's own if ours fails. Screen 46 (terminal 0)
  is built by the factory, then `MainMenu` is added to its `MainWizardController`. No event handling of the
  car is replaced.
- It sends event 1534, the one of the factory's Settings item. The car then goes to Settings, which starts on
  screen 1100040, where our page is. Our row there is told by the car when the
  screen is up (`afterConnected`) and opens the page; after 3 s it is given up. If anything fails the user is simply in Settings.
- Opened this way, Back on the first list is left to the car. Opened from the row, Back returns to the rows.
- **Picture.** The menu's pictures are one PNG strip (`iconAtlas.png`) in the Kanzi scene file
  `lsd/kzbs/<skin>/MAINWIZARD_<car>.kzb` (older trains: numbered files): RGBA, cells of 78 x 78 (A3) or
  88 x 88 (the others), upper row = normal in silver, lower row = selected, in the item's colour. 20 cells, 21 where
  Baidu CarLife is included. A second strip `iconAtlas_reflex.png` (RGB, 140 high) holds the reflections.
  A table in the layout class maps item number -> cell, background. Cell 16, a spanner, is in every strip we
  read and in no table except K1074/K1075: we point the unused entry 11 at it, in memory. On an unknown
  table the gears of Settings are used.
- Host tests build the real main menu of all 28 firmwares in TRAINS with the jar each one gets.
- **Off until switched on**: `MAIN_MENU_ITEM` in `lsd/mibsettings/mib-settings.conf`, set from the page (This menu >
  Item in the main menu) or the green menu (6 / 7), both through `mset.sh`. Read when the menu is built: restart
  the unit after a change. "Page off" switches this off too.
- **Rocket** (`Rocket.java`, our own drawing `system/audi/icons/rocket.svg`): the strip can't be changed while the menu
  runs, and we never touch the car's scene file. With the item on, a thread copies the scene file to
  `/dev/shmem/mib-settings-menu.kzb` at the start, writes the two strips again behind it with the rocket in cell 16, and
  points their two records there. `getKzbPath` of our factory names the copy when the car asks. All of it is gone after
  a restart. The strips are done row by row, for the 40 MB the menu software has.
- The copy is used only if it is ready when the car first asks; asked a second time, the car gets its own file. Then,
  and with any file that isn't exactly as known, the item keeps the spanner. In the page log: `ROCKET_READY`,
  `ROCKET_GIVEN`, `ROCKET_LATE`, `ROCKET_REFUSED`, `ROCKET_NOT_MADE`.
- **First car test** (A4 `K3346`, cluster-map issue 169, 2026-12-26): the item, opening the page and Back work. The picture was the
  spanner: `ROCKET_FAILED NullPointerException`. Our thread asked `getHMITerminal(0)` before the car had made its terminals,
  and gave up. That call is not harmless either: too early it reports an error to the car (`handleError`), and it starts a
  terminal that isn't started yet, from our thread. Now `Rocket` only reads the car's list of terminals
  (`HMITerminalRegistry`: `currentSkin`, `allTerminals`, the same names on all 46 Audi and Porsche firmwares we have) and waits
  until the car has started terminal 0. `ROCKET_WAITS` in the log = it looked too early once, and looked again.
- No rocket: K1074, K1075, K1083 (their menu uses the spanner itself: gears), and the TT and R8 below. The scene files
  of the other 19 firmwares (66 different ones) pass `TestRocket`: every byte and pixel but ours is unchanged. The test
  needs the files in a folder outside this repository: `MSET_KZB=<folder> system/audi/build.sh ...`.
- **TT and R8** (all 12 AU43x and AU62x trains): the whole MMI is in the driver's display. Photos of a TT (`P5098`,
  cluster-map issue 99) show the same carousel there, with the car, the item pictures and the colours. But the menu
  software doesn't seem to draw it: on P5098, P5099, P5124, P5125, P5180, P5181 it names an empty scene (`EMPTY.kzb`),
  and it tells the display which of a fixed list of items are there (`kombisync2 MenuState`: tone, connect, smartphone,
  system settings...). So the display draws the menu with its own pictures and texts, and there is no place in that list for an item
  of ours. Not tried in a car. The six older ones (K1074, K1075, K1083, K2569, K2588, K3331) still have a scene with the
  pictures, perhaps a leftover. The row in MMI settings is not affected: that is the way in on a TT or R8.
- So the carousel is certain on 16 of the 28 firmwares (AUG22, AU37x, AU276).

## How the settings row works

- The jar holds a copy-in-function of `de.audi.tghu.settings.hmi.Activator` (our own source). It
  returns a subclass of the factory's `SettingsScreenFactory`, or the factory's own if ours fails.
  The idea is kamgurgul's (mib2q-carplay, GPL-3.0). That mod replaces the *Connectivity*
  activator, this one the *Settings* activator, so both fit on one unit.
- Screen 1100040 (MMI settings) is built by the factory, then our rows are added before it is ever
  shown: one entry row and a hidden pool. Opening hides the factory rows and shows ours; closing
  puts them back as the car wants them by then. Nothing is added or removed while on screen.
- **No icon, on purpose.** The factory rows on this screen are text only. They carry picture 39 in
  slots 0-3, but a submenu row draws a picture only from slot 4 (`MenuItemBuilder`, same in both
  firmwares). Our rows are set up the same way. The rocket is for the VW tile menu.
- Row texts come from `getText` of our factory, for ids 1190000 and up.
- Keys: 17 = press, 15 = Back. Both are used up by the row, Back including its release, so the car
  doesn't leave the settings. The work runs afterwards on the HMI thread.
- Any error in our part: the factory rows come back, our rows stay away until the next start.
- Rear seat and cockpit (terminals other than 0) are untouched.
- `Msd`, `Pages`, `Saver`, ... are the VW build's files under another package name, made at build
  time, so there is one copy to maintain.

## Install

These units' `lsd.sh` loads every jar in `lsd/jars/`. Installing copies one file there and
uninstalling removes it; `lsd.sh` is never edited. The installer refuses when another jar holds
one of the two Activators. There is no checksum program on these units: the copy is compared by size and line.

## Build

    tools/fetch_asm.sh
    system/audi/build.sh p5089 <converted lsd.jar of P5089> <work>/p5089
    system/audi/build.sh k3346 <converted lsd.jar of K3346> <work>/k3346
    tools/package_audi.sh <work>            # build/sd_audi
    tests/test_audi_sd.sh                   # in the unit_sim image, see its header

The build stops when the factory classes aren't the ones this was written against. Convert with
luka-dev/jxe2jar; no firmware files in the repository.

## Not yet looked at in a car

The whole main menu item. Also: drawing of the rows, the cursor after opening and closing, the hint line, scrolling of long lists,
and long texts.

## Not covered

MHI2Q and other AUG22 trains (each needs its hashes checked and a line in CARS and TRAINS), and the
AU57x cars (AUDI_OLD.md).
