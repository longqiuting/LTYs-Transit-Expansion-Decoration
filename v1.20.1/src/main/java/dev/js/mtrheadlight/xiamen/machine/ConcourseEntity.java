package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

final class ConcourseEntity extends BlockEntity {
    private ExitData data=ExitData.EMPTY;
    private String imageKey;
    ConcourseEntity(BlockPos pos,BlockState state){super(XiamenMachines.concourseType,pos,state);
        if(state.getBlock() instanceof LobbyBoard board)data=LobbyBoard.sample(board.style);
    }
    boolean editable(){return getCachedState().isOf(XiamenMachines.exitInfo)||getCachedState().getBlock() instanceof LobbyBoard;}
    ExitData data(){return data;}
    String imageKey(){
        if(imageKey==null)imageKey=keyFor(data);
        return imageKey;
    }
    static String keyFor(ExitData data){
        return "exit/"+UUID.nameUUIDFromBytes(String.join("\n",data.fields()).getBytes(StandardCharsets.UTF_8));
    }
    void change(ExitData next){
        if(data.equals(next))return;
        data=next;
        imageKey=null;
        markDirty();
        if(world!=null)world.updateListeners(pos,getCachedState(),getCachedState(),Block.NOTIFY_LISTENERS);
    }
    @Override protected void writeNbt(NbtCompound tag){
        super.writeNbt(tag);
        if(editable())data.write(tag);
    }
    @Override public void readNbt(NbtCompound tag){super.readNbt(tag);data=ExitData.read(tag);imageKey=null;}
    @Override public NbtCompound toInitialChunkDataNbt(){return createNbt();}
    @Override public BlockEntityUpdateS2CPacket toUpdatePacket(){return BlockEntityUpdateS2CPacket.create(this);}
}
