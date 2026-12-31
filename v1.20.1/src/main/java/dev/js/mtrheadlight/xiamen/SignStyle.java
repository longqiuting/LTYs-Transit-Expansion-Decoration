package dev.js.mtrheadlight.xiamen;

import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.block.Block;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import java.util.*;
import static dev.js.mtrheadlight.xiamen.StationFixtures.*;

/** Both placed panels and their item stacks store compact, language-independent options. */
record SignStyle(int mode,int rgb,int option,long route){
    static final Identifier CHANNEL=new Identifier("mtrlte","fixture_style");
    static final SignStyle NAME=new SignStyle(2,0x101319,0,0), FLOOR=new SignStyle(0,0xe37539,0,0);
    private record Session(Object target,Hand hand,BlockPos pos,boolean floor,long until){}
    private static final Map<ServerPlayerEntity,Session> sessions=new WeakHashMap<>();
    private boolean valid(boolean floor){return mode>=0 && mode<=2 && (rgb&0xffffff)==rgb && option>=0 && option<(floor?8:3) && (floor || route==0);}
    static SignStyle read(NbtCompound n,boolean floor){
        var fallback=floor?FLOOR:NAME;
        if(n==null || !n.contains("LtedInk"))return fallback;
        var style=new SignStyle(n.getInt("LtedMode"),n.getInt("LtedInk"),n.getInt("LtedLayout"),n.getLong("LtedLine"));
        return style.valid(floor)?style:fallback;
    }
    void write(NbtCompound n){n.putInt("LtedMode",mode);n.putInt("LtedInk",rgb);n.putInt("LtedLayout",option);n.putLong("LtedLine",route);}
    void send(PacketByteBuf buf){buf.writeByte(mode);buf.writeInt(rgb);buf.writeByte(option);buf.writeLong(route);}
    static SignStyle receive(PacketByteBuf buf){return new SignStyle(buf.readByte(),buf.readInt(),buf.readByte(),buf.readLong());}
    static void open(ServerPlayerEntity player,Hand hand,BlockPos pos,boolean floor){
        if(player.isSpectator() || !player.isAlive() || !ServerPlayNetworking.canSend(player,CHANNEL))return;
        var world=player.getWorld();var stack=player.getStackInHand(hand);
        var target=pos==null?(Object)stack:world.getBlockEntity(pos);
        if(pos!=null && (!(target instanceof Part)|| !world.canPlayerModifyAt(player,pos) || !player.canModifyBlocks()))return;
        var style=target instanceof Part part?part.style:read(stack.getNbt(),floor);
        sessions.put(player,new Session(target,hand,pos,floor,world.getTime()+6000));
        var buf=PacketByteBufs.create();buf.writeBoolean(floor);buf.writeBoolean(pos!=null);style.send(buf);ServerPlayNetworking.send(player,CHANNEL,buf);
    }
    static void register(){
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL,(server,player,handler,buf,sender)->{
            if(buf.readableBytes()!=14 && buf.readableBytes()!=15)return;
            var style=receive(buf);boolean stations=buf.isReadable() && buf.readBoolean();
            server.execute(()->style.apply(player,stations));
        });
    }
    private void apply(ServerPlayerEntity player,boolean stations){
        var edit=sessions.remove(player);var world=player.getWorld();
        if(edit==null || !player.isAlive() || player.isSpectator() || world.getTime()>edit.until || !valid(edit.floor))return;
        if(route!=0){var data=mtr.data.RailwayData.getInstance(world);if(data==null || data.routes.stream().noneMatch(r->r.id==route && !r.isHidden))return;}
        var stack=player.getStackInHand(edit.hand);var pos=edit.pos;
        if(pos==null){
            if(stack!=edit.target || !(stack.getItem() instanceof StyleItem))return;
            write(stack.getOrCreateNbt());player.getInventory().markDirty();player.currentScreenHandler.sendContentUpdates();return;
        }
        if(!player.canModifyBlocks() || !stack.isOf(mtr.Items.BRUSH.get()) || !pos.isWithinDistance(player.getPos(),8)
                || !world.isChunkLoaded(pos) || world.getBlockEntity(pos)!=edit.target)return;
        var panel=StationFixtures.panel(world,pos,world.getBlockState(pos));
        for(var q:panel.cells())if(!world.canPlayerModifyAt(player,q) || !(world.getBlockEntity(q) instanceof Part))return;
        for(var q:panel.cells())if(world.getBlockEntity(q) instanceof Part part){
            part.style=edit.floor?withAngle(part.style.option()):this;part.markDirty();var state=part.getCachedState();world.updateListeners(q,state,state,Block.NOTIFY_LISTENERS);
        }
        if(stations && !edit.floor)BrtFitting.openBoard(world,pos,player);
    }
    SignStyle withAngle(int angle){return new SignStyle(mode,rgb,angle,route);}
    static final class StyleItem extends BlockItem {
        private final boolean floor;
        StyleItem(Single block){super(block,new Item.Settings());floor=block.kind==Kind.TRANSFER;}
        @Override public TypedActionResult<ItemStack> use(net.minecraft.world.World world,net.minecraft.entity.player.PlayerEntity p,Hand hand){
            if(p instanceof ServerPlayerEntity server)open(server,hand,null,floor);
            return TypedActionResult.success(p.getStackInHand(hand));
        }
    }
}
