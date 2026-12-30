package mcheli;

import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.plane.MCP_EntityPlane;
import mcheli.tank.MCH_EntityTank;
import mcheli.weapon.MCH_EntityBaseBullet;
import mcheli.weapon.MCH_IMissile;
import mcheli.weapon.MCH_WeaponSet;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.MathHelper;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import java.util.UUID;

public class MCH_EntityInfo {
    public static final byte CM_FLAG_CHAFF = 1;
    public static final byte CM_FLAG_ECM = 1 << 1;
    public static final byte CM_FLAG_JAMMING = 1 << 2;

    public int entityId;
    public String worldName;
    public String entityName;
    public String entityClassName;
    public double posX;
    public double posY;
    public double posZ;
    public double lastTickPosX;
    public double lastTickPosY;
    public double lastTickPosZ;
    public float rotationYaw;
    public float rotationPitch;
    public float rotationRoll;
    public float turretYaw;
    public float turretPitch;
    /** Tank weapon sets in definition order. Absent on legacy snapshots. */
    public WeaponAim[] tankWeaponAim;
    /** Server part rotation: 0 is extended, 90 is retracted; NaN means unavailable. */
    public float landingGearRotation = Float.NaN;
    public float wingRotation = Float.NaN;
    /** Some planes animate the main wings with AddPartThrottle independently of AddPartWing. */
    public float planeThrottle = Float.NaN;
    public boolean destroyed;
    /** Server-owned ARM eligibility; false when an older server does not supply it. */
    public boolean armEmitter;
    /** Stable across chunk reloads even when the numeric entity ID changes. */
    public UUID aircraftUuid;
    /** Packed block/sky light from the server; -1 for older snapshot packets. */
    public int packedLight = -1;
    public float cargoCanopyOffset = Float.NaN;
    /** Server-calculated altitude above terrain; NaN when an older snapshot did not provide it. */
    public double altitudeAboveGround = Double.NaN;
    /** Server-resolved crew/player team; empty when the entity has no team. */
    public String teamName = "";
    public byte countermeasureFlags;
    public long countermeasureUntilTick;
    public long lastUpdateTime;

    public static final class WeaponAim {
        public static final int MAX_SETS = 32;
        public final float yaw, pitch, turretYaw, defaultYaw;

        public WeaponAim(float yaw, float pitch, float turretYaw, float defaultYaw) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.turretYaw = turretYaw;
            this.defaultYaw = defaultYaw;
        }

