package mcheli.weapon;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_MOD;
import mcheli.MCH_PlayerViewHandler;
import mcheli.MCH_RayTracer;
import mcheli.MCH_VehicleControls;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_EntityHide;
import mcheli.aircraft.MCH_EntityHitBox;
import mcheli.aircraft.MCH_EntitySeat;
import mcheli.chain.MCH_EntityChain;
import mcheli.flare.MCH_EntityChaff;
import mcheli.integration.wgmap.client.WGMapLaserClientBridge;
import mcheli.network.packets.PacketLaserGuidanceTargeting;
import mcheli.network.packets.PacketLaserStateSync;
import mcheli.render.MCH_RenderFarVehicle;
import mcheli.render.MCH_RenderGPSPosition;
import mcheli.tank.MCH_EntityTank;
import mcheli.uav.MCH_EntityUavStation;
import mcheli.wrapper.W_Entity;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.List;

import static mcheli.MCH_RayTracer.rayTraceAllBlocks;

public class MCH_LaserGuidanceSystem implements MCH_IGuidanceSystem {

    private static final int ACTIVE_LASER_SYNC_INTERVAL_TICKS = 2;
    private static final int PENDING_MARKER_TICKS = 3;

    public World worldObj;
    public double targetPosX;
    public double targetPosY;
    public double targetPosZ;
    public boolean targeting = false;
    public boolean targetConfirmed;
    private java.util.UUID followedVehicle;
    private MCH_EntityAircraft liveFollowTarget;
    private boolean gunnerFollow;
    private World markerWorld;
    private Entity markerUser;
    private long markerConfirmedAt = Long.MIN_VALUE;
    private boolean terrainMarkerPending;
    @SideOnly(Side.CLIENT)
    public MCH_EntityLockBox lockBox;
    public MCH_WeaponParam param;
    public boolean hasLaserGuidancePod = true;
    public boolean lockEntity = false;
    public boolean cameraFollowLockEntity = false;
    public float cameraFollowStrength = 0.3f;
    protected Entity user;
    public boolean sendToServer = false;

    void publishAircraftLaserState(Entity user, boolean active, double x, double y, double z) {
        if (user == null || user.worldObj == null) {
            return;
        }
        long now = user.worldObj.getTotalWorldTime();
        int ownerId = user.getEntityId();
        long sequence = MCH_LaserStateStore.updateClientStateForNetwork(ownerId, MCH_LaserStateStore.SOURCE_AIRCRAFT,
            x, y, z, active, now, ACTIVE_LASER_SYNC_INTERVAL_TICKS);
        if (sequence == MCH_LaserStateStore.NO_NETWORK_UPDATE) {
            return;
        }
        MCH_MOD.getPacketHandler().sendToServer(
            new PacketLaserStateSync(MCH_LaserStateStore.SOURCE_AIRCRAFT, sequence, active, x, y, z, ownerId)
        );
    }

    @Override
    public double getLockPosX() {
        return targetPosX;
    }

    @Override
    public double getLockPosY() {
        return targetPosY;
    }

    @Override
    public double getLockPosZ() {
        return targetPosZ;
    }

    @Override
    public void update() {
        if (worldObj.isRemote) updateClient();
    }

