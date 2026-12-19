package mcheli.particles;

import mcheli.wrapper.W_EntityFX;
import mcheli.wrapper.W_WorldFunc;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.crash.CrashReport;
import net.minecraft.crash.CrashReportCategory;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ReportedException;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

public abstract class MCH_EntityParticleBase extends W_EntityFX {

    public boolean isEffectedWind;
    public boolean diffusible;
    public boolean toWhite;
    public float particleMaxScale;
    public float gravity;
    public float moutionYUpAge;
    boolean distantExplosion;


    public MCH_EntityParticleBase(World par1World, double x, double y, double z, double mx, double my, double mz) {
        // EntityFX's velocity constructor consumes shared random numbers for motion
        // that these particles immediately replace. The position constructor keeps the same particle defaults.
        super(par1World, x, y, z);
        super.motionX = mx;
        super.motionY = my;
        super.motionZ = mz;
        this.isEffectedWind = false;
        this.particleMaxScale = super.particleScale;
    }

    public MCH_EntityParticleBase setParticleScale(float scale) {
        super.particleScale = scale;
        return this;
    }

    public void setParticleMaxAge(int age) {
        super.particleMaxAge = age;
    }

    public void setParticleTextureIndex(int par1) {
        super.particleTextureIndexX = par1 % 8;
        super.particleTextureIndexY = par1 / 8;
    }

    public int getFXLayer() {
        return 2;
    }

    void setDistantExplosion() {
        distantExplosion = true;
        noClip = true;
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        updateExplosionBounds();
    }

