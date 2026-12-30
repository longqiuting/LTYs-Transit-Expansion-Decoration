// 镜面平面：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorPlane。
// 平面由一点 + 单位法线表示（只取行/列无关的标量形式），提供带符号距离、镜像点、镜像方向。
package dev.js.mtrheadlight.client.mirror;

final class MirrorPlane {

    private final double x;
    private final double y;
    private final double z;
    private final double nx;
    private final double ny;
    private final double nz;

    MirrorPlane(double x, double y, double z, double nx, double ny, double nz) {
        requireFinite(x, y, z, nx, ny, nz);
        double length = Math.hypot(Math.hypot(nx, ny), nz);
        if (!Double.isFinite(length) || length < 1.0E-12) {
            throw new IllegalArgumentException("Mirror normal must have a finite, nonzero length");
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.nx = nx / length;
        this.ny = ny / length;
        this.nz = nz / length;
    }

    /** 点 (px,py,pz) 在镜面正面一侧的带符号距离（>0 = 能照出倒影的一侧）。 */
    double signedDistance(double px, double py, double pz) {
        requireFinite(px, py, pz);
        return (px - this.x) * this.nx + (py - this.y) * this.ny + (pz - this.z) * this.nz;
    }

    /** 点关于镜面的镜像点。 */
    double[] reflectPoint(double px, double py, double pz) {
        requireFinite(px, py, pz);
        double[] v = ReflectionTransform.reflectVector(px - this.x, py - this.y, pz - this.z, this.nx, this.ny, this.nz);
        return new double[]{v[0] + this.x, v[1] + this.y, v[2] + this.z};
    }

    /** 方向关于镜面的镜像方向（不带平移）。 */
    double[] reflectDirection(double dx, double dy, double dz) {
        requireFinite(dx, dy, dz);
        return ReflectionTransform.reflectVector(dx, dy, dz, this.nx, this.ny, this.nz);
    }

    boolean isFrontFacing(double px, double py, double pz, double epsilon) {
        requireFinite(epsilon);
        if (epsilon < 0.0) {
            throw new IllegalArgumentException("Tolerance cannot be negative");
        }
        return this.signedDistance(px, py, pz) > epsilon;
    }

    private static void requireFinite(double... values) {
        for (double value : values) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("Coordinates must be finite");
            }
        }
    }
}
