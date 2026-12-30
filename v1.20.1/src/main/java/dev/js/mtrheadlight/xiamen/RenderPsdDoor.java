package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.client.RenderDistance;

import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/** Telescopic leaves run on two slim tracks. Ordinary leaves retain the MTR model. */
public class RenderPsdDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase>
        implements IXiamenTextureNamespace {

    @Override
    public boolean rendersOutsideBoundingBox(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    /** MTR 的 door type：0 = PSD（{@code psd_door_*_1.png}），1 = PSD 二代（{@code _2}），2 = APG，3/4 = 电梯门。 */
    private static final int TYPE = 0;


    public RenderPsdDoor(BlockEntityRendererFactory.Context context) {
        // 关键的一行：把 MTR 自己的渲染器叫来画我们的方块实体。
        super(context.getRenderDispatcher(), TYPE);
    }

    /**
     * 贴图命名空间：模组自带的那一份（{@code mtrlte:textures/block/psd_door_*}）。
     *
     * <p>MTR 的渲染器内部只会拼 {@code mtr:}，{@code RenderPsdDoorTextureMixin} 在
     * {@code new Identifier(...)} 之前拦下来问这个方法要命名空间。返回 {@code "mtrlte"} 时
     * {@link XiamenTextures} 还会逐张确认资源存在，缺图就自动退回 {@code mtr:}。
     */
    @Override
    public String lte$textureNamespace() {
        return XiamenTextures.MOD_NAMESPACE;
    }

    @Override
    public void render(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        var world = entity.getWorld();
        if (world == null || entity.isRemoved()) return;
        var state = world.getBlockState(entity.getPos());
        if (!(state.getBlock() instanceof XiamenPsdBlocks.Door door)) return;
        String variant = XiamenTextures.doorVariant(world, entity.getPos(), state, door.line());
        String color = XiamenDoorLights.colorFor(door, entity.getPos());
        boolean custom = XiamenTextures.useModTextures && state.get(BlockPSDAPGDoorBase.END);
        XiamenTextures.withVariant(variant, color, () -> {
            if (custom) SlidingLeaf.draw(entity, state, matrices, vertexConsumers, light, overlay, false);
            else drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay);
        });
        if (XiamenTextures.useModTextures)
            DoorIndicator.sliding(entity, state, door.line(), color, matrices, vertexConsumers, light, false);
    }

    /** 真正调用 MTR 渲染器的那一步（放在独立方法里：lambda 体内不能用 {@code super}）。 */
    private void drawInMtr(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta,
                           MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
    }
}
