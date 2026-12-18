// 福州地铁售票机的渲染：本体（rawmodels）+ 两个 color 组（纯色）+ LED 走字屏。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import dev.js.mtrheadlight.pole.PoleColors;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * 售票机渲染：本体用 rawmodel 画（素材不是原版模型格式），两个 {@code color} 组和 LED 屏再各画一层。
 *
 * <p>关机模式（{@code MODE_OFF}）用 {@code fuzhou_ticket_machine_off} 贴图；方速 / 原版外观一致。
 * 面板颜色由数据源决定（车站色 / 线路色 / 玩家自选），LED 文字来自方块实体。
 */
public final class FuzhouMachineRenderer implements BlockEntityRenderer<FuzhouMachineBlockEntity> {

    private static final String OFF_TEXTURE = "textures/block/fuzhou_ticket_machine_off";
    /** 滚动速度（每秒多少个字宽）与两段之间的空白间隔（字宽倍数）。 */
    private static final float SCROLL_SPEED = 0.00024F; // 每毫秒走的屏幕宽度（≈ 0.24 / 秒）
    private static final float SCROLL_GAP = 0.1F;

    private static final Identifier FLAT_WHITE = new Identifier("mtrlte", "textures/block/flat_white.png");

    public FuzhouMachineRenderer(final BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(final FuzhouMachineBlockEntity entity, final float tickDelta,
                       final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                       final int light, final int overlay) {
        final var world = entity.getWorld();
        if (world == null || !(entity.getCachedState().getBlock() instanceof final FuzhouMachineBlock block)) {
            return;
        }
        final FuzhouMachineBlockEntity config = configOf(entity);
        final MachineConfig forced = DashboardCache.get()
                .forcedTicketConfig(TicketMachineDefaults.FUZHOU, config.machineConfigured());
        final boolean upper = FuzhouMachineBlock.isUpper(entity.getCachedState());
        try {
            matrices.push();
            matrices.translate(0.5D, 0.0D, 0.5D);
            matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y
                    .rotationDegrees(rotationOf(entity.getCachedState().get(FuzhouMachineBlock.FACING))));
            matrices.translate(-0.5D, 0.0D, -0.5D);

            final boolean off = config.mode() == FuzhouMachineBlockEntity.MODE_OFF;

            // 1) 本体
            final RawMesh body = RawModelJson.get(RawModelJson.id(block.rawModel(entity.getCachedState())));
            if (body != null) {
                final VertexConsumer consumer = vertexConsumers.getBuffer(
                        off ? cutoutLayerOf(OFF_TEXTURE) : RawModelRenderer.cutoutLayer(body));
                RawModelRenderer.render(matrices, consumer, body, light, OverlayTexture.DEFAULT_UV);
            }

            // 2) 面板颜色区（纯顶点色；关机时不画）
            if (!off) {
                final int rgb = resolveColor(config, forced);
                drawFlat(matrices, vertexConsumers,
                        RawModelJson.get(RawModelJson.id(block.colorModel(entity.getCachedState()))),
                        light,
                        ((rgb >> 16) & 0xFF) / 255.0F,
                        ((rgb >> 8) & 0xFF) / 255.0F,
                        (rgb & 0xFF) / 255.0F);
            }

            // 3) LED 走字屏（只有上半段有屏）
            if (!off && upper) {
                drawLed(matrices, vertexConsumers, config, forced);
            }

            matrices.pop();
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] fuzhou machine render skipped", t);
        }
    }

    /** 配置统一存在上半段的方块实体里；下段渲染时去上段取。 */
    private static FuzhouMachineBlockEntity configOf(final FuzhouMachineBlockEntity entity) {
        if (FuzhouMachineBlock.isUpper(entity.getCachedState()) || entity.getWorld() == null) {
            return entity;
        }
        final var up = entity.getWorld().getBlockEntity(entity.getPos().up());
        return up instanceof final FuzhouMachineBlockEntity upper ? upper : entity;
    }

    /** 面板颜色：车站色 / 线路色 / 玩家自选（全局强制覆盖开启时用覆盖配置）。 */
    private static int resolveColor(final FuzhouMachineBlockEntity entity, final MachineConfig forced) {
        final int source = forced != null ? forced.colorSource() : entity.colorSource();
        return switch (source) {
            case FuzhouMachineBlockEntity.COLOR_CUSTOM -> forced != null ? forced.custom() : entity.customColor();
            case FuzhouMachineBlockEntity.COLOR_LINE -> {
                // 玩家在面板里选的线路色优先；没选过（0）才回落到车站线路色
                final int chosen = (forced != null ? forced.line() : entity.lineColor()) & 0xFFFFFF;
                if (chosen != 0) {
                    yield chosen;
                }
                final int rgb = PoleColors.resolveLine(entity.getWorld(), entity.getPos());
                yield rgb == 0 ? 0xFFFFFF : rgb;
            }
            default -> {
                final int chosenStation = (forced != null ? forced.stationColor() : entity.stationColor()) & 0xFFFFFF;
                if (chosenStation != 0) {
                    yield chosenStation;
                }
                final int rgb = PoleColors.resolve(entity.getWorld(), entity.getPos());
                yield rgb == 0 ? 0xFFFFFF : rgb;
            }
        };
    }

    /**
     * LED 屏：点阵贴图贴在 screen 那一面（x 1..15、y 13..15、z=9）。支持多句（[句][句]）、
     * 中英双行（|）、显示类型 固定/滚动/华丽、适应方式 截断/缩放。
     */
    private static void drawLed(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                final FuzhouMachineBlockEntity config, final MachineConfig forced) {
        final String rawText = forced != null && forced.text() != null && !forced.text().isBlank()
                ? forced.text() : config.ledText();
        final int ledAlign = forced != null ? forced.align() : config.ledAlign();
        final int ledFitMode = forced != null ? forced.fitMode() : config.ledFitMode();
        final int ledTextColor = forced != null ? forced.textColor() : config.ledTextColor();
        final int ledDisplayMode = forced != null ? forced.displayMode() : config.ledDisplayMode();
        final java.util.List<String> sentences =
                dev.js.mtrheadlight.machine.ScreenSentences.parse(rawText);
        if (sentences.isEmpty()) {
            return;
        }
        final MatrixStack.Entry entry = matrices.peek();
        final float x1 = 1.0F / 16.0F;
        final float x2 = 15.0F / 16.0F;
        // 屏幕上下留边距（12%），文字不贴着屏边
        final float rawY0 = 13.0F / 16.0F;
        final float rawY1 = 15.0F / 16.0F;
        final float inset = (rawY1 - rawY0) * 0.12F;
        final float y0 = rawY0 + inset;
        final float y1 = rawY1 - inset;
        // 屏在模型的 +Z（南）那一面：模型默认朝南，facing=north 时正面朝玩家
        final float z = 9.8F / 16.0F + 0.002F;
        final float screenAspect = (x2 - x1) / (y1 - y0);
        final long now = System.currentTimeMillis();

        final int displayMode = ledDisplayMode;
        if (displayMode != dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_SCROLL) {
            final int count = sentences.size();
            final String sentence = sentences.get(
                    dev.js.mtrheadlight.machine.ScreenSentences.fixedIndex(count, now));
            final boolean fancy = displayMode == dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_FANCY
                    && count > 1;
            float alpha = 1.0F;
            float visible = 1.0F;
            if (fancy) {
                final long elapsed = dev.js.mtrheadlight.machine.ScreenSentences.fixedElapsed(now);
                alpha = dev.js.mtrheadlight.machine.ScreenSentences.fancyAlpha(elapsed);
                visible = dev.js.mtrheadlight.machine.ScreenSentences.fancyVisibleTop(elapsed,
                        dev.js.mtrheadlight.machine.ScreenSentences.FUZHOU_FANCY_ERASE_MS);
                if (alpha <= 0.0F || visible <= 0.0F) {
                    return;
                }
            }
            final int fitMode = ledFitMode;
            final boolean scale = fitMode == dev.js.mtrheadlight.machine.MachineConfig.FIT_SCALE;
            final boolean overflow = fitMode == dev.js.mtrheadlight.machine.MachineConfig.FIT_OVERFLOW;
            final FuzhouLedTextures.Entry led = (scale || overflow)
                    ? FuzhouLedTextures.get(sentence, ledTextColor)
                    : FuzhouLedTextures.getFitted(sentence, screenAspect, ledTextColor);
            if (led == null) {
                return;
            }
            float wf = led.aspect / screenAspect;
            float hf = 1.0F;
            if (scale) {
                // 缩放：整句等比缩到能塞进屏幕（长句缩字高，短句保持满高）
                if (wf > 1.0F) {
                    hf = 1.0F / wf;
                    wf = 1.0F;
                }
            } else if (!overflow) {
                wf = Math.min(1.0F, wf);
            }
            final float offset = switch (ledAlign) {
                case 0 -> 0.0F;
                case 2 -> 1.0F - wf;
                default -> (1.0F - wf) * 0.5F;
            };
            final float xa = x1 + (x2 - x1) * offset;
            final float xb = xa + (x2 - x1) * wf;
            final float h = (y1 - y0) * hf;
            final float yc = (y0 + y1) * 0.5F;
            final float ya = yc - h * 0.5F;
            final float yb = ya + h;
            final float rawW = xb - xa;
            final float visA = Math.max(xa, x1);
            final float visB = Math.min(xb, x2);
            if (rawW <= 0.0F || visB <= visA) {
                return;
            }
            // 跨区/截断都在屏幕边缘截掉：只画落在屏幕 x1..x2 内的部分，UV 按裁掉的比例缩放
            final float u0 = (visA - xa) / rawW;
            final float u1 = (visB - xa) / rawW;
            // 灯珠贴图带 mipmap：用半透明层混合，远处 mip 平均出来的 alpha 才不会在 cutout 阈值上忽隐忽现
            final RenderLayer layer = RenderLayer.getEntityTranslucent(led.id);
            final VertexConsumer consumer = vertexConsumers.getBuffer(layer);
            if (fancy && visible < 1.0F) {
                // 斜向擦除：轴从竖直逆时针转 22.5°（模型 +Z 面上看，x 向右、y 向上）
                final double a = Math.toRadians(22.5D);
                final float nx = (float) -Math.sin(a);
                final float ny = (float) Math.cos(a);
                float min = Float.MAX_VALUE;
                float max = -Float.MAX_VALUE;
                for (final float[] p : new float[][]{{x1, rawY0}, {x2, rawY0}, {x1, rawY1}, {x2, rawY1}}) {
                    final float proj = nx * p[0] + ny * p[1];
                    min = Math.min(min, proj);
                    max = Math.max(max, proj);
                }
                final float progress = 1.0F - visible;
                final float threshold = min - 1.0F + (max - min + 2.0F) * progress;
                texturedQuadWipe(entry, consumer, visA, visB, ya, yb, z, u0, u1, nx, ny, threshold, alpha);
            } else {
                texturedQuad(entry, consumer, visA, visB, ya, yb, z, u0, u1, 1.0F, 0.0F, alpha);
            }
            return;
        }

        // 滚动：每句各自用「整段滚完→空白→下一句」的时长；按真实时间选当前句与进度。
        final java.util.List<FuzhouLedTextures.Entry> entries = new java.util.ArrayList<>();
        final java.util.List<Float> spans = new java.util.ArrayList<>();
        final java.util.List<Long> durations = new java.util.ArrayList<>();
        long totalMs = 0L;
        for (final String sentence : sentences) {
            final FuzhouLedTextures.Entry led = FuzhouLedTextures.get(sentence, ledTextColor);
            if (led == null) {
                continue;
            }
            final float span = led.aspect / screenAspect;
            final float cycle = span + 1.0F + SCROLL_GAP;
            final long duration = Math.max(1L, Math.round(cycle / SCROLL_SPEED));
            entries.add(led);
            spans.add(span);
            durations.add(duration);
            totalMs += duration;
        }
        if (entries.isEmpty() || totalMs <= 0L) {
            return;
        }
        long t = now % totalMs;
        int index = 0;
        while (index < entries.size() - 1 && t >= durations.get(index)) {
            t -= durations.get(index);
            index++;
        }
        final FuzhouLedTextures.Entry led = entries.get(index);
        final float span = spans.get(index);
        final float cycle = span + 1.0F + SCROLL_GAP;
        final float travelled = (t * SCROLL_SPEED) % cycle;
        final float left = 1.0F - travelled; // 文字左边缘在屏幕上的位置（1 = 右侧外面）
        final float visibleStart = Math.max(0.0F, left);
        final float visibleEnd = Math.min(1.0F, left + span);
        if (visibleEnd <= visibleStart) {
            return; // 整段都在屏幕外
        }
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(led.id));
        final float xa = x1 + (x2 - x1) * visibleStart;
        final float xb = x1 + (x2 - x1) * visibleEnd;
        final float ua = (visibleStart - left) / span;
        final float ub = (visibleEnd - left) / span;
        texturedQuad(entry, consumer, xa, xb, y0, y1, z, ua, ub, 1.0F, 0.0F, 1.0F);
    }

    /** 斜向擦除：把整块文字矩形按半平面 nx*x+ny*y>=threshold 裁剪，三角扇每片补成退化四边形。 */
    private static void texturedQuadWipe(final MatrixStack.Entry entry, final VertexConsumer consumer,
                                         final float x1, final float x2, final float y0, final float y1,
                                         final float z, final float u0, final float u1,
                                         final float nx, final float ny,
                                         final float threshold, final float alpha) {
        final float[] px = {x1, x2, x2, x1};
        final float[] py = {y0, y0, y1, y1};
        final float[] pu = {u0, u1, u1, u0};
        final float[] pv = {1.0F, 1.0F, 0.0F, 0.0F};
        final float[] qx = new float[8];
        final float[] qy = new float[8];
        final float[] qu = new float[8];
        final float[] qv = new float[8];
        int m = 0;
        for (int i = 0; i < 4; i++) {
            final int prev = (i + 3) % 4;
            final float fPrev = nx * px[prev] + ny * py[prev] - threshold;
            final float fCur = nx * px[i] + ny * py[i] - threshold;
            final boolean inPrev = fPrev >= 0.0F;
            final boolean inCur = fCur >= 0.0F;
            if (inPrev != inCur) {
                final float t = fPrev / (fPrev - fCur);
                qx[m] = px[prev] + (px[i] - px[prev]) * t;
                qy[m] = py[prev] + (py[i] - py[prev]) * t;
                qu[m] = pu[prev] + (pu[i] - pu[prev]) * t;
                qv[m] = pv[prev] + (pv[i] - pv[prev]) * t;
                m++;
            }
            if (inCur) {
                qx[m] = px[i];
                qy[m] = py[i];
                qu[m] = pu[i];
                qv[m] = pv[i];
                m++;
            }
        }
        if (m < 3) {
            return;
        }
        for (int i = 1; i < m - 1; i++) {
            emitTexturedVertex(entry, consumer, qx[0], qy[0], z, qu[0], qv[0], alpha);
            emitTexturedVertex(entry, consumer, qx[i], qy[i], z, qu[i], qv[i], alpha);
            emitTexturedVertex(entry, consumer, qx[i + 1], qy[i + 1], z, qu[i + 1], qv[i + 1], alpha);
            emitTexturedVertex(entry, consumer, qx[i + 1], qy[i + 1], z, qu[i + 1], qv[i + 1], alpha);
        }
    }

    /** 斜擦除界限上的 20% 白色渐变带（界限最亮，向可见侧渐隐）。 */
    private static void drawWipeGlow(final MatrixStack.Entry entry, final VertexConsumerProvider vertexConsumers,
                                     final float x1, final float x2, final float y0, final float y1,
                                     final float z, final float nx, final float ny, final float t0) {
        final float band = (y1 - y0) * 0.20F;
        final float[] ax = {x1, x2, x2, x1};
        final float[] ay = {y0, y0, y1, y1};
        final float[] bx = new float[10];
        final float[] by = new float[10];
        int n = clipGlow(ax, ay, 4, nx, ny, t0, true, bx, by);
        if (n < 3) {
            return;
        }
        final float[] cx = new float[10];
        final float[] cy = new float[10];
        n = clipGlow(bx, by, n, nx, ny, t0 + band, false, cx, cy);
        if (n < 3) {
            return;
        }
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(FLAT_WHITE));
        for (int i = 1; i < n - 1; i++) {
            emitGlowVertex(consumer, entry, cx[0], cy[0], z, nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i], cy[i], z, nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], z, nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], z, nx, ny, t0, band);
        }
    }

    private static int clipGlow(final float[] sx, final float[] sy, final int count,
                                final float nx, final float ny, final float threshold,
                                final boolean keepGreater, final float[] ox, final float[] oy) {
        int m = 0;
        for (int i = 0; i < count; i++) {
            final int prev = (i + count - 1) % count;
            final float fPrev = nx * sx[prev] + ny * sy[prev] - threshold;
            final float fCur = nx * sx[i] + ny * sy[i] - threshold;
            final boolean inPrev = keepGreater ? fPrev >= 0.0F : fPrev <= 0.0F;
            final boolean inCur = keepGreater ? fCur >= 0.0F : fCur <= 0.0F;
            if (inPrev != inCur) {
                final float t = fPrev / (fPrev - fCur);
                ox[m] = sx[prev] + (sx[i] - sx[prev]) * t;
                oy[m] = sy[prev] + (sy[i] - sy[prev]) * t;
                m++;
            }
            if (inCur) {
                ox[m] = sx[i];
                oy[m] = sy[i];
                m++;
            }
        }
        return m;
    }

    private static void emitGlowVertex(final VertexConsumer consumer, final MatrixStack.Entry entry,
                                       final float x, final float y, final float z,
                                       final float nx, final float ny, final float t0, final float band) {
        final float s = nx * x + ny * y;
        final float f = Math.max(0.0F, Math.min(1.0F, (s - t0) / band));
        final float a = 0.20F * (1.0F - f);
        final int light = net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE;
        consumer.vertex(entry.getPositionMatrix(), x, y, z)
                .color(255, 255, 255, Math.max(0, Math.min(255, Math.round(a * 255.0F))))
                .texture(0.5F, 0.5F).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
    }

    private static void emitTexturedVertex(final MatrixStack.Entry entry, final VertexConsumer consumer,
                                           final float x, final float y, final float z,
                                           final float u, final float v, final float alpha) {
        final int light = net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE;
        final int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        consumer.vertex(entry.getPositionMatrix(), x, y, z)
                .color(255, 255, 255, a).texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
    }

    private static void texturedQuad(final MatrixStack.Entry entry, final VertexConsumer consumer,
                                     final float x1, final float x2, final float y0, final float y1,
                                     final float z, final float u0, final float u1,
                                     final float vBottom, final float vTop, final float alpha) {
        // 屏是自发光：直接满亮，夜里也看得清
        final int light = net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE;
        final int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        consumer.vertex(entry.getPositionMatrix(), x1, y0, z)
                .color(255, 255, 255, a).texture(u0, vBottom)
                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
        consumer.vertex(entry.getPositionMatrix(), x2, y0, z)
                .color(255, 255, 255, a).texture(u1, vBottom)
                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
        consumer.vertex(entry.getPositionMatrix(), x2, y1, z)
                .color(255, 255, 255, a).texture(u1, vTop)
                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
        consumer.vertex(entry.getPositionMatrix(), x1, y1, z)
                .color(255, 255, 255, a).texture(u0, vTop)
                .overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F).next();
    }

    /** 纯色块：不走贴图（否则会采样到图集里的像素，浅色块里掺黑），用 1×1 纯白贴图 + 顶点色。 */
    private static void drawFlat(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                 final RawMesh mesh, final int light,
                                 final float r, final float g, final float b) {
        if (mesh == null) {
            return;
        }
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntitySolid(FLAT_WHITE));
        final MatrixStack.Entry entry = matrices.peek();
        for (final RawMesh.Quad quad : mesh.quads()) {
            final float shade = quad.fullBright() ? 1.0F : quad.shade();
            final float[][] pos = quad.pos();
            final float[] n = quad.normal();
            for (int i = 0; i < 4; i++) {
                consumer.vertex(entry.getPositionMatrix(),
                                pos[i][0] / 16.0F, pos[i][1] / 16.0F, pos[i][2] / 16.0F)
                        .color(shade * r, shade * g, shade * b, 1.0F)
                        .texture(0.5F, 0.5F)
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(light)
                        .normal(entry.getNormalMatrix(), n[0], n[1], n[2])
                        .next();
            }
        }
    }

    /**
     * 朝向 → 绕 Y 的旋转角度。与厦门售票机的 blockstate {@code "y"} 表逐项相同
     * （{@code XiamenMachineBlock#blockRotation}）：模型原生朝南，FACING 指向机器正面。
     */
    private static float rotationOf(final net.minecraft.util.math.Direction facing) {
        return switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            case WEST -> 270.0F;
            default -> 0.0F; // SOUTH：模型原生朝向
        };
    }

    /** 关机贴图那一层。 */
    private static RenderLayer cutoutLayerOf(final String texture) {
        return RenderLayer.getEntityCutoutNoCull(new Identifier("mtrlte", texture + ".png"));
    }
}
