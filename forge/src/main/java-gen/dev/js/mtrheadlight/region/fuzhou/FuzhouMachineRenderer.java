// 福州地铁售票机的渲染：本体（rawmodels）+ 两个 color 组（纯色）+ LED 走字屏。
package dev.js.mtrheadlight.region.fuzhou;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.pole.PoleColors;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 售票机渲染：本体用 rawmodel 画（素材不是原版模型格式），两个 {@code color} 组和 LED 屏再各画一层。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code FuzhouMachineRenderer.java} 一一对应）：
 * {@code MatrixStack} → {@code PoseStack}，{@code VertexConsumerProvider} → {@code MultiBufferSource}，
 * {@code RotationAxis.POSITIVE_Y} → {@code Axis.YP}，{@code RenderLayer} → {@code RenderType}，
 * {@code LightmapTextureManager.MAX_LIGHT_COORDINATE} → {@code LightTexture.FULL_BRIGHT}，
 * {@code OverlayTexture.DEFAULT_UV} → {@code OverlayTexture.NO_OVERLAY}。
 *
 * <p>关机模式（{@code MODE_OFF}）用 {@code fuzhou_ticket_machine_off} 贴图；方速 / 原版外观一致。
 * 面板颜色由数据源决定（车站色 / 线路色 / 玩家自选），LED 文字来自方块实体。
 */
public final class FuzhouMachineRenderer implements BlockEntityRenderer<FuzhouMachineBlockEntity> {

    private static final String OFF_TEXTURE = "textures/block/fuzhou_ticket_machine_off";
    /** 滚动速度（每秒多少个字宽）与两段之间的空白间隔（字宽倍数）。 */
    private static final float SCROLL_SPEED = 0.00024F;
    private static final float SCROLL_GAP = 0.1F;

    private static final ResourceLocation FLAT_WHITE = new ResourceLocation("mtrlte", "textures/block/flat_white.png");

