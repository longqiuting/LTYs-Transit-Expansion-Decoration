// LTED 仪表板（7 页）：左侧分类标签 + 右侧内容区 + 底部关闭。
package dev.js.mtrheadlight.decor;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.clock.ClockClient;
import dev.js.mtrheadlight.clock.ClockConfig;
import dev.js.mtrheadlight.clock.ClockGlobalCache;
import dev.js.mtrheadlight.clock.ClockGlobalConfig;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.dashboard.DashboardRules;
import dev.js.mtrheadlight.dashboard.DashboardScope;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.MachineConfigScreen;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import dev.js.mtrheadlight.security.LiquidScannerConfigScreen;
import dev.js.mtrheadlight.ui.LtedUi;
import dev.js.mtrheadlight.xiamen.drinks.DrinksMachinePotions;
import dev.js.mtrheadlight.xiamen.pids.PidsAdSet;
import dev.js.mtrheadlight.xiamen.pids.PidsAdSetCache;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenAds;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenSettings;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/** LTED 全局配置仪表板（7 页）。 */
public final class LtedDashboardScreen extends Screen {

    private enum Page {
        FORMAT("screen.mtrlte.dash.tab.format"),
        ADS("screen.mtrlte.dash.tab.ads"),
        CLOCK("screen.mtrlte.dash.tab.clock"),
        DEVICE("screen.mtrlte.dash.tab.device"),
        PSD("screen.mtrlte.dash.tab.psd"),
        PERM("screen.mtrlte.dash.tab.perm"),
        SPONSOR("screen.mtrlte.dash.tab.sponsor");

        final String key;

        Page(final String key) {
            this.key = key;
        }
    }

    private static final int ROW_H = 20;
    private static final int PITCH = 22;
    private static final int SIDE_W = 92;
    private static final int TAB_H = 24;
    private static final int HEADER_H = 26;
    private static final int FOOTER_H = 8;

    private final Screen parent;
    private Page page = Page.FORMAT;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int contentX;
    private int contentW;
    private int contentTop;
    private int contentBottom;
    private int scroll;
    private int maxScroll;
    private int contentHeight;
    private boolean draggingScrollBar;
    private int scrollGrab = -1;

    /** 列表窗口固定最大高度与内边距。 */
    private static final int LIST_MAX_H = 114;
    private static final int LIST_PAD = 2;
    /** 各列表窗口的内部滚动偏移（按窗口 id 记忆）。 */
    private final Map<String, Integer> listScroll = new HashMap<>();
    private String draggingListId;
    private int listScrollGrab = -1;

    private final List<Item> items = new ArrayList<>();

    /** 仪表板草稿（权限 / 设备）。 */
    private DashboardSettings dashDraft;
    /** 时钟全局配置草稿。 */
    private ClockGlobalConfig clockDraft;

    // ------------------------------------------------------------------ 条目模型

    private interface Item {
        int y();

        int h();
    }

    private record ToggleItem(int y, Supplier<Text> label, Runnable toggle) implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    private record ActionItem(int y, Text label, Runnable action) implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    /** 一行两按钮：左边大按钮（打开配置页）+ 右边小开关（强制覆盖开/关）。 */
    private record SplitItem(int y, Text label, Runnable action, Supplier<Text> toggleLabel, Runnable toggle)
            implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    private record CheckItem(int y, Text label, boolean checked, Runnable toggle) implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    private record NoteItem(int y, Text label, int color) implements Item {
        @Override
        public int h() {
            return 12;
        }
    }

    private record IntFieldItem(int y, Text label, IntSupplier getter, IntConsumer setter) implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    private record TextFieldItem(int y, Text label, Supplier<String> getter, Consumer<String> setter)
            implements Item {
        @Override
        public int h() {
            return ROW_H;
        }
    }

    private record SectionItem(int y, String key) implements Item {
        @Override
        public int h() {
            return 16;
        }
    }

    private record ListRow(Text label, boolean checked, Runnable toggle) {
    }

    /** 固定高度、内部滚动的勾选列表窗口。 */
    private static final class ListWindowItem implements Item {
        final String id;
        final int y;
        final int h;
        final List<ListRow> rows;

        ListWindowItem(final String id, final int y, final List<ListRow> rows) {
            this.id = id;
            this.y = y;
            this.rows = rows;
            this.h = LIST_MAX_H;
        }

        @Override
        public int y() {
            return this.y;
        }

        @Override
        public int h() {
            return this.h;
        }

        int contentH() {
            return LIST_PAD * 2 + Math.max(1, this.rows.size()) * PITCH;
        }

        boolean scrollable() {
            return contentH() > this.h;
        }

        int maxScroll() {
            return Math.max(0, contentH() - this.h);
        }
    }

    public LtedDashboardScreen(final Screen parent) {
        super(tr("screen.mtrlte.dash.title"));
        this.parent = parent;
    }

    private static MutableText tr(final String key, final Object... args) {
        return Text.translatable(key, args);
    }

    // ------------------------------------------------------------------ 打开

    public static void open() {
        openAsync(null);
    }

    public static void openAsync(final java.util.function.Consumer<String> reporter) {
        final MinecraftClient client = MinecraftClient.getInstance();
        final Runnable task = () -> {
            String failure = null;
            try {
                final Screen parent = client.currentScreen;
                final Screen screen = new LtedDashboardScreen(parent);
                client.setScreen(screen);
                if (client.currentScreen != screen) {
                    failure = "界面被立刻替换掉了（当前："
                            + (client.currentScreen == null ? "无（游戏界面）"
                                    : client.currentScreen.getClass().getSimpleName()) + "）";
                }
            } catch (Throwable t) {
                LteLog.LOGGER.warn("[lte] could not open the LTED dashboard", t);
                failure = summarize(t);
            }
            if (failure != null) {
                LteLog.LOGGER.warn("[lte] LTED dashboard did not stay open: {}", failure);
            }
            if (reporter != null) {
                reporter.accept(failure);
            }
        };
        if (client.isOnThread()) {
            client.send(task);
        } else {
            client.execute(task);
        }
    }

    private static String summarize(final Throwable t) {
        Throwable root = t;
        for (int depth = 0; depth < 8 && root.getCause() != null && root.getCause() != root; depth++) {
            root = root.getCause();
        }
        final StringBuilder sb = new StringBuilder(t.getClass().getSimpleName());
        appendMessage(sb, t.getMessage());
        if (root != t) {
            sb.append(" ← ").append(root.getClass().getSimpleName());
            appendMessage(sb, root.getMessage());
        }
        return sb.length() > 220 ? sb.substring(0, 217) + "…" : sb.toString();
    }

