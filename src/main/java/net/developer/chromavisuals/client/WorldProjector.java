package net.developer.chromavisuals.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.joml.Vector3fc;

/**
 * Проекция точек мира на экран (в GUI-координатах) по реальной камере: учитывает третье лицо,
 * зум, эффекты FOV и Free Look. Используется HUD-элементами, привязанными к объектам в мире.
 */
public final class WorldProjector {

    private static double camX;
    private static double camY;
    private static double camZ;
    private static double fx;
    private static double fy;
    private static double fz;
    private static double ux;
    private static double uy;
    private static double uz;
    private static double rx;
    private static double ry;
    private static double rz;
    private static double focal;
    private static int halfW;
    private static int halfH;

    private WorldProjector() {
    }

    /** Подготавливает проекцию на текущий кадр. false - камера ещё не готова. */
    public static boolean begin(Minecraft mc) {
        Camera camera = mc.gameRenderer.getMainCamera();

        if (!camera.isInitialized()) {
            return false;
        }

        camX = camera.position().x;
        camY = camera.position().y;
        camZ = camera.position().z;

        Vector3fc forward = camera.forwardVector();
        Vector3fc up = camera.upVector();
        Vector3fc left = camera.leftVector();
        fx = forward.x();
        fy = forward.y();
        fz = forward.z();
        ux = up.x();
        uy = up.y();
        uz = up.z();
        rx = -left.x();
        ry = -left.y();
        rz = -left.z();

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        halfW = screenW / 2;
        halfH = screenH / 2;

        double fov = camera.getFov() > 1.0f ? camera.getFov() : mc.options.fov().get();
        focal = (screenH / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
        return true;
    }

    /** Пикселей GUI на один блок мира на расстоянии depth (для масштаба объектов в мире). */
    public static double pixelsPerBlock(double depth) {
        return focal / Math.max(0.05, depth);
    }

    /**
     * Проецирует точку мира. В out[0], out[1] - координаты на экране, в out[2] - расстояние
     * до камеры вдоль взгляда. false - точка позади камеры.
     */
    public static boolean project(double x, double y, double z, double[] out) {
        double vx = x - camX;
        double vy = y - camY;
        double vz = z - camZ;

        double depth = vx * fx + vy * fy + vz * fz;

        if (depth < 0.05) {
            return false;
        }

        double right = vx * rx + vy * ry + vz * rz;
        double upward = vx * ux + vy * uy + vz * uz;

        out[0] = halfW + right / depth * focal;
        out[1] = halfH - upward / depth * focal;
        out[2] = depth;
        return true;
    }
}
