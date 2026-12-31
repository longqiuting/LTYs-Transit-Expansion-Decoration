// 票务处理机的渲染器：按 HALF 选 bottom / top 两份原始模型，各画自己那一格。
package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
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

/** Draw the two halves of the self-service terminal with the same mesh for both saved IDs. */
public class XiamenBalanceMachineRenderer implements BlockEntityRenderer<XiamenBalanceMachineBlockEntity> {

    @Override
    public boolean rendersOutsideBoundingBox(final XiamenBalanceMachineBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final XiamenBalanceMachineBlockEntity entity, final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    private static final String MODEL_BASE = "brt_processor_";

    public XiamenBalanceMachineRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(final XiamenBalanceMachineBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();
        if (!(state.getBlock() instanceof XiamenBalanceMachineBlock)) {
            return;
        }

        final boolean upper = state.contains(XiamenMachineBlock.HALF)
                && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER;
        final RawMesh mesh = RawModelJson.get(RawModelJson.id((state.isOf(XiamenMachines.metroProcessor) ? "brt_metro_processor_" : MODEL_BASE) + (upper ? "top" : "bottom")));
        if (mesh == null) {
            return;
        }

        final VertexConsumer consumer =
                vertexConsumers.getBuffer(RawModelRenderer.cutoutLayer(mesh));

        matrices.push();
        matrices.translate(0.5D, 0.0D, 0.5D);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.get(HorizontalFacingBlock.FACING).asRotation()));
        matrices.translate(-0.5D, 0.0D, -0.5D);
        RawModelRenderer.render(matrices, consumer, mesh, light, overlay);
        matrices.pop();
    }
}
