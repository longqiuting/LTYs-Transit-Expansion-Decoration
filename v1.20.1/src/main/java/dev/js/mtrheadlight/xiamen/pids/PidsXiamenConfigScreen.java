// 刷子打开的「厦门 PIDS」界面：站台筛选 + 显示页码 + 广告序号。
package dev.js.mtrheadlight.xiamen.pids;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import java.util.HashSet;
import java.util.Set;

import dev.js.mtrheadlight.LteLog;
import mtr.client.IDrawing;
import mtr.mappings.ScreenMapper;
import mtr.packet.PacketTrainDataGuiClient;
import mtr.screen.PIDSConfigScreen;
import mtr.screen.WidgetBetterCheckbox;
import dev.js.mtrheadlight.ui.LtedField;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * 拿刷子右键厦门 PIDS 打开的界面。
 *
 * <h2>为什么不用 MTR 原版的 {@code PIDSConfigScreen}</h2>
 * 那个界面是「每行一条自定义文字 + 隐藏到站」，厦门的版式是固定的三行 / 两行标签（见
 * {@link PidsXiamenLayout}），没有地方放那几条文字；玩家真正要改的只有三件事：
 * <ol>
 *   <li><b>这块屏听哪个站台</b> —— 默认「自动检测附近站台」（{@code platformIds} 留空），
 *       也可以在列表里自己挑（复用 MTR 的 {@code DashboardListSelectorScreen}）；</li>
 *   <li><b>显示第几页</b> —— 到站多于一屏时从第几条开始；</li>
 *   <li><b>播哪些广告</b> —— 天津那颗「播放广告」按钮的对应物：打开
 *       {@link PidsXiamenAdsScreen} 勾广告分类（广告表里的顶层 key），
 *       勾完写进方块实体的 {@code xiamen_ad_categories}；不勾 = 默认分类 {@code mtrlte}。</li>
 * </ol>
 * 页面上不再有「自定义文字」：那块区域已经被版式占满（左列标签 + 右列终点站 / 倒计时）。
 *
 * <h2>数据怎么回去</h2>
 * <ul>
 *   <li>站台 + 页码：{@link PacketTrainDataGuiClient#sendPIDSConfigC2S}（MTR 自己的包，
 *       服务端 {@code receivePIDSMessageC2S} 写回方块实体并同步）—— 关界面时发一次，和 MTR 一样；</li>
 *   <li>广告分类：{@link PidsXiamenNet#categories}，点「完成」立刻发（要马上看到换图）。</li>
 * </ul>
 *
 * <h2>为什么界面是服务端叫开的</h2>
 * {@code platformIds} / {@code displayPage} 是<b>服务端</b>数据。刷子按下时服务端先
 * {@code syncData()} 两半，再发 {@link PidsXiamenNet#openScreen}；这里构造时读到的就是刚同步的值。
 * 直接在客户端开界面会读到旧值，然后关界面时把旧值写回去 —— 一按刷子就把绑定冲掉。
 */
public final class PidsXiamenConfigScreen extends ScreenMapper {


    private static final int ROW_H = 20;
    /** 最宽 260，窄窗口时留 24px 边。 */
    private static final int MAX_COLUMN = 260;
    private static final int FOOTER_H = 34;

    private final BlockPos dataPos;
    private final BlockPos partnerPos;

    /** 界面自己的一份拷贝：MTR 的 {@code getPlatformIds()} 返回的是实体里的活集合，不能直接改。 */
    private final Set<Long> platformIds = new HashSet<>();
    /** 打开时的那一份：关界面时只有真的改过才发回去（数据还没同步到客户端时不要凭空清空）。 */
    private final Set<Long> initialPlatforms = new HashSet<>();
    private int displayPage;
    private int initialPage;
    /** 勾选的广告分类（打开时拍一份，只用来显示「已选 N 个」）。 */
    private long[] adCategories = new long[0];
    /** 单独挑的那张广告（空 = 没挑，按分类播）。 */
    private String adImage = "";
    /** 这块屏实际会播几张广告（单张 = 1；按分类 = 勾选分类拼接后的条数）。 */
    private int adCount;

    private WidgetBetterCheckbox selectAll;
    /** 「显示线路色带」那个开关（PSD-LCD 下沿用；设置是全局的，落在 {@link PidsXiamenSettings}）。 */
    private WidgetBetterCheckbox lineStripBox;
    private ButtonWidget filterButton;
    private ButtonWidget adsButton;
    /** 「单张广告…」：广告分类入口下面一行，打开 {@link PidsXiamenAdImageScreen}。 */
    private ButtonWidget adImageButton;
    private LtedField pageInput;
    /** 这个位置附近有没有车站（没有的话「选择站台」按钮置灰）。 */
    private boolean hasStation;

    private int colX;
    private int colW;
    /** 各控件实际的 y（render() 里按这个画标签，不再用「反推行高」那套魔法数）。 */
    private int stripY;
    private int platformY;
    private int filterY;
    private int noStationY;
    private int pageY;
    private int adsY;

    public PidsXiamenConfigScreen(final BlockPos dataPos, final BlockPos partnerPos) {
        super(tr("gui.mtrlte.pids.config_title"));
        this.dataPos = dataPos;
        this.partnerPos = partnerPos;
        readEntity();
    }

    private static MutableText tr(final String key, final Object... args) {
        return Text.translatable(key, args);
    }

    /** 从（刚同步过的）方块实体里取初值；拿不到就用默认值。 */
    private void readEntity() {
        try {
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client.world == null
                    || !(client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids)) {
                return;
            }
            final Set<Long> live = pids.getPlatformIds();
            if (live != null) {
                this.platformIds.addAll(live);
                this.initialPlatforms.addAll(live);
            }
            this.displayPage = Math.max(0, pids.getDisplayPage());
            this.initialPage = this.displayPage;
            readAds(pids);
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not read the block entity for the screen", t);
        }
    }

    // ------------------------------------------------------------------ 布局

    /**
     * 「自动检测附近站台」那个勾选框：<b>只建一次</b>。
     *
     * <p>MTR 的 {@code getPlatformFilterButton} 会把这个实例交给列表选择屏，选完回来时
     * {@code setChecked(...)} 写的还是它；如果每次 {@code init()} 都新建一个，回调写的是旧实例，
     * 勾选状态就和屏幕上的对不上。
     */
    private WidgetBetterCheckbox selectAll() {
        if (this.selectAll == null) {
            this.selectAll = new dev.js.mtrheadlight.ui.LtedCheckbox(0, 0, 0, ROW_H,
                    tr("gui.mtr.automatically_detect_nearby_platform"), checked -> {
                        if (checked) {
                            this.platformIds.clear();
                        }
                    });
        }
        return this.selectAll;
    }

    /**
     * 这个位置是不是 PSD-LCD 挂板（{@code mtrlte:psd_lcd_xiamen}）—— 只有它有下沿色带，
     * 所以「显示线路色带」那个开关也只给它显示（PIDS 屏没有色带，别塞一个按了没反应的勾）。
     */
    private boolean isLcdBlock() {
        try {
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            return client.world != null
                    && client.world.getBlockState(this.dataPos).getBlock() instanceof PsdLcdBlock;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 这个位置有没有车站（MTR 的站台表按车站取；站外就选不了）。 */
    private boolean hasStation() {
        try {
            return mtr.data.RailwayData.getStation(mtr.client.ClientData.STATIONS,
                    mtr.client.ClientData.DATA_CACHE, this.dataPos) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    protected void init() {
        // 从站台列表回来会再跑一次 init()：先把输入框里已经打好的页码收回来，别丢。
        if (this.pageInput != null) {
            this.displayPage = parsePage(this.pageInput.getText(), this.displayPage);
        }
        // 从「选择广告」回来也走 init()：把最新的勾选 / 张数读回来再画按钮文字。
        refreshAds();
        this.colW = Math.min(MAX_COLUMN, this.width - 48);
        this.colX = this.width / 2 - this.colW / 2;

        // Reserve a full label row after the LCD checkbox, even at a 240px GUI height.
        final int pitch=Math.min(30,Math.max(22,(this.height-151)/4));
        int y = 38;

        // 0) 显示线路色带（PSD-LCD 挂板下沿那条 0.5px 的带子）。开关类一律排在最上面。
        //    写的是全局设置（PidsXiamenSettings），对所有挂板同时生效，所以关界面不用发任何包。
        //    只有 PSD-LCD 挂板有这个开关（PIDS 屏没有色带，别给它塞一个按了没反应的勾）。
        this.stripY = -1;
        if (isLcdBlock()) {
            this.stripY = y;
            this.lineStripBox = new dev.js.mtrheadlight.ui.LtedCheckbox(0, 0, 0, ROW_H,
                    tr("gui.mtrlte.psd_lcd.line_strip"), checked -> PidsXiamenSettings.setLineStrip(checked));
            this.lineStripBox.setChecked(PidsXiamenSettings.lineStrip());
            IDrawing.setPositionAndWidth(this.lineStripBox, this.colX, y, this.colW);
            this.addDrawableChild(this.lineStripBox);
            y += 35;
        }

        // 1) 自动检测附近站台（勾上 = 清空筛选，和 MTR 的语义一致）
        this.platformY = y;
        final WidgetBetterCheckbox box = selectAll();
        IDrawing.setPositionAndWidth(box, this.colX, y, this.colW);
        box.setChecked(this.platformIds.isEmpty());
        this.addDrawableChild(box);
        y += pitch;

        // 2) 选择站台…（复用 MTR 的列表选择器；关掉时把勾选状态同步回来）
        this.hasStation = hasStation();
        this.filterY = y;
        var filter = PIDSConfigScreen.getPlatformFilterButton(
                this.dataPos, this.selectAll, this.platformIds, this);
        this.filterButton=null;
        if (filter != null) {
            this.filterButton=LtedButton.of(tr("gui.mtrlte.pids_xiamen.pick_platforms"),b->filter.onPress())
                    .dimensions(this.colX,y,this.colW,ROW_H).build();
            // 附近没有车站时列表必然是空的：置灰，别让玩家点了没反应。
            this.filterButton.active = this.hasStation;
            this.addDrawableChild(this.filterButton);
        }
        y += pitch;

        // 没有车站：红字单独占一行，画在按钮下面（以前画在按钮正中间，直接叠字）。
        this.noStationY = y;
        if (!this.hasStation) {
            y += 16;
        }

        // 3) 显示页码（标签在左边，输入框靠右，垂直居中对齐）
        this.pageY = y;
        this.pageInput = new LtedField(textRenderer, colX + 96, y, 56, ROW_H, tr("gui.mtrlte.pids_xiamen.display_page"));
        this.pageInput.setMaxLength(3);
        this.pageInput.setTextPredicate(value -> value.isEmpty() || value.matches("[0-9]{1,3}"));
        this.pageInput.setText(String.valueOf(this.displayPage + 1));
        this.addDrawableChild(this.pageInput);
        y += pitch;

        // 4) 广告：打开「选择广告」；勾选状态直接写进按钮文字（省掉一行会和上面重叠的标签）
        this.adsY = y;
        this.adsButton = LtedButton.of(adsLabel(), b -> openAds())
                .dimensions(this.colX, y, this.colW, ROW_H).build();
        this.addDrawableChild(this.adsButton);
        y += pitch;

        // 5) 单张广告：和上面一行互斥 —— 挑了单张只播它（不轮播），选「不指定」就回到分类。
        //    文字里直接带上当前挑的那张，省掉一行标签。
        this.adImageButton = LtedButton.of(adImageLabel(), b -> openAdImage())
                .dimensions(this.colX, y, this.colW, ROW_H).build();
        this.addDrawableChild(this.adImageButton);
        y += pitch;

        // 全局广告集已经覆盖这块屏时：广告相关按钮锁死，光标移上去显示红字提示。
        boolean adsLocked = false;
        try {
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client != null && client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                adsLocked = PidsXiamenSettings.isAdOverridden(pids.hasOwnAdSelection());
            }
        } catch (Throwable ignored) {
            adsLocked = false;
        }
        if (adsLocked) {
            final Text tip = Text.translatable("screen.mtrlte.locked.tooltip")
                    .formatted(net.minecraft.util.Formatting.RED);
            for (final ButtonWidget button : new ButtonWidget[]{this.adsButton, this.adImageButton}) {
                button.active = false;
                button.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(tip));
            }
        }

        // 底部：只保留「取消」（不保存直接关）；ESC 走 close() = 原「完成」保存并关。
        final int fy = Math.min(this.height - FOOTER_H,y+4);
        this.addDrawableChild(LtedButton.of(tr("btn.cancel"), b -> this.cancelAndClose())
                .dimensions(this.colX, fy, this.colW, ROW_H).build());
    }

    /** 广告按钮上的文字：勾了几个分类、这块屏一共会播几张。 */
    private MutableText adsLabel() {
        return tr("gui.mtrlte.pids_xiamen.pick_ads_count", this.adCategories.length, this.adCount);
    }

    /** 单张广告按钮的文字：「单张广告…」+ 当前挑的那张（没挑就只留入口文字）。 */
    private MutableText adImageLabel() {
        final MutableText base = tr("btn.pids_ad_image");
        if (this.adImage == null || this.adImage.isEmpty()) {
            return base;
        }
        final PidsXiamenAds.Ad ad = PidsXiamenAds.adWithImage(this.adImage);
        final Text name = ad != null && ad.text() != null && !ad.text().getString().isBlank()
                ? ad.text() : Text.literal(this.adImage);
        return base.append(Text.literal(" · ")).append(name);
    }

    // ------------------------------------------------------------------ 广告

    /** 广告分类 + 单张 + 实际张数（只刷新这几样，不动站台 / 页码的初值快照）。 */
    private void readAds(final PidsXiamenBlockEntity pids) {
        try {
            this.adCategories = pids.getAdCategories();
            this.adImage = pids.getAdImage();
            // 单张 = 1 张；按分类 = 拼接后的条数（图不在资源包里时会退回分类，getAds 已经处理好）。
            this.adCount = pids.getAds().size();
        } catch (Throwable t) {
            this.adCategories = new long[0];
            this.adImage = "";
            this.adCount = 0;
        }
    }

    /** 从客户端那份方块实体重读广告状态；读不到就维持上一次的值（不清零）。 */
    private void refreshAds() {
        try {
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client != null && client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                readAds(pids);
                if (this.adsButton != null) {
                    this.adsButton.setMessage(adsLabel());
                }
                if (this.adImageButton != null) {
                    this.adImageButton.setMessage(adImageLabel());
                }
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not refresh the advertisement state", t);
        }
    }

    /**
     * 打开「选择广告」（{@link PidsXiamenAdsScreen}）。
     *
     * <p>打开前重新读一次分类：在广告界面里点过「完成」再回来时，实体已经被同步过，
     * 这里得跟着刷新，否则那行「已选 N 个」还是旧数字。
     */
    private void openAds() {
        if (this.client == null) {
            return;
        }
        try {
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                readAds(pids);
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not refresh the advertisement state", t);
        }
        this.client.setScreen(new PidsXiamenAdsScreen(this.dataPos, this));
    }

    /**
     * 打开「选择单张广告」（{@link PidsXiamenAdImageScreen}）。
     *
     * <p>那一页挑一张就发 C2S 并关回来；这里回读一次，让按钮文字上的「当前那张」跟上
     * （方块实体同步到客户端可能晚一两 tick，所以回到本界面时 {@code init()} 还会再 {@link #refreshAds()}）。
     */
    private void openAdImage() {
        if (this.client == null) {
            return;
        }
        refreshAds();
        this.client.setScreen(new PidsXiamenAdImageScreen(this, this.dataPos));
    }

    // ------------------------------------------------------------------ 存

    private static String readMessage(final PidsXiamenBlockEntity pids, final int index) {
        try {
            final String text = pids.getMessage(index);
            return text == null ? "" : text;
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean readHideArrival(final PidsXiamenBlockEntity pids, final int index) {
        try {
            return pids.getHideArrival(index);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 输入框里的「第几页」（1 起）→ 内部页码（0 起）；打不出来就保留 {@code fallback}。 */
    private static int parsePage(final String text, final int fallback) {
        try {
            return Math.max(0, Integer.parseInt(text.trim()) - 1);
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** 站台 + 页码 + （原样带回）文字 / 隐藏到站：一条 MTR 的 PIDS 配置包。 */
    private void sendToServer() {
        try {
            if (this.selectAll != null && this.selectAll.isChecked()) {
                this.platformIds.clear();
            }
            final int page = this.pageInput == null
                    ? this.displayPage : parsePage(this.pageInput.getText(), this.displayPage);
            final String[] messages;
            final boolean[] hideArrival;
            final var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                final int maxArrivals = Math.max(0, pids.getMaxArrivals());
                final int lines = Math.max(1, pids.getLinesPerArrival());
                messages = new String[maxArrivals * lines];
                for (int i = 0; i < messages.length; i++) {
                    // getMessage 读的是实体里那个定长数组：长度对不上时别让界面开不起来。
                    messages[i] = readMessage(pids, i);
                }
                hideArrival = new boolean[maxArrivals];
                for (int i = 0; i < maxArrivals; i++) {
                    hideArrival[i] = readHideArrival(pids, i);
                }
            } else {
                messages = new String[0];
                hideArrival = new boolean[0];
            }
            PacketTrainDataGuiClient.sendPIDSConfigC2S(this.dataPos, this.partnerPos,
                    messages, hideArrival, this.platformIds, page);
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not send the config", t);
        }
    }

    // ------------------------------------------------------------------ 画

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context,width,height);
        LtedUi.panel(context,colX-10,5,colW+20,Math.min(height-9,adImageButton.getY()+64));

        // 标签按 init() 记下的控件位置画，一律在控件<b>上方</b> 12px；
        // 不再「用固定行高反推」，也就不会出现「下一行的标签压在上一行的控件上」。
        context.drawTextWithShadow(this.textRenderer,
                tr("gui.mtrlte.pids_xiamen.platforms", this.platformIds.size()),
                this.colX, this.platformY - 12, LtedUi.ARGB_LIGHT_GRAY);
        if (!this.hasStation) {
            context.drawTextWithShadow(this.textRenderer,
                    tr("gui.mtrlte.pids_xiamen.no_station"), this.colX, this.noStationY, 0xFF9D9D);
        }
        context.drawTextWithShadow(this.textRenderer, tr("gui.mtrlte.pids_xiamen.display_page"),
                this.colX, this.pageY + 6, 0xFFFFFF);
        // 广告的「已选 N 个分类 / 共 M 张」写在按钮文字里（见 adsLabel），这里不再另画一行。

        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 13, 0xFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /**
     * ESC（{@code Screen.keyPressed} → 这里）= 原来「完成」：<b>只有真的改过</b>才把站台 / 页码发回去，然后回上一屏。
     *
     * <p>「改过才发」不是省流量：界面构造时读的是客户端那份方块实体，方块实体还没同步过来时是空的 ——
     * 无条件发一条空配置等于一按刷子就把绑定清成「自动检测」。
     */
    @Override
    public void close() {
        final int page = this.pageInput == null
                ? this.displayPage : parsePage(this.pageInput.getText(), this.displayPage);
        final boolean changed = page != this.initialPage
                || !this.platformIds.equals(this.initialPlatforms);
        if (changed) {
            sendToServer();
        }
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }

    /** 「取消」：什么都不发，直接关。 */
    private void cancelAndClose() {
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }
}
