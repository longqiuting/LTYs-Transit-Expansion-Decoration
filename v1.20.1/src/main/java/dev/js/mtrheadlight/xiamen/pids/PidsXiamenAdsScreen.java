package dev.js.mtrheadlight.xiamen.pids;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.js.mtrheadlight.LteLog;
import mtr.client.IDrawing;
import mtr.mappings.ScreenMapper;
import mtr.screen.WidgetBetterCheckbox;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.pack.PackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** 广告分类支持分页和导入资源包。Esc 提交，取消则丢弃勾选。 */
public final class PidsXiamenAdsScreen extends ScreenMapper {


    private static final int LIST_TOP = 25;
    private static final int ROW_H = 20;
    private static final int PITCH = 24;
    private static final int SIDE = 20;
    private static final int BUTTON_W = 144;
    private static final int PAGER_W = 56;

    private final BlockPos dataPos;
    private final ScreenMapper parent;

    /** 分类表（打开界面时拍一份：勾选过程中资源包不会换）。 */
    private final List<PidsXiamenAds.Category> categories = new ArrayList<>();
    /** 勾选状态（分类 id，保持勾选顺序）。 */
    private final Set<Long> selected = new LinkedHashSet<>();

    private final List<WidgetBetterCheckbox> boxes = new ArrayList<>();
    private ButtonWidget prevPage;
    private ButtonWidget nextPage;

    private int page;
    private int rowsPerPage = 1;
    private int listW;

    public PidsXiamenAdsScreen(final BlockPos dataPos, final ScreenMapper parent) {
        super(tr("gui.mtrlte.pids_xiamen.select_ads"));
        this.dataPos = dataPos;
        this.parent = parent;
        readCategories();
        readSelection();
    }

    private static MutableText tr(final String key, final Object... args) {
        return Text.translatable(key, args);
    }

    // ------------------------------------------------------------------ 读

    private void readCategories() {
        this.categories.clear();
        try {
            this.categories.addAll(PidsXiamenAds.categories());
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not read the advertisement categories", t);
        }
    }

