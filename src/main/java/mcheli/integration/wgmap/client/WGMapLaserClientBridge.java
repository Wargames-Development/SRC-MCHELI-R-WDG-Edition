package mcheli.integration.wgmap.client;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.integration.dh.DhLaserTerrainBridge;
import mcheli.render.MCH_WGMapOcclusion;
import mcheli.render.MCH_WGMapOcclusion.Result;
import mcheli.weapon.MCH_LaserTargeting;
import net.minecraft.client.multiplayer.ChunkProviderClient;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraft.world.chunk.IChunkProvider;

import java.util.function.BiFunction;

/** Client prediction only: cached terrain never replaces a live block or nearer entity hit. */
@SideOnly(Side.CLIENT)
public final class WGMapLaserClientBridge {
    private WGMapLaserClientBridge() { }

    public static MovingObjectPosition trace(World world, Vec3 start, Vec3 end, MovingObjectPosition liveHit) {
        return traceDetailed(world, start, end, liveHit).hit;
    }

    public static final class Trace {
        public final MovingObjectPosition hit;
        public final boolean known;
        public final boolean dhPending;

        Trace(MovingObjectPosition hit, boolean known, boolean dhPending) {
            this.hit = hit;
            this.known = known;
            this.dhPending = dhPending;
        }
    }

    public static Trace traceDetailed(World world, Vec3 start, Vec3 end, MovingObjectPosition liveHit) {
        return traceDetailed(world, start, end, liveHit, false);
    }

    public static Trace traceDetailed(World world, Vec3 start, Vec3 end, MovingObjectPosition liveHit, boolean stopOnLiquid) {
        if (world == null || !world.isRemote || world.provider == null) return new Trace(liveHit, false, false);
        // Vanilla's initial aim can hit a soft plant. Do not use it to truncate the laser ray.
        if (isIgnoredPlantHit(world, liveHit)) liveHit = null;
        Vec3 limit = liveHit != null && liveHit.hitVec != null ? liveHit.hitVec : end;
        double distance = start.distanceTo(limit);
        if (!Double.isFinite(distance) || distance <= 0 || distance > 1500.01D) return new Trace(liveHit, false, false);
        final boolean useDh = DhLaserTerrainBridge.isPresent();
        // Warm the bounded complete corridor once, so a chain of initially missing
        // chunks can arrive together. Its coarse result is never a hit position.
        if (!useDh) MCH_WGMapOcclusion.traceSegment(world.provider.dimensionId,
                start.xCoord, start.yCoord, start.zCoord,
                limit.xCoord, limit.yCoord, limit.zCoord);
        final double[] coordinates = new double[3];
        final BiFunction<Vec3, Vec3, String> dhQuery = useDh
                ? (from, to) -> DhLaserTerrainBridge.query(world, from, to, coordinates) : null;
        Vec3 hit = traceTerrain(new MCH_LaserTargeting.Terrain() {
            @Override public boolean loaded(int x, int z) {
                return nativeChunkPresent(world.getChunkProvider(), x >> 4, z >> 4);
            }
            @Override public Vec3 blockHit(int x, int y, int z, Vec3 from, Vec3 to) {
                return MCH_LaserTargeting.nativeBlockHit(world, x, y, z, from, to, stopOnLiquid);
            }
            @Override public Vec3 missingHit(Vec3 from, Vec3 to) {
                if (useDh) return traceDhGap(from, to, limit, coordinates, dhQuery);
                Result result = MCH_WGMapOcclusion.traceFirstHit(world.provider.dimensionId,
                        from.xCoord, from.yCoord, from.zCoord, to.xCoord, to.yCoord, to.zCoord, coordinates);
                if (result == Result.UNAVAILABLE) {
                    // Older WGMap keeps its conservative prefix-query fallback.
                    double fraction = firstHit(from.distanceTo(to), t -> MCH_WGMapOcclusion.traceSegment(
                            world.provider.dimensionId, from.xCoord, from.yCoord, from.zCoord,
                            from.xCoord + (to.xCoord - from.xCoord) * t,
                            from.yCoord + (to.yCoord - from.yCoord) * t,
                            from.zCoord + (to.zCoord - from.zCoord) * t));
                    return Double.isFinite(fraction) ? from.addVector((to.xCoord - from.xCoord) * fraction,
                            (to.yCoord - from.yCoord) * fraction, (to.zCoord - from.zCoord) * fraction) : null;
                }
                return cachedHit(result, coordinates, to);
            }
        }, start, limit);
        if (hit == null) return new Trace(liveHit, false, useDh);
        if (hit == limit) return new Trace(liveHit, true, false);
        int x = MathHelper.floor_double(hit.xCoord), y = MathHelper.floor_double(hit.yCoord);
        int z = MathHelper.floor_double(hit.zCoord);
        return new Trace(new MovingObjectPosition(x, y, z, -1, hit), true, false);
    }

