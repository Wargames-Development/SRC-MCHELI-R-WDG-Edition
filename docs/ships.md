# Ships and the RHIB

Ships use the shared MCHeli vehicle definition format. The first ship is an
unarmed RHIB with a helm and three passenger seats. Its item is
`mcheli:ship_rhib`. This name leaves older packs with a plane named `rhib`
alone. Existing worlds need no conversion.

## Installing the optional four-seat prototype

Update the existing unpacked MCHR mod on both client and server while the game
is closed. Copy the production jar's `mcheli/` classes and `mcmod.info` into
the mod root. The prototype ships separately in the content pack. Copy the
four files below from `content/` to the matching paths under `assets/mcheli/`
only if you want the four-seat variant. Keep the rest of the pack, including
`assets/mcheli/sounds/boat.ogg`. The loaders look for real
directories inside the mod. Installing a second copy of MCHR causes a
duplicate mod ID.

| Path under `assets/mcheli/` | Purpose |
| --- | --- |
| `ships/ship_rhib.txt` | Stats, seats, camera, hull and wake |
| `models/ships/ship_rhib.obj` | Hull model, facing positive Z with Y up |
| `textures/ships/ship_rhib.png` | Model texture |
| `textures/items/ship_rhib.png` | Inventory icon |

To add another ship, use a unique lowercase filename stem across all four
paths and all vehicle categories. The common loader also accepts MQO and TCN
models. Restart after adding a new item. For a configured spawner, use
`VehiclePool = ship:ship_rhib`, leave `SpawnGunner` off, and position the
spawn point over clear water. The RHIB has no built-in crafting recipe.
Ships with an `AddRecipe` appear in the drafting table's Ship List.

## Wargames Launcher RHIB

The installed six-seat RHIB uses the existing `rhib` model and textures.
Seats 1 and 2 remain the helm and gunner. Seats 3–6 carry two passengers
on each side of the hull.
Merge `content/ships/rhib.txt` and `content/weapons/rhib_hmg.txt` into
the matching directories under `assets/mcheli` on both sides. Keep the
installed item ID and skip the four prototype assets above. The second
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
| `Speed` | Top forward speed in blocks per tick, capped at 2. The RHIB uses 0.72, about 14.4 blocks per second. |
| `ThrottleUpDown` | Scales how quickly the hull approaches its target speed. |
| `MotionFactor` | Fraction of forward speed retained per tick when coasting. |
| `MobilityYaw` | Maximum degrees turned per tick. Steering weakens at low speed and reverses when backing up. |
| `EnableBack` | Allows reverse at up to 40% of forward speed. |
| `MaxFuel` | The shuttle uses 0 for unlimited operation. Positive capacities use normal fuel rules. |
| `AddParticleSplash` | Defines each source of wake foam in model coordinates. |

## In-game checks

1. Use creative search for RHIB or run `/give <player> mcheli:ship_rhib 1`.
   Right-click open water and check the model, waterline and idle drift.
2. Board the helm. Use the configured vehicle movement keys to accelerate,
   turn, coast and reverse. Check the wake and both camera views.
3. With a passenger connected, change seats, open the GUI and dismount.
   Check that only the pilot can steer and releasing control cuts thrust.
4. Place a second boat on dry ground. It should stay put under power.
   Save and reload the world and check both boats, textures and seats.
5. On a dedicated server, check the spawner over water, then place an
   existing land vehicle and verify its controls still work.

