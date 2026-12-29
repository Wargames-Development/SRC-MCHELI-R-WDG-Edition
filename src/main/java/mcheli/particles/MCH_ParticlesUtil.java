package mcheli.particles;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.client.FMLClientHandler;
import mcheli.MCH_Config;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.MCH_EntityInfoManager;
import mcheli.MCH_Explosion;
import mcheli.MCH_PacketEffectExplosion;
import mcheli.weapon.MCH_WeaponInfo;
import mcheli.weapon.MCH_WeaponInfoManager;
import mcheli.wrapper.W_Particle;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.client.particle.*;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import java.util.Random;

public class MCH_ParticlesUtil {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        MCH_EntityParticleSmoke.renderQueued(event.partialTicks);
    }

    static float projectionScale(double distanceSq, int chunks, boolean explosion) {
        double limit = explosion ? MCH_EntityInfoManager.ENTITY_INFO_SYNC_RANGE : MCH_Config.vehicleRenderDistance();
        if (!(distanceSq >= 0 && distanceSq <= limit * limit)) return 0;
        // Keep distant billboards inside terrain fog and the far plane without changing angular size.
        double safe = Math.max(2, chunks) * 12.0D;
        return distanceSq <= safe * safe ? 1 : (float)(safe / Math.sqrt(distanceSq));
    }

    public static boolean useLocalExplosionEffects(EntityPlayer player, MCH_PacketEffectExplosion.ExplosionParam effect) {
        Minecraft mc = Minecraft.getMinecraft();
        net.minecraft.entity.Entity eye = mc.renderViewEntity != null ? mc.renderViewEntity : player;
        double distanceSq = eye.getDistanceSq(effect.posX, effect.posY, effect.posZ);
        float scale = projectionScale(distanceSq, mc.gameSettings.renderDistanceChunks, true);
        if (scale == 0) return false;
        // Client chunkExists always returns true in 1.7.10, even outside server view distance.
        if (scale == 1 && distanceSq <= 40000.0D
                && player.worldObj.getChunkProvider() instanceof ChunkProviderClient
                && !(player.worldObj.getChunkProvider().provideChunk(MathHelper.floor_double(effect.posX) >> 4,
                    MathHelper.floor_double(effect.posZ) >> 4) instanceof EmptyChunk)) return true;
        distantExplosion(player.worldObj, effect);
        return false;
    }

    private static void distantExplosion(World world, MCH_PacketEffectExplosion.ExplosionParam effect) {
        float size = effect.size;
        if (!Float.isFinite(size) || size <= 0) return;
        double x = effect.posX, y = effect.posY, z = effect.posZ;
        if (!effect.inWater) {
            if (effect.isSmoking && MCH_Explosion.shouldUseHugeExplosionParticle(size)) {
                // Mirror 1.7.10's huge explosion, but emit flashes that survive the far plane.
                Minecraft.getMinecraft().effectRenderer.addEffect(new EntityHugeExplodeFX(world, x, y, z, 0, 0, 0) {
                    @Override public void onUpdate() {
                        for (int i = 0; i < 6; i++) {
                            explosionFlash(worldObj, posX + (rand.nextDouble() - rand.nextDouble()) * 4,
                                posY + (rand.nextDouble() - rand.nextDouble()) * 4,
                                posZ + (rand.nextDouble() - rand.nextDouble()) * 4, 1F - particleAge / 16F);
                        }
                        if (++particleAge == 8) setDead();
                    }
                });
            } else {
                explosionFlash(world, x, y, z, 0.5F);
            }
            if (!effect.isSmoking) return;
        }

        // Sample the local effect's volume without ray marching or querying unloaded terrain.
        int count = Math.min(96, Math.max(4, (int) (size * size * 8)));
        for (int i = 0; i < count; i++) {
            spawnParticle(distantPuff(world, effect), true);
        }
    }

    private static void explosionFlash(World world, double x, double y, double z, float scale) {
        float gray = 0.4F + world.rand.nextFloat() * 0.6F;
        MCH_EntityParticleExplode flash = new MCH_EntityParticleExplode(world, x, y, z, scale, 5 + world.rand.nextInt(4), 0);
        flash.setRBGColorF(gray, gray, gray);
        flash.setDistantExplosion();
        Minecraft.getMinecraft().effectRenderer.addEffect(flash);
    }

    static MCH_ParticleParam distantPuff(World world, MCH_PacketEffectExplosion.ExplosionParam effect) {
        Random random = world.rand;
        double vertical = random.nextDouble() * 2 - 1;
        double horizontal = Math.sqrt(1 - vertical * vertical);
        double angle = random.nextDouble() * Math.PI * 2;
        double dx = horizontal * Math.cos(angle), dz = horizontal * Math.sin(angle);
        double radius = Math.cbrt(random.nextDouble());
        if (effect.inWater) {
            int range = Math.max(1, Math.round(effect.size));
            double distance = radius * range;
            return new MCH_ParticleParam(world, "splash", effect.posX + dx * distance,
                effect.posY + vertical * distance, effect.posZ + dz * distance,
                dx * radius * (random.nextFloat() - 0.2D),
                1 - horizontal * radius + random.nextFloat() * 0.16D * range,
                dz * radius * (random.nextFloat() - 0.2D), random.nextInt(range) * 3F + range);
        }
        // Local rays lose 0.75 units per block in air and emit smoke at the midpoint.
        double distance = radius * effect.size / 0.75D;
        double speed = explosionVelocity(random, distance, effect.size) * 0.5D;
        return explosionSmoke(world, effect.size, effect.posX + dx * distance * 0.5D,
            effect.posY + vertical * distance * 0.5D, effect.posZ + dz * distance * 0.5D,
            dx * speed, vertical * speed, dz * speed);
    }

    public static double explosionVelocity(Random random, double distance, float size) {
        return 0.5D / (distance / size + 0.1D) * (random.nextFloat() * random.nextFloat() + 0.3F);
    }

    public static MCH_ParticleParam explosionSmoke(World world, float size, double x, double y, double z,
                                                   double vx, double vy, double vz) {
        boolean rising = world.rand.nextBoolean();
        double lateral = rising ? 0.1D : 2.0D;
        MCH_ParticleParam particle = new MCH_ParticleParam(world, "explode", x, y, z,
            vx * lateral, vy * (rising ? 4.0D : 0.2D), vz * lateral, MCH_Explosion.getExplosionParticleSize(size));
        particle.r = particle.g = particle.b = 0.3F + world.rand.nextFloat() * 0.4F;
        particle.r += 0.1F;
        particle.g += 0.05F;
        particle.a = 0.4F + world.rand.nextFloat() * 0.4F;
        particle.age = (int) ((5 + world.rand.nextInt(10)) * Math.max(size / 2, 6.0F));
        particle.gravity = 0.001F;
        particle.diffusible = true;
        return particle;
    }

    public static void distantTrails(Minecraft mc) {
        if (mc.renderViewEntity == null || mc.theWorld == null || mc.isGamePaused()) return;
        double limit = MCH_Config.vehicleRenderDistance();
        long now = System.currentTimeMillis();
        for (MCH_EntityInfo info : MCH_EntityInfoClientTracker.getAllTrackedEntities()) {
            if (info.entityClassName == null || !info.entityClassName.endsWith("Missile")
                    || now - info.lastUpdateTime > 500L
                    || !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(info.entityId)
                    || mc.theWorld.getEntityByID(info.entityId) != null
                    || mc.renderViewEntity.getDistanceSq(info.posX, info.posY, info.posZ) > limit * limit) continue;
            MCH_WeaponInfo weapon = MCH_WeaponInfoManager.get(info.entityName);
            if (weapon == null || weapon.disableSmoke || weapon.trajectoryParticleName.isEmpty()) continue;
            // Snapshots carry the definition and position, but no launch tick.
            long age = MCH_EntityInfoClientTracker.observedAgeTicks(info.entityId);
            if (age < weapon.trajectoryParticleStartTick
                    || (weapon.trajectoryParticleEndTick >= 0 && age > weapon.trajectoryParticleEndTick)) continue;
            float plume = weapon.getExhaustScale(age, info.posX - info.lastTickPosX,
                info.posY - info.lastTickPosY, info.posZ - info.lastTickPosZ);
            if (plume <= 0.0F) continue;
            MCH_ParticleParam smoke = new MCH_ParticleParam(mc.theWorld, "smoke", info.posX, info.posY, info.posZ);
            smoke.size = 5 * weapon.smokeSize * plume;
            spawnParticle(smoke);
        }
    }

    public static MCH_EntityParticleMarkPoint markPoint = null;


    public static void spawnParticleExplode(World w, double x, double y, double z, float size, float r, float g, float b, float a, int age) {
        MCH_EntityParticleExplode epe = new MCH_EntityParticleExplode(w, x, y, z, size, age, 0.0D);
        epe.setParticleMaxAge(age);
        epe.setRBGColorF(r, g, b);
        epe.setAlphaF(a);
        FMLClientHandler.instance().getClient().effectRenderer.addEffect(epe);
    }

    public static void spawnParticleTileCrack(World w, int blockX, int blockY, int blockZ, double x, double y, double z, double mx, double my, double mz) {
        String name = W_Particle.getParticleTileCrackName(w, blockX, blockY, blockZ);
        if (!name.isEmpty()) {
            DEF_spawnParticle(name, x, y, z, mx, my, mz, 20.0F);
        }

    }

    public static boolean spawnParticleTileDust(World w, int blockX, int blockY, int blockZ, double x, double y, double z, double mx, double my, double mz, float scale) {
        boolean ret = false;
        int[][] offset = new int[][]{{0, 0, 0}, {0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {-1, 0, 0}};
        int len = offset.length;

        for (int[] ints : offset) {
            String name = W_Particle.getParticleTileDustName(w, blockX + ints[0], blockY + ints[1], blockZ + ints[2]);
            if (!name.isEmpty()) {
                EntityFX e = DEF_spawnParticle(name, x, y, z, mx, my, mz, 20.0F);
                if (e instanceof MCH_EntityBlockDustFX) {
                    ((MCH_EntityBlockDustFX) e).setScale(scale * 2.0F);
                    ret = true;
                    break;
                }
            }
        }

        return ret;
    }

    public static EntityFX DEF_spawnParticle(String s, double x, double y, double z, double mx, double my, double mz, float dist) {
        EntityFX e = doSpawnParticle(s, x, y, z, mx, my, mz);
        if (e != null) {
            e.renderDistanceWeight *= dist;
        }

        return e;
    }

    public static EntityFX doSpawnParticle(String p_72726_1_, double p_72726_2_, double p_72726_4_, double p_72726_6_, double p_72726_8_, double p_72726_10_, double p_72726_12_) {
        Minecraft mc = Minecraft.getMinecraft();
        RenderGlobal renderGlobal = mc.renderGlobal;
        if (mc.renderViewEntity != null && mc.effectRenderer != null) {
            int i = mc.gameSettings.particleSetting;
            if (i == 1 && mc.theWorld.rand.nextInt(3) == 0) {
                i = 2;
            }

            double d6 = mc.renderViewEntity.posX - p_72726_2_;
            double d7 = mc.renderViewEntity.posY - p_72726_4_;
            double d8 = mc.renderViewEntity.posZ - p_72726_6_;
            EntityFX entityfx = null;
            if (p_72726_1_.equalsIgnoreCase("hugeexplosion")) {
                mc.effectRenderer.addEffect(entityfx = new EntityHugeExplodeFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_));
            } else if (p_72726_1_.equalsIgnoreCase("largeexplode")) {
                mc.effectRenderer.addEffect(entityfx = new EntityLargeExplodeFX(mc.renderEngine, mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_));
            } else if (p_72726_1_.equalsIgnoreCase("fireworksSpark")) {
                mc.effectRenderer.addEffect(entityfx = new EntityFireworkSparkFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, mc.effectRenderer));
            }

            if (entityfx != null) {
                return entityfx;
            } else {
                double d9 = MCH_Config.vehicleRenderDistance();
                if (d6 * d6 + d7 * d7 + d8 * d8 > d9 * d9) {
                    return null;
                } else if (i > 1) {
                    return null;
                } else {
                    if (p_72726_1_.equalsIgnoreCase("bubble")) {
                        entityfx = new EntityBubbleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("suspended")) {
                        entityfx = new EntitySuspendFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("depthsuspend")) {
                        entityfx = new EntityAuraFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("townaura")) {
                        entityfx = new EntityAuraFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("crit")) {
                        entityfx = new EntityCritFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("magicCrit")) {
                        entityfx = new EntityCritFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                        entityfx.setRBGColorF(entityfx.getRedColorF() * 0.3F, entityfx.getGreenColorF() * 0.8F, entityfx.getBlueColorF());
                        entityfx.nextTextureIndexX();
                    } else if (p_72726_1_.equalsIgnoreCase("smoke")) {
                        entityfx = new EntitySmokeFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("mobSpell")) {
                        entityfx = new EntitySpellParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, 0.0D, 0.0D, 0.0D);
                        entityfx.setRBGColorF((float) p_72726_8_, (float) p_72726_10_, (float) p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("mobSpellAmbient")) {
                        entityfx = new EntitySpellParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, 0.0D, 0.0D, 0.0D);
                        entityfx.setAlphaF(0.15F);
                        entityfx.setRBGColorF((float) p_72726_8_, (float) p_72726_10_, (float) p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("spell")) {
                        entityfx = new EntitySpellParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("instantSpell")) {
                        entityfx = new EntitySpellParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                        ((EntitySpellParticleFX) entityfx).setBaseSpellTextureIndex(144);
                    } else if (p_72726_1_.equalsIgnoreCase("witchMagic")) {
                        entityfx = new EntitySpellParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                        ((EntitySpellParticleFX) entityfx).setBaseSpellTextureIndex(144);
                        float k = mc.theWorld.rand.nextFloat() * 0.5F + 0.35F;
                        entityfx.setRBGColorF(1.0F * k, 0.0F * k, 1.0F * k);
                    } else if (p_72726_1_.equalsIgnoreCase("note")) {
                        entityfx = new EntityNoteFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("portal")) {
                        entityfx = new EntityPortalFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("enchantmenttable")) {
                        entityfx = new EntityEnchantmentTableParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("explode")) {
                        entityfx = new EntityExplodeFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("flame")) {
                        entityfx = new EntityFlameFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("lava")) {
                        entityfx = new EntityLavaFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_);
                    } else if (p_72726_1_.equalsIgnoreCase("footstep")) {
                        entityfx = new EntityFootStepFX(mc.renderEngine, mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_);
                    } else if (p_72726_1_.equalsIgnoreCase("splash")) {
                        entityfx = new EntitySplashFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("wake")) {
                        entityfx = new EntityFishWakeFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("largesmoke")) {
                        entityfx = new EntitySmokeFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, 2.5F);
                    } else if (p_72726_1_.equalsIgnoreCase("cloud")) {
                        entityfx = new EntityCloudFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("reddust")) {
                        entityfx = new EntityReddustFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, (float) p_72726_8_, (float) p_72726_10_, (float) p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("snowballpoof")) {
                        entityfx = new EntityBreakingFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, Items.snowball);
                    } else if (p_72726_1_.equalsIgnoreCase("dripWater")) {
                        entityfx = new EntityDropParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, Material.water);
                    } else if (p_72726_1_.equalsIgnoreCase("dripLava")) {
                        entityfx = new EntityDropParticleFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, Material.lava);
                    } else if (p_72726_1_.equalsIgnoreCase("snowshovel")) {
                        entityfx = new EntitySnowShovelFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("slime")) {
                        entityfx = new EntityBreakingFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, Items.slime_ball);
                    } else if (p_72726_1_.equalsIgnoreCase("heart")) {
                        entityfx = new EntityHeartFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                    } else if (p_72726_1_.equalsIgnoreCase("angryVillager")) {
                        entityfx = new EntityHeartFX(mc.theWorld, p_72726_2_, p_72726_4_ + 0.5D, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                        entityfx.setParticleTextureIndex(81);
                        entityfx.setRBGColorF(1.0F, 1.0F, 1.0F);
                    } else if (p_72726_1_.equalsIgnoreCase("happyVillager")) {
                        entityfx = new EntityAuraFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_);
                        entityfx.setParticleTextureIndex(82);
                        entityfx.setRBGColorF(1.0F, 1.0F, 1.0F);
                    } else {
                        String[] astring;
                        int k1;
                        if (p_72726_1_.startsWith("iconcrack_")) {
                            astring = p_72726_1_.split("_", 3);
                            int block = Integer.parseInt(astring[1]);
                            if (astring.length > 2) {
                                k1 = Integer.parseInt(astring[2]);
                                entityfx = new EntityBreakingFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, Item.getItemById(block), k1);
                            } else {
                                entityfx = new EntityBreakingFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, Item.getItemById(block), 0);
                            }
                        } else {
                            Block block1;
                            if (p_72726_1_.startsWith("blockcrack_")) {
                                astring = p_72726_1_.split("_", 3);
                                block1 = Block.getBlockById(Integer.parseInt(astring[1]));
                                k1 = Integer.parseInt(astring[2]);
                                entityfx = (new EntityDiggingFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, block1, k1)).applyRenderColor(k1);
                            } else if (p_72726_1_.startsWith("blockdust_")) {
                                astring = p_72726_1_.split("_", 3);
                                block1 = Block.getBlockById(Integer.parseInt(astring[1]));
                                k1 = Integer.parseInt(astring[2]);
                                entityfx = (new MCH_EntityBlockDustFX(mc.theWorld, p_72726_2_, p_72726_4_, p_72726_6_, p_72726_8_, p_72726_10_, p_72726_12_, block1, k1)).applyRenderColor(k1);
                            }
                        }
                    }

                    if (entityfx != null) {
                        entityfx.renderDistanceWeight = 600;
                        mc.effectRenderer.addEffect(entityfx);
                    }

                    return entityfx;
                }
            }
        } else {
            return null;
        }
    }

    public static void spawnParticle(MCH_ParticleParam p) {
        spawnParticle(p, false);
    }

    private static void spawnParticle(MCH_ParticleParam p, boolean distant) {
        if (p.world.isRemote) {
            MCH_EntityParticleBase entityFX;
            if (p.name.equalsIgnoreCase("Splash")) {
                entityFX = new MCH_EntityParticleSplash(p.world, p.posX, p.posY, p.posZ, p.motionX, p.motionY, p.motionZ);
            } else {
                entityFX = new MCH_EntityParticleSmoke(p.world, p.posX, p.posY, p.posZ, p.motionX, p.motionY, p.motionZ);
                ((MCH_EntityParticleSmoke)entityFX).thermalHot = p.name.equalsIgnoreCase("explode");
            }

            if (distant) entityFX.setDistantExplosion();
            entityFX.setRBGColorF(p.r, p.g, p.b);
            entityFX.setAlphaF(p.a);
            if (p.age > 0) {
                entityFX.setParticleMaxAge(p.age);
            }

            entityFX.moutionYUpAge = p.motionYUpAge;
            entityFX.gravity = p.gravity;
            entityFX.isEffectedWind = p.isEffectWind;
            entityFX.diffusible = p.diffusible;
            entityFX.toWhite = p.toWhite;
            entityFX.renderDistanceWeight = 600;

            if (p.diffusible) {
                entityFX.setParticleScale(p.size * 0.2F);
                entityFX.particleMaxScale = p.size * 2.0F;
            } else {
                entityFX.setParticleScale(p.size);
            }

            Minecraft.getMinecraft().effectRenderer.addEffect(entityFX);
        }

    }

    public static void spawnMarkPoint(EntityPlayer player, double x, double y, double z) {
        clearMarkPoint();
        markPoint = new MCH_EntityParticleMarkPoint(player.worldObj, x, y, z, player.getTeam());
        FMLClientHandler.instance().getClient().effectRenderer.addEffect(markPoint);
    }

    public static void clearMarkPoint() {
        if (markPoint != null) {
            markPoint.setDead();
            markPoint = null;
        }

    }

}
