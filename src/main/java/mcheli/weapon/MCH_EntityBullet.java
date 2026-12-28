package mcheli.weapon;

import cpw.mods.fml.common.registry.IEntityAdditionalSpawnData;
import io.netty.buffer.ByteBuf;
import mcheli.plane.MCP_EntityPlane;
import mcheli.MCH_Config;
import mcheli.MCH_Lib;
import mcheli.wrapper.W_MovingObjectPosition;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.List;

public class MCH_EntityBullet extends MCH_EntityBaseBullet implements IEntityAdditionalSpawnData {

    // Optional visual origin for the first rendered tick. Older spawns have no tail.
    int visualPlaneId;
    Vec3 visualOrigin;

    @Override
    public void setParameterFromWeapon(MCH_WeaponBase weapon, Entity aircraft, Entity user) {
        super.setParameterFromWeapon(weapon, aircraft, user);
        if (aircraft instanceof MCP_EntityPlane && !weapon.onTurret) {
            MCP_EntityPlane plane = (MCP_EntityPlane) aircraft;
            if (!plane.isUAV() && !plane.isTargetDrone() && plane.getDirectRiddenByEntity() == user) {
                visualPlaneId = plane.getEntityId();
                visualOrigin = weapon.muzzleFlashPosition != null ? weapon.muzzleFlashPosition : weapon.position;
            }
        }
    }

    @Override
    public void writeSpawnData(ByteBuf data) {
        if (visualOrigin == null || getCountOnUpdate() > 1) return;
        data.writeInt(visualPlaneId);
        data.writeFloat((float) visualOrigin.xCoord);
        data.writeFloat((float) visualOrigin.yCoord);
        data.writeFloat((float) visualOrigin.zCoord);
    }

    @Override
    public void readSpawnData(ByteBuf data) {
        if (data.readableBytes() < 16) return;
        visualPlaneId = data.readInt();
        float x = data.readFloat();
        float y = data.readFloat();
        float z = data.readFloat();
        if (Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)) {
            visualOrigin = Vec3.createVectorHelper(x, y, z);
        }
    }

    public MCH_EntityBullet(World par1World) {
        super(par1World);
    }

    public MCH_EntityBullet(World par1World, double pX, double pY, double pZ, double targetX, double targetY, double targetZ, float yaw, float pitch, double acceleration) {
        super(par1World, pX, pY, pZ, targetX, targetY, targetZ, yaw, pitch, acceleration);
    }

    public void onUpdate() {
        if (this.getCountOnUpdate() == 0 && this.getInfo() == null) this.setInfoByName(this.getName());
        int rounds = this.getInfo() == null ? 1 : this.getInfo().roundsPerShot;
        if (this.getCountOnUpdate() != 0 || rounds <= 1) {
            super.onUpdate();
            return;
        }
        // Both sides know the entity ID and definition. Phase the first collision-checked
        // movement within this tick, rather than teleporting rounds ahead through cover.
        double factor = this.accelerationFactor;
        this.accelerationFactor *= (Math.floorMod(this.getEntityId(), rounds) + 1) / (double) rounds;
        try { super.onUpdate(); }
        finally { this.accelerationFactor = factor; }
    }

    @Override
    protected void onUpdateCollided() {
        double mx = super.motionX * this.accelerationFactor;
        double my = super.motionY * this.accelerationFactor;
        double mz = super.motionZ * this.accelerationFactor;
        float damageFactor = 1.0F;
        MovingObjectPosition m = null;

        Vec3 src;
        Vec3 dir;
        for (int entity = 0; entity < 5; ++entity) {
            src = W_WorldFunc.getWorldVec3(super.worldObj, super.posX, super.posY, super.posZ);
            dir = W_WorldFunc.getWorldVec3(super.worldObj, super.posX + mx, super.posY + my, super.posZ + mz);
            m = W_WorldFunc.clip(super.worldObj, src, dir);
            boolean list = false;
            if (super.shootingEntity != null && W_MovingObjectPosition.isHitTypeTile(m)) {
                Block d0 = W_WorldFunc.getBlock(super.worldObj, m.blockX, m.blockY, m.blockZ);
                if (MCH_Config.bulletBreakableBlocks.contains(d0)) {
                    W_WorldFunc.destroyBlock(super.worldObj, m.blockX, m.blockY, m.blockZ, true);
                    list = true;
                }
            }

            if (!list) {
                break;
            }
        }

        src = W_WorldFunc.getWorldVec3(super.worldObj, super.posX, super.posY, super.posZ);
        dir = W_WorldFunc.getWorldVec3(super.worldObj, super.posX + mx, super.posY + my, super.posZ + mz);
        if (this.getInfo().delayFuse > 0) {
            if (m != null) {
                this.boundBullet(m.sideHit);
                if (super.delayFuse == 0) {
                    super.delayFuse = this.getInfo().delayFuse;
                }
            }

        } else {
            if (m != null) {
                dir = W_WorldFunc.getWorldVec3(super.worldObj, m.hitVec.xCoord, m.hitVec.yCoord, m.hitVec.zCoord);
            }

            Entity hitEntity = null;
            List entities = super.worldObj.getEntitiesWithinAABBExcludingEntity(this, super.boundingBox.addCoord(mx, my, mz).expand(21.0D, 21.0D, 21.0D));
            double d2 = 0.0D;
            MovingObjectPosition result = m;
            for (Object o : entities) {
                Entity entity = (Entity) o;
                if (this.canBeCollidedEntity(entity) && shootingAircraft != o) {
                    MovingObjectPosition movingObjectPosition = this.getProjectileCollision(entity, src, dir);
                    if (movingObjectPosition != null) {
                        double d1 = src.distanceTo(movingObjectPosition.hitVec);
                        if (d1 < d2 || d2 == 0.0D) {
                            hitEntity = entity;
                            d2 = d1;
                            result = movingObjectPosition;
                        }
                    }
                }
            }

            if (result != null) {
                dir = Vec3.createVectorHelper(result.hitVec.xCoord - this.posX, result.hitVec.yCoord - this.posY, result.hitVec.zCoord - this.posZ);
                double d = 1.0;
                if (mx != 0.0) {
                    d = dir.xCoord / mx;
                } else if (my != 0.0) {
                    d = dir.yCoord / my;
                } else if (mz != 0.0) {
                    d = dir.zCoord / mz;
                }
                if (d < 0.0) {
                    d = -d;
                }

                Vec3 newHitVec = Vec3.createVectorHelper(posX + mx * d, posY + my * d, posZ + mz * d);
                if (hitEntity != null) {
                    this.onImpact(new MovingObjectPosition(hitEntity, newHitVec), damageFactor);
                } else {
                    this.onImpact(result, damageFactor);
                }
            }
        }
    }


    public MCH_BulletModel getDefaultBulletModel() {
        return MCH_DefaultBulletModels.Bullet;
    }
}
