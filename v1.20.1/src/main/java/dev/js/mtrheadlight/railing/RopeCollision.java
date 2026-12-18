// 隔离栏绳索的形状算法（纯几何工具）：照抄方速 CellGeometry.outlineBoxes + PolygonClip 的
// 精确多边形裁切流程：绳索曲线（直线 + 下垂抛物线）每段在 xz 平面是一个定向矩形 footprint
// （宽 = 段水平长度两端各扩半厚，厚 = 方速门扇 depth 0.0625），y 区间 = 段高度 ± 0.6/16。
// 对路径经过的每个方块格，把 footprint 裁到该格 [0,1]² 的局部多边形，再做与方速完全一致的：
//   1) 按高度分层的 32×32 子格：PolygonClip.clip2(多边形, x/32,z/32,(x+1)/32,(z+1)/32)
//      面积 > 1e-12 才算占用（精确多边形裁切，不是中心点采样）；
//   2) 二维贪心最大矩形合并（沿 z 向后找整行占用，一次清掉整个矩形）。
// 得到的每格局部 Box 列表 → VoxelShape（与方速 BlockEntityCurvedPlatform.shape 一样
// 逐 box VoxelShapes.union(VoxelShapes.cuboid(...))），交给 RopeSegmentManager 写进每格
// 一个的隐藏方块 RopeSegmentBlockEntity；方块两端读同一份 BE 形状，两端一致不反弹。
package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

/**
 * 隔离栏绳索的每格局部形状算法（逐项照方速 {@code CellGeometry} / {@code PolygonClip}）。
 *
 * <h2>尺寸</h2>
 * <ul>
 *   <li>半高 {@link #HALF_HEIGHT} = 0.6/16 格（全高 1.2/16，同渲染带）；</li>
 *   <li>厚度 {@link #THICKNESS} = 0.0625 格（方速门扇 {@code depth = 0.0625} 那档）；</li>
 *   <li>子格 {@code 1/32} 格（方速 {@code outlineBoxes} 的 32×32 网格）。</li>
 * </ul>
 *
 * <h2>形状怎么算</h2>
 * <p>和 {@code RopeFenceRenderer} 同一套曲线：两端点取 {@link RopeFenceBlock#shortestPair} /
 * {@link RopeFenceBlock#connectorPoint} 算出的连接块中心；下垂量
 * {@code sag = 参数 × min(1, 绳长 / 4)}，曲线上 {@code drop(t) = sag × 4t(1−t)}。
 * 曲线按 {@link #SEGMENTS_PER_BLOCK} 段/格采样（{@link #MIN_SEGMENTS}..{@link #MAX_SEGMENTS} 封顶），
 * 每段是一个竖直定向矩形（水平中心 = 段中点，y 范围 = 两端 y ± {@link #HALF_HEIGHT}），
 * 对矩形覆盖到的每个方块格把 footprint 精确裁到格内 [0,1]²，再按方速 {@code outlineBoxes()}
 * 的 1/32 多边形裁切 + 二维贪心矩形合并得到本格局部盒子。
 */
public final class RopeCollision {

    /** 绳索碰撞半高（格）：和渲染带一致（全高 1.2/16 格）。 */
    public static final double HALF_HEIGHT = 0.6D / 16.0D;

    /** 绳索碰撞厚度（格）：方速门扇 depth = 0.0625 那档。 */
    public static final double THICKNESS = 0.0625D;

    /** 厚度的一半（兼容旧引用）。 */
    public static final double HALF_THICKNESS = THICKNESS * 0.5D;

    /** 采样段数下限 / 上限（按绳长自适应，防止超长绳爆采样）。 */
    private static final int MIN_SEGMENTS = 4;
    private static final int MAX_SEGMENTS = 64;

    /** 曲线采样密度：每格绳长分几段。 */
    private static final double SEGMENTS_PER_BLOCK = 4.0D;

    /** 方速 outlineBoxes 的子格数：1/32 网格。 */
    private static final int GRID = 32;

    /** 方速 outlineBoxes 的面积阈值：面积 > 1e-12 才算占用。 */
    private static final double AREA_EPS = 1.0E-12D;

