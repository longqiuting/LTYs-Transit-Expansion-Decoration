// 「厦门地铁资料取阅栏」的方块实体渲染器：按 HALF 画拆好的 rawmodel 子网格，绕格心按 facing 旋转。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;

/**
 * 「厦门地铁资料取阅栏」（{@code mtrlte:information_access}）的方块实体渲染器。
 *
 * <h2>两格高怎么画</h2>
 * <p>一个方块 id、两格高（{@code half=lower|upper}），<b>两段各有一个方块实体</b>：
 * 下段画 {@code information_access_bottom_*}，上段画 {@code information_access_top_*}。
 * 素材两半的局部坐标本来就是「自己那一格的 0..16」，所以按 HALF 选模型即可，不需要 y 偏移。
 *
 * <h2>为什么每半是 2~3 份网格</h2>
 * <p>一份素材同时用了多张贴图（hall_seat / information / amtr / book），而 {@link RawModelJson}
 * 一份网格只认一张贴图（{@code textures} 里第一个非 particle 的键）。所以
 * {@code tools/gen-information-access.js} 按「元素实际用哪张贴图」把每半拆成了几份子网格：
 * <ul>
 *   <li>上段：{@code _top_seat}（hall_seat 12 元素）、{@code _top_info}（information 1 元素：招牌）、
 *       {@code _top_book}（book 2 元素：书位上的书页）；</li>
 *   <li>下段：{@code _bottom_seat}（hall_seat 20 元素）、{@code _bottom_amtr}（amtr 1 元素：厦门地铁
 *       logo）、{@code _bottom_book}（book 9 元素）。</li>
 * </ul>
 * 每份子网格只映射一张贴图（{@code mtrlte:textures/block/<name>.png}），这里逐份取
 * {@code RenderLayer.getEntityCutout(texture)} 画出去。
 *
 * <h2>朝向</h2>
 * <p>与其它厦门机器一致：{@code facing=south → y=0, west → 90, north → 180, east → 270}
 * （模型原生朝 +Z）。原版 {@code "y": n} 等价于绕方块中心转 {@code -n} 度，所以这里是
 * {@code rotationDegrees(-FACING.asRotation())}。
 */
public class InformationAccessRenderer implements BlockEntityRenderer<InformationAccessBlockEntity> {

    /** 上半的子网格（顺序：主体 → 招牌 → 书页）。 */
    static final String[] TOP_PARTS = {
            "information_access_top_seat",
            "information_access_top_info",
            "information_access_top_book",
    };

    /** 下半的子网格（顺序：主体 → 厦门地铁 logo → 书页）。 */
    static final String[] BOTTOM_PARTS = {
            "information_access_bottom_seat",
            "information_access_bottom_amtr",
            "information_access_bottom_book",
    };

    @Override
    public boolean rendersOutsideBoundingBox(final InformationAccessBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final InformationAccessBlockEntity entity,
                                      final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    public InformationAccessRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(final InformationAccessBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();
        if (!(state.getBlock() instanceof InformationAccessBlock)) {
            return;
        }
        final boolean upper = state.contains(XiamenMachineBlock.HALF)
                && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER;

        matrices.push();
        matrices.translate(0.5D, 0.0D, 0.5D);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
                -state.get(HorizontalFacingBlock.FACING).asRotation()));
        matrices.translate(-0.5D, 0.0D, -0.5D);
        renderHalf(matrices, vertexConsumers, upper, light, overlay);
        matrices.pop();
    }

    /**
     * 画半台机器（{@code upper=true} 画上段那几份子网格）。
     *
     * <p>方块 BER 与物品图标（{@link InformationAccessItemRenderer}）共用这一份：物品那边只是
     * 在两次调用之间把矩阵再往上抬 1 格，把上下两半叠成整机。
     */
    public static void renderHalf(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                  final boolean upper, final int light, final int overlay) {
        for (final String name : upper ? TOP_PARTS : BOTTOM_PARTS) {
            final RawMesh mesh = RawModelJson.get(RawModelJson.id(name));
            if (mesh == null) {
                continue;
            }
            final VertexConsumer consumer = vertexConsumers.getBuffer(name.equals("information_access_bottom_amtr")
                    ? net.minecraft.client.render.RenderLayer.getEntityCutout(dev.js.mtrheadlight.xiamen.XiamenLogo.plaque())
                    : RawModelRenderer.cutoutLayer(mesh));
            RawModelRenderer.render(matrices, consumer, mesh, light, overlay);
        }
    }
}
