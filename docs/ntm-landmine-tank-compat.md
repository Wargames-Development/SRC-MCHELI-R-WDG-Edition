# NTM mines and MCHELI vehicles

Deploy matching builds of both mods on the server and clients. Keep the vehicle
content pack with the unpacked MCHELI classes. The integration is optional for
each mod, but older builds lack the contact and plow hooks.

NTM owns arming, fuses and WGCore checks. MCHELI resolves the contacting rotated
hitbox and applies its usual vehicle explosion rules. Direct hits use the base HP
in NTM's `config/hbmConfig/hbmServer.json` multiplied by the part's damage factor
and the vehicle's explosion multiplier. They skip the generic NTM blast multiplier
and a second splash hit on that hull.

| Server setting | Default | At 0.5× part and 1× vehicle |
| --- | ---: | ---: |
| `MINE_HE_VEHICLE_DAMAGE` | 400 | 200 |
| `MINE_NAVAL_VEHICLE_DAMAGE` | 2,000 | 1,000 |

- AP mines still hit infantry. Vehicles and their riders do not trip them, and
  their blasts do no vehicle damage. BanItems disables shrapnel mines by default.
- Either M1150 `MINE PLOW` box can clear an armed landmine without an explosion
  where the operator has permission. Other parts take the usual hit.
- MCHELI weapon explosions can detonate nearby armed landmines even if the weapon
  disables terrain damage. The radius follows blast strength up to 16 blocks.
  The M1150 line charge has a radius of 15. Naval mines use their own fuse.

## Verification

In the neighboring HBM checkout, run the combined Forge checks with Java 8
and the MCHELI content pack. Use the paths for your installation.

```sh
MCHELI_TEST_CONTENT=/path/to/assets/mcheli WGCORE_TEST_JAR=/path/to/WGCore.jar python3 tools/test-artillery.py
```

In a test world, wait for each mine to arm. Drive forward with each plow section,
reverse over another mine and compare HP with the driver's display. Fire a line
charge near a mine and repeat across a protected claim. Pass a boat over a mine
under one water block. Verify AP splash near a parked vehicle using a mob.
