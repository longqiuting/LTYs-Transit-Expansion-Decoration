// 方速厦门屏蔽门的玻璃板渲染器：一块方块画「左半 + 右半」两组几何，按 facing 绕 Y 转一次。
package dev.js.mtrheadlight.xiamen.fangsu;

import dev.js.mtrheadlight.client.RenderDistance;

import net.minecraft.block.BlockState;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.world.World;


public class FangsuPsdGlassRenderer implements BlockEntityRenderer<FangsuPsdGlassBlock.FangsuPsdGlassEntity> {

    @Override
    public boolean rendersOutsideBoundingBox(final FangsuPsdGlassBlock.FangsuPsdGlassEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final FangsuPsdGlassBlock.FangsuPsdGlassEntity entity, final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    public FangsuPsdGlassRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(final FangsuPsdGlassBlock.FangsuPsdGlassEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();
        if (!(state.getBlock() instanceof FangsuPsdGlassBlock block)) {
            return;
        }
        if(world==null)return;
        var f=FangsuPsdDraw.facingOf(state);
        var right=f.rotateYClockwise();
        dev.js.mtrheadlight.xiamen.BrtRenderer.glass(edge(state,world.getBlockState(entity.getPos().offset(right,-1)),true),
                edge(state,world.getBlockState(entity.getPos().offset(right)),false),f,matrices,vertexConsumers,light,overlay);
    }
    private static String edge(BlockState s,BlockState near,boolean left){
        if(near.isOf(s.getBlock()) && near.get(FangsuPsdGlassBlock.FACING)==s.get(FangsuPsdGlassBlock.FACING)
                && FangsuPsdGlassBlock.joined(s,left) && FangsuPsdGlassBlock.joined(near,!left))return "glass";
        return near.getBlock() instanceof FangsuPsdDoorBlock && BrtUpper.high(near.getBlock())
                && near.get(FangsuPsdGlassBlock.FACING)==s.get(FangsuPsdGlassBlock.FACING)?"door":"frame";
    }
}
