mib-settings for Porsche PCM (POG24), test build. NOT YET TRIED IN A CAR.
Made for MHI2_ER_POG24_K5137 and MHI2_US_POG24_K5136 (install.sh refuses every other).

What it does
  The System settings list gets one more row at the bottom, "Add-on settings": the settings of the
  mods that registered some (here: mib-cluster-map). Tap a row, or turn and press. Every list starts
  with a row "Back". The car's own Back leaves System; the factory list is there next time.
  One file is added to the unit (lsd/jars/MibSettings.jar), plus a small folder beside it and a
  green menu screen. lsd.sh, the factory software and its pictures are not changed.

Install (software update)
  Park, engine running or charger on. Copy everything in the package to the root of a FAT32
  card and put it in SD slot 1. The update starts by itself within a minute or two; if not,
  start it from the engineering menu's software update page, source SD card.
  "Version back documentation" screen: press Cancel. Then restart the unit (the PCM).
  Result: MibSettings/update_result.txt on the card.

Check or uninstall with the card
  Move UNINSTALL.txt or CHECK.txt from its folder up into MibSettings/, rename
  _Swdlautorun.txt back to Swdlautorun.txt, put the card in. Move the file back afterwards.

Green menu > MibSettings
  1. Status / 2. Install / 3. Uninstall / 4. Page off (factory menu) / 5. Page on
  Restart the unit after 2 to 5.

SSH, if the menu ever does not come up
  mount -uw /mnt/app ; rm /mnt/app/eso/hmi/lsd/jars/MibSettings.jar ; mount -ur /mnt/app
  and restart the unit. That one file is the whole change to the menu software.

Please report
  1. Open the System settings and scroll down. A photo of the list with "Add-on settings".
  2. Open it. A photo of the first list, and of one with settings in it.
  3. Change one setting. What does the row say afterwards? Open it again: is it still changed?
  4. Our "Back" row through every level, until the System list is back. Is that list complete?
  5. Open Add-on settings again and leave with the car's own Back. Open System: is the list complete?
  6. Does turning and pressing the knob work as well as tapping?
  7. Then green menu > 1. Status, and send status.txt.