    public FuzhouMachineRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final FuzhouMachineBlockEntity entity, final float tickDelta,
                       final PoseStack matrices, final MultiBufferSource vertexConsumers,
                       final int light, final int overlay) {
        final Level world = entity.getLevel();
        if (world == null || !(entity.getBlockState().getBlock() instanceof final FuzhouMachineBlock block)) {
            return;
        }
        final FuzhouMachineBlockEntity config = configOf(entity);
        final boolean upper = FuzhouMachineBlock.isUpper(entity.getBlockState());
        try {
            matrices.pushPose();
            matrices.translate(0.5D, 0.0D, 0.5D);
            matrices.mulPose(Axis.YP.rotationDegrees(rotationOf(entity.getBlockState().getValue(FuzhouMachineBlock.FACING))));
            matrices.translate(-0.5D, 0.0D, -0.5D);

            final boolean off = config.mode() == FuzhouMachineBlockEntity.MODE_OFF;

            // 1) 本体
            final RawMesh body = RawModelJson.get(RawModelJson.id(block.rawModel(entity.getBlockState())));
            if (body != null) {
                final VertexConsumer consumer = vertexConsumers.getBuffer(
                        off ? cutoutLayerOf(OFF_TEXTURE) : RawModelRenderer.cutoutLayer(body));
                RawModelRenderer.render(matrices, consumer, body, light, OverlayTexture.NO_OVERLAY);
            }

            // 2) 面板颜色区（纯顶点色；关机时不画）
            if (!off) {
                final int rgb = resolveColor(config);
                drawFlat(matrices, vertexConsumers,
                        RawModelJson.get(RawModelJson.id(block.colorModel(entity.getBlockState()))),
                        light,
                        ((rgb >> 16) & 0xFF) / 255.0F,
                        ((rgb >> 8) & 0xFF) / 255.0F,
                        (rgb & 0xFF) / 255.0F);
            }

            // 3) LED 走字屏（只有上半段有屏）
            if (!off && upper) {
                drawLed(matrices, vertexConsumers, config);
            }

            matrices.popPose();
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] fuzhou machine render skipped", t);
        }
    }

    /** 配置统一存在上半段的方块实体里；下段渲染时去上段取。 */
    private static FuzhouMachineBlockEntity configOf(final FuzhouMachineBlockEntity entity) {
        if (FuzhouMachineBlock.isUpper(entity.getBlockState()) || entity.getLevel() == null) {
            return entity;
        }
        final BlockEntity up = entity.getLevel().getBlockEntity(entity.getBlockPos().above());
        return up instanceof final FuzhouMachineBlockEntity upper ? upper : entity;
    }

    /** 面板颜色：车站色 / 线路色 / 玩家自选。 */
    private static int resolveColor(final FuzhouMachineBlockEntity entity) {
        return switch (entity.colorSource()) {
            case FuzhouMachineBlockEntity.COLOR_CUSTOM -> entity.customColor();
            case FuzhouMachineBlockEntity.COLOR_LINE -> {
                // 玩家在面板里选的线路色优先；没选过（0）才回落到车站线路色
                final int chosen = entity.lineColor() & 0xFFFFFF;
                if (chosen != 0) {
                    yield chosen;
                }
                final int rgb = PoleColors.resolveLine(entity.getLevel(), entity.getBlockPos());
                yield rgb == 0 ? 0xFFFFFF : rgb;
            }
            default -> {
                final int rgb = PoleColors.resolve(entity.getLevel(), entity.getBlockPos());
                yield rgb == 0 ? 0xFFFFFF : rgb;
            }
        };
    }

    /**
     * LED 屏：点阵贴图贴在 screen 那一面（x 1..15、y 13..15、z=9），滚动时 UV 横向跑，
     * 越界就再画一片接上，做到无缝循环。
     */
    private static void drawLed(final PoseStack matrices, final MultiBufferSource vertexConsumers,
                                final FuzhouMachineBlockEntity config) {
        final FuzhouLedTextures.Entry led = FuzhouLedTextures.get(config.ledText());
        if (led == null) {
            return;
        }
        // cutout：透明像素直接丢弃，文字才没有黑底
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityCutout(led.id));
        final PoseStack.Pose entry = matrices.last();
        final float x1 = 1.0F / 16.0F;
        final float x2 = 15.0F / 16.0F;
        final float y0 = 13.0F / 16.0F;
        final float y1 = 15.0F / 16.0F;
        // 屏在模型的 +Z（南）那一面：模型默认朝南，facing=north 时正面朝玩家
        final float z = 9.8F / 16.0F + 0.002F;
        final float screenAspect = (x2 - x1) / (y1 - y0);
        final float span = Math.min(1.0F, screenAspect / led.aspect);

        if (!config.ledScroll()) {
            // 固定：整段居中
            final float u0 = (1.0F - span) * 0.5F;
            ledQuad(entry, consumer, x1, x2, y0, y1, z, u0, u0 + span);
            return;
        }
        // 滚动（跑马灯）：整段从右边进、往左移、从左边出去，之后空一段再来下一段
        // 用真实时间（毫秒）并先取模：直接乘 1.7e12 会丢精度，表现就是「完全不动」
        final long time = System.currentTimeMillis() % 3_600_000L;
        final float cycle = span + 1.0F + SCROLL_GAP;
        final float travelled = (time * SCROLL_SPEED) % cycle;
        final float left = 1.0F - travelled; // 文字左边缘在屏幕上的位置（1 = 右侧外面）
        final float visibleStart = Math.max(0.0F, left);
        final float visibleEnd = Math.min(1.0F, left + span);
        if (visibleEnd <= visibleStart) {
            return; // 整段都在屏幕外
        }
        final float xa = x1 + (x2 - x1) * visibleStart;
        final float xb = x1 + (x2 - x1) * visibleEnd;
        final float ua = (visibleStart - left) / span;
        final float ub = (visibleEnd - left) / span;
        ledQuad(entry, consumer, xa, xb, y0, y1, z, ua, ub);
    }

    private static void ledQuad(final PoseStack.Pose entry, final VertexConsumer consumer,
                                final float x1, final float x2, final float y0, final float y1,
                                final float z, final float u0, final float u1) {
        // 屏是自发光：直接满亮，夜里也看得清
        final int light = LightTexture.FULL_BRIGHT;
        consumer.vertex(entry.pose(), x1, y0, z)
                .color(255, 255, 255, 255).uv(u0, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
        consumer.vertex(entry.pose(), x2, y0, z)
                .color(255, 255, 255, 255).uv(u1, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
        consumer.vertex(entry.pose(), x2, y1, z)
                .color(255, 255, 255, 255).uv(u1, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
        consumer.vertex(entry.pose(), x1, y1, z)
                .color(255, 255, 255, 255).uv(u0, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
    }

    /** 纯色块：不走贴图（否则会采样到图集里的像素，浅色块里掺黑），用 1×1 纯白贴图 + 顶点色。 */
    private static void drawFlat(final PoseStack matrices, final MultiBufferSource vertexConsumers,
                                 final RawMesh mesh, final int light,
                                 final float r, final float g, final float b) {
        if (mesh == null) {
            return;
        }
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entitySolid(FLAT_WHITE));
        final PoseStack.Pose entry = matrices.last();
        for (final RawMesh.Quad quad : mesh.quads()) {
            final float shade = quad.fullBright() ? 1.0F : quad.shade();
            final float[][] pos = quad.pos();
            final float[] n = quad.normal();
            for (int i = 0; i < 4; i++) {
                consumer.vertex(entry.pose(),
                                pos[i][0] / 16.0F, pos[i][1] / 16.0F, pos[i][2] / 16.0F)
                        .color(shade * r, shade * g, shade * b, 1.0F)
                        .uv(0.5F, 0.5F)
                        .overlayCoords(OverlayTexture.NO_OVERLAY)
                        .uv2(light)
                        .normal(entry.normal(), n[0], n[1], n[2])
                        .endVertex();
            }
        }
    }

    /**
     * 朝向 → 绕 Y 的旋转角度。与厦门售票机的 blockstate {@code "y"} 表逐项相同
     * （{@code XiamenMachineBlock#blockRotation}）：模型原生朝南，FACING 指向机器正面。
     */
    private static float rotationOf(final Direction facing) {
        return switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 270.0F;
            case WEST -> 90.0F;
            default -> 0.0F; // SOUTH：模型原生朝向
        };
    }

    /** 关机贴图那一层。 */
    private static RenderType cutoutLayerOf(final String texture) {
        return RenderType.entityCutoutNoCull(new ResourceLocation("mtrlte", texture + ".png"));
    }
}
