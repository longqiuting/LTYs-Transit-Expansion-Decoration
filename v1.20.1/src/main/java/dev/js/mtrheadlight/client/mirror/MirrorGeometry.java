// 镜面几何接口：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）math/MirrorGeometry。
// 一个 MirrorGeometry 只要能把 4 个世界坐标角点（12 个 double：x0,y0,z0,x1,y1,z1,…）写进 out 即可，
// GlMirrorComposite 用它生成合成四边形（每个面 2 个三角形）。
package dev.js.mtrheadlight.client.mirror;

interface MirrorGeometry {

    /** 四个角点（每个 double[3]）：左上、右上、右下、左下。 */
    double[][] corners();

    /** 把 4 个角点的世界坐标写进 out（长度 12）。 */
    void writeCorners(double[] out);
}
