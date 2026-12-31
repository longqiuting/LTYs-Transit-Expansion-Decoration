package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import mtr.block.BlockLiftDoor;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.mappings.BlockEntityMapper;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.*;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.*;
import java.util.ArrayList;
import java.util.List;

public final class StationFixtures {
    private StationFixtures() {}
    static BlockEntityType<Part> type;
    static BlockEntityType<Leaf> liftType;
    static EntityType<Seat> seatType;
    private static Item liftItem,oddLiftItem;
    enum Kind { NAME, MAP, AED, BENCH, LEFT, MIDDLE, RIGHT, WINDOW, SOLID, FIRE, POST, CROSSBAR, TRANSFER;
        boolean seat(){return this==BENCH || this==LEFT || this==MIDDLE || this==RIGHT;}
    }
    private static Identifier id(String path){return new Identifier("mtrlte","xiamen_"+path);}
    private static AbstractBlock.Settings metal(){return AbstractBlock.Settings.create().strength(1.2f).nonOpaque().sounds(BlockSoundGroup.METAL);}
    private static Item add(String name, Block block){
        Registry.register(Registries.BLOCK,id(name),block);
        return Registry.register(Registries.ITEM,id(name),block instanceof Single single && (single.kind==Kind.TRANSFER || single.kind==Kind.NAME)?new SignStyle.StyleItem(single):new BlockItem(block,new Item.Settings()));
    }
    public static void register(){
        var name=new Single(Kind.NAME);var map=new Tall(Kind.MAP);var aed=new Tall(Kind.AED);
        var seat=new Single(Kind.BENCH);var window=new Bin(Kind.WINDOW);var solid=new Bin(Kind.SOLID);
        var left=new Single(Kind.LEFT);var mid=new Single(Kind.MIDDLE);var right=new Single(Kind.RIGHT);
        SignStyle.register();
        HangingSign.register();
        var fire=new Tall(Kind.FIRE);var post=new Single(Kind.POST);var beam=new Single(Kind.CROSSBAR);
        var transfer=new Single(Kind.TRANSFER);
        var fixtures=List.of(FreightCart.register(),add("fire_cart",fire),add("post",post),add("crossbar",beam),
                add("transfer",transfer),add("calligraphy",name),add("vertical_map",map),add("aed",aed),
                add("bench_left",left),add("bench_middle",mid),add("bench_right",right),add("bench",seat),
                add("bin_window",window),add("bin_solid",solid));
        type=Registry.register(Registries.BLOCK_ENTITY_TYPE,id("station_fixture"),
                FabricBlockEntityTypeBuilder.create(Part::new,fire,post,beam,transfer,name,map,aed,seat,left,mid,right,window,solid).build());
        seatType=Registry.register(Registries.ENTITY_TYPE,id("bench_seat"),FabricEntityTypeBuilder.<Seat>create(SpawnGroup.MISC,Seat::new)
                .dimensions(EntityDimensions.fixed(.12f,.12f)).trackRangeBlocks(48).trackedUpdateRate(10).build());
        var lift=Registry.register(Registries.BLOCK,id("lift_door"),new Lift());
        liftItem=Registry.register(Registries.ITEM,id("lift_door"),new PsdAPGItem(lift,PsdAPGItem.Kind.APG_DOOR,new Item.Settings()));
        var odd=Registry.register(Registries.BLOCK,id("lift_door_odd"),new OddLift());
        oddLiftItem=Registry.register(Registries.ITEM,id("lift_door_odd"),new PsdAPGItem(odd,PsdAPGItem.Kind.APG_DOOR,new Item.Settings()));
        liftType=Registry.register(Registries.BLOCK_ENTITY_TYPE,id("lift_door"),FabricBlockEntityTypeBuilder.create(Leaf::new,lift,odd).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,XiamenObjects.CORE_TAB_ID))
                .register(entries->{for(var fixture:fixtures)entries.add(fixture);});
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,new Identifier("mtr","mtr_escalators_lifts")))
                .register(entries->{entries.add(liftItem);entries.add(oddLiftItem);});
    }
    static final class Lift extends BlockLiftDoor {
        Lift(){if(getDefaultState().contains(TEMP))setDefaultState(getDefaultState().with(TEMP,false));}
        @Override public BlockEntityMapper createBlockEntity(BlockPos pos,BlockState state){return new Leaf(pos,state);}
        @Override public Item asItem(){return liftItem==null?Items.AIR:liftItem;}
    }
    static final class OddLift extends mtr.block.BlockLiftDoorOdd {
        OddLift(){if(getDefaultState().contains(TEMP))setDefaultState(getDefaultState().with(TEMP,false));}
        @Override public BlockEntityMapper createBlockEntity(BlockPos pos,BlockState state){return new Leaf(pos,state);}
        @Override public Item asItem(){return oddLiftItem==null?Items.AIR:oddLiftItem;}
    }
    static final class Leaf extends BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase {
        Leaf(BlockPos pos,BlockState state){super(liftType,pos,state);}
    }
    private static ActionResult edit(World w,BlockPos pos,PlayerEntity player,Hand hand){
        if(hand!=Hand.MAIN_HAND || !player.getMainHandStack().isOf(mtr.Items.BRUSH.get()))return ActionResult.PASS;
        BrtFitting.openBoard(w,pos,player);return ActionResult.SUCCESS;
    }
    static final class Tall extends XiamenMachineBlock implements BlockEntityProvider {
        final Kind kind;
        Tall(Kind kind){
            super(metal(),kind==Kind.MAP?new double[]{1.44,14.56,0,.74}:kind==Kind.FIRE?new double[]{2.3,13.7,1,15}:new double[]{3.45,12.55,3.5,12.5},
                    kind==Kind.MAP?new double[]{1.44,14.56,0,.74}:kind==Kind.FIRE?new double[]{3.5,12.5,2,6}:new double[]{4.53,11.47,5.1,11.58},null);
            this.kind=kind;
        }
        @Override public BlockEntity createBlockEntity(BlockPos pos,BlockState s){return s.get(HALF)==DoubleBlockHalf.LOWER?new Part(pos,s):null;}
        @Override public BlockState getPlacementState(ItemPlacementContext c){
            var s=super.getPlacementState(c);
            if(s==null || !c.getWorld().getWorldBorder().contains(c.getBlockPos().up()))return null;
            if(kind==Kind.MAP && c.getSide().getAxis().isHorizontal())s=s.with(FACING,c.getSide());
            return s;
        }
        @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
            return kind==Kind.MAP?edit(w,lowerPos(s,p),player,hand):ActionResult.PASS;
        }
    }
    static final class Bin extends Single implements BinFill {
        Bin(Kind k){super(k);setDefaultState(getDefaultState().with(FILLED,0));}
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){super.appendProperties(b);b.add(FILLED);}
        @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand h,BlockHitResult hit){return BinFill.deposit(s,w,p,player,h);}
        @Override public boolean hasRandomTicks(BlockState s){return s.get(FILLED)>0;}
        @Override public void randomTick(BlockState s,net.minecraft.server.world.ServerWorld w,BlockPos p,net.minecraft.util.math.random.Random random){BinFill.decay(s,w,p);}
    }
    static class Single extends HorizontalFacingBlock implements BlockEntityProvider {
        final Kind kind;
        private final VoxelShape[] shapes=new VoxelShape[4];
        Single(Kind kind){
            super(kind==Kind.NAME || kind==Kind.TRANSFER?metal().noCollision():metal());this.kind=kind;
            double x=kind==Kind.NAME?0:kind.seat()?.08:.45,z=kind==Kind.NAME?0:kind.seat()?2.9:4.86;
            double u=16-x,w=kind==Kind.NAME?.6:16-z,h=kind==Kind.NAME?16:kind.seat()?8.2:15.2;
            double y=0;
            if(kind==Kind.TRANSFER){x=1;u=15;z=0;w=16;h=.13;}
            if(kind==Kind.POST){x=z=6.5;u=w=9.5;h=16;}
            if(kind==Kind.CROSSBAR){x=0;u=16;z=6.55;w=9.45;y=0;h=1.22;}
            for(int i=0;i<4;i++){
                shapes[i]=Block.createCuboidShape(x,y,z,u,h,w);
                double a=x,b=u;x=16-w;u=16-z;z=a;w=b;
            }
        }
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder){builder.add(FACING);}
        @Override public BlockEntity createBlockEntity(BlockPos p,BlockState s){return new Part(p,s);}
        @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx){return shapes[XiamenMachineBlock.blockRotation(s.get(FACING))/90];}
        @Override public BlockState getPlacementState(ItemPlacementContext c){
            var d=c.getHorizontalPlayerFacing().getOpposite();
            if(kind==Kind.NAME){
                var neighbor=c.getWorld().getBlockState(c.getBlockPos().offset(c.getSide().getOpposite()));
                if(neighbor.isOf(this) && neighbor.get(FACING).getAxis()!=c.getSide().getAxis())d=neighbor.get(FACING);
                else if(c.getSide().getAxis().isHorizontal())d=c.getSide();
            }
            return getDefaultState().with(FACING,d);
        }
        @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
            if((kind==Kind.TRANSFER || kind==Kind.NAME) && w.getBlockEntity(p) instanceof Part part){
                part.style=SignStyle.read(stack.getNbt(),kind==Kind.TRANSFER);
                if(kind==Kind.TRANSFER && placer!=null){
                    float front=s.get(FACING).getOpposite().asRotation();
                    part.style=part.style.withAngle(Math.floorMod(Math.round((placer.getYaw()-front)/45f),8));
                }
                part.markDirty();
                if(!w.isClient)w.updateListeners(p,s,s,Block.NOTIFY_LISTENERS);
            }
        }
        @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
            if((kind==Kind.TRANSFER || kind==Kind.NAME) && player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())){
                if(player instanceof net.minecraft.server.network.ServerPlayerEntity server)SignStyle.open(server,hand,p,kind==Kind.TRANSFER);
                return ActionResult.SUCCESS;
            }
            if(!kind.seat() || hand!=Hand.MAIN_HAND || player.isSneaking() || !player.getMainHandStack().isEmpty())return ActionResult.PASS;
            if(!w.isClient && !player.hasVehicle() && !player.isSpectator() && player.isAlive() && p.isWithinDistance(player.getPos(),5)
                    && w.getOtherEntities((Entity)null,new Box(p),e->e instanceof Seat).isEmpty()){
                var seat=new Seat(seatType,w);seat.setPosition(p.getX()+.5,p.getY()+.46,p.getZ()+.5);
                seat.setYaw(s.get(FACING).asRotation());
                if(w.spawnEntity(seat) && !player.startRiding(seat))seat.discard();
            }
            return ActionResult.SUCCESS;
        }
    }
    /** Exists only while someone sits here. No ticking entity for an empty bench. */
    static final class Seat extends Entity {
        Seat(EntityType<? extends Seat> t,World w){super(t,w);noClip=true;setNoGravity(true);}
        @Override protected void initDataTracker(){}
        @Override protected void readCustomDataFromNbt(NbtCompound tag){}
        @Override protected void writeCustomDataToNbt(NbtCompound tag){}
        @Override public double getMountedHeightOffset(){return 0;}
        @Override protected boolean canAddPassenger(Entity e){return e instanceof PlayerEntity && !hasPassengers();}
        @Override public void tick(){
            super.tick();
            if(!getWorld().isClient && (!hasPassengers() || !(getWorld().getBlockState(getBlockPos()).getBlock() instanceof Single s) || !s.kind.seat()))discard();
        }
    }
    static final class Part extends BlockEntity implements PanelSelection.Host {
        private PanelSelection selection=PanelSelection.AUTO;
        SignStyle style;
        private boolean floor(){return getCachedState().getBlock() instanceof Single single && single.kind==Kind.TRANSFER;}
        Part(BlockPos pos,BlockState s){super(type,pos,s);style=floor()?SignStyle.FLOOR:SignStyle.NAME;}
        @Override public PanelSelection selection(){return selection;}
        @Override public void selection(PanelSelection value){selection=value;}
        @Override public void readNbt(NbtCompound n){super.readNbt(n);selection=PanelSelection.read(n);style=SignStyle.read(n,floor());}
        @Override public void writeNbt(NbtCompound n){super.writeNbt(n);selection.write(n);if(floor() || getCachedState().getBlock() instanceof Single a && a.kind==Kind.NAME)style.write(n);}
        @Override public NbtCompound toInitialChunkDataNbt(){return createNbt();}
        @Override public net.minecraft.network.packet.Packet<net.minecraft.network.listener.ClientPlayPacketListener> toUpdatePacket(){
            return net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket.create(this);
        }
    }
    static boolean matches(World w,BlockPos p,BlockState s){return w.isChunkLoaded(p) && w.getBlockState(p)==s;}
    /** A connected group uses a single uninterrupted rectangle, including during irregular placement.
     * Prefer the largest usable area, then the wider rectangle, then the lower left. */
    record Panel(BlockPos origin,Direction right,int width,int height,List<BlockPos> cells){}
    static Panel panel(World w,BlockPos p,BlockState s){
        Direction d=s.get(HorizontalFacingBlock.FACING).rotateYCounterclockwise();
        var one=new Panel(p,d,1,1,List.of(p));
        if(!(s.getBlock() instanceof Single b && b.kind==Kind.NAME))return one;
        var cells=new ArrayList<BlockPos>();var seen=new java.util.HashSet<BlockPos>();
        cells.add(p);seen.add(p);int minX=0,maxX=0,minY=0,maxY=0;
        Direction[] edges={d,d.getOpposite(),Direction.UP,Direction.DOWN};
        for(int i=0;i<cells.size();i++)for(var edge:edges){
            var q=cells.get(i).offset(edge);
            if(!seen.add(q) || !matches(w,q,s))continue;
            int dx=(q.getX()-p.getX())*d.getOffsetX()+(q.getZ()-p.getZ())*d.getOffsetZ(),dy=q.getY()-p.getY();
            minX=Math.min(minX,dx);maxX=Math.max(maxX,dx);minY=Math.min(minY,dy);maxY=Math.max(maxY,dy);
            if(maxX-minX>=64 || maxY-minY>=16)return one;
            cells.add(q);
        }
        var start=p.offset(d,minX).up(minY);int cols=maxX-minX+1,rows=maxY-minY+1;
        if(cols*rows==cells.size())return new Panel(start,d,cols,rows,cells);
        int[] heights=new int[cols];int best=0,bw=0,bh=0,bx=0,by=0;
        var filled=new java.util.HashSet<>(cells);
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){
            heights[x]=filled.contains(start.offset(d,x).up(y))?heights[x]+1:0;
            int h=heights[x];
            for(int left=x;left>=0 && h>0;left--){
                h=Math.min(h,heights[left]);int width=x-left+1,area=h*width;
                if(area>best || area==best && width>bw){best=area;bw=width;bh=h;bx=left;by=y+1-h;}
            }
        }
        return new Panel(start.offset(d,bx).up(by),d,bw,bh,cells);
    }
}