    private RopeCollision() {
    }

    /**
     * 一根绳（from → to，下垂量 sag 格）经过每格的局部形状。
     *
     * @return 方块格坐标 → 该格内的局部 VoxelShape（没有经过的格不出现）
     */
    public static Map<BlockPos, VoxelShape> cellsAlong(final Vec3d from, final Vec3d to, final double sag) {
        final Map<BlockPos, VoxelShape> out = new HashMap<>();
        if (from == null || to == null) {
            return out;
        }
        final double straight = from.distanceTo(to);
        if (straight < 1.0E-4D) {
            return out;
        }
        addRope(out, from, to, Math.max(0.0D, sag), straight);
        return out;
    }

    /** VoxelShape → 盒子扁平数组（每 6 个 float 一个盒子的局部坐标 x0,y0,z0,x1,y1,z1），给 BE NBT 存。 */
    public static float[] toBoxes(final VoxelShape shape) {
        if (shape == null || shape.isEmpty()) {
            return new float[0];
        }
        final List<Box> boxes = shape.getBoundingBoxes();
        final float[] out = new float[boxes.size() * 6];
        int i = 0;
        for (final Box box : boxes) {
            out[i++] = (float) box.minX;
            out[i++] = (float) box.minY;
            out[i++] = (float) box.minZ;
            out[i++] = (float) box.maxX;
            out[i++] = (float) box.maxY;
            out[i++] = (float) box.maxZ;
        }
        return out;
    }

    /** 盒子扁平数组 → VoxelShape（和 {@link #toBoxes} 互逆）。 */
    public static VoxelShape fromBoxes(final float[] boxes) {
        if (boxes == null || boxes.length < 6) {
            return VoxelShapes.empty();
        }
        VoxelShape shape = VoxelShapes.empty();
        for (int i = 0; i + 5 < boxes.length; i += 6) {
            shape = VoxelShapes.union(shape, VoxelShapes.cuboid(
                    boxes[i], boxes[i + 1], boxes[i + 2],
                    boxes[i + 3], boxes[i + 4], boxes[i + 5]));
        }
        return shape;
    }

    /** 曲线上的点：直线插值 + 下垂 drop = sag × 4t(1−t)（和渲染器 Curve 一致）。 */
    private static Vec3d point(final Vec3d from, final Vec3d to, final double sag, final double t) {
        final double c = Math.max(0.0D, Math.min(1.0D, t));
        Vec3d p = from.add(to.subtract(from).multiply(c));
        if (sag > 0.0D) {
            p = p.add(0.0D, -sag * 4.0D * c * (1.0D - c), 0.0D);
        }
        return p;
    }

