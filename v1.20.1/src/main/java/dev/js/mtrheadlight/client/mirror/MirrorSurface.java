// 镜面几何单元：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorSurface。
//
// 一个 MirrorSurface 表示「方块 pos 的一个面」（SMP 还支持子面 a0..a1/b0..b1，这里只用整面）。
// 关键语义（SMP 原样，别改）：
//   - 面中心 (cx,cy,cz) = 方块中心 + 法线 * (0.5 - depth) + 子面偏移；
//   - writeCorners() 在「0.5 - depth + 0.001」处写合成四边形（比镜面本身再向前 0.001 格，避开和
//     玻璃面同深度打架）；平面点 (px,py,pz) 非 flattened 时 = 面中心；
//   - planeKey = "法线x:法线y:法线z:round(16 * n·p)"：同一面墙上所有镜子共用同一个 key，
//     镜面分组（整面镜墙共用一次捕获）和倒影合成层跳过都靠它。
package dev.js.mtrheadlight.client.mirror;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

final class MirrorSurface implements MirrorGeometry {

    /** 玻璃正面离方块背面的距离：模型 mirror_*.json 里玻璃元素 0..0.5（16 像素制）。 */
    static final double GLASS_SURFACE = 0.5 / 16.0;
    /**
     * 合成四边形（倒影层）离方块背面的距离：玻璃正面之后 0.02 模型像素。玻璃在 0.5/16 格处挡在前面
     * （cutout 只写边框深度，中心 alpha=0 被丢弃不写深度），倒影从玻璃后面透出来；玻璃边框、磨制
     * 安山岩边框（1/16 格）都压在倒影前面。留 0.02px 而不是 0.01px：28 格处 24 位深度的分辨率约
     * 0.008px，0.01px 会在远处和玻璃边框打架。
     */
    static final double REFLECTION_QUAD_DEPTH = (0.5 - 0.02) / 16.0;
    /**
     * 传给 MirrorSurface 的 depth 参数：SMP 的 writeCorners 把四边形放在「0.5 - depth + 0.001」处，
     * 取 0.971 让四边形正好落在 {@link #REFLECTION_QUAD_DEPTH}（0.030 格），镜面平面落在玻璃正面
     * 之后 0.00225 格（0.029 格，对倒影位置的影响约 0.0045 格，肉眼不可见）。
     */
    static final double MIRROR_DEPTH = 1.0 - REFLECTION_QUAD_DEPTH + 0.001;

    public final int x;
    public final int y;
    public final int z;
    public final int nx;
    public final int ny;
    public final int nz;
    public final double cx;
    public final double cy;
    public final double cz;
    public final double a0;
    public final double b0;
    public final double a1;
    public final double b1;
    public final double depth;
    public final boolean whole;
    public final double px;
    public final double py;
    public final double pz;
    public final boolean flattened;
    private final String planeKey;

    MirrorSurface(int x, int y, int z, int nx, int ny, int nz) {
        this(x, y, z, nx, ny, nz, 0.0, 0.0, 1.0, 1.0, 0.0);
    }

    MirrorSurface(int x, int y, int z, int nx, int ny, int nz, double a0, double b0, double a1, double b1, double depth) {
        this(x, y, z, nx, ny, nz, a0, b0, a1, b1, depth, false);
    }

    private MirrorSurface(int x, int y, int z, int nx, int ny, int nz, double a0, double b0, double a1, double b1,
                          double depth, boolean flattened) {
        if (Math.abs(nx) + Math.abs(ny) + Math.abs(nz) != 1) {
            throw new IllegalArgumentException("Expected a cube-face normal");
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.a0 = a0;
        this.b0 = b0;
        this.a1 = a1;
        this.b1 = b1;
        this.depth = depth;
        this.whole = a0 == 0.0 && b0 == 0.0 && a1 == 1.0 && b1 == 1.0 && depth == 0.0;
        double[] u = axis(nx, ny, nz, true);
        double[] v = axis(nx, ny, nz, false);
        double a = a0 + a1 - 1.0;
        double b = b0 + b1 - 1.0;
        double out = 0.5 - depth;
        this.cx = (double) x + 0.5 + (double) nx * out + a * u[0] + b * v[0];
        this.cy = (double) y + 0.5 + (double) ny * out + a * u[1] + b * v[1];
        this.cz = (double) z + 0.5 + (double) nz * out + a * u[2] + b * v[2];
        this.flattened = flattened;
        double behind = flattened ? depth : 0.0;
        this.px = this.cx + (double) nx * behind;
        this.py = this.cy + (double) ny * behind;
        this.pz = this.cz + (double) nz * behind;
        this.planeKey = nx + ":" + ny + ":" + nz + ":"
                + Math.round(((double) nx * this.px + (double) ny * this.py + (double) nz * this.pz) * 16.0);
    }

    /**
     * LTED 的平面镜子方块（mtrlte:mirror）：玻璃在方块背面起 {@link #GLASS_SURFACE} 格处、正面朝 facing。
     * 六向都支持（四面墙 + UP 贴地面 / DOWN 贴天花板）——深度一律按「离背面法线距离」算：
     * depth = {@link #MIRROR_DEPTH} 时平面落在背面往里 0.029 格（玻璃正面之后 0.02 模型像素），
     * 水平四向与原来逐位相同，UP/DOWN 只是把同一偏移沿 ±Y 套用。
     */
    static MirrorSurface of(BlockPos pos, Direction facing) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        int nx = facing.getOffsetX();
        int ny = facing.getOffsetY();
        int nz = facing.getOffsetZ();
        return new MirrorSurface(x, y, z, nx, ny, nz, 0.0, 0.0, 1.0, 1.0, MIRROR_DEPTH);
    }

