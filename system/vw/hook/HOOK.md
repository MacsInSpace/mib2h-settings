# The shared menu hook (VW, Skoda, SEAT)

**Proposal, 1 January 2027.** Part 1 of [CONTRACT.md](../../../CONTRACT.md) as working code. chrzanowy offered to write
the reference `HOOK.md` in [mhi2-aid-carplay](https://github.com/chrzanowy/mhi2-aid-carplay/issues/9); once it exists, it
counts and this file follows it. Not in a car yet.

Only one patched copy of the factory class `AbstractViewHandler` can load. So that copy belongs to nobody's page: it calls
one small class, and that class calls every mod that registered.

## Files, in `/mnt/app/eso/hmi/lsd/`

| File | What |
|---|---|
| `mhi2-ui-hook.jar` | the patched factory class and `org.mhi2.uihook.Hook`, nothing else |
| `mhi2-ui-hook.version` | `hook 1`, `factory <sha256 of the factory class>`, `bytes <size of the jar>` |
| `mhi2-ui.d/<mod>.ext` | one file per mod |

```
api 1
view com.example.MenuHook
```

- `view`: a class with the public static methods `attach`, `refresh`, `detach` (each takes the `AbstractViewHandler`) and
  `failure` (also takes the `RuntimeException`). These are the calls mhi2-aid-carplay's and our page have today, so
  **neither page's code has to change**. Your own jar loads from your own line or block in `lsd.sh`.
- Optional `owns(AbstractViewHandler)`: `true` for a view your mod made itself. Then the others aren't attached to it.
- Other words are for the pages (an `.msd` file, a `com.pmcp.ui.ext` extension) and are skipped by the hook.

Order: `attach` and `refresh` by file name, `detach` the other way round. A mod that throws is off until the next start,
but still gets its `detach`. Log: `/tmp/mhi2-ui-hook.log`.

`factory` is the class as luka-dev's jxe2jar 9eeb45bb converts it. One hook fits every train with the same value: `7afadc2e…` is
MU1161, the Golf `P4521`, both Skoda and the SEAT 8" trains; `9bd0d996…` the VWG11 generation; `4b1c8977…` the US Golf `P3659`.

## Installing and removing

| On the unit | An installer |
|---|---|
| no hook, nobody registered | brings it, with one line in `lsd.sh` marked `# mhi2-ui-hook` |
| hook for the same factory class, same or newer | uses it, only registers |
| the same, older | replaces jar and `.version`, keeps the registrations |
| hook for another factory class | refuses |
| jar, `.version` and registrations don't agree | refuses; only its own registration or none there: writes it again |

- If another mod's block in `lsd.sh` loads the hook, no second line is added.
- Uninstall: own registration and own lines. The hook goes only with the last mod, and never when another block loads it.
- Nobody puts an older `lsd.sh` back.

## Tested (1 January 2027, not in a car)

`P4521`: mhi2-aid-carplay's page (1cf5948, unchanged) passes its own 412 checks on this hook, alone and beside ours. Ours passes
392 alone. With both, 387: the check that nobody touches App-Connect > Settings is left out, because their page belongs there.
Also built and tested for `P3659` and `K3342`, and the installer's cases above under the unit's shell (`tests/test_vw_sd.sh`).

On an emulated Golf (`P4521`, the unit's own Java) both pages were on the hook in the same start: the rocket tile opened ours,
App-Connect > Settings had "AID navigation configuration", which opened with its rows. Our uninstaller then left the hook, its line
and the other registration alone.

## Open, for chrzanowy to decide

1. Is the `view` line all right, next to `com.pmcp.ui.ext` and `.msd`?
2. May a mod keep single lines for its own jars in `lsd.sh`?
3. Without mhi2-aid-carplay on the car: may another installer bring the hook, as above?
