# Ground mobility regression repair

Tracked definitions in the installed X253 pack still select legacy handling:
`WeightType=Tank`, positive `MobilityYawOnGround`, and normally
`PivotTurnThrottle=0`. They were not accidentally switched to wheeled handling.
The latest clipped-lift repair also explicitly affects only wheeled chassis.

The tracked control path had no server steering intent: its packet handler
accepted throttle and brake but discarded left/right. Hull yaw depended entirely
on per-frame client steering and rotation-result packets. The repair gives
tracked steering the existing wheeled input handoff and server tick ownership.
This closes that incomplete control path; it does not establish which runtime
condition first stopped the old client rotation path on the reported installation.

The existing tracked ground/water checks, mobility, pivot-throttle and reverse
direction formula now run once per server tick, before previous position resets.
The extra reverse-yaw integration in throttle control is removed to prevent a
second conflicting turn. Throttle, speed, wheel probes and tracked collision
handling keep their existing formulas. Stopped braking still suppresses pivoting.
Input refresh, expiry, pilot revalidation and GUI neutral input now apply to both
modes. Existing watcher slot 17 presents server heading to tracked drivers and
observers too. Client rotation packets cannot overwrite a ground vehicle hull.

The wheeled collision regression is reproducible independently: after descending
slightly into a three-block ditch, an airborne hull strikes the far lip. The old
step gate rejects the step solely because ground contact was lost, then zeros
horizontal motion. Wheeled chassis may now try a step during a slow descent,
bounded by configured StepHeight. An airborne candidate must land on a reachable
surface and improve horizontal progress; tall walls, insufficient headroom and
unsupported hops remain blocked. The previous clipped-lift fix remains intact.

## Files and review

- `MCH_EntityTank.java`: ground input handoff, tracked tick steering and heading
  presentation, removal of duplicate reverse integration, bounded falling step.
- `MCH_TankPacketHandler.java`: publish pilot intent for both handling modes.
- `MCH_ClientTankTickHandler.java`: refresh tracked intent and neutral GUI input;
  preserve legacy throttle suppression while braking.
- `MCH_AircraftPacketHandler.java`: protect server-owned tracked hull attitude.
- `MCH_TankSteeringTest.java`: decoded intent through server steering, release,
  expiry, driver replacement, brake/permission checks and presentation ownership.
- `MCH_WheeledStepTest.java`: shallow ditch momentum at multiple speeds,
  tall walls and unsupported airborne hops, alongside existing ceiling cases.

Sequential review/fix findings addressed: B1, tracked server steering intent was
discarded; B2, airborne wheeled step attempts were rejected; B3, reverse throttle
could add a second yaw update after moving steering to ticks; B4, refreshing
tracked throttle from physical keys would bypass legacy brake suppression.
Final read-only review: ACCEPTABLE, subject to live multiplayer checks below.
No new client-only imports or dependencies were introduced into production code.

No packet IDs/layouts, NBT keys, registry identifiers or definition fields change.
Tracked heading authority intentionally changes from client rotation results to
server input simulation. Update clients and server together. Dedicated-server
startup and the precise screenshot terrain have not been exercised here.

## Validation

- Java 8 `gradlew.bat compileJava test --offline --console=plain` passed:
  281 tests, zero failures/errors, two skipped (including nine steering/collision
  tests with no skips). The ditch test first failed with horizontal speed zero
  against the original collision code, then passed with the repair.
- `git diff --check` passed.
- Offline packaging initially lacked the Forge userdev dependency. Retrying
  `gradlew.bat build --console=plain` downloaded it and passed reobfuscation and
  production verification. Output: `build/libs/MCHELI-R-WDG-Edition-2.0.0_X254.jar`.
- Successful packaging advanced the pre-existing build number from X253 to X254.

## Manual regression checklist

1. In a tracked tank, hold A and D separately while stopped, driving forward and
   reversing on flat ground. Compare its configured pivot and mobility settings;
   repeat on uneven ground, with brake held, and after releasing each key.
2. Drive the CS/SA5 and another wheeled vehicle into a one-block-deep,
   three-block-long ditch from both directions, slowly and at full road speed.
   Reachable lips should not cancel horizontal velocity. Repeat diagonally,
   over scattered single-block depressions, slabs, steps and low overhangs.
3. Drive into a wall taller than StepHeight and a step without headroom. Both
   must stop the vehicle. Drive off a cliff: it must fall, without climbing an
   unreachable wall or gaining an unsupported airborne step.
4. On a dedicated server, compare driver/passenger/observer heading and turret
   presentation. Check yaw wraparound, 30/60/144 FPS, latency, opening a GUI,
   dismounting and changing drivers. Assess the tracked steering latency now
   that its heading follows the server, like wheeled handling.
