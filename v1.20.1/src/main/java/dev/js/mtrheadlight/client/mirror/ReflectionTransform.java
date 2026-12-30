// 反射变换：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/ReflectionTransform。
// R = I - 2nnᵀ：把向量/矩阵按镜面法线做线性镜像（det = -1）。
package dev.js.mtrheadlight.client.mirror;

final class ReflectionTransform {

    private ReflectionTransform() {
    }

    static double[] reflectVector(double x, double y, double z, double nx, double ny, double nz) {
        double twiceNormalComponent = 2.0 * (nx * x + ny * y + nz * z);
        return new double[]{x - twiceNormalComponent * nx, y - twiceNormalComponent * ny, z - twiceNormalComponent * nz};
    }

    /** 4x4（列主序 float[16]）线性反射矩阵：把世界按镜面平面「对折」的线性部分。 */
    static float[] matrix(double nx, double ny, double nz) {
        float[] transform = new float[16];
        for (int axis = 0; axis < 3; axis++) {
            double[] basis = reflectVector(axis == 0 ? 1.0 : 0.0, axis == 1 ? 1.0 : 0.0, axis == 2 ? 1.0 : 0.0,
                    nx, ny, nz);
            for (int component = 0; component < 3; component++) {
                transform[4 * axis + component] = (float) basis[component];
            }
        }
        transform[15] = 1.0f;
        return transform;
    }
}
