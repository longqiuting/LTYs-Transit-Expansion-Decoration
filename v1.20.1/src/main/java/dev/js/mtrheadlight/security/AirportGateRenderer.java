package dev.js.mtrheadlight.security;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public final class AirportGateRenderer implements BlockEntityRenderer<AirportGateEntity> {
    private static final Identifier FRAME=id("frame"), GLASS=id("glass");
    private static final Identifier[] SIGNAL={id("idle"),id("open"),id("alert"),id("scan")};
    private static final Identifier[] WIDE_SIGNAL={id("wide_idle"),id("wide_open"),id("wide_alert"),id("wide_scan")};
    private static final Identifier[] EDGE={id("west_edge"),id("east_edge")};
    private static final Identifier[] GOLD={id("west_gold"),id("east_gold")};
    private static final Identifier[] PANE={id("west"),id("east")};
    private static Identifier id(String part) { return RawModelJson.id("xiangan_"+part); }

    public AirportGateRenderer(BlockEntityRendererFactory.Context context) {}
    @Override public boolean rendersOutsideBoundingBox(AirportGateEntity entity) { return true; }
    @Override public int getRenderDistance() { return RenderDistance.blocks(); }
    @Override public boolean isInRenderDistance(AirportGateEntity e, Vec3d eye) { return RenderDistance.inRange(e,eye); }

    @Override public void render(AirportGateEntity gate, float delta, MatrixStack m, VertexConsumerProvider out,
                                 int light, int overlay) {
        var world=gate.getWorld();
        if (world==null) return;
        var state=world.getBlockState(gate.getPos());
        if (!(state.getBlock() instanceof AirportGate) || state.get(AirportGate.REAR)) return;
        int signal=state.get(AirportGate.SIGNAL);
        gate.animate(signal,world.getTime()+(double)delta);
        m.push();
        m.translate(.5,0,.5);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.get(HorizontalFacingBlock.FACING).getOpposite().asRotation()));
        m.translate(-.5,0,-.5);
        boolean wide=state.getBlock() instanceof WideAirportGate;
        draw(wide?id("wide_frame"):FRAME,m,out,light,overlay,false,false);
        draw((wide?WIDE_SIGNAL:SIGNAL)[signal],m,out,light,overlay,true,false);
        for (int pass=0;pass<3;pass++) {
            boolean glass=pass==2;
            if (glass) draw(wide?id("wide_glass"):GLASS,m,out,light,overlay,false,true);
            for (int end=0;end<2;end++) {
                double z=(end==0?AirportGate.ENTRANCE:AirportGate.EXIT)/16;
                float angle=gate.angle(end)*(end==0?-1:1);
                for (int i=0;i<2;i++) {
                    double pivot=(i==0?2.26:13.74)/16;
                    m.push();
                    m.translate(pivot+(wide?i:0),0,z);
                    m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(i==0?-angle:angle));
                    // Retract the telescopic portion as the leaf swings into the cabinet.
                    if(wide)m.scale(1+(8f/5.66f)*(1-Math.abs(angle)/90),1,1);
                    m.translate(-pivot,0,-.5);
                    draw((glass?PANE:pass==0?EDGE:GOLD)[i],m,out,light,overlay,pass==0,glass);
                    m.pop();
                }
            }
        }
        m.pop();
    }

    private static void draw(Identifier id, MatrixStack m, VertexConsumerProvider out, int light, int overlay,
                             boolean lit, boolean glass) {
        var mesh=RawModelJson.get(id);
        if (mesh==null) return;
        var layer=glass?RenderLayer.getEntityTranslucentCull(mesh.texture()):RawModelRenderer.cutoutLayer(mesh);
        RawModelRenderer.render(m,out.getBuffer(layer),mesh,light,overlay,lit,1,1,1,glass?.22f:1);
    }
}
