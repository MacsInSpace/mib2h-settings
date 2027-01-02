# HOME screen tile (VW)

Status: the tile opens a screen of its own. Host-tested through the factory's real desktop
classes; tested on the Golf (P4521) on 20 Dec 2026.

Car tests so far (owner's Golf, P4521):
- **8 Dec 2026:** the tile shows and a tap opens the page. Blank icon (`StaticImageUI` never
  reads `get_imageFile`; now our own painter `TileIconUI`), and the App-Connect list flashed.
- **20 Dec 2026:** the icon shows, but twice as high as the factory's and rough (a 256 px
  picture scaled by the unit). A tap did nothing until App-Connect > Settings had been opened
  once. Owner's decision: the page must not live under App-Connect > Settings or rely on it.

## How it works

- `HomeTile` adds the tile to the grid's list.
- A tap (`Screens`) asks the factory's view cache for a screen called `MsetPage`, with
  `OwnView` as the supplier. `OwnView` makes a second object of the factory class `Ssm_5458`
  with its own data and events (`IsolatedServices`), and `MenuHook` puts `SettingsPage` over
  it before it is drawn. The factory caches, reloads (theme change) and destroys it.
- The real App-Connect setup screen is never touched.
- Back on the first level, or MENU, goes back to the grid. If the page can't be built, the
  unit goes back by itself.
- Icon: `tile.svg` -> `tile.png`, 128x128, drawn 1:1. 78 px high, 3.5 px lines, light to grey
  from top to bottom, black shadow: measured on the factory's 235x154 tile icons. Rebuild:
  `rsvg-convert -w 128 -h 128 tile.svg -o tile.png`.

The car log (`/tmp/mib-settings-ui.log`) should show `HOME_TILE_TAP`, `OWN_VIEW_CREATED`,
`PAGE_ATTACHED`, `SCREENS_OPENED`, then `SCREENS_BACK_HOME`.

## The row menu

Status: host-tested with the firmware's own `FlowList` on all 17 trains that have it. In a car:
`K3342`, 27 Dec 2026 (issue 6): the icon shows, a tap opens the page, saving works. On an emulated
`K3342` we saw on 30 Dec 2026 that the icon sat in the corner of its tile: see "The icon's place".

These firmwares have two main menus: the grid (view `Sgm`) and a row of tiles to swipe through
(view `Fd`). The skin's `Resources/skinN/info.txt` picks one: `DefaultMenuMode=Grid` or
`FlowList` (no line means the row). With `UserSwitchableMenuMode` the owner can change it.
Before 28 Dec 2026 we only knew the grid, so cars with the row got no icon (issue 6).

| Main menu | Trains |
|---|---|
| Row only | VW K3342, K3332, P3301; Skoda K3333, K3343; China P0627 |
| Grid, owner can switch to the row | SEAT K4522, P3302, P4193, P4517, P4708, P4709; Skoda P4518, P4526 |
| Grid only | VW P4521; US P3659_2; China P0841, P1102 |

- Same technique as the grid: both lists are template lists. Our tile is the last one.
- Ids (view / list): 78597 / 78606 (K3342, K3332, K3333, K3343), 78590 / 78599 (P3301, P3302,
  P0627), 99527939 / 89967929 (the others).
- The row counts as the row only if its list is inside too: 78590 is also in another screen
  (`Fs`) on K3342, K3332, K3333 and K3343.
- The icon goes in the place of the tile's image called `Icon` (see below), the text in `SettingName`. The
  list shows that text only for the tile in the middle, through the tile's `effectWidgetRefs`;
  the copy has its own.
- Choosing our tile sends the factory its number, one more than it knows. It is used for the
  background effect only: an unknown number gives the default effect.
- **Skoda has a row of its own**, view `Fds` (`FLOWLISTMENU_DESKTOP_SKODA`), in the software of every train with a row.
  Until 2 Jan 2027 our tile wasn't on it: a car with `P4526` showed no tile, and an emulated one neither
  (`SCREEN_SEEN FLOWLISTMENU_DESKTOP_SKODA 16769887`). Ids (view / list): 16769887 / 77812457 (P4518, P4526),
  78784 / 78806 (K3342, K3332, K3333, K3343), 78777 / 78799 (P3301, P3302, P0627). Built like `Fd`, so the same code
  does it. On the emulated `P4526` the tile shows, a tap opens the page; not in a car yet. `P4526` shows this row although
  its `info.txt` says `Grid`.

In the log: `HOME_TILE_SEED_ROW`, then the same lines as for the grid. If no main menu was
recognised, `SCREEN_SEEN <name> <id>` names the first 40 screens the unit made.

## The icon's place

The factory's icon pictures are not the size of their box. They are drawn unscaled around the middle of it, so a
picture can reach past its box. Measured in the firmware's `images.mcf` and in its menu screens (30 Dec 2026):

| Menu | Tile | Icon's box | Picture | Middle of the drawing |
|---|---|---|---|---|
| Grid, `P4521` | 295x234 | 235x154 | 235x154 | middle |
| Grid, `K3342` | 150x150 | 147x150 | 150x150 | 38 % of the height, the label below it |
| Row, VW `K3342`, `K3332`, `P3301`, `P0627` | 196x200 | 102x102 or 136x136 | 196x200 | 36 % of the height, its reflection below |
| Row, Skoda `K3333`, `K3343` | 220x240 | 220x240 | 130x130 | middle |
| Row, Skoda `P4518`, `P4526` | 313x266 | 163x136 or 217x181 | 120x120 or 198x198 | middle |
| Row, SEAT | 400x200 | 150x150 or 150x135 | 170x150 or 153x135 | 43 % or 37 % |

- Grid: an icon as big as the tile was taken for a background until 30 Dec 2026, so the rocket lay on top of the
  radio. Now the image called `Icon` is replaced whatever its size, and ours goes above the label.
- Row, VW: ours goes to the same height as the stock drawings and takes no part in the tile's layout, which would put
  it 28 pixels lower. Looked at on an emulated `K3342`.
- Row, other brands: ours goes where the stock box goes. On a SEAT that is 11 to 17 pixels lower than the stock
  drawings. Nobody has seen it yet.

## Checked on P4521 (owner's Golf)

- The HOME grid is view `Sgm` (`skin1/viewhandler.zip` -> `Sgm.jxe`), view targetId
  `33077553`, tile list targetId `99828432`: the same numbers as harman-f's Skoda
  MU1440 tile, so their tile technique applies.
- `AbstractTemplateList` has public `setWidgetCloneFactory`, `setListItemTransfer`,
  `getWidgetCloneFactory`, `getListItemTransfer`. So our existing view hook (init of the
  `Sgm` view) can add a tile to the stock list. harman-f patches `WidgetFactoryImpl`
  slot 55 instead; we don't need to, which keeps us to one patched factory class.
- Every framework class harman-f's page opener uses (SmartViewHandler, ScreenAreaDude,
  ScreenTree, ViewHandlerProvider, SkinClassLoader, Timer, ...) is in the P4521 HMI.
  The donor page `Ssm_5458` is in `skin1/viewhandler.zip`.

Adapted from harman-f/mhi2_altscreen_carplay `modules/menu/source` (GPL-3), credited.
