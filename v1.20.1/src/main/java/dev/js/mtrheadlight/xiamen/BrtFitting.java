package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;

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
    static final Identifier ROUTE_OPEN=id("brt_route_open"), ROUTE_SAVE=id("brt_route_save");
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
    static final class Part extends BlockEntity implements PanelSelection.Host {
        private PanelSelection selection=PanelSelection.AUTO;
        @Override public PanelSelection selection(){return selection;}
        @Override public void selection(PanelSelection value){selection=value;}
        String logo="";
        public void setLogo(String value) {
            if (!dev.js.mtrheadlight.xiamen.BrtFitting.validAd(value) || logo.equals(value)) return;
            logo = value;
            markDirty();
            if (world != null) world.updateListeners(pos, getCachedState(), getCachedState(), 3);
        }
        @Override public void readNbt(net.minecraft.nbt.NbtCompound nbt) {
            super.readNbt(nbt);
            selection=PanelSelection.read(nbt);
            String value=nbt.getString("BarrierLogo");
            logo=dev.js.mtrheadlight.xiamen.BrtFitting.validAd(value) ? value : "";
        }
        @Override public void writeNbt(net.minecraft.nbt.NbtCompound nbt) {
            super.writeNbt(nbt);
            selection.write(nbt);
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
    static boolean paper(World world,BlockPos previous,BlockPos pos,BrtFitting b,Direction f) {
        if(!world.isChunkLoaded(pos))return false;
        var s=world.getBlockState(pos);
        if(!s.isOf(b)||s.get(BrtFitting.FACING)!=f)return false;
        var a=world.getBlockState(previous.down(3));
        var n=world.getBlockState(pos.down(3));
        if(a.getBlock() instanceof FangsuPsdGlassBlock || n.getBlock() instanceof FangsuPsdGlassBlock){
            boolean left=previous.offset(f.rotateYCounterclockwise()).equals(pos);
            return n.isOf(a.getBlock()) && n.get(BrtFitting.FACING)==f && a.get(BrtFitting.FACING)==f
                    && FangsuPsdGlassBlock.joined(a,left) && FangsuPsdGlassBlock.joined(n,!left);
        }
        return !(n.getBlock() instanceof dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDoorBlock || n.getBlock() instanceof BrtEnd);
    }
    // Render and edit the same group even for exceptionally long walls.
    static final int MAX_RUN=128;
    record Run(int slice,int width) {}
    Run run(World w,BlockPos pos,Direction f){
        var east=f.rotateYClockwise();
        int before=0;
        while(before<512 && paper(w,pos.offset(east,-before),pos.offset(east,-before-1),this,f))before++;
        int slice=before%MAX_RUN,width=slice+1;
        while(width<MAX_RUN && paper(w,pos.offset(east,width-slice-1),pos.offset(east,width-slice),this,f))width++;
        return new Run(slice,width);
    }
    private static final Map<PlayerEntity,java.lang.ref.WeakReference<BlockEntity>> BOARDS=new WeakHashMap<>();
    static void openBoard(World world,BlockPos pos,PlayerEntity player){
        if(!(player instanceof ServerPlayerEntity server) || !canEdit(player,pos))return;
        var entity=world.getBlockEntity(pos);
        if(!(entity instanceof PanelSelection.Host host))return;
        BOARDS.put(player,new java.lang.ref.WeakReference<>(entity));
        var choice=host.selection();
        var buf=PacketByteBufs.create();buf.writeBlockPos(pos);buf.writeLong(choice.route());buf.writeLong(choice.platform());buf.writeInt(choice.page());
        int mode=entity instanceof StationFixtures.Part ? 3 : entity instanceof Part && entity.getCachedState().getBlock() instanceof BrtFitting b ?
                b.kind.startsWith("map_")?1:b.kind.equals("fascia")?2:3 : 0;
        buf.writeByte(mode);
        ServerPlayNetworking.send(server,ROUTE_OPEN,buf);
    }
    private static boolean validRoute(ServerPlayerEntity player,long route,long platform) {
        if(route==0)return platform==0;
        var data=mtr.data.RailwayData.getInstance(player.getServerWorld());
        if(data!=null)for(var line:data.routes)if(line.id==route && !line.isHidden)
            return line.platformIds.stream().anyMatch(stop->stop.platformId==platform);
        return false;
    }
    private java.util.List<BlockPos> board(World w,BlockPos pos,Direction face){
        var positions=new ArrayList<BlockPos>();positions.add(pos);
        if(sign){
            var other=partner(pos,face);
            if(w.isChunkLoaded(other) && matches(w.getBlockState(other),face))positions.add(other);
        } else if(kind.equals("fascia")) {
            var base=w.getBlockState(pos.down(3)).getBlock();
            if(base instanceof dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDoorBlock door){
                boolean left=door.def().id().endsWith("left");
                var q=pos.offset(face.rotateYClockwise(),left?1:-1);
                if(w.isChunkLoaded(q) && w.getBlockState(q).isOf(this) && w.getBlockState(q).get(FACING)==face
                    && w.getBlockState(q.down(3)).getBlock() instanceof dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDoorBlock mate
                    && w.getBlockState(q.down(3)).get(FACING)==face
                    && mate.def().id().endsWith(left?"high_right":"high_left"))positions.add(q);
            } else {
                var group=run(w,pos,face);
                positions.clear();
                for(int n=0;n<group.width();n++)positions.add(pos.offset(face.rotateYClockwise(),n-group.slice()));
            }
        }
        return positions;
    }
    private static Identifier id(String path) { return new Identifier("mtrlte",path); }
    /** A mitered return connects the west and either the north or south edges when facing north. */
    private static final class RailCorner extends BrtFitting {
        private final VoxelShape[] outline = new VoxelShape[4], guard = new VoxelShape[4];
        RailCorner(String kind) {
            super(kind);
            boolean sheet = kind.startsWith("perforated");
            boolean inside = kind.contains("_inner_");
            for (int i=0; i<4; i++) {
                outline[i] = bend(i, inside, sheet ? 1.28 : 3, sheet ? 4.3 : 5, 18);
                if (sheet) outline[i] = VoxelShapes.union(outline[i],
                        inside?box(i,0,12.27,3.7,6.43,13.55,6.43):box(i,0,12.27,3.7,10.43,13.55,6.43), inside?box(i,3.7,12.27,0,6.43,13.55,5.57):box(i,9.57,12.27,5.57,12.3,13.55,16));
                guard[i] = bend(i, inside, sheet ? .75 : 3, sheet ? 6.5 : 5, 24);
            }
        }
        @Override public BlockState getPlacementState(ItemPlacementContext ctx){
            var look=ctx.getHorizontalPlayerFacing();
            return RailHeight.place(getDefaultState(),ctx).with(FACING,kind.contains("_inner_")?look.getOpposite():look.rotateYCounterclockwise());
        }
        private static VoxelShape bend(int i, boolean inside, double outer, double inner, double height) {
            if(inside)return VoxelShapes.union(box(i,0,0,outer,inner,height,inner),box(i,outer,0,0,inner,height,outer));
            return VoxelShapes.union(box(i,0,0,outer,16-outer,height,inner),
                    box(i,16-inner,0,inner,16-outer,height,16));
        }
        @Override public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return RailHeight.shape(state,outline[(state.get(FACING).getHorizontal()+2)%4]);
        }
        @Override public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return RailHeight.shape(state,guard[(state.get(FACING).getHorizontal()+2)%4]);
        }
    }
    BrtFitting(String kind) {
        super((kind.equals("fascia")?Block.Settings.create().dynamicBounds():Block.Settings.create()).strength(2).sounds(BlockSoundGroup.METAL).nonOpaque());
        this.kind=kind;
        if(getDefaultState().contains(RailHeight.LOW))setDefaultState(getDefaultState().with(RailHeight.LOW,false));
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
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) { b.add(FACING,REVERSE);if(!(this instanceof Fascia))b.add(RailHeight.LOW); }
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
        return RailHeight.shape(state,shape);
    }
    @Override public VoxelShape getCollisionShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        if(kind.startsWith("grille"))return RailHeight.shape(state,box((state.get(FACING).getHorizontal()+2)%4,0,0,3,16,24,5));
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
        if(getDefaultState().contains(RailHeight.LOW))return RailHeight.place(getDefaultState(),ctx).with(FACING,facing);
        return getDefaultState().with(FACING,facing).with(REVERSE,matches(s,facing) && s.get(REVERSE));
    }
    @Override public ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if (hand!=Hand.MAIN_HAND || !player.getMainHandStack().isOf(mtr.Items.BRUSH.get())) return ActionResult.PASS;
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
        if(!sign && !kind.equals("fascia"))return ActionResult.PASS;
        if(!sign && world.getBlockState(pos.down(3)).getBlock() instanceof BrtEnd)return ActionResult.PASS;
        if(!sign || !player.isSneaking()) {
            openBoard(world,pos,player);
            return ActionResult.SUCCESS;
        }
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
                "grille","grille_warning","grille_corner","grille_inner_corner","perforated_auto","perforated",
                "perforated_start","perforated_start_mirror","perforated_middle","perforated_middle_mirror",
                "perforated_end","perforated_end_mirror","perforated_corner","perforated_inner_corner"}) {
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
            var item=Registry.register(Registries.ITEM,name,key.equals("fascia")?new FasciaItem(b):rail||corner?new StationStair.RailItem(b):new BlockItem(b,new Item.Settings()));
            if(!pair || !b.right)items.add(item);
        }
        for(var part:paired.values())part.link(paired);
        Item[] stairs = {StationStair.register("brt_stair"), StationStair.register("xiamen_marble_stair"),
                StationStair.register("smooth_stone_stair"), StationHandrail.register("",-1),
                StationHandrail.register("_flat",0), StationHandrail.register("_start",1),
                StationHandrail.register("_middle",2), StationHandrail.register("_end",3),StationHandrail.register("_corner",4)};
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, XiamenObjects.GENERIC_DECOR_TAB_ID))
                .register(entries -> { for (Item item : stairs) entries.add(item); });
        type=Registry.register(Registries.BLOCK_ENTITY_TYPE,id("brt_fitting"),FabricBlockEntityTypeBuilder.create(Part::new,blocks.toArray(new Block[0])).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,XiamenObjects.CORE_TAB_ID))
                .register(entries -> { for(var gate:BrtEnd.parts)entries.add(gate.asItem()); for(Item item:items) entries.add(item); });
        ServerPlayNetworking.registerGlobalReceiver(ROUTE_SAVE,(server,player,handler,buf,responseSender)->{
            BlockPos pos=buf.readBlockPos();long route=buf.readLong(),platform=buf.readLong();int page=buf.readInt();
            server.execute(()->{
                var ref=BOARDS.remove(player);World world=player.getWorld();
                if(ref==null || !canEdit(player,pos) || page<0 || page>65535 || !validRoute(player,route,platform))return;
                var source=world.getBlockEntity(pos);
                if(source==null || ref.get()!=source || !(source instanceof PanelSelection.Host))return;
                var state=source.getCachedState();var facing=state.get(FACING);
                java.util.List<BlockPos> positions;
                if(source instanceof StationFixtures.Part){
                    if(page!=0 || !(state.getBlock() instanceof StationFixtures.Tall tall && tall.kind==StationFixtures.Kind.MAP
                            || state.getBlock() instanceof StationFixtures.Single single && single.kind==StationFixtures.Kind.NAME))return;
                    positions=StationFixtures.panel(world,pos,state).cells();
                }else if(state.getBlock() instanceof BrtFitting fitting)positions=fitting.board(world,pos,facing);
                else {
                    if(!PanelPair.compatible(state,state) || page>1)return;
                    int l=PanelPair.span(world,pos,state,-1),r=PanelPair.span(world,pos,state,1);
                    if(l<0 || r<0 || l+r<1)return;
                    positions=new ArrayList<>();
                    for(int n=-l;n<=r;n++)positions.add(pos.offset(facing.rotateYClockwise(),n));
                }
                var targets=new ArrayList<BlockEntity>();
                for(var target:positions){
                    if(!world.isChunkLoaded(target) || !world.canPlayerModifyAt(player,target))return;
                    var item=world.getBlockEntity(target);
                    if(!(item instanceof PanelSelection.Host))return;
                    targets.add(item);
                }
                var choice=route==0?PanelSelection.AUTO:new PanelSelection(route,platform,page);
                for(var item:targets)choice.apply(item);
            });
        });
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
    @Override public BlockState getStateForNeighborUpdate(BlockState s, Direction dir, BlockState next,
            net.minecraft.world.WorldAccess world, BlockPos pos, BlockPos near) {
        if(this instanceof PairedFitting)return s;
        return dir==Direction.DOWN && s.contains(RailHeight.LOW)?s.with(RailHeight.LOW,RailHeight.bottom(next)):s;
    }
}
