// 售票机矢量屏幕文字（厦门 / 香港共用）：黑体、中英双行、固定模式超长显示……、滚动逐句。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.xiamen.pids.PidsXiamenLayout;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenText;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

/**
 * 在售票机屏幕面上画黑体文字。
 *
 * <p>一个「句子」内可以用 {@code |} 分中文/英文两行（中文 1.5 倍字号）；只有一个语言时单行
 * 垂直居中。固定模式每句由调用方按 5 秒节奏选句，超长按屏幕宽截断并追加「……」；
 * 滚动模式按句内文字宽度算整句滚完的时间，滚完再切下一句。
 */
public final class TicketScreenText {

    /** 屏幕虚拟像素高度；宽度按屏面宽高比由调用方给。 */
    public static final float PX_H = 40.0F;
    /** 屏幕上下各留出的边距（px）——所有文字都画在中间可用区域里。 */
    public static final float PAD_Y = 5.0F;
    public static final float USABLE_H = PX_H - PAD_Y * 2.0F;
    public static final float PAD_X = 4.0F;
    public static final float EN_SIZE = 11.0F;
    /** 中文字号 = 英文 × 1.5。 */
    public static final float CN_SIZE = EN_SIZE * 1.5F;
    public static final float LINE_GAP = 2.5F;
    public static final int TEXT_RGB = 0xFFD83D;
    public static final float SCROLL_SPEED = 0.044F; // px/ms
    public static final float SCROLL_GAP = 32.0F;
    /** 擦除界限上的白色渐变高光：20% 不透明度，向可见一侧渐隐；宽度 = 屏高 × 20%。 */
    public static final float GLOW_ALPHA = 0.20F;
    public static final float GLOW_BAND_FRAC = 0.20F;
    private static final Identifier FLAT_WHITE = new Identifier("mtrlte", "textures/block/flat_white.png");

    /** 屏幕字体与字色：厦门/福州黑体黄字；港铁宋体白字。scale/yOffset 用来微调字体实际墨迹大小与上下位置。 */
    public record Style(Identifier font, int rgb, float scale, float yOffset) {
        public Style(final Identifier font, final int rgb) {
            this(font, rgb, 1.0F, 0.0F);
        }
    }

    public static final Style HEITI_YELLOW = new Style(new Identifier("mtrlte", "heiti"), 0xFFD83D);
    public static final Style SONGTI_WHITE = new Style(new Identifier("mtrlte", "songti"), 0xFFFFFF);

    /** 屏幕面几何：方块局部坐标（0..1）起止与朝外的 z。 */
    public record Spec(float x1, float x2, float y0, float y1, float z, float pxWidth) {
    }

    private record Layout(String[] lines, float[] sizes, float[] widths, float maxW, boolean two) {
    }

    private TicketScreenText() {
    }

    public static Spec spec(final float x1, final float x2, final float y0, final float y1,
                            final float z, final float pxWidth) {
        return new Spec(x1, x2, y0, y1, z, pxWidth);
    }

    /** 擦除半平面：nx*x + ny*y >= threshold 的屏幕像素可见（px 坐标系，y 向下）。 */
    public record Wipe(float nx, float ny, float threshold) {
    }

    /** 华丽擦除进度 0..1 → 逆时针偏 22.5° 的斜擦除半平面（从右下往左上擦）。 */
    public static Wipe wipe(final float progress, final float pxWidth) {
        final double a = Math.toRadians(22.5D);
        final float nx = (float) -Math.sin(a);
        final float ny = (float) -Math.cos(a);
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (final float[] p : new float[][]{{0, 0}, {pxWidth, 0}, {0, PX_H}, {pxWidth, PX_H}}) {
            final float proj = nx * p[0] + ny * p[1];
            min = Math.min(min, proj);
            max = Math.max(max, proj);
        }
        final float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        return new Wipe(nx, ny, min - 1.0F + (max - min + 2.0F) * clamped);
    }

