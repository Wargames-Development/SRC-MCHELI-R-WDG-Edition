# Weapons and damage

[All guides](README.md) · [Mounted guns](#mounted-guns) · [Pack checks](#pack-checks) · [Airburst](#airburst) · [Mines](#ntm-mines)

## Mounted guns

For `MachineGun1` or `MachineGun2`, use an FMUR ammunition `ShortName` with
its exact case. Omit `FMURBullet` for native MCHR rounds. [CIWS](ciws.md#fire-rate-and-tracers)
uses native rounds with optional FMUR visuals.

```ini
FMURBullet = 50calammo
FMURBulletDamage = 1
FMURTracerBullet = 50calammoTracer
FMURTracerInterval = 1
```

- `FMURBulletDamage` defaults to 1 before ammo multipliers. `Acceleration`
  sets launch speed. FMUR controls flight, penetration, damage and rendering.
  MCHR handles the mount, spread, sound, heat, cooldown, supply and reload.
  No FMUR magazine is consumed. Missing ammo blocks firing and logs once per name.
- Set both tracer fields or omit both. Interval 1 selects a tracer every shot.
  Higher intervals count successful spawns per barrel. Reloads and operator
  changes preserve the counter until the weapon instance is recreated.
- Server shots retain their owner and source UUID. The source hull, crew, seats
  and auxiliary hitboxes ignore outgoing rounds. Client source checks are cosmetic.
  Late positive acknowledgements cannot restart elapsed local cooldown. The
  server still enforces firing, heat, ammo, switching and reload rules.

### Example pack mappings

The Trailer Mod1 audit mapped these 16 weapons. It used base damage 1 for
.50-cal and the weapon's `Power` for 7.62 mm. Kords and the EC635 weapon
labelled `.50 Cal MG` use .50-cal despite their identifiers.

| Ammo | Weapon definitions |
|---|---|
| `762x51100rdbox` | `mg_762`, `mg_mi8_762_b`, `mg_mi8_762_l`, `mg_mi8_762_r`, `ac_ah6j_2xminigun`, `ac_vt4a1_minigun` |
| `50calammo` | `gunner_mg_127`, `mg_lav25_m2hb`, `mg_m1161_m2hb`, `mg_m1a1_m2hb`, `mg_m1a2sepv3_m2hb`, `mg_m2a3_m2hb`, `mg_t90m_kord`, `mg_t90m_m2hb`, `mg_vdv_kord`, `ac_ec635_2x30mm` |

## Pack checks

Both PowerShell tools expect the unpacked `mods/MCHELI-R-WDG-Edition-1.1.8_X194`
directory. Check the actual instance and `mcmod.info` first. The folder name
can outlast the installed code version. The mounted gun tool also reads
`Flan/BFMC Gun Pack/bullets/`. These commands preview mappings.

```powershell
.\tools\Set-FmurMountedBullets.ps1 -MinecraftRoot "<minecraft-directory>"
.\tools\Set-CiwsTracers.ps1 -MinecraftRoot "<minecraft-directory>"
```

`-ReportPath` on the first tool writes a JSON inventory. Adding `-Apply` to
either tool edits the selected definitions in place without backups. Restart
both sides after synchronizing the pack.

For the optional installed-content tests, run from MCHR with compiled FMUR classes.

```powershell
.\gradlew.bat compileJava test -I tools/fmur_mounted_gun_checks.gradle "-PfmurClasses=<FMUR>/build/classes/java/main" "-PminecraftRoot=<minecraft-directory>"
```

Check each barrel from a second client. Try moving and stationary mounts,
passengers, a reload, an operator change and sustained fire under latency.
Observe beyond 20 blocks for FMUR glow. Verify that nearby enemies take damage
and the firing vehicle and crew remain clear.

## Airburst

Use **Reset Airburst Dist** on a `CanAirburst` weapon. The camera ray selects
the nearest loaded hull or rotated component, stops at terrain and skips the
firing vehicle. Empty sky clears the fuse. Distant snapshot models lack live
collision boxes. The server validates control, weapon and distance. Zero disables
programming, 6–2999 metres enables it and the existing +3 m offset applies.

Timed and proximity bursts use `ExplosionAirburst`. Native MCHR explosions
measure vehicle falloff from the nearest hull or component surface. An exposed
wing can take a hit even when the origin lies outside the blast. Cover, armour,
target multipliers, friendly-fire and WGCore checks still apply. Test a rotated
wing, a covered hull, a miss and AHEAD. Confirm a single HP change per vehicle.

## NTM mines

Use matching MCHR and HBM builds with the contact hooks. NTM owns arming,
fuses and WGCore checks. MCHR resolves the rotated contact part. Direct damage
equals base HP × part factor × vehicle explosion multiplier. The same hull
skips the generic NTM blast multiplier and duplicate splash.

| Key in `config/hbmConfig/hbmServer.json` | Default HP |
| --- | ---: |
| `MINE_HE_VEHICLE_DAMAGE` | 400 |
| `MINE_NAVAL_VEHICLE_DAMAGE` | 2,000 |

- AP mines affect infantry. Vehicles and riders do not trigger them. Either
  M1150 `MINE PLOW` box can clear an armed landmine where permitted. Other
  parts take normal hits.
- MCHR explosions can detonate armed landmines even with terrain damage off.
  Radius follows blast strength up to 16 blocks, or 15 for the M1150 line
  charge. Naval mines use their own fuse.

Check both plows, reverse contact, protected claims and a boat over a submerged
mine. For the combined Forge checks, run in the HBM checkout with Java 8.

```sh
MCHELI_TEST_CONTENT=/path/to/assets/mcheli WGCORE_TEST_JAR=/path/to/WGCore.jar python3 tools/test-artillery.py
```
