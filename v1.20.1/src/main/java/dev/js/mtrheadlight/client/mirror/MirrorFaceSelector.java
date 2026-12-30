// 镜面可见面选择：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorFaceSelector。
// 从候选面里挑出「在本帧相机视锥里、朝向相机、在距离范围内」的面（光栅化排序/距离判断与 SMP 一致：
// 面中心投到 NDC，|x| / |y| < w + 1.5 即认为在屏幕内，留 1.5 的余量照顾刚好看不到边缘的大镜面）。
package dev.js.mtrheadlight.client.mirror;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

final class MirrorFaceSelector {

    static final int MAX_VISIBLE_FACES = 16384;

    private MirrorFaceSelector() {
    }

    static List<MirrorSurface> select(List<MirrorSurface> candidates, float[] viewProjection,
                                      double eyeX, double eyeY, double eyeZ, int visibleLimit, double range,
                                      Predicate<MirrorSurface> isExposed) {
        if (visibleLimit < 0) {
            throw new IllegalArgumentException("Negative visible-face limit");
        }
        ArrayList<MirrorSurface> visible = new ArrayList<>();
        double rangeSq = range * range;
        for (MirrorSurface s : candidates) {
            if (visible.size() >= visibleLimit) {
                break;
            }
            double x = s.cx - eyeX;
            double y = s.cy - eyeY;
            double z = s.cz - eyeZ;
            if (x * x + y * y + z * z > rangeSq || !s.frontFacing(eyeX, eyeY, eyeZ, 0.025)) {
                continue;
            }
            double w = (double) viewProjection[3] * x + (double) viewProjection[7] * y
                    + (double) viewProjection[11] * z + (double) viewProjection[15];
            if (w <= 0.01) {
                continue;
            }
            double screenX = (double) viewProjection[0] * x + (double) viewProjection[4] * y
                    + (double) viewProjection[8] * z + (double) viewProjection[12];
            double screenY = (double) viewProjection[1] * x + (double) viewProjection[5] * y
                    + (double) viewProjection[9] * z + (double) viewProjection[13];
            if (Math.abs(screenX) >= w + 1.5 || Math.abs(screenY) >= w + 1.5 || !isExposed.test(s)) {
                continue;
            }
            visible.add(s);
        }
        return visible;
    }
}
