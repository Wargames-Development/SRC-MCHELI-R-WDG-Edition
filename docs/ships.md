# Ships and the RHIB

The content pack supplies ships using the shared MCHeli vehicle definition
format. The production mod ships without a built-in hull, texture, or ship item.
The Wargames pack registers its six-seat RHIB as `mcheli:rhib`.

## Installing the update

Update the existing unpacked MCHR mod on both client and server while the game
is closed. Merge the production jar's `mcheli/` classes and `mcmod.info`
into the mod root. Keep the content pack. The loaders look for real
directories inside the mod. Installing a second copy of MCHR causes a
duplicate mod ID.

Older packs that use the prototype `mcheli:ship_rhib` must retain its existing
definition, model, texture and icon to keep that registry entry. The two IDs
are independent. Never rename an existing ship to install a code update.

| Path under `assets/mcheli/` | Purpose |
| --- | --- |
| `ships/<name>.txt` | Stats, seats, camera, hull and wake |
| `models/ships/<name>.mqo` | Hull model, facing positive Z with Y up |
| `textures/ships/<name>.png` | Default model texture |
| `textures/items/<name>.png` | Inventory icon |

To add another ship, use a unique lowercase filename stem across all four
paths and all vehicle categories. The common loader checks MQO, OBJ and TCN
models in that order. Each `AddTexture = <skin>` references an additional
`textures/ships/<skin>.png`. Restart after adding a new item. For a configured
spawner, use `VehiclePool = ship:rhib`, leave `SpawnGunner` off, and position the
spawn point over clear water. The RHIB has no built-in crafting recipe.
Ships with an `AddRecipe` appear in the drafting table's Ship List.

## Wargames Launcher RHIB

The installed six-seat RHIB uses the existing `rhib` model and textures.
Seats 1 and 2 remain the helm and gunner. Seats 3–6 carry two passengers
on each side of the hull.
Keep the pack's `assets/mcheli/ships/rhib.txt` and
`assets/mcheli/weapons/rhib_hmg.txt` in sync on both sides. The repository's
`content/` examples may use different balance settings. The second
seat controls a single group with two alternating FMUR firing points.

The helm shows speed over ground in knots, hull heading independent of the
view compass, signed throttle, fuel when configured, and hull health.
Steering builds gradually and recenters on release. W raises throttle and
S lowers it. Release to hold the setting. At neutral, release and press
again to change direction. W and S together return to idle. Losing helm
control or engine power clears the setting. Wake follows hull movement,
including coasting.

## Handling

| Definition field | Effect |
| --- | --- |
| `Float`, `FloatOffset` | Ships float by default. A positive offset raises the resting waterline of the model above the water. |
| `Width`, `Height` | Set the central collision box used to measure immersion. |
| `Speed` | Top forward speed in blocks per tick, capped at 2. |
| `ThrottleUpDown` | Scales how quickly the hull approaches its target speed. |
| `MotionFactor` | Fraction of forward speed retained per tick when coasting. |
| `MobilityYaw` | Maximum degrees turned per tick. Steering weakens at low speed and reverses when backing up. |
| `EnableBack` | Allows reverse at up to 40% of forward speed. |
| `MaxFuel` | Zero allows unlimited operation. Positive capacities use normal fuel rules. |
| `BreakLilyPads` | Enables clearing lily pads on contact. |
| `AddParticleSplash` | Defines each source of wake foam in model coordinates. |

## In-game checks

1. Use creative search for RHIB or run `/give <player> mcheli:rhib 1`.
   Right-click open water and check the model, waterline and idle drift.
2. Board the helm. Use the configured vehicle movement keys to accelerate,
   turn, coast and reverse. Check the wake and both camera views.
3. With a passenger connected, change seats, open the GUI and dismount.
   Check that only the pilot can steer and releasing control cuts thrust.
4. Place a second boat on dry ground. It should stay put under power.
   Save and reload the world and check both boats, textures and seats.
5. On a dedicated server, check the spawner over water, then place an
   existing land vehicle and verify its controls still work.