    /**
     * 一根绳：按曲线分段，每段当方速的一个 footprint，对覆盖到的每个方块格把 footprint
     * 裁到格内局部 [0,1]²（高度也按格裁成局部 [0,1]），再逐格走方速 outletBoxes 流程。
     */
    private static void addRope(final Map<BlockPos, VoxelShape> out, final Vec3d from, final Vec3d to,
                                final double sag, final double straight) {
        final int segments = Math.max(MIN_SEGMENTS,
                Math.min(MAX_SEGMENTS, (int) Math.ceil(straight * SEGMENTS_PER_BLOCK)));
        // 每格累计局部 Footprint（cell-local 多边形 xz + local minY/maxY）。
        final Map<BlockPos, List<Footprint>> cells = new HashMap<>();
        Vec3d prev = point(from, to, sag, 0.0D);
        for (int i = 1; i <= segments; i++) {
            final Vec3d cur = point(from, to, sag, (double) i / (double) segments);
            addSegment(cells, prev, cur);
            prev = cur;
        }
        for (final Map.Entry<BlockPos, List<Footprint>> entry : cells.entrySet()) {
            final List<Box4> boxes = outlineBoxes(entry.getValue());
            if (boxes.isEmpty()) {
                continue;
            }
            // 方速 BlockEntityCurvedPlatform.shape：逐 box VoxelShapes.union(VoxelShapes.cuboid(...))
            VoxelShape shape = VoxelShapes.empty();
            for (final Box4 box : boxes) {
                shape = VoxelShapes.union(shape, VoxelShapes.cuboid(
                        box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
            }
            if (!shape.isEmpty()) {
                out.put(entry.getKey(), shape);
            }
        }
    }

    /**
     * 一段曲线（a→b）：水平投影成定向矩形 footprint（宽 = 段水平长度两端各扩半厚，厚 =
     * {@link #THICKNESS}），y 范围 = [min(a.y,b.y) − HALF_HEIGHT, max(a.y,b.y) + HALF_HEIGHT]。
     * 对 footprint 覆盖到的每个方块格，把 footprint 裁到该格局部 [0,1]² 后加入该格 volumes。
     */
    private static void addSegment(final Map<BlockPos, List<Footprint>> cells, final Vec3d a, final Vec3d b) {
        final double hdx = b.x - a.x;
        final double hdz = b.z - a.z;
        final double hlen = Math.sqrt(hdx * hdx + hdz * hdz);
        final double ux;
        final double uz;
        if (hlen < 1.0E-9D) {
            ux = 1.0D;
            uz = 0.0D;
        } else {
            ux = hdx / hlen;
            uz = hdz / hlen;
        }
        // 两端各扩半厚，避免相邻段折角处出现缝。
        final double halfW = hlen * 0.5D + THICKNESS * 0.5D;
        final double halfD = THICKNESS * 0.5D;
        final double cx = (a.x + b.x) * 0.5D;
        final double cz = (a.z + b.z) * 0.5D;
        final double y0 = Math.min(a.y, b.y) - HALF_HEIGHT;
        final double y1 = Math.max(a.y, b.y) + HALF_HEIGHT;
        if (y1 <= y0 + 1.0E-9D) {
            return;
        }
        // 法向 n = (-uz, ux)。四个角点（世界 xz，顺时针/逆时针均可，面积取绝对值）。
        final double nx = -uz;
        final double nz = ux;
        final double[] px = new double[4];
        final double[] pz = new double[4];
        px[0] = cx - ux * halfW - nx * halfD;
        pz[0] = cz - uz * halfW - nz * halfD;
        px[1] = cx + ux * halfW - nx * halfD;
        pz[1] = cz + uz * halfW - nz * halfD;
        px[2] = cx + ux * halfW + nx * halfD;
        pz[2] = cz + uz * halfW + nz * halfD;
        px[3] = cx - ux * halfW + nx * halfD;
        pz[3] = cz - uz * halfW + nz * halfD;
        double minX = px[0];
        double maxX = px[0];
        double minZ = pz[0];
        double maxZ = pz[0];
        for (int i = 1; i < 4; i++) {
            minX = Math.min(minX, px[i]);
            maxX = Math.max(maxX, px[i]);
            minZ = Math.min(minZ, pz[i]);
            maxZ = Math.max(maxZ, pz[i]);
        }
        if (!Double.isFinite(minX + maxX + minZ + maxZ + y0 + y1)
                || maxX - minX > 4096.0D || maxZ - minZ > 4096.0D || y1 - y0 > 4096.0D) {
            return;
        }
        final int bx0 = (int) Math.floor(minX);
        final int bx1 = (int) Math.floor(maxX);
        final int bz0 = (int) Math.floor(minZ);
        final int bz1 = (int) Math.floor(maxZ);
        final int by0 = (int) Math.floor(y0);
        final int by1 = (int) Math.ceil(y1) - 1;
        for (int by = by0; by <= by1; by++) {
            final double ly0 = Math.max(0.0D, y0 - by);
            final double ly1 = Math.min(1.0D, y1 - by);
            if (ly1 <= ly0 + 1.0E-9D) {
                continue;
            }
            for (int bz = bz0; bz <= bz1; bz++) {
                for (int bx = bx0; bx <= bx1; bx++) {
                    // footprint 平移到本格局部坐标，再按方速 clip 裁到 [0,1]²。
                    double[] local = new double[8];
                    for (int i = 0; i < 4; i++) {
                        local[i * 2] = px[i] - bx;
                        local[i * 2 + 1] = pz[i] - bz;
                    }
                    local = clipRect(local, 0.0D, 0.0D, 1.0D, 1.0D);
                    if (local == null || area2(local) <= AREA_EPS) {
                        continue;
                    }
                    clampLocal(local);
                    final BlockPos cell = new BlockPos(bx, by, bz);
                    cells.computeIfAbsent(cell, k -> new ArrayList<>())
                            .add(new Footprint(local, ly0, ly1));
                }
            }
        }
    }

    /**
     * 方速 {@code CellGeometry.outlineBoxes()} 逐行照抄（输入是格内局部 Footprints）：
     * 高度分层（volumes 的所有 minY/maxY 排序成 levels），每层对 32×32 子格做
     * PolygonClip.clip2 精确裁切面积 > 1e-12 判定占用，再二维贪心最大矩形合并。
     */
    private static List<Box4> outlineBoxes(final List<Footprint> volumes) {
        final List<Box4> result = new ArrayList<>();
        final TreeSet<Double> heights = new TreeSet<>();
        for (final Footprint p : volumes) {
            heights.add(p.minY);
            heights.add(p.maxY);
        }
        final Double[] levels = heights.toArray(new Double[0]);
        int h = 0;
        while (h + 1 < levels.length) {
            final boolean[][] occupied = new boolean[GRID][GRID];
            for (final Footprint p : volumes) {
                if (p.minY > levels[h] || p.maxY < levels[h + 1]) {
                    continue;
                }
                double pminX = Double.POSITIVE_INFINITY;
                double pmaxX = Double.NEGATIVE_INFINITY;
                double pminZ = Double.POSITIVE_INFINITY;
                double pmaxZ = Double.NEGATIVE_INFINITY;
                for (int i = 0; i < p.poly.length; i += 2) {
                    pminX = Math.min(pminX, p.poly[i]);
                    pmaxX = Math.max(pmaxX, p.poly[i]);
                    pminZ = Math.min(pminZ, p.poly[i + 1]);
                    pmaxZ = Math.max(pmaxZ, p.poly[i + 1]);
                }
                final int x0 = Math.max(0, (int) Math.floor(pminX * GRID));
                final int x1 = Math.min(GRID - 1, (int) Math.floor(pmaxX * GRID));
                final int z0 = Math.max(0, (int) Math.floor(pminZ * GRID));
                final int z1 = Math.min(GRID - 1, (int) Math.floor(pmaxZ * GRID));
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        if (occupied[z][x]) {
                            continue;
                        }
                        final double[] clipped = clipRect(p.poly,
                                (double) x / GRID, (double) z / GRID,
                                (double) (x + 1) / GRID, (double) (z + 1) / GRID);
                        if (clipped != null && area2(clipped) > AREA_EPS) {
                            occupied[z][x] = true;
                        }
                    }
                }
            }
            for (int z = 0; z < GRID; z++) {
                int x = 0;
                while (x < GRID) {
                    if (!occupied[z][x]) {
                        x++;
                        continue;
                    }
                    int end = x + 1;
                    while (end < GRID && occupied[z][end]) {
                        end++;
                    }
                    int back = z + 1;
                    block8:
                    for (; back < GRID; back++) {
                        for (int xx = x; xx < end; xx++) {
                            if (!occupied[back][xx]) {
                                break block8;
                            }
                        }
                    }
                    result.add(new Box4(
                            (double) x / GRID, levels[h], (double) z / GRID,
                            (double) end / GRID, levels[h + 1], (double) back / GRID));
                    for (int zz = z; zz < back; zz++) {
                        for (int xx = x; xx < end; xx++) {
                            occupied[zz][xx] = false;
                        }
                    }
                    x = end;
                }
            }
            h++;
        }
        return result;
    }