    static Vec3 traceDhGap(Vec3 from, Vec3 to, Vec3 limit, double[] coordinates,
                          BiFunction<Vec3, Vec3, String> query) {
        String result = query.apply(from, to);
        if ("CLEAR".equals(result)) return to;
        if ("BLOCKED".equals(result)) return cachedHit(Result.BLOCKED, coordinates, to);
        if ("UNKNOWN".equals(result) && to.squareDistanceTo(limit) > 1.0D) {
            // DH warms the longer corridor within its read budget. Only the regular
            // traversal can confirm a new point, including any loaded chunks beyond this gap.
            query.apply(from, limit);
        }
        return null;
    }

    public static boolean nativeChunkPresent(IChunkProvider provider, int x, int z) {
        // In 1.7.10 chunkExists() always returns true on ChunkProviderClient.
        // Its provideChunk() is an in-memory map lookup returning EmptyChunk on
        // a miss; only this verified client provider is safe to call here.
        return provider instanceof ChunkProviderClient
                && !(provider.provideChunk(x, z) instanceof EmptyChunk);
    }

    public static boolean isIgnoredPlantHit(World world, MovingObjectPosition hit) {
        return world != null && hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK
                && nativeChunkPresent(world.getChunkProvider(), hit.blockX >> 4, hit.blockZ >> 4)
                && MCH_LaserTargeting.ignoresPlant(world.getBlock(hit.blockX, hit.blockY, hit.blockZ));
    }

    /** Shared bounded live/gap traversal; no cached data is required for loaded chunks. */
    static Vec3 traceTerrain(MCH_LaserTargeting.Terrain terrain, Vec3 start, Vec3 end) {
        return MCH_LaserTargeting.trace(terrain, start, end);
    }

    static Vec3 cachedHit(Result result, double[] hit, Vec3 end) {
        if (result == Result.CLEAR) return end;
        if (result != Result.BLOCKED || hit == null || hit.length < 3
                || !Double.isFinite(hit[0]) || !Double.isFinite(hit[1]) || !Double.isFinite(hit[2])) return null;
        return Vec3.createVectorHelper(hit[0], hit[1], hit[2]);
    }

    /** Prefix queries locate the first obstruction to within 5 cm without sampling over thin walls. */
    static double firstHit(double distance, java.util.function.DoubleFunction<Result> query) {
        if (!Double.isFinite(distance) || distance <= 0 || distance > 1500.01D) return Double.NaN;
        if (query.apply(1.0D) != Result.BLOCKED || query.apply(0.0D) != Result.CLEAR) return Double.NaN;
        double clear = 0.0D, blocked = 1.0D;
        for (int i = 0; i < 16 && (blocked - clear) * distance > 0.05D; i++) {
            double middle = (clear + blocked) * 0.5D;
            Result result = query.apply(middle);
            if (result == Result.BLOCKED) blocked = middle;
            else if (result == Result.CLEAR) clear = middle;
            else return Double.NaN; // Missing/uncertain terrain cannot establish the nearest surface.
        }
        return blocked;
    }
}
