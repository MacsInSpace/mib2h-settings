mib-settings, test build for the Audi A6 / A7 C7.5 (AU57x). Tried in one car so far (K3663).
Your firmware name must be in the file TRAINS (install.sh refuses every other).

What it does
  Setup MMI gets one more row at the bottom, "Add-on settings". It opens the settings of the mods
  that registered some (here: mib-cluster-map). Turn and press to choose, Back to go back.
  Added to the unit: one file (lsd/jars/MibSettings.jar), a small folder beside it, a green menu
  screen, and one line in lsd.sh. The factory software is not changed. A copy of lsd.sh from
  before is kept as lsd.sh.before_MibSettings. Lines of other mods stay as they are.

New: "Add-on settings" in the main menu, with a rocket (off until you switch it on)
  Never tried in a car. The main menu can only show items it already knows, so ours uses one your
  car never shows, the roadside assistance call. Switching on writes a rocket over that item's two
  small pictures in the menu's own file (/mnt/app/eso/content.kzb). They are checked and copied
  first, compared afterwards, and put back when you switch the item off or uninstall.
  On:  green menu > MibSettings > 6. Main menu item on (test), then restart the unit.
       Or on the page: This menu > Item in the main menu.
  Off: green menu > MibSettings > 7. Main menu item off, then restart the unit.
  The car needs navigation, telephone and online in its main menu, and Info or a smartphone item.
  With anything missing the main menu stays as it is.

Please try this first only with working SSH access, so you can undo it if the menu does not start.

Before you install, please send
  1. the output of:  df -k /mnt/app
  2. the output of:  ls -l /mnt/app/eso/hmi/lsd
  3. a photo of the main menu, and one of Setup MMI scrolled to the bottom

Install over SSH (card in slot 1)
  sh /fs/sda0/MibSettings/install.sh
  The last lines must say MSET_INSTALL_OK. Then restart the unit.

Install with the software update instead
  Copy everything in the package to the root of a FAT32 card and put it in SD slot 1. The update
  starts by itself within a minute or two; if not, start it from the engineering menu.
  "Version back documentation" screen: press Cancel. Then restart the unit.
  Result: MibSettings/update_result.txt on the card.

Uninstall
  sh /fs/sda0/MibSettings/uninstall.sh   (or green menu > MibSettings > 3. Uninstall), then restart.
  With the update: move UNINSTALL.txt from its folder up into MibSettings/, rename
  _Swdlautorun.txt back to Swdlautorun.txt, put the card in. Move the file back afterwards.

If the menu does not come up after the restart, over SSH
  mount -uw /mnt/app
  rm /mnt/app/eso/hmi/lsd/jars/MibSettings.jar
  mount -ur /mnt/app
  and restart. Without that file the added line does nothing.
  If the menu comes up but looks wrong with the main menu item on, over SSH
  sh /mnt/app/eso/hmi/lsd/mibsettings/carousel.sh MAIN_MENU_ITEM 0
  and restart. It must say "The car's own pictures are back."

Please report
  1. Is "Add-on settings" the last row of Setup MMI?
  2. Press it: does the page open at once, or only after turning the knob?
  3. Turn through the whole list, down and up. Does the cursor always sit on a row you can see?
  4. Open a setting, choose, press. Does it say "Saved"? Does Back go back one step each time?
  5. Leave the page with Back. Is the normal list complete?
  With the main menu item on, after a restart of the unit:
  6. Is "Add-on settings" in the main menu? Rocket, telephone picture, or no picture?
  7. Are all your other items there, in their usual order? Turn all the way round, both ways.
  8. Press it. Does the page open? Where does Back go from the page's first list?
  9. Plug a phone in and out (Android Auto or CarPlay). Is the main menu still right?
  Photos of the main menu, the list, the page and a setting's choices, and status.txt from the card
  (sh /fs/sda0/MibSettings/status.sh, after you opened the page).
