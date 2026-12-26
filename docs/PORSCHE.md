# Porsche PCM (POG24)

Status, 2026-12-26: built and host-tested, **not tried in a car yet**. One jar for `MHI2_ER_POG24_K5137` and
`MHI2_US_POG24_K5136` (same settings classes). `system/porsche/` adds an "Add-on settings" row at the bottom of the
System settings that opens our page in the same list.

Not built:
- `K4224`, `K4196`: an older version of the list, without the second visibility flag (below). Both have an official
  update to `K5137`.
- `POG11` (four firmwares): another, older menu software. Not read yet.
- An item with a rocket in the main menu: that is a column of tiles (`pGen2MainMenuWidget`). Not read yet.

## How it works

- `settings.hmi.Activator` returns our subclass of `pgen2high.SettingsScreenFactory`, as on Audi; screen 1100089
  (`setSystemSettings`) gets the entry, a "Back" row and 30 hidden rows before it is first shown.
- The widgets are Porsche's own (`de.esolutions.hmi.widgets.pgen2`). A row has a title and a second line: the value,
  the reason a setting can't be changed, or what a save did. So no hint rows as on the A6/A7.
- **A list's rows are not among its children**: they are in `getTableData()`.
- **Hiding**: a row is visible when two flags are both on, `setVisible` (the car's) and `setVisibleByDropDown` (for
  fold-out lists, not used in this one). We use the second, so the car can switch its rows while our page is open and
  nothing has to be remembered.
- **Drawing**: the list would lay itself out for every row that changes, and doesn't count a hidden row that comes
  back while others are shown. So rows are switched without telling it, then `initializeContent()` rebuilds it once.
- **Press**: touch and knob both end in `TableCellController.onTyped`; ours goes to the page and fires no car event.
- **Back** is a row of ours at the top of every list. The car's own Back stays the car's and leaves the screen. The
  page closes when the screen comes up again, because a list can only be rebuilt while it is on the screen.
- Texts are set directly (`setText`), without text numbers.

Build and test:

    system/porsche/build.sh k5137 <converted lsd.jar> <fresh work dir>
    tools/package_porsche.sh <dir holding k5137/MibSettings.jar>
    tests/test_audi_sd.sh <train> MibSettings-k5137.jar sd_porsche      (in the unit simulator, see its top)

## Open until a car has tried it

- The look: row height, fonts, whether long second lines wrap.
- Where the cursor and the list stand after a level is opened, and after a save.
- Whether leaving with the car's Back shows our list for a moment on the way back in.
- Texts are English only.
