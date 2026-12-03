// Xiamen door renderer — 直接复用 MTR 的 RenderPSDAPGDoor（几何 / UV / 贴图 id / 门灯 / 动画同一份代码）。
package dev.js.mtrheadlight.xiamen;

import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/**
 * 厦门门扇的渲染器 —— <b>不自己画</b>，直接继承 MTR 的 {@code mtr.render.RenderPSDAPGDoor}。
 *
 * <p>MTR 的门扇渲染器是 {@code BlockEntityRenderer<TileEntityPSDAPGDoorBase>}，构造器
 * {@code (BlockEntityRenderDispatcher, int type)}；我们的方块实体本来就继承
 * {@code BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase}、方块继承
 * {@code BlockPSDAPGDoorBase}（列车开门用的 {@code instanceof} 判据要求如此），所以把
 * {@code context.getRenderDispatcher()} 交给父类即可复用同一份绘制代码。
 *
 * <p>贴图 id 由 MTR 自己 {@code String.format} 出来（{@code mtr:textures/block/psd_door_*_*.png}），
 * 本类实现 {@link IXiamenTextureNamespace} 并返回 {@code "mtrlte"}，于是
 * {@code RenderPsdDoorTextureMixin} 会把这些 id 换成模组自带的副本
 * （{@code mtrlte:textures/block/psd_door_*}）；哪张图不存在就自动退回 {@code mtr:}，
 * 所以不会出现紫黑格。
 */
public class RenderPsdDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase>
        implements IXiamenTextureNamespace {

    @Override
    public boolean rendersOutsideBoundingBox(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity) {
        return true;
    }

    /** MTR 的 door type：0 = PSD（{@code psd_door_*_1.png}），2 = APG。 */
    private static final int TYPE = 0;

    public RenderPsdDoor(BlockEntityRendererFactory.Context context) {
        super(context.getRenderDispatcher(), TYPE);
    }

    @Override
    public String lte$textureNamespace() {
        return XiamenTextures.MOD_NAMESPACE;
    }

    @Override
    public void render(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        final String variant = XiamenObjects.textureVariantOf(entity.getCachedState().getBlock());
        // 门灯颜色按「方块属于哪条线路」取（1/2/3 橙、4/6 绿）。
        final String lightColor = XiamenObjects.lineOf(entity.getCachedState().getBlock()).doorLight();
        XiamenTextures.withVariant(variant, lightColor,
                () -> this.drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay));
    }

    /** 真正调用 MTR 渲染器的那一步（lambda 体内不能用 {@code super}）。 */
    private void drawInMtr(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta,
                           MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
    }
}
