// 隔离栏（绳索柱）的渲染器：奇数旋转档用完整模型按任意 yaw 画柱体；在相邻的两个节点之间画一根绳索
// （BER，只在坐标小的那端画一次）。绳索按每条连接建连时存下的 RopeConfig 参数快照渲染：
// 染色带、下垂曲线、沿绳平铺图标（不再读本地玩家当前配置）。
package dev.js.mtrheadlight.railing;

import java.util.List;

import dev.js.mtrheadlight.client.RenderDistance;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * 隔离栏节点 {@link RopeFenceBlockEntity} 的方块实体渲染器：把节点之间的绳索画出来。
 *
 * <h2>柱体</h2>
 * <p>偶数档（0/90/180/270°）是原版 blockstate 模型；奇数档（45/135/225/315°）的 blockstate 变体指向空模型
 * {@code rope_fence_empty}，柱体在这里用完整模型（{@code rope_fence.json}）按 {@code yaw = rotation × 45°}
 * 绕方块中心转出来。
 *
 * <h2>绳索（每条连接读节点 BE 里建连时的 {@link RopeConfig} 参数快照）</h2>
 * <ul>
 *   <li><b>颜色</b>：绳索带按 {@link RopeConfig#color} 做顶点 tint（默认纯黑 = 原样黑带）；</li>
 *   <li><b>下垂</b>：两端点位置不变，中点按抛物线向下落
 *       {@code drop(t) = sag × 4t(1−t)}，{@code sag = 参数 × min(1, 绳长/4)}（短绳按长度比例缩小）；</li>
 *   <li><b>图标</b>：选了图标（资源包任意图片，或网络 URL 图床）时沿绳索长度方向循环平铺，每张宽 × 高（格）贴在绳索平面上（面向两侧、
 *       与绳索同向），两图标之间留「间距」格空白；gif 按帧动画；图标贴图走 {@link RopeIconCache} 缓存（网络图后台下载）；</li>
 *   <li>无图标时只有颜色带。</li>
 * </ul>
 *
 * <h2>挂在哪两个连接块上 / 只画一次</h2>
 * <p>每帧按两端旋转状态现算 {@link RopeFenceBlock#shortestPair} + {@link RopeFenceBlock#connectorPoint}；
 * 连接双向互存，只在 {@code self.asLong() < peer.asLong()} 的那一端画一次。
 */
public class RopeFenceRenderer implements BlockEntityRenderer<RopeFenceBlockEntity> {

    /** 绳索用纯色几何（不依赖绳索贴图）：照福州售票机，flat_white 贴图 + 顶点颜色上色。 */
    private static final Identifier ROPE_FLAT_WHITE = new Identifier("mtrlte", "textures/block/flat_white.png");

    /** 绳索半高（格）：素材 standard_rope.json 的 y 跨度 16.7..17.9 = 1.2/16 格。 */
    private static final double HALF_HEIGHT = 0.6D / 16.0D;

    /** 一条绳索最多画多少个图标（性能兜底：间距很小时也不至于无限画）。 */
    private static final int MAX_ICONS = 512;

    /** 渲染层缓存（getEntityCutoutNoCull 每次调用都会新建对象，缓存一份）。 */
    private static RenderLayer layer;

    public RopeFenceRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public boolean rendersOutsideBoundingBox(final RopeFenceBlockEntity entity) {
        // 绳索从本节点伸到另端节点（可能好几个方块长），不能按方块的盒子做视锥剔除。
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final RopeFenceBlockEntity entity, final Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    @Override
    public void render(final RopeFenceBlockEntity entity, final float tickDelta, final MatrixStack matrices,
                       final VertexConsumerProvider vertexConsumers, final int light, final int overlay) {
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final BlockPos self = entity.getPos();
        final BlockState selfState = world.getBlockState(self);
        if (!(selfState.getBlock() instanceof RopeFenceBlock)) {
            return;
        }
        final int selfRotation = RopeFenceBlock.rotationOf(selfState);
        if ((selfRotation & 1) == 1) {
            renderColumn(selfState, selfRotation, matrices, vertexConsumers, light, overlay);
        }
        final List<RopeFenceBlockEntity.Link> links = entity.linkEntries();
        if (links.isEmpty()) {
            return;
        }
        final long nowMs = System.currentTimeMillis();
        for (final RopeFenceBlockEntity.Link link : links) {
            final BlockPos peer = link.pos();
            if (peer == null || peer.equals(self) || self.asLong() >= peer.asLong()) {
                // 只在坐标小的那端画一次（双向互存，另一端会画同一根）。
                continue;
            }
            final BlockState peerState = world.getBlockState(peer);
            if (!(peerState.getBlock() instanceof RopeFenceBlock)) {
                continue;
            }
            if (world.getBlockEntity(peer) instanceof RopeFenceBlockEntity back && !back.hasLink(self)) {
                // 对方的反向链已经不在了（拆除时区块没加载等情况留下的旧坐标）：不画。
                continue;
            }
            // 每条连接用自己的参数快照（建连时写入两端 BE），不再读本地玩家当前配置。
            final RopeConfig cfg = link.config();
            final int tint = cfg.color & 0xFFFFFF;
            final float tintR = ((tint >> 16) & 0xFF) / 255.0F;
            final float tintG = ((tint >> 8) & 0xFF) / 255.0F;
            final float tintB = (tint & 0xFF) / 255.0F;
            final VertexConsumer consumer = vertexConsumers.getBuffer(layer());
            final int peerRotation = RopeFenceBlock.rotationOf(peerState);
            final int[] pair = RopeFenceBlock.shortestPair(self, selfRotation, peer, peerRotation);
            // BER 的 matrices 原点已经平移到本节点方块坐标：两端的点都换成相对本节点的坐标（单位格）。
            final Vec3d from = RopeFenceBlock.connectorPoint(self, selfRotation, pair[0])
                    .subtract(self.getX(), self.getY(), self.getZ());
            final Vec3d to = RopeFenceBlock.connectorPoint(peer, peerRotation, pair[1])
                    .subtract(self.getX(), self.getY(), self.getZ());
            final double straight = from.distanceTo(to);
            if (straight < 1.0E-4D) {
                continue;
            }
            final double sagBlocks = cfg.sag <= 0.0D ? 0.0D : cfg.sag * Math.min(1.0D, straight / 4.0D);
            final Curve curve = new Curve(from, to, sagBlocks, straight);
            drawRibbon(matrices, consumer, curve, light, overlay, tintR, tintG, tintB);
            if (!RopeIconCache.sourceOf(cfg).isEmpty()) {
                drawIcons(curve, cfg, matrices, vertexConsumers, light, overlay, nowMs);
            }
        }
    }

    /**
     * 奇数档柱体：用完整 36 元素模型按任意角度 yaw = rotation×45° 渲染（绕方块中心转）。
     * matrices 原点已经在方块坐标（BER 约定），渲染器内部取 rotation=0（完整模型 + blockstate y=0）。
     */
    private static void renderColumn(final BlockState state, final int rotation, final MatrixStack matrices,
                                     final VertexConsumerProvider vertexConsumers, final int light, final int overlay) {
        final BlockState fullModelState = state.with(RopeFenceBlock.ROTATION, 0);
        matrices.push();
        matrices.translate(0.5D, 0.0D, 0.5D);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-rotation * 45.0F));
        matrices.translate(-0.5D, 0.0D, -0.5D);
        MinecraftClient.getInstance().getBlockRenderManager()
                .renderBlockAsEntity(fullModelState, matrices, vertexConsumers, light, overlay);
        matrices.pop();
    }

    private static RenderLayer layer() {
        if (layer == null) {
            layer = RenderLayer.getEntitySolid(ROPE_FLAT_WHITE);
        }
        return layer;
    }

    /** 绳索曲线：直线插值 + 抛物线向下垂（两端点不动）。 */
    private static final class Curve {
        final Vec3d from;
        final Vec3d to;
        final double sag;
        final double length;
        final Vec3d horizontalNormal;

        Curve(final Vec3d from, final Vec3d to, final double sag, final double length) {
            this.from = from;
            this.to = to;
            this.sag = sag;
            this.length = length;
            Vec3d h = new Vec3d(to.x - from.x, 0.0D, to.z - from.z);
            if (h.lengthSquared() < 1.0E-8D) {
                h = new Vec3d(1.0D, 0.0D, 0.0D);
            }
            h = h.normalize();
            Vec3d n = h.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
            if (n.lengthSquared() < 1.0E-8D) {
                n = new Vec3d(1.0D, 0.0D, 0.0D);
            }
            this.horizontalNormal = n.normalize();
        }

        /** 曲线上 t∈[0,1] 的点。 */
        Vec3d point(final double t) {
            final double c = Math.max(0.0D, Math.min(1.0D, t));
            Vec3d p = this.from.add(this.to.subtract(this.from).multiply(c));
            if (this.sag > 0.0D) {
                p = p.add(0.0D, -this.sag * 4.0D * c * (1.0D - c), 0.0D);
            }
            return p;
        }

        /** 曲线在 t 处的单位切向量（数值差分）。 */
        Vec3d tangent(final double t) {
            final double e = 0.0005D;
            final double a = Math.max(0.0D, t - e);
            final double b = Math.min(1.0D, t + e);
            Vec3d d = point(b).subtract(point(a));
            final double l = d.length();
            if (l < 1.0E-8D) {
                d = this.to.subtract(this.from);
                final double l2 = d.length();
                return l2 < 1.0E-8D ? new Vec3d(1.0D, 0.0D, 0.0D) : d.multiply(1.0D / l2);
            }
            return d.multiply(1.0D / l);
        }

        /** 带面法线水平、带面竖直方向（与原版直线带子的朝向一致）。 */
        Vec3d bandUp(final double t) {
            Vec3d up = this.horizontalNormal.crossProduct(tangent(t));
            if (up.lengthSquared() < 1.0E-8D) {
                up = new Vec3d(0.0D, 1.0D, 0.0D);
            }
            up = up.normalize();
            if (up.y < 0.0D) {
                up = up.multiply(-1.0D);
            }
            return up;
        }
    }

    /**
     * 沿曲线画竖向扁平带（厚 2×{@link #HALF_HEIGHT} 格），按配置颜色做顶点 tint。
     * 下垂时分成若干段，每段按曲线采样，UV 沿长度累加（贴图不拉伸）。
     */
    private static void drawRibbon(final MatrixStack matrices, final VertexConsumer consumer,
                                   final Curve curve, final int light, final int overlay,
                                   final float r, final float g, final float b) {
        final double length = curve.length;
        final int segments = Math.max(4, Math.min(96, (int) Math.ceil(length * 6.0D)));
        final MatrixStack.Entry entry = matrices.peek();
        for (int i = 0; i < segments; i++) {
            final double t0 = (double) i / (double) segments;
            final double t1 = (double) (i + 1) / (double) segments;
            // 每段两端各自取带的竖直方向（形变随曲线连续扭转），并沿切向各多伸 0.002 格盖住接缝。
            final Vec3d up0 = curve.bandUp(t0);
            final Vec3d up1 = curve.bandUp(t1);
            final Vec3d a = curve.point(t0).subtract(curve.tangent(t0).multiply(i == 0 ? 0.0D : 0.002D));
            final Vec3d bb = curve.point(t1).add(curve.tangent(t1).multiply(i == segments - 1 ? 0.0D : 0.002D));
            final Vec3d p0 = a.add(up0.multiply(HALF_HEIGHT));
            final Vec3d p1 = a.subtract(up0.multiply(HALF_HEIGHT));
            final Vec3d p2 = bb.subtract(up1.multiply(HALF_HEIGHT));
            final Vec3d p3 = bb.add(up1.multiply(HALF_HEIGHT));
            Vec3d faceNormal = p1.subtract(p0).crossProduct(p2.subtract(p0));
            if (faceNormal.lengthSquared() < 1.0E-8D) {
                faceNormal = new Vec3d(0.0D, 1.0D, 0.0D);
            }
            faceNormal = faceNormal.normalize();
            final float nx = (float) faceNormal.x;
            final float ny = (float) faceNormal.y;
            final float nz = (float) faceNormal.z;
            // 正面
            vertex(consumer, entry, p0, 0.0F, 0.0F, light, overlay, nx, ny, nz, r, g, b);
            vertex(consumer, entry, p1, 0.0F, 1.0F, light, overlay, nx, ny, nz, r, g, b);
            vertex(consumer, entry, p2, 1.0F, 1.0F, light, overlay, nx, ny, nz, r, g, b);
            vertex(consumer, entry, p3, 1.0F, 0.0F, light, overlay, nx, ny, nz, r, g, b);
            // 背面（反绕序 + 法线取反），entitySolid 会剔背面，不补这一层另一面就是全透明
            vertex(consumer, entry, p3, 1.0F, 0.0F, light, overlay, -nx, -ny, -nz, r, g, b);
            vertex(consumer, entry, p2, 1.0F, 1.0F, light, overlay, -nx, -ny, -nz, r, g, b);
            vertex(consumer, entry, p1, 0.0F, 1.0F, light, overlay, -nx, -ny, -nz, r, g, b);
            vertex(consumer, entry, p0, 0.0F, 0.0F, light, overlay, -nx, -ny, -nz, r, g, b);
        }
    }

    /**
     * 沿绳索长度方向平铺图标：每张宽 {@code iconWidth}、高 {@code iconHeight}（格），
     * 两图标之间留 {@code spacing} 格空白，循环重复直到放不下。图标贴在绳索平面上（面向两侧），
     * 每个位置按曲线采样（下垂时跟着弯）。
     */
    private static void drawIcons(final Curve curve, final RopeConfig cfg, final MatrixStack matrices,
                                  final VertexConsumerProvider vertexConsumers, final int light,
                                  final int overlay, final long nowMs) {
        // 图标来源：网络 URL 优先，其次资源包图片（同一套缓存 / 平铺 / 动画）。
        final String source = RopeIconCache.sourceOf(cfg);
        if (source.isEmpty()) {
            return;
        }
        final Identifier frameId = RopeIconCache.frameOf(source, nowMs);
        if (frameId == null) {
            return;
        }
        final RenderLayer iconLayer = RopeIconCache.layer(frameId);
        if (iconLayer == null) {
            return;
        }
        final double width = Math.max(RopeConfig.MIN_SIZE, cfg.iconWidth);
        final double height = Math.max(RopeConfig.MIN_SIZE, cfg.iconHeight);
        final double gap = Math.max(0.0D, cfg.spacing);
        double pitch = width + gap;
        if (pitch < 0.05D) {
            pitch = 0.05D;
        }
        final double length = curve.length;
        final VertexConsumer consumer = vertexConsumers.getBuffer(iconLayer);
        final MatrixStack.Entry entry = matrices.peek();
        final double halfH = height * 0.5D;
        int count = 0;
        for (double s = 0.0D; s + width <= length + 1.0E-4D && count < MAX_ICONS; s += pitch, count++) {
            final double t0 = Math.max(0.0D, Math.min(1.0D, s / length));
            final double t1 = Math.max(0.0D, Math.min(1.0D, (s + width) / length));
            final Vec3d up0 = curve.bandUp(t0);
            final Vec3d up1 = curve.bandUp(t1);
            final Vec3d c0 = curve.point(t0);
            final Vec3d c1 = curve.point(t1);
            final Vec3d p0 = c0.add(up0.multiply(halfH));   // 左上
            final Vec3d p1 = c0.subtract(up0.multiply(halfH)); // 左下
            final Vec3d p2 = c1.subtract(up1.multiply(halfH)); // 右下
            final Vec3d p3 = c1.add(up1.multiply(halfH));   // 右上
            Vec3d normal = p1.subtract(p0).crossProduct(p2.subtract(p0));
            if (normal.lengthSquared() < 1.0E-8D) {
                normal = new Vec3d(0.0D, 0.0D, 1.0D);
            }
            normal = normal.normalize();
            // 正反各偏 0.004 格贴一层，避免和绳索带共面 z-fighting，同时两面都清晰。
            final Vec3d offset = normal.multiply(0.004D);
            drawIconQuad(consumer, entry, p0.add(offset), p1.add(offset), p2.add(offset), p3.add(offset),
                    light, overlay, normal, false);
            // 背面那层水平镜像 UV，否则从另一侧看图标是左右颠倒的。
            drawIconQuad(consumer, entry, p0.subtract(offset), p1.subtract(offset), p2.subtract(offset),
                    p3.subtract(offset), light, overlay, normal, true);
        }
    }

    private static void drawIconQuad(final VertexConsumer consumer, final MatrixStack.Entry entry,
                                     final Vec3d p0, final Vec3d p1, final Vec3d p2, final Vec3d p3,
                                     final int light, final int overlay, final Vec3d normal, final boolean mirrorU) {
        final float nx = (float) normal.x;
        final float ny = (float) normal.y;
        final float nz = (float) normal.z;
        final float uLeft = mirrorU ? 1.0F : 0.0F;
        final float uRight = mirrorU ? 0.0F : 1.0F;
        vertex(consumer, entry, p0, uLeft, 0.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
        vertex(consumer, entry, p1, uLeft, 1.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
        vertex(consumer, entry, p2, uRight, 1.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
        vertex(consumer, entry, p3, uRight, 0.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
    }

    private static void vertex(final VertexConsumer consumer, final MatrixStack.Entry entry, final Vec3d pos,
                               final float u, final float v, final int light, final int overlay,
                               final float nx, final float ny, final float nz,
                               final float r, final float g, final float b) {
        consumer.vertex(entry.getPositionMatrix(), (float) pos.x, (float) pos.y, (float) pos.z)
                .color(r, g, b, 1.0F)
                .texture(u, v)
                .overlay(overlay)
                .light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz)
                .next();
    }
}