    @SideOnly(Side.CLIENT)
    private void updateClient() {
            targetConfirmed = false;
            terrainMarkerPending = false;
            if (!targeting || user == null || user.worldObj != worldObj) {
                clearTrackedVehicle();
                gunnerFollow = false;
                markerWorld = null;
                markerUser = null;
                markerConfirmedAt = Long.MIN_VALUE;
                return;
            }

            float yaw;
            float pitch;
            MCH_EntityAircraft ac = null; //玩家乘坐的实体
            if (user.ridingEntity instanceof MCH_EntityAircraft) {
                ac = (MCH_EntityAircraft) user.ridingEntity;
            } else if (user.ridingEntity instanceof MCH_EntitySeat) {
                ac = ((MCH_EntitySeat) user.ridingEntity).getParent();
            } else if (user.ridingEntity instanceof MCH_EntityUavStation) {
                ac = ((MCH_EntityUavStation) user.ridingEntity).getControlAircract();
            }

            Minecraft mc = Minecraft.getMinecraft();
            boolean aircraftView = MCH_VehicleControls.isFlyingVehicle(ac);
            gunnerFollow = hasLaserGuidancePod && aircraftView && user == mc.thePlayer
                && mc.gameSettings.thirdPersonView == 0 && ac.getIsGunnerMode(user) && !ac.isMissileCameraMode(user);
            boolean followTargetWithView = cameraFollowLockEntity && !gunnerFollow && (ac == null || aircraftView);
            if (hasLaserGuidancePod) {
                yaw = user.rotationYaw;  // 获取玩家的偏航角度
                pitch = user.rotationPitch;  // 获取玩家的俯仰角度
            } else {
                if (ac == null) return;
                yaw = ac.rotationYaw;
                pitch = ac.rotationPitch;
            }

            // 计算目标方向的三维坐标变化量
            double targetX = -MathHelper.sin(yaw / 180.0F * (float) Math.PI) * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
            double targetZ = MathHelper.cos(yaw / 180.0F * (float) Math.PI) * MathHelper.cos(pitch / 180.0F * (float) Math.PI);
            double targetY = -MathHelper.sin(pitch / 180.0F * (float) Math.PI);

            // 计算方向的距离
            double maxDist = 1500.0;

            // Logic ticks must not use RenderManager's previous rendered frame origin.
            // FOV/zoom changes projection, not the world-space designation ray.
            Entity camera=mc.renderViewEntity;
            if(camera==null || camera.worldObj!=worldObj) camera=user;
            double posX=camera.posX,posY=camera.posY,posZ=camera.posZ;

            // 计算发射源
            Vec3 src = W_WorldFunc.getWorldVec3(this.worldObj, posX, posY, posZ);
            Vec3 look = Vec3.createVectorHelper(targetX, targetY, targetZ);
            if (hasLaserGuidancePod && ac != null && user instanceof EntityPlayer) {
                Vec3[] aim = MCH_RenderGPSPosition.getRenderedGunnerAim((EntityPlayer) user);
                if (aim != null) {
                    src = aim[0];
                    look = aim[1];
                }
            }
            Vec3 end = src.addVector(look.xCoord * maxDist, look.yCoord * maxDist, look.zCoord * maxDist);

            if (gunnerFollow && lockEntity && followedVehicle != null) {
                Vec3 retainedPoint = retainedGunnerTarget(ac, src, end);
                if (retainedPoint != null && src.squareDistanceTo(retainedPoint) <= maxDist * maxDist
                        && clearTerrainTo(src, retainedPoint)) {
                    targetPosX = retainedPoint.xCoord;
                    targetPosY = retainedPoint.yCoord;
                    targetPosZ = retainedPoint.zCoord;
                    targetConfirmed = true;
                    publishClientTarget();
                    return;
                }
                clearTrackedVehicle();
            }

            // 射线检测
            MovingObjectPosition hitResult;

            if(lockEntity) {
                hitResult = laserRaytrace(user, ac, src, look, end);
            } else {
                hitResult = MCH_RayTracer.rayTrace(worldObj, src, end);
            }
            WGMapLaserClientBridge.Trace terrain = WGMapLaserClientBridge.traceDetailed(worldObj, src, end, hitResult);
            hitResult = terrain.hit;
            java.util.UUID retained = ac == null && cameraFollowLockEntity ? followedVehicle : null;
            MCH_RenderFarVehicle.LaserTarget lod = lockEntity
                    ? MCH_RenderFarVehicle.findLaserTarget(worldObj, src, end,
                            retained, ac == null ? -1 : ac.getEntityId()) : null;
            if (lod != null && (lod.uuid.equals(retained) || hitResult == null
                    || lod.hitDistanceSq < src.squareDistanceTo(hitResult.hitVec))) {
                if (!clearTerrainTo(src, lod.centre)) lod = null;
            } else lod = null;
            targetConfirmed = lod != null || terrain.known;
            if (!targetConfirmed) {
                clearTrackedVehicle();
                // Only the HUD can retain the previous point while DH reads the new aim path.
                terrainMarkerPending = terrain.dhPending;
                if (sendToServer) MCH_MOD.getPacketHandler().sendToServer(new PacketLaserGuidanceTargeting(false, 0, 0, 0));
                return; // Pending terrain is not a confirmed 1,500 m designation.
            }

            // 如果没有检测到碰撞，则返回默认的目标位置
            if (hitResult == null) {
                hitResult = new MovingObjectPosition(null, end);  // 使用目标点作为默认值
            }

            if (lod != null) {
                targetPosX = lod.centre.xCoord; targetPosY = lod.centre.yCoord; targetPosZ = lod.centre.zCoord;
                followedVehicle = lod.uuid;
                liveFollowTarget = null;
                if (followTargetWithView)
                    MCH_PlayerViewHandler.updatePlayerViewDirection(user, targetPosX, targetPosY, targetPosZ, cameraFollowStrength);
            } else if(hitResult.entityHit != null) {
                boolean jamming = false;
                //无法锁定释放烟雾弹的地面载具
                if(hitResult.entityHit instanceof MCH_EntityTank && ((MCH_EntityTank) hitResult.entityHit).isUsingFlareType(10)) {
                    clearTrackedVehicle();
                    targetPosX = hitResult.hitVec.xCoord;
                    targetPosY = hitResult.hitVec.yCoord;
                    targetPosZ = hitResult.hitVec.zCoord;
                    jamming = true;
                }

                if(!jamming) {
                    liveFollowTarget = hitResult.entityHit instanceof MCH_EntityAircraft ? (MCH_EntityAircraft) hitResult.entityHit : null;
                    followedVehicle = liveFollowTarget == null ? null : liveFollowTarget.getUniqueID();
                    targetPosX = hitResult.entityHit.posX;
                    targetPosY = hitResult.entityHit.posY + hitResult.entityHit.height / 2;
                    targetPosZ = hitResult.entityHit.posZ;
                    //让玩家的视角跟随锁定的实体
                    if (followTargetWithView) {
                        MCH_PlayerViewHandler.updatePlayerViewDirection(user, targetPosX, targetPosY, targetPosZ, cameraFollowStrength);
                    }
                }

            } else {
                clearTrackedVehicle();
                targetPosX = hitResult.hitVec.xCoord;
                targetPosY = hitResult.hitVec.yCoord;
                targetPosZ = hitResult.hitVec.zCoord;
            }

            publishClientTarget();
    }

