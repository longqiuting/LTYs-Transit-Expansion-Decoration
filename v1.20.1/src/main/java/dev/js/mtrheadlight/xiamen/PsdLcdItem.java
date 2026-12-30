package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.fangsu.BrtUpper;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdBlock;
import mtr.block.BlockPSDTop;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Use normal mining on both sides, so reach, protection, drops and block updates stay vanilla. */
public final class PsdLcdItem extends BlockItem {
    private static final TagKey<Block> HEADERS = TagKey.of(RegistryKeys.BLOCK, new Identifier("mtrlte", "psd_headers"));

    public PsdLcdItem(PsdLcdBlock panel) {
        super(panel, new Settings());
    }

    public static boolean heldBy(PlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof PsdLcdItem;
    }

    static boolean returnHeader(BlockState state) {
        return state.getBlock() instanceof ReturnWall wall && !wall.low && !(wall instanceof BrtEnd)
                && state.get(ReturnWall.PART) == 2;
    }

    public static boolean isHeader(BlockState state) {
        return state.getBlock() instanceof BlockPSDTop || state.getBlock() instanceof PsdLcdBlock
                || returnHeader(state) || BrtFitting.isFascia(state) || state.isIn(HEADERS);
    }

    // The bottom half-block of a BRT header is picked through the glass/door cell below it.
    public static BlockPos target(World world, BlockPos pos, BlockHitResult hit) {
        if (hit == null || !hit.getBlockPos().equals(pos)) return pos;
        BlockState state = world.getBlockState(pos);
        if ((state.getBlock() instanceof BrtUpper && BrtUpper.level(state) == 2
                || state.getBlock() instanceof BrtEnd && state.get(ReturnWall.PART) == 2)
                && BrtFitting.hitsCover(world, pos, hit)) return pos.up();
        return pos;
    }

    @Override public float getMiningSpeedMultiplier(ItemStack stack, BlockState state) {
        return isHeader(state) ? 2048.0F : super.getMiningSpeedMultiplier(stack, state);
    }
}