        public boolean isFinite() {
            return Float.isFinite(yaw) && Float.isFinite(pitch)
                && Float.isFinite(turretYaw) && Float.isFinite(defaultYaw);
        }
    }

    static WeaponAim[] captureTankWeaponAim(MCH_WeaponSet[] weapons, int definitionCount) {
        if (definitionCount == 0 || definitionCount > WeaponAim.MAX_SETS
                || weapons.length != definitionCount) return null;
        WeaponAim[] result = new WeaponAim[definitionCount];
        for (int i = 0; i < definitionCount; ++i) {
            MCH_WeaponSet weapon = weapons[i];
            if (weapon == null) return null;
            WeaponAim aim = new WeaponAim(weapon.rotationYaw, weapon.rotationPitch,
                weapon.rotationTurretYaw, weapon.defaultRotationYaw);
            if (!aim.isFinite()) return null;
            result[i] = aim;
        }
        return result;
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ) {
        this(entityId, worldName, entityName, entityClassName, posX, posY, posZ, lastTickPosX, lastTickPosY, lastTickPosZ, 0.0F, 0.0F, (byte)0, -1L);
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ, byte countermeasureFlags, long countermeasureUntilTick) {
        this(entityId, worldName, entityName, entityClassName, posX, posY, posZ, lastTickPosX, lastTickPosY, lastTickPosZ, 0.0F, 0.0F, countermeasureFlags, countermeasureUntilTick);
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ,
                          float rotationYaw, float rotationPitch, byte countermeasureFlags, long countermeasureUntilTick) {
        this(entityId, worldName, entityName, entityClassName, posX, posY, posZ, lastTickPosX, lastTickPosY, lastTickPosZ,
            rotationYaw, rotationPitch, countermeasureFlags, countermeasureUntilTick, 0.0F);
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ,
                          float rotationYaw, float rotationPitch, byte countermeasureFlags, long countermeasureUntilTick, float rotationRoll) {
        this(entityId, worldName, entityName, entityClassName, posX, posY, posZ, lastTickPosX, lastTickPosY, lastTickPosZ,
            rotationYaw, rotationPitch, countermeasureFlags, countermeasureUntilTick, rotationRoll, false);
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ,
                          float rotationYaw, float rotationPitch, byte countermeasureFlags, long countermeasureUntilTick, float rotationRoll, boolean destroyed) {
        this(entityId, worldName, entityName, entityClassName, posX, posY, posZ, lastTickPosX, lastTickPosY, lastTickPosZ,
            rotationYaw, rotationPitch, countermeasureFlags, countermeasureUntilTick, rotationRoll, destroyed, rotationYaw, rotationPitch);
    }

    public MCH_EntityInfo(int entityId, String worldName, String entityName, String entityClassName, double posX, double posY, double posZ, double lastTickPosX, double lastTickPosY, double lastTickPosZ,
                          float rotationYaw, float rotationPitch, byte countermeasureFlags, long countermeasureUntilTick, float rotationRoll, boolean destroyed,
                          float turretYaw, float turretPitch) {
        this.entityId = entityId;
        this.worldName = worldName;
        this.entityName = entityName;
        this.entityClassName = entityClassName;
        this.posX = posX;
        this.posY = posY;
        this.posZ = posZ;
        this.lastTickPosX = lastTickPosX;
        this.lastTickPosY = lastTickPosY;
        this.lastTickPosZ = lastTickPosZ;
        this.rotationYaw = rotationYaw;
        this.rotationPitch = rotationPitch;
        this.rotationRoll = rotationRoll;
        this.turretYaw = turretYaw;
        this.turretPitch = turretPitch;
        this.destroyed = destroyed;
        this.countermeasureFlags = countermeasureFlags;
        this.countermeasureUntilTick = countermeasureUntilTick;
        this.lastUpdateTime = System.currentTimeMillis();
    }

    public static MCH_EntityInfo createInfo(Entity e) {
        long worldTick = (e != null && e.worldObj != null) ? e.worldObj.getTotalWorldTime() : 0L;
        return createInfo(e, worldTick);
    }

    public static MCH_EntityInfo createInfo(Entity e, long worldTick) {
        String name = e.getCommandSenderName();
        byte countermeasureFlags = 0;
        long countermeasureUntilTick = -1L;
        if (e instanceof MCH_EntityAircraft) {
            MCH_EntityAircraft ac = (MCH_EntityAircraft) e;
            if (ac.getAcInfo() != null) {
                name = ac.getAcInfo().name;
            }
            if (ac.isChaffUsing()) {
                countermeasureFlags |= CM_FLAG_CHAFF;
            }
            if (ac.isECMJammerUsing()) {
                countermeasureFlags |= CM_FLAG_ECM;
            }
            if (ac.jammingTick > 0) {
                countermeasureFlags |= CM_FLAG_JAMMING;
            }
            if (countermeasureFlags != 0) {
                countermeasureUntilTick = worldTick + 8L;
            }
        }
        if (e instanceof MCH_EntityBaseBullet) {
            MCH_EntityBaseBullet b = (MCH_EntityBaseBullet) e;
            if (b.getInfo() != null) {
                name = b.getInfo().name;
            }
        }
        MCH_EntityAircraft aircraft = e instanceof MCH_EntityAircraft ? (MCH_EntityAircraft)e : null;
        float rotationRoll = aircraft != null ? aircraft.getRotRoll() : 0.0F;
        float turretYaw = aircraft != null ? aircraft.getLastRiderYaw() : e.rotationYaw;
        float turretPitch = aircraft != null ? aircraft.getLastRiderPitch() : e.rotationPitch;
        boolean destroyed = aircraft != null && aircraft.isDestroyed();
        MCH_EntityInfo info = new MCH_EntityInfo(e.getEntityId(),
            e.worldObj.getWorldInfo().getWorldName(),
            name,
            e.getClass().getName(),
            e.posX, e.posY, e.posZ,
            e.lastTickPosX, e.lastTickPosY, e.lastTickPosZ,
            e.rotationYaw, e.rotationPitch,
            countermeasureFlags, countermeasureUntilTick, rotationRoll, destroyed, turretYaw, turretPitch
        );
        if (e instanceof MCH_IMissile && e instanceof MCH_EntityBaseBullet) {
            // Distant radars infer closing direction from this pair. Use the same flight
            // segment as the projectile collision sweep, even when lastTickPos was reset.
            MCH_EntityBaseBullet missile = (MCH_EntityBaseBullet)e;
            boolean moved = missile.hasMovedThisWorldTick()
                && (e.posX != e.prevPosX || e.posY != e.prevPosY || e.posZ != e.prevPosZ);
            info.lastTickPosX = moved ? e.prevPosX : e.posX - e.motionX * missile.accelerationFactor;
            info.lastTickPosY = moved ? e.prevPosY : e.posY - e.motionY * missile.accelerationFactor;
            info.lastTickPosZ = moved ? e.prevPosZ : e.posZ - e.motionZ * missile.accelerationFactor;
        }
        if (aircraft != null) {
            info.aircraftUuid = e.getUniqueID();
            info.cargoCanopyOffset = mcheli.parachute.MCH_EntityParachute.cargoCanopyOffset(aircraft);
            info.armEmitter = aircraft.isArmEmitterRadiating();
            info.landingGearRotation = aircraft.getLandingGearRotation();
            if (aircraft instanceof MCP_EntityPlane && ((MCP_EntityPlane) aircraft).partWing != null) {
                info.wingRotation = ((MCP_EntityPlane) aircraft).getWingRotation();
            }
            if (aircraft instanceof MCP_EntityPlane && aircraft.getAcInfo() != null && aircraft.getAcInfo().havePartThrottle()) {
                info.planeThrottle = MathHelper.clamp_float((float) aircraft.getCurrentThrottle(), 0.0F, 1.0F);
            }
            if (aircraft instanceof MCH_EntityTank && aircraft.getAcInfo() != null && !destroyed) {
                info.tankWeaponAim = captureTankWeaponAim(aircraft.weapons, aircraft.getAcInfo().getWeaponNum());
            }
        }
        info.altitudeAboveGround = computeServerAgl(e);
        if (!e.worldObj.isRemote && aircraft != null) {
            int x = MathHelper.floor_double(e.posX);
            int y = MathHelper.floor_double(e.posY - e.yOffset
                + (e.boundingBox.maxY - e.boundingBox.minY) * 0.66D);
            int z = MathHelper.floor_double(e.posZ);
            // World.getLightBrightnessForSkyBlocks is client-only in 1.7.10 and is
            // absent on dedicated servers, including Crucible. Pack its two light
            // components from the server's saved values instead.
            int sky = e.worldObj.provider.hasNoSky ? 0
                : getServerLightComponent(e.worldObj, EnumSkyBlock.Sky, x, y, z);
            int block = getServerLightComponent(e.worldObj, EnumSkyBlock.Block, x, y, z);
            info.packedLight = aircraft.haveSearchLight() && aircraft.isSearchLightON()
                ? 15728880 : sky << 20 | block << 4;
        }
        info.teamName = resolveTeamName(e, aircraft);
        return info;
    }

    private static int getServerLightComponent(World world, EnumSkyBlock type, int x, int y, int z) {
        int light = world.getSavedLightValue(type, x, y, z);
        if (world.getBlock(x, y, z).getUseNeighborBrightness()) {
            light = world.getSavedLightValue(type, x, y + 1, z);
            light = Math.max(light, world.getSavedLightValue(type, x + 1, y, z));
            light = Math.max(light, world.getSavedLightValue(type, x - 1, y, z));
            light = Math.max(light, world.getSavedLightValue(type, x, y, z + 1));
            light = Math.max(light, world.getSavedLightValue(type, x, y, z - 1));
        }
        return light;
    }

    private static String resolveTeamName(Entity entity, MCH_EntityAircraft aircraft) {
        if (aircraft != null) {
            for (int seatId = 0; seatId <= aircraft.getSeatNum(); ++seatId) {
                Entity occupant = aircraft.getEntityBySeatId(seatId);
                if (occupant instanceof EntityLivingBase) {
                    Team team = ((EntityLivingBase)occupant).getTeam();
                    if (team != null) {
                        return team.getRegisteredName();
                    }
                }
            }
        }
        if (entity instanceof EntityLivingBase) {
            Team team = ((EntityLivingBase)entity).getTeam();
            if (team != null) {
                return team.getRegisteredName();
            }
        }
        return "";
    }

    private static double computeServerAgl(Entity entity) {
        if (entity == null || entity.worldObj == null || entity.worldObj.isRemote) {
            return Double.NaN;
        }
        int blockX = MathHelper.floor_double(entity.posX);
        int blockZ = MathHelper.floor_double(entity.posZ);
        if (!entity.worldObj.blockExists(blockX, 0, blockZ)) {
            return Double.NaN;
        }
        int groundY = entity.worldObj.getHeightValue(blockX, blockZ);
        return entity.posY - (double)groundY;
    }

    public boolean isCountermeasureActive(long worldTick) {
        return this.countermeasureFlags != 0 && this.countermeasureUntilTick >= worldTick;
    }

    public boolean isArmEmitterForWeapon(String weaponType) {
        if (!this.armEmitter || this.destroyed || this.entityClassName == null) return false;
        if ("atmissile".equalsIgnoreCase(weaponType)) {
            return this.entityClassName.contains("MCH_EntityTank") || this.entityClassName.contains("MCH_EntityVehicle");
        }
        if ("aamissile".equalsIgnoreCase(weaponType)) {
            return this.entityClassName.contains("MCP_EntityPlane") || this.entityClassName.contains("MCH_EntityHeli");
        }
        return false;
    }

    public boolean isElectronicCountermeasureActive(long worldTick) {
        int electronicFlags = CM_FLAG_ECM | CM_FLAG_JAMMING;
        return (this.countermeasureFlags & electronicFlags) != 0 && this.countermeasureUntilTick >= worldTick;
    }

    public double getDistanceToEntity(Entity e) {
        return Math.sqrt((e.posX - posX) * (e.posX - posX) + (e.posY - posY) * (e.posY - posY) + (e.posZ - posZ) * (e.posZ - posZ));
    }

    public double getDistanceSqToEntity(Entity e) {
        return (e.posX - posX) * (e.posX - posX) + (e.posY - posY) * (e.posY - posY) + (e.posZ - posZ) * (e.posZ - posZ);
    }

    public double getHorizonalDistanceSqToEntity(Entity e) {
        return (e.posX - posX) * (e.posX - posX) + (e.posZ - posZ) * (e.posZ - posZ);
    }
}
