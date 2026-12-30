// 「厦门地铁资料取阅栏」的成书生成：全局配置（DashboardSettings）→ 成书 ItemStack。
// 两端共用（服务端发给玩家 / 客户端从 S2C 快照读同一份配置），不 import 任何客户端类。
package dev.js.mtrheadlight.xiamen.access;

import java.util.ArrayList;
import java.util.List;

import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.WrittenBookItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.text.Text;

/**
 * 「厦门地铁资料取阅栏」右键给出的原版成书（{@code minecraft:written_book}）怎么造。
 *
 * <h2>文本从哪来（两层：本块文案 + 仪表板全局配置）</h2>
 * <p>谁生效完全交给 {@link DashboardSettings#resolvedAccessContent(String, String, boolean)}
 * 这一个入口（三档覆盖，和售票机 {@code ticketOverridden} 逐档对照）：
 * <ul>
 *   <li><b>关</b>（{@link DashboardSettings#OVERRIDE_OFF}）＝默认内容：用本块自己的文案；
 *       没单独配置过 / 空白 → 内置默认页 {@link #DEFAULT_TEXT}（全局配置不看）；</li>
 *   <li><b>开</b>（{@link DashboardSettings#OVERRIDE_OPEN}，出厂默认）＝配置覆盖：这一块用刷子
 *       单独配置过（{@code configured}）且文案非空白 → 本块文案；否则用仪表板全局配置
 *       （全局也空白再退回 {@link #DEFAULT_TEXT}）；</li>
 *   <li><b>强制</b>（{@link DashboardSettings#OVERRIDE_FORCE}）＝强制覆盖：不管本块文案，
 *       全局配置原样（空配置 = 空页）；新放下的取阅栏（{@code configured == false}）也走这一档，
 *       拿到的是全局配置而不是空白页。</li>
 * </ul>
 * 全局配置的同步走 {@code DashboardNet}（服务端权威 + S2C 整份快照），客户端镜像在
 * {@link DashboardCache}；方块自己那份文案存在方块实体 NBT 并由 {@link InformationAccessNet}
 * 同步。取书在服务端（{@code InformationAccessBlock#onUse}）读权威值，所以两端内容一致。
 *
 * <h2>成书 NBT（1.20.1 原版格式）</h2>
 * <ul>
 *   <li>{@code title} / {@code author}：纯字符串；</li>
 *   <li>{@code pages}：字符串列表，<b>每一页是一段 JSON 文本组件</b>（原版 {@code WrittenBookItem} /
 *       {@code BookScreen} 用 {@code Text.Serializer.fromJson} 读，和 {@code BookEditScreen} 签名时写的一致）；</li>
 *   <li>{@code generation = 0}、{@code resolved = true}：避免「未解析 / 需要服务器解析」那条路径。</li>
 * </ul>
 *
 * <h2>分页：按原版 1.20.1 {@code BookScreen} 的实际排版规则</h2>
 * <p>原版成书界面<b>不</b>会把一页装不下的字挪到下一页：{@code BookScreen} 对每页做
 * {@code textRenderer.wrapLines(page, 114)}，然后只画 {@code Math.min(128 / 9, lines.size()) = 14} 行
 * （第 15 行起直接看不到，也不会翻到下一页）。所以长文本必须在这里按<b>同样的行宽 / 行数</b>先折好：
 * <ul>
 *   <li>行宽 {@value #PAGE_TEXT_WIDTH}px：ASCII 0x20..0x7E 用原版 {@code ascii.png} / space 字体量出来的
 *       精确前进宽（{@link #ASCII_WIDTHS}）；其它字符按 {@value #NON_ASCII_WIDTH}px 保守估算
 *       （原版 1.20.1 的 CJK unifont 是 9px、带重音拉丁位图最大 10px，没有任何字宽超过它）。
 *       估算只会偏宽不会偏窄，所以这里折出来的每一行在原版 {@code wrapLines} 里都不会再被折行；</li>
 *   <li>每页最多 {@value #MAX_LINES_PER_PAGE} 行（和原版 128/9 = 14 行一致）；</li>
 *   <li>排版前先按配置界面的规矩清洗：{@code \r\n}/\r → \n，Tab → 空格，去掉 {@code §} 与其它控制字符
 *       （{@code §} 会被原版当格式化符吃掉，{@code §l} 还会加粗把行撑宽）。</li>
 * </ul>
 *
 * <h2>100 页容量上限：不静默丢内容</h2>
 * <p>原版成书最多 100 页 = 100 × 14 = {@value #MAX_TOTAL_LINES} 行。本地配置上限
 * {@link DashboardSettings#MAX_ACCESS_TEXT}（2048 字），常见文本（中文 / 英文）折行后约 10~15 页，
 * 远在 100 页以内；只有「几乎全是换行」这种极端文本会超。真超了也不悄悄截断：保留前
 * {@code 1400 - 1} 行，并在第 100 页最后一行写上 {@link #TRUNCATED_NOTICE}（宽度 80px &lt; 114px，
 * 不会再被折行）。
 */
