package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.List;

final class LobbyBoard extends XiamenMachineBlock implements BlockEntityProvider {
    final int style;
    LobbyBoard(Settings settings,int style){
        super(settings.nonOpaque(),style==ConcourseNet.NOTICE?new double[]{3.38,12.62,3.38,12.62}:new double[]{1.35,14.65,3,13},
                style==ConcourseNet.NOTICE?new double[]{.35,15.65,6.3,9.86}:new double[]{1.35,14.65,7.32,8.68},null);
        this.style=style;
    }
    static ExitData sample(int style){
        return switch(style){
            case ConcourseNet.NOTICE -> new ExitData(List.of("公告","Notice","","","CB4824","","","尊敬的乘客：","工作日 6:30 前、22:30 后", "无需购票，使用易通卡刷卡", "进站免费乘车。","","","",""));
            case ConcourseNet.CHANGE -> new ExitData(List.of("→","出站","3、4、5A、5B号口","1","E76A24","","","","","","","","","",""));
            default -> new ExitData(List.of("→","出站","6、7A、7B号口","","E76A24","","","","","","","","","",""));
        };
    }
    @Override public BlockEntity createBlockEntity(BlockPos p,BlockState s){return s.get(HALF)==DoubleBlockHalf.LOWER?new ConcourseEntity(p,s):null;}
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
        if(hand!=Hand.MAIN_HAND || !player.getMainHandStack().isOf(mtr.Items.BRUSH.get()))return ActionResult.PASS;
        if(player instanceof ServerPlayerEntity server)ConcourseNet.open(server,lowerPos(s,p));
        return ActionResult.success(w.isClient);
    }
}
