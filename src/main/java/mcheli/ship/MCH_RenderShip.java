package mcheli.ship;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mcheli.aircraft.MCH_AircraftInfo;
import mcheli.aircraft.MCH_EntityAircraft;
import mcheli.aircraft.MCH_RenderAircraft;
import mcheli.helicopter.MCH_HeliInfo;
import mcheli.helicopter.MCH_HeliInfoManager;
import mcheli.plane.MCP_PlaneInfo;
import mcheli.plane.MCP_PlaneInfoManager;
import mcheli.wrapper.W_Render;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@SideOnly(Side.CLIENT)
public class MCH_RenderShip extends MCH_RenderAircraft {
    @Override
    public void renderAircraft(MCH_EntityAircraft ship, double x, double y, double z,
                               float yaw, float pitch, float roll, float partialTicks) {
        if (ship.getAcInfo() == null) return;
        renderDebugHitBox(ship, x, y, z, yaw, pitch);
        renderDebugPilotSeat(ship, x, y, z, yaw, pitch, roll);
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(yaw, 0.0F, -1.0F, 0.0F);
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        bindTexture(ship.getAcInfo().getTexturePath(ship.getTextureName()), ship);
        renderBody(ship.getAcInfo().model);
        renderHangar((MCH_EntityShip) ship, partialTicks);
    }

    private final Map<MCH_EntityShip, Display> displays = new WeakHashMap<>();

    private static final class Display {
        final String value;
        final String[][] bays = new String[MCH_ShipHangar.CAPACITY][];
        int moving = -1, lift = -1;
        long start;
        boolean up;

        Display(String value) {
            this.value = value;
            String[] rows = value.split(";");
            if (!rows[0].isEmpty()) {
                String[] motion = rows[0].split(",");
                moving = Integer.parseInt(motion[0]);
                lift = Integer.parseInt(motion[1]);
                start = Long.parseLong(motion[2]);
                up = Boolean.parseBoolean(motion[3]);
            }
            for (int i = 1; i < rows.length; i++) {
                String[] fields = rows[i].split(",");
                bays[Integer.parseInt(fields[0])] = fields;
            }
        }
    }

