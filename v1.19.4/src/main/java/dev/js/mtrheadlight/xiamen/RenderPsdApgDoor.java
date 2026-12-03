// APG (half-height) door renderer — MTR's RenderPSDAPGDoor with door type 2.
package dev.js.mtrheadlight.xiamen;

import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/**
 * 半高 APG 屏蔽门的门扇渲染器 —— 还是 MTR 的 {@code RenderPSDAPGDoor}，只是把 door type 换成
 * {@code 2}（几何、UV、{@code open} 平移、门灯、暂停使用牌全部是 MTR 那一份）。
 *
 * <p>贴图同样实现 {@link IXiamenTextureNamespace}，把 {@code mtr:/apg_door_*} 换成模组自带的
 * {@code mtrlte:/apg_door_*}（含 {@code apg_door_light_on/off}）；缺图自动退回资源包那份。
 */
public class RenderPsdApgDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase>
        implements IXiamenTextureNamespace {

    @Override
    public boolean rendersOutsideBoundingBox(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity) {
        return true;
    }

    /** MTR 的 door type：2 = APG（{@code apg_door_<half>_<side>.png}，无吊板、2 格高）。 */
    private static final int TYPE = 2;

    public RenderPsdApgDoor(BlockEntityRendererFactory.Context context) {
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
