# Radar and laser targeting

[All guides](README.md) · [Radar cover](#radar-cover) · [Notching](#missile-notching) · [Lasers](#laser-designation) · [In-game checks](#in-game-checks)

## Radar cover

**A visible mountain can affect radar, laser designation and distant models
differently.** Each system checks its own terrain data.

| System | Evidence | When terrain is unknown |
| --- | --- | --- |
| Vehicle radar | Opaque slices in loaded server chunks | No proof of cover there. A known wall farther along can still block the contact. |
| Laser | Live collision and trusted first hits along unloaded spans | Suspend designation and guidance across the gap. |
| [Distant models](rendering.md#terrain-and-cover) | Client depth and visibility data | Incomplete WGMap masks withhold affected models. |

[MCH_RadarTerrain](../src/main/java/mcheli/MCH_RadarTerrain.java) projects
each target box from just above the emitter. An uninterrupted opaque slice
must cover the main box and each extra box. An exposed turret or wing can keep
the contact visible. Water, glass, leaves and partial blocks do not prove full
cover. Several partial slices can leave a contact visible.

The current path reads the server's loaded chunk table. The DH and WGMap
radar adapters exist separately. This path does not call them for unloaded
ridges. Each box has an 8,192-check budget. Emitter results refresh every five
ticks. The optional `RAD1` snapshot extension carries the emitter and blocked
IDs to its crew. Clients without this data may still display covered targets.

Confirmed cover clears search, ACM acquisition and BVR tracking, prevents
radar-dependent firing or relay on that track and stops radar warning receiver
updates for it. Reacquisition still depends on sweep timing, range, sector,
altitude, speed, signature, team and countermeasures. Missing altitude data can
delay eligibility. This check applies to MCHR vehicles. Infantry, missiles,
GPS points, mortar radar and anti-radiation displays have separate rules.

## Missile notching

A radar AA missile can lose lock when its velocity and the target's velocity
are nearly perpendicular. Set these fields in the missile definition.

```ini
NotchDegrees = 85
NotchBreakTicks = 2
NotchReacquireTicks = 3
```

The angle is measured in 3D. An 85° lower edge gives an 85–95° window.
Larger values narrow it. Omission, zero and values outside the open interval
(0, 90) disable notching. Invalid or near-zero velocities do not qualify.
Break and recovery default to 2 and 3 consecutive ticks and clamp to 1–200.

After launch rigidity, a sustained notch clears steering memory and suppresses
datalink steering. Propulsion, gravity, collision and proximity fusing continue.
The launcher's radar track can remain active. Recovery requires the same live,
loaded, airborne enemy outside the window, within range and in the seeker cone.
`SemiActiveRadar` and its `PassiveRadar` alias also need launcher radar support.
Lost eligibility resets the timer. Death, unloading or ECM ends pending recovery.
Active search skips notching aircraft. Chaff and `PDHDNMaxDegree` still apply.

### Example pack settings

These Wargames Event examples are external content choices. Times are ticks.

| Missile | Window | Break / recover |
| --- | --- | --- |
| AIM-7PE2 | 80–100° | 2 / 6 |
| R-27ER, AIM-54C | 82–98° | 2 / 5 |
| R-77 | 84–96° | 2 / 4 |
| AIM-120C-8 | 85–95° | 2 / 4 |
| AIM-120D, PL-15 | 86–94° | 3 / 3 |
| AIM-120D-3, Meteor, R-77M | 87–93° | 3 / 3 |
| AIM-260, PL-16 | 88–92° | 4 / 2 |
| PAC-2, 48N6, 9M311 | Disabled | — |

## Laser designation

Aircraft and handheld lasers aim up to 1,500 blocks. Live collision takes
priority. For unloaded spans the client and server query the Distant Horizons
(DH) terrain ray API first. If the API class is absent they can use WGMap.
An incompatible or uncertain DH result leaves the span unknown. A clear path
to maximum range can confirm sky aim. An unknown path cannot.

- **Vegetation.** Laser rays ignore tall grass and ferns, dead bushes, small
  flowers, double plants, saplings, small mushrooms, wheat, carrots, potatoes,
  nether wart, reeds, vines and Et Futurum short and tall dry grass. Wood,
  leaves, grass blocks, glass, fences and slabs still participate. These
  exceptions apply only to lasers.
- **Old WGMap data.** Old unknown cells cannot identify plants. If affected,
  use **Map Data Only** on the updated WGMap server for that area, then create
  and distribute a fresh bundle. Download or Full Verify can reuse old snapshots.
- **Vehicle follow.** An entity-lock weapon considers up to 256 current visual
  poses within model range. UUID keeps follow stable across numeric ID changes.
  Own, destroyed, stale, jammed or smoke-obscured targets are excluded. Nearer
  terrain interrupts follow. A client marker alone cannot confirm a server lock.
- **HUD.** The box and range draw after thermal compositing using the captured
  camera view. F1 hides the overlay. GPS-only markers have a separate pass.

### Server validation

`PacketLaserStateSync` keeps the latest intent per channel for up to 128
players and processes at most 16 players per tick. Stale, out-of-order and
wrong-world requests are rejected. [MCH_LaserTargeting](../src/main/java/mcheli/weapon/MCH_LaserTargeting.java)
checks the weapon, pilot or handheld state, finite coordinates and forward aim.
It allows 1,536 blocks for seat offsets and 5° of angular tolerance or eight
blocks of parallax. A local search examines up to 128 entities within a box
extending 64 blocks around the requested position. The server traces up to
8,192 steps, uses a nearer confirmed surface and expires guidance in its
owning world. Launch mode determines whether a missile follows TV or laser input.

## In-game checks

1. Track a vehicle, hide it behind a loaded wall, then expose its turret.
   Compare radar, lock and warning display. Switch seats and reconnect.
2. Cross at 86° against the example AIM-120C-8 and AIM-260. Only the former
   should break lock. Repeat with a semi-active missile and drop launcher support.
3. Designate at close range and at 500–1,400 blocks with aircraft, UAV and
   handheld views. Try plants, a solid tree, a nearer wall and a missing region.
   Check range, zoom and thermal alignment before testing guidance.
4. Release the laser, change weapons, switch TV mode and change worlds. Verify
   that the old point disappears. See [visual checks](rendering.md#visual-checks)
   for shader and zoom limitations.
