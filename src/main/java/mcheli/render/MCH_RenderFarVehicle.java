package mcheli.render;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.MCH_Camera;
import mcheli.MCH_ClientEventHook;
import mcheli.MCH_Config;
import mcheli.MCH_EntityInfo;
import mcheli.MCH_EntityInfo.WeaponAim;
import mcheli.MCH_EntityInfoClientTracker;
import mcheli.MCH_EntityInfoManager;
import mcheli.MCH_Lib;
import mcheli.MCH_ModelManager;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_RenderAircraft;
import mcheli.aircraft.MCH_VisualModelBounds;
import mcheli.helicopter.MCH_EntityHeli;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.helicopter.MCH_RenderHeli;
import mcheli.parachute.MCH_RenderParachute;
import mcheli.plane.MCP_EntityPlane;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.plane.MCP_RenderPlane;
import mcheli.ship.MCH_RenderShip;
import mcheli.ship.MCH_ShipInfo;
import mcheli.ship.MCH_ShipInfoManager;
import mcheli.tank.MCH_EntityTank;
import mcheli.tank.MCH_TankInfoManager;
import mcheli.tank.MCH_RenderTank;
import mcheli.vehicle.MCH_EntityVehicle;
import mcheli.vehicle.MCH_VehicleInfo;
import mcheli.vehicle.MCH_VehicleInfoManager;
import mcheli.vehicle.MCH_RenderVehicle;
import mcheli.weapon.MCH_WeaponSet;
import mcheli.wrapper.W_TextureUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.culling.Frustrum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Draws loaded aircraft and snapshot-only contacts through the same client presentation pass. */
@SideOnly(Side.CLIENT)
public class MCH_RenderFarVehicle {
    private static MCH_RenderFarVehicle activeRenderer;
    private static Boolean amdOpenGl;
    private static final java.util.Set<MCH_EntityAircraft> nativeShaderDraws =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<MCH_EntityAircraft, Boolean>());

    private static final int DEFAULT_RENDER_DISTANCE_CHUNKS = 8;
    private static final double CHUNK_SIZE = 16.0D;
    // Leave room for large hulls that straddle DH's roughly 15-block near plane.
    private static final double AMD_NATIVE_DEPTH_RANGE = 24.0D;
    private static final double TRANSITION_WIDTH = CHUNK_SIZE;
    private static final double POSITION_SMOOTHING_MILLIS = 100.0D;
    private static final double SNAP_DISTANCE_SQ = 64.0D * 64.0D;
    private static final long OCCLUSION_RESULT_CACHE_MILLIS = 160L;
    private static final long OCCLUSION_RETRY_MILLIS = 80L;
    private static final long MISSING_HOLD_MILLIS = 500L;
    private static final long UNCERTAIN_HOLD_MILLIS = 220L;
    // One short mesh-build window; camera and target motion are bounded separately.
    private static final long GPU_PARTIAL_HOLD_MILLIS = 250L;
    private static final long TRACKER_EXIT_GRACE_MILLIS = 300L;
    private static final double MAX_CONTACT_DISTANCE_SQ = MCH_EntityInfoManager.ENTITY_INFO_SYNC_RANGE
        * MCH_EntityInfoManager.ENTITY_INFO_SYNC_RANGE;
    private static final ResourceLocation THERMAL_WHITE = new ResourceLocation("mcheli", "textures/test.png");
    private final Map<String, RenderDefinition> definitions = new HashMap<String, RenderDefinition>();
    private final Map<Integer, SmoothedPose> smoothedPoses = new HashMap<Integer, SmoothedPose>();
    private final Map<Integer, UUID> retiredEntityIds = new HashMap<Integer, UUID>();
    private final Map<UUID, MCH_EntityInfo> newestByUuid = new HashMap<UUID, MCH_EntityInfo>();
    private final Map<UUID, MCH_EntityAircraft> loadedByUuid = new HashMap<UUID, MCH_EntityAircraft>();
    private final List<MCH_EntityAircraft> loadedAircraft = new ArrayList<MCH_EntityAircraft>();
    private final List<RenderCandidate> candidates = new ArrayList<RenderCandidate>();
    private double[] depthTargets = new double[24];
    private double[] depthRadii = new double[8];
    private final FloatBuffer depthModelview = BufferUtils.createFloatBuffer(16);
    private final FloatBuffer depthProjection = BufferUtils.createFloatBuffer(16);
    private final MCH_FarVehicleDepthLayer precisionLayer = new MCH_FarVehicleDepthLayer();
    private int candidateCount;
    private int lastBvrCount = -1, lastGpuReadyCount = -1;
    private boolean lastDepthAvailable;
    private boolean physicalCapture;
    private static long nextVisibilityDiagnosticMillis;
    private World lastWorld;
    private World preloadWorld;
    private Collection<MCH_EntityInfo> preloadSnapshot;
    private Iterator<MCH_EntityInfo> preloadContacts;
    private int renderFrame;
    private long colorFrameMillis, colorFrameNanos;

    public MCH_RenderFarVehicle() {
        activeRenderer = this;
        MCH_DistantVisuals.register(partial -> onRenderWorldLast(new RenderWorldLastEvent(Minecraft.getMinecraft().renderGlobal,(float)partial)));
        MCH_FMURThermal.register(new java.util.function.Consumer<Float>() {
            @Override public void accept(Float partialTicks) {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc.theWorld == null || mc.thePlayer == null) return;
                // FMUR's isolated camera replays geometry without a Forge world-last event.
                MCH_ClientEventHook.collectEntityMarkers(partialTicks.floatValue());
                // Loaded aircraft with a specialized renderer still contribute heat even
                // when they do not use this unified near/far vehicle pass.
                MCH_EntityAircraft viewerAircraft = MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer);
                for (Object object : mc.theWorld.loadedEntityList) {
                    if (!(object instanceof MCH_EntityAircraft)) continue;
                    MCH_EntityAircraft aircraft = (MCH_EntityAircraft)object;
                    if (aircraft.isDead || aircraft.isDestroyed() || aircraft == viewerAircraft || usesUnifiedRender(aircraft)) continue;
                    Render renderer = RenderManager.instance.getEntityRenderObject(aircraft);
                    if (renderer == null) continue;
                    float t = partialTicks.floatValue();
                    // Replay geometry only: vanilla shadow/fire/debug passes are not heat targets.
                    renderer.doRender(aircraft,
                            aircraft.lastTickPosX + (aircraft.posX - aircraft.lastTickPosX) * t - RenderManager.renderPosX,
                            aircraft.lastTickPosY + (aircraft.posY - aircraft.lastTickPosY) * t - RenderManager.renderPosY,
                            aircraft.lastTickPosZ + (aircraft.posZ - aircraft.lastTickPosZ) * t - RenderManager.renderPosZ,
                            aircraft.prevRotationYaw + (aircraft.rotationYaw - aircraft.prevRotationYaw) * t, t);
                }
                onRenderWorldLast(new RenderWorldLastEvent(mc.renderGlobal, partialTicks.floatValue()));
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if(MCH_DistantVisuals.supported() && !MCH_DistantVisuals.collecting()) return;
        if(mcheli.lod.MCH_ExternalVehicleRenderer.ownsLegacy()) {
            smoothedPoses.clear();retiredEntityIds.clear();newestByUuid.clear();loadedByUuid.clear();loadedAircraft.clear();candidates.clear();return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            this.smoothedPoses.clear();
            this.retiredEntityIds.clear();
            this.newestByUuid.clear();
            this.loadedByUuid.clear();
            this.loadedAircraft.clear();
            this.candidates.clear();
            this.lastWorld = null;
            return;
        }
        if (this.lastWorld != mc.theWorld) {
            this.smoothedPoses.clear();
            this.retiredEntityIds.clear();
            this.newestByUuid.clear();
            this.loadedByUuid.clear();
            this.loadedAircraft.clear();
            this.candidates.clear();
            this.lastWorld = mc.theWorld;
        }

        boolean heatReplay = MCH_FMURThermal.isHeatPass();
        // Replay the visible pose; advancing smoothing here misaligns moving heat silhouettes.
        if (!heatReplay) {
            ++this.renderFrame;
            this.colorFrameMillis = System.currentTimeMillis();
            this.colorFrameNanos = System.nanoTime();
        }
        long now = this.colorFrameMillis;
        long renderNanos = this.colorFrameNanos;
        this.loadedByUuid.clear();
        this.loadedAircraft.clear();
        for (Object object : mc.theWorld.loadedEntityList) {
            if (object instanceof MCH_EntityAircraft && !((MCH_EntityAircraft)object).isDead) {
                MCH_EntityAircraft aircraft = (MCH_EntityAircraft)object;
                if (MCH_EntityInfoClientTracker.shouldSuppressAircraftRender(aircraft)) {
                    continue;
                }
                this.loadedAircraft.add(aircraft);
                this.loadedByUuid.put(aircraft.getUniqueID(), aircraft);
            }
        }
        Collection<MCH_EntityInfo> contacts = MCH_EntityInfoClientTracker.getAllTrackedEntities();
        this.newestByUuid.clear();
        for (MCH_EntityInfo contact : contacts) {
            if (contact.destroyed || contact.aircraftUuid == null) {
                continue;
            }
            MCH_EntityInfo previous = this.newestByUuid.get(contact.aircraftUuid);
            if (previous == null || contact.lastUpdateTime > previous.lastUpdateTime
                || contact.lastUpdateTime == previous.lastUpdateTime
                    && MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(contact.entityId)) {
                this.newestByUuid.put(contact.aircraftUuid, contact);
            }
        }
        for (MCH_EntityInfo contact : contacts) {
            if (contact.entityClassName == null || contact.entityName == null
                    || !isSupportedVehicleClass(contact.entityClassName)) {
                continue;
            }
            if (contact.destroyed) {
                SmoothedPose destroyed = this.smoothedPoses.remove(Integer.valueOf(contact.entityId));
                if (destroyed != null) destroyed.report("DESTROYED", contact.entityId);
                continue;
            }
            UUID uuid = contact.aircraftUuid;
            MCH_EntityAircraft loaded = uuid != null ? this.loadedByUuid.get(uuid) : null;
            if (loaded != null && loaded.getEntityId() != contact.entityId) {
                this.retiredEntityIds.put(Integer.valueOf(contact.entityId), uuid);
                SmoothedPose old = this.smoothedPoses.remove(Integer.valueOf(contact.entityId));
                if (old != null) {
                    old.report("RETIRED", contact.entityId);
                    Integer loadedId = Integer.valueOf(loaded.getEntityId());
                    SmoothedPose destination = this.smoothedPoses.get(loadedId);
                    if (destination == null || !uuid.equals(destination.aircraftUuid)) {
                        this.smoothedPoses.put(loadedId, old);
                    }
                }
                continue;
            }
            if (uuid != null && this.newestByUuid.get(uuid) != contact) {
                this.retiredEntityIds.put(Integer.valueOf(contact.entityId), uuid);
                continue;
            }
            SmoothedPose pose = this.smoothedPoses.get(Integer.valueOf(contact.entityId));
            if (uuid != null) {
                this.retiredEntityIds.remove(Integer.valueOf(contact.entityId));
                Iterator<Map.Entry<Integer, SmoothedPose>> oldPoses = this.smoothedPoses.entrySet().iterator();
                while (oldPoses.hasNext()) {
                    Map.Entry<Integer, SmoothedPose> old = oldPoses.next();
                    if (old.getKey().intValue() != contact.entityId
                        && uuid.equals(old.getValue().aircraftUuid)) {
                        if (pose == null) {
                            pose = old.getValue();
                        }
                        this.retiredEntityIds.put(old.getKey(), uuid);
                        oldPoses.remove();
                    }
                }
            }
            if (pose == null) {
                pose = new SmoothedPose();
                this.smoothedPoses.put(Integer.valueOf(contact.entityId), pose);
            } else if (!this.smoothedPoses.containsKey(Integer.valueOf(contact.entityId))) {
                this.smoothedPoses.put(Integer.valueOf(contact.entityId), pose);
            }
            pose.observe(contact, now);
        }

        Iterator<Map.Entry<Integer, UUID>> retired = this.retiredEntityIds.entrySet().iterator();
        while (retired.hasNext()) {
            if (!this.newestByUuid.containsKey(retired.next().getValue())) {
                retired.remove();
            }
        }

        // RenderGlobal can skip an entity during tracker/chunk handoff. WorldClient's loaded list
        // supplies the model directly even on a frame with no snapshot or normal render call.
        for (MCH_EntityAircraft aircraft : this.loadedAircraft) {
            Integer entityId = Integer.valueOf(aircraft.getEntityId());
            UUID retiredUuid = this.retiredEntityIds.get(entityId);
            if (retiredUuid != null) {
                // Entity IDs can be reused. Retire only the old instance while its replacement exists.
                if (retiredUuid.equals(aircraft.getUniqueID()) && this.newestByUuid.containsKey(retiredUuid)) {
                    continue;
                }
                this.retiredEntityIds.remove(entityId);
            }
            if (!usesUnifiedRender(aircraft) || MCH_RenderAircraft.shouldSkipRender(aircraft)) {
                continue;
            }
            RenderDefinition definition = this.resolveDefinition(aircraft);
            if (definition == null) {
                continue;
            }
            SmoothedPose pose = this.getSmoothedPose(aircraft);
            if (!heatReplay)
                pose.updateFromAircraft(aircraft, definition, now, renderNanos, this.renderFrame, event.partialTicks);
            pose.visualAircraft = aircraft;
            pose.visualSeenFrame = this.renderFrame;
            pose.lightmapBrightness = resolveLightmapBrightness(mc, pose, aircraft, event.partialTicks);
        }

        if (this.smoothedPoses.isEmpty()) {
            return;
        }
        this.candidateCount = 0;
        double visualRange = getVehicleRenderDistance();
        boolean distantVisuals=MCH_DistantVisuals.supported();
        if(!distantVisuals) MCH_WGMapDepth.setViewDistance(visualRange);
        double transitionStart = getTransitionStart(mc);
        boolean depthAvailable = !distantVisuals && MCH_WGMapDepth.isAvailable();
        Frustrum frustum = distantVisuals ? null : new Frustrum();
        if (frustum != null) frustum.setPosition(RenderManager.instance.viewerPosX,
                RenderManager.instance.viewerPosY, RenderManager.instance.viewerPosZ);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LIGHTING_BIT);
        mc.entityRenderer.enableLightmap(event.partialTicks);
        try {
            if (depthAvailable) {
                depthModelview.clear();
                depthProjection.clear();
                GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, depthModelview);
                GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, depthProjection);
            }
            Iterator<Map.Entry<Integer, SmoothedPose>> iterator = this.smoothedPoses.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, SmoothedPose> entry = iterator.next();
                SmoothedPose pose = entry.getValue();
                if (pose.lastRenderFrame != this.renderFrame
                    && !MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(entry.getKey().intValue())
                    && this.isOverlappedByLoadedAircraft(pose, entry.getKey().intValue())) {
                    continue;
                }
                if (pose.contact != null && MCH_EntityInfoClientTracker.getEntityInfo(entry.getKey().intValue()) == null
                        && now - pose.lastContactSeenMillis > TRACKER_EXIT_GRACE_MILLIS) {
                    pose.contact = null;
                    pose.report("TRACKER_EXPIRED", entry.getKey().intValue());
                }
                if (pose.visualAircraft != null && pose.visualSeenFrame != this.renderFrame) {
                    pose.visualAircraft = null;
                    pose.report("STALE_VISUAL_ENTITY", entry.getKey().intValue());
                }
                if (pose.lastRenderFrame != this.renderFrame) {
                    if (pose.contact != null) {
                        pose.update(pose.contact, now, this.renderFrame);
                    } else if (pose.visualAircraft == null) {
                        reportVisibility(pose, entry.getKey().intValue(), false, "CONTACT_RETIRED", now);
                        pose.report("RETIRED", entry.getKey().intValue());
                        iterator.remove();
                        continue;
                    }
                }
                double dx = pose.x - RenderManager.instance.viewerPosX;
                double dy = pose.y - RenderManager.instance.viewerPosY;
                double dz = pose.z - RenderManager.instance.viewerPosZ;
                if (dx * dx + dy * dy + dz * dz > MAX_CONTACT_DISTANCE_SQ) {
                    iterator.remove();
                    continue;
                }
                // Presentation only: retain the tracker/contact for radar, locks and missiles.
                if (!withinVehicleRenderDistance(dx, dy, dz, visualRange)) {
                    reportVisibility(pose, entry.getKey().intValue(), false, "OUTSIDE_VISUAL_RANGE", now);
                    continue;
                }
                MCH_EntityAircraft current = pose.visualAircraft;
                if (current != null && (current.worldObj != mc.theWorld || current.isDead)) {
                    pose.visualAircraft = null;
                    current = null;
                }
                if (current != null && current.isDestroyed()) {
                    pose.report("DESTROYED", entry.getKey().intValue());
                    iterator.remove();
                    continue;
                }
                if (current != null && MCH_RenderAircraft.shouldSkipRender(current)) {
                    reportVisibility(pose, entry.getKey().intValue(), false, "SKIP_RENDER_STATE", now);
                    pose.report("SKIP_RENDER_STATE", entry.getKey().intValue());
                    continue;
                }
                RenderDefinition definition = current != null
                    ? this.resolveDefinition(current) : this.resolveDefinition(pose.entityClassName, pose.entityName);
                if (definition == null) {
                    reportVisibility(pose, entry.getKey().intValue(), false, "NO_DEFINITION", now);
                    pose.report("NO_DEFINITION", entry.getKey().intValue());
                    continue;
                }
                if (definition.info.model == null) {
                    reportVisibility(pose, entry.getKey().intValue(), false, "NO_MODEL", now);
                    pose.report("NO_MODEL", entry.getKey().intValue());
                    continue;
                }
                pose.canopyOffset = MCH_RenderParachute.vehicleCanopyOffset(current,
                        pose.contact == null ? Float.NaN : pose.contact.cargoCanopyOffset);
                double canopyRadius = MCH_RenderParachute.vehicleCanopyRadius(pose.canopyOffset);
                // Test terrain at the true world pose. The projected draw position is only for
                // frustum and depth placement.
                double trueDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                boolean projectedBvr = trueDistance > transitionStart;
                pose.projectedBvr = projectedBvr;
                double projectedDistance = projectedBvr && depthAvailable
                        ? MCH_CompressedDepthProjection.projected(trueDistance, transitionStart)
                        : cpuProjectedDistance(trueDistance, transitionStart, getTransitionEnd(mc));
                // DH projects the physical model with its captured camera and full
                // model envelope. A second test of a compressed legacy position
                // against the current GL frustum can reject that visible model.
                if (!distantVisuals && !couldContributeToFrame(frustum, definition.info, dx, dy, dz,
                        projectedBvr ? projectedDistance / trueDistance : 1.0D, canopyRadius)) {
                    reportVisibility(pose, entry.getKey().intValue(), false, "OUTSIDE_FRUSTUM", now);
                    pose.report("OUTSIDE_FRUSTUM", entry.getKey().intValue());
                    continue;
                }
                if (!W_TextureUtil.textureReady(mc.getTextureManager(),
                        pose.texture != null ? pose.texture : definition.texture)) continue;
                RenderCandidate candidate;
                if (candidateCount == candidates.size()) {
                    candidate = new RenderCandidate();
                    candidates.add(candidate);
                } else candidate = candidates.get(candidateCount);
                candidateCount++;
                candidate.pose = pose;
                candidate.definition = definition;
                candidate.aircraft = current;
                candidate.id = entry.getKey().intValue();
                candidate.brightness = pose.lightmapBrightness;
                candidate.canopyRadius = canopyRadius;
                candidate.projected = projectedBvr;
                // Acquire the mask before the native/LOD boundary. Native models
                // in this band still draw at their original physical position.
                candidate.requiresTerrainMask = projectedBvr || current == null
                        || trueDistance > Math.max(CHUNK_SIZE, transitionStart - CHUNK_SIZE);
                candidate.depthIndex = -1;
                candidate.depthConfigured = !projectedBvr || !depthAvailable
                        || configureVehicleDepth(candidate, dx, dy, dz, trueDistance, transitionStart);
            }

            if(distantVisuals) {
                boolean directNear = !heatReplay && usesAmdMainFramebuffer(mc) && MCH_DistantVisuals.ready();
                RenderManager view = RenderManager.instance;
                for(int i=0;i<candidateCount;i++) {
                    final RenderCandidate candidate=candidates.get(i);
                    final SmoothedPose pose=candidate.pose;
                    // RenderGlobal may skip an entity during tracker handoff. Only
                    // suppress DH geometry after the main entity pass actually drew it.
                    if (!heatReplay && nativeShaderDraws.contains(candidate.aircraft)
                            && MCH_DistantVisuals.mainShaderView()) continue;
                    if(heatReplay && candidate.aircraft!=null
                            && MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer)==candidate.aircraft) continue;
                    // The DH close-range composite can corrupt coverage on AMD. Give
                    // the native terrain depth buffer the original vehicle geometry.
                    if (directNear && canDrawCloseVehicleInMainDepth(candidate.aircraft != null,
                            candidate.requiresTerrainMask, pose.x - view.viewerPosX,
                            pose.y - view.viewerPosY, pose.z - view.viewerPosZ)) {
                        renderCandidate(mc, candidate, event.partialTicks, now, false, false, 0L);
                        continue;
                    }
                    double radius = Math.max(candidate.definition.distantBodyRadius(), candidate.canopyRadius);
                    final int brightness=candidate.brightness<0?resolveLightmapBrightness(mc,pose,null,event.partialTicks):candidate.brightness;
                    MCH_DistantVisuals.submit(mc.theWorld,pose.x,pose.y,pose.z,pose.y,radius,event.partialTicks,brightness,()-> {
                        physicalCapture=true;
                        try { renderContact(mc,pose,candidate.definition,candidate.aircraft,event.partialTicks,brightness,false,true,0,1); }
                        finally { physicalCapture=false; }
                    });
                }
                return;
            }
            int projectedCount = 0, depthCandidateCount = 0;
            for (int i = 0; i < candidateCount; i++) {
                RenderCandidate candidate = candidates.get(i);
                if (!candidate.requiresTerrainMask) continue;
                projectedCount++;
                if (depthAvailable && candidate.depthConfigured) depthCandidateCount++;
            }
            if (depthAvailable) {
                if (depthTargets.length < depthCandidateCount * 3) depthTargets = new double[depthCandidateCount * 3];
                if (depthRadii.length < depthCandidateCount) depthRadii = new double[depthCandidateCount];
            }
            int nextDepth = 0;
            if (depthAvailable) for (int i = 0; i < candidateCount; i++) {
                RenderCandidate candidate = candidates.get(i);
                if (!candidate.requiresTerrainMask || !candidate.depthConfigured) continue;
                candidate.depthIndex = nextDepth;
                depthTargets[nextDepth * 3] = candidate.pose.x;
                depthTargets[nextDepth * 3 + 1] = candidate.pose.y;
                depthTargets[nextDepth * 3 + 2] = candidate.pose.z;
                MCH_AircraftInfo info = candidate.definition.info;
                double bodyRadius = Math.max(0.5D, Math.max(info.bodyWidth * 0.5D,
                        Math.max(info.markerWidth, Math.max(Math.abs(info.bbZmin), Math.abs(info.bbZmax)))));
                depthRadii[nextDepth] = Math.max(bodyRadius, candidate.canopyRadius);
                nextDepth++;
            }
            boolean[] ready = depthAvailable && depthCandidateCount > 0 ? MCH_WGMapDepth.prepare(
                    mc.theWorld.provider.dimensionId, RenderManager.instance.viewerPosX,
                    RenderManager.instance.viewerPosY, RenderManager.instance.viewerPosZ,
                    transitionStart, depthTargets, depthRadii, depthCandidateCount) : null;
            if (depthCandidateCount > 0 && ready == null) depthAvailable = false;
            int gpuReadyCount = 0;
            if (ready != null) for (boolean covered : ready) if (covered) gpuReadyCount++;
            if (MCH_Config.DebugLog && (projectedCount != lastBvrCount
                    || gpuReadyCount != lastGpuReadyCount || depthAvailable != lastDepthAvailable)) {
                MCH_Lib.DbgLog(true, "[FarVehicle] gpuDepthAvailable=%s lods=%d gpuReady=%d withheld=%d",
                        Boolean.valueOf(depthAvailable), Integer.valueOf(projectedCount),
                        Integer.valueOf(gpuReadyCount), Integer.valueOf(projectedCount - gpuReadyCount));
                lastBvrCount = projectedCount;
                lastGpuReadyCount = gpuReadyCount;
                lastDepthAvailable = depthAvailable;
            }
            // Nearby vehicles use Minecraft's normal depth, before the compressed
            // terrain pass can alter the shared depth buffer.
            long terrainGeneration = MCH_WGMapOcclusion.terrainGeneration();
            for (int i = 0; i < candidateCount; i++) {
                RenderCandidate candidate = candidates.get(i);
                if (!candidate.requiresTerrainMask)
                    renderCandidate(mc, candidate, event.partialTicks, now,
                            false, false, terrainGeneration);
            }
            // Terrain must write depth before projected vehicles draw.
            boolean drawn = ready != null && MCH_WGMapDepth.draw();
            for (int i = 0; i < candidateCount; i++) {
                RenderCandidate candidate = candidates.get(i);
                if (!candidate.requiresTerrainMask) continue;
                boolean fullyReady = drawn && candidate.depthIndex >= 0 && ready[candidate.depthIndex];
                candidate.withheldReason = !candidate.depthConfigured ? "DEPTH_CONFIGURATION_REJECTED"
                        : candidate.depthIndex < 0 ? "DEPTH_UNAVAILABLE"
                        : ready == null ? "DEPTH_PREPARE_FAILED"
                        : !ready[candidate.depthIndex] ? "MASK_INCOMPLETE"
                        : !drawn ? "MASK_DRAW_REJECTED" : null;
                if (fullyReady) candidate.pose.rememberGpuDepth(now,
                        RenderManager.instance.viewerPosX, RenderManager.instance.viewerPosY,
                        RenderManager.instance.viewerPosZ);
                renderCandidate(mc, candidate, event.partialTicks, now,
                        candidate.projected && fullyReady, fullyReady, terrainGeneration);
            }
        } finally {
            mc.entityRenderer.disableLightmap(event.partialTicks);
            GL11.glPopAttrib();
        }
    }

    @SubscribeEvent
    public void preloadContactTexture(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (preloadWorld != mc.theWorld) {
            preloadWorld = mc.theWorld;
            preloadSnapshot = null;
            preloadContacts = null;
        }
        if (mc.theWorld == null || mc.renderViewEntity == null || mcheli.lod.MCH_ExternalVehicleRenderer.ownsLegacy()) return;
        if (preloadContacts == null || !preloadContacts.hasNext()) {
            Collection<MCH_EntityInfo> latest = MCH_EntityInfoClientTracker.getAllTrackedEntities();
            if (latest == preloadSnapshot) return;
            preloadSnapshot = latest;
            preloadContacts = latest.iterator();
        }
        TextureManager manager = mc.getTextureManager();
        double range = getVehicleRenderDistance();
        // Warm one snapshot-only body per tick, including contacts currently outside the frustum.
        for (int i = 0; i < 24 && preloadContacts.hasNext(); i++) {
            MCH_EntityInfo contact = preloadContacts.next();
            if (contact.destroyed || !withinVehicleRenderDistance(contact.posX - mc.renderViewEntity.posX,
                    contact.posY - mc.renderViewEntity.posY, contact.posZ - mc.renderViewEntity.posZ, range)) continue;
            Entity entity = mc.theWorld.getEntityByID(contact.entityId);
            MCH_EntityAircraft aircraft = entity instanceof MCH_EntityAircraft ? (MCH_EntityAircraft) entity : null;
            RenderDefinition definition = aircraft != null && aircraft.getAcInfo() != null
                    ? resolveDefinition(aircraft) : resolveDefinition(contact);
            if (definition == null) continue;
            String textureName = aircraft != null ? aircraft.getTextureName() : null;
            ResourceLocation texture = textureName == null || textureName.isEmpty() || textureName.equals(definition.info.name)
                    ? definition.texture : new ResourceLocation("mcheli", definition.info.getTexturePath(textureName));
            if (W_TextureUtil.preload(manager, texture)) continue;
            return;
        }
    }

    private boolean configureVehicleDepth(RenderCandidate candidate, double x, double y, double z,
            double distance, double transitionStart) {
        double scale = MCH_CompressedDepthProjection.projected(distance, transitionStart) / distance;
        double eyeDistance = -(depthModelview.get(2) * x + depthModelview.get(6) * y
                + depthModelview.get(10) * z);
        if (eyeDistance <= 0.0001D) return false;
        candidate.depthNear = 0.0D;
        candidate.depthFar = 1.0D;
        return Double.isFinite(scale) && scale > 0.0D;
    }

    private void renderCandidate(Minecraft mc, RenderCandidate candidate,
            float partialTicks, long now, boolean gpuDepth, boolean fullyReady, long terrainGeneration) {
        SmoothedPose pose = candidate.pose;
        // A few clear CPU rays or a recent mask cannot prove current partial cover.
        // Match player LODs: missing terrain/meshes withhold the distant model.
        if (candidate.requiresTerrainMask && !fullyReady) {
            pose.queryTerrain(mc, candidate.definition.info, partialTicks, candidate.projected,
                    now, terrainGeneration, RenderManager.instance.viewerPosX,
                    RenderManager.instance.viewerPosY, RenderManager.instance.viewerPosZ);
            reportVisibility(pose, candidate.id, false, candidate.withheldReason, now);
            return;
        }
        if (MCH_FMURThermal.isHeatPass() && candidate.aircraft != null
                && MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer) == candidate.aircraft) return;
        if (gpuDepth) {
            // The depth pass handles trees per pixel. Keep its projection through a
            // brief partial batch without inheriting a whole-model CPU hide.
            pose.clearCpuTerrainOcclusion();
            if (MCH_Config.DebugLog) pose.report(fullyReady ? "GPU_DEPTH_READY" : "GPU_DEPTH_PARTIAL", candidate.id);
            if (candidate.brightness < 0) candidate.brightness = resolveLightmapBrightness(
                    mc, pose, null, partialTicks);
            boolean layered = precisionLayer.begin(
                    pose.x, pose.y, pose.z, candidate.definition.info,
                    RenderManager.instance.viewerPosX, RenderManager.instance.viewerPosY,
                    RenderManager.instance.viewerPosZ, getTransitionStart(mc),
                    depthModelview, depthProjection);
            if (layered) {
                boolean completed = false;
                try {
                    renderContact(mc, pose, candidate.definition, candidate.aircraft,
                            partialTicks, candidate.brightness, false, true,
                            candidate.depthNear, candidate.depthFar);
                    completed = true;
                    reportVisibility(pose, candidate.id, true, "PRESENTED", now);
                } finally {
                    precisionLayer.finish(completed, candidate.depthNear, candidate.depthFar,
                            depthProjection.get(10), depthProjection.get(14));
                }
            } else {
                reportVisibility(pose, candidate.id, false, "DEPTH_LAYER_UNAVAILABLE", now);
            } // An unavailable precision layer must not restore approximate terrain depth.
            return;
        }
        boolean normalLoaded = candidate.aircraft != null && !candidate.projected;
        long generation = normalLoaded ? 0L : terrainGeneration;
        MCH_WGMapOcclusion.Result result = normalLoaded ? MCH_WGMapOcclusion.Result.CLEAR
                : pose.queryTerrain(mc, candidate.definition.info, partialTicks, candidate.projected,
                        now, generation, RenderManager.instance.viewerPosX,
                        RenderManager.instance.viewerPosY, RenderManager.instance.viewerPosZ);
        boolean hidden = pose.shouldSuppressForTerrain(result, now, generation,
                RenderManager.instance.viewerPosX, RenderManager.instance.viewerPosY,
                RenderManager.instance.viewerPosZ);
        if (MCH_Config.DebugLog) {
            String reason = normalLoaded ? "NORMAL_DEPTH_RENDER"
                    : terrainReason(pose, result, hidden, now, generation);
            pose.report(candidate.projected
                    ? "GPU_DEPTH_UNAVAILABLE_CPU_FALLBACK " + reason
                    : reason, candidate.id);
        }
        if (!hidden) {
            if (candidate.brightness < 0) candidate.brightness = resolveLightmapBrightness(
                    mc, pose, null, partialTicks);
            renderContact(mc, pose, candidate.definition, candidate.aircraft,
                    partialTicks, candidate.brightness, false, false,
                    candidate.depthNear, candidate.depthFar);
        }
        reportVisibility(pose, candidate.id, !hidden, "CPU_TERRAIN", now);
    }

    private static void reportVisibility(SmoothedPose pose, int id, boolean presented, String reason, long now) {
        if (pose.presentationReady == presented) return;
        // Diagnose lost draws without enabling verbose mod-wide logging. Only a
        // previously presented contact can log, globally at most once per two seconds.
        // Heat replay is a different view and must not change the colour-pass history.
        if (MCH_FMURThermal.isHeatPass()) return;
        if (pose.presentationReady && !presented && now >= nextVisibilityDiagnosticMillis) {
            nextVisibilityDiagnosticMillis = now + 2000L;
            double dx = pose.x - RenderManager.instance.viewerPosX;
            double dy = pose.y - RenderManager.instance.viewerPosY;
            double dz = pose.z - RenderManager.instance.viewerPosZ;
            MCH_Lib.Log("[FarVehicle] visibility lost id=%d reason=%s distance=%.1f latestSnapshot=%s contactAgeMs=%d terrain=%s",
                    Integer.valueOf(id), reason, Double.valueOf(Math.sqrt(dx * dx + dy * dy + dz * dz)),
                    Boolean.valueOf(MCH_EntityInfoClientTracker.isEntityInLatestSnapshot(id)),
                    Long.valueOf(pose.contact == null ? -1L : now - pose.contact.lastUpdateTime), pose.cachedTerrain);
        }
        pose.presentationReady = presented;
    }

    private void renderContact(Minecraft mc, SmoothedPose pose, RenderDefinition definition,
            MCH_EntityAircraft localAircraft, float partialTicks, int lightmapBrightness,
            boolean gpuDepth, boolean precisionPass, double depthNear, double depthFar) {
        RenderManager renderManager = RenderManager.instance;
        Render renderer = localAircraft != null ? renderManager.getEntityRenderObject(localAircraft) : null;
        boolean renderLocalModel = renderer instanceof MCH_RenderAircraft && localAircraft.getAcInfo() != null;
        double x = pose.x - renderManager.viewerPosX;
        double y = pose.y - renderManager.viewerPosY;
        double z = pose.z - renderManager.viewerPosZ;
        double distance = Math.sqrt(x * x + y * y + z * z);
        // Equal position/model scaling preserves screen direction and angular size without replacing projection.
        // Compressed BVR positions sit in the view-distance fog band; fog there would darken
        // contacts solely as the camera crosses the transition instead of reflecting lighting.
        double safeDistance = getTransitionStart(mc);
        double projectedDistance = gpuDepth || precisionPass
                ? MCH_CompressedDepthProjection.projected(distance, safeDistance)
                : cpuProjectedDistance(distance, safeDistance, getTransitionEnd(mc));
        double projectionScale = physicalCapture?1.0D:distance > 0.0D ? projectedDistance / distance : 1.0D;
        x *= projectionScale;
        y *= projectionScale;
        z *= projectionScale;

        float oldBrightnessX = OpenGlHelper.lastBrightnessX;
        float oldBrightnessY = OpenGlHelper.lastBrightnessY;
        boolean shadersSupported = GLContext.getCapabilities().OpenGL20;
        int previousProgram = shadersSupported ? GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) : 0;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT
            | GL11.GL_TEXTURE_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_POLYGON_BIT | GL11.GL_FOG_BIT
            | GL11.GL_VIEWPORT_BIT | GL11.GL_CURRENT_BIT);
        // This unified pass draws both near and projected models. A late world/sky
        // shader has different samplers and outputs; use the same vanilla lighting for both.
        if (shadersSupported && !physicalCapture) GL20.glUseProgram(0);
        RenderHelper.enableStandardItemLighting();
        GL11.glPushMatrix();
        try {
            if (gpuDepth) GL11.glDepthRange(depthNear, depthFar);
            GL11.glTranslated(x, y, z);
            GL11.glScaled(projectionScale, projectionScale, projectionScale);

            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            if (precisionPass || MCH_FMURThermal.isHeatPass()) GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
            if (distance >= safeDistance - 32.0D) GL11.glDisable(GL11.GL_FOG);
            else GL11.glEnable(GL11.GL_FOG);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_COLOR_MATERIAL);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            if (precisionPass) {
                // The layer stores premultiplied RGB and true coverage for its final blend.
                GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                        GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            } else {
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.001F);
            GL11.glColorMaterial(GL11.GL_FRONT_AND_BACK, GL11.GL_AMBIENT_AND_DIFFUSE);
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glShadeModel(definition.info.smoothShading && MCH_Config.SmoothShading.prmBool
                ? GL11.GL_SMOOTH : GL11.GL_FLAT);
            boolean thermalVision = MCH_Camera.currentCameraMode == MCH_Camera.MODE_THERMALVISION && !MCH_FMURThermal.isAvailable()
                && (localAircraft == null || MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer) != localAircraft);
            if (thermalVision) {
                // Match the normal aircraft thermal marker so the post-process maps the whole LOD to white.
                GL11.glDisable(GL11.GL_FOG);
                RenderHelper.disableStandardItemLighting();
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
                GL11.glColor4f(1.0F, 0.0F, 1.0F, 1.0F);
                mc.getTextureManager().bindTexture(THERMAL_WHITE);
            } else {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                int blockLight = lightmapBrightness % 65536;
                int skyLight = lightmapBrightness / 65536;
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, blockLight, skyLight);
                // The built-in aircraft renderers bind the current skin before submitting the body.
                if (!renderLocalModel || !bindsOwnBodyTexture(renderer)) {
                    mc.getTextureManager().bindTexture(pose.texture != null ? pose.texture : definition.texture);
                }
            }
            if (MCH_Camera.currentCameraMode == MCH_Camera.MODE_NIGHTVISION) {
                GL11.glColor4f(10.0F, 10.0F, 0.2F, 1.0F);
            }
            if (localAircraft != null && localAircraft.ironCurtainRunningTick > 0) {
                float factor = localAircraft.ironCurtainLastFactor
                    + (localAircraft.ironCurtainCurrentFactor - localAircraft.ironCurtainLastFactor)
                    * (float)Math.sin(MCH_ClientEventHook.smoothing * Math.PI / 2.0D);
                GL11.glColor4f(0.8F * factor, 0.4F * factor, 0.4F * factor, 1.0F);
            }
            MCH_RenderParachute.renderVehicleCanopy(0.0D, 0.0D, 0.0D, pose.yaw, pose.canopyOffset);
            if (renderLocalModel) {
                // The tracked entity has all animated part state and its selected skin.
                MCH_RenderAircraft aircraftRenderer = (MCH_RenderAircraft)renderer;
                aircraftRenderer.renderAircraft(localAircraft, 0.0D, 0.0D, 0.0D,
                    pose.yaw, pose.pitch, pose.roll, partialTicks);
                boolean snapshotAim = localAircraft instanceof MCH_EntityTank
                    && !localAircraft.isMountedEntity(mc.thePlayer)
                    && MCH_EntityAircraft.getAircraft_RiddenOrControl(mc.thePlayer) != localAircraft
                    && pose.beginTankAim(localAircraft);
                try {
                    aircraftRenderer.renderCommonPart(localAircraft, localAircraft.getAcInfo(),
                        0.0D, 0.0D, 0.0D, partialTicks);
                } finally {
                    if (snapshotAim) pose.endTankAim(localAircraft);
                }
                MCH_RenderAircraft.renderLight(0.0D, 0.0D, 0.0D, partialTicks,
                    localAircraft, localAircraft.getAcInfo());
            } else {
                GL11.glRotatef(pose.yaw, 0.0F, -1.0F, 0.0F);
                GL11.glRotatef(pose.pitch, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(pose.roll, 0.0F, 0.0F, 1.0F);
                MCH_RenderAircraft.renderBody(definition.info.model);
                this.renderLightweightParts(definition.info, pose);
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldBrightnessX, oldBrightnessY);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            if (shadersSupported) GL20.glUseProgram(previousProgram);
        }
    }

    private static boolean bindsOwnBodyTexture(Render renderer) {
        Class<?> type = renderer.getClass();
        return type == MCH_RenderHeli.class || type == MCP_RenderPlane.class
            || type == MCH_RenderTank.class || type == MCH_RenderVehicle.class || type == MCH_RenderShip.class;
    }

    private static final class RenderCandidate {
        SmoothedPose pose;
        RenderDefinition definition;
        MCH_EntityAircraft aircraft;
        int id;
        int brightness;
        int depthIndex;
        boolean projected;
        boolean requiresTerrainMask;
        boolean depthConfigured;
        String withheldReason;
        double depthNear, depthFar, canopyRadius;
    }

    private int resolveLightmapBrightness(Minecraft mc, SmoothedPose pose, MCH_EntityAircraft localAircraft, float partialTicks) {
        boolean loadedAircraft = localAircraft != null && !localAircraft.isDead;
        int blockX = MathHelper.floor_double(loadedAircraft ? localAircraft.posX : pose.x);
        int blockY = MathHelper.floor_double(loadedAircraft ? localAircraft.posY : pose.y);
        int blockZ = MathHelper.floor_double(loadedAircraft ? localAircraft.posZ : pose.z);
        Chunk chunk = mc.theWorld.getChunkProvider().provideChunk(blockX >> 4, blockZ >> 4);
        int nativeLight = chunk != null && !chunk.isEmpty()
                ? loadedAircraft ? localAircraft.getBrightnessForRender(partialTicks)
                    : mc.theWorld.getLightBrightnessForSkyBlocks(blockX, blockY, blockZ, 0)
                : -1;
        int snapshotLight = pose.contact != null ? pose.contact.packedLight : -1;
        return vehicleLightmapBrightness(nativeLight, snapshotLight, pose.lightmapBrightness,
                mc.theWorld.provider.hasNoSky);
    }

    static int vehicleLightmapBrightness(int nativeLight, int snapshotLight, int previousLight, boolean noSky) {
        if (nativeLight >= 0) return nativeLight;
        if (snapshotLight >= 0) return snapshotLight;
        if (previousLight >= 0) return previousLight;
        // These are raw lightmap coordinates, not time-adjusted brightness. The
        // lightmap texture already applies sun, weather, gamma and night vision.
        return noSky ? 0 : 15 << 20;
    }

    static double getVehicleRenderDistance() {
        return MCH_Config.vehicleRenderDistance();
    }

    /** Client presentation query; no entities are created and tracker ownership is unchanged. */
    public static LaserTarget findLaserTarget(World world, Vec3 start, Vec3 end,
            UUID preferred, int excludedId) {
        if(mcheli.lod.MCH_ExternalVehicleRenderer.ownsLegacy()) return mcheli.lod.MCH_ExternalVehicleRenderer.findLaserTarget(world,start,end,preferred,excludedId);
        MCH_RenderFarVehicle renderer = activeRenderer;
        if (world == null || renderer == null || renderer.lastWorld != world
                || System.currentTimeMillis() - renderer.colorFrameMillis > 250L) return null;
        LaserTarget best = null;
        double bestDistance = start.squareDistanceTo(end);
        int examined = 0;
        for (Map.Entry<Integer, SmoothedPose> entry : renderer.smoothedPoses.entrySet()) {
            if (++examined > 256) break;
            SmoothedPose pose = entry.getValue();
            if (entry.getKey().intValue() == excludedId || pose.aircraftUuid == null
                    || pose.lastRenderFrame != renderer.renderFrame) continue;
            if (pose.contact != null && (pose.contact.destroyed
                    || System.currentTimeMillis() - pose.contact.lastUpdateTime > 500L
                    || (pose.contact.countermeasureFlags & MCH_EntityInfo.CM_FLAG_JAMMING) != 0)) continue;
            if (pose.visualAircraft != null && (pose.visualAircraft.isDead || pose.visualAircraft.isDestroyed()
                    || pose.visualAircraft instanceof MCH_EntityTank
                    && ((MCH_EntityTank)pose.visualAircraft).isUsingFlareType(10))) continue;
            RenderDefinition definition = renderer.resolveDefinition(pose.entityClassName, pose.entityName);
            if (definition == null) continue;
            MCH_AircraftInfo info = definition.info;
            double halfWidth = Math.max(0.5D, info.bodyWidth / 2.0D);
            double halfLength = Math.max(0.5D, Math.max(Math.abs(info.bbZmin), Math.abs(info.bbZmax)));
            double height = Math.max(0.5D, info.bodyHeight);
            Vec3 centre = Vec3.createVectorHelper(pose.x, pose.y + height / 2D, pose.z);
            if (start.squareDistanceTo(centre) > getVehicleRenderDistance() * getVehicleRenderDistance()) continue;
            boolean retained = pose.aircraftUuid.equals(preferred);
            double distance = retained ? start.squareDistanceTo(centre)
                    : laserHullDistance(start, end, pose.x, pose.y, pose.z, pose.yaw, halfWidth, halfLength, height);
            if (!Double.isFinite(distance) || (!retained && distance >= bestDistance)) continue;
            best = new LaserTarget(pose.aircraftUuid, centre, distance);
            if (retained) return best;
            bestDistance = distance;
        }
        return best;
    }

    public static double laserHullDistance(Vec3 start, Vec3 end, double x, double y, double z, float yaw,
                                           double halfWidth, double halfLength, double height) {
        // Use the drawn hull's width and length in its own coordinates.
        Vec3 localStart = MCH_Lib.RotVec3(start.xCoord - x, start.yCoord - y, start.zCoord - z, yaw, 0.0F);
        Vec3 localEnd = MCH_Lib.RotVec3(end.xCoord - x, end.yCoord - y, end.zCoord - z, yaw, 0.0F);
        AxisAlignedBB box = AxisAlignedBB.getBoundingBox(-halfWidth, 0, -halfLength, halfWidth, height, halfLength);
        if (box.isVecInside(localStart)) return 0D;
        net.minecraft.util.MovingObjectPosition hit = box.calculateIntercept(localStart, localEnd);
        return hit == null ? Double.NaN : localStart.squareDistanceTo(hit.hitVec);
    }

    public static final class LaserTarget {
        public final UUID uuid;
        public final Vec3 centre;
        public final double hitDistanceSq;
        public LaserTarget(UUID uuid, Vec3 centre, double hitDistanceSq) {
            this.uuid = uuid; this.centre = centre; this.hitDistanceSq = hitDistanceSq;
        }
    }

    public static boolean isCapturingModel() {
        return activeRenderer != null && (activeRenderer.physicalCapture || activeRenderer.precisionLayer.isActive());
    }

    public static void clearNativeShaderDraws() {
        nativeShaderDraws.clear();
    }

    public static void recordNativeShaderDraw(MCH_EntityAircraft aircraft) {
        nativeShaderDraws.add(aircraft);
    }

    public static boolean useNativeShaderDraw(double x, double y, double z) {
        if (!canDrawCloseVehicleInMainDepth(true, false, x, y, z)
                || !MCH_DistantVisuals.ready() || !isAmdOpenGl()) return false;
        double limit = Math.max(CHUNK_SIZE, getTransitionStart(Minecraft.getMinecraft()) - CHUNK_SIZE);
        return withinVehicleRenderDistance(x, y, z, limit) && MCH_DistantVisuals.mainShaderView();
    }

    private static boolean isAmdOpenGl() {
        if (amdOpenGl == null) {
            amdOpenGl = isAmdOpenGlVendor(GL11.glGetString(GL11.GL_VENDOR));
        }
        return amdOpenGl;
    }

    private static boolean usesAmdMainFramebuffer(Minecraft mc) {
        // The primary shaderless DH collector runs against Minecraft's main
        // framebuffer. Shader targets and auxiliary views keep their own depth path.
        return isAmdOpenGl() && OpenGlHelper.isFramebufferEnabled()
                && mc.getFramebuffer().framebufferObject > 0
                && GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == mc.getFramebuffer().framebufferObject;
    }

    static boolean isAmdOpenGlVendor(String vendor) {
        if (vendor == null) return false;
        String name = vendor.trim().toLowerCase(Locale.ROOT);
        return name.equals("amd") || name.startsWith("amd ") || name.startsWith("ati ")
                || name.startsWith("advanced micro devices");
    }

    static boolean canDrawCloseVehicleInMainDepth(boolean loaded, boolean requiresTerrainMask,
            double dx, double dy, double dz) {
        return loaded && !requiresTerrainMask && withinVehicleRenderDistance(dx, dy, dz, AMD_NATIVE_DEPTH_RANGE);
    }

    static boolean withinVehicleRenderDistance(double dx, double dy, double dz, double range) {
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    static float snapshotWingRotation(MCH_EntityInfo contact, MCH_EntityInfo previous, float fallback, long now) {
        return snapshotPart(contact, previous, previous == null ? Float.NaN : previous.wingRotation,
                contact.wingRotation, 90, fallback, now);
    }

    private static float snapshotPart(MCH_EntityInfo contact, MCH_EntityInfo previous,
            float start, float end, float maximum, float fallback, long now) {
        if (!(end >= 0 && end <= maximum)) return fallback;
        if (previous == null || !(start >= 0 && start <= maximum)) return end;
        long interval = contact.lastUpdateTime - previous.lastUpdateTime;
        if (interval <= 0 || interval > 250L) return end;
        float blend = clamp((float)(now - contact.lastUpdateTime) / interval, 0.0F, 1.0F);
        return start + (end - start) * blend;
    }

    static float snapshotLandingGearRotation(MCH_EntityInfo contact, float previous) {
        float rotation = contact != null ? contact.landingGearRotation : Float.NaN;
        return Float.isFinite(rotation) && rotation >= 0.0F && rotation <= 90.0F ? rotation : previous;
    }

    private void renderLightweightParts(MCH_AircraftInfo info, SmoothedPose pose) {
        this.renderWeaponParts(info, pose);
        this.renderRestingParts(info, info.hatchList);
        this.renderRestingParts(info, info.cameraList);
        this.renderRestingParts(info, info.partWeaponBay);
        this.renderRestingParts(info, info.partTurretWeaponBay);
        this.renderRestingParts(info, info.canopyList);
        MCH_RenderAircraft.renderLandingGear(info, pose.landingGearRotation, pose.landingGearRotation, 0.0F);
        MCH_RenderAircraft.renderThrottle(info, pose.planeThrottle);
        this.renderRestingParts(info, info.partRotPart);
        this.renderRestingParts(info, info.partTurretRotPart);
        this.renderRestingParts(info, info.partTrackRoller);
        this.renderRestingParts(info, info.partWheel);
        this.renderRestingParts(info, info.partSteeringWheel);
        this.renderRestingParts(info, info.lightHatchList);
        if (info instanceof MCH_VehicleInfo) {
            MCH_VehicleInfo vehicleInfo = (MCH_VehicleInfo)info;
            for (Object part : vehicleInfo.partList) {
                this.renderVehiclePart(vehicleInfo, (MCH_VehicleInfo.VPart)part, pose);
            }
        }
        if (info instanceof MCH_HeliInfo) {
            this.renderHelicopterRotors((MCH_HeliInfo)info);
        }
        if (info instanceof MCP_PlaneInfo) {
            this.renderPlaneParts((MCP_PlaneInfo)info, pose.wingRotation);
        }
        if (!info.partCrawlerTrack.isEmpty()) {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
            MCH_RenderAircraft.renderCrawlerTrack(null, info, 0.0F);
            GL11.glPopAttrib();
        }
    }

    private boolean isOverlappedByLoadedAircraft(SmoothedPose pose, int oldId) {
        if (pose.aircraftUuid != null) {
            MCH_EntityAircraft same = this.loadedByUuid.get(pose.aircraftUuid);
            return same != null && same.getEntityId() != oldId;
        }
        for (MCH_EntityAircraft aircraft : this.loadedAircraft) {
            if (aircraft.getEntityId() == oldId || aircraft.isDead || aircraft.getAcInfo() == null
                || !aircraft.getClass().getName().equals(pose.entityClassName)
                || !aircraft.getAcInfo().name.equals(pose.entityName)) {
                continue;
            }
            double dx = aircraft.posX - pose.x;
            double dy = aircraft.posY - pose.y;
            double dz = aircraft.posZ - pose.z;
            if (dx * dx + dy * dy + dz * dz < 4.0D) {
                return true;
            }
        }
        return false;
    }

    private void renderRestingParts(MCH_AircraftInfo info, Collection parts) {
        for (Object object : parts) {
            MCH_AircraftInfo.DrawnPart part = (MCH_AircraftInfo.DrawnPart)object;
            MCH_RenderAircraft.renderPart(part.model, info.model, part.modelName);
        }
    }

    private void renderPlaneParts(MCP_PlaneInfo info, float wingRotation) {
        this.renderRestingParts(info, info.nozzles);
        MCP_RenderPlane.renderWings(info, wingRotation);
        for (Object object : info.rotorList) {
            MCP_PlaneInfo.Rotor rotor = (MCP_PlaneInfo.Rotor)object;
            MCH_RenderAircraft.renderPart(rotor.model, info.model, rotor.modelName);
            for (Object bladeObject : rotor.blades) {
                MCP_PlaneInfo.Blade blade = (MCP_PlaneInfo.Blade)bladeObject;
                GL11.glPushMatrix();
                GL11.glTranslated(blade.pos.xCoord, blade.pos.yCoord, blade.pos.zCoord);
                for (int i = 0; i < blade.numBlade; ++i) {
                    GL11.glRotatef(blade.rotBlade, (float)blade.rot.xCoord,
                        (float)blade.rot.yCoord, (float)blade.rot.zCoord);
                    GL11.glPushMatrix();
                    GL11.glTranslated(-blade.pos.xCoord, -blade.pos.yCoord, -blade.pos.zCoord);
                    MCH_RenderAircraft.renderPart(blade.model, info.model, blade.modelName);
                    GL11.glPopMatrix();
                }
                GL11.glPopMatrix();
            }
        }
    }

    private void renderWeaponParts(MCH_AircraftInfo info, SmoothedPose pose) {
        float turretYaw = wrapAngle(pose.turretYaw - pose.yaw);
        float turretPitch = clamp(pose.turretPitch, info.minRotationPitch, info.maxRotationPitch);
        WeaponAim[] aims = pose.contact == null ? null : pose.contact.tankWeaponAim;
        boolean hasTankAim = aims != null && aims.length == info.getWeaponNum();
        for (Object part : info.partWeapon) {
            MCH_AircraftInfo.PartWeapon weapon = (MCH_AircraftInfo.PartWeapon)part;
            int weaponId = hasTankAim ? info.getWeaponIdByName(weapon.name[0]) : -1;
            WeaponAim aim = weaponId < 0 ? null : aims[weaponId];
            WeaponAim previous = pose.previousWeaponAim(weaponId, aims);
            float gunYaw = aim == null ? turretYaw
                : SmoothedPose.interpolateAngle(previous.yaw, aim.yaw, pose.weaponAimBlend) - aim.defaultYaw;
            float gunPitch = aim == null ? turretPitch
                : SmoothedPose.interpolateAngle(previous.pitch, aim.pitch, pose.weaponAimBlend);
            GL11.glPushMatrix();
            if (weapon.turret) {
                GL11.glTranslated(info.turretPosition.xCoord, info.turretPosition.yCoord, info.turretPosition.zCoord);
                GL11.glRotatef(turretYaw, 0.0F, -1.0F, 0.0F);
                GL11.glTranslated(-info.turretPosition.xCoord, -info.turretPosition.yCoord, -info.turretPosition.zCoord);
            }
            GL11.glTranslated(weapon.pos.xCoord, weapon.pos.yCoord, weapon.pos.zCoord);
            if (weapon.yaw && (aim != null || !weapon.turret)) {
                GL11.glRotatef(gunYaw, 0.0F, -1.0F, 0.0F);
            }
            if (aim != null && weapon.turret) {
                // Match the tracked renderer's correction at the gun pivot.
                float weaponTurret = SmoothedPose.interpolateAngle(previous.turretYaw, aim.turretYaw, pose.weaponAimBlend);
                GL11.glRotatef(weaponTurret - turretYaw, 0.0F, -1.0F, 0.0F);
            }
            applyWeaponPitch(weapon.pitch, gunPitch, aim == null ? 0.0F : aim.defaultYaw);
            GL11.glTranslated(-weapon.pos.xCoord, -weapon.pos.yCoord, -weapon.pos.zCoord);
            MCH_RenderAircraft.renderPart(weapon.model, info.model, weapon.modelName);
            for (Object childPart : weapon.child) {
                MCH_AircraftInfo.PartWeaponChild child = (MCH_AircraftInfo.PartWeaponChild)childPart;
                GL11.glPushMatrix();
                GL11.glTranslated(child.pos.xCoord, child.pos.yCoord, child.pos.zCoord);
                if (child.yaw) {
                    GL11.glRotatef(gunYaw, 0.0F, -1.0F, 0.0F);
                }
                applyWeaponPitch(child.pitch, gunPitch, aim == null ? 0.0F : aim.defaultYaw);
                GL11.glTranslated(-child.pos.xCoord, -child.pos.yCoord, -child.pos.zCoord);
                MCH_RenderAircraft.renderPart(child.model, info.model, child.modelName);
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
        }
    }

    private static void applyWeaponPitch(boolean rotates, float pitch, float defaultYaw) {
        if (!rotates) return;
        float heading = Math.abs(wrapAngle(defaultYaw));
        if ((int)defaultYaw != 0) GL11.glRotatef(-defaultYaw, 0.0F, -1.0F, 0.0F);
        GL11.glRotatef(heading >= 45.0F && heading <= 135.0F ? -pitch : pitch, 1.0F, 0.0F, 0.0F);
        if ((int)defaultYaw != 0) GL11.glRotatef(defaultYaw, 0.0F, -1.0F, 0.0F);
    }

    private void renderVehiclePart(MCH_VehicleInfo info, MCH_VehicleInfo.VPart part, SmoothedPose pose) {
        GL11.glPushMatrix();
        GL11.glTranslated(part.pos.xCoord, part.pos.yCoord, part.pos.zCoord);
        if (part.rotYaw) {
            GL11.glRotatef(wrapAngle(pose.turretYaw - pose.yaw), 0.0F, -1.0F, 0.0F);
        }
        if (part.rotPitch) {
            float pitch = clamp(pose.turretPitch, info.minRotationPitch, info.maxRotationPitch);
            GL11.glRotatef(pitch - pose.pitch, 1.0F, 0.0F, 0.0F);
        }
        GL11.glTranslated(-part.pos.xCoord, -part.pos.yCoord, -part.pos.zCoord);
        MCH_RenderAircraft.renderPart(part.model, info.model, part.modelName);
        MCH_ModelManager.render("vehicles", part.modelName);
        if (part.child != null) {
            for (Object child : part.child) {
                this.renderVehiclePart(info, (MCH_VehicleInfo.VPart)child, pose);
            }
        }
        GL11.glPopMatrix();
    }

    private void renderHelicopterRotors(MCH_HeliInfo info) {
        // Far contacts do not need authoritative rotor RPM; a local phase keeps this cosmetic animation packet-free.
        float rotorPhase = (System.currentTimeMillis() % 500L) * 0.72F;
        for (Object part : info.rotorList) {
            MCH_HeliInfo.Rotor rotor = (MCH_HeliInfo.Rotor)part;
            GL11.glPushMatrix();
            if (rotor.oldRenderMethod) {
                GL11.glTranslated(rotor.pos.xCoord, rotor.pos.yCoord, rotor.pos.zCoord);
            }
            for (int blade = 0; blade < rotor.bladeNum; ++blade) {
                GL11.glPushMatrix();
                if (!rotor.oldRenderMethod) {
                    GL11.glTranslated(rotor.pos.xCoord, rotor.pos.yCoord, rotor.pos.zCoord);
                }
                GL11.glRotatef(rotorPhase + rotor.bladeRot * blade, (float)rotor.rot.xCoord, (float)rotor.rot.yCoord, (float)rotor.rot.zCoord);
                if (!rotor.oldRenderMethod) {
                    GL11.glTranslated(-rotor.pos.xCoord, -rotor.pos.yCoord, -rotor.pos.zCoord);
                }
                MCH_RenderAircraft.renderPart(rotor.model, info.model, rotor.modelName);
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
        }
    }

    private RenderDefinition resolveDefinition(MCH_EntityInfo contact) {
        return this.resolveDefinition(contact.entityClassName, contact.entityName);
    }

    private RenderDefinition resolveDefinition(MCH_EntityAircraft aircraft) {
        String className = aircraft.getClass().getName();
        MCH_AircraftInfo info = aircraft.getAcInfo();
        RenderDefinition definition = this.resolveDefinition(className, info.name);
        if (definition != null) {
            return definition;
        }
        definition = new RenderDefinition(info);
        this.definitions.put(className + ':' + info.name, definition);
        return definition;
    }

    private RenderDefinition resolveDefinition(String className, String entityName) {
        if (className == null || entityName == null) {
            return null;
        }
        String key = className + ':' + entityName;
        if (this.definitions.containsKey(key)) {
            return this.definitions.get(key);
        }

        MCH_AircraftInfo info = null;
        if (isVehicleClass(className, "mcheli.helicopter.MCH_EntityHeli", ".helicopter.")) {
            info = MCH_HeliInfoManager.get(entityName);
        } else if (isVehicleClass(className, "mcheli.plane.MCP_EntityPlane", ".plane.")) {
            info = MCP_PlaneInfoManager.get(entityName);
        } else if (isVehicleClass(className, "mcheli.tank.MCH_EntityTank", ".tank.")) {
            info = MCH_TankInfoManager.get(entityName);
        } else if (isVehicleClass(className, "mcheli.vehicle.MCH_EntityVehicle", ".vehicle.")) {
            info = MCH_VehicleInfoManager.get(entityName);
        } else if (isVehicleClass(className, "mcheli.ship.MCH_EntityShip", ".ship.")) {
            info = MCH_ShipInfoManager.get(entityName);
        }

        RenderDefinition definition = info != null ? new RenderDefinition(info) : null;
        if (definition != null) {
            this.definitions.put(key, definition);
        }
        return definition;
    }

    private SmoothedPose getSmoothedPose(int entityId) {
        SmoothedPose pose = this.smoothedPoses.get(Integer.valueOf(entityId));
        if (pose == null) {
            pose = new SmoothedPose();
            this.smoothedPoses.put(Integer.valueOf(entityId), pose);
        }
        return pose;
    }

    private SmoothedPose getSmoothedPose(MCH_EntityAircraft aircraft) {
        int entityId = aircraft.getEntityId();
        SmoothedPose pose = this.smoothedPoses.get(Integer.valueOf(entityId));
        UUID uuid = aircraft.getUniqueID();
        if (pose == null && uuid != null) {
            Iterator<Map.Entry<Integer, SmoothedPose>> iterator = this.smoothedPoses.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, SmoothedPose> old = iterator.next();
                if (uuid.equals(old.getValue().aircraftUuid)) {
                    pose = old.getValue();
                    iterator.remove();
                    break;
                }
            }
            if (pose != null) this.smoothedPoses.put(Integer.valueOf(entityId), pose);
        }
        return pose != null ? pose : this.getSmoothedPose(entityId);
    }

    private static boolean couldContributeToFrame(Frustrum frustum, MCH_AircraftInfo info,
            double dx, double dy, double dz, double scale, double canopyRadius) {
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)
                || !Double.isFinite(scale) || scale <= 0.0D) return false;
        // Match renderContact's camera-relative projection. Generous model bounds keep edge vehicles.
        double x = RenderManager.instance.viewerPosX + dx * scale;
        double y = RenderManager.instance.viewerPosY + dy * scale;
        double z = RenderManager.instance.viewerPosZ + dz * scale;
        double radius = Math.max(canopyRadius, Math.max(3.0D, Math.max(info.bodyWidth, Math.max(Math.abs(info.bbZmin),
                Math.abs(info.bbZmax))))) * scale;
        double height = Math.max(3.0D, Math.max(info.bodyHeight, info.markerHeight)) * scale;
        return frustum.isBoxInFrustum(x - radius, y - radius, z - radius,
                x + radius, y + height + radius, z + radius);
    }

    public static boolean usesUnifiedRender(MCH_EntityAircraft aircraft) {
        if(MCH_DistantVisuals.supported() && !MCH_DistantVisuals.ready()) return false;
        if(mcheli.lod.MCH_ExternalVehicleRenderer.ownsLegacy()) return false;
        if (aircraft == null || aircraft.isDestroyed() || aircraft.getAcInfo() == null || aircraft.getAcInfo().model == null
            || !isSupportedVehicleClass(aircraft.getClass().getName())) {
            return false;
        }
        return true;
    }

    /** Retained for callers that need the legacy distance-based transition weight. */
    public static float getLodTransitionAlpha(Minecraft mc, double cameraRelativeX, double cameraRelativeZ) {
        double distance = horizontalChunkDistance(cameraRelativeX, cameraRelativeZ);
        double end = getTransitionEnd(mc);
        double start = getTransitionStart(mc);
        if (end <= start) {
            return distance >= end ? 1.0F : 0.0F;
        }
        return (float)Math.max(0.0D, Math.min(1.0D, (distance - start) / (end - start)));
    }

    private static double getTransitionEnd(Minecraft mc) {
        int chunks = mc != null && mc.gameSettings != null ? mc.gameSettings.renderDistanceChunks : DEFAULT_RENDER_DISTANCE_CHUNKS;
        if (chunks <= 0) {
            chunks = DEFAULT_RENDER_DISTANCE_CHUNKS;
        }
        return chunks * CHUNK_SIZE;
    }

    private static double getTransitionStart(Minecraft mc) {
        return Math.max(CHUNK_SIZE, getTransitionEnd(mc) - TRANSITION_WIDTH);
    }

    static double cpuProjectedDistance(double distance, double transitionStart, double transitionEnd) {
        // In the overlap with normal chunks, keep their physical depth when GPU
        // coverage is incomplete. Beyond it, retain the existing CPU fallback.
        return distance <= transitionEnd ? distance : transitionStart;
    }

    private static double horizontalChunkDistance(double x, double z) {
        return Math.max(Math.abs(x), Math.abs(z));
    }

    private static String terrainReason(SmoothedPose pose, MCH_WGMapOcclusion.Result result,
            boolean hidden, long now, long generation) {
        if (result == MCH_WGMapOcclusion.Result.BLOCKED) return "HIDDEN_TERRAIN_BLOCKED";
        if (result == MCH_WGMapOcclusion.Result.CLEAR) return "VISIBLE_CLEAR";
        if (hidden) return "HELD_PREVIOUS_BLOCKED";
        if (pose.terrainConfirmedMillis > 0L && !pose.terrainBlocked
                && pose.terrainConfirmedGeneration == generation
                && now - pose.terrainConfirmedMillis <= MISSING_HOLD_MILLIS) return "HELD_PREVIOUS_VISIBLE";
        if (result == MCH_WGMapOcclusion.Result.MISSING_DATA) return "OCCLUSION_UNKNOWN_MISSING_DATA";
        if (result == MCH_WGMapOcclusion.Result.UNCERTAIN_BLOCK) return "OCCLUSION_UNKNOWN_BLOCK_CLASS";
        return "OCCLUSION_UNAVAILABLE";
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static float wrapAngle(float angle) {
        angle %= 360.0F;
        if (angle > 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    private static boolean isVehicleClass(String className, String baseClass, String packageSegment) {
        return className.equals(baseClass) || className.contains(packageSegment);
    }

    private static boolean isSupportedVehicleClass(String className) {
        return isVehicleClass(className, "mcheli.helicopter.MCH_EntityHeli", ".helicopter.")
            || isVehicleClass(className, "mcheli.plane.MCP_EntityPlane", ".plane.")
            || isVehicleClass(className, "mcheli.tank.MCH_EntityTank", ".tank.")
            || isVehicleClass(className, "mcheli.ship.MCH_EntityShip", ".ship.")
            || isVehicleClass(className, "mcheli.vehicle.MCH_EntityVehicle", ".vehicle.");
    }

    static final class RenderDefinition {
        private final MCH_AircraftInfo info;
        private final ResourceLocation texture;
        private IModelCustom measuredHull;
        private double hullRadius;

        RenderDefinition(MCH_AircraftInfo info) {
            this.info = info;
            this.texture = new ResourceLocation("mcheli", info.getTexturePath(info.name));
        }

        double distantBodyRadius() {
            double extent = Math.max(Math.max(info.bodyWidth, info.bodyHeight),
                    Math.max(Math.abs(info.bbZmin), Math.abs(info.bbZmax)));
            double padded = Math.max(64.0D, 2.0D * extent);
            // DH rejects radii over 256. A long ship can fit even when the doubled
            // hitbox extent does not. Measure the hull and moving parts once per model.
            if (padded > 256.0D && info instanceof MCH_ShipInfo && info.model != null) {
                if (measuredHull != info.model) {
                    hullRadius = MCH_VisualModelBounds.radius(info);
                    measuredHull = info.model;
                }
                return hullRadius;
            }
            return padded;
        }
    }

    private static final class SmoothedPose {
        private boolean presentationReady;
        private final SnapshotRotation snapshotRotation = new SnapshotRotation();
        private double x;
        private double y;
        private double z;
        private float yaw;
        private float pitch;
        private float roll;
        private float turretYaw;
        private float turretPitch;
        private MCH_EntityInfo previousContact;
        private float weaponAimBlend = 1.0F;
        private float[] savedTankAim = new float[0];
        private float landingGearRotation;
        private float wingRotation;
        private float planeThrottle;
        private ResourceLocation texture;
        private String textureName;
        private String entityClassName;
        private String entityName;
        private MCH_EntityInfo contact;
        private float canopyOffset;
        private UUID aircraftUuid;
        private MCH_EntityAircraft visualAircraft;
        private int visualSeenFrame;
        private long lastContactSeenMillis;
        private long handoffUntilMillis;
        private int lightmapBrightness = -1;
        private boolean terrainBlocked;
        private long terrainConfirmedMillis;
        private long terrainConfirmedGeneration;
        private double confirmedX, confirmedY, confirmedZ;
        private double confirmedCameraX, confirmedCameraY, confirmedCameraZ;
        private MCH_WGMapOcclusion.Result cachedTerrain;
        private long cachedTerrainMillis, cachedTerrainGeneration;
        private double cachedX, cachedY, cachedZ;
        private double cachedCameraX, cachedCameraY, cachedCameraZ;
        private boolean cachedProjected;
        private long lastGpuReadyMillis;
        private double lastGpuCameraX, lastGpuCameraY, lastGpuCameraZ;
        private double lastGpuTargetX, lastGpuTargetY, lastGpuTargetZ;
        private boolean projectedBvr;
        private String lastReason;
        private long lastUpdateMillis;
        private int lastRenderFrame;
        private boolean initialized;

        private void observe(MCH_EntityInfo contact, long now) {
            this.ensureIdentity(contact.entityClassName, contact.entityName);
            if (this.aircraftUuid != null && contact.aircraftUuid != null
                && !this.aircraftUuid.equals(contact.aircraftUuid)) {
                this.texture = null;
                this.textureName = null;
                this.contact = null;
                this.visualAircraft = null;
                this.lightmapBrightness = -1;
                this.landingGearRotation = 0.0F;
                this.wingRotation = 0.0F;
                this.planeThrottle = 0.0F;
                this.clearTerrainOcclusion();
                this.initialized = false;
            }
            this.aircraftUuid = contact.aircraftUuid;
            this.lastContactSeenMillis = now;
            if (this.contact == null || contact.lastUpdateTime >= this.contact.lastUpdateTime) {
                if (contact != this.contact) this.previousContact = this.contact;
                this.contact = contact;
                if (contact.packedLight >= 0) {
                    this.lightmapBrightness = contact.packedLight;
                }
            }
        }

        private void updateFromAircraft(MCH_EntityAircraft aircraft, RenderDefinition definition,
                long now, long renderNanos, int renderFrame, float partialTicks) {
            this.ensureIdentity(aircraft.getClass().getName(), aircraft.getAcInfo().name);
            if (this.aircraftUuid != null && !this.aircraftUuid.equals(aircraft.getUniqueID())) {
                this.contact = null;
                this.initialized = false;
                this.landingGearRotation = 0.0F;
                this.wingRotation = 0.0F;
                this.planeThrottle = 0.0F;
                this.clearTerrainOcclusion();
            }
            this.aircraftUuid = aircraft.getUniqueID();
            if (aircraft instanceof MCP_EntityPlane) {
                MCP_EntityPlane plane = (MCP_EntityPlane) aircraft;
                float start = plane.getPrevWingRotation();
                this.wingRotation = start + (plane.getWingRotation() - start) * partialTicks;
                this.planeThrottle = MCH_Lib.smooth((float) plane.getCurrentThrottle(),
                        (float) plane.getPrevCurrentThrottle(), partialTicks);
            }
            this.landingGearRotation = aircraft.getPrevLandingGearRotation()
                + (aircraft.getLandingGearRotation() - aircraft.getPrevLandingGearRotation()) * partialTicks;
            double targetX = aircraft.lastTickPosX + (aircraft.posX - aircraft.lastTickPosX) * partialTicks;
            double targetY = aircraft.lastTickPosY + (aircraft.posY - aircraft.lastTickPosY) * partialTicks;
            double targetZ = aircraft.lastTickPosZ + (aircraft.posZ - aircraft.lastTickPosZ) * partialTicks;
            float targetYaw = interpolateAngle(aircraft.prevRotationYaw, aircraft.getRotYaw(), partialTicks);
            float targetPitch = aircraft.calcRotPitch(partialTicks);
            float targetRoll = interpolateAngle(aircraft.prevRotationRoll, aircraft.getRotRoll(), partialTicks);
            double dx = targetX - this.x, dy = targetY - this.y, dz = targetZ - this.z;
            if (this.visualAircraft != aircraft || this.visualSeenFrame != renderFrame - 1) {
                this.handoffUntilMillis = now + 180L;
            }
            if (!this.initialized || dx * dx + dy * dy + dz * dz > 16.0D * 16.0D
                    || now >= this.handoffUntilMillis) {
                this.x = targetX; this.y = targetY; this.z = targetZ;
                this.yaw = targetYaw; this.pitch = targetPitch; this.roll = targetRoll;
                this.turretYaw = aircraft.getLastRiderYaw();
                this.turretPitch = aircraft.getLastRiderPitch();
            } else {
                float factor = (float)(1.0D - Math.exp(-Math.max(1L, now - this.lastUpdateMillis) / 65.0D));
                this.x += dx * factor; this.y += dy * factor; this.z += dz * factor;
                this.yaw = interpolateAngle(this.yaw, targetYaw, factor);
                this.pitch = interpolateAngle(this.pitch, targetPitch, factor);
                this.roll = interpolateAngle(this.roll, targetRoll, factor);
                this.turretYaw = interpolateAngle(this.turretYaw, aircraft.getLastRiderYaw(), factor);
                this.turretPitch = interpolateAngle(this.turretPitch, aircraft.getLastRiderPitch(), factor);
            }
            // Vanilla 1.7.10 withholds yaw/pitch until a roughly 5.6-degree change.
            // Use the existing precise snapshots for observed aircraft, without changing
            // entity attitude, physics, or the local rider's frame-driven camera/model.
            boolean observedAircraft = (aircraft instanceof MCP_EntityPlane || aircraft instanceof MCH_EntityHeli)
                && MCH_EntityAircraft.getAircraft_RiddenOrControl(MCH_Lib.getClientPlayer()) != aircraft;
            if (observedAircraft && this.contact != null && !this.contact.destroyed
                    && aircraft.getUniqueID().equals(this.contact.aircraftUuid)
                    && now >= this.contact.lastUpdateTime && now - this.contact.lastUpdateTime <= 500L
                    && SnapshotRotation.isFinite(this.contact)) {
                if (!this.initialized || dx * dx + dy * dy + dz * dz > 16.0D * 16.0D) {
                    this.snapshotRotation.clear();
                }
                this.snapshotRotation.update(this.contact, renderNanos);
                this.yaw = this.snapshotRotation.yaw;
                this.pitch = this.snapshotRotation.pitch;
                this.roll = this.snapshotRotation.roll;
            } else {
                this.snapshotRotation.clear();
            }
            String currentTexture = aircraft.getTextureName();
            if (currentTexture == null || currentTexture.isEmpty()) {
                currentTexture = definition.info.name;
            }
            if (!currentTexture.equals(this.textureName)) {
                this.textureName = currentTexture;
                this.texture = new ResourceLocation("mcheli", definition.info.getTexturePath(currentTexture));
            }
            this.lastUpdateMillis = now;
            this.lastRenderFrame = renderFrame;
            this.initialized = true;
            if (aircraft instanceof MCH_EntityTank && this.contact != null) {
                this.updateWeaponAim(now);
            }
        }

        private void update(MCH_EntityInfo contact, long now, int renderFrame) {
            this.ensureIdentity(contact.entityClassName, contact.entityName);
            this.landingGearRotation = snapshotLandingGearRotation(contact, this.landingGearRotation);
            this.wingRotation = snapshotWingRotation(contact, this.previousContact, this.wingRotation, now);
            this.planeThrottle = snapshotPart(contact, this.previousContact,
                    this.previousContact == null ? Float.NaN : this.previousContact.planeThrottle,
                    contact.planeThrottle, 1, this.planeThrottle, now);
            double ageTicks = Math.max(0.0D, Math.min(2.0D, (now - contact.lastUpdateTime) / 50.0D));
            double targetX = contact.posX + (contact.posX - contact.lastTickPosX) * ageTicks;
            double targetY = contact.posY + (contact.posY - contact.lastTickPosY) * ageTicks;
            double targetZ = contact.posZ + (contact.posZ - contact.lastTickPosZ) * ageTicks;
            double dx = targetX - this.x;
            double dy = targetY - this.y;
            double dz = targetZ - this.z;
            long elapsedMillis = this.lastUpdateMillis > 0L ? Math.min(100L, Math.max(0L, now - this.lastUpdateMillis)) : 0L;
            if (!this.initialized || dx * dx + dy * dy + dz * dz > SNAP_DISTANCE_SQ) {
                this.x = targetX;
                this.y = targetY;
                this.z = targetZ;
                this.yaw = contact.rotationYaw;
                this.pitch = contact.rotationPitch;
                this.roll = contact.rotationRoll;
                this.turretYaw = contact.turretYaw;
                this.turretPitch = contact.turretPitch;
                this.initialized = true;
            } else {
                float factor = (float)(1.0D - Math.exp(-elapsedMillis / POSITION_SMOOTHING_MILLIS));
                this.x += dx * factor;
                this.y += dy * factor;
                this.z += dz * factor;
                this.yaw = interpolateAngle(this.yaw, contact.rotationYaw, factor);
                this.pitch = interpolateAngle(this.pitch, contact.rotationPitch, factor);
                this.roll = interpolateAngle(this.roll, contact.rotationRoll, factor);
                this.turretYaw = interpolateAngle(this.turretYaw, contact.turretYaw, factor);
                this.turretPitch = interpolateAngle(this.turretPitch, contact.turretPitch, factor);
            }
            this.lastUpdateMillis = now;
            this.lastRenderFrame = renderFrame;
            this.updateWeaponAim(now);
        }

        private void updateWeaponAim(long now) {
            if (this.contact == null || this.contact.tankWeaponAim == null) return;
            MCH_EntityInfo previous = this.previousContact;
            long interval = previous == null ? 0L : this.contact.lastUpdateTime - previous.lastUpdateTime;
            this.weaponAimBlend = interval > 0L && interval <= 250L
                ? clamp((float)(now - this.contact.lastUpdateTime) / interval, 0.0F, 1.0F) : 1.0F;
            if (previous == null) previous = this.contact;
            this.turretYaw = interpolateAngle(previous.turretYaw, this.contact.turretYaw, this.weaponAimBlend);
            this.turretPitch = interpolateAngle(previous.turretPitch, this.contact.turretPitch, this.weaponAimBlend);
        }

        // The server snapshot owns observed aim in both loaded and detached draws.
        // Save the client simulation values and restore them even when a part renderer fails.
        private boolean beginTankAim(MCH_EntityAircraft aircraft) {
            WeaponAim[] aims = this.contact == null ? null : this.contact.tankWeaponAim;
            if (aims == null || aims.length != aircraft.weapons.length
                    || !aircraft.getUniqueID().equals(this.contact.aircraftUuid)) return false;
            for (MCH_WeaponSet weapon : aircraft.weapons) if (weapon == null) return false;
            int count = aims.length * 5;
            if (this.savedTankAim.length != count + 4) this.savedTankAim = new float[count + 4];
            this.savedTankAim[count] = aircraft.lastRiderYaw;
            this.savedTankAim[count + 1] = aircraft.prevLastRiderYaw;
            this.savedTankAim[count + 2] = aircraft.lastRiderPitch;
            this.savedTankAim[count + 3] = aircraft.prevLastRiderPitch;
            aircraft.lastRiderYaw = aircraft.prevLastRiderYaw = this.turretYaw;
            aircraft.lastRiderPitch = aircraft.prevLastRiderPitch = this.turretPitch;
            for (int i = 0; i < aims.length; ++i) {
                MCH_WeaponSet weapon = aircraft.weapons[i];
                int offset = i * 5;
                this.savedTankAim[offset] = weapon.rotationYaw;
                this.savedTankAim[offset + 1] = weapon.prevRotationYaw;
                this.savedTankAim[offset + 2] = weapon.rotationPitch;
                this.savedTankAim[offset + 3] = weapon.prevRotationPitch;
                this.savedTankAim[offset + 4] = weapon.rotationTurretYaw;
                WeaponAim previous = this.previousWeaponAim(i, aims);
                weapon.rotationYaw = weapon.prevRotationYaw = interpolateAngle(previous.yaw, aims[i].yaw, this.weaponAimBlend);
                weapon.rotationPitch = weapon.prevRotationPitch = interpolateAngle(previous.pitch, aims[i].pitch, this.weaponAimBlend);
                weapon.rotationTurretYaw = interpolateAngle(previous.turretYaw, aims[i].turretYaw, this.weaponAimBlend);
            }
            return true;
        }

        private void endTankAim(MCH_EntityAircraft aircraft) {
            int count = aircraft.weapons.length * 5;
            aircraft.lastRiderYaw = this.savedTankAim[count];
            aircraft.prevLastRiderYaw = this.savedTankAim[count + 1];
            aircraft.lastRiderPitch = this.savedTankAim[count + 2];
            aircraft.prevLastRiderPitch = this.savedTankAim[count + 3];
            for (int i = 0; i < aircraft.weapons.length; ++i) {
                MCH_WeaponSet weapon = aircraft.weapons[i];
                int offset = i * 5;
                weapon.rotationYaw = this.savedTankAim[offset];
                weapon.prevRotationYaw = this.savedTankAim[offset + 1];
                weapon.rotationPitch = this.savedTankAim[offset + 2];
                weapon.prevRotationPitch = this.savedTankAim[offset + 3];
                weapon.rotationTurretYaw = this.savedTankAim[offset + 4];
            }
        }

        private WeaponAim previousWeaponAim(int weaponId, WeaponAim[] current) {
            if (weaponId < 0) return null;
            WeaponAim[] previous = this.previousContact == null ? null : this.previousContact.tankWeaponAim;
            return previous != null && previous.length == current.length ? previous[weaponId] : current[weaponId];
        }

        private void ensureIdentity(String className, String name) {
            if (!className.equals(this.entityClassName) || !name.equals(this.entityName)) {
                this.entityClassName = className;
                this.entityName = name;
                this.texture = null;
                this.textureName = null;
                this.contact = null;
                this.aircraftUuid = null;
                this.visualAircraft = null;
                this.lightmapBrightness = -1;
                this.landingGearRotation = 0.0F;
                this.wingRotation = 0.0F;
                this.planeThrottle = 0.0F;
                this.clearTerrainOcclusion();
                this.initialized = false;
            }
        }

        private MCH_WGMapOcclusion.Result queryTerrain(Minecraft mc, MCH_AircraftInfo info,
                float partialTicks, boolean projected, long now, long generation,
                double cameraX, double cameraY, double cameraZ) {
            long age = now - this.cachedTerrainMillis;
            long lifetime = this.cachedTerrain == MCH_WGMapOcclusion.Result.CLEAR
                    || this.cachedTerrain == MCH_WGMapOcclusion.Result.BLOCKED
                    ? OCCLUSION_RESULT_CACHE_MILLIS : OCCLUSION_RETRY_MILLIS;
            if (this.cachedTerrain != null && age >= 0 && age < lifetime
                    && this.cachedTerrainGeneration == generation && this.cachedProjected == projected
                    && close(this.x, this.y, this.z, this.cachedX, this.cachedY, this.cachedZ, 0.25D)
                    && close(cameraX, cameraY, cameraZ,
                            this.cachedCameraX, this.cachedCameraY, this.cachedCameraZ, 0.25D)) {
                return this.cachedTerrain;
            }
            MCH_WGMapOcclusion.Result result = MCH_WGMapOcclusion.traceProjectedSamples(
                    mc, info, this.x, this.y, this.z, partialTicks);
            this.cachedTerrain = result;
            this.cachedTerrainMillis = now;
            this.cachedTerrainGeneration = generation;
            this.cachedProjected = projected;
            this.cachedX = this.x; this.cachedY = this.y; this.cachedZ = this.z;
            this.cachedCameraX = cameraX; this.cachedCameraY = cameraY; this.cachedCameraZ = cameraZ;
            return result;
        }

        private boolean shouldSuppressForTerrain(MCH_WGMapOcclusion.Result result, long nowMillis,
                long generation, double cameraX, double cameraY, double cameraZ) {
            if (result == MCH_WGMapOcclusion.Result.BLOCKED) {
                this.terrainBlocked = true;
                this.rememberTerrain(nowMillis, generation, cameraX, cameraY, cameraZ);
                return true;
            }
            if (result == MCH_WGMapOcclusion.Result.CLEAR) {
                this.terrainBlocked = false;
                this.rememberTerrain(nowMillis, generation, cameraX, cameraY, cameraZ);
                return false;
            }
            long hold = result == MCH_WGMapOcclusion.Result.UNCERTAIN_BLOCK
                    ? UNCERTAIN_HOLD_MILLIS : MISSING_HOLD_MILLIS;
            // UNKNOWN means no reliable answer, never a newly confirmed mountain.
            return this.terrainBlocked && nowMillis - this.terrainConfirmedMillis <= hold
                    && generation == this.terrainConfirmedGeneration
                    && close(this.x, this.y, this.z, this.confirmedX, this.confirmedY, this.confirmedZ, 1.0D)
                    && close(cameraX, cameraY, cameraZ,
                            this.confirmedCameraX, this.confirmedCameraY, this.confirmedCameraZ, 1.0D);
        }

        private void rememberTerrain(long now, long generation,
                double cameraX, double cameraY, double cameraZ) {
            this.terrainConfirmedMillis = now;
            this.terrainConfirmedGeneration = generation;
            this.confirmedX = this.x; this.confirmedY = this.y; this.confirmedZ = this.z;
            this.confirmedCameraX = cameraX; this.confirmedCameraY = cameraY; this.confirmedCameraZ = cameraZ;
        }

        private void clearCpuTerrainOcclusion() {
            this.terrainBlocked = false;
            this.terrainConfirmedMillis = 0L;
            this.cachedTerrain = null;
        }

        private void clearTerrainOcclusion() {
            this.clearCpuTerrainOcclusion();
            this.lastGpuReadyMillis = 0L;
        }

        private void rememberGpuDepth(long now,
                double cameraX, double cameraY, double cameraZ) {
            this.lastGpuReadyMillis = now;
            this.lastGpuCameraX = cameraX; this.lastGpuCameraY = cameraY; this.lastGpuCameraZ = cameraZ;
            this.lastGpuTargetX = this.x; this.lastGpuTargetY = this.y; this.lastGpuTargetZ = this.z;
        }

        private boolean recentGpuDepth(long now,
                double cameraX, double cameraY, double cameraZ) {
            return this.lastGpuReadyMillis > 0L && now >= this.lastGpuReadyMillis
                    && now - this.lastGpuReadyMillis <= GPU_PARTIAL_HOLD_MILLIS
                    && close(cameraX, cameraY, cameraZ,
                            this.lastGpuCameraX, this.lastGpuCameraY, this.lastGpuCameraZ, 8.0D)
                    && close(this.x, this.y, this.z,
                            this.lastGpuTargetX, this.lastGpuTargetY, this.lastGpuTargetZ, 4.0D);
        }

        private void report(String reason, int entityId) {
            if (MCH_Config.DebugLog && !reason.equals(this.lastReason)) {
                MCH_Lib.DbgLog(true, "[FarVehicle] id=%d uuid=%s mode=%s %s",
                        Integer.valueOf(entityId), this.aircraftUuid,
                        this.projectedBvr ? "PROJECTED_BVR" : "NORMAL_DEPTH_RENDER", reason);
                this.lastReason = reason;
            }
        }

        private static boolean close(double x, double y, double z,
                double otherX, double otherY, double otherZ, double limit) {
            double dx = x - otherX, dy = y - otherY, dz = z - otherZ;
            return dx * dx + dy * dy + dz * dz <= limit * limit;
        }

        private static float interpolateAngle(float current, float target, float factor) {
            float delta = (target - current) % 360.0F;
            if (delta > 180.0F) delta -= 360.0F;
            if (delta < -180.0F) delta += 360.0F;
            return current + delta * factor;
        }
    }

    /** Render-only snapshot interpolation; never extrapolates beyond the received attitude. */
    static final class SnapshotRotation {
        float yaw, pitch, roll;
        private float startYaw, startPitch, startRoll;
        private float targetYaw, targetPitch, targetRoll;
        private MCH_EntityInfo sample;
        private long startNanos;
        private long durationNanos;

        void clear() {
            this.sample = null;
        }

        static boolean isFinite(MCH_EntityInfo sample) {
            return Float.isFinite(sample.rotationYaw) && Float.isFinite(sample.rotationPitch)
                && Float.isFinite(sample.rotationRoll);
        }

        void update(MCH_EntityInfo next, long nowNanos) {
            if (!isFinite(next)) return;
            if (this.sample == null) {
                this.yaw = next.rotationYaw;
                this.pitch = next.rotationPitch;
                this.roll = next.rotationRoll;
                this.startYaw = this.yaw;
                this.startPitch = this.pitch;
                this.startRoll = this.roll;
                this.setTarget(next);
                this.sample = next;
                this.startNanos = nowNanos;
                this.durationNanos = 100_000_000L;
                return;
            }
            float factor = (float)Math.max(0.0D, Math.min(1.0D,
                (double)(nowNanos - this.startNanos) / this.durationNanos));
            this.yaw = this.startYaw + (this.targetYaw - this.startYaw) * factor;
            this.pitch = this.startPitch + (this.targetPitch - this.startPitch) * factor;
            this.roll = this.startRoll + (this.targetRoll - this.startRoll) * factor;
            if (next != this.sample) {
                // Start at the pose already on screen, even when delivery is irregular.
                this.startYaw = this.yaw;
                this.startPitch = this.pitch;
                this.startRoll = this.roll;
                this.setTarget(next);
                this.durationNanos = Math.max(50L, Math.min(200L,
                    next.lastUpdateTime - this.sample.lastUpdateTime)) * 1_000_000L;
                this.startNanos = nowNanos;
                this.sample = next;
            }
        }

        private void setTarget(MCH_EntityInfo next) {
            float dy = wrapAngle(next.rotationYaw - this.startYaw);
            float dp = wrapAngle(next.rotationPitch - this.startPitch);
            float dr = wrapAngle(next.rotationRoll - this.startRoll);
            // Y-X-Z Euler angles invert yaw/roll together when pitch crosses vertical.
            // Choose the equivalent attitude nearest the last displayed pose.
            float alternateYaw = wrapAngle(next.rotationYaw + 180.0F - this.startYaw);
            float alternatePitch = wrapAngle(180.0F - next.rotationPitch - this.startPitch);
            float alternateRoll = wrapAngle(next.rotationRoll + 180.0F - this.startRoll);
            if (alternateYaw * alternateYaw + alternatePitch * alternatePitch + alternateRoll * alternateRoll
                    < dy * dy + dp * dp + dr * dr) {
                dy = alternateYaw;
                dp = alternatePitch;
                dr = alternateRoll;
            }
            this.targetYaw = this.startYaw + dy;
            this.targetPitch = this.startPitch + dp;
            this.targetRoll = this.startRoll + dr;
        }
    }
}
