package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlock;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlockEntity;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdGlassBlock;
import dev.js.mtrheadlight.xiamen.fangsu.BrtUpper;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;

/** North faces the road, matching FangsuPsdPlacement. Paired signs and barriers expose one left-anchored item. */
public class BrtFitting extends HorizontalFacingBlock implements BlockEntityProvider {
    static final Identifier OPEN = id("brt_ad_open"), SAVE = id("brt_ad_save");
    static final BooleanProperty REVERSE = BooleanProperty.of("reverse");
    static BlockEntityType<Part> type;
    private static BrtFitting fascia;
    private static final BooleanProperty ATTACHED=BooleanProperty.of("attached");
    private static final class Fascia extends BrtFitting {
        // Lighting may run while this chunk is still being built. The partial,
        // non-waterlogged panel always passes skylight, regardless of its neighbours.
        @Override public boolean isTransparent(BlockState state, BlockView world, BlockPos pos) { return true; }
        @Override public VoxelShape getCullingShape(BlockState state, BlockView world, BlockPos pos) { return VoxelShapes.empty(); }
        Fascia(){super("fascia");setDefaultState(getDefaultState().with(ATTACHED,false).with(StandaloneEnd.LABEL,0));}
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){
            super.appendProperties(b);b.add(StandaloneEnd.LABEL,ATTACHED);
        }
        @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction dir,BlockState next,
                  net.minecraft.world.WorldAccess world,BlockPos pos,BlockPos near){
            if(dir==Direction.DOWN && s.get(ATTACHED) && !(next.getBlock() instanceof BrtUpper || next.getBlock() instanceof BrtEnd))
                return net.minecraft.block.Blocks.AIR.getDefaultState();
            return s;
        }
    }
    public static boolean endBase(BlockState s) { return s.getBlock() instanceof BrtEnd && s.get(ReturnWall.PART)==0; }
    static boolean extended(BlockView w,BlockPos pos) {
        var base=w.getBlockState(pos.down(3));
        return endBase(base) || BrtUpper.extendedBase(base);
    }
    // The lower half of the fascia shares the third cell with the top of the moving leaf.
    private static final VoxelShape[] LOWER_COVER=new VoxelShape[4];
    static { for(int i=0;i<4;i++) LOWER_COVER[i]=box(i,0,8,.4,16,16,5.6); }
    public static VoxelShape withCover(VoxelShape leaf,BlockView w,BlockPos p) {
        if(w==null)return leaf;
        var header=w.getBlockState(p.up());
        if(!(header.getBlock() instanceof Fascia))return leaf;
        var cover=LOWER_COVER[(header.get(FACING).getHorizontal()+2)%4];
        var section=w.getBlockState(p);
        if(section.getBlock() instanceof BrtEnd end && end.corner())
            cover=VoxelShapes.union(cover,end.sideCover(header.get(FACING),8));
        return leaf.isEmpty()?cover:VoxelShapes.union(leaf,cover);
    }
    public static boolean hitsCover(World w,BlockPos p,BlockHitResult hit) {
        return hit.getPos().y>=p.getY()+.5 && w.getBlockState(p.up()).getBlock() instanceof Fascia;
    }
    public static boolean isFascia(BlockState s){return s.getBlock() instanceof Fascia;}
    public static boolean room(ItemPlacementContext ctx,BlockPos pos){
        World w=ctx.getWorld();
        return !w.isOutOfHeightLimit(pos) && w.getWorldBorder().contains(pos) && w.getBlockState(pos).isAir()
                && (ctx.getPlayer()==null || w.canPlayerModifyAt(ctx.getPlayer(),pos));
    }
    public static void attach(World w,BlockPos bottom,Direction f){
        if(!w.isClient && w.getBlockState(bottom.up(3)).isAir())
            w.setBlockState(bottom.up(3),fascia.getDefaultState().with(FACING,f).with(ATTACHED,true),NOTIFY_ALL);
    }
    final String kind;
    final boolean right, sign;
    private final VoxelShape[] shapes = new VoxelShape[4];
    static final class Part extends BlockEntity {
        String logo="";
        public void setLogo(String value) {
            if (!dev.js.mtrheadlight.xiamen.BrtFitting.validAd(value) || logo.equals(value)) return;
            logo = value;
            markDirty();
            if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
        }
        @Override public void readNbt(net.minecraft.nbt.NbtCompound nbt) {
            super.readNbt(nbt);
            String value=nbt.getString("BarrierLogo");
            logo=dev.js.mtrheadlight.xiamen.BrtFitting.validAd(value) ? value : "";
        }
        @Override public void writeNbt(net.minecraft.nbt.NbtCompound nbt) {
            super.writeNbt(nbt);
            if (!logo.isEmpty()) nbt.putString("BarrierLogo",logo);
        }
        @Override public net.minecraft.nbt.NbtCompound toInitialChunkDataNbt() { return createNbt(); }
        @Override public net.minecraft.network.packet.Packet<net.minecraft.network.listener.ClientPlayPacketListener> toUpdatePacket() {
            return net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket.create(this);
        }
        long checkAt;
        int span=1, slice;
        Part(BlockPos pos, BlockState state) { super(type,pos,state); }
    }
    private static Identifier id(String path) { return new Identifier("mtrlte",path); }
    /** A mitered return connects the west and south edges when facing north. */
    private static final class RailCorner extends BrtFitting {
        private final VoxelShape[] outline = new VoxelShape[4], guard = new VoxelShape[4];
        RailCorner(String kind) {
            super(kind);
            boolean sheet = kind.equals("perforated_corner");
            for (int i=0; i<4; i++) {
                outline[i] = bend(i, sheet ? 1.28 : 3, sheet ? 4.3 : 5, 18);
                if (sheet) outline[i] = VoxelShapes.union(outline[i],
                        box(i,0,12.27,3.7,10.43,13.55,6.43), box(i,9.57,12.27,5.57,12.3,13.55,16));
                guard[i] = bend(i, sheet ? .75 : 3, sheet ? 6.5 : 5, 24);
            }
        }
        private static VoxelShape bend(int i, double outer, double inner, double height) {
            return VoxelShapes.union(box(i,0,0,outer,16-outer,height,inner),
                    box(i,16-inner,0,inner,16-outer,height,16));
        }
        @Override public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return outline[(state.get(FACING).getHorizontal()+2)%4];
        }
        @Override public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return guard[(state.get(FACING).getHorizontal()+2)%4];
        }
    }
    BrtFitting(String kind) {
        super((kind.equals("fascia")?Block.Settings.create().dynamicBounds():Block.Settings.create()).strength(2).sounds(BlockSoundGroup.METAL).nonOpaque());
        this.kind=kind;
        right=kind.endsWith("_right");
        sign=kind.startsWith("direction_") || kind.startsWith("station_") || kind.startsWith("map_");
        setDefaultState(getDefaultState().with(FACING,Direction.NORTH).with(REVERSE,false));
        for (int i=0;i<4;i++) {
            if (sign) shapes[i]=box(i,0,3,0,16,13,1.87);
            else if (kind.equals("fascia")) shapes[i]=box(i,0,0,.4,16,16,5.6);
            else if (kind.startsWith("grille")) shapes[i]=box(i,0,0,3,16,18,5);
        }
    }
    static VoxelShape box(int turns,double x,double y,double z,double u,double v,double w) {
        for(int i=0;i<turns;i++) { double a=16-w,b=16-z; z=x; w=u; x=a; u=b; }
        return Block.createCuboidShape(x,y,z,u,v,w);
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) { b.add(FACING,REVERSE); }
    @Override public void onPlaced(World world,BlockPos pos,BlockState state,net.minecraft.entity.LivingEntity placer,net.minecraft.item.ItemStack stack) {
        if(kind.equals("fascia")) {
            BlockPos base=pos.down(3);
            BrtUpper.complete(world,base,world.getBlockState(base).getBlock() instanceof FangsuPsdGlassBlock?1:2);
        }
    }
    @Override public BlockEntity createBlockEntity(BlockPos pos,BlockState state) { return new Part(pos,state); }
    @Override public VoxelShape getOutlineShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        VoxelShape shape=shapes[switch(state.get(FACING)) { case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0; }];
        if(this instanceof Fascia && world!=null && world.getBlockState(pos.down(3)).getBlock() instanceof BrtEnd end && end.corner())
            return VoxelShapes.union(shape,end.sideCover(state.get(FACING),0));
        return shape;
    }
    @Override public VoxelShape getCollisionShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        if(kind.startsWith("grille"))return box((state.get(FACING).getHorizontal()+2)%4,0,0,3,16,24,5);
        return getOutlineShape(state,world,pos,context);
    }
    final BlockPos partner(BlockPos pos,Direction facing) {
        return pos.offset(right?facing.rotateYCounterclockwise():facing.rotateYClockwise());
    }
    private boolean matches(BlockState s,Direction f) {
        return sign && s.getBlock() instanceof BrtFitting other && other.right!=right && s.get(FACING)==f
                && other.kind.startsWith(kind.substring(0,kind.indexOf('_')+1));
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction facing=ctx.getHorizontalPlayerFacing();
        if(kind.equals("fascia")) {
            var below=ctx.getWorld().getBlockState(ctx.getBlockPos().down(3));
            if((BrtUpper.base(below)||below.getBlock() instanceof BrtEnd) && below.contains(FACING))facing=below.get(FACING);
        }
        BlockState s=ctx.getWorld().getBlockState(partner(ctx.getBlockPos(),facing));
        return getDefaultState().with(FACING,facing).with(REVERSE,matches(s,facing) && s.get(REVERSE));
    }
    @Override public ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if (hand!=Hand.MAIN_HAND || !player.getMainHandStack().isOf(mtr.Items.BRUSH.get())) return ActionResult.PASS;
        if(kind.equals("fascia") && world.getBlockState(pos.down(3)).getBlock() instanceof FangsuPsdGlassBlock){
            var base=pos.down(3);
            return world.getBlockState(base).onUse(world,player,hand,hit.withBlockPos(base));
        }
        if(kind.equals("fascia") && world.getBlockState(pos.down(3)).getBlock() instanceof BrtEnd end && end.moving()) {
            if(!world.isClient && canEdit(player,pos))world.setBlockState(pos,state.cycle(StandaloneEnd.LABEL),NOTIFY_ALL);
            return ActionResult.SUCCESS;
        }
        if(kind.startsWith("barrier_")) {
            var root=right?partner(pos,state.get(FACING)):pos;
            if(player instanceof ServerPlayerEntity server && canEdit(player,root)
                    && world.getBlockEntity(root) instanceof Part part && isPlate(part)) {
                EDITORS.put(player,new java.lang.ref.WeakReference<>(part));
                var buf=PacketByteBufs.create();buf.writeBlockPos(root);buf.writeString(part.logo,256);buf.writeBoolean(true);
                ServerPlayNetworking.send(server,OPEN,buf);
            }
            return ActionResult.SUCCESS;
        }
        if(!sign)return ActionResult.PASS;
        if (!world.isClient && canEdit(player,pos)) {
            Direction facing=state.get(FACING);
            BlockPos other=partner(pos,facing);
            BlockState s=world.getBlockState(other);
            boolean flip=!state.get(REVERSE);
            if (matches(s,facing)) {
                if (!world.canPlayerModifyAt(player,other)) return ActionResult.FAIL;
                world.setBlockState(other,s.with(REVERSE,flip),3);
            }
            world.setBlockState(pos,state.with(REVERSE,flip),3);
        }
        return ActionResult.SUCCESS;
    }
    private static final class FasciaItem extends BlockItem {
        FasciaItem(Block block) { super(block,new Item.Settings()); }
        @Override public ItemPlacementContext getPlacementContext(ItemPlacementContext ctx) {
            BlockPos pos=ctx.getBlockPos();
            if(ctx.getSide()==Direction.UP) {
                // Existing saves have no upper proxy cells until a fascia is installed.
                if(ctx.getWorld().getBlockState(pos.down()).getBlock() instanceof FangsuPsdGlassBlock)
                    return ItemPlacementContext.offset(ctx,pos.up(2),Direction.UP);
                if(BrtUpper.base(ctx.getWorld().getBlockState(pos.down(2))) && ctx.getWorld().getBlockState(pos).isAir())
                    return ItemPlacementContext.offset(ctx,pos.up(),Direction.UP);
            }
            return ctx;
        }
    }
    public static boolean validAd(String value) {
        return value.isEmpty() || value.length()<=256 && !value.contains("..") && !value.contains("//")
                && value.matches("[a-z0-9_.-]+:[a-z0-9_][a-z0-9_/.-]*\\.(png|jpe?g|gif)");
    }
    private static boolean canEdit(PlayerEntity player,BlockPos pos) {
        return player.isAlive() && !player.isSpectator() && player.canModifyBlocks() && player.getMainHandStack().isOf(mtr.Items.BRUSH.get())
                && pos.isWithinDistance(player.getPos(),8) && player.getWorld().isChunkLoaded(pos) && player.getWorld().canPlayerModifyAt(player,pos);
    }
    private static boolean isPlate(Part part){
        return part.getCachedState().getBlock() instanceof BrtFitting b && b.kind.equals("barrier_left");
    }
    private static final Map<PlayerEntity,java.lang.ref.WeakReference<BlockEntity>> EDITORS=new WeakHashMap<>();
    public static ActionResult openAd(World world,BlockPos pos,PlayerEntity player) {
        if(player instanceof ServerPlayerEntity serverPlayer && canEdit(player,pos)
                && world.getBlockEntity(pos) instanceof EyecandyBlockEntity cabinet) {
            EDITORS.put(player,new java.lang.ref.WeakReference<>(cabinet));
            var buf=PacketByteBufs.create();
            buf.writeBlockPos(pos);
            buf.writeString(cabinet.advert(),256);buf.writeBoolean(false);
            ServerPlayNetworking.send(serverPlayer,OPEN,buf);
        }
        return ActionResult.SUCCESS;
    }
    public static void register() {
        var blocks=new ArrayList<Block>();
        var items=new ArrayList<Item>();
        var paired=new java.util.HashMap<String,PairedFitting>();
        for(String key:new String[]{"barrier_left","barrier_right","fascia","station_left","station_right","direction_left","direction_right","map_left","map_right",
                "grille","grille_warning","grille_corner","perforated_auto","perforated",
                "perforated_start","perforated_start_mirror","perforated_middle","perforated_middle_mirror",
                "perforated_end","perforated_end_mirror","perforated_corner"}) {
            Identifier name=id((key.startsWith("barrier_")?"xiamen_":"brt_")+key);
            if(key.equals("perforated_auto")) {
                items.add(Registry.register(Registries.ITEM,name,new StationStair.Selector(PerforatedRail::select)));
                continue;
            }
            boolean corner=key.endsWith("_corner");
            boolean rail=!corner && key.startsWith("perforated");
            boolean pair=!rail && (key.endsWith("_left") || key.endsWith("_right"));
            BrtFitting b=Registry.register(Registries.BLOCK,name,corner?new RailCorner(key):key.equals("fascia")?new Fascia():rail?new PerforatedRail(key):pair?new PairedFitting(key):new BrtFitting(key));
            if(b instanceof PairedFitting part)paired.put(key,part);
            if(key.equals("fascia"))fascia=b;
            blocks.add(b);
            var item=Registry.register(Registries.ITEM,name,key.equals("fascia")?new FasciaItem(b):rail?new StationStair.RailItem(b):new BlockItem(b,new Item.Settings()));
            if(!pair || !b.right)items.add(item);
        }
        for(var part:paired.values())part.link(paired);
        Item[] stairs = {StationStair.register("brt_stair"), StationStair.register("xiamen_marble_stair"),
                StationStair.register("smooth_stone_stair"), StationHandrail.register("",-1),
                StationHandrail.register("_flat",0), StationHandrail.register("_start",1),
                StationHandrail.register("_middle",2), StationHandrail.register("_end",3)};
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, XiamenObjects.GENERIC_DECOR_TAB_ID))
                .register(entries -> { for (Item item : stairs) entries.add(item); });
        type=Registry.register(Registries.BLOCK_ENTITY_TYPE,id("brt_fitting"),FabricBlockEntityTypeBuilder.create(Part::new,blocks.toArray(new Block[0])).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,XiamenObjects.CORE_TAB_ID))
                .register(entries -> { for(var gate:BrtEnd.parts)entries.add(gate.asItem()); for(Item item:items) entries.add(item); });
        ServerPlayNetworking.registerGlobalReceiver(SAVE,(server, player, handler, buf, responseSender) -> {
            BlockPos pos=buf.readBlockPos();
            String value=buf.readString(256);
            server.execute(() -> {
                var editor=EDITORS.remove(player);
                if(editor==null || !canEdit(player,pos) || !validAd(value))return;
                if(player.getWorld().getBlockEntity(pos) instanceof Part part && editor.get()==part && isPlate(part))part.setLogo(value);
                else if(editor.get()!=null
                        && player.getWorld().getBlockState(pos).getBlock() instanceof EyecandyBlock b && b.hasWarningLight()
                        && player.getWorld().getBlockEntity(pos) instanceof EyecandyBlockEntity cabinet && editor.get()==cabinet)
                    cabinet.setAdvert(value);
            });
        });
    }
}
