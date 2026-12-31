package dev.js.mtrheadlight.xiamen;

import mtr.block.IBlock;
import mtr.block.BlockPSDAPGGlassEndBase;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.util.ActionResult;
import mtr.block.BlockPSDTop;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;
import static mtr.block.BlockPSDAPGGlassEndBase.EnumPSDAPGGlassEndSide.AIR;

/** The return leaf belongs to a manual gate. Train door events must never drive it. */
public final class CornerGlass extends BlockEntity implements PanelSelection.Host {
    private PanelSelection selection=PanelSelection.AUTO;
    @Override public PanelSelection selection(){return selection;}
    @Override public void selection(PanelSelection value){selection=value;}
    static final BooleanProperty OPEN = Properties.OPEN;
    static BlockEntityType<CornerGlass> type;
    private static final double SWING_TICKS = 8;
    private double swingStart = Double.NaN;
    private boolean opening;
    // Independent two-bit captions on the left and right half-height returns.
    private int captions;
    int caption(boolean left) { return (captions >> (left?0:2)) & 3; }
    static ActionResult cycleCaption(BlockState s,World w,BlockPos p,net.minecraft.entity.player.PlayerEntity player,
                                     net.minecraft.util.hit.BlockHitResult hit) {
        if(!left(s) && !right(s))return ActionResult.PASS;
        var base=s.get(IBlock.HALF)==DoubleBlockHalf.UPPER?p.down():p;
        if(player.isSpectator() || !player.canModifyBlocks() || !w.canPlayerModifyAt(player,base))return ActionResult.FAIL;
        if(!w.isClient && w.getBlockEntity(base) instanceof CornerGlass e) {
            Direction across=s.get(Properties.HORIZONTAL_FACING).rotateYClockwise();
            double x=(hit.getPos().x-p.getX()-.5)*across.getOffsetX()+(hit.getPos().z-p.getZ()-.5)*across.getOffsetZ();
            int shift=left(s) && (!right(s) || x<0)?0:2, mask=3<<shift;
            e.captions=(e.captions&~mask)|((e.captions+(1<<shift))&mask);
            e.markDirty();w.updateListeners(base,e.getCachedState(),e.getCachedState(),Block.NOTIFY_LISTENERS);
        }
        return ActionResult.success(w.isClient);
    }
    @Override public void writeNbt(net.minecraft.nbt.NbtCompound n) {super.writeNbt(n);selection.write(n);if(captions!=0)n.putByte("EndCaptions",(byte)captions);}
    @Override public void readNbt(net.minecraft.nbt.NbtCompound n) {super.readNbt(n);selection=PanelSelection.read(n);captions=n.getByte("EndCaptions")&15;}
    @Override public net.minecraft.nbt.NbtCompound toInitialChunkDataNbt() {return createNbt();}
    @Override public net.minecraft.network.packet.Packet<net.minecraft.network.listener.ClientPlayPacketListener> toUpdatePacket() {
        return net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket.create(this);
    }

    // Only the lower block drives the moving leaf. Reversing mirrors the elapsed
    // fraction so the hinge stays at exactly the same angle on the reversal frame.
    float swingAngle(boolean open, double now) {
        if (Double.isNaN(swingStart)) {
            opening = open;
            swingStart = now - SWING_TICKS;
        }
        double elapsed = Math.max(0, Math.min(SWING_TICKS, now - swingStart));
        if (open != opening) {
            opening = open;
            elapsed = SWING_TICKS - elapsed;
            swingStart = now - elapsed;
        }
        double closed = (open ? SWING_TICKS - elapsed : elapsed) / SWING_TICKS;
        return (float)(90 * closed * closed * (3 - 2 * closed));
    }

    static final class Fixed extends XiamenPsdBlocks.Glass implements BlockEntityProvider {
        Fixed(XiamenLine line) { super(line); }

        @Override public CornerGlass createBlockEntity(BlockPos pos, BlockState state) {
            return state.get(IBlock.HALF)==DoubleBlockHalf.UPPER ? new CornerGlass(pos, state) : null;
        }
    }

