// 厦门售票机渲染：新素材（含 20° 旋转）走 rawmodels；上段另画一层黑体双行屏幕文字。
package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import dev.js.mtrheadlight.machine.ScreenSentences;
import dev.js.mtrheadlight.machine.TicketScreenText;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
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
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * 厦门售票机的 BER。
 *
 * <p>本体几何来自 {@code rawmodels/xiamen_ticket_{bottom,top}.json}：素材里有 20° 的单轴旋转，
 * 1.20.1 原版方块模型只能 22.5° 步进，烘焙吃不下，所以整台走运行时网格。
 *
 * <p>屏幕文字不是点阵：直接用 {@code mtrlte:heiti_light}（等线，细黑体）经
 * {@link TicketScreenText} 以顶点字形画在屏幕面上；固定每 5 秒切一句、超长显示「……」，
 * 滚动滚完一句切下一句。
 */
public class XiamenTicketMachineRenderer implements BlockEntityRenderer<XiamenTicketMachineBlockEntity> {

    private static final String MODEL_BOTTOM = "xiamen_ticket_bottom";
    private static final String MODEL_TOP = "xiamen_ticket_top";
    private static final String CLOSED_TEXTURE = "textures/block/amtr_ticket_closed";

    /** 屏幕面几何（来自 top 素材的 screen 元素，单位 = 模型空间 0..16）。 */
    private static final float SCREEN_X1 = 2.0F / 16.0F;
    private static final float SCREEN_X2 = 14.0F / 16.0F;
    private static final float SCREEN_Y0 = 11.9F / 16.0F;
    private static final float SCREEN_Y1 = 14.4F / 16.0F;
    private static final float SCREEN_Z = 12.48F / 16.0F + 0.002F;
    private static final float SCREEN_PX_W = 192.0F;

    private final TextRenderer textRenderer;

    public XiamenTicketMachineRenderer(final BlockEntityRendererFactory.Context context) {
        this.textRenderer = context.getTextRenderer();
    }

    @Override
    public boolean rendersOutsideBoundingBox(final XiamenTicketMachineBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final XiamenTicketMachineBlockEntity entity, final Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    @Override
    public void render(final XiamenTicketMachineBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final World world = entity.getWorld();
        final BlockState state = world != null ? world.getBlockState(entity.getPos()) : entity.getCachedState();
        if (!(state.getBlock() instanceof final XiamenTicketMachineBlock block) || !block.hasLedScreen()) {
            return;
        }

        final boolean upper = state.contains(XiamenMachineBlock.HALF)
                && state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER;
        final MachineConfig forced = DashboardCache.get()
                .forcedTicketConfig(TicketMachineDefaults.XIAMEN, entity.machineConfigured());
        final boolean off = state.contains(XiamenTicketMachineBlock.UI)
                && state.get(XiamenTicketMachineBlock.UI).poweredOff();
        final XiamenTicketMachineBlockEntity config = configOf(entity, upper);

        final boolean brt = block == XiamenMachines.brtTicket;
        final RawMesh mesh = RawModelJson.get(RawModelJson.id(brt ? "brt_sale_" + (upper ? "top" : "bottom") + (off ? "_off" : "") : upper ? MODEL_TOP : MODEL_BOTTOM));
        if (mesh == null) {
            return;
        }

        matrices.push();
        try {
            matrices.translate(0.5D, 0.0D, 0.5D);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(
                    rotationOf(state.get(XiamenTicketMachineBlock.FACING))));
            matrices.translate(-0.5D, 0.0D, -0.5D);

            final VertexConsumer consumer = vertexConsumers.getBuffer(off && !brt
                    // 关机态同样要剔除背面：屏幕上方透明面的背面采到不透明 UV，NoCull 会把它画出来盖住关机屏幕
                    ? RenderLayer.getEntityCutout(new Identifier("mtrlte", CLOSED_TEXTURE + ".png"))
                    : RawModelRenderer.cutoutLayer(mesh));
            RawModelRenderer.render(matrices, consumer, mesh, light, OverlayTexture.DEFAULT_UV);

            if (upper && !off) {
                drawScreenText(matrices, vertexConsumers, config, forced);
            }
        } catch (final Throwable ignored) {
            // 渲染失败不让客户端崩；最坏就是这一帧少画这台机器
        }
        matrices.pop();
    }

    /** 配置上下两段各存一份，渲染时优先取上段（屏幕在那一半）。 */
    private static XiamenTicketMachineBlockEntity configOf(final XiamenTicketMachineBlockEntity entity,
                                                            final boolean upper) {
        if (upper || entity.getWorld() == null) {
            return entity;
        }
        final var up = entity.getWorld().getBlockEntity(entity.getPos().up());
        return up instanceof final XiamenTicketMachineBlockEntity found ? found : entity;
    }

    /** 与福州售票机同一套朝向映射（模型原生朝南 +Z）。 */
    private static float rotationOf(final net.minecraft.util.math.Direction facing) {
        return switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    private void drawScreenText(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                final XiamenTicketMachineBlockEntity config, final MachineConfig forced) {
        final String rawText = forced != null && forced.text() != null && !forced.text().isBlank()
                ? forced.text() : config.screenText();
        final var sentences = ScreenSentences.parse(rawText);
        if (sentences.isEmpty()) {
            return;
        }
        final TicketScreenText.Style style = new TicketScreenText.Style(
                new Identifier("mtrlte", "heiti_light"),
                forced != null ? forced.textColor() : config.screenTextColor(),
                0.82F, 1.0F);
        final TicketScreenText.Spec spec = TicketScreenText.spec(SCREEN_X1, SCREEN_X2, SCREEN_Y0, SCREEN_Y1,
                SCREEN_Z, SCREEN_PX_W);
        final long now = System.currentTimeMillis();
        final int displayMode = forced != null ? forced.displayMode() : config.screenDisplayMode();
        final int align = forced != null ? forced.align() : config.screenAlign();
        if (displayMode != MachineConfig.DISPLAY_SCROLL) {
            final String sentence = sentences.get(ScreenSentences.fixedIndex(sentences.size(), now));
            final int fit = forced != null ? forced.fitMode() : config.screenFitMode();
            final boolean fancy = displayMode == MachineConfig.DISPLAY_FANCY
                    && sentences.size() > 1;
            if (fancy) {
                final long elapsed = ScreenSentences.fixedElapsed(now);
                if (elapsed < ScreenSentences.FANCY_FADE_MS) {
                    TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                            align, style, fit,
                            ScreenSentences.fancyAlpha(elapsed), null);
                    return;
                }
                if (elapsed > ScreenSentences.FIXED_SLOT_MS - ScreenSentences.FANCY_ERASE_MS) {
                    final float visible = ScreenSentences.fancyVisibleTop(elapsed);
                    final TicketScreenText.Wipe wipe = TicketScreenText.wipe(1.0F - visible, SCREEN_PX_W);
                    TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                            align, style, fit, 1.0F, wipe);
                    return;
                }
            }
            TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence,
                    align, style, fit, 1.0F, null);
            return;
        }

        // 滚动：每句滚完整段再切下一句；按真实时间选当前句与句内进度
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
