# Ground vehicles

[All guides](README.md) · [Handling](#handling) · [Profiles](#pack-profiles) · [Multiplayer](#multiplayer-and-aim) · [Driving checks](#driving-checks)

## Handling

In `tanks/`, `WeightType=car` selects wheeled handling. Other weights default
to tracked handling. Override either with `WheeledHandling=true` or `false`.
Weight still controls collision and block destruction. Definitions under
`vehicles/` use a separate implementation.

| Setting | Wheeled behavior |
| --- | --- |
| `Speed` | Blocks/tick. At 20 TPS and `AllTankSpeed=1`, divide km/h by 72. Both the declared and final caps are 8. Tracked definitions clamp at 1.8 before multiplication. |
| `WheeledAcceleration` | Optional peak of 0.1–10 m/s². Divide by 400 for blocks/tick². Pull tapers with `1 - 0.75 × (speed / limit)²`. Without the key the base rate is `0.012 + limit / 240` blocks/tick². |
| `WheeledTurnRadius` | Optional low-speed chassis radius of 2–50 blocks at full lock. Defaults use outer `SetWheelPos` axles, falling back to a four-block wheelbase. |
| `EnableBack` | Reverse up to 30% of forward speed or 0.6 blocks/tick, whichever is lower |
| `CanMoveOnGround`, `CanRotOnGround` | Permit ground movement and rotation. Fuel, canopy, damage and collision checks also apply. |

Remove overrides and reload to restore defaults. Invalid profile ranges fail
during loading. `MotionFactor`, `PivotTurnThrottle`, `MobilityYawOnGround`,
`ThrottleUpDown`, `ThrottleDownFactor` and `AutoThrottleDownTank` tune legacy
driving only. A tracked hull can pivot subject to throttle and ground checks.
Braking at rest suppresses that pivot.

### Driving a wheeled vehicle

Release to coast. Brake, press both directions or hold the opposite direction
to slow at 15 m/s². A direction change stops first. Coasting retains 99.9% of
speed per tick, then sheds up to 0.001 blocks/tick. Steering and braking still
work with the engine off. The throttle display rises over two seconds and falls
over one second.

Wheels recenter on release. The hull needs motion to turn, reverses steering
when backing up and turns wider at speed due to a 10 m/s² lateral limit.
Floating reduces grip. Airborne wheels provide no drive or steering. Terrain
probes run after movement and collision. During a shallow descent, a step must
fit `StepHeight`, have headroom, land on support and improve forward progress.

## Pack profiles

These are example pack settings after the 50% acceleration increase. The times
are gameplay estimates at 20 TPS on a flat road with steady traction. Check the
installed definitions before comparing performance. The VDV shares the ITV
profile. MRAP, CS/SA5 and S-300PM use approximate chassis assumptions.

| Vehicle | Road target km/h | Speed key | Peak accel. m/s² | Low-speed radius m | Estimated 0–60 km/h s | Estimated 0–top s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| M1161ITV | 137 | 1.902778 | 3.750 | 3.50 | 4.70 | 15.40 |
| VDV BUGGY | 137 | 1.902778 | 3.750 | 3.50 | 4.70 | 15.40 |
| MRAP | 105 | 1.458333 | 2.100 | 8.00 | 8.70 | 21.10 |
| SPM-3 | 90 | 1.250000 | 1.650 | 8.50 | 11.55 | 23.05 |
| LAV-25 | 100 | 1.388889 | 1.950 | 7.75 | 9.50 | 21.65 |
| LAV-AD | 100 | 1.388889 | 1.800 | 7.75 | 10.30 | 23.45 |
| CS/SA5 | 100 | 1.388889 | 1.650 | 9.00 | 11.20 | 25.60 |
| FMTV | 96 | 1.333333 | 1.350 | 9.50 | 13.85 | 30.05 |
| Ural-4320 | 85 | 1.180556 | 1.050 | 9.50 | 18.45 | 34.20 |
| M142 HIMARS | 85 | 1.180556 | 1.200 | 10.00 | 16.15 | 29.90 |
| S-300PM | 60 | 0.833333 | 0.825 | 12.00 | 30.70 | 30.70 |

Road speed and chassis references from the original tuning notes follow.
Acceleration and turning radii are gameplay choices.

[Growler](https://www.growlerme.com/_files/ugd/9e4f62_b4f99c060cbe4c17a81c39f5613519f4.pdf) · [General Dynamics](https://warwheels.net/images/M1161GrowlerBrochureGDOTS.pdf) · [LAV-25](https://www.marines.mil/News/News-Display/article/646113/1st-lar-trains-for-real-world-combat/) · [SPM-3](https://rosguard.gov.ru/ru/page/index/btrvv-spm3-medved) · [FMTV](https://oshkoshdefense.com/wp-content/uploads/2018/12/17305_FMTV_Cargo_SS-A4size_LowRes_4.15.2015.pdf) · [Ural](https://www.batseer.mn/files/ural/Catalogue_URAL_eng_2010.pdf) · [HIMARS](https://www.29palms.marines.mil/Portals/56/Docs/LAS-SUA-Archive/EIS/29Palms-Draft-EIS-Vol-II-Appendices.pdf?ver=dSgaGDuraaE_2fEfWocHWw%3D%3D) · [HIMARS chassis](https://www.lockheedmartin.com/en-us/products/himars.html) · [CS/SA5](https://odin.t2com.army.mil/WEG/Asset/007e482d9ba53f0e2829dd1d01f1f0a7) · [M-ATV](https://oshkoshdefense.com/vehicles/mine-resistant-ambush-protected-mrap/)

## Multiplayer and aim

The server steers **both** modes at 20 TPS. The seven-byte control payload
carries pilot intent. The server rechecks ownership on tick. Clients refresh
every five ticks and input expires after twenty server ticks. Opening a GUI
brakes and clears drive input. Driver changes and destruction reset it.

Watcher 17 carries heading and 18 carries wheeled steering. Update both ends
together. Hull rotation stays server-owned. Steering intent is transient.

- Wheeled clients advance by server velocity and correct a third of the
  residual error. They bridge up to two missing updates before holding motion.
  Stale data cannot reverse travel. Per-axis errors over 32 blocks snap to the
  new position. Stops and direction changes use fresh server velocity.
- Aiming uses the interpolated hull heading. Loaded and distant observed tanks
  share server weapon angles when identity and weapon-set counts match. Local
  crew keep their own view. Projectile origin and hit detection remain on
  the server.

## Driving checks

1. Compare a tracked tank and a car at rest, reversing and braking. Open a GUI,
   change drivers and cut fuel. Check for stuck throttle or unexpected pivots.
2. Drive a short-wheelbase car at speed on flat ground, then through a one-deep,
   three-block ditch. Check for false pitch or a sudden stop. Try a low ceiling,
   a wall above `StepHeight` and a cliff. Unsupported steps must fail.
3. Fire sideways while driving, braking and reversing. Compare muzzle flash and
   tracer origin from driver, gunner and observer views. Hold world aim while
   turning across ±180°. Repeat with latency.
4. Elevate a tank barrel, dismount and cross the tracking boundary repeatedly
   (around 142–153 blocks in the original test). Check main and commander guns,
   picture-in-picture, thermal and shader views for aim jumps.

See also [mine contact and plows](weapons.md#ntm-mines).