    /**
     * LTED 的满方块六面镜（mtrlte:mirror_full）：depth=0.0、whole=true，平面就在方块表面，
     * 合成四边形按 SMP 约定落在表面外 0.001 格（writeCorners 的 0.5 - depth + 0.001）。
     * 六向法线都可以（上/下/东南西北）。
     */
    static MirrorSurface ofFullFace(BlockPos pos, Direction direction) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        return switch (direction) {
            case DOWN -> new MirrorSurface(x, y, z, 0, -1, 0);
            case UP -> new MirrorSurface(x, y, z, 0, 1, 0);
            case NORTH -> new MirrorSurface(x, y, z, 0, 0, -1);
            case SOUTH -> new MirrorSurface(x, y, z, 0, 0, 1);
            case WEST -> new MirrorSurface(x, y, z, -1, 0, 0);
            case EAST -> new MirrorSurface(x, y, z, 1, 0, 0);
        };
    }

    MirrorSurface flattened() {
        return new MirrorSurface(this.x, this.y, this.z, this.nx, this.ny, this.nz,
                this.a0, this.b0, this.a1, this.b1, this.depth, true);
    }

    static double[] axis(int nx, int ny, int nz, boolean first) {
        if (first) {
            return new double[]{ny == 0 ? (double) (-nz) * 0.5 : 0.5, 0.0, ny == 0 ? (double) nx * 0.5 : 0.0};
        }
        return new double[]{0.0, ny == 0 ? 0.5 : 0.0, (double) ny * 0.5};
    }

    static double[] across(int nx, int ny, int nz, boolean right) {
        if (right) {
            return new double[]{ny == 0 ? (double) nz : (double) ny, 0.0, ny == 0 ? (double) (-nx) : 0.0};
        }
        return new double[]{0.0, ny == 0 ? 1.0 : 0.0, ny == 0 ? 0.0 : -1.0};
    }

    /** 把本面在「右/上」两个轴上的范围并进 extent（minRight,minUp,maxRight,maxUp）。 */
    void extend(double[] extent) {
        double[] right = across(this.nx, this.ny, this.nz, true);
        double[] up = across(this.nx, this.ny, this.nz, false);
        double[] c = new double[12];
        this.writeCorners(c);
        for (int i = 0; i < 12; i += 3) {
            double a = c[i] * right[0] + c[i + 1] * right[1] + c[i + 2] * right[2];
            double b = c[i] * up[0] + c[i + 1] * up[1] + c[i + 2] * up[2];
            extent[0] = Math.min(extent[0], a);
            extent[1] = Math.min(extent[1], b);
            extent[2] = Math.max(extent[2], a);
            extent[3] = Math.max(extent[3], b);
        }
    }

    MirrorPlane plane() {
        return new MirrorPlane(this.px, this.py, this.pz, this.nx, this.ny, this.nz);
    }

    String planeKey() {
        return this.planeKey;
    }

    /** 眼位是否在镜面正面一侧（留 epsilon 容差）。 */
    boolean frontFacing(double eyeX, double eyeY, double eyeZ, double epsilon) {
        return (eyeX - this.cx) * (double) this.nx + (eyeY - this.cy) * (double) this.ny
                + (eyeZ - this.cz) * (double) this.nz > epsilon;
    }

    @Override
    public double[][] corners() {
        double[] c = new double[12];
        this.writeCorners(c);
        return new double[][]{{c[0], c[1], c[2]}, {c[3], c[4], c[5]}, {c[6], c[7], c[8]}, {c[9], c[10], c[11]}};
    }

    private static void corner(double[] c, int i, double x, double y, double z) {
        int n = i * 3;
        c[n] = x;
        c[n + 1] = y;
        c[n + 2] = z;
    }

    @Override
    public void writeCorners(double[] out) {
        double[] u = axis(this.nx, this.ny, this.nz, true);
        double[] v = axis(this.nx, this.ny, this.nz, false);
        double fx = (double) this.x + 0.5 + (double) this.nx * (0.5 - this.depth + 0.001);
        double fy = (double) this.y + 0.5 + (double) this.ny * (0.5 - this.depth + 0.001);
        double fz = (double) this.z + 0.5 + (double) this.nz * (0.5 - this.depth + 0.001);
        double ua0 = 2.0 * this.a0 - 1.0;
        double ua1 = 2.0 * this.a1 - 1.0;
        double vb0 = 2.0 * this.b0 - 1.0;
        double vb1 = 2.0 * this.b1 - 1.0;
        corner(out, 0, fx + ua1 * u[0] + vb0 * v[0], fy + ua1 * u[1] + vb0 * v[1], fz + ua1 * u[2] + vb0 * v[2]);
        corner(out, 1, fx + ua0 * u[0] + vb0 * v[0], fy + ua0 * u[1] + vb0 * v[1], fz + ua0 * u[2] + vb0 * v[2]);
        corner(out, 2, fx + ua0 * u[0] + vb1 * v[0], fy + ua0 * u[1] + vb1 * v[1], fz + ua0 * u[2] + vb1 * v[2]);
        corner(out, 3, fx + ua1 * u[0] + vb1 * v[0], fy + ua1 * u[1] + vb1 * v[1], fz + ua1 * u[2] + vb1 * v[2]);
    }
}