public final class InformationAccessBook {

    /** 成书的标题。 */
    public static final String TITLE = "资料取阅栏";

    /** 成书的作者。 */
    public static final String AUTHOR = "厦门地铁";

    /** 本块没单独配置（或配置空白）/ 全局配置空白时退回的内置默认页。 */
    public static final String DEFAULT_TEXT = "厦门地铁资料取阅栏";

    /** 原版 1.20.1 {@code BookScreen} 的正文行宽：{@code textRenderer.wrapLines(page, 114)}。 */
    private static final int PAGE_TEXT_WIDTH = 114;

    /** 原版 {@code BookScreen} 一页最多画几行：{@code Math.min(128 / 9, lines.size())} = 14。 */
    private static final int MAX_LINES_PER_PAGE = 14;

    /** 原版成书页数上限。 */
    private static final int MAX_PAGES = 100;

    /** 100 页能装下的总行数。 */
    private static final int MAX_TOTAL_LINES = MAX_PAGES * MAX_LINES_PER_PAGE;

    /** 超过 {@link #MAX_PAGES} 页时放在最后一页最后一行的提示（不静默丢内容）。 */
    public static final String TRUNCATED_NOTICE = "…（后文已省略）";

    /**
     * 原版 1.20.1 默认字体里 ASCII 0x20..0x7E 的前进宽（px），下标 = 码点 - 0x20。
     *
     * <p>取自原版 {@code assets/minecraft/font/include/default.json}（space 字体给空格 = 4，
     * {@code ascii.png} 的 8x8 字格按 {@code BitmapFont} 的 {@code (int)(0.5 + startX * scale) + 1}
     * 算出来的就是这些值）。不在 ASCII 范围的字符统一按 {@link #NON_ASCII_WIDTH} 保守估算。
     */
    private static final int[] ASCII_WIDTHS = {
            4, 2, 4, 6, 6, 6, 6, 2, 4, 4, 4, 6, 2, 6, 2, 6,
            6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 2, 2, 5, 6, 5, 6,
            7, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,
            6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 4, 6, 6,
            3, 6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6, 6, 6,
            6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6, 4, 2, 4, 7
    };

    /**
     * 非 ASCII 字符的保守前进宽（px）：原版 1.20.1 单字符前进宽最大 10px
     * （CJK unifont 16x16 字模 = 9px，accented.png 里最宽的拉丁连字 = 10px），
     * 按 10px 估只会把行折得更早，保证客户端不会再折行。
     */
    private static final int NON_ASCII_WIDTH = 10;

    /** 零宽不连字 U+200C：原版 space 字体显式给 0。 */
    private static final int ZERO_WIDTH_NON_JOINER = 0x200C;

    /** 原版格式化符（会被原版当样式码吞掉，还会加粗撑宽行），排版前统一去掉。 */
    private static final int SECTION_SIGN = 0x00A7;

    private InformationAccessBook() {
    }

    /** 按当前生效的全局配置镜像造一本书（服务端镜像 / 客户端快照都是 {@link DashboardCache#live()}）。 */
    public static ItemStack create() {
        return create(DashboardCache.live());
    }

    /** 按给定配置造一本书（等价于一块没单独配置过的取阅栏：只看全局配置那一层）。 */
    public static ItemStack create(final DashboardSettings settings) {
        final String text = settings == null
                ? DEFAULT_TEXT : settings.resolvedAccessContent(DEFAULT_TEXT);
        return build(text);
    }

    /**
     * 按给定配置 + <b>这一块自己的文案与配置标志</b>造一本书（{@code InformationAccessBlock#onUse} 用）。
     * 三档覆盖语义见类注释 / {@link DashboardSettings#resolvedAccessContent(String, String, boolean)}。
     *
     * @param settings        服务端权威配置（{@code null} 时退回内置默认 / 本块文案）
     * @param blockText       这一块自己的文案（没单独配置过 = 空串或 {@code null}）
     * @param blockConfigured 这一块有没有被玩家用刷子单独保存过配置
     */
    public static ItemStack create(final DashboardSettings settings, final String blockText,
                                   final boolean blockConfigured) {
        final String text;
        if (settings == null) {
            final String own = DashboardSettings.clampAccessText(blockText);
            text = own.isBlank() ? DEFAULT_TEXT : own;
        } else {
            text = settings.resolvedAccessContent(DEFAULT_TEXT, blockText, blockConfigured);
        }
        return build(text);
    }

