# MCHR documentation

[Project overview](../README.md) · [Build and test](#build-and-test) · [Update an installation](#update-an-installation)

| Guide | Jump to a section |
| --- | --- |
| [Vehicles and controls](vehicles.md) | [Flight](vehicles.md#flight-and-steering) · [Observer cameras](vehicles.md#observer-cameras) · [Ships](vehicles.md#ships) · [Pickup](vehicles.md#survival-pickup) · [Countermeasures](vehicles.md#countermeasures) |
| [Ground vehicles](ground.md) | [Handling](ground.md#handling) · [Pack profiles](ground.md#pack-profiles) · [Multiplayer and aim](ground.md#multiplayer-and-aim) |
| [Weapons and damage](weapons.md) | [Mounted guns](weapons.md#mounted-guns) · [Pack checks](weapons.md#pack-checks) · [Airburst](weapons.md#airburst) · [NTM mines](weapons.md#ntm-mines) |
| [CIWS and AA gunners](ciws.md) | [Deployment](ciws.md#deployment) · [Profiles](ciws.md#profiles) · [Tracers](ciws.md#fire-rate-and-tracers) · [Troubleshooting](ciws.md#troubleshooting) · [Old worlds](ciws.md#old-worlds) |
| [Radar and laser targeting](targeting.md) | [Radar cover](targeting.md#radar-cover) · [Notching](targeting.md#missile-notching) · [Designation](targeting.md#laser-designation) |
| [Rendering and HUD](rendering.md) | [View distance](rendering.md#view-distance) · [Terrain](rendering.md#terrain-and-cover) · [Models](rendering.md#vehicle-models) · [Markers](rendering.md#hud-and-team-markers) · [Frame time](rendering.md#frame-time) |

## Build and test

Use JDK 8 with Forge 1.7.10. Set `JAVA_HOME` to the JDK and run the wrapper
from the repository root. On Linux use `./gradlew`. Add `--offline` when
dependencies are cached.

| PowerShell command | Result |
| --- | --- |
| `.\gradlew.bat compileJava` | Compile production Java |
| `.\gradlew.bat test` | Run the test suite |
| `.\gradlew.bat build` | Compile, test, reobfuscate and verify the production jar |

Use `build/libs/MCHELI-R-WDG-Edition-<version>.jar` for deployment.
`packageMod` verifies Minecraft mappings and `mcmod.info`. A successful
packaging run advances `modBuildNumber` once in [gradle.properties](../gradle.properties).
Compilation and tests alone leave it unchanged. Run development launches
separately from packaging.

- Keep `lib/`, `dev-deps/` and the Gradle wrapper. The bundled WGMap development
  jar is compile-only. To test sibling output, pass
  `"-PwgmapDevelopmentClasses=<absolute-path>/build/classes/java/main"` or
  `"-PwgcoreDevelopmentClasses=<absolute-path>/build/classes/java/main"`.
- Set `MCHR_LWJGL_NATIVES` to the LWJGL 2 native directory for optional OpenGL
  checks. [FMUR tests](weapons.md#pack-checks) need local classes and a pack.
- Gradle regenerates `build/`. Keep permanent documentation, tools and content
  outside it. Older audit reports and patch notes are available in Git history.

## Update an installation

On `barrack-NavalUpdate`, a checkout can install each successful production
build into an existing unpacked Prism instance. Put the absolute path to its
`minecraft` directory in `.gradle/naval-minecraft.txt` (one line, no quotes).
This local setting stays out of Git. Close the game, run `.\gradlew.bat build`
and restart the instance after the install message. The build replaces the
`mcheli/` classes and `mcmod.info`, updates the folder name to match the JAR,
and preserves the pack's assets. Use `-PskipNavalDeploy` to package without
installing. Tests and compilation alone leave the instance unchanged.

For manual installation, follow these steps.

1. Stop the game and server. Check the instance and installed version in
   `mcmod.info`. An unpacked folder can retain an older name.
2. Update the existing unpacked mod's `mcheli/` classes, `mcmod.info` and
   required resources together. Preserve the pack's `assets/mcheli/` definitions,
   models and textures. The source checkout contains only part of the pack.
3. Use matching versions and definitions on client and server. Keep a single
   MCHR installation. A second copy can cause a duplicate mod ID.
4. Restart, join the server, confirm the version and mount a vehicle. Check
   models, controls and textures. For `NoSuchFieldError: air` in `MCH_Lib.init`,
   verify the installed classes came from the production jar in `build/libs/`.

For old saves, review [retired eggs](ciws.md#old-worlds) and
[ship registry names](vehicles.md#ships) before updating.