    static void register() {
        // Sneaking normally bypasses Block.onUse when a tool is held.
        UseBlockCallback.EVENT.register((player,world,hand,hit) -> {
            if (!player.isSneaking() || player.isSpectator() || !player.canModifyBlocks()
                    || !player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())) return ActionResult.PASS;
            var pos=hit.getBlockPos();
            var state=world.getBlockState(pos);
            if (state.getBlock() instanceof BrtFitting fitting && fitting.sign
                    || state.getBlock() instanceof dev.js.mtrheadlight.xiamen.fangsu.BrtUpper
                    || state.getBlock() instanceof dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdDoorBlock
                    || state.getBlock() instanceof EscapeDoor || state.getBlock() instanceof XiamenPsdBlocks.Glass
                    || state.getBlock() instanceof dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdGlassBlock
                    || state.getBlock() instanceof XiamenPsdBlocks.ApgGlass
                    || state.getBlock() instanceof XiamenPsdBlocks.Top && world.getBlockState(pos.down()).getBlock() instanceof XiamenPsdBlocks.Glass)
                return state.onUse(world,player,hand,hit);
            return ActionResult.PASS;
        });
        var blocks = new java.util.ArrayList<Block>();
        ReturnWall.forEach(blocks::add);
        blocks.addAll(BrtEnd.parts);
        StandaloneEnd.forEachPart(blocks::add);
        for (var line : XiamenLine.values()) {
            var family = XiamenObjects.set(line);
            blocks.add(family.glass);
            blocks.add(family.end);
            if (family.apgEnd != null) blocks.add(family.apgEnd);
        }
        type = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier("mtrlte","psd_corner_glass"),
                FabricBlockEntityTypeBuilder.create(CornerGlass::new, blocks.toArray(Block[]::new)).build());
    }

    CornerGlass(BlockPos pos, BlockState state) { super(type, pos, state==null?Blocks.AIR.getDefaultState():state); }

    static boolean recessed(BlockState s) {
        return s.getBlock() instanceof XiamenPsdBlocks.GlassEnd &&
                (s.get(BlockPSDAPGGlassEndBase.TOUCHING_LEFT)==BlockPSDAPGGlassEndBase.EnumPSDAPGGlassEndSide.DOOR
                || s.get(BlockPSDAPGGlassEndBase.TOUCHING_RIGHT)==BlockPSDAPGGlassEndBase.EnumPSDAPGGlassEndSide.DOOR);
    }

    static boolean left(BlockState s) { return s.get(BlockPSDAPGGlassEndBase.TOUCHING_LEFT) == AIR; }
    static boolean right(BlockState s) { return s.get(BlockPSDAPGGlassEndBase.TOUCHING_RIGHT) == AIR; }

    static boolean mayOperate(BlockState s, BlockPos pos, net.minecraft.entity.player.PlayerEntity player,
                              net.minecraft.util.Hand hand, net.minecraft.util.hit.BlockHitResult hit) {
        Direction across = s.get(Properties.HORIZONTAL_FACING).rotateYClockwise();
        // A return runs perpendicular to the platform. On an isolated double return
        // select the physical side hit, so one leaf cannot authorize the opposite side.
        double x = (hit.getPos().x - pos.getX() - .5) * across.getOffsetX()
                 + (hit.getPos().z - pos.getZ() - .5) * across.getOffsetZ();
        boolean useLeft = left(s) && (!right(s) || x < 0);
        return (useLeft || right(s)) && dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdInteract.mayOperate(
                player, player.getStackInHand(hand), pos, useLeft ? across.getOpposite() : across, 1);
    }

    static ActionResult use(World world, BlockPos pos, BlockState state) {
        if (!left(state) && !right(state)) return ActionResult.PASS;
        if (world.isClient) return ActionResult.SUCCESS;
        boolean open = !state.get(OPEN);
        BlockPos bottom = state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos;
        for (int i=0; i<2; i++) {
            BlockPos p = bottom.up(i);
            BlockState half = world.getBlockState(p);
            if (half.isOf(state.getBlock())) world.setBlockState(p, half.with(OPEN,open), Block.NOTIFY_ALL);
        }
        world.playSound(null, bottom, open ? SoundEvents.BLOCK_IRON_DOOR_OPEN : SoundEvents.BLOCK_IRON_DOOR_CLOSE,
                SoundCategory.BLOCKS, 1, 1);
        return ActionResult.CONSUME;
    }

    static VoxelShape shape(BlockState s, boolean top) {
        Direction f = s.get(Properties.HORIZONTAL_FACING);
        boolean l = top ? s.get(BlockPSDTop.AIR_LEFT) : left(s);
        boolean r = top ? s.get(BlockPSDTop.AIR_RIGHT) : right(s);
        int h = !top && s.getBlock() instanceof XiamenPsdBlocks.ApgEnd
                && s.get(IBlock.HALF) == DoubleBlockHalf.UPPER ? 9 : 16;
        VoxelShape shape = edge(f, top || recessed(s) ? 6 : 4, h);
        if (!top && s.get(OPEN)) return l || r ? edge(f, recessed(s) ? 8 : 6, h) : shape;
        if (l) shape = VoxelShapes.union(shape, edge(f.rotateYCounterclockwise(), top ? 4 : 2, h));
        if (r) shape = VoxelShapes.union(shape, edge(f.rotateYClockwise(), top ? 4 : 2, h));
        return shape;
    }

    static VoxelShape edge(Direction f, int d, int h) {
        return switch (f) {
            case WEST -> Block.createCuboidShape(0,0,0,d,h,16);
            case EAST -> Block.createCuboidShape(16-d,0,0,16,h,16);
            case SOUTH -> Block.createCuboidShape(0,0,16-d,16,h,16);
            default -> Block.createCuboidShape(0,0,0,16,h,d);
        };
    }
}
