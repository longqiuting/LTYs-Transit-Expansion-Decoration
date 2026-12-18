// 召援专线面板：套用紧急停车按钮的贴墙模型与碰撞，右键只播 5 秒“嘟嘟嘟”电话拨号音，没有实际功能。
package dev.js.mtrheadlight.xiamen.esb;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class XiamenEmergencyHotlineBlock extends XiamenEmergencyButton {

    /** 拨号音：{@code mtrlte:hotline_dial}（5 秒“嘟嘟嘟”）。 */
    public static final Identifier DIAL_ID = new Identifier("mtrlte", "hotline_dial");
    public static SoundEvent DIAL;
    private static boolean soundRegistered;

    public static void registerSound() {
        if (soundRegistered) {
            return;
        }
        soundRegistered = true;
        DIAL = Registry.register(Registries.SOUND_EVENT, DIAL_ID, SoundEvent.of(DIAL_ID));
    }

    public static SoundEvent dial() {
        return DIAL != null ? DIAL : SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
    }

    public XiamenEmergencyHotlineBlock(final AbstractBlock.Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (world instanceof ServerWorld serverWorld) {
            serverWorld.playSound(null, pos, dial(), SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void onBreak(final World world, final BlockPos pos, final BlockState state,
                        final PlayerEntity player) {
        // 装饰面板不参与 ESB，也不需要从任何站台状态里清理。
    }
}