    @SideOnly(Side.CLIENT)
    public void clearTrackedVehicle() {
        followedVehicle = null;
        liveFollowTarget = null;
    }

    @SideOnly(Side.CLIENT)
    private Vec3 retainedGunnerTarget(MCH_EntityAircraft ac, Vec3 from, Vec3 end) {
        if (liveFollowTarget != null) {
            return liveTrackedCenter(1.0F);
        }
        MCH_RenderFarVehicle.LaserTarget lod =
            MCH_RenderFarVehicle.findLaserTarget(worldObj, from, end, followedVehicle, ac.getEntityId());
        return lod != null && followedVehicle.equals(lod.uuid) ? lod.centre : null;
    }

    @SideOnly(Side.CLIENT)
    private Vec3 liveTrackedCenter(float partialTicks) {
        MCH_EntityAircraft target = liveFollowTarget;
        if (target == null || target.isDead || target.worldObj != worldObj
            || target.isDestroyed()
            || (target instanceof MCH_EntityTank && ((MCH_EntityTank) target).isUsingFlareType(10))) return null;
        if (partialTicks >= 1.0F) {
            return Vec3.createVectorHelper(target.posX, target.posY + target.height / 2.0D, target.posZ);
        }
        return Vec3.createVectorHelper(
            target.lastTickPosX + (target.posX - target.lastTickPosX) * partialTicks,
            target.lastTickPosY + (target.posY - target.lastTickPosY) * partialTicks + target.height / 2.0D,
            target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partialTicks);
    }

    @SideOnly(Side.CLIENT)
    public Vec3 getGunnerTrackedPoint(EntityPlayer viewer, float partialTicks) {
        if (!gunnerFollow || !targeting || !targetConfirmed || followedVehicle == null || viewer != markerUser
            || viewer.worldObj != markerWorld || worldObj.getTotalWorldTime() - markerConfirmedAt > 2L) {
            return null;
        }
        return liveFollowTarget == null ? Vec3.createVectorHelper(targetPosX, targetPosY, targetPosZ)
            : liveTrackedCenter(partialTicks);
    }

    @SideOnly(Side.CLIENT)
    private void publishClientTarget() {
        markerWorld = worldObj;
        markerUser = user;
        markerConfirmedAt = worldObj.getTotalWorldTime();
        if(sendToServer) {
            MCH_MOD.getPacketHandler().sendToServer(new PacketLaserGuidanceTargeting(true, targetPosX, targetPosY, targetPosZ));
        }

        if (lockBox != null) {
            lockBox.setPosition(targetPosX, targetPosY, targetPosZ);
        } else {
            lockBox = new MCH_EntityLockBox(worldObj);
            worldObj.spawnEntityInWorld(lockBox);
        }
    }

