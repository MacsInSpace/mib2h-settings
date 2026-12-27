mib2h-settings, Audi test build. MIB2 High only (firmware name MHI2_...).
Your firmware name must be in the file TRAINS (install.sh refuses every other).
The page in MMI settings works in two cars: A3 (P5089) and A4 B9 (K3346). The item in the
main menu works in the A4; its rocket picture hasn't been seen in a car yet. The item is off
until you switch it on. It isn't expected to show on a TT or R8.

What it does
  MENU > Settings > MMI settings, bottom row "Add-on settings": the settings of the mods that
  registered some (here: mib-cluster-map). Turn and press to choose, Back to go back.
  Switched on, MENU itself also gets "Add-on settings" after Settings, with a rocket (a
  spanner or gears where the rocket can't be used).
  One file is added to the unit (lsd/jars/MibSettings.jar), plus a small folder beside it and a
  green menu screen. lsd.sh, the factory software and its pictures are not changed.

Switch the main menu item on or off
  Add-on settings > This menu > Item in the main menu, or green menu > MibSettings > 6 / 7.
  Restart the unit after it.

Install (software update)
  Park, engine running or charger on. Copy everything in the package to the root of a FAT32
  card and put it in SD slot 1. The update starts by itself within a minute or two; if not,
  start it from the engineering menu's software update page, source SD card.
  "Version back documentation" screen: press Cancel. Then restart the unit: hold the
  MMI's restart keys, or the power button about 10 s.
  Result: MibSettings/update_result.txt on the card.

Check or uninstall with the card
  Move UNINSTALL.txt or CHECK.txt from its folder up into MibSettings/, rename
  _Swdlautorun.txt back to Swdlautorun.txt, put the card in. Move the file back afterwards.

Green menu > MibSettings
  1. Status / 2. Install / 3. Uninstall / 4. Page off (factory menu) / 5. Page on
  6. Main menu item on (test) / 7. Main menu item off
  Restart after 2 to 7.

SSH, if the menu ever does not come up
  mount -uw /mnt/app ; rm /mnt/app/eso/hmi/lsd/jars/MibSettings.jar ; mount -ur /mnt/app
  and restart. That one file is the whole change to the menu software.

Please report (with the main menu item on, after a restart)
  1. A photo of MENU with "Add-on settings" selected, and one with another item selected.
     Is it a rocket or a spanner?
  2. Press it. Did the page open?
  3. Press Back on the first list. Are you back in MENU? Then open Settings: is it complete?
  4. MENU > Settings > MMI settings > Add-on settings: does it still work, with Back?
  5. Then green menu > 1. Status, and send status.txt.
