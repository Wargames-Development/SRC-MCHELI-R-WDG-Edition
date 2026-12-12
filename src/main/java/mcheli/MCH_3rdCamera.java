package mcheli;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_BoundingBox;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.vector.Quaternion;
import mcheli.wrapper.W_Reflection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

@SideOnly(Side.CLIENT)
public class MCH_3rdCamera extends EntityLivingBase {

    private static final float VANILLA_EYE_OFFSET = 1.62F;
    private static final double ROTATION_HALF_LIFE = 0.025D;
    private static final long COCKPIT_EXIT_NANOS = 380_000_000L;
    private static final double HARD_SNAP_DISTANCE_SQ = 64.0D * 64.0D;
    public final MCH_EntityAircraft entity;

    private final Quaternion orientation = new Quaternion();
    private final Quaternion target = new Quaternion();
    private final Quaternion vehicleRotation = new Quaternion();
    private final double pivotHeight;
    private final double pivotLength;
    private double aircraftX;
    private double aircraftY;
    private double aircraftZ;
    private double pivotX;
    private double pivotY;
    private double pivotZ;
    private long lastFrameNanos;
    private long cockpitExitStart;
    private Vec3 cockpitOffset;
    private EntityLivingBase cockpitView;
    private long cockpitReturnStart;
    private Vec3 chaseEyeOffset;
    private final Quaternion chaseOrientation = new Quaternion();
    private boolean framePending;
    private boolean frontView;
    private EntityRenderer frameRenderer;
    private float previousDistance;
    private float currentDistance;
    private float originalRoll;

    public MCH_3rdCamera(World world, MCH_EntityAircraft aircraft, EntityPlayer player) {
        this(world, aircraft, player, null, 1.0F);
    }

    MCH_3rdCamera(World world, MCH_EntityAircraft aircraft, EntityPlayer player, EntityLivingBase entryView, float partialTicks) {
        super(world);
        entity = aircraft;
        cockpitView = entryView == null ? player : entryView;
        Bounds bounds = new Bounds(aircraft);
        pivotHeight = bounds.top + Math.min(3.0D, bounds.span() * 0.10D);
        pivotLength = (bounds.front + bounds.back) * 0.5D;
        setSize(0.0F, 0.0F);
        // With this offset, vanilla places the eye at the entity origin.
        yOffset = VANILLA_EYE_OFFSET;
        updatePivot(partialTicks);
        if (entryView == null) {
            publishPosition(pivotX, pivotY + VANILLA_EYE_OFFSET, pivotZ);
        } else {
            double viewX = interpolatePosition(entryView.prevPosX, entryView.posX, partialTicks);
            double viewY = interpolatePosition(entryView.prevPosY, entryView.posY, partialTicks) - entryView.yOffset;
            double viewZ = interpolatePosition(entryView.prevPosZ, entryView.posZ, partialTicks);
            // Retain the first-person eye relative to the moving aircraft.
            cockpitOffset = Vec3.createVectorHelper(viewX - aircraftX, viewY - aircraftY, viewZ - aircraftZ);
            publishPosition(viewX, viewY + VANILLA_EYE_OFFSET, viewZ);
        }
        prevRotationYaw = rotationYaw = player.rotationYaw;
        prevRotationPitch = rotationPitch = cameraPitch(player, cockpitOffset == null ? 1.0F : 0.0F);
        setOrientation(orientation, rotationYaw, rotationPitch, 0.0F);
    }

    public void beginRenderFrame() {
        framePending = true;
    }

    EntityLivingBase getCockpitView() {
        return cockpitView;
    }

    boolean isReturningToCockpit() {
        return cockpitReturnStart != 0L;
    }

    boolean returnToCockpit(EntityLivingBase view) {
        if (lastFrameNanos == 0L) return false;

        cockpitView = view;
        long now = System.nanoTime();
        if (!isReturningToCockpit()) {
            cockpitReturnStart = now;
            chaseEyeOffset = Vec3.createVectorHelper(posX - aircraftX, posY - aircraftY, posZ - aircraftZ);
            chaseOrientation.set(orientation.x, orientation.y, orientation.z, orientation.w);
        }
        return cockpitExitBlend(now - cockpitReturnStart) < 1.0F;
    }

