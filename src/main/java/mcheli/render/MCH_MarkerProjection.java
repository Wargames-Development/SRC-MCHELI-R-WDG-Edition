package mcheli.render;

import java.nio.FloatBuffer;
import net.minecraft.util.Vec3;

/** Camera-relative marker math; no camera policy or gameplay state. */
public final class MCH_MarkerProjection {
    private MCH_MarkerProjection() { }
    public static boolean eye(FloatBuffer m,double[] out) {
        double a=m.get(0),b=m.get(4),c=m.get(8),d=m.get(1),e=m.get(5),f=m.get(9),g=m.get(2),h=m.get(6),i=m.get(10);
        double det=a*(e*i-f*h)-b*(d*i-f*g)+c*(d*h-e*g);
        if(!Double.isFinite(det) || Math.abs(det)<1e-12) return false;
        double x=m.get(12),y=m.get(13),z=m.get(14);
        out[0]=-((e*i-f*h)*x+(c*h-b*i)*y+(b*f-c*e)*z)/det;
        out[1]=-((f*g-d*i)*x+(a*i-c*g)*y+(c*d-a*f)*z)/det;
        out[2]=-((d*h-e*g)*x+(b*g-a*h)*y+(a*e-b*d)*z)/det;
        return Double.isFinite(out[0]+out[1]+out[2]);
    }
    public static double scaled(double point,double eye,double scale) { return eye+(point-eye)*scale; }
    static double depth(FloatBuffer m,double x,double y,double z) { return -(m.get(2)*x+m.get(6)*y+m.get(10)*z+m.get(14)); }

    /** Returns the offset from screen center in half-viewport units, with positive Y down. */
    public static Vec3 screenOffset(FloatBuffer model, FloatBuffer projection, double x, double y, double z) {
        double viewX = transformRow(model, 0, x, y, z);
        double viewY = transformRow(model, 1, x, y, z);
        double viewZ = transformRow(model, 2, x, y, z);
        if (!(viewZ < 0.0D)) return null;
        return projectView(projection, viewX, viewY, viewZ);
    }

    static Vec3 screenDirection(FloatBuffer model, FloatBuffer projection, Vec3 direction) {
        double viewX = directionRow(model, 0, direction.xCoord, direction.yCoord, direction.zCoord);
        double viewY = directionRow(model, 1, direction.xCoord, direction.yCoord, direction.zCoord);
        double viewZ = directionRow(model, 2, direction.xCoord, direction.yCoord, direction.zCoord);
        // Keep off-axis barrels on their side of the screen when they turn past the camera plane.
        if (viewZ >= 0.0D && Math.hypot(viewX, viewY) < 0.001D) viewY = -1.0D;
        return projectView(projection, viewX, viewY, Math.min(-0.001D, viewZ));
    }

    private static Vec3 projectView(FloatBuffer projection, double viewX, double viewY, double viewZ) {
        double w = transformRow(projection, 3, viewX, viewY, viewZ);
        if (!(w > 0.0D)) return null;
        double screenX = transformRow(projection, 0, viewX, viewY, viewZ) / w;
        double screenY = -transformRow(projection, 1, viewX, viewY, viewZ) / w;
        return Double.isFinite(screenX) && Double.isFinite(screenY) ? Vec3.createVectorHelper(screenX, screenY, 0.0D) : null;
    }

    /** Projects a camera-centered angular radius in half-viewport units. */
    static Vec3 coneRadii(FloatBuffer projection, double halfAngleDegrees) {
        double perspective = Math.abs(projection.get(11));
        if (!(halfAngleDegrees > 0.0D) || !Double.isFinite(halfAngleDegrees) || !(perspective > 0.0D)) return null;
        // At 90 degrees the boundary reaches the camera plane and has no finite screen position.
        double slope = Math.tan(Math.toRadians(Math.min(89.99D, halfAngleDegrees))) / perspective;
        double x = Math.abs(projection.get(0)) * slope;
        double y = Math.abs(projection.get(5)) * slope;
        return x > 0 && y > 0 && Double.isFinite(x) && Double.isFinite(y) ? Vec3.createVectorHelper(x, y, 0.0D) : null;
    }

    private static double transformRow(FloatBuffer matrix, int row, double x, double y, double z) {
        return directionRow(matrix, row, x, y, z) + matrix.get(row + 12);
    }

    private static double directionRow(FloatBuffer matrix, int row, double x, double y, double z) {
        return matrix.get(row) * x + matrix.get(row + 4) * y + matrix.get(row + 8) * z;
    }
}
