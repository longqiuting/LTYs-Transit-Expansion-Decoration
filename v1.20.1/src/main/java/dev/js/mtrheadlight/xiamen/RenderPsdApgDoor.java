package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.client.RenderDistance;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;

/** Fuzhou uses a flush sliding leaf. Other half-height leaves retain their MTR models. */
public class RenderPsdApgDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase>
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
        var world = entity.getWorld();
        if (world == null || entity.isRemoved()) return;
        var state = world.getBlockState(entity.getPos());
        if (!(state.getBlock() instanceof XiamenPsdBlocks.ApgDoor door)) return;
        String variant = XiamenTextures.doorVariant(world, entity.getPos(), state, door.line());
        String color = XiamenDoorLights.colorFor(door, entity.getPos());
        boolean custom = XiamenTextures.useModTextures && door.line() == XiamenLine.FZ;
        XiamenTextures.withVariant(variant, color, () -> {
            if (custom) SlidingLeaf.draw(entity, state, matrices, vertexConsumers, light, overlay, true);
            else drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay);
        });
        if (XiamenTextures.useModTextures)
            DoorIndicator.sliding(entity, state, door.line(), color, matrices, vertexConsumers, light, true);
    }

    /** 真正调用 MTR 渲染器的那一步（放在独立方法里：lambda 体内不能用 {@code super}）。 */
    private void drawInMtr(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta,
                           MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
    }
}
