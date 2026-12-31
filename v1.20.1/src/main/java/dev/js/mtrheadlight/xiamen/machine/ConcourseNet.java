package dev.js.mtrheadlight.xiamen.machine;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

final class ConcourseNet {
    static final Identifier ID=new Identifier("mtrlte","concourse");
    static final int EDIT=0,VIEW=1,TERMINAL=2,DIRECTORY=3,CHANGE=4,NOTICE=5;
    private record Session(WeakReference<ConcourseEntity> anchor,ExitData before,long expires) {}
    private static final Map<ServerPlayerEntity,Session> OPEN=new WeakHashMap<>();
    private static ConcourseEntity target(ServerPlayerEntity player,BlockPos pos,boolean edit){
        var world=player.getWorld();
        if(!player.isAlive() || !pos.isWithinDistance(player.getPos(),8) || !world.isChunkLoaded(pos)
                || !(world.getBlockEntity(pos) instanceof ConcourseEntity anchor))return null;
        if(edit && (!anchor.editable() || player.isSpectator()
                || !player.canModifyBlocks() || !player.isHolding(mtr.Items.BRUSH.get())
                || !world.canPlayerModifyAt(player,pos) || !world.canPlayerModifyAt(player,pos.up())))return null;
        return anchor;
    }
    static void open(ServerPlayerEntity player,BlockPos pos){
        var anchor=target(player,pos,false);
        if(anchor==null || !ServerPlayNetworking.canSend(player,ID))return;
        OPEN.remove(player);
        int mode=anchor.editable()?VIEW:TERMINAL;
        var block=anchor.getCachedState().getBlock();
        if(block instanceof LobbyBoard && target(player,pos,true)==null)return;
        if(mode==VIEW && target(player,pos,true)!=null){
            mode=block instanceof LobbyBoard board?board.style:EDIT;
            OPEN.put(player,new Session(new WeakReference<>(anchor),anchor.data(),player.getWorld().getTime()+12000));
        }
        var buf=PacketByteBufs.create();
        buf.writeByte(mode);
        buf.writeBlockPos(pos);
        if(mode!=TERMINAL)anchor.data().send(buf);
        ServerPlayNetworking.send(player,ID,buf);
    }
    static PacketByteBuf packet(BlockPos pos,ExitData data){
        var buf=PacketByteBufs.create();buf.writeBlockPos(pos);data.send(buf);return buf;
    }
    static void register(){
        ServerPlayNetworking.registerGlobalReceiver(ID,(server,player,handler,buf,sender)->{
            try {
                BlockPos pos=buf.readBlockPos();
                ExitData data=ExitData.receive(buf);
                if(!buf.isReadable())server.execute(()->save(player,pos,data));
            }catch(RuntimeException invalid){ /* Malformed or oversized edits are discarded. */ }
        });
    }
    private static void save(ServerPlayerEntity player,BlockPos pos,ExitData data){
        Session session=OPEN.remove(player);
        var anchor=target(player,pos,true);
        if(session==null || anchor==null || session.anchor().get()!=anchor || !session.before().equals(anchor.data())
                || player.getWorld().getTime()>session.expires()){
            player.sendMessage(Text.translatable("screen.mtrlte.exit_info.expired"),true);
            return;
        }
        anchor.change(data);
        player.sendMessage(Text.translatable("screen.mtrlte.exit_info.saved"),true);
    }
}
