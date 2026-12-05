// 单张广告选择页：一块屏只播这一张（不轮播），选完立刻回到刷子界面。
package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.compat.Buttons;

import java.util.ArrayList;
import java.util.List;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.LiteralText;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * 「选择单张广告」—— 从 {@link PidsXiamenConfigScreen} 的「单张广告…」进来。
 *
 * <h2>和「选择广告」（分类页）的区别</h2>
 * <p>{@link PidsXiamenAdsScreen} 勾的是<b>一组分类</b>，屏上按分类拼接后轮播；
 * 这一页挑的是<b>一张图</b>，只播它、不轮播。两者互斥：挑了单张就把分类清空
 * （见 {@link PidsXiamenBlockEntity#setAdImage(String)}），选「不指定（按分类）」就回到分类那一套。
 *
 * <h2>数据怎么回去</h2>
 * <ol>
 *   <li>先改客户端这份方块实体（屏上立刻变）；</li>
 *   <li>再发 {@link PidsXiamenNet#sendAdImage}（C2S，服务端 {@code setAdImage} +
 *       {@code markDirty} + {@code syncData()}）—— 存进方块实体，跟着世界存档走；</li>
 *   <li>关掉本页回父界面（{@code init()} 会重读，按钮上的张数跟着更新）。</li>
 * </ol>
 *
 * <h2>列表与分页</h2>
 * <p>第一行固定是「不指定（按分类）」，后面是 {@link PidsXiamenAds#allAds()} 的每一张
 * （跨分类拍平、按图片去重），显示 {@code ad.text()}，没有就显示图片 id。
 * 分页照 {@link PidsXiamenAdSetPickScreen} 的做法：每页行数按窗口高度算，放不下才出现上一页 / 下一页。
 */
public final class PidsXiamenAdImageScreen extends Screen {

    private static final Identifier OPTIONS_BACKGROUND =
            new Identifier("textures/gui/options_background.png");

    /** 标题（y=10）+ 当前选择（y=24）之下再起列表。 */
    private static final int LIST_TOP = 40;
    private static final int ROW_H = 20;
    private static final int PITCH = 24;
    private static final int SIDE = 20;
    private static final int PAGER_W = 56;
    private static final int DONE_W = 144;

    /** 一行 = 一张可选的广告；{@code image} 空串 = 「不指定（按分类）」。 */
    private record Row(String image, Text label) {
    }

    private final Screen parent;
    private final BlockPos dataPos;
    private final List<Row> rows = new ArrayList<>();

    /** 打开时方块实体里的那张单张广告（空串 = 没挑）；只用来在行首画 ▸。 */
    private String current = "";

    private int page;
    private int rowsPerPage = 1;
    private int listW;

    public PidsXiamenAdImageScreen(final Screen parent, final BlockPos dataPos) {
        super(tr("screen.mtrlte.pids_ad_image"));
        this.parent = parent;
        this.dataPos = dataPos;
        readCurrent();
        buildRows();
    }

    private static MutableText tr(final String key, final Object... args) {
        return new TranslatableText(key, args);
    }

    // ------------------------------------------------------------------ 读

    /** 这块屏当前挑的是哪张（读不到就当没挑）。 */
    private void readCurrent() {
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.world == null) {
                return;
            }
            if (client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                this.current = pids.getAdImage();
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not read the advertisement image", t);
        }
    }

    /** 第一行 = 清除；后面每张广告一行（{@code allAds()} 已按图片去重）。 */
    private void buildRows() {
        this.rows.clear();
        this.rows.add(new Row("", tr("btn.pids_ad_image.clear")));
        try {
            for (final PidsXiamenAds.Ad ad : PidsXiamenAds.allAds()) {
                if (ad == null || ad.image() == null) {
                    continue;
                }
                final String image = ad.image().toString();
                final Text label = ad.text() == null || ad.text().getString().isBlank()
                        ? new LiteralText(image) : ad.text();
                this.rows.add(new Row(image, label));
            }
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not list the advertisements", t);
        }
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        this.listW = Math.max(80, this.width - SIDE * 2);
        final int doneY = this.height - 40;
        final int pagerY = doneY - 28;
        final int listBottom = pagerY - 12;
        this.rowsPerPage = Math.max(1, (listBottom - LIST_TOP) / PITCH);

        final int pages = Math.max(1, (this.rows.size() + this.rowsPerPage - 1) / this.rowsPerPage);
        this.page = Math.max(0, Math.min(this.page, pages - 1));

        final int from = this.page * this.rowsPerPage;
        final int to = Math.min(this.rows.size(), from + this.rowsPerPage);
        int y = LIST_TOP;
        for (int i = from; i < to; i++) {
            final Row row = this.rows.get(i);
            final Text label = row.image().equals(this.current)
                    ? tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", row.label())
                    : row.label();
            this.addDrawableChild(Buttons.builder(label, b -> pick(row.image()))
                    .dimensions(SIDE, y, this.listW, ROW_H).build());
            y += PITCH;
        }

        this.addDrawableChild(Buttons.builder(tr("gui.done"), b -> back())
                .dimensions(this.width / 2 - DONE_W / 2, doneY, DONE_W, ROW_H).build());

        if (pages > 1) {
            final ButtonWidget prev = Buttons.builder(tr("gui.mtrlte.pids_xiamen.page_prev"), b -> turnPage(-1))
                    .dimensions(SIDE, pagerY, PAGER_W, ROW_H).build();
            prev.active = this.page > 0;
            this.addDrawableChild(prev);
            final ButtonWidget next = Buttons.builder(tr("gui.mtrlte.pids_xiamen.page_next"), b -> turnPage(1))
                    .dimensions(this.width - SIDE - PAGER_W, pagerY, PAGER_W, ROW_H).build();
            next.active = this.page < pages - 1;
            this.addDrawableChild(next);
        }
    }

    private void turnPage(final int delta) {
        this.page = Math.max(0, this.page + delta);
        this.init(this.client, this.width, this.height);
    }

    // ------------------------------------------------------------------ 存

    /** 选这一张（空串 = 取消）：先改客户端这份，再发给服务端，然后回父界面。 */
    private void pick(final String image) {
        this.current = image == null ? "" : image;
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                pids.setAdImage(this.current);
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement image locally", t);
        }
        PidsXiamenNet.sendAdImage(this.dataPos, this.current);
        back();
    }

    private void back() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    // ------------------------------------------------------------------ 画

    @Override
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(matrices);
        super.render(matrices, mouseX, mouseY, delta);

        centeredShadow(matrices, this.title, this.width / 2, 10, 0xFFFFFF);
        // 当前挑的那张（没挑就是「不指定（按分类）」）。
        final Text now = this.current.isEmpty()
                ? tr("btn.pids_ad_image.clear") : labelOf(this.current);
        centeredShadow(matrices,
                tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", now),
                this.width / 2, 24, this.current.isEmpty() ? 0x909090 : 0xB0B0B0);
    }

    /** 1.18.2 的 drawCenteredTextWithShadow 只收 OrderedText：这里按 Text 自己居中。 */
    private void centeredShadow(final MatrixStack matrices, final Text text, final int cx,
                                final int y, final int color) {
        drawTextWithShadow(matrices, this.textRenderer, text,
                cx - this.textRenderer.getWidth(text) / 2, y, color);
    }

    /** 当前那张的可读名字（列表里找；找不到就用 id 本身）。 */
    private Text labelOf(final String image) {
        for (final Row row : this.rows) {
            if (row.image().equals(image)) {
                return row.label();
            }
        }
        return new LiteralText(image);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        back();
    }
}