    private static void appendMessage(final StringBuilder sb, final String raw) {
        if (raw == null) {
            return;
        }
        final String first = raw.split("\\R", 2)[0].trim();
        if (!first.isEmpty()) {
            sb.append(": ").append(first.length() > 160 ? first.substring(0, 157) + "…" : first);
        }
    }

    // ------------------------------------------------------------------ 草稿

    private DashboardSettings dash() {
        if (this.dashDraft == null) {
            this.dashDraft = DashboardCache.get();
        }
        return this.dashDraft;
    }

    private boolean saveDash() {
        final boolean accepted = dev.js.mtrheadlight.dashboard.DashboardClient.save(dash());
        if (!accepted) {
            // 整包超过 C2S 32767 字节上限被拒：旧配置保留，草稿也退回上一份已生效配置，
            // 不让界面继续显示一份其实没保存成功的改动。
            this.dashDraft = dev.js.mtrheadlight.dashboard.DashboardCache.get();
        }
        return accepted;
    }

    private ClockGlobalConfig clockDraft() {
        if (this.clockDraft == null) {
            this.clockDraft = ClockGlobalCache.get();
        }
        return this.clockDraft;
    }

    private void saveClock() {
        final ClockGlobalConfig cfg = clockDraft();
        cfg.clamp();
        ClockGlobalCache.set(cfg);
        ClockClient.sendGlobalSave(cfg);
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        this.panelW = Math.max(280, Math.min(this.width - 16, 720));
        this.panelH = Math.max(180, this.height - 16);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        this.contentX = this.panelX + SIDE_W + 8;
        this.contentW = this.panelW - SIDE_W - 16;
        this.contentTop = this.panelY + HEADER_H;
        this.contentBottom = this.panelY + this.panelH - FOOTER_H;

        buildItems();
        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));

        // 可见条目 → 原生控件
        for (final Item item : this.items) {
            final int ys = this.contentTop + item.y() - this.scroll;
            if (ys < this.contentTop || ys + item.h() > this.contentBottom) {
                continue;
            }
            if (item instanceof ToggleItem t) {
                this.addDrawableChild(LtedButton.of(t.label().get(), b -> {
                    t.toggle().run();
                    this.clearAndInit();
                }).dimensions(this.contentX, ys, this.contentW, ROW_H).build());
            } else if (item instanceof ActionItem a) {
                this.addDrawableChild(LtedButton.of(a.label(), b -> {
                    a.action().run();
                    this.clearAndInit();
                }).dimensions(this.contentX, ys, this.contentW, ROW_H).build());
            } else if (item instanceof SplitItem s) {
                final int gap = 4;
                final int toggleW = Math.max(64, Math.round(this.contentW * 0.30F));
                final int leftW = Math.max(80, this.contentW - toggleW - gap);
                this.addDrawableChild(LtedButton.of(s.label(), b -> {
                    s.action().run();
                    this.clearAndInit();
                }).dimensions(this.contentX, ys, leftW, ROW_H).build());
                this.addDrawableChild(LtedButton.of(s.toggleLabel().get(), b -> {
                    s.toggle().run();
                    this.clearAndInit();
                }).dimensions(this.contentX + leftW + gap, ys, toggleW, ROW_H).build());
            } else if (item instanceof IntFieldItem f) {
                final TextFieldWidget field = new LtedField(this.textRenderer,
                        this.contentX + this.contentW - 96, ys + 1, 96, 18, f.label());
                field.setMaxLength(9);
                field.setText(String.valueOf(f.getter().getAsInt()));
                field.setChangedListener(text -> {
                    try {
                        final int value = Integer.parseInt(text.trim());
                        f.setter().accept(value);
                    } catch (final Throwable ignored) {
                        // 还没敲完 / 非法输入：等下一步
                    }
                });
                this.addDrawableChild(field);
            } else if (item instanceof TextFieldItem f) {
                final TextFieldWidget field = new LtedField(this.textRenderer,
                        this.contentX + this.contentW - 160, ys + 1, 160, 18, f.label());
                field.setMaxLength(96);
                field.setText(f.getter().get() == null ? "" : f.getter().get());
                field.setChangedListener(text -> f.setter().accept(text));
                this.addDrawableChild(field);
            }
        }


    }

    /** 滚动只重建控件，不重算条目（条目内容变化时才重算）。 */
    private void buildItems() {
        // 权限 / 设备草稿在外界快照更新时不需要强行刷新
        this.items.clear();
        switch (this.page) {
            case FORMAT -> buildFormat();
            case ADS -> buildAds();
            case CLOCK -> buildClock();
            case DEVICE -> buildDevice();
            case PSD -> buildPsd();
            case PERM -> buildPerm();
            case SPONSOR -> buildSponsor();
            default -> {
            }
        }
        this.contentHeight = 0;
        for (final Item item : this.items) {
            this.contentHeight = Math.max(this.contentHeight, item.y() + item.h());
        }
        this.maxScroll = Math.max(0, this.contentHeight - (this.contentBottom - this.contentTop));
    }

    private int cursor;

    private int next(final int h) {
        final int y = this.cursor;
        this.cursor += h;
        return y;
    }

    private void addToggle(final String labelKey, final Supplier<Text> value, final Runnable toggle) {
        final int y = next(PITCH);
        this.items.add(new ToggleItem(y, () -> tr("screen.mtrlte.lted.toggle", tr(labelKey), value.get()), toggle));
    }

    private void addSimpleToggle(final String labelKey, final BooleanSupplier getter, final Consumer<Boolean> setter) {
        addToggle(labelKey, () -> tr(getter.getAsBoolean() ? "config.on" : "config.off"),
                () -> setter.accept(!getter.getAsBoolean()));
    }

    private void addAction(final Text label, final Runnable action) {
        final int y = next(PITCH);
        this.items.add(new ActionItem(y, label, action));
    }

    private void addCheck(final Text label, final boolean checked, final Runnable toggle) {
        final int y = next(PITCH);
        this.items.add(new CheckItem(y, label, checked, toggle));
    }

    private void addListWindow(final String id, final List<ListRow> rows) {
        if (rows.isEmpty()) {
            return;
        }
        final int y = this.cursor;
        final int h = LIST_MAX_H;
        this.cursor += h + 4;
        this.items.add(new ListWindowItem(id, y, rows));
    }

    private void addNote(final String key) {
        final int y = next(14);
        this.items.add(new NoteItem(y, tr(key), LtedUi.ARGB_LIGHT_GRAY));
    }

    private void addSection(final String key) {
        final int y = next(18);
        this.items.add(new SectionItem(y, key));
    }

    private void addIntField(final String labelKey, final IntSupplier getter, final IntConsumer setter) {
        final int y = next(PITCH);
        this.items.add(new IntFieldItem(y, tr(labelKey), getter, setter));
    }

    private void addTextField(final String labelKey, final Supplier<String> getter, final Consumer<String> setter) {
        final int y = next(PITCH);
        this.items.add(new TextFieldItem(y, tr(labelKey), getter, setter));
    }

    // ------------------------------------------------------------------ 页 1：显示屏格式

    private void buildFormat() {
        this.cursor = 0;
        addSimpleToggle("screen.mtrlte.dash.format.local_time",
                PidsXiamenSettings::localTime, v -> PidsXiamenSettings.setLocalTime(v));
        addToggle("screen.mtrlte.dash.format.mode",
                () -> tr(PidsXiamenSettings.arriving()
                        ? "screen.mtrlte.dash.format.mode.arriving"
                        : "screen.mtrlte.dash.format.mode.countdown"),
                () -> PidsXiamenSettings.setArriving(!PidsXiamenSettings.arriving()));
        addToggle("screen.mtrlte.dash.format.station_suffix",
                () -> tr(PidsXiamenSettings.hideStationSuffix()
                        ? "screen.mtrlte.dash.format.suffix.hide"
                        : "screen.mtrlte.dash.format.suffix.show"),
                () -> PidsXiamenSettings.setHideStationSuffix(!PidsXiamenSettings.hideStationSuffix()));
        this.cursor += 4;
    }

    // ------------------------------------------------------------------ 页 2：显示屏广告

    private void buildAds() {
        this.cursor = 0;
        final PidsAdSet set = PidsAdSetCache.get();
        addToggle("screen.mtrlte.dash.ads.set",
                () -> PidsAdSetCache.get().enabled()
                        ? tr("screen.mtrlte.dash.ads.set.on", PidsAdSetCache.get().size())
                        : tr("config.off"),
                () -> {
                    final PidsAdSet next = PidsAdSetCache.get();
                    next.setEnabled(!next.enabled());
                    PidsAdSetCache.save(next);
                });
        addToggle("screen.mtrlte.dash.ads.force",
                () -> tr(overrideKey(PidsXiamenSettings.adOverride())),
                () -> PidsXiamenSettings.setAdOverride((PidsXiamenSettings.adOverride() + 1) % 3));
        addSection("screen.mtrlte.dash.ads.pick");
        this.cursor += 2;

        addAction(tr("screen.mtrlte.dash.ads.browse"),()->{
            if(client==null)return;
            client.setScreen(new dev.js.mtrheadlight.railing.RopeIconPickScreen(this,id->{
                if(id!=null){
                    var next=PidsAdSetCache.get();
                    if(!dev.js.mtrheadlight.xiamen.BrtFitting.validAd(id.toString())){
                        if(client.player!=null)client.player.sendMessage(tr("screen.mtrlte.brt_invalid_ad"),false);
                        return;
                    }
                    if(next.size()>=PidsAdSet.MAX_IMAGES && !next.contains(id.toString())){
                        if(client.player!=null)client.player.sendMessage(tr("screen.mtrlte.dash.ads.full",PidsAdSet.MAX_IMAGES),false);
                        return;
                    }
                    next.add(id.toString());
                    PidsAdSetCache.save(next);
                }
                client.setScreen(this);
            },tr("screen.mtrlte.dash.ads.browse"),null));
        });
        final List<PidsXiamenAds.Ad> all = new ArrayList<>(PidsXiamenAds.allAds());
        for(String image:set.images()){
            if(all.stream().anyMatch(a->a.image()!=null && a.image().toString().equals(image)))continue;
            var ad=PidsXiamenAds.adWithImage(image);
            if(ad!=null)all.add(ad);
        }
        if (all.isEmpty()) {
            addNote("screen.mtrlte.dash.ads.empty");
        } else {
            final List<ListRow> rows = new ArrayList<>();
            rows.add(new ListRow(tr("screen.mtrlte.dash.select_all"), allSelectedAd(all), () -> {
                final PidsAdSet next = PidsAdSetCache.get();
                if (allSelectedAd(all)) {
                    next.clear();
                } else {
                    for (final PidsXiamenAds.Ad ad : all) {
                        if (ad.image() != null) {
                            next.add(ad.image().toString());
                        }
                    }
                }
                PidsAdSetCache.save(next);
            }));
            for (final PidsXiamenAds.Ad ad : all) {
                if (ad.image() == null) {
                    continue;
                }
                final String image = ad.image().toString();
                final Text label = ad.text() == null || ad.text().getString().isBlank()
                        ? Text.literal(image) : ad.text();
                final boolean on = set.contains(image);
                rows.add(new ListRow(label, on, () -> {
                    final PidsAdSet next = PidsAdSetCache.get();
                    if (next.contains(image)) {
                        next.remove(image);
                    } else {
                        next.add(image);
                    }
                    PidsAdSetCache.save(next);
                }));
            }
            addListWindow("ads", rows);
        }
        this.cursor += 4;
    }

    private static boolean allSelectedAd(final List<PidsXiamenAds.Ad> all) {
        if (all.isEmpty()) {
            return false;
        }
        final PidsAdSet set = PidsAdSetCache.get();
        for (final PidsXiamenAds.Ad ad : all) {
            if (ad.image() != null && !set.contains(ad.image().toString())) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ 页 3：时钟

    private void buildClock() {
        this.cursor = 0;
        addSimpleToggle("screen.mtrlte.dash.clock.global",
                () -> clockDraft().enabled, v -> {
                    clockDraft().enabled = v;
                    saveClock();
                });
        addSimpleToggle("screen.mtrlte.dash.clock.local_time",
                () -> clockDraft().config.timeSource == ClockConfig.TimeSource.REAL,
                v -> {
                    clockDraft().config.timeSource = v
                            ? ClockConfig.TimeSource.REAL : ClockConfig.TimeSource.MC;
                    saveClock();
                });
        addToggle("screen.mtrlte.dash.clock.glow",
                () -> tr(clockDraft().config.glow.labelKey()),
                () -> {
                    final ClockConfig.GlowMode[] modes = ClockConfig.GlowMode.values();
                    clockDraft().config.glow = modes[(clockDraft().config.glow.ordinal() + 1) % modes.length];
                    saveClock();
                });
        addSimpleToggle("screen.mtrlte.dash.clock.redstone",
                () -> clockDraft().config.redstone, v -> {
                    clockDraft().config.redstone = v;
                    saveClock();
                });
        // 音效：关 / 单下 / 时间点数
        addToggle("screen.mtrlte.dash.clock.chime",
                () -> tr(chimeLabelKey(clockDraft().config)),
                () -> {
                    final ClockConfig cfg = clockDraft().config;
                    if (!cfg.chime) {
                        cfg.chime = true;
                        cfg.chimeMode = ClockConfig.ChimeMode.SINGLE;
                    } else if (cfg.chimeMode == ClockConfig.ChimeMode.SINGLE) {
                        cfg.chimeMode = ClockConfig.ChimeMode.HOURLY;
                    } else {
                        cfg.chime = false;
                        cfg.chimeMode = ClockConfig.ChimeMode.SINGLE;
                    }
                    saveClock();
                });
        addTextField("screen.mtrlte.dash.clock.sound",
                () -> clockDraft().config.chimeSound,
                text -> {
                    final Identifier id = Identifier.tryParse(text == null ? "" : text.trim());
                    if (id != null) {
                        clockDraft().config.chimeSound = id.toString();
                        saveClock();
                    }
                });
        addAction(tr("screen.mtrlte.dash.clock.preview"), ClockClient::sendGlobalPreview);
        this.cursor += 4;
    }

    private static String chimeLabelKey(final ClockConfig cfg) {
        if (!cfg.chime) {
            return "screen.mtrlte.dash.clock.chime.off";
        }
        return cfg.chimeMode == ClockConfig.ChimeMode.HOURLY
                ? "screen.mtrlte.dash.clock.chime.hourly" : "screen.mtrlte.dash.clock.chime.single";
    }

    // ------------------------------------------------------------------ 页 4：通用设备

    private void buildDevice() {
        this.cursor = 0;
        final DashboardSettings s = dash();

        addSection("block.mtrlte.xiangan_security_gate");
        addSimpleToggle("screen.mtrlte.airport.override", () -> dash().airportOverride(), enabled -> {
            dash().setAirportOverride(enabled);
            saveDash();
        });
        addAction(tr("screen.mtrlte.airport.edit"), () -> client.setScreen(
                new dev.js.mtrheadlight.security.AirportScreen(this, dash().airportRules(), rules -> {
                    dash().setAirportRules(rules);
                    saveDash();
                })));

        addSection("screen.mtrlte.dash.device.liquid");
        final List<Identifier> liquids = LiquidScannerConfigScreen.listLiquids();
        final List<ListRow> liquidRows = new ArrayList<>();
        liquidRows.add(new ListRow(tr("screen.mtrlte.dash.select_all"), allLiquidsSelected(liquids), () -> {
            final DashboardSettings d = dash();
            if (allLiquidsSelected(liquids)) {
                d.setLiquidConfiscate(Set.of());
            } else {
                final Set<String> ids = new java.util.LinkedHashSet<>();
                for (final Identifier id : liquids) {
                    ids.add(id.toString());
                }
                d.setLiquidConfiscate(ids);
            }
            saveDash();
        }));
        for (final Identifier id : liquids) {
            final String key = id.toString();
            final boolean on = s.liquidConfiscate().contains(key);
            liquidRows.add(new ListRow(LiquidScannerConfigScreen.liquidName(id), on, () -> {
                final DashboardSettings d = dash();
                final Set<String> ids = new java.util.LinkedHashSet<>(d.liquidConfiscate());
                if (!ids.remove(key)) {
                    ids.add(key);
                }
                d.setLiquidConfiscate(ids);
                saveDash();
            }));
        }
        addListWindow("liquid", liquidRows);
        this.cursor += 6;

        addSection("screen.mtrlte.dash.device.drinks");
        final DrinksMachinePotions.Preset[] presets = DrinksMachinePotions.Preset.values();
        final List<ListRow> drinkRows = new ArrayList<>();
        drinkRows.add(new ListRow(tr("screen.mtrlte.dash.select_all"), allPresetsSelected(presets), () -> {
            final DashboardSettings d = dash();
            if (allPresetsSelected(presets)) {
                d.setDrinkPresets(Set.of());
            } else {
                final Set<String> ids = new java.util.LinkedHashSet<>();
                for (final DrinksMachinePotions.Preset p : presets) {
                    ids.add(p.id());
                }
                d.setDrinkPresets(ids);
            }
            saveDash();
        }));
        for (final DrinksMachinePotions.Preset p : presets) {
            final boolean on = s.drinkPresets().contains(p.id());
            drinkRows.add(new ListRow(p.displayName(), on, () -> {
                final DashboardSettings d = dash();
                final Set<String> ids = new java.util.LinkedHashSet<>(d.drinkPresets());
                if (!ids.remove(p.id())) {
                    ids.add(p.id());
                }
                d.setDrinkPresets(ids);
                saveDash();
            }));
        }
        addListWindow("drinks", drinkRows);
        this.cursor += 6;

        addSection("screen.mtrlte.dash.device.charger");
        addSimpleToggle("screen.mtrlte.dash.powerbank.throw",
                () -> dash().powerBankThrow(), v -> {
                    dash().setPowerBankThrow(v);
                    saveDash();
                });
        addSimpleToggle("screen.mtrlte.dash.powerbank.explode",
                () -> dash().powerBankExplode(), v -> {
                    dash().setPowerBankExplode(v);
                    saveDash();
                });
        addIntField("screen.mtrlte.dash.powerbank.fee",
                () -> dash().feePerPeriod(), v -> {
                    dash().setFeePerPeriod(v);
                    saveDash();
                });
        addIntField("screen.mtrlte.dash.powerbank.buyout",
                () -> dash().buyoutFee(), v -> {
                    dash().setBuyoutFee(v);
                    saveDash();
                });
        this.cursor += 6;

        addSection("screen.mtrlte.dash.device.bike");
        addIntField("screen.mtrlte.dash.bike.base",()->dash().bikeRates().base(),v->{
            var r=dash().bikeRates();
            dash().setBikeRates(new DashboardSettings.BikeRates(v, r.extra(), r.damage(), r.buyout()));
            saveDash();
        });
        addIntField("screen.mtrlte.dash.bike.extra",()->dash().bikeRates().extra(),v->{
            var r=dash().bikeRates();
            dash().setBikeRates(new DashboardSettings.BikeRates(r.base(), v, r.damage(), r.buyout()));
            saveDash();
        });
        addIntField("screen.mtrlte.dash.bike.damage",()->dash().bikeRates().damage(),v->{
            var r=dash().bikeRates();
            dash().setBikeRates(new DashboardSettings.BikeRates(r.base(), r.extra(), v, r.buyout()));
            saveDash();
        });
        addIntField("screen.mtrlte.dash.bike.buyout",()->dash().bikeRates().buyout(),v->{
            var r=dash().bikeRates();
            dash().setBikeRates(new DashboardSettings.BikeRates(r.base(), r.extra(), r.damage(), v));
            saveDash();
        });
        this.cursor+=6;
        // 资料取阅栏（厦门地铁资料取阅栏）：左「厦门地铁资料取阅栏资料内容」= 打开全局文案编辑页，
        // 右「覆盖：关/开/强制」= 全局配置 + 单块文案的三档覆盖（与售票机同一套三档语义：
        // 关 = 只用本块文案/默认页；开 = 没单独配置过的用全局配置；强制 = 全部用全局配置；
        // 单块文案由刷子右键方块编辑，存方块实体 NBT + configured 标志）。
        addSection("screen.mtrlte.dash.device.access");
        final int accessY = next(PITCH);
        this.items.add(new SplitItem(accessY,
                tr("screen.mtrlte.dash.access.content"),
                this::openAccessEditor,
                () -> tr("screen.mtrlte.lted.toggle", tr("screen.mtrlte.dash.access.override"),
                        tr(overrideKey(this.dash().accessOverride()))),
                () -> {
                    final DashboardSettings d = this.dash();
                    d.setAccessOverride((d.accessOverride() + 1) % 3);
                    saveDash();
                }));
        this.cursor += 6;
    }

    /** 打开「资料取阅栏·资料编辑」；保存后写进草稿并整份同步给服务端（DashboardClient.save）。 */
    private void openAccessEditor() {
        if (this.client == null) {
            return;
        }
        this.client.setScreen(new InformationAccessConfigScreen(this, this.dash().accessContent(), text -> {
            final DashboardSettings d = this.dash();
            d.setAccessContent(text);
            saveDash();
        }));
    }

    private boolean allLiquidsSelected(final List<Identifier> liquids) {
        if (liquids.isEmpty()) {
            return false;
        }
        final Set<String> ids = dash().liquidConfiscate();
        for (final Identifier id : liquids) {
            if (!ids.contains(id.toString())) {
                return false;
            }
        }
        return true;
    }

    private boolean allPresetsSelected(final DrinksMachinePotions.Preset[] presets) {
        if (presets.length == 0) {
            return false;
        }
        final Set<String> ids = dash().drinkPresets();
        for (final DrinksMachinePotions.Preset p : presets) {
            if (!ids.contains(p.id())) {
                return false;
            }
        }
        return true;
    }

    private static void saveDecor() {
        try {
            DecorConfig.get().save();
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] could not save the decor config", t);
        }
    }

    // ------------------------------------------------------------------ 页 5：车站设备

    private void buildPsd() {
        this.cursor = 0;
        addSection("screen.mtrlte.dash.psd.section.psd");
        addSimpleToggle("screen.mtrlte.lted.door_sound",
                () -> DecorConfig.get().fangsuDoorSound,
                v -> {
                    DecorConfig.get().fangsuDoorSound = v;
                    saveDecor();
                });
        addSimpleToggle("screen.mtrlte.dash.psd.line_strip",
                PidsXiamenSettings::lineStrip, PidsXiamenSettings::setLineStrip);
        this.cursor += 6;

        addSection("screen.mtrlte.dash.gates");
        addSimpleToggle("screen.mtrlte.dash.gates.all",()->dash().gatesAlwaysOpen(),v->{
            dash().setGatesAlwaysOpen(v);
            saveDash();
        });
        this.cursor += 6;
        addSection("screen.mtrlte.dash.psd.section.ticket");
        addTicketRow(TicketMachineDefaults.XIAMEN);
        addTicketRow(TicketMachineDefaults.FUZHOU);
        addTicketRow(TicketMachineDefaults.SHENZHEN);
        addTicketRow(TicketMachineDefaults.MTR);
        this.cursor += 4;
    }

    private void addTicketRow(final int kind) {
        final int y = next(PITCH);
        this.items.add(new SplitItem(y,
                tr(TicketMachineDefaults.keyOf(kind)),
                () -> openTicketOverride(kind),
                () -> tr("screen.mtrlte.lted.toggle", tr("screen.mtrlte.dash.ticket.force"),
                        tr(overrideKey(this.dash().ticketOverride(kind)))),
                () -> {
                    final DashboardSettings d = this.dash();
                    d.setTicketOverride(kind, (d.ticketOverride(kind) + 1) % 3);
                    saveDash();
                }));
    }

    private static String overrideKey(final int mode) {
        return mode == 1 ? "config.on" : mode == 2 ? "config.force" : "config.off";
    }

    private void openTicketOverride(final int kind) {
        if (this.client == null) {
            return;
        }
        final MachineConfig current = this.dash().ticketConfig(kind) == null
                ? TicketMachineDefaults.of(kind) : this.dash().ticketConfig(kind);
        final int k = kind;
        this.client.setScreen(new MachineConfigScreen(this, current, cfg -> {
            final DashboardSettings d = this.dash();
            d.setTicketConfig(k, cfg);
            saveDash();
        }));
    }

    // ------------------------------------------------------------------ 页 6：操作权限

    private void buildPerm() {
        this.cursor = 0;
        this.cursor += 4;

        addSection("screen.mtrlte.dash.perm.psl");
        buildPlayerList(DashboardScope.PSL);
        this.cursor += 6;

        addSection("screen.mtrlte.dash.perm.esb");
        buildPlayerList(DashboardScope.ESB);
        this.cursor += 6;

        addSection("screen.mtrlte.dash.perm.edit");
        buildPlayerList(DashboardScope.EDIT);
        this.cursor += 4;
    }

    private void buildPlayerList(final DashboardScope scope) {
        final Map<UUID, String> players = knownPlayers();
        if (players.isEmpty()) {
            addNote("screen.mtrlte.dash.perm.no_players");
            return;
        }
        final MinecraftClient client = MinecraftClient.getInstance();
        final ClientPlayerEntity self = client.player;
        final UUID selfUuid = self == null ? null : self.getUuid();
        final boolean selfOp4 = self != null && self.hasPermissionLevel(4);
        final boolean singleplayer = client.isInSingleplayer();

        boolean allAllowed = true;
        for (final UUID uuid : players.keySet()) {
            if (!DashboardRules.shownAllowed(dash(), scope, uuid, selfUuid, selfOp4, singleplayer)) {
                allAllowed = false;
                break;
            }
        }
        final boolean all = allAllowed;
        final List<ListRow> rows = new ArrayList<>();
        rows.add(new ListRow(tr("screen.mtrlte.dash.select_all"), all, () -> {
            final DashboardSettings d = dash();
            for (final UUID uuid : players.keySet()) {
                if (DashboardRules.isOwnerUuid(d, uuid)) {
                    continue;
                }
                d.setOverride(scope, uuid, !all);
            }
            saveDash();
        }));
        for (final Map.Entry<UUID, String> e : players.entrySet()) {
            final UUID uuid = e.getKey();
            final boolean on = DashboardRules.shownAllowed(dash(), scope, uuid, selfUuid, selfOp4, singleplayer);
            rows.add(new ListRow(Text.literal(e.getValue()), on, () -> {
                if (DashboardRules.isOwnerUuid(dash(), uuid)) {
                    return;
                }
                final DashboardSettings d = dash();
                d.setOverride(scope, uuid, !on);
                saveDash();
            }));
        }
        addListWindow("perm." + scope.name(), rows);
    }

    /** 已知玩家（服务端登记的 + 当前在线 / 联机的），UUID → 名字。 */
    private Map<UUID, String> knownPlayers() {
        final Map<UUID, String> out = new LinkedHashMap<>();
        for (final Map.Entry<UUID, String> e : dash().known().entrySet()) {
            out.put(e.getKey(), e.getValue());
        }
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                out.put(client.player.getUuid(), client.player.getGameProfile().getName());
            }
            if (client.getNetworkHandler() != null) {
                for (final PlayerListEntry entry : client.getNetworkHandler().getPlayerList()) {
                    out.put(entry.getProfile().getId(), entry.getProfile().getName());
                }
            }
        } catch (final Throwable ignored) {
            // 拿不到在线玩家就用已知表
        }
        return out;
    }

    // ------------------------------------------------------------------ 页 7：赞助

    private void buildSponsor() {
        this.cursor = 0;
        addAction(tr("screen.mtrlte.dash.sponsor"), LtedDashboardScreen::openSponsor);
        addNote("screen.mtrlte.dash.sponsor.hint");
        this.cursor += 8;
        addNote("screen.mtrlte.dash.sponsor.thanks");
    }

    private static void openSponsor() {
        try {
            Util.getOperatingSystem().open(new java.net.URI("https://ifdian.net/a/ltylqt2020"));
        } catch (final Throwable t) {
            try {
                java.awt.Desktop.getDesktop().browse(new java.net.URI("https://ifdian.net/a/ltylqt2020"));
            } catch (final Throwable t2) {
                LteLog.LOGGER.warn("[lte] could not open the sponsor page", t2);
            }
        }
    }

    // ------------------------------------------------------------------ 渲染

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);

        // 面板
        context.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH,
                LtedUi.ARGB_BACKGROUND);
        context.drawBorder(this.panelX, this.panelY, this.panelW, this.panelH, LtedUi.ARGB_GRAY);

        // 左侧标签
        drawSidebar(context, mouseX, mouseY);

        // 标题 + 分隔
        context.drawCenteredTextWithShadow(this.textRenderer, this.title,
                this.contentX + this.contentW/2, this.panelY + 8, 0xFFFFFFFF);
        LtedUi.divider(context, this.contentX, this.contentTop - 2, this.contentW);

        // 原生控件（按钮 / 输入框）
        super.render(context, mouseX, mouseY, delta);

        // 自绘条目
        context.enableScissor(this.contentX, this.contentTop, this.contentX + this.contentW,
                this.contentBottom);
        for (final Item item : this.items) {
            final int ys = this.contentTop + item.y() - this.scroll;
            if (ys + item.h() <= this.contentTop || ys >= this.contentBottom) {
                continue;
            }
            if (item instanceof CheckItem c) {
                drawCheckRow(context, c, ys, mouseX, mouseY);
            } else if (item instanceof ListWindowItem w) {
                drawListWindow(context, w, ys, mouseX, mouseY);
            } else if (item instanceof NoteItem n) {
                context.drawTextWithShadow(this.textRenderer,
                        this.textRenderer.trimToWidth(n.label().getString(), this.contentW - 4),
                        this.contentX + 4, ys + 2, n.color());
            } else if (item instanceof SectionItem sec) {
                context.drawTextWithShadow(this.textRenderer,
                        this.textRenderer.trimToWidth(tr(sec.key()).getString(), this.contentW - 4),
                        this.contentX + 2, ys + 3, 0xFFFFFFFF);
            } else if (item instanceof IntFieldItem f) {
                context.drawTextWithShadow(this.textRenderer,
                        this.textRenderer.trimToWidth(f.label().getString(), this.contentW - 104),
                        this.contentX + 4, ys + 6, 0xFFFFFFFF);
            } else if (item instanceof TextFieldItem f) {
                context.drawTextWithShadow(this.textRenderer,
                        this.textRenderer.trimToWidth(f.label().getString(), this.contentW - 168),
                        this.contentX + 4, ys + 6, 0xFFFFFFFF);
            }
        }
        context.disableScissor();

        // 滚动条
        drawScrollbar(context);
    }

    private void drawSidebar(final DrawContext context, final int mouseX, final int mouseY) {
        final int x = this.panelX;
        final int w = SIDE_W;
        final int top = this.panelY + 8;
        final Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            final int ty = top + i * TAB_H;
            final boolean active = pages[i] == this.page;
            final boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= ty && mouseY < ty + TAB_H;
            if (active) {
                context.fill(x, ty, x + w, ty + TAB_H, LtedUi.CONTROL);
                context.fill(x, ty + 2, x + 3, ty + TAB_H - 2, LtedUi.FOCUS);
            } else if (hovered) {
                context.fill(x, ty, x + w, ty + TAB_H, 0xFF143551);
            }
            final String label = this.textRenderer.trimToWidth(tr(pages[i].key).getString(), w - 12);
            context.drawTextWithShadow(this.textRenderer, label, x + 8, ty + 8,
                    active ? 0xFFFFFFFF : LtedUi.ARGB_LIGHT_GRAY);
        }
        LtedUi.divider(context, x + w, this.panelY + 4, 1);
        context.fill(x + w, this.panelY, x + w + 1, this.panelY + this.panelH, LtedUi.ARGB_GRAY);
    }

    private void drawCheckRow(final DrawContext context, final CheckItem c, final int ys,
                              final int mouseX, final int mouseY) {
        final boolean hovered = mouseX >= this.contentX && mouseX < this.contentX + this.contentW
                && mouseY >= ys && mouseY < ys + ROW_H;
        if (hovered) {
            context.fill(this.contentX, ys, this.contentX + this.contentW, ys + ROW_H, 0x22FFFFFF);
        }
        final String text = this.textRenderer.trimToWidth(c.label().getString(), this.contentW - 30);
        context.drawTextWithShadow(this.textRenderer, Text.literal(text), this.contentX + 4, ys + 6,
                c.checked() ? 0xFFFFFFFF : LtedUi.ARGB_LIGHT_GRAY);
        // 右侧复选框
        final int bx = this.contentX + this.contentW - 16;
        final int by = ys + 5;
        context.fill(bx, by, bx + 10, by + 10, LtedUi.FIELD);
        context.drawBorder(bx, by, 10, 10, 0xFF9A9A9A);
        if (c.checked()) {
            context.fill(bx + 2, by + 2, bx + 8, by + 8, LtedUi.FOCUS);
            context.drawBorder(bx + 2, by + 2, 6, 6, 0xFFD4F3FF);
        }
    }

    private void drawListWindow(final DrawContext context, final ListWindowItem w, final int ys,
                                final int mouseX, final int mouseY) {
        final int x = this.contentX;
        final int width = this.contentW;
        final int bottom = ys + w.h();
        if (bottom <= this.contentTop || ys >= this.contentBottom) {
            return;
        }
        final int winTop = Math.max(ys, this.contentTop);
        final int winBottom = Math.min(bottom, this.contentBottom);
        final int innerTop = ys + LIST_PAD;
        final int innerBottom = bottom - LIST_PAD;
        final int sc = listScrollOf(w);
        final boolean scrollable = w.scrollable();

        // 背景 + 边框
        context.disableScissor();
        context.enableScissor(x, winTop, x + width, winBottom);
        context.fill(x, ys, x + width, bottom, LtedUi.FIELD);
        context.drawBorder(x, ys, width, w.h(), LtedUi.ARGB_GRAY);
        context.disableScissor();

        // 行（裁剪到窗口内区）
        final int clipTop = Math.max(innerTop, this.contentTop);
        final int clipBottom = Math.min(innerBottom, this.contentBottom);
        if (clipTop < clipBottom) {
            context.enableScissor(x + 1, clipTop, x + width - 1, clipBottom);
            final int textMax = width - (scrollable ? 44 : 34);
            final boolean inWindow = mouseX >= x && mouseX < x + width
                    && mouseY >= winTop && mouseY < winBottom;
            for (int i = 0; i < w.rows.size(); i++) {
                final int rowTop = innerTop + i * PITCH - sc;
                if (rowTop + ROW_H <= clipTop || rowTop >= clipBottom) {
                    continue;
                }
                final ListRow row = w.rows.get(i);
                final boolean hovered = inWindow && mouseY >= Math.max(rowTop, clipTop)
                        && mouseY < Math.min(rowTop + ROW_H, clipBottom);
                if (hovered) {
                    context.fill(x + 1, rowTop, x + width - (scrollable ? 7 : 1), rowTop + ROW_H,
                            0x22FFFFFF);
                }
                final String text = this.textRenderer.trimToWidth(row.label().getString(), textMax);
                context.drawTextWithShadow(this.textRenderer, Text.literal(text), x + 4,
                        rowTop + 6, row.checked() ? 0xFFFFFFFF : LtedUi.ARGB_LIGHT_GRAY);
                final int bx = x + width - (scrollable ? 20 : 16);
                final int by = rowTop + 5;
                context.fill(bx, by, bx + 10, by + 10, LtedUi.FIELD);
                context.drawBorder(bx, by, 10, 10, 0xFF9A9A9A);
                if (row.checked()) {
                    context.fill(bx + 2, by + 2, bx + 8, by + 8, LtedUi.FOCUS);
                    context.drawBorder(bx + 2, by + 2, 6, 6, 0xFFD4F3FF);
                }
            }
            context.disableScissor();
        }

        // 内部滚动条
        if (scrollable) {
            context.enableScissor(x, winTop, x + width, winBottom);
            final int trackX = x + width - 7;
            final int trackTop = innerTop;
            final int trackH = Math.max(1, innerBottom - innerTop);
            context.fill(trackX, trackTop, trackX + 6, trackTop + trackH, 0x40FFFFFF);
            final int thumbH = listThumbH(w);
            final int thumbY = trackTop + (trackH - thumbH) * sc / Math.max(1, w.maxScroll());
            context.fill(trackX, thumbY, trackX + 6, thumbY + thumbH, 0xFFBFBFBF);
            context.disableScissor();
        }

        // 恢复外层内容区裁剪
        context.enableScissor(this.contentX, this.contentTop, this.contentX + this.contentW,
                this.contentBottom);
    }

    private int listScrollOf(final ListWindowItem w) {
        final int v = this.listScroll.getOrDefault(w.id, 0);
        return Math.max(0, Math.min(w.maxScroll(), v));
    }

    private static int listThumbH(final ListWindowItem w) {
        final int view = Math.max(1, w.h() - LIST_PAD * 2);
        return Math.max(12, view * view / Math.max(1, w.contentH()));
    }

    private void applyListScrollFromMouse(final ListWindowItem w, final int ys, final double my,
                                          final int grab) {
        final int innerTop = ys + LIST_PAD;
        final int innerH = Math.max(1, w.h() - LIST_PAD * 2);
        final int thumb = listThumbH(w);
        final int track = Math.max(1, innerH - thumb);
        final double py = grab < 0 ? my - innerTop - thumb / 2.0 : my - grab - innerTop;
        final int v = (int) Math.round(Math.max(0, Math.min(track, py)) * w.maxScroll()
                / (double) track);
        this.listScroll.put(w.id, Math.max(0, Math.min(w.maxScroll(), v)));
    }

    private ListWindowItem findListWindow(final String id) {
        for (final Item item : this.items) {
            if (item instanceof ListWindowItem w && w.id.equals(id)) {
                return w;
            }
        }
        return null;
    }

    private void drawScrollbar(final DrawContext context) {
        if (this.maxScroll <= 0) {
            return;
        }
        final int x = this.contentX + this.contentW + 2;
        final int top = this.contentTop;
        final int h = this.contentBottom - this.contentTop;
        context.fill(x, top, x + 6, top + h, 0x40FFFFFF);
        final int barH = this.scrollThumbH();
        final int barY = top + (h - barH) * this.scroll / Math.max(1, this.maxScroll);
        context.fill(x, barY, x + 6, barY + barH, 0xFFBFBFBF);
    }

    private int scrollThumbH() {
        final int h = this.contentBottom - this.contentTop;
        final int view = Math.max(1, h);
        final int total = Math.max(1, this.contentHeight);
        return Math.max(14, view * view / total);
    }

    private boolean hitScrollBar(final double mx, final double my) {
        final int x = this.contentX + this.contentW + 2;
        return this.maxScroll > 0 && mx >= x - 2 && mx < x + 8
                && my >= this.contentTop && my < this.contentBottom;
    }

    private void applyScrollFromMouse(final double my, final int grab) {
        final int h = this.contentBottom - this.contentTop;
        final int thumb = this.scrollThumbH();
        final int track = Math.max(1, h - thumb);
        final double py = grab < 0 ? my - this.contentTop - thumb / 2.0 : my - grab - this.contentTop;
        this.scroll = Math.max(0, Math.min(this.maxScroll,
                (int) Math.round(Math.max(0, Math.min(track, py)) * this.maxScroll / (double) track)));
    }

    // ------------------------------------------------------------------ 输入

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == 0 && this.hitScrollBar(mouseX, mouseY)) {
            final int h = this.contentBottom - this.contentTop;
            final int thumb = this.scrollThumbH();
            final int thumbY = this.contentTop + (h - thumb) * this.scroll / Math.max(1, this.maxScroll);
            this.scrollGrab = (mouseY >= thumbY && mouseY < thumbY + thumb) ? (int) (mouseY - thumbY) : -1;
            this.draggingScrollBar = true;
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            this.clearAndInit();
            return true;
        }
        // 列表窗口（回车/拖动先于外层滚动条之外的命中）
        if (button == 0) {
            for (final Item item : this.items) {
                if (!(item instanceof ListWindowItem w)) {
                    continue;
                }
                final int ys = this.contentTop + w.y() - this.scroll;
                if (mouseX < this.contentX || mouseX >= this.contentX + this.contentW
                        || mouseY < Math.max(ys, this.contentTop)
                        || mouseY >= Math.min(ys + w.h(), this.contentBottom)) {
                    continue;
                }
                // 内部滚动条
                if (w.scrollable()) {
                    final int trackX = this.contentX + this.contentW - 7;
                    if (mouseX >= trackX - 2 && mouseX <= trackX + 8) {
                        final int innerTop = ys + LIST_PAD;
                        final int innerH = w.h() - LIST_PAD * 2;
                        final int thumbH = listThumbH(w);
                        final int thumbY = innerTop + (innerH - thumbH) * listScrollOf(w)
                                / Math.max(1, w.maxScroll());
                        this.listScrollGrab = (mouseY >= thumbY && mouseY < thumbY + thumbH)
                                ? (int) (mouseY - thumbY) : -1;
                        this.draggingListId = w.id;
                        this.applyListScrollFromMouse(w, ys, mouseY, this.listScrollGrab);
                        return true;
                    }
                }
                // 行（考虑内部滚动偏移；只命中窗口可见区内的行）
                final int innerTop = ys + LIST_PAD;
                final int innerBottom = ys + w.h() - LIST_PAD;
                if (mouseY >= innerTop && mouseY < innerBottom) {
                    final int rel = (int) (mouseY - innerTop + listScrollOf(w));
                    if (rel >= 0) {
                        final int idx = rel / PITCH;
                        final int rowTop = innerTop + idx * PITCH - listScrollOf(w);
                        if (idx < w.rows.size() && mouseY >= rowTop && mouseY < rowTop + ROW_H) {
                            w.rows.get(idx).toggle().run();
                            this.clearAndInit();
                            return true;
                        }
                    }
                }
            }
        }
        // 左侧标签
        if (button == 0 && mouseX >= this.panelX && mouseX < this.panelX + SIDE_W) {
            final int top = this.panelY + 8;
            final int idx = (int) ((mouseY - top) / TAB_H);
            final Page[] pages = Page.values();
            if (mouseY >= top && idx >= 0 && idx < pages.length) {
                if (pages[idx] != this.page) {
                    this.page = pages[idx];
                    this.scroll = 0;
                    this.listScroll.clear();
                    this.draggingListId = null;
                    this.listScrollGrab = -1;
                    if (this.page == Page.CLOCK) {
                        this.clockDraft = ClockGlobalCache.get();
                    }
                    if (this.page == Page.PERM || this.page == Page.DEVICE) {
                        this.dashDraft = DashboardCache.get();
                    }
                    this.clearAndInit();
                }
                return true;
            }
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        // 复选框行
        if (button == 0 && mouseX >= this.contentX && mouseX < this.contentX + this.contentW
                && mouseY >= this.contentTop && mouseY < this.contentBottom) {
            for (final Item item : this.items) {
                if (!(item instanceof CheckItem c)) {
                    continue;
                }
                final int ys = this.contentTop + item.y() - this.scroll;
                if (mouseY >= ys && mouseY < ys + ROW_H) {
                    c.toggle().run();
                    this.clearAndInit();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double deltaX, final double deltaY) {
        if (this.draggingListId != null) {
            final ListWindowItem w = findListWindow(this.draggingListId);
            if (w != null) {
                final int ys = this.contentTop + w.y() - this.scroll;
                this.applyListScrollFromMouse(w, ys, mouseY, this.listScrollGrab);
            } else {
                this.draggingListId = null;
            }
            return true;
        }
        if (this.draggingScrollBar) {
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            this.clearAndInit();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (this.draggingListId != null) {
            this.draggingListId = null;
            this.listScrollGrab = -1;
            return true;
        }
        if (this.draggingScrollBar) {
            this.draggingScrollBar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double amount) {
        // 列表窗口内滚轮只滚该窗口
        for (final Item item : this.items) {
            if (!(item instanceof ListWindowItem w) || !w.scrollable()) {
                continue;
            }
            final int ys = this.contentTop + w.y() - this.scroll;
            if (mouseX >= this.contentX && mouseX < this.contentX + this.contentW
                    && mouseY >= Math.max(ys, this.contentTop)
                    && mouseY < Math.min(ys + w.h(), this.contentBottom)) {
                final int before = listScrollOf(w);
                final int next = Math.max(0, Math.min(w.maxScroll(),
                        before - (int) Math.signum(amount) * PITCH));
                if (next != before) {
                    this.listScroll.put(w.id, next);
                }
                return true;
            }
        }
        if (this.maxScroll > 0 && mouseX >= this.panelX && mouseX < this.panelX + this.panelW
                && mouseY >= this.contentTop && mouseY < this.contentBottom) {
            final int before = this.scroll;
            this.scroll = Math.max(0, Math.min(this.maxScroll,
                    this.scroll - (int) Math.signum(amount) * PITCH));
            if (this.scroll != before) {
                this.clearAndInit();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        final MinecraftClient client = this.client;
        if (client != null) {
            client.setScreen(this.parent);
        }
    }
}
