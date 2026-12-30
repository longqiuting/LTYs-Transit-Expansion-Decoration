// 隔离态下屏蔽门的开合覆写（参考方速：门进度 = 隔离 ? 本地目标 : 列车进度）。
package dev.js.mtrheadlight.mixin.mtr;

import mtr.block.BlockPSDAPGDoorBase;
import mtr.block.IBlock;
import mtr.data.RailwayData;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.world.ServerWorld;
import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** MTR 屏蔽门的红石读区块保护和 PSL 隔离控制。 */
@Mixin(targets = "mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase")
public abstract class PsdDoorOverrideMixin {

    @Shadow private float openClient;

    // Strong power can read two horizontal steps beyond either leaf. A ticket
    // alone does not guarantee a ready chunk. Keep the previous state and retry
    // next tick rather than loading terrain synchronously or fabricating a signal.
    @Inject(method = "redstoneTick()V", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void lte$deferRedstone(final CallbackInfo ci) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        if (!(entity.getWorld() instanceof ServerWorld world)) return;
        final BlockPos pos = entity.getPos();
        final int x = pos.getX(), z = pos.getZ();
        if ((x & 15) >= 3 && (x & 15) <= 12 && (z & 15) >= 3 && (z & 15) <= 12) return;
        final var state = entity.getCachedState();
        if (IBlock.getStatePropertySafe(state, IBlock.HALF) == DoubleBlockHalf.UPPER
                || !IBlock.getStatePropertySafe(state, BlockPSDAPGDoorBase.UNLOCKED)
                || !RailwayData.isRedstoneDoorControlEnabled()) return;
        final var side = IBlock.getSideDirection(state);
        final int dx = side.getOffsetX(), dz = side.getOffsetZ();
        final int minX = Math.min(x,x+dx), maxX = Math.max(x,x+dx);
        final int minZ = Math.min(z,z+dz), maxZ = Math.max(z,z+dz);
        for (int cx = (minX-2) >> 4; cx <= (maxX+2) >> 4; cx++) {
            for (int cz = (minZ-2) >> 4; cz <= (maxZ+2) >> 4; cz++) {
                if (cx == (x >> 4) && cz == (z >> 4)) continue;
                int gapX = Math.max(0, Math.max(cx*16-maxX, minX-cx*16-15));
                int gapZ = Math.max(0, Math.max(cz*16-maxZ, minZ-cz*16-15));
                if (gapX+gapZ <= 2 && world.getChunkManager().getWorldChunk(cx,cz) == null) {
                    ci.cancel();
                    return;
                }
            }
        }
    }

    @Inject(method = "getOpen(F)F", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideOpen(final float delta, final CallbackInfoReturnable<Float> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final BlockPos pos = entity.getPos();
        final Boolean forced = PslDoorOverride.get(world, pos);
        if (forced != null) {
            cir.setReturnValue(PslDoorOverride.progress(world, pos, forced, delta, this.openClient / 32.0F));
        }
    }

    @Inject(method = "isOpen", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideIsOpen(final CallbackInfoReturnable<Boolean> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final Boolean forced = PslDoorOverride.get(world, entity.getPos());
        if (forced != null) {
            cir.setReturnValue(forced);
        }
    }
    /** 门灯：MTR 用 getOpenValue() 判断 off / 闪 / 常亮 —— 隔离时跟着我们的目标走。 */
    @Inject(method = "getOpenValue", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideOpenValue(final CallbackInfoReturnable<Integer> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final Boolean forced = PslDoorOverride.get(world, entity.getPos());
        if (forced != null) {
            cir.setReturnValue(forced ? 32 : 0);
        }
    }

    /** 隔离期间任何外部 setOpen（列车、红石、方块 tick）全部丢掉。 */
    @Inject(method = "setOpen", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockSetOpen(final int open, final CallbackInfo ci) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world != null && PslDoorOverride.get(world, entity.getPos()) != null) {
            ci.cancel();
        }
    }
}