    // ------------------------------------------------------------------ PolygonClip 照抄（Sutherland–Hodgman）

    /**
     * 方速 {@code PolygonClip.clip2} 等价实现：把多边形（顶点 [x0,z0,x1,z1,...]）依次裁到
     * x >= minX、x <= maxX、z >= minZ、z <= maxZ。返回 null 表示裁空。
     */
    private static double[] clipRect(final double[] poly, final double minX, final double minZ,
                                     final double maxX, final double maxZ) {
        double[] p = poly;
        p = cut(p, 0, minX, true);
        if (p == null) {
            return null;
        }
        p = cut(p, 0, maxX, false);
        if (p == null) {
            return null;
        }
        p = cut(p, 1, minZ, true);
        if (p == null) {
            return null;
        }
        return cut(p, 1, maxZ, false);
    }

    /** 方速 PolygonClip.cut 照抄：axis 0=x / 1=z，greater=true 保留 >= bound，否则 <= bound。 */
    private static double[] cut(final double[] poly, final int axis, final double bound, final boolean greater) {
        final int n = poly.length / 2;
        if (n == 0) {
            return null;
        }
        final double[] out = new double[poly.length + 8];
        int m = 0;
        double prevX = poly[(n - 1) * 2];
        double prevZ = poly[(n - 1) * 2 + 1];
        double prevV = axis == 0 ? prevX : prevZ;
        boolean prevIn = greater ? prevV >= bound : prevV <= bound;
        for (int i = 0; i < n; i++) {
            final double curX = poly[i * 2];
            final double curZ = poly[i * 2 + 1];
            final double curV = axis == 0 ? curX : curZ;
            final boolean curIn = greater ? curV >= bound : curV <= bound;
            if (prevIn != curIn) {
                final double t = (bound - prevV) / (curV - prevV);
                if (m * 2 + 2 > out.length) {
                    return null;
                }
                out[m * 2] = prevX + (curX - prevX) * t;
                out[m * 2 + 1] = prevZ + (curZ - prevZ) * t;
                m++;
            }
            if (curIn) {
                if (m * 2 + 2 > out.length) {
                    return null;
                }
                out[m * 2] = curX;
                out[m * 2 + 1] = curZ;
                m++;
            }
            prevX = curX;
            prevZ = curZ;
            prevV = curV;
            prevIn = curIn;
        }
        if (m < 3) {
            return null;
        }
        final double[] res = new double[m * 2];
        System.arraycopy(out, 0, res, 0, m * 2);
        return res;
    }