    /** 方块实体里存的那一份；读不到 = 空（= 默认分类）。 */
    private void readSelection() {
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.world == null) {
                return;
            }
            if (client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                for (final long id : pids.getAdCategories()) {
                    this.selected.add(Long.valueOf(id));
                }
            }
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not read the selected categories", t);
        }
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        this.boxes.clear();
        // 从资源包界面回来 / 窗口改大小时都重读一次：装完新包这里就能看到新分类。
        readCategories();
        this.listW = Math.max(80, this.width - SIDE * 2);

        // 底部三行：完成（天津的位置）、导入资源包、分页（需要时才有）
        final int doneY = this.height - 40;
        final int importY = doneY - 28;
        final int listBottom = importY - 16;
        this.rowsPerPage = Math.max(1, (listBottom - LIST_TOP) / PITCH);

        final int pages = Math.max(1, (this.categories.size() + this.rowsPerPage - 1) / this.rowsPerPage);
        this.page = Math.min(this.page, pages - 1);

        final int from = this.page * this.rowsPerPage;
        final int to = Math.min(this.categories.size(), from + this.rowsPerPage);
        int y = LIST_TOP;
        for (int i = from; i < to; i++) {
            final PidsXiamenAds.Category category = this.categories.get(i);
            final WidgetBetterCheckbox box = new dev.js.mtrheadlight.ui.LtedCheckbox(0, 0, this.listW, ROW_H,
                    category.name() == null ? Text.literal(category.key()) : category.name(),
                    checked -> {
                        if (checked) {
                            this.selected.add(Long.valueOf(category.id()));
                        } else {
                            this.selected.remove(Long.valueOf(category.id()));
                        }
                    });
            IDrawing.setPositionAndWidth(box, SIDE, y, this.listW);
            box.setChecked(this.selected.contains(Long.valueOf(category.id())));
            try {
                box.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(
                        tr("gui.mtrlte.pids_xiamen.ad_category_tip",
                                category.description() == null ? Text.empty() : category.description(),
                                category.ads().size())));
            } catch (Throwable ignored) {
                // 老版本没有 setTooltip 也不影响勾选。
            }
            this.boxes.add(box);
            this.addDrawableChild(box);
            y += PITCH;
        }

        // 导入资源包（原版 PackScreen：自带「打开包文件夹」+ 拖入 zip）
        this.addDrawableChild(LtedButton.of(tr("gui.mtrlte.pids_xiamen.import_pack"),
                        b -> openPackScreen())
                .dimensions(this.width / 2 - BUTTON_W / 2, importY, BUTTON_W, ROW_H).build());

        // 取消（原「完成」的位置与尺寸）：不写勾选直接回上一屏；ESC = 保存勾选
        this.addDrawableChild(LtedButton.of(tr("btn.cancel"), b -> cancelAndClose())
                .dimensions(this.width / 2 - BUTTON_W / 2, doneY, BUTTON_W, ROW_H).build());

        // 分页（只有在放不下时才出现）
        if (pages > 1) {
            this.prevPage = LtedButton.of(tr("gui.mtrlte.pids_xiamen.page_prev"), b -> turnPage(-1))
                    .dimensions(SIDE, importY, PAGER_W, ROW_H).build();
            this.prevPage.active = this.page > 0;
            this.addDrawableChild(this.prevPage);
            this.nextPage = LtedButton.of(tr("gui.mtrlte.pids_xiamen.page_next"), b -> turnPage(1))
                    .dimensions(this.width - SIDE - PAGER_W, importY, PAGER_W, ROW_H).build();
            this.nextPage.active = this.page < pages - 1;
            this.addDrawableChild(this.nextPage);
        }
    }

    /** 翻页：只重排控件，不重开界面（勾选状态在 {@link #selected} 里）。 */
    private void turnPage(final int delta) {
        this.page = Math.max(0, this.page + delta);
        this.clearAndInit();
    }

    /**
     * 开原版资源包界面。
     *
     * <p><b>1.20.1 的坑</b>：{@code PackScreen.close()} 只做两件事 ——
     * {@code organizer.apply()}（把包栈落盘并回调构造时传进去的 applier）和关掉目录监听，
     * <b>它自己不切屏</b>。所以「完成」/ ESC 之后停在哪，完全由那个 applier 决定：
     * 我们原来的 applier 只刷新了资源包，结果界面永远退不出去。
     * 现在在 applier 里把玩家送回本界面（{@code setScreen} 会重新跑 {@code init()}，
     * 于是分类表按新包重读一遍）。
     */
    private void openPackScreen() {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        final PidsXiamenAdsScreen self = this;
        try {
            client.setScreen(new PackScreen(client.getResourcePackManager(),
                    manager -> {
                        try {
                            client.options.refreshResourcePacks(manager);
                        } catch (Throwable t) {
                            LteLog.LOGGER.warn("[lte] xiamen pids: could not apply the resource packs", t);
                        }
                        // 包栈变了：广告表 / 标语表立即失效，回到本界面时读到的是新包里的内容。
                        PidsXiamenAds.invalidate();
                        PidsXiamenTicker.invalidate();
                        client.setScreen(self);
                    },
                    client.getResourcePackDir(),
                    Text.translatable("resourcePack.title")));
        } catch (Throwable t) {
            // 打不开就只提示一句：界面不能因为一个按钮把玩家卡住。
            LteLog.LOGGER.warn("[lte] xiamen pids: could not open the resource pack screen", t);
            if (client.player != null) {
                client.player.sendMessage(tr("gui.mtrlte.pids_xiamen.import_pack_failed"), false);
            }
        }
    }

    // ------------------------------------------------------------------ 存

    /** 勾中的分类 id（空 = 默认分类）。 */
    private long[] selectedIds() {
        final long[] ids = new long[this.selected.size()];
        int i = 0;
        for (final Long id : this.selected) {
            ids[i++] = id.longValue();
        }
        return ids;
    }

    /** 先改客户端这份（屏上立刻变），再发给服务端写进方块实体。 */
    private void apply() {
        final long[] ids = selectedIds();
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                pids.setAdCategories(ids);
            }
            if (ClientPlayNetworking.canSend(PidsXiamenNet.ID)) {
                ClientPlayNetworking.send(PidsXiamenNet.ID, PidsXiamenNet.categories(this.dataPos, ids));
            }
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not send the advertisement categories", t);
        }
    }

    // ------------------------------------------------------------------ 画

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context,width,height);
        LtedUi.panel(context,SIDE-8,4,this.listW+16,height-8);

        // 标题：天津写在 y = 10（列表从 20 起，正好在下面）
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 10, 0xFFFFFF);

        if (this.categories.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    tr("gui.mtrlte.pids_xiamen.no_ad_categories"),
                    this.width / 2, this.height / 2 - 20, 0xFF9D9D);
            context.drawCenteredTextWithShadow(this.textRenderer,
                    tr("gui.mtrlte.pids_xiamen.no_ad_categories_hint"),
                    this.width / 2, this.height / 2 - 6, LtedUi.ARGB_LIGHT_GRAY);
        }

        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, tr("gui.mtrlte.pids_xiamen.ads_source"),
                this.width / 2, this.height - 14, 0x707070);
    }

    /** 「完成」的动作：勾选写回去，然后回上一屏。 */
    private void saveAndClose() {
        apply();
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    /** 「取消」：不动勾选，直接回上一屏。 */
    private void cancelAndClose() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** ESC（{@code Screen.keyPressed} → 这里）= 原「完成」：走 {@link #saveAndClose()}。 */
    @Override
    public void close() {
        saveAndClose();
    }
}
