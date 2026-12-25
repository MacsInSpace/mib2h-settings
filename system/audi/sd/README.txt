mib-settings, Audi test build. NOT YET TRIED IN A CAR.
Made for the 28 Audi firmwares in the file TRAINS (install.sh refuses every other).

What it does
  MENU gets one more item after Settings: "Add-on settings", with a spanner. It opens the
  settings of the mods that registered some (here: mib-cluster-map). Turn and press to choose,
  Back to go back. The same page is also in MENU > Settings > MMI settings, bottom row.
  One file is added to the unit (lsd/jars/MibSettings.jar), plus a small folder beside it and a
  green menu screen. lsd.sh, the factory software and its pictures are not changed.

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
  Restart after 2 to 5.

SSH, if the menu ever does not come up
  mount -uw /mnt/app ; rm /mnt/app/eso/hmi/lsd/jars/MibSettings.jar ; mount -ur /mnt/app
  and restart. That one file is the whole change to the menu software.

Please report
  1. A photo of MENU with "Add-on settings" selected, and one with another item selected.
  2. Press it. Did the page open? For how long was the Settings list there first?
  3. Press Back on the first list. Are you back in MENU? Then open Settings: is it complete?
  4. MENU > Settings > MMI settings > Add-on settings: does it still work, with Back?
  5. Then green menu > 1. Status, and send status.txt.