    /** 把最终生效的整段文案装成一本原版成书。 */
    private static ItemStack build(final String text) {
        final List<String> pages = paginate(text);

        final ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        final NbtCompound nbt = new NbtCompound();
        nbt.putString(WrittenBookItem.TITLE_KEY, TITLE);
        nbt.putString(WrittenBookItem.AUTHOR_KEY, AUTHOR);
        nbt.putInt(WrittenBookItem.GENERATION_KEY, 0);
        nbt.putBoolean(WrittenBookItem.RESOLVED_KEY, true);
        final NbtList pageTags = new NbtList();
        for (final String page : pages) {
            pageTags.add(NbtString.of(Text.Serializer.toJson(Text.literal(page))));
        }
        nbt.put(WrittenBookItem.PAGES_KEY, pageTags);
        stack.setNbt(nbt);
        return stack;
    }

    /**
     * 把整段文案按原版 {@code BookScreen} 的行宽 / 行数折成成书的「页」列表（至少一页；空白文案 = 一页空页）。
     *
     * @param raw 原文（可含 {@code \n} / {@code \r\n}；{@code null} 当空串）
     * @return 每页一段纯文本（不含 JSON 包装），顺序即书页顺序；不超过 {@value #MAX_PAGES} 页
     */
    public static List<String> paginate(final String raw) {
        final String normalized = normalize(raw);
        final List<String> lines = new ArrayList<>();
        if (normalized.isBlank()) {
            // 空白文案 = 一页空页（保持以前的行为）。
            lines.add("");
        } else {
            int start = 0;
            while (true) {
                final int nl = normalized.indexOf('\n', start);
                final String sourceLine = nl < 0
                        ? normalized.substring(start) : normalized.substring(start, nl);
                wrapLine(sourceLine, lines);
                if (nl < 0) {
                    break;
                }
                start = nl + 1;
            }
        }

        final boolean truncated = lines.size() > MAX_TOTAL_LINES;
        // 超限时留最后一行给提示：前 1399 行正文 + 1 行「后文已省略」= 正好 100 页。
        final int usableLines = truncated ? MAX_TOTAL_LINES - 1 : lines.size();

        final List<String> pages = new ArrayList<>();
        final StringBuilder page = new StringBuilder();
        int inPage = 0;
        for (int i = 0; i < usableLines; i++) {
            if (inPage >= MAX_LINES_PER_PAGE) {
                pages.add(page.toString());
                page.setLength(0);
                inPage = 0;
            }
            if (inPage > 0) {
                page.append('\n');
            }
            page.append(lines.get(i));
            inPage++;
        }
        if (truncated) {
            if (inPage >= MAX_LINES_PER_PAGE) {
                pages.add(page.toString());
                page.setLength(0);
                inPage = 0;
            }
            if (inPage > 0) {
                page.append('\n');
            }
            page.append(TRUNCATED_NOTICE);
            inPage++;
        }
        if (inPage > 0 || pages.isEmpty()) {
            pages.add(page.toString());
        }
        return pages;
    }

    /**
     * 清洗原文：统一换行、Tab 变空格、去掉 {@code §} 与其它控制字符 / 落单代理项。
     * 与单块编辑界面 {@code InformationAccessConfigScreen#insert} 的过滤口径一致。
     */
    private static String normalize(final String raw) {
        final String source = (raw == null ? "" : raw).replace("\r\n", "\n").replace('\r', '\n');
        final StringBuilder out = new StringBuilder(source.length());
        for (int i = 0; i < source.length(); ) {
            final int cp = source.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\n') {
                out.append('\n');
            } else if (cp == '\t') {
                out.append(' ');
            } else if (cp == SECTION_SIGN) {
                continue;
            } else if (cp >= 0xD800 && cp <= 0xDFFF) {
                continue; // 落单代理项：不写进 JSON，免得客户端解析出问号/报错
            } else if (Character.isISOControl(cp)) {
                continue;
            } else {
                out.appendCodePoint(cp);
            }
        }
        return out.toString();
    }

    /** 一行 → 若干视觉行（按原版行宽 {@value #PAGE_TEXT_WIDTH}px 硬折；空行保留成一行空串）。 */
    private static void wrapLine(final String line, final List<String> out) {
        if (line.isEmpty()) {
            out.add("");
            return;
        }
        final StringBuilder current = new StringBuilder();
        int width = 0;
        for (int i = 0; i < line.length(); ) {
            final int cp = line.codePointAt(i);
            i += Character.charCount(cp);
            final int w = glyphWidth(cp);
            if (width + w > PAGE_TEXT_WIDTH && current.length() > 0) {
                out.add(current.toString());
                current.setLength(0);
                width = 0;
            }
            current.appendCodePoint(cp);
            width += w;
        }
        if (current.length() > 0) {
            out.add(current.toString());
        }
    }

    /**
     * 一个码点在原版 1.20.1 默认字体里的前进宽（px）：ASCII 精确查表，其它按 10px 保守上界。
     */
    private static int glyphWidth(final int codePoint) {
        if (codePoint >= 0x20 && codePoint <= 0x7E) {
            return ASCII_WIDTHS[codePoint - 0x20];
        }
        if (codePoint == ZERO_WIDTH_NON_JOINER) {
            return 0;
        }
        return NON_ASCII_WIDTH;
    }
}
