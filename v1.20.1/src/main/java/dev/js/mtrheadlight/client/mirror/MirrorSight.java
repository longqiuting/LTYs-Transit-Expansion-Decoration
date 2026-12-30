// 镜面视线可达性（DDA）：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorSight。
// 判断从相机眼位到镜面上若干采样点（面中心 + 四角向中心收 15%，一组面最多采样 12 个）的连线是否被实心
// 方块挡住；「实心」判定换成原版 BlockState#isOpaqueFullCube（镜子方块本身是薄片，不会挡自己）。
// 只在客户端渲染线程用，无 GL 调用。
package dev.js.mtrheadlight.client.mirror;

import java.util.List;

final class MirrorSight {

    /** DDA 最大步数：超出即认为没被挡住（SMP 同样用 512）。 */
    private static final int MAX_STEPS = 512;

    private MirrorSight() {
    }

    interface Solid {
        boolean at(int x, int y, int z);
    }

    /** 组内任意一个面有视线可达的采样点就返回 true。 */
    static boolean any(List<MirrorSurface> faces, double eyeX, double eyeY, double eyeZ, Solid solid) {
        double[] corners = new double[12];
        int step = Math.max(1, faces.size() / 12);
        for (int i = 0; i < faces.size(); i += step) {
            MirrorSurface face = faces.get(i);
            face.writeCorners(corners);
            double nx = (double) face.nx * 0.02;
            double ny = (double) face.ny * 0.02;
            double nz = (double) face.nz * 0.02;
            if (reaches(eyeX, eyeY, eyeZ, face.cx + nx, face.cy + ny, face.cz + nz, solid)) {
                return true;
            }
            for (int corner = 0; corner < 12; corner += 3) {
                double x = corners[corner] + (face.cx - corners[corner]) * 0.15 + nx;
                double y = corners[corner + 1] + (face.cy - corners[corner + 1]) * 0.15 + ny;
                double z = corners[corner + 2] + (face.cz - corners[corner + 2]) * 0.15 + nz;
                if (reaches(eyeX, eyeY, eyeZ, x, y, z, solid)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 从 (fromX,fromY,fromZ) 走到 (toX,toY,toZ)，中途踩到实心方块就返回 false。
     * 起点格不检查（相机可以贴墙/在方块里）；到达终点格即算畅通。
     */
    static boolean reaches(double fromX, double fromY, double fromZ, double toX, double toY, double toZ, Solid solid) {
        int x = (int) Math.floor(fromX);
        int y = (int) Math.floor(fromY);
        int z = (int) Math.floor(fromZ);
        int endX = (int) Math.floor(toX);
        int endY = (int) Math.floor(toY);
        int endZ = (int) Math.floor(toZ);
        double dx = toX - fromX;
        double dy = toY - fromY;
        double dz = toZ - fromZ;
        int stepX = dx > 0.0 ? 1 : -1;
        int stepY = dy > 0.0 ? 1 : -1;
        int stepZ = dz > 0.0 ? 1 : -1;
        double nextX = dx == 0.0 ? Double.MAX_VALUE : ((dx > 0.0 ? x + 1 : x) - fromX) / dx;
        double nextY = dy == 0.0 ? Double.MAX_VALUE : ((dy > 0.0 ? y + 1 : y) - fromY) / dy;
        double nextZ = dz == 0.0 ? Double.MAX_VALUE : ((dz > 0.0 ? z + 1 : z) - fromZ) / dz;
        double deltaX = dx == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
        double deltaY = dy == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
        double deltaZ = dz == 0.0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
        for (int guard = 0; guard < MAX_STEPS && (x != endX || y != endY || z != endZ); guard++) {
            double entered;
            if (nextX <= nextY && nextX <= nextZ) {
                entered = nextX;
                x += stepX;
                nextX += deltaX;
            } else if (nextY <= nextZ) {
                entered = nextY;
                y += stepY;
                nextY += deltaY;
            } else {
                entered = nextZ;
                z += stepZ;
                nextZ += deltaZ;
            }
            if (entered > 1.0) {
                return true;
            }
            if (solid.at(x, y, z)) {
                return false;
            }
        }
        return true;
    }
}
