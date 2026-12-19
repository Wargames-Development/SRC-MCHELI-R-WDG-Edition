# Survival vehicle pickup

The server's existing `config/mcheli.cfg` now includes:

```ini
EnableSurvivalVehiclePickup = false
```

With this default, vehicles without an override (including aircraft, tanks,
helicopters, and static weapons) cannot be removed as items by survival attacks.
Set it to `true` to enable pickup by default instead.

Any vehicle `.txt` definition can override that default in either direction:

```ini
SurvivalPickup = true
```

Add this line to the tripod TOW launcher's definition to allow survival players
to pick it up and place it again. Leave the line out of the A-10, Abrams, and
other large vehicles to inherit the disabled default. `SurvivalPickup = false`
explicitly denies pickup even when the global default is enabled. These content
pack definitions are not included in this source checkout, so the TOW definition
must be updated in the installed content pack.

`PreventingBroken = true` disables all survival pickup. A vehicle that allows
survival pickup inherits the server's `BreakableOnlyPickaxe` setting unless its
definition specifies its own value. With `SurvivalPickup = true` and
`BreakableOnlyPickaxe = false`, survival players can pick up an empty M220 TOW or
9M133 Kornet with a bare-hand hit. The normal rider and multiplayer attack
checks still apply. A rejected pickup leaves vehicle HP unchanged. This
applies to direct player strikes with an empty hand or any held item.
Projectiles and explosions still follow the usual damage rules.

Creative removal bypasses the survival settings. Existing
`DropItemInCreativeMode` and sneaking behavior still determine whether creative
removal drops a vehicle item.

Pickup no longer adds damage or forces an engine shutdown. With the existing
`ItemDamage = true` default, placing the dropped item restores its previous HP.
`ItemDamage = false` retains its usual behavior of not saving damage on new
drops. Previously damaged pickup items retain their saved damage for backward
compatibility; they are not automatically repaired. Fuel and ammunition use the
existing item serialization.

Restart after editing server config/content definitions; distribute updated
content definitions to clients as usual. Definition reload also resets a removed
`SurvivalPickup` override to inheritance.

## Manual regression checklist

1. With default config and no definition overrides, strike an M109, A-10 and
   Abrams in survival with an empty hand, sword and pickaxe. Check that each
   stays in place at the same HP. Verify a penetrating round can still damage it.
2. Give the TOW `SurvivalPickup = true`. Pick up and place it in survival at full
   health, then repeat with a damaged launcher. With `ItemDamage = true`, HP must
   remain unchanged across each pickup/placement. Verify fuel/ammunition remain
   consistent with their existing persistence settings.
3. Enable the global default. Confirm a vehicle without an override can be
   picked up, while one with `SurvivalPickup = false` cannot.
4. Enable `BreakableOnlyPickaxe = true` on the server. Confirm a launcher's
   `BreakableOnlyPickaxe = false` override allows bare-hand pickup and an opted-in
   vehicle that inherits the server value still requires a pickaxe. Enable
   `PreventingBroken = true` and confirm both vehicles deny survival pickup.
5. In creative, remove vehicles with both overrides and both global defaults.
   Confirm removal still works; check sneaking and `DropItemInCreativeMode` for
   the expected item drops.
6. Repeat pickup/placement on a dedicated server with another player watching.
   Confirm exactly one dropped item and no leftover vehicle entity. Check an
   occupied vehicle against the existing rider/pickaxe rules.
7. Reload a definition after removing its override, and restart with an older
   config missing the new key. Confirm both inherit the disabled default.