    private static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private void renderHangar(MCH_EntityShip ship, float partialTicks) {
        MCH_ShipInfo info = ship.getShipInfo();
        if (info.lifts.isEmpty()) return;
        String value = ship.getDataWatcher().getWatchableObjectString(MCH_ShipHangar.DISPLAY);
        Display display = displays.get(ship);
        if (display == null || !value.equals(display.value)) {
            display = new Display(value);
            displays.put(ship, display);
        }
        double t = ((ship.worldObj.getTotalWorldTime() - display.start) + partialTicks) / MCH_ShipHangar.TRAVEL;
        if (display.up) t = 1 - t;
        double down = ease((t - 0.22) / 0.37) - ease((t - 0.77) / 0.23);
        // Roll up before the inboard move and close after the trailing wing clears the sill.
        double open = ease((t - 0.46) / 0.13) - ease((t - 0.71) / 0.06);
        for (int i = 0; i < info.lifts.size(); i++) {
            double top = info.deck.height(info.lifts.get(i).z);
            GL11.glPushMatrix();
            if (display.lift == i) GL11.glTranslated(0, down * (info.floor - top), 0);
            renderPart(null, info.model, "lift" + i);
            GL11.glPopMatrix();
            double raised = display.lift == i ? open : 0;
            if (raised < 1) {
                GL11.glPushMatrix();
                GL11.glTranslated(0, raised * top, 0);
                GL11.glScaled(1, 1 - raised, 1);
                renderPart(null, info.model, "liftDoor" + i);
                GL11.glPopMatrix();
            }
        }
        // The far-vehicle renderer may already have translated to the ship origin.
        Entity camera = Minecraft.getMinecraft().renderViewEntity;
        double cameraY = camera == null ? 0 : camera.posY - ship.posY;
        boolean interior = camera != null && cameraY > info.floor - 1 && cameraY < info.floor + 10
                && camera.getDistanceSqToEntity(ship) < 145 * 145;
        if (interior) {
            Vec3 eye = MCH_ShipDeck.local(camera, ship.posX, ship.posY, ship.posZ, ship.rotationYaw);
            interior = info.inside(eye.xCoord, eye.zCoord);
        }
        if (interior) renderPart(null, info.model, "hangar");
        else if (open > 0 && display.lift >= 0 && display.lift < info.lifts.size())
            renderPart(null, info.model, "liftWell" + display.lift);
        if (value.isEmpty()) return;
        for (int i = 0; i < info.bays.size(); i++) {
            String[] row = display.bays[i];
            if (row == null) continue;
            boolean onLift = i == display.moving && display.lift >= 0 && display.lift < info.lifts.size() && t < 0.77;
            // The loading door hides the move from the platform to the assigned bay.
            if (interior == onLift) continue;
            MCH_AircraftInfo ac = Boolean.parseBoolean(row[1]) ? MCP_PlaneInfoManager.get(row[2]) : MCH_HeliInfoManager.get(row[2]);
            if (ac == null || ac.model == null) continue;
            GL11.glPushMatrix();
            if (onLift) {
                MCH_ShipInfo.Lift lift = info.lifts.get(display.lift);
                double top = info.deck.height(lift.z);
                double x = lift.x + (lift.platform - lift.x) * ease(t / 0.22);
                x *= 1 - ease((t - 0.59) / 0.18);
                GL11.glTranslated(x, top + down * (info.floor - top) + 0.35, lift.z);
            } else {
                GL11.glTranslated(0, info.floor + 0.35, info.bays.get(i));
            }
            bindTexture(ac.getTexturePath(row[3]), ship);
            renderBody(ac.model);
            parts(ac, ac.landingGear);
            parts(ac, ac.canopyList);
            parts(ac, ac.hatchList);
            parts(ac, ac.partWeaponBay);
            if (ac instanceof MCP_PlaneInfo) {
                MCP_PlaneInfo plane = (MCP_PlaneInfo) ac;
                // Some pack aircraft use steering parts for their ailerons and tailplanes.
                parts(ac, plane.partSteeringWheel);
                parts(ac, plane.partThrottle);
                parts(ac, plane.nozzles);
                parts(ac, plane.wingList);
                parts(ac, plane.rotorList);
                for (Object rotor : plane.rotorList) parts(ac, ((MCP_PlaneInfo.Rotor) rotor).blades);
            } else if (ac instanceof MCH_HeliInfo) {
                for (Object entry : ((MCH_HeliInfo) ac).rotorList) {
                    MCH_HeliInfo.Rotor r = (MCH_HeliInfo.Rotor) entry;
                    for (int blade = 0; blade < r.bladeNum; blade++) {
                        GL11.glPushMatrix();
                        GL11.glTranslated(r.pos.xCoord, r.pos.yCoord, r.pos.zCoord);
                        GL11.glRotatef(blade * r.bladeRot, (float) r.rot.xCoord, (float) r.rot.yCoord, (float) r.rot.zCoord);
                        if (!r.oldRenderMethod) GL11.glTranslated(-r.pos.xCoord, -r.pos.yCoord, -r.pos.zCoord);
                        renderPart(r.model, ac.model, r.modelName);
                        GL11.glPopMatrix();
                    }
                }
            }
            GL11.glPopMatrix();
        }
        bindTexture(info.getTexturePath(ship.getTextureName()), ship);
    }

    private static void parts(MCH_AircraftInfo info, List<?> parts) {
        for (Object entry : parts) {
            MCH_AircraftInfo.DrawnPart part = (MCH_AircraftInfo.DrawnPart) entry;
            renderPart(part.model, info.model, part.modelName);
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return W_Render.TEX_DEFAULT;
    }
}
