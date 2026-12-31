package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.FuzhouService;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.entity.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

final class ConcourseRenderer implements BlockEntityRenderer<ConcourseEntity> {
    ConcourseRenderer(BlockEntityRendererFactory.Context context){}
    @Override public boolean rendersOutsideBoundingBox(ConcourseEntity entity){return true;}
    @Override public int getRenderDistance(){return RenderDistance.blocks();}
    @Override public boolean isInRenderDistance(ConcourseEntity entity,Vec3d camera){return RenderDistance.inRange(entity,camera);}
    static Identifier face(ExitData data,String key){return FuzhouService.sign(key,()->ExitArtwork.paint(data));}
    @Override public void render(ConcourseEntity entity,float tick,MatrixStack matrices,VertexConsumerProvider buffers,int light,int overlay){
        var state=entity.getCachedState();
        var block=state.getBlock();
        boolean board=block instanceof LobbyBoard,notice=board && ((LobbyBoard)block).style==ConcourseNet.NOTICE;
        boolean exit=block instanceof ConcourseBlock c && c.exit;
        String model=board?(notice?"xm_notice":"xm_directory"):exit?"brt_exit_information":"brt_passenger_terminal";
        var mesh=RawModelJson.get(RawModelJson.id(model));
        if(mesh==null)return;
        matrices.push();
        try {
            matrices.translate(.5,0,.5);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.get(XiamenMachineBlock.FACING).asRotation()));
            matrices.translate(-.5,0,-.5);
            RawModelRenderer.render(matrices,buffers.getBuffer(RawModelRenderer.cutoutLayer(mesh)),mesh,light,overlay);
            if(board || exit){
                var panel=RawModelJson.get(RawModelJson.id(board?model+"_face":"brt_exit_face"));
                if(panel==null)return;
                var id=board?FuzhouService.sign(model+"/"+entity.imageKey(),()->ExitArtwork.board(entity.data(),notice))
                        :face(entity.data(),entity.imageKey());
                if(id!=null)RawModelRenderer.render(matrices,buffers.getBuffer(RenderLayer.getEntityCutout(id)),panel,light,overlay,!board);
            }
        }finally{matrices.pop();}
    }
}
