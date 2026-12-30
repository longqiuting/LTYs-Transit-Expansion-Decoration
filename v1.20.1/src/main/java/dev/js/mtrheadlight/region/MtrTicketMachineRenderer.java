// 港铁新售票机渲染：新素材（含 screen 分组）走 rawmodels；上段屏幕黑体文字，切句「下往上擦除 + 渐显」。
package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import dev.js.mtrheadlight.machine.ScreenSentences;
import dev.js.mtrheadlight.machine.TicketScreenText;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * 港铁新售票机（{@code mtrlte:ticket_machine_mtr}）的 BER。
 *
 * <p>本体来自 {@code rawmodels/mtr_ticket_{bottom,top}.json}；上段屏幕文字使用与厦门/福州
 * 同一套编辑配置（[句][句] 多句、中英 |、固定 5 秒轮播、超长……、固定对齐）。
 *
 * <p>固定模式切句动画：每个 5 秒档的最后 {@value #ERASE_MS}ms 把当前句由下往上擦除，
 * 下一档开头 {@value #FADE_MS}ms 让下一句渐显。
 */
public class MtrTicketMachineRenderer implements BlockEntityRenderer<MtrTicketMachineBlockEntity> {

    private static final String MODEL_BOTTOM = "mtr_ticket_bottom";
    private static final String MODEL_TOP = "mtr_ticket_top";
    private static final String OFF_TEXTURE = "textures/block/ticket_machine_mtr_off";

    /** 屏幕面几何（来自 new_ticket_machine_top.json 的 screen 元素，模型空间 0..16）。 */
    private static final float SCREEN_X1 = 1.5F / 16.0F;
    private static final float SCREEN_X2 = 14.5F / 16.0F;
    private static final float SCREEN_Y0 = 12.0F / 16.0F;
    private static final float SCREEN_Y1 = 14.5F / 16.0F;
    private static final float SCREEN_Z = 15.22F / 16.0F + 0.002F;
    /** 屏面宽高比 13:2.5 = 5.2 → 40px 高时宽 208px。 */
    private static final float SCREEN_PX_W = 208.0F;

    private static final long ERASE_MS = 450L;
    private static final long FADE_MS = 450L;

    private static final TicketScreenText.Spec HK_SIGN = TicketScreenText.spec(
            SCREEN_X1, SCREEN_X2, SCREEN_Y0, SCREEN_Y1, SCREEN_Z, SCREEN_PX_W);
    // Shenzhen's vertical display is set back from the sloping touch panel. See gen-shenzhen-ticket.js.
    private static final Identifier SZ_TOP = RawModelJson.id("shenzhen_ticket_top");
    private static final Identifier SZ_BOTTOM = RawModelJson.id("shenzhen_ticket_bottom");
    private static final TicketScreenText.Spec SZ_SIGN = TicketScreenText.spec(
            1.26F/16, 6.48F/16, 12.55F/16, 15.16F/16, 9.35F/16, 80);
    private final TextRenderer textRenderer;

    public MtrTicketMachineRenderer(final BlockEntityRendererFactory.Context context) {
        this.textRenderer = context.getTextRenderer();
    }

    /** The rolled rails use free quads. Reuse both cached halves for the item and in-hand view. */
    public static void renderShenzhenItem(ItemStack stack, ModelTransformationMode mode, MatrixStack matrices,
                                           VertexConsumerProvider consumers, int light, int overlay) {
        final RawMesh lower = RawModelJson.get(SZ_BOTTOM);
        final RawMesh upper = RawModelJson.get(SZ_TOP);
        if (lower == null || upper == null) return;
        final VertexConsumer buffer = consumers.getBuffer(RawModelRenderer.cutoutLayer(lower));
        RawModelRenderer.render(matrices, buffer, lower, light, overlay);
        matrices.push();
        try {
            matrices.translate(0, 1, 0);
            RawModelRenderer.render(matrices, buffer, upper, light, overlay);
        } finally {
            matrices.pop();
        }
    }

    @Override
    public boolean rendersOutsideBoundingBox(final MtrTicketMachineBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final MtrTicketMachineBlockEntity entity, final Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    @Override
    public void render(final MtrTicketMachineBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();
        if (!(state.getBlock() instanceof final MtrTicketMachineBlock block) || !block.hasLedScreen()) {
            return;
        }

        final boolean upper = state.contains(XiamenMachineBlock.HALF)
                && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER;
        final boolean sz = block.ticketKind() == TicketMachineDefaults.SHENZHEN;
        final MachineConfig forced = DashboardCache.get()
                .forcedTicketConfig(block.ticketKind(), entity.machineConfigured());
        final boolean off = state.contains(XiamenTicketMachineBlock.UI)
                && state.get(XiamenTicketMachineBlock.UI).poweredOff();
        final XiamenTicketMachineBlockEntity config = configOf(entity, upper);

        final RawMesh mesh = RawModelJson.get(sz
                ? (upper ? SZ_TOP : SZ_BOTTOM) : RawModelJson.id(upper ? MODEL_TOP : MODEL_BOTTOM));
        if (mesh == null) {
            return;
        }

        matrices.push();
        try {
            matrices.translate(0.5D, 0.0D, 0.5D);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
                    rotationOf(state.get(XiamenTicketMachineBlock.FACING))));
            matrices.translate(-0.5D, 0.0D, -0.5D);

            final VertexConsumer consumer = vertexConsumers.getBuffer(off
                    // 关机态用和开机态一样的背面剔除层：屏幕上方那层透明面背面采到的是不透明 UV，
                    // NoCull 会把背面画出来、把真正的关机屏幕盖掉（透明面看起来像丢了 alpha）
                    ? RenderLayer.getEntityCutout(new Identifier("mtrlte", sz ? "textures/block/ticket_machine_shenzhen_off.png" : OFF_TEXTURE + ".png"))
                    : RawModelRenderer.cutoutLayer(mesh));
            RawModelRenderer.render(matrices, consumer, mesh, light, OverlayTexture.DEFAULT_UV);

            if (upper && !off) {
                drawScreenText(matrices, vertexConsumers, config, forced, sz ? SZ_SIGN : HK_SIGN);
            }
        } catch (final Throwable ignored) {
            // 渲染失败不让客户端崩
        }
        matrices.pop();
    }

    private static XiamenTicketMachineBlockEntity configOf(final MtrTicketMachineBlockEntity entity,
                                                            final boolean upper) {
        if (upper || entity.getWorld() == null) {
            return entity;
        }
        final var up = entity.getWorld().getBlockEntity(entity.getPos().up());
        return up instanceof final MtrTicketMachineBlockEntity found ? found : entity;
    }

    private static float rotationOf(final net.minecraft.util.math.Direction facing) {
        return switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    private void drawScreenText(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                final XiamenTicketMachineBlockEntity config, final MachineConfig forced,
                                final TicketScreenText.Spec spec) {
        final String rawText = forced != null && forced.text() != null && !forced.text().isBlank()
                ? forced.text() : config.screenText();
        final var sentences = ScreenSentences.parse(rawText);
        if (sentences.isEmpty()) {
            return;
        }
        final TicketScreenText.Style style = new TicketScreenText.Style(
                new Identifier("mtrlte", "songti"),
                forced != null ? forced.textColor() : config.screenTextColor());

        final long now = System.currentTimeMillis();

        final int displayMode = forced != null ? forced.displayMode() : config.screenDisplayMode();
        final int align = forced != null ? forced.align() : config.screenAlign();
        if (displayMode != MachineConfig.DISPLAY_SCROLL) {
            final int count = sentences.size();
            final int index = ScreenSentences.fixedIndex(count, now);
            final long elapsed = ScreenSentences.fixedElapsed(now);
            final String sentence = sentences.get(index);
            final int fit = forced != null ? forced.fitMode() : config.screenFitMode();
            final boolean fancy = displayMode == MachineConfig.DISPLAY_FANCY
                    && count > 1;
            if (!fancy) {
                TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                        align, style, fit, 1.0F, null);
                return;
            }
            if (elapsed < ScreenSentences.FANCY_FADE_MS) {
                TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                        align, style, fit,
                        ScreenSentences.fancyAlpha(elapsed), null);
            } else if (elapsed > ScreenSentences.FIXED_SLOT_MS - ScreenSentences.FANCY_ERASE_MS) {
                final float visible = ScreenSentences.fancyVisibleTop(elapsed);
                final TicketScreenText.Wipe wipe = TicketScreenText.wipe(1.0F - visible, spec.pxWidth());
                TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                        align, style, fit, 1.0F, wipe);
            } else {
                TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                        align, style, fit, 1.0F, null);
            }
            return;
        }

        // 滚动：整句滚完再切下一句
        final long[] durations = new long[sentences.size()];
        long total = 0L;
        for (int i = 0; i < durations.length; i++) {
            durations[i] = TicketScreenText.scrollDurationMs(this.textRenderer, spec, sentences.get(i),
                    style);
            total += durations[i];
        }
        if (total <= 0L) {
            return;
        }
        long t = now % total;
        int index = 0;
        while (index < durations.length - 1 && t >= durations[index]) {
            t -= durations[index];
            index++;
        }
        TicketScreenText.drawScroll(matrices, vertexConsumers, this.textRenderer, spec,
                sentences.get(index), t, style, 1.0F);
    }
}
