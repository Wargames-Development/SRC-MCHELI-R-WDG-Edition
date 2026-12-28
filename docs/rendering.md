# Rendering and HUD

[All guides](README.md) · [Range](#view-distance) · [Cover](#terrain-and-cover) · [Models](#vehicle-models) · [HUD](#hud-and-team-markers) · [Performance](#frame-time) · [Checks](#visual-checks)

## View distance

In the client `config/mcheli.cfg` under `[General]`, set the vehicle level of
detail (LOD) range in blocks.

```ini
VehicleLodRenderDistance = 750
```

Values clamp to 1–4,096. The unified normal and thermal model passes use true
3D distance. Contact synchronization remains 4,096 blocks. Changing this value
does not extend radar, missile or lock range.

Compatible WGMap versions can use the range plus 250 blocks for local preload.
The documented limits of 256 nearby regions and 192 MiB of payload mean a
larger range can leave gaps. Explicit laser queries use a separate corridor.
See [targeting](targeting.md#radar-cover) for the server's terrain rules.

## Terrain and cover

On the WGMap path, distant vehicles need complete current coverage and a
successful prepared depth draw. Unsupported APIs, stale meshes and failed draws
withhold affected models. With the checked draw API, verify
`TerrainDepthApi.DRAW_STATUS_VERSION = 1` and `drawPreparedDepthChecked()`.

- WGMap, FMUR and MCHR share the per-fragment physical depth curve. The mask
  begins one chunk before the visual transition to avoid gaps. Native foreground
  depth stays intact. A missing precision layer prevents projected rendering.
- Leaves count as opaque geometry even where the texture has holes. An older
  baseline missing leaf geometry needs recapture. Ordinary overlap and depth
  fixes require no terrain regeneration.
- Keep the three client mods compatible. WGMap's 1.29 freshness protocol also
  needs its server update. That migration uses authority metadata schema 7.
  Follow WGMap recovery instructions before downgrading. A changed chunk
  unloaded before capture remains unknown until repaired.

## Vehicle models

### Native and snapshot rendering

`MCH_RenderFarVehicle` prefers valid native light, then server light, then the
last valid sample. Zero is valid darkness. Only unknown light defaults to raw
sky 15 or zero in skyless worlds. Minecraft's lightmap applies weather, time and
gamma once. The offscreen layer isolates model lighting from inherited shader
programs and composites only to the first visible color output. Shader-specific
materials and shadows still need pack testing.

The optional `GEAR` trailer after `ARM1` carries one gear angle per record,
from 0° extended to 90° retracted. Loaded and distant aircraft share door,
rotation, slide and scale transforms. With missing data the last known pose
survives handoff. A new identity defaults to extended. See also
[observer rotation](vehicles.md#observer-cameras) and [tank aim](ground.md#multiplayer-and-aim).

### Distant Horizons adapter

The [vehicle adapter](../src/main/java/mcheli/lod) uses source and renderer
API v4, snapshot v4 and part payload v2. A compatible provider must register
to take ownership. The experimental DH branch used
`-Ddh.experimentalMcheliModels=true`. Check the companion build before relying
on that switch. Update both ends together.

| Boundary | Behavior |
| --- | --- |
| Source | Capture eligible visible, live aircraft and vehicles on the server thread. Snapshot limit 4 KiB including up to 3 KiB of parts and 64 generic rotating parts. |
| Tracked | Matching UUID, entity ID and model reuse the tracked visual pose, skin, brightness and part state. |
| Detached | A four-sample timeline rejects stale frames and resets on teleports or identity changes. Source blade angles and unwrapped phase preserve stopped, reverse and multi-turn rotors. Wheels and tracks use cosmetic inputs. |
| Limits | Detached contexts never join a world or tick gameplay. They skip cockpit instruments, ropes and volumetric searchlights. Invalid layouts and cyclic or oversized model bounds can withhold a model. |

Smoke or explosion relay alone does not establish distant missile-body visibility.
Check custom animations and auxiliary cameras independently.

## HUD and team markers

The HELMET overlay disables inherited world lighting and starts with white color.
It restores graphics state afterward. Durability, throttle, exit progress and
the third-person crosshair should retain their intended contrast across views.

Team triangles use a dedicated collection pass for each camera. Loaded targets
use interpolated positions, crouch height, mount state and team membership.
Fresh snapshots supply distant teammates. A mounted teammate uses the vehicle
marker. The viewer's own vehicle is suppressed. FMUR scopes collect their own
markers. Behind-camera, disabled and dead contacts should leave no triangle.

[Laser markers](targeting.md#laser-designation) draw after thermal compositing.
The DH marker integration can handle depth-aware BVR glyphs separately.

## Frame time

`MCH_ModelDisplayListCache` allows one compilation attempt per outer render
frame across near, distant and thermal views. Cached hits are free of that
limit. Remaining uncached parts draw directly until later frames. One large
part or first texture upload can still stall. Compare cold and warm routes
using per-frame timings. The earlier recurring 77.3-second stalls had no
confirmed cause. For optional OpenGL tests see [build checks](README.md#build-and-test).

## Visual checks

**Still unverified.** The DH migration checkpoint reported Angelica zoom
designation failures and stationary vehicle jitter with shaders. Recheck on
the current pack before treating either as resolved.

1. Compare 749, 750 and 751 blocks at the default range. Cross native tracking
   distance in both directions with a moving helicopter, a tank and a plane
   cycling its gear. Watch rotors, turret, seats and lights.
2. Put a vehicle immediately in front of and behind a tree crown. Repeat near
   the terrain transition, after an edit and while flying quickly. Check partial
   cover, scope zoom, thermal and picture-in-picture.
3. Compare day, dusk, rain and night with shaders off and on. Check block light,
   shaded hulls, the water surface and terrain after a vehicle draws.
4. Have a teammate crouch, mount, change teams and reconnect. Check for one
   aligned triangle in each eligible view. Test F5, F1, exit cancellation and
   scope resizing. Watch for stale markers after switching dimensions.
5. Repeat a cold route with several new models, then reload assets and repeat.
   Record slow frames, missing parts and OpenGL errors separately.
