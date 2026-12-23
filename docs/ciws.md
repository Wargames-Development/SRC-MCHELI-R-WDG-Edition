# CIWS and AA gunners

[All guides](README.md) · [Deployment](#deployment) · [Profiles](#profiles) · [Tracers](#fire-rate-and-tracers) · [Troubleshooting](#troubleshooting) · [Old worlds](#old-worlds)

## Deployment

1. Join a WGEvents team or WGCore faction. WGCore needs
   `EnableWGCoreIntegration = true`. Without either mod, use an existing
   scoreboard team. MCHR does not create teams.
2. Right-click an empty compatible turret with **Gunner [CIWS AA]** or place
   **Team CIWS [C-RAM]** in a clear area. The [block](../src/main/resources/assets/mcheli/blocks/ciws_cram.txt)
   deploys once and retains the placer's team. If placed without a team, join
   one and replace the block. The operator controls turret-mounted `MachineGun1`
   and `MachineGun2` on generic vehicles.
3. Shift-right-click the gunner, seat or occupied turret to remove the operator
   for reloading. The owner, deployment team or creative players may remove a
   survival gunner and recover one egg. Only creative players can remove a
   creative placement. The turret retains its ammunition.

Level 2 operators can fill compatible empty seats within a positive radius up to
128 blocks.

```text
/addgunner aa <x> <y> <z> <radius>
/addgunner profile gunner_aa_default <x> <y> <z> <radius>
```

For command blocks use `TeamMode = fixed` and `FixedTeamId` set to a WGEvents
ID such as `t1` or `wge_t1`, or a WGCore faction UUID. Player-mode blocks can
supply `GunnerFactionId`.

## Profiles

The [bundled profiles](../src/main/resources/assets/mcheli/gunners) use
`WeaponProfile = weapon_name, profile_name` in `gunner_aa_default.txt`.
The base profile owns placement and team settings. Tune tracking and debug
output on the mapped profile.

| Field | Fallback | C-RAM | HPJ 1130 |
| --- | ---: | ---: | ---: |
| `DetectionRange` (blocks) | 180 | 320 | 420 |
| `ScanInterval` (ticks) | 4 | 2 | 2 |
| `ReactionTicks` | 10 | 4 | 3 |
| `LookSpeed` (°/tick) | 4 | 4 | 5 |
| `TrackingResponse` | 0.35 | 0.35 | 0.45 |
| `AimError` (°) | 0.15 | 0.15 | 0.10 |
| `FireTolerance` (°) | 0.9 | 0.9 | 0.8 |
| `ShortBurstFireTick` / `ShortBurstRestTick` | 18 / 6 | 18 / 6 | 24 / 4 |

`TargetMissiles`, `TargetAircraft` and `EnableShortBurst` default on. Bursts
begin with the first successful shot. `LeadFactor` defaults to 1 and zero
disables velocity lead. Radar contacts and gunner scans are independent.

### Target selection

Set **`CanBeIntercepted = true` on the incoming weapon**. Eligible threats
include enemy native missiles, rockets and flagged parent bombs, including
GPS, `_dual` and `_term` variants. Bomblets, ordinary bullets, third-party
projectiles and ground vehicles are excluded. The operator prioritizes eligible
projectiles over planes and helicopters. Unknown ownership, friendly or mixed
crew, empty aircraft and aircraft carrying creative players suppress engagement.
A missile's team comes from its shooter or launcher crew.

The server checks range, loaded terrain, native mount limits and whether a
round can arrive before its fuse expires. It predicts from target motion,
gravity and muzzle advance, updates the barrel, then checks actual alignment.
Switching targets costs reaction time. Spread, heat, bursts and terrain affect
success. Interception requires a physical hit. Projectiles use relative motion
across a tick so crossing targets can collide before a wall.

## Fire rate and tracers

The [pack tool](../tools/Set-CiwsTracers.ps1) sets `Delay = 1`, `HeatCount = 2`
and `FMURTracerGlow = true` for these native weapons.

| Weapon | `RoundsPerShot` | Rounds/s at 20 TPS | `MaxHeatCount` | `FMURTracerScale` |
| --- | ---: | ---: | ---: | ---: |
| `ac_cram_m61a1` | 4 | 80 | 4,000 | 1.0 |
| `ac_hpj1130_30mm` | 8 | 160 | 8,000 | 1.25 |

`RoundsPerShot` defaults to 1 and accepts 1–8. Multiple rounds require native
`MachineGun2` with one-tick delay. Each successful spawn consumes ammunition
and heat budget. A partial belt only fires its remaining rounds. Initial
movement is staggered with collision checks. Simultaneous guns can increase
server load. Normal reload and infinite-ammo settings apply.

The optional FMUR tracer API draws a depth-tested red glow and falls back to
the native model when unavailable. Keep `FMURBullet` off these guns.
See [pack checks](weapons.md#pack-checks) to preview changes. For an offscreen
GPU comparison, compile MCHR first and run this in the FMUR checkout.

```powershell
.\gradlew.bat ciwsTracerGpuChecks -I "<MCHR>/tools/ciws_tracer_checks.gradle" "-PmchrRoot=<MCHR>" "-PlwjglNatives=<LWJGL2 natives>" "-PangelicaCompileJar=<Angelica jar>"
```

## Troubleshooting

Enable `DebugGunner` on the active profile for `[CIWS]` and `[CIWS aim]` lines
every 40 ticks. Match the gunner ID across messages.

| Symptom | Check |
| --- | --- |
| Inactive | Mount, weapon, saved team and `AcGunnerStatus`. Missing legacy status defaults on. Explicit false remains off. |
| No acquisition | Target flags, current team, range, loaded chunks, clear sight, intercept time and yaw/pitch limits |
| Tracks without firing | Compare requested look, barrel and predicted aim. Check `CameraRotationSpeedPitch`, `DefaultYaw`, ammo and heat. Aim error above tolerance can prevent firing. |
| Wrong aim after ray tracing | Vanilla mutates the starting vector. Use disposable endpoints and 100-block segments to stay inside the voxel traversal limit. |

Test incoming and crossing threats, salvos, friendly missiles, a survival pilot,
a team change, terrain cover and depleted ammo. Verify both operators and
observers see aligned muzzle fire and no tracer through cover with shaders on
and off. Save and restart to confirm deployment ownership.

## Old worlds

`mcheli:gunner_aa` is the sole gunner egg. **Old stacks disappear on load** for
`spawn_gunner_vs_monster`, `spawn_gunner_vs_player`, `gunner_enemy`,
`gunner_friendly_stupid`, `gunner_enemy_stupid` and `spawn_npc`. NPC entities
remain registered. Legacy non-AA gunners load and can be removed but remain
inactive. The old friendly, player, enemy and PvP command forms are retired.

`GunnerProfile`, `PlacedGunnerTeam` and `GunnerOwnerUUID` preserve deployment
state. Missing profiles fall back to built-in tuning. Replace teamless operators.
`StupidGunner` is ignored. The `ciws_cram` block uses BlockID 34750.