    /** 固定/华丽单句：超长截断或缩放；alpha 为渐显；wipe 非空时按斜半平面擦除。 */
    public static void drawFixed(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                 final TextRenderer textRenderer, final Spec spec, final String sentence,
                                 final int align, final Style style, final int fitMode, final float alpha,
                                 final Wipe wipe) {
        if (vertexConsumers == null || sentence == null || sentence.isEmpty() || alpha <= 0.0F) {
            return;
        }
        final VertexConsumerProvider immediate = vertexConsumers;
        final float innerW = spec.pxWidth() - PAD_X * 2.0F;
        final Layout layout = layout(textRenderer, sentence, innerW,
                fitMode == dev.js.mtrheadlight.machine.MachineConfig.FIT_TRUNCATE, style);
        if (layout.lines[0].isEmpty()) {
            return;
        }
        float gap = LINE_GAP;
        float totalH = layout.sizes[0] + (layout.two ? gap + layout.sizes[1] : 0.0F);
        if (fitMode == dev.js.mtrheadlight.machine.MachineConfig.FIT_SCALE) {
            // 缩放：整句一起放大/缩小到既不超宽也不超高，填满屏幕可用区域
            final Layout raw = layout(textRenderer, sentence, innerW, false, style);
            final float rawTotal = raw.sizes[0] + (raw.two ? gap + raw.sizes[1] : 0.0F);
            float factor = Float.MAX_VALUE;
            if (raw.maxW > 0.0F) {
                factor = Math.min(factor, innerW / raw.maxW);
            }
            if (rawTotal > 0.0F) {
                factor = Math.min(factor, USABLE_H / rawTotal);
            }
            if (factor == Float.MAX_VALUE) {
                factor = 1.0F;
            }
            factor = Math.max(0.05F, factor);
            for (int i = 0; i < layout.lines.length; i++) {
                layout.lines[i] = raw.lines[i];
                layout.sizes[i] = raw.sizes[i] * factor;
                layout.widths[i] = raw.widths[i] * factor;
            }
            gap *= factor;
            totalH = layout.sizes[0] + (layout.two ? gap + layout.sizes[1] : 0.0F);
        }
        final MatrixStack stack = stackFor(matrices, spec);
        final float finalGap = gap;
        final float top = PAD_Y + (USABLE_H - totalH) * 0.5F + style.yOffset();
        final PidsXiamenLayout.HAlign hAlign = switch (align) {
            case 0 -> PidsXiamenLayout.HAlign.LEFT;
            case 2 -> PidsXiamenLayout.HAlign.RIGHT;
            default -> PidsXiamenLayout.HAlign.CENTER;
        };
        final float anchor = switch (align) {
            case 0 -> PAD_X;
            case 2 -> spec.pxWidth() - PAD_X;
            default -> spec.pxWidth() * 0.5F;
        };
        final int color = color(alpha, style.rgb());
        float y = top;
        float boundsMinX = Float.MAX_VALUE;
        float boundsMaxX = -Float.MAX_VALUE;
        final float clipLeft = PAD_X;
        final float clipRight = spec.pxWidth() - PAD_X;
        for (int i = 0; i < layout.lines.length; i++) {
            drawLine(stack, immediate, textRenderer, layout.lines[i], layout.sizes[i], anchor, y,
                    hAlign, color, clipLeft, clipRight,
                    wipe, style.font());
            final float w = layout.widths[i];
            final float rawLeft = switch (align) {
                case 0 -> PAD_X;
                case 2 -> spec.pxWidth() - PAD_X - w;
                default -> (spec.pxWidth() - w) * 0.5F;
            };
            final float lineLeft = Math.max(clipLeft, rawLeft);
            final float lineRight = Math.min(clipRight, rawLeft + w);
            if (lineRight > lineLeft) {
                boundsMinX = Math.min(boundsMinX, lineLeft);
                boundsMaxX = Math.max(boundsMaxX, lineRight);
            }
            y += layout.sizes[i] + gap;
        }
        if (wipe != null && boundsMaxX > boundsMinX && totalH > 0.0F) {
            drawWipeGlow(vertexConsumers, stack, boundsMinX, boundsMaxX, top, top + totalH, wipe);
        }
    }

