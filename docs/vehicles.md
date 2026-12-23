# Vehicles and controls

[All guides](README.md) · [Flight and steering](#flight-and-steering) · [Observer cameras](#observer-cameras) · [Ships](#ships) · [Pickup](#survival-pickup) · [Countermeasures](#countermeasures)

## Flight and steering

`MCH_ClientCommonTickHandler` measures elapsed time between render frames. Planes,
helicopters and tanks get at most one tick of input per frame. Pausing, switching
vehicles and mounting reset the clock. Below 20 FPS, this cap deliberately drops
excess time to prevent sudden turns.

- Aircraft use `40 × Mobility × 0.06` degrees per tick before axis and mode factors.
  `MobilityYaw`, `MobilityPitch` and `MobilityRoll` limit local input. A banked
  turn can change several world angles. Mouse and keyboard share the roll limit.
  Pitch and roll limits apply before and after stabilization.
- Check `CanRotOnGround` and `MobilityYawOnGround` for ground steering, including
  folded helicopters. Hover, VTOL and gunner modes have their own factors.
  Tanks retain their turret, pivot, throttle, reverse and terrain rules.
  See [ground handling](ground.md) for tuning.
- `MCH_RenderMouseHelper` prevents a second vanilla mouse poll during vehicle
  control. Late movement stays queued for the next frame. The handler restores
  the mouse helper and cinematic setting afterward. Cockpit and chase cameras
  use the current attitude.

**Authority limitation.** The control audit flagged `onPacketIndRotation` for
missing server checks on pilot ownership, finite angles and turn rates. Local
mobility limits alone cannot enforce those rules in multiplayer.

**Check in game.** Compare equal-duration turns at 60, 144 and uncapped FPS.
Test mobility at 0, 0.25 and 1, combined mouse and keyboard input, hover, VTOL,
gunner mode and ground steering. Switch cameras, pause, remount and open a menu.
Watch for extra turns, cockpit jitter or lost mouse control.

## Observer cameras

For remote planes and helicopters, `MCH_RenderFarVehicle` uses full-precision
attitude snapshots every two server ticks. Vanilla look updates can miss turns
under 5.625°. Interpolation normally adds about 100 ms, bounds intervals to
50–200 ms and holds the last target during short gaps. After 500 ms, missing,
invalid or mismatched data falls back to ordinary rendering.

The optional 20-byte `AID1` spawn trailer carries the server UUID. Older spawn
data still loads. Update both ends and reconnect or re-track the aircraft to
receive the identifier. A change of identity or local rider, or a teleport over
16 blocks, resets interpolation. Pilot, passenger and UAV views stay responsive.

Have a second player watch slow pitch, a heading crossing 360°, a vertical loop
and a tracking-range transition. Check that the model, seats and effects stay
aligned without a sudden half-turn.

## Ships

The content pack supplies hulls and ship items. Use the same unique lowercase
name across these paths under `assets/mcheli/`.

| Path | Contents |
| --- | --- |
| `ships/<name>.txt` | Seats, handling, camera and wake |
| `models/ships/<name>.mqo` | Hull facing positive Z with Y up. Lookup order is MQO, OBJ, TCN. |
| `textures/ships/<name>.png` | Hull skin. Each `AddTexture` needs its own PNG here. |
| `textures/items/<name>.png` | Item icon |

Keep the installed `ships/rhib.txt` and `weapons/rhib_hmg.txt` synchronized on
both sides. Repository examples can differ in balance. The Wargames RHIB uses
`mcheli:rhib`. Older worlds using `mcheli:ship_rhib` need that separate ID and
its original files. Preserve both when present.

### Operating the RHIB

Use `/give <player> mcheli:rhib 1` and place it on open water. For a spawner,
set `VehiclePool = ship:rhib`, disable `SpawnGunner` and leave clear water below.
Ships with `AddRecipe` appear in the drafting table's Ship List.

Seat 1 steers, seat 2 controls two alternating FMUR firing points and seats 3–6
carry passengers. W raises throttle, S lowers it and releasing holds the setting.
Press both for idle. Release at neutral and press again to reverse. Losing helm
control or engine power clears thrust. The helm reports knots and hull heading
independently of camera direction.

| Field | Effect |
| --- | --- |
| `Float`, `FloatOffset` | Ships float by default. Positive offset raises the hull. |
| `Width`, `Height` | Central collision box used for immersion |
| `Speed`, `EnableBack` | Up to 2 blocks/tick forward and 40% of that in reverse |
| `ThrottleUpDown`, `MotionFactor` | Response to throttle and speed retained per coasting tick |
| `MobilityYaw` | Maximum degrees/tick. Steering weakens at low speed and reverses when backing. |
| `MaxFuel` | Zero gives unlimited fuel |
| `BreakLilyPads`, `AddParticleSplash` | Lily pad clearing and wake sources in model coordinates |

Check seat changes with a passenger, coast and reverse, then save and reload.
Confirm the boat stays still under power on dry ground.

## Survival pickup

In `config/mcheli.cfg`, `EnableSurvivalVehiclePickup = false` is the default.
A vehicle definition can set `SurvivalPickup = true` or `false` to override it.
Removing the line restores inheritance. `PreventingBroken = true` blocks all
survival pickup. For an empty tripod launcher that players may collect by hand,
use these lines in its installed definition.

```ini
SurvivalPickup = true
BreakableOnlyPickaxe = false
```

Otherwise the server's pickaxe setting applies. Rider and multiplayer attack
checks still apply. Rejected direct strikes leave HP intact. Projectiles and
explosions use normal damage rules. Creative removal follows sneaking and
`DropItemInCreativeMode`.

With `ItemDamage = true`, a placed drop retains its HP. Disabling it stops new
drops recording damage. Older damaged items retain saved damage. Test a damaged
launcher with another player watching for a single drop, preserved inventory
and no duplicate vehicle. Repeat with an occupied vehicle and a denied override.

## Countermeasures

Open **R → Countermeasures** after the weapon pages. Weaponless vehicles open
there directly. Unsupported vehicles display **Not equipped**. Pilot and
ground/supply checks still apply.

One `mcheli:countermeasure_reload` (iron ingot, paper and gunpowder) fills all
enabled flare and chaff stores, even if one is already full. Creative players
and vehicles with full stores consume nothing. If the icon is missing, check
`assets/mcheli/textures/items/countermeasure_reload.png` in the installed pack.

Test both stores partly empty, one full, no item and a resize during reload.
For an offscreen GUI check on Windows, run the following from the repository
root with the instance's Minecraft directory. Screenshots go under
`build/countermeasure-gui-audit/`.

```powershell
.\gradlew.bat -I tools/countermeasure_gui_audit.gradle auditCountermeasureGui "-PguiAuditPack=<minecraft-directory>"
```
