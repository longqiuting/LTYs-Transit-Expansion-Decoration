// 屏幕多句文案的解析与固定轮播节奏：句子用 [ ] 包围。
package dev.js.mtrheadlight.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 售票机屏幕的多句文案。
 *
 * <p>输入格式：每句用 {@code []} 包起来，例如
 * {@code [无票据打印|Service Center - No Print][暂停服务|Out of Service]}；
 * 没有 {@code []} 的旧内容按单句处理。
 */
public final class ScreenSentences {

    /** 固定模式每句停留时间（毫秒）。 */
    public static final long FIXED_SLOT_MS = 5_000L;
    /** 华丽模式：每句末尾由下往上擦除的时长、下一句开头渐显的时长（刻意放慢）。 */
    public static final long FANCY_ERASE_MS = 900L;
    public static final long FANCY_FADE_MS = 900L;
    /** 福州 LED 屏的擦除单独放慢。 */
    public static final long FUZHOU_FANCY_ERASE_MS = 1800L;

    private static final Pattern BRACKETED = Pattern.compile("\\[([^\\]]*)\\]");

    private ScreenSentences() {
    }

    /** 解析出所有句子；空串返回空列表。 */
    public static List<String> parse(final String raw) {
        final List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        final Matcher matcher = BRACKETED.matcher(raw);
        while (matcher.find()) {
            final String sentence = matcher.group(1).trim();
            if (!sentence.isEmpty()) {
                out.add(sentence);
            }
        }
        if (out.isEmpty()) {
            // 没有 []：兼容旧内容，整段算一句
            final String single = raw.trim();
            if (!single.isEmpty()) {
                out.add(single);
            }
        }
        return out;
    }

    /** 固定模式当前该显示第几句（每 5 秒一句，循环）。 */
    public static int fixedIndex(final int count, final long nowMs) {
        if (count <= 0) {
            return 0;
        }
        return (int) ((nowMs / FIXED_SLOT_MS) % count);
    }

    /** 固定模式下当前这句已经显示了多久（0..5000）。 */
    public static long fixedElapsed(final long nowMs) {
        return Math.floorMod(nowMs, FIXED_SLOT_MS);
    }

    /** 华丽模式这句开头的渐显透明度（1 = 完全显示）。 */
    public static float fancyAlpha(final long elapsed) {
        if (elapsed >= FANCY_FADE_MS) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, elapsed / (float) FANCY_FADE_MS));
    }

    /** 华丽模式句尾擦除时「仍可见的顶部比例」：1 = 没开始擦，0 = 擦完。 */
    public static float fancyVisibleTop(final long elapsed) {
        return fancyVisibleTop(elapsed, FANCY_ERASE_MS);
    }

    /** 指定擦除时长版本的可见比例（福州 LED 用更慢的时长）。 */
    public static float fancyVisibleTop(final long elapsed, final long eraseMs) {
        final long start = FIXED_SLOT_MS - eraseMs;
        if (elapsed <= start) {
            return 1.0F;
        }
        final float p = Math.max(0.0F, Math.min(1.0F, (elapsed - start) / (float) eraseMs));
        return 1.0F - p;
    }

    /** 擦除开始的时间点（毫秒，句内）。 */
    public static long fancyEraseStart(final long eraseMs) {
        return FIXED_SLOT_MS - eraseMs;
    }
}