    void updateExplosionBounds() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.renderViewEntity != null) {
            updateExplosionBounds(mc.renderViewEntity, mc.gameSettings.renderDistanceChunks);
        }
    }

    // Angelica tests the box before renderParticle can project the billboard inside the far plane.
    // Only collision-free impact particles can use a render box independent of their world position.
    void updateExplosionBounds(Entity eye, int chunks) {
        double dx = posX - eye.posX, dy = posY - eye.posY, dz = posZ - eye.posZ;
        float scale = MCH_ParticlesUtil.projectionScale(dx * dx + dy * dy + dz * dz, chunks, true);
        if (scale == 0) scale = 1;
        double x = eye.posX + dx * scale, y = eye.posY + dy * scale, z = eye.posZ + dz * scale;
        // Cover camera movement between ticks and the width of the flash/smoke quad.
        double rx = 4 + Math.abs(eye.posX - eye.lastTickPosX);
        double ry = 4 + Math.abs(eye.posY - eye.lastTickPosY);
        double rz = 4 + Math.abs(eye.posZ - eye.lastTickPosZ);
        boundingBox.setBounds(x - rx, y - ry, z - rz, x + rx, y + ry, z + rz);
    }

    public void moveEntity(double par1, double par3, double par5) {
        if (distantExplosion) {
            posX += par1;
            posY += par3;
            posZ += par5;
            updateExplosionBounds();
        } else if (super.noClip) {
            super.boundingBox.offset(par1, par3, par5);
            super.posX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
            super.posY = super.boundingBox.minY + (double) super.yOffset - (double) super.ySize;
            super.posZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;
        } else {
            super.worldObj.theProfiler.startSection("move");
            super.ySize *= 0.4F;
            double d6 = par1;
            double d7 = par3;
            double d8 = par5;
            List<AxisAlignedBB> collisions = super.worldObj.getCollidingBoundingBoxes(
                this, super.boundingBox.addCoord(par1, par3, par5));
            int collisionCount = collisions.size();

            if (collisionCount == 0 && (super.field_70135_K
                    || !Double.isNaN(par1) && !Double.isNaN(par3) && !Double.isNaN(par5))) {
                super.boundingBox.offset(par1, par3, par5);
            } else {
                for (int i = 0; i < collisionCount; ++i) {
                    par3 = collisions.get(i).calculateYOffset(super.boundingBox, par3);
                }

                super.boundingBox.offset(0.0D, par3, 0.0D);
                if (!super.field_70135_K && d7 != par3) {
                    par5 = 0.0D;
                    par3 = 0.0D;
                    par1 = 0.0D;
                }

                for (int i = 0; i < collisionCount; ++i) {
                    par1 = collisions.get(i).calculateXOffset(super.boundingBox, par1);
                }

                super.boundingBox.offset(par1, 0.0D, 0.0D);
                if (!super.field_70135_K && d6 != par1) {
                    par5 = 0.0D;
                    par3 = 0.0D;
                    par1 = 0.0D;
                }

                for (int i = 0; i < collisionCount; ++i) {
                    par5 = collisions.get(i).calculateZOffset(super.boundingBox, par5);
                }

                super.boundingBox.offset(0.0D, 0.0D, par5);
                if (!super.field_70135_K && d8 != par5) {
                    par5 = 0.0D;
                    par3 = 0.0D;
                    par1 = 0.0D;
                }
            }

            super.worldObj.theProfiler.endSection();
            super.worldObj.theProfiler.startSection("rest");
            super.posX = (super.boundingBox.minX + super.boundingBox.maxX) / 2.0D;
            super.posY = super.boundingBox.minY + (double) super.yOffset - (double) super.ySize;
            super.posZ = (super.boundingBox.minZ + super.boundingBox.maxZ) / 2.0D;
            super.isCollidedHorizontally = d6 != par1 || d8 != par5;
            super.isCollidedVertically = d7 != par3;
            super.onGround = d7 != par3 && d7 < 0.0D;
            super.isCollided = super.isCollidedHorizontally || super.isCollidedVertically;
            this.updateFallState(par3, super.onGround);
            if (d6 != par1) {
                super.motionX = 0.0D;
            }

            if (d7 != par3) {
                super.motionY = 0.0D;
            }

            if (d8 != par5) {
                super.motionZ = 0.0D;
            }

            try {
                this.doBlockCollisions();
            } catch (Throwable var34) {
                CrashReport crashreport = CrashReport.makeCrashReport(var34, "Checking entity block collision");
                CrashReportCategory crashreportcategory = crashreport.makeCategory("Entity being checked for collision");
                this.addEntityCrashInfo(crashreportcategory);
                throw new ReportedException(crashreport);
            }

            super.worldObj.theProfiler.endSection();
        }

    }

    public List getCollidingBoundingBoxes(Entity par1Entity, AxisAlignedBB par2AxisAlignedBB) {
        ArrayList collidingBoundingBoxes = new ArrayList();
        int i = MathHelper.floor_double(par2AxisAlignedBB.minX);
        int j = MathHelper.floor_double(par2AxisAlignedBB.maxX + 1.0D);
        int k = MathHelper.floor_double(par2AxisAlignedBB.minY);
        int l = MathHelper.floor_double(par2AxisAlignedBB.maxY + 1.0D);
        int i1 = MathHelper.floor_double(par2AxisAlignedBB.minZ);
        int j1 = MathHelper.floor_double(par2AxisAlignedBB.maxZ + 1.0D);

        for (int k1 = i; k1 < j; ++k1) {
            for (int l1 = i1; l1 < j1; ++l1) {
                if (super.worldObj.blockExists(k1, 64, l1)) {
                    for (int i2 = k - 1; i2 < l; ++i2) {
                        Block block;
                        if (k1 >= -30000000 && k1 < 30000000 && l1 >= -30000000 && l1 < 30000000) {
                            block = W_WorldFunc.getBlock(super.worldObj, k1, i2, l1);
                        } else {
                            block = Blocks.stone;
                        }

                        block.addCollisionBoxesToList(super.worldObj, k1, i2, l1, par2AxisAlignedBB, collidingBoundingBoxes, par1Entity);
                    }
                }
            }
        }

        return collidingBoundingBoxes;
    }
}
