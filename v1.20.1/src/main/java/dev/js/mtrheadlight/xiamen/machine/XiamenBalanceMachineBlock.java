package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Two-block reader and top-up terminal. */
public class XiamenBalanceMachineBlock extends XiamenMachineBlock implements BlockEntityProvider {

    public XiamenBalanceMachineBlock(AbstractBlock.Settings settings) {
        this(settings,false);
    }

    XiamenBalanceMachineBlock(AbstractBlock.Settings settings,boolean metro) {
        super(screenGlow(settings),metro?new double[]{3.2,12.8,5.3,12.03}:new double[]{3,13,1.3,14.38},
                metro?new double[]{3.2,12.8,5.3,10.154}:new double[]{3,13,1.3,14.36},null);
        if(metro){
            // Same two gradients as the front skins. Keep the back vertical.
            double[] lower=new double[16],upper=new double[16];
            for(int i=0;i<16;i++){
                lower[i]=9.84+.145*(i+1-.94)+(i>=11 && i<=13?.12:0);
                upper[i]=10.154-.135*i;
            }
            setCabinetProfile(false,3.2,12.8,5.3,lower);
            setCabinetProfile(true,3.2,12.8,5.3,upper);
            return;
        }
        setCabinetProfile(false,3,13,1.3,12.4,11.63,11.2,11.85,12.77,13.82,14.38,14.36);
        setCabinetProfile(true,3,13,1.3,14.36,13.35,12.52,11.69,10.87,10.03,9.12,8.37);
    }

    @Override public net.minecraft.item.Item asItem() {
        var current = XiamenMachines.balance();
        return current == null || current == this || this == XiamenMachines.metroProcessor ? super.asItem() : current.asItem();
    }

    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new XiamenBalanceMachineBlockEntity(pos, state);
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        // 客户端只做挥手：余额只有服务端的记分板是权威。
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        // 「嘟」一声：用玩家提供的读卡器提示音（assets/mtrlte/sounds/ticket_processor_entry.ogg）。
        world.playSound(null, pos,
                net.minecraft.sound.SoundEvent.of(new net.minecraft.util.Identifier("mtrlte", "ticket_processor_entry")),
                net.minecraft.sound.SoundCategory.BLOCKS, 0.7F, 1.0F);
        if (player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
            dev.js.mtrheadlight.machine.FareService.open(serverPlayer, lowerPos(state, pos));
        }
        return ActionResult.SUCCESS;
    }
}