    public void endRenderFrame() {
        framePending = false;
        if (frameRenderer != null) {
            W_Reflection.setRenderThirdPersonDistances(frameRenderer, previousDistance, currentDistance);
            W_Reflection.setCameraRoll(originalRoll);
            frameRenderer = null;
        }
    }

    @Override
    public MovingObjectPosition rayTrace(double reach, float partialTicks) {
        // World rendering picks after vanilla mouse-look and before it samples the view entity.
        if (framePending) {
            framePending = false;
            updateRenderPose(Minecraft.getMinecraft(), partialTicks);
        }
        return super.rayTrace(reach, partialTicks);
    }

    @Override
    public Vec3 getPosition(float partialTicks) {
        // Vanilla's block and entity picking must originate at the vehicle pivot.
        return Vec3.createVectorHelper(pivotX, pivotY, pivotZ);
    }

    @Override
    public Vec3 getLookVec() {
        return forward(orientation, frontView);
    }

    private void updateRenderPose(Minecraft mc, float partialTicks) {
        updatePivot(partialTicks);
        boolean returning = isReturningToCockpit();
        frontView = !returning && mc.gameSettings.thirdPersonView == 2;
        if (frontView) cockpitOffset = null;
        originalRoll = W_Reflection.getPrevCameraRoll();

        long now = System.nanoTime();
        float pullback = returning ? 0.0F : cockpitExitProgress(now);
        float returnBlend = returning ? cockpitExitBlend(now - cockpitReturnStart) : 0.0F;
        if (returning) {
            setOrientation(target, cockpitView.rotationYaw, cockpitView.rotationPitch, originalRoll);
            orientation.set(chaseOrientation.x, chaseOrientation.y, chaseOrientation.z, chaseOrientation.w);
            interpolate(orientation, target, returnBlend);
        } else {
            setOrientation(target, mc.thePlayer.rotationYaw, cameraPitch(mc.thePlayer, pullback), originalRoll);
            double seconds = lastFrameNanos == 0L ? 0.0D : (now - lastFrameNanos) * 1.0e-9D;
            float blend = lastFrameNanos == 0L || seconds > 0.25D
                ? 1.0F : (float) (1.0D - Math.pow(0.5D, seconds / ROTATION_HALF_LIFE));
            interpolate(orientation, target, blend);
            lastFrameNanos = now;
        }

        Vec3 look = forward(orientation, false);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.xCoord, look.zCoord));
        rotationYaw += MathHelper.wrapAngleTo180_float(yaw - rotationYaw);
        prevRotationYaw = rotationYaw;
        prevRotationPitch = rotationPitch = (float) Math.toDegrees(Math.asin(
            Math.max(-1.0D, Math.min(1.0D, -look.yCoord))));
        float roll = (float) Math.toDegrees(Math.atan2(
            2.0D * (orientation.x * orientation.y + orientation.z * orientation.w),
            1.0D - 2.0D * (orientation.x * orientation.x + orientation.z * orientation.z)));

        EntityRenderer renderer = mc.entityRenderer;
        previousDistance = W_Reflection.getPreviousThirdPersonDistance(renderer);
        currentDistance = W_Reflection.getThirdPersonDistance();
        double distance = previousDistance + (currentDistance - previousDistance) * partialTicks;
        Vec3 backward = forward(orientation, !frontView);
        Vec3 eye;
        if (returning) {
            double remaining = 1.0D - returnBlend;
            double viewX = interpolatePosition(cockpitView.prevPosX, cockpitView.posX, partialTicks);
            double viewY = interpolatePosition(cockpitView.prevPosY, cockpitView.posY, partialTicks)
                - cockpitView.yOffset + VANILLA_EYE_OFFSET;
            double viewZ = interpolatePosition(cockpitView.prevPosZ, cockpitView.posZ, partialTicks);
            eye = Vec3.createVectorHelper((aircraftX + chaseEyeOffset.xCoord) * remaining + viewX * returnBlend,
                (aircraftY + chaseEyeOffset.yCoord) * remaining + viewY * returnBlend,
                (aircraftZ + chaseEyeOffset.zCoord) * remaining + viewZ * returnBlend);
            pivotX = eye.xCoord;
            pivotY = eye.yCoord - VANILLA_EYE_OFFSET;
            pivotZ = eye.zCoord;
        } else if (cockpitOffset == null) {
            eye = clipEye(backward, distance, pivotX, pivotY, pivotZ);
        } else {
            double remaining = 1.0D - pullback;
            eye = clipEye(backward, distance * pullback,
                pivotX * pullback + (aircraftX + cockpitOffset.xCoord) * remaining,
                pivotY * pullback + (aircraftY + cockpitOffset.yCoord) * remaining,
                pivotZ * pullback + (aircraftZ + cockpitOffset.zCoord) * remaining);
        }
        publishPosition(eye.xCoord, eye.yCoord, eye.zCoord);

        // DH and waypoint renderers get the same eye through the usual vanilla render origin.
        // The chase distance is already in that origin, so disable vanilla's second setback.
        frameRenderer = renderer;
        W_Reflection.setRenderThirdPersonDistances(renderer, 0.0F, 0.0F);
        W_Reflection.setCameraRoll(roll);
    }

    private static double interpolatePosition(double previous, double current, float partialTicks) {
        return previous + (current - previous) * partialTicks;
    }

    private void updatePivot(float partialTicks) {
        setOrientation(vehicleRotation, entity.prevRotationYaw, entity.prevRotationPitch, entity.prevRotationRoll);
        setOrientation(target, entity.getRotYaw(), entity.getRotPitch(), entity.getRotRoll());
        interpolate(vehicleRotation, target, partialTicks);

        double dx = entity.posX - entity.lastTickPosX;
        double dy = entity.posY - entity.lastTickPosY;
        double dz = entity.posZ - entity.lastTickPosZ;
        float positionFraction = dx * dx + dy * dy + dz * dz > HARD_SNAP_DISTANCE_SQ ? 1.0F : partialTicks;
        double x = vehicleRotation.x, y = vehicleRotation.y, z = vehicleRotation.z, w = vehicleRotation.w;
        aircraftX = entity.lastTickPosX + dx * positionFraction;
        aircraftY = entity.lastTickPosY + dy * positionFraction;
        aircraftZ = entity.lastTickPosZ + dz * positionFraction;
        pivotX = aircraftX + 2.0D * (x * y - z * w) * pivotHeight + 2.0D * (x * z + y * w) * pivotLength;
        pivotY = aircraftY + (1.0D - 2.0D * (x * x + z * z)) * pivotHeight + 2.0D * (y * z - x * w) * pivotLength;
        pivotZ = aircraftZ + 2.0D * (y * z + x * w) * pivotHeight + (1.0D - 2.0D * (x * x + y * y)) * pivotLength;
    }

    private float cockpitExitProgress(long now) {
        if (cockpitOffset == null) return 1.0F;
        if (cockpitExitStart == 0L) cockpitExitStart = now;
        float blend = cockpitExitBlend(now - cockpitExitStart);
        if (blend == 1.0F) cockpitOffset = null;
        return blend;
    }

    static float cockpitExitBlend(long elapsedNanos) {
        float fraction = MathHelper.clamp_float((float) elapsedNanos / COCKPIT_EXIT_NANOS, 0.0F, 1.0F);
        return fraction * fraction * (3.0F - 2.0F * fraction);
    }

    private Vec3 clipEye(Vec3 backward, double distance, double anchorX, double anchorY, double anchorZ) {
        double eyeY = anchorY + VANILLA_EYE_OFFSET;
        if (distance <= 0.0D) return Vec3.createVectorHelper(anchorX, eyeY, anchorZ);
        double clippedDistance = distance;
        for (int corner = 0; corner < 8; ++corner) {
            double x = anchorX + ((corner & 1) == 0 ? -0.1D : 0.1D);
            double y = eyeY + ((corner & 2) == 0 ? -0.1D : 0.1D);
            double z = anchorZ + ((corner & 4) == 0 ? -0.1D : 0.1D);
            MovingObjectPosition hit = worldObj.rayTraceBlocks(Vec3.createVectorHelper(x, y, z),
                Vec3.createVectorHelper(x + backward.xCoord * distance, y + backward.yCoord * distance,
                    z + backward.zCoord * distance));
            if (hit != null) {
                double hitDistance = (hit.hitVec.xCoord - x) * backward.xCoord
                    + (hit.hitVec.yCoord - y) * backward.yCoord + (hit.hitVec.zCoord - z) * backward.zCoord;
                clippedDistance = Math.min(clippedDistance, Math.max(0.0D, hitDistance - 0.05D));
            }
        }
        return Vec3.createVectorHelper(anchorX + backward.xCoord * clippedDistance,
            eyeY + backward.yCoord * clippedDistance, anchorZ + backward.zCoord * clippedDistance);
    }

    private void publishPosition(double x, double y, double z) {
        prevPosX = lastTickPosX = posX = x;
        prevPosY = lastTickPosY = posY = y;
        prevPosZ = lastTickPosZ = posZ = z;
        boundingBox.setBounds(pivotX, pivotY, pivotZ, pivotX, pivotY, pivotZ);
    }

    private static void setOrientation(Quaternion result, float yaw, float pitch, float roll) {
        double halfYaw = Math.toRadians(-yaw) * 0.5D;
        double halfPitch = Math.toRadians(pitch) * 0.5D;
        double halfRoll = Math.toRadians(roll) * 0.5D;
        double cy = Math.cos(halfYaw), sy = Math.sin(halfYaw);
        double cp = Math.cos(halfPitch), sp = Math.sin(halfPitch);
        double cr = Math.cos(halfRoll), sr = Math.sin(halfRoll);
        result.set((float) (cy * sp * cr + sy * cp * sr), (float) (sy * cp * cr - cy * sp * sr),
            (float) (cy * cp * sr - sy * sp * cr), (float) (cy * cp * cr + sy * sp * sr));
    }

    private static void interpolate(Quaternion from, Quaternion to, float fraction) {
        // q and -q encode the same orientation. Keep the interpolation on the shorter arc.
        float signedFraction = Quaternion.dot(from, to) < 0.0F ? -fraction : fraction;
        float remaining = 1.0F - fraction;
        from.set(from.x * remaining + to.x * signedFraction, from.y * remaining + to.y * signedFraction,
            from.z * remaining + to.z * signedFraction, from.w * remaining + to.w * signedFraction);
        Quaternion.normalise(from, from);
    }

    private static Vec3 forward(Quaternion rotation, boolean front) {
        double x = rotation.x, y = rotation.y, z = rotation.z, w = rotation.w;
        double sign = front ? -1.0D : 1.0D;
        return Vec3.createVectorHelper(sign * 2.0D * (x * z + y * w), sign * 2.0D * (y * z - x * w),
            sign * (1.0D - 2.0D * (x * x + y * y)));
    }

    private float cameraPitch(EntityPlayer player, float pullback) {
        float chaseTilt = entity.hasGroundTurret() ? 0.0F : 2.0F * pullback;
        return MathHelper.clamp_float(player.rotationPitch + chaseTilt, -89.9F, 89.9F);
    }

    static float defaultDistance(MCH_EntityAircraft aircraft) {
        return MathHelper.clamp_float((float) (3.0D + new Bounds(aircraft).span() * 0.85D), 4.0F, 80.0F);
    }

    private static final class Bounds {
        double left, right, back, front, top;

        Bounds(MCH_EntityAircraft aircraft) {
            right = front = aircraft.width * 0.5D;
            left = back = -right;
            top = aircraft.height;
            if (aircraft.getAcInfo() == null) return;
            for (Object value : aircraft.getAcInfo().extraBoundingBox) {
                MCH_BoundingBox box = (MCH_BoundingBox) value;
                left = Math.min(left, box.offsetX - box.halfWidth);
                right = Math.max(right, box.offsetX + box.halfWidth);
                back = Math.min(back, box.offsetZ - box.halfDepth);
                front = Math.max(front, box.offsetZ + box.halfDepth);
                top = Math.max(top, box.offsetY + box.halfHeight);
            }
        }

        double span() {
            return Math.max(top, Math.max(right - left, front - back));
        }
    }
    @Override
    public ItemStack getHeldItem() {
        return null;
    }

    @Override
    public ItemStack getEquipmentInSlot(int p_71124_1_) {
        return null;
    }

    @Override
    public void setCurrentItemOrArmor(int slotIn, ItemStack itemStackIn) {
    }

    @Override
    public ItemStack[] getLastActiveItems() {
        return null;
    }
}