    /** 方速 PolygonClip.area2 照抄：鞋带公式面积，取绝对值 / 2。 */
    private static double area2(final double[] poly) {
        final int n = poly.length / 2;
        double sum = 0.0D;
        for (int i = 0; i < n; i++) {
            final int j = (i + 1) % n;
            final double xi = poly[i * 2];
            final double zi = poly[i * 2 + 1];
            final double xj = poly[j * 2];
            final double zj = poly[j * 2 + 1];
            sum += xi * zj - xj * zi;
        }
        return Math.abs(sum) * 0.5D;
    }

    /** 裁切可能因浮点误差略出 [0,1]（方速 Vec2 有 1e-6 容差）；这里夹到 [0,1] 保持局部。 */
    private static void clampLocal(final double[] poly) {
        for (int i = 0; i < poly.length; i++) {
            final double v = poly[i];
            if (v < 0.0D) {
                poly[i] = 0.0D;
            } else if (v > 1.0D) {
                poly[i] = 1.0D;
            }
        }
    }

    /** 格内局部 footprint：xz 多边形（[x0,z0,...]）+ 局部 y 区间（都在 [0,1]）。 */
    private static final class Footprint {
        final double[] poly;
        final double minY;
        final double maxY;

        Footprint(final double[] poly, final double minY, final double maxY) {
            this.poly = poly;
            this.minY = minY;
            this.maxY = maxY;
        }
    }

    /** 格内局部盒子（对应方速 CellGeometry.Box）。 */
    private static final class Box4 {
        final double minX;
        final double minY;
        final double minZ;
        final double maxX;
        final double maxY;
        final double maxZ;

        Box4(final double minX, final double minY, final double minZ,
             final double maxX, final double maxY, final double maxZ) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }
    }
}
