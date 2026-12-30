// 矩阵工具：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorMatrices。
// 全部是列主序 float[16]（与 JOML Matrix4f.get(float[]) 一致），因为 SMP 的剪裁/斜近平面公式是按这套
// 下标写的：元素 (row, col) = m[col * 4 + row]。
package dev.js.mtrheadlight.client.mirror;

final class MirrorMatrices {

    private MirrorMatrices() {
    }

    static float[] multiply(float[] a, float[] b) {
        float[] c = new float[16];
        for (int col = 0; col < 4; col++) {
            for (int row = 0; row < 4; row++) {
                for (int k = 0; k < 4; k++) {
                    int n = col * 4 + row;
                    c[n] = c[n] + a[k * 4 + row] * b[col * 4 + k];
                }
            }
        }
        return c;
    }

    /** 矩阵 × 列向量 (x,y,z,w)，返回 4 个分量的 double。 */
    static double[] transform(float[] a, double x, double y, double z, double w) {
        return new double[]{
                (double) a[0] * x + (double) a[4] * y + (double) a[8] * z + (double) a[12] * w,
                (double) a[1] * x + (double) a[5] * y + (double) a[9] * z + (double) a[13] * w,
                (double) a[2] * x + (double) a[6] * y + (double) a[10] * z + (double) a[14] * w,
                (double) a[3] * x + (double) a[7] * y + (double) a[11] * z + (double) a[15] * w
        };
    }

    static float[] inverse(float[] matrix) {
        double[][] a = new double[4][8];
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 4; col++) {
                a[row][col] = matrix[col * 4 + row];
                a[row][col + 4] = row == col ? 1.0 : 0.0;
            }
        }
        for (int col = 0; col < 4; col++) {
            int pivot = col;
            for (int row = col + 1; row < 4; row++) {
                if (Math.abs(a[row][col]) > Math.abs(a[pivot][col])) {
                    pivot = row;
                }
            }
            if (Math.abs(a[pivot][col]) < 1.0E-12) {
                throw new IllegalArgumentException("Singular view/projection");
            }
            double[] swap = a[col];
            a[col] = a[pivot];
            a[pivot] = swap;
            double div = a[col][col];
            for (int k = 0; k < 8; k++) {
                a[col][k] /= div;
            }
            for (int row = 0; row < 4; row++) {
                if (row == col) {
                    continue;
                }
                double scale = a[row][col];
                for (int k = 0; k < 8; k++) {
                    a[row][k] -= scale * a[col][k];
                }
            }
        }
        float[] out = new float[16];
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 4; col++) {
                out[col * 4 + row] = (float) a[row][col + 4];
            }
        }
        return out;
    }

    static float[] oblique(float[] projection, float[] reflectedView, double nx, double ny, double nz,
                           double cx, double cy, double cz, boolean zeroToOne) {
        return oblique(projection, reflectedView, nx, ny, nz, cx, cy, cz, zeroToOne, false);
    }

    /**
     * 斜近平面投影（Lengyel 方法，SMP 原样）：把投影矩阵的近平面换成镜面平面，裁掉镜面背后的几何体。
     * (cx,cy,cz) 是镜面平面上的一点相对镜像眼位的偏移（surface.px - eye[0] …），
     * 返回的矩阵只有第三行（z 行）与输入不同；调用方只把第三行抄回原投影即可（x/y/w 行保持不变，
     * 所以镜面上点的屏幕 NDC 与主 pass 完全一致）。
     */
    static float[] oblique(float[] projection, float[] reflectedView, double nx, double ny, double nz,
                           double cx, double cy, double cz, boolean zeroToOne, boolean reversed) {
        float[] invView = inverse(reflectedView);
        double[] p = new double[]{nx, ny, nz, -(nx * cx + ny * cy + nz * cz) - 0.002};
        double[] eye = new double[4];
        for (int row = 0; row < 4; row++) {
            for (int k = 0; k < 4; k++) {
                eye[row] += (double) invView[row * 4 + k] * p[k];
            }
        }
        double far = reversed ? (double) (zeroToOne ? 0 : -1) : 1.0;
        double[] q = transform(inverse(projection), Math.signum(eye[0]), Math.signum(eye[1]), far, 1.0);
        double dot = eye[0] * q[0] + eye[1] * q[1] + eye[2] * q[2] + eye[3] * q[3];
        if (Math.abs(dot) < 1.0E-8) {
            return (float[]) projection.clone();
        }
        double scale = (double) (zeroToOne ? 1 : 2) / dot;
        float[] out = (float[]) projection.clone();
        for (int col = 0; col < 4; col++) {
            double w = projection[col * 4 + 3];
            out[col * 4 + 2] = (float) (reversed ? w - eye[col] * scale : eye[col] * scale - (zeroToOne ? 0.0 : w));
        }
        return out;
    }
}
