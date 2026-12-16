package mcheli.particles;

import mcheli.MCH_Explosion;
import mcheli.MCH_PacketEffectExplosion;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.Entity;
import net.minecraft.profiler.Profiler;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MCH_SmokeBatchTest {
    @Test public void farEffectsKeepAngularSizeUntilVehicleCutoff() {
        double limit = mcheli.MCH_Config.vehicleRenderDistance();
        assertEquals(1, MCH_ParticlesUtil.projectionScale(1, 8), 0);
        assertEquals(1F, MCH_ParticlesUtil.projectionScale(96 * 96, 8), 0);
        assertEquals(0.5F, MCH_ParticlesUtil.projectionScale(192 * 192, 8), 0);
        assertEquals(0.25F, MCH_ParticlesUtil.projectionScale(384 * 384, 8), 0);
        assertTrue(MCH_ParticlesUtil.projectionScale(limit * limit, 8) > 0);
        assertEquals(0, MCH_ParticlesUtil.projectionScale(limit * limit + 1, 8), 0);
    }

    @Test public void distantExplosionMatchesLocalSmokeScaleAndLifetime() {
        CollisionWorld world = new CollisionWorld();
        world.rand.setSeed(42);
        MCH_PacketEffectExplosion.ExplosionParam effect = MCH_PacketEffectExplosion.create();
        effect.posX = 400;
        effect.isSmoking = true;
        for (float size : new float[]{1, 2, 3, 8, 20, 40}) {
            effect.size = size;
            MCH_ParticleParam puff = MCH_ParticlesUtil.distantPuff(world, effect);
            assertEquals("explode", puff.name);
            assertEquals(MCH_Explosion.getExplosionParticleSize(size), puff.size, 0);
            assertTrue(puff.diffusible);
            assertTrue(puff.age >= 5 * Math.max(6, size / 2));
            assertTrue(puff.age <= 14 * Math.max(6, size / 2));
            assertTrue(Math.abs(puff.posX - effect.posX) <= size / 1.5D);
            assertTrue(puff.a >= 0.4F && puff.a <= 0.8F);
        }
        assertEquals(12F, MCH_ParticlesUtil.distantPuff(world, effect).size, 0);
        assertFalse(MCH_Explosion.shouldUseHugeExplosionParticle(2));
        assertTrue(MCH_Explosion.shouldUseHugeExplosionParticle(3));
        effect.inWater = true;
        MCH_ParticleParam splash = MCH_ParticlesUtil.distantPuff(world, effect);
        assertEquals("splash", splash.name);
        MCH_EntityParticleSplash particle = new MCH_EntityParticleSplash(world, splash.posX, splash.posY,
            splash.posZ, splash.motionX, splash.motionY, splash.motionZ);
        particle.noClip = true;
        particle.onUpdate();
        assertEquals(0, world.queries);
    }

    @Test
    public void preservesInitialVelocityAndQueriesFreshCollisionGeometryEachMove() {
        CollisionWorld world = new CollisionWorld();
        MCH_EntityParticleBase particle = new MCH_EntityParticleBase(world, 2.0, 2.0, 2.0, 0.5, -0.5, 0.25) {
            @Override protected void doBlockCollisions() { world.blockCallbacks++; }
        };
        assertEquals(0.5, particle.motionX, 0);
        assertEquals(-0.5, particle.motionY, 0);
        assertEquals(0.25, particle.motionZ, 0);
        double startY = particle.posY;
        world.boxes = Collections.singletonList(AxisAlignedBB.getBoundingBox(0, 0, 0, 8,
            particle.boundingBox.minY - 0.25, 8));
        particle.moveEntity(0.5, -0.5, 0.25);
        assertTrue(particle.onGround);
        assertEquals(startY - 0.25, particle.posY, 0.00001);
        assertEquals(0, particle.motionY, 0);
        world.boxes = Collections.emptyList();
        particle.moveEntity(0.5, -0.5, 0.25);
        assertFalse(particle.isCollided);
        assertEquals(startY - 0.75, particle.posY, 0.00001);
        assertEquals(3.0, particle.posX, 0.00001);
        assertEquals(2.5, particle.posZ, 0.00001);
        assertEquals(2, world.queries);
        assertEquals(2, world.blockCallbacks);
    }

    private static final class CollisionWorld extends World {
        List<AxisAlignedBB> boxes = Collections.emptyList();
        int queries, blockCallbacks;

        CollisionWorld() {
            super(null, "particle_test", new WorldProviderSurface() {
                @Override protected void registerWorldChunkManager() { }
                @Override public void calculateInitialWeather() { }
            }, new WorldSettings(0, WorldSettings.GameType.SURVIVAL, false, false, WorldType.DEFAULT), new Profiler());
        }

        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected int func_152379_p() { return 0; }
        @Override public Entity getEntityByID(int id) { return null; }
        @Override public void calculateInitialSkylight() { }
        @Override public List<AxisAlignedBB> getCollidingBoundingBoxes(Entity entity, AxisAlignedBB bounds) {
            queries++;
            return boxes;
        }
    }

    @Test
    public void batchesTheProfiledSmokeLoadInOrderWithPerParticleAttributes() {
        int smokeCount = 3155;
        List<MCH_EntityParticleSmoke> smoke = new ArrayList<MCH_EntityParticleSmoke>(smokeCount + 1);
        for (int i = 0; i < smokeCount; i++) {
            smoke.add(new TestSmoke(i));
        }
        TestSmoke expired = new TestSmoke(-1);
        expired.setDead();
        smoke.add(smokeCount / 2, expired);

        RecordingTessellator tessellator = new RecordingTessellator();
        MCH_EntityParticleSmoke.drawSmokeBatch(tessellator, smoke, null, 0.5F, false);

        assertEquals(1, tessellator.starts);
        assertEquals(1, tessellator.draws);
        assertEquals(smokeCount * 4, tessellator.vertices);
        assertEquals(smokeCount, tessellator.firstVertices.size());
        for (int i = 0; i < smokeCount; i++) {
            Quad quad = tessellator.firstVertices.get(i);
            assertEquals(i, quad.x - tessellator.firstVertices.get(0).x, 0.0D);
            assertEquals((i % 8 + 1) / 8.0D, quad.u, 0.0D);
            assertEquals((i % 16) / 16.0F, quad.red, 0.0F);
            assertEquals(0.4F, quad.alpha, 0.0F);
            assertEquals(0xA00000 | ((i % 16) << 4), quad.brightness);
        }
    }

    @Test
    public void preservesLegacyThermalTintAndSkipsEmptyBatches() {
        TestSmoke smoke = new TestSmoke(0);
        RecordingTessellator tessellator = new RecordingTessellator();
        MCH_EntityParticleSmoke.drawSmokeBatch(tessellator, Collections.<MCH_EntityParticleSmoke>singletonList(smoke),
            null, 0.5F, true);
        Quad quad = tessellator.firstVertices.get(0);
        assertEquals(1, tessellator.draws);
        assertEquals(4, tessellator.vertices);
        assertEquals(1.0F, quad.red, 0.0F);
        assertEquals(0.0F, quad.green, 0.0F);
        assertEquals(1.0F, quad.blue, 0.0F);
        assertEquals(1.0F, quad.alpha, 0.0F);
        assertEquals(0xF000F0, quad.brightness);

        smoke.setDead();
        MCH_EntityParticleSmoke.drawSmokeBatch(tessellator, Collections.<MCH_EntityParticleSmoke>singletonList(smoke),
            null, 0.5F, false);
        assertEquals(1, tessellator.starts);
        assertEquals(1, tessellator.draws);
    }

    private static class TestSmoke extends MCH_EntityParticleSmoke {
        private final int brightness;

        TestSmoke(int index) {
            super(null, index, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D);
            prevPosX = posX;
            setParticleScale(5.0F);
            setParticleTextureIndex(index % 8);
            setRBGColorF((index % 16) / 16.0F, 0.5F, 0.7F);
            setAlphaF(0.4F);
            brightness = 0xA00000 | ((index % 16) << 4);
            thermalHot = true;
        }

        @Override
        public int getBrightnessForRender(float partialTicks) {
            return brightness;
        }
    }

    private static class RecordingTessellator extends Tessellator {
        final List<Quad> firstVertices = new ArrayList<Quad>();
        int starts, draws, vertices, brightness;
        float red, green, blue, alpha;

        @Override public void startDrawingQuads() { starts++; }
        @Override public int draw() { return ++draws; }
        @Override public void setBrightness(int brightness) { this.brightness = brightness; }

        @Override
        public void setColorRGBA_F(float red, float green, float blue, float alpha) {
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
        }

        @Override
        public void addVertexWithUV(double x, double y, double z, double u, double v) {
            if (vertices++ % 4 == 0) firstVertices.add(new Quad(x, u, red, green, blue, alpha, brightness));
        }
    }

    private static class Quad {
        final double x, u;
        final float red, green, blue, alpha;
        final int brightness;

        Quad(double x, double u, float red, float green, float blue, float alpha, int brightness) {
            this.x = x;
            this.u = u;
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.brightness = brightness;
        }
    }
}