    @SideOnly(Side.CLIENT)
    private boolean clearTerrainTo(Vec3 start, Vec3 target) {
        MovingObjectPosition liveCover = MCH_RayTracer.rayTrace(worldObj, start, target);
        WGMapLaserClientBridge.Trace cover = WGMapLaserClientBridge.traceDetailed(worldObj, start, target, liveCover);
        return cover.known && (cover.hit == null || start.distanceTo(cover.hit.hitVec) + 0.1D >= start.distanceTo(target));
    }

    @SideOnly(Side.CLIENT)
    public boolean shouldDrawMarker(Entity viewer) {
        return targeting && viewer != null && viewer == markerUser && viewer.worldObj == markerWorld
                && worldObj == markerWorld && (targetConfirmed || showPendingMarker(
                        terrainMarkerPending, markerConfirmedAt, markerWorld.getTotalWorldTime()));
    }

    static boolean showPendingMarker(boolean pending, long confirmedAt, long tick) {
        return pending && confirmedAt != Long.MIN_VALUE && tick >= confirmedAt && tick - confirmedAt <= PENDING_MARKER_TICKS;
    }

    public static boolean canHitByLaser(Entity entity, Entity user, Entity ac) {
        if (entity == null) return false;
        if (W_Entity.isEqual(entity, ac)) return false;
        if (W_Entity.isEqual(entity, user.ridingEntity)) return false;
        if (entity instanceof MCH_EntityChaff) return true;
        return entity instanceof MCH_EntityAircraft;
    }

    @SideOnly(Side.CLIENT)
    public static MovingObjectPosition laserRaytrace(Entity user, Entity ac, Vec3 start, Vec3 lookVec, Vec3 end) {
        double distance = start.distanceTo(end);
        Entity pointedEntity = null;
        MovingObjectPosition result = MCH_RayTracer.rayTrace(user.worldObj, start, end);
        // Let entities behind soft plants participate; the final laser trace still checks solid cover.
        if (WGMapLaserClientBridge.isIgnoredPlantHit(user.worldObj, result)) result = null;
        double dist = distance;
        if (result != null) {
            dist = result.hitVec.distanceTo(start);
        }
        Vec3 hitVec = null;
        AxisAlignedBB rayBounds = AxisAlignedBB.getBoundingBox(
            Math.min(start.xCoord, end.xCoord), Math.min(start.yCoord, end.yCoord), Math.min(start.zCoord, end.zCoord),
            Math.max(start.xCoord, end.xCoord), Math.max(start.yCoord, end.yCoord), Math.max(start.zCoord, end.zCoord));
        List list = user.worldObj.getEntitiesWithinAABBExcludingEntity(user, rayBounds.expand(1.0D, 1.0D, 1.0D));
        double d2 = dist;

        for (Object o : list) {
            Entity entity = (Entity) o;
            if (entity.canBeCollidedWith()
                && canHitByLaser(entity, user, ac)) {
                float f2 = entity.getCollisionBorderSize();
                AxisAlignedBB axisalignedbb = entity.boundingBox.expand(f2, f2, f2);
                MovingObjectPosition movingobjectposition = axisalignedbb.calculateIntercept(start, end);
                if (axisalignedbb.isVecInside(start)) {
                    if (0.0D < d2 || d2 == 0.0D) {
                        pointedEntity = entity;
                        hitVec = movingobjectposition == null ? start : movingobjectposition.hitVec;
                        d2 = 0.0D;
                    }
                } else if (movingobjectposition != null) {
                    double d3 = start.distanceTo(movingobjectposition.hitVec);
                    if (d3 < d2 || d2 == 0.0D) {
                        if (entity == user.ridingEntity && !entity.canRiderInteract()) {
                            if (d2 == 0.0D) {
                                pointedEntity = entity;
                                hitVec = movingobjectposition.hitVec;
                            }
                        } else {
                            pointedEntity = entity;
                            hitVec = movingobjectposition.hitVec;
                            d2 = d3;
                        }
                    }
                }
            }
        }

        if (pointedEntity != null && (d2 < dist || result == null)) {
            result = new MovingObjectPosition(pointedEntity, hitVec);
        }

        return result;
    }

}