    /** 沿斜擦除界限画一条 20% 白色渐变带（只裁在文字包围盒内；界限最亮，向可见侧渐隐到 0）。 */
    private static void drawWipeGlow(final VertexConsumerProvider vertexConsumers, final MatrixStack stack,
                                     final float x0, final float x1, final float y0, final float y1,
                                     final Wipe wipe) {
        final float nx = wipe.nx();
        final float ny = wipe.ny();
        final float t0 = wipe.threshold();
        final float band = Math.max(1.0F, (y1 - y0) * GLOW_BAND_FRAC);
        final float[] ax = {x0, x1, x1, x0};
        final float[] ay = {y0, y0, y1, y1};
        final float[] bx = new float[10];
        final float[] by = new float[10];
        int n = clipHalfPlane(ax, ay, 4, nx, ny, t0, true, bx, by);
        if (n < 3) {
            return;
        }
        final float[] cx = new float[10];
        final float[] cy = new float[10];
        n = clipHalfPlane(bx, by, n, nx, ny, t0 + band, false, cx, cy);
        if (n < 3) {
            return;
        }
        final VertexConsumer consumer = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(FLAT_WHITE));
        final MatrixStack.Entry entry = stack.peek();
        for (int i = 1; i < n - 1; i++) {
            emitGlowVertex(consumer, entry, cx[0], cy[0], nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i], cy[i], nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], nx, ny, t0, band);
            emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], nx, ny, t0, band);
        }
    }

    private static int clipHalfPlane(final float[] sx, final float[] sy, final int count,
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
                                       final float x, final float y, final float nx, final float ny,
                                       final float t0, final float band) {
        final float s = nx * x + ny * y;
        final float f = Math.max(0.0F, Math.min(1.0F, (s - t0) / band));
        final float a = GLOW_ALPHA * (1.0F - f);
        consumer.vertex(entry.getPositionMatrix(), x, y, 0.001F)
                .color(255, 255, 255, Math.max(0, Math.min(255, Math.round(a * 255.0F))))
                .texture(0.5F, 0.5F)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F)
                .next();
    }

    /** 滚动模式这一句整段滚完要多久（毫秒）。 */
    public static long scrollDurationMs(final TextRenderer textRenderer, final Spec spec,
                                        final String sentence, final Style style) {
        final Layout layout = layout(textRenderer, sentence, spec.pxWidth() - PAD_X * 2.0F, false, style);
        final float innerW = spec.pxWidth() - PAD_X * 2.0F;
        final float cycle = layout.maxW + SCROLL_GAP + innerW;
        return Math.max(1L, Math.round(cycle / SCROLL_SPEED));
    }

    /** 滚动模式单句：从右边进、左边出；localMs 是这一句已经滚了多久。 */
    public static void drawScroll(final MatrixStack matrices, final VertexConsumerProvider vertexConsumers,
                                  final TextRenderer textRenderer, final Spec spec, final String sentence,
                                  final long localMs, final Style style, final float alpha) {
        if (vertexConsumers == null || sentence == null || sentence.isEmpty() || alpha <= 0.0F) {
            return;
        }
        final VertexConsumerProvider immediate = vertexConsumers;
        final Layout layout = layout(textRenderer, sentence, spec.pxWidth() - PAD_X * 2.0F, false, style);
        final MatrixStack stack = stackFor(matrices, spec);
        final float innerW = spec.pxWidth() - PAD_X * 2.0F;
        final float cycle = layout.maxW + SCROLL_GAP + innerW;
        final float travelled = (localMs * SCROLL_SPEED) % cycle;
        final float left = (spec.pxWidth() - PAD_X) - travelled;
        final float bottom = PAD_Y + (USABLE_H - (layout.sizes[0]
                + (layout.two ? LINE_GAP + layout.sizes[1] : 0.0F))) * 0.5F + style.yOffset();
        final int color = color(alpha, style.rgb());
        float y = bottom;
        for (int i = 0; i < layout.lines.length; i++) {
            drawLine(stack, immediate, textRenderer, layout.lines[i], layout.sizes[i], left, y,
                    PidsXiamenLayout.HAlign.LEFT, color, PAD_X, spec.pxWidth() - PAD_X,
                    null, style.font());
            y += layout.sizes[i] + LINE_GAP;
        }
    }

    // ------------------------------------------------------------------ 内部

    private static MatrixStack stackFor(final MatrixStack matrices, final Spec spec) {
        final float sx = (spec.x2() - spec.x1()) / spec.pxWidth();
        final float sy = (spec.y1() - spec.y0()) / PX_H;
        final Matrix4f local = new Matrix4f(
                sx, 0.0F, 0.0F, 0.0F,
                0.0F, -sy, 0.0F, 0.0F,
                0.0F, 0.0F, 1.0F, 0.0F,
                spec.x1(), spec.y1(), spec.z(), 1.0F);
        final MatrixStack screenStack = new MatrixStack();
        screenStack.peek().getPositionMatrix().mul(
                new Matrix4f(matrices.peek().getPositionMatrix()).mul(local));
        return screenStack;
    }

    private static int color(final float alpha, final int rgb) {
        // TextRenderer.tweakTransparency 会把 alpha<4 当作「没写 alpha」强制拉满，渐显开头会整块闪一下；
        // 这里最低给 4/255，跳过 0 由调用方判断。
        final int a = Math.max(4, Math.min(255, Math.round(alpha * 255.0F)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static Layout layout(final TextRenderer tr, final String sentence, final float innerW,
                                 final boolean truncate, final Style style) {
        final Identifier font = style.font();
        final float fontScale = style.scale() > 0.0F ? style.scale() : 1.0F;
        String cn;
        String en;
        final int bar = sentence.indexOf('|');
        if (bar >= 0) {
            cn = sentence.substring(0, bar);
            en = sentence.substring(bar + 1);
            if (cn.isEmpty()) {
                cn = en;
                en = "";
            }
        } else if (containsCjk(sentence)) {
            cn = sentence;
            en = "";
        } else {
            cn = "";
            en = sentence;
        }
        final boolean two = !cn.isEmpty() && !en.isEmpty();
        final String[] lines = two ? new String[]{cn, en} : new String[]{cn.isEmpty() ? en : cn};
        final float[] sizes;
        if (two) {
            sizes = new float[]{CN_SIZE * fontScale, EN_SIZE * fontScale};
        } else {
            sizes = new float[]{(containsCjk(lines[0]) ? CN_SIZE : EN_SIZE) * fontScale};
        }
        if (truncate) {
            for (int i = 0; i < lines.length; i++) {
                lines[i] = fitEllipsis(tr, lines[i], sizes[i], innerW, font);
            }
        }
        final float[] widths = new float[lines.length];
        float maxW = 0.0F;
        for (int i = 0; i < lines.length; i++) {
            widths[i] = PidsXiamenText.width(tr, lines[i], sizes[i], font);
            maxW = Math.max(maxW, widths[i]);
        }
        return new Layout(lines, sizes, widths, maxW, two);
    }

    private static String fitEllipsis(final TextRenderer tr, final String text, final float size,
                                      final float maxW, final Identifier font) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (PidsXiamenText.width(tr, text, size, font) <= maxW) {
            return text;
        }
        final String ellipsis = "……";
        final float budget = maxW - PidsXiamenText.width(tr, ellipsis, size, font);
        if (budget <= 0.0F) {
            return ellipsis;
        }
        final StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            final int cp = text.codePointAt(i);
            final String next = new StringBuilder(sb).appendCodePoint(cp).toString();
            if (PidsXiamenText.width(tr, next, size, font) > budget) {
                break;
            }
            sb.appendCodePoint(cp);
            i += Character.charCount(cp);
        }
        return sb + ellipsis;
    }

    private static boolean containsCjk(final String text) {
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c >= 0x2E80 && c <= 0x9FFF || c >= 0xF900 && c <= 0xFAFF) {
                return true;
            }
        }
        return false;
    }

    private static void drawLine(final MatrixStack stack, final VertexConsumerProvider immediate,
                                 final TextRenderer tr, final String text, final float size,
                                 final float anchor, final float top, final PidsXiamenLayout.HAlign align,
                                 final int color, final float clipLeft, final float clipRight,
                                 final Wipe wipe, final Identifier font) {
        if (text == null || text.isEmpty()) {
            return;
        }
        final PidsXiamenText.Segment[] segments =
                new PidsXiamenText.Segment[]{new PidsXiamenText.Segment(text, size, color)};
        if (wipe != null) {
            PidsXiamenText.drawRunWithPlane(stack, tr, immediate, segments, anchor, top, size, align,
                    0.0F, font, clipLeft, clipRight, wipe.nx(), wipe.ny(), wipe.threshold());
        } else {
            PidsXiamenText.drawRun(stack, tr, immediate, segments,
                    anchor, top, size, align, 0.0F, clipLeft, clipRight,
                    Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, font);
        }
    }
}
