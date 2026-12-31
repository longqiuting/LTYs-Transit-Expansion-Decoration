// 隔离栏绳索自定义面板（潜行右键节点打开）：颜色 / 自定义图标（资源包图片 / 网络 URL 图床）
// / 宽高间距 / 下垂。
package dev.js.mtrheadlight.railing;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.ui.LtedUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.Locale;

/**
 * 绳索自定义面板（YMTR 扁平风格，配色走 {@link LtedUi}）。三块：
 * <ol>
 *   <li><b>颜色</b>：当前色块 + 十六进制，点「选择颜色…」进 {@link ColorPickerScreen}（默认纯黑）；</li>
 *   <li><b>自定义图标</b>：从所有已加载资源包图片里选 png/jpg/gif（{@link RopeIconPickScreen}，
 *       带搜索 / 目录 / 预览，可清空）；下面「网络图床」输入框填 http(s) 图片 URL（含 gif 动图），
 *       后台下载，状态与失败提示在这一行显示；宽 / 高（格，上限 50）、锁定比例、间距
 *       （两图标之间的空白，0–50 格，默认 0.5）；</li>
 *   <li><b>下垂</b>：按距离下垂参数（0–10 格，0 = 无下垂）。</li>
 * </ol>
 * 「完成」把配置（含 iconUrl）发给服务端（按玩家 UUID 存 PersistentState）并关闭，「取消」不改。
 */
public final class RopeFenceConfigScreen extends Screen {

    private static final int W = 320;
    private static final int H = 288;
    private int panelHeight(){return Math.min(H,height-4);}
    private int row(int regular,int compact){return panelHeight()<H?compact:regular;}

    private static final int TEXT_WHITE = 0xFFFFFFFF;
    private static final int TEXT_GRAY = LtedUi.ARGB_LIGHT_GRAY;
    private static final int TEXT_WARN = 0xFFFFAA55;
    private static final int TEXT_OK = 0xFF88DD88;

    private final RopeConfig config;

    private TextFieldWidget widthField;
    private TextFieldWidget heightField;
    private TextFieldWidget spacingField;
    private TextFieldWidget sagField;
    private TextFieldWidget urlField;
    private ButtonWidget lockButton;
    private ButtonWidget clearIconButton;

    private String hint = "";
    private boolean updatingFields = false;
    /** 已经按该 URL 的原图比例自动调过高（每个 URL 只调一次，不覆盖已存配置）。 */
    private String aspectAppliedUrl = "";
    /** 上一次获得焦点的输入框（失焦时做范围夹紧）。 */
    private net.minecraft.client.gui.Element lastFocused;

    public RopeFenceConfigScreen(final RopeConfig config) {
        super(Text.literal("绳索自定义"));
        final RopeConfig copy = config == null ? new RopeConfig() : config.copy();
        copy.clamp();
        this.config = copy;
        this.aspectAppliedUrl = this.config.iconUrl;
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        final int left = this.width / 2 - W / 2;
        final int top = (this.height - panelHeight()) / 2;

        // ① 颜色
        this.addDrawableChild(LtedButton.of(Text.literal("选择颜色…"), b ->
                this.client.setScreen(new ColorPickerScreen(this, "绳索颜色", this.config.color, rgb -> {
                    this.config.color = rgb & 0xFFFFFF;
                    this.client.setScreen(this);
                }))).dimensions(left + 200, top + row(26,19), 110, 20).build());

        // ② 自定义图标（浏览所有已加载图片）
        this.addDrawableChild(LtedButton.of(Text.literal("选择图标…"), b ->
                this.client.setScreen(new RopeIconPickScreen(this, picked -> {
                    if (picked == null) {
                        this.config.icon = "";
                        this.config.iconUrl = "";
                        if (this.urlField != null) {
                            rewrite(this.urlField, "");
                        }
                    } else {
                        this.config.icon = picked.toString();
                        this.config.iconUrl = "";
                        if (this.urlField != null) {
                            rewrite(this.urlField, "");
                        }
                        this.aspectAppliedUrl = "";
                        final double aspect = RopeIconCache.pixelAspect(picked);
                        this.config.iconHeight = 0.1D;
                        this.config.iconWidth = clampSize(0.1D * aspect);
                        rewrite(this.heightField, fmt(this.config.iconHeight));
                    }
                    this.hint = "";
                    this.client.setScreen(this);
                }))).dimensions(left + 10, top + row(72,57), 120, 20).build());

        this.clearIconButton = LtedButton.of(Text.literal("清除"), b -> {
            this.config.icon = "";
            this.config.iconUrl = "";
            this.aspectAppliedUrl = "";
            if (this.urlField != null) {
                rewrite(this.urlField, "");
            }
            this.hint = "";
            refreshWidgets();
        }).dimensions(left + 260, top + row(72,57), 50, 20).build();
        this.addDrawableChild(this.clearIconButton);

        // ②b 网络 URL 图床输入框
        this.urlField = new LtedField(this.textRenderer, left + 62, top + row(95,81), 154, 20,
                Text.literal("图床 URL"));
        this.urlField.setMaxLength(RopeConfig.MAX_URL_LENGTH);
        this.urlField.setPlaceholder(Text.literal("https://…/icon.png 或 .gif"));
        this.urlField.setText(this.config.iconUrl == null ? "" : this.config.iconUrl);
        this.addDrawableChild(this.urlField);

        this.addDrawableChild(LtedButton.of(Text.literal("连接图床"), b -> onUrlApply())
                .dimensions(left + 220, top + row(95,81), 90, 20).build());

        this.widthField = new LtedField(this.textRenderer, left + 32, top + row(136,117), 46, 20,
                Text.literal("宽"));
        this.widthField.setMaxLength(16);
        this.widthField.setText(fmt(this.config.iconWidth));
        this.widthField.setChangedListener(s -> onSizeEdited(true, s));
        this.addDrawableChild(this.widthField);

        this.heightField = new LtedField(this.textRenderer, left + 106, top + row(136,117), 46, 20,
                Text.literal("高"));
        this.heightField.setMaxLength(16);
        this.heightField.setText(fmt(this.config.iconHeight));
        this.heightField.setChangedListener(s -> onSizeEdited(false, s));
        this.addDrawableChild(this.heightField);

        this.lockButton = LtedButton.of(lockLabel(), b -> {
            this.config.lockAspect = !this.config.lockAspect;
            if (this.config.lockAspect) {
                // 勾上锁定比例：立刻按宽度 + 原图比例重算高度
                onSizeEdited(true, fmt(this.config.iconWidth));
            }
            refreshWidgets();
        }).dimensions(left + 164, top + row(136,117), 146, 20).build();
        this.addDrawableChild(this.lockButton);

        this.spacingField = new LtedField(this.textRenderer, left + 42, top + row(164,141), 50, 20,
                Text.literal("间距"));
        this.spacingField.setMaxLength(16);
        this.spacingField.setText(fmt(this.config.spacing));
        this.spacingField.setChangedListener(this::onSpacingEdited);
        this.addDrawableChild(this.spacingField);

        // ③ 下垂
        this.sagField = new LtedField(this.textRenderer, left + 42, top + row(212,166), 50, 20,
                Text.literal("下垂"));
        this.sagField.setMaxLength(16);
        this.sagField.setText(fmt(this.config.sag));
        this.sagField.setChangedListener(this::onSagEdited);
        this.addDrawableChild(this.sagField);

        // 底部按钮：只保留「取消」（不保存直接关）；ESC 走 close() = 原「完成」保存并关。
        this.addDrawableChild(LtedButton.of(Text.literal("取消"), b -> this.cancelAndClose())
                .dimensions(left + (W - 145) / 2, top + row(256,209), 145, 20).build());

        // 已存过 URL：进面板时顺手开始后台下载（幂等）。
        if (!this.config.iconUrl.isEmpty()) {
            RopeIconCache.requestUrl(this.config.iconUrl);
        }

        refreshWidgets();
    }

    private Text lockLabel() {
        return Text.literal("锁定比例：" + (this.config.lockAspect ? "开" : "关"));
    }

    private void refreshWidgets() {
        if (this.lockButton != null) {
            this.lockButton.setMessage(lockLabel());
        }
        if (this.clearIconButton != null) {
            this.clearIconButton.active = !this.config.icon.isEmpty() || !this.config.iconUrl.isEmpty();
        }
    }

    // ------------------------------------------------------------------ 网络图床

    private void onUrlApply() {
        final String raw = this.urlField == null ? "" : this.urlField.getText().trim();
        if (raw.isEmpty()) {
            this.config.iconUrl = "";
            this.hint = "已清空网络图床链接";
            refreshWidgets();
            return;
        }
        if (!RopeConfig.isHttpUrl(raw)) {
            this.hint = "只支持 http:// 或 https:// 图片链接（png / jpg / gif）";
            return;
        }
        String url = raw;
        if (url.length() > RopeConfig.MAX_URL_LENGTH) {
            url = url.substring(0, RopeConfig.MAX_URL_LENGTH);
            rewrite(this.urlField, url);
        }
        for (int i = 0; i < url.length(); i++) {
            final char c = url.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                this.hint = "链接里不能有空格或控制字符";
                return;
            }
        }
        // 网络图作为图标来源：清掉资源包图标，立刻后台下载。
        this.config.iconUrl = url;
        this.config.icon = "";
        this.config.iconWidth = 0.1D;
        this.aspectAppliedUrl = "";
        this.hint = "";
        RopeIconCache.requestUrl(url);
        refreshWidgets();
    }

    // ------------------------------------------------------------------ 输入处理

    private void onSizeEdited(final boolean widthEdited, final String raw) {
        if (this.updatingFields) {
            return;
        }
        final double fallback = widthEdited ? this.config.iconWidth : this.config.iconHeight;
        final double parsed = parse(raw, fallback);
        if (!Double.isFinite(parsed)) {
            return;
        }
        double value = parsed;
        if (value < RopeConfig.MIN_SIZE) {
            // 输入过程中（如刚打 "0" / "0."）不夹紧、不回写，等输入完成（失焦/完成）再限制
            return;
        }
        double w;
        double h;
        if (widthEdited) {
            w = value;
            h = this.config.iconHeight;
            if (this.config.lockAspect) {
                final double aspect = aspectOfIcon();
                h = w / aspect;
            }
        } else {
            h = value;
            w = this.config.iconWidth;
            if (this.config.lockAspect) {
                final double aspect = aspectOfIcon();
                w = h * aspect;
            }
        }
        this.config.iconWidth = w;
        this.config.iconHeight = h;
        if (widthEdited && this.config.lockAspect) {
            rewrite(this.heightField, fmt(h));
        } else if (!widthEdited && this.config.lockAspect) {
            rewrite(this.widthField, fmt(w));
        }
    }

    private void onSpacingEdited(final String raw) {
        if (this.updatingFields) {
            return;
        }
        final double parsed = parse(raw, this.config.spacing);
        if (!Double.isFinite(parsed)) {
            return;
        }
        final double v = parsed;
        if (v < 0.0D) {
            // 输入中（如先打 '-'）不回写，提交时再夹紧
            return;
        }
        this.config.spacing = v;
    }

    private void onSagEdited(final String raw) {
        if (this.updatingFields) {
            return;
        }
        final double parsed = parse(raw, this.config.sag);
        if (!Double.isFinite(parsed)) {
            return;
        }
        final double v = parsed;
        if (v < 0.0D) {
            return;
        }
        this.config.sag = v;
    }

    /** 输入完成（失焦 / 点完成）时才夹紧范围并回写输入框。 */
    private void clampAndRewrite() {
        final double ow = this.config.iconWidth;
        final double oh = this.config.iconHeight;
        final double os = this.config.spacing;
        final double og = this.config.sag;
        this.config.clamp();
        rewrite(this.widthField, fmt(this.config.iconWidth));
        rewrite(this.heightField, fmt(this.config.iconHeight));
        rewrite(this.spacingField, fmt(this.config.spacing));
        rewrite(this.sagField, fmt(this.config.sag));
        if (this.config.iconWidth != ow || this.config.iconHeight != oh) {
            this.hint = "宽 / 高上限为 50 格，已自动限制";
        } else if (this.config.spacing != os) {
            this.hint = "间距范围为 0–50 格，已自动限制";
        } else if (this.config.sag != og) {
            this.hint = "下垂范围为 0–10 格，已自动限制";
        }
    }

    @Override
    public void tick() {
        super.tick();
        final var focused = this.getFocused();
        if (focused != this.lastFocused) {
            if (this.lastFocused != null) {
                clampAndRewrite();
            }
            this.lastFocused = focused;
        }
    }

    /** 改写另一个输入框的文字（不触发它的监听器）。 */
    private void rewrite(final TextFieldWidget field, final String text) {
        if (field == null || text.equals(field.getText())) {
            return;
        }
        this.updatingFields = true;
        final int cursor = field.getCursor();
        field.setText(text);
        field.setCursor(Math.min(cursor, text.length()));
        this.updatingFields = false;
    }

    private double aspectOfIcon() {
        final String source = RopeIconCache.sourceOf(this.config);
        if (source.isEmpty()) {
            return 1.0D;
        }
        final double aspect = RopeIconCache.pixelAspect(source);
        return aspect > 0.0D && Double.isFinite(aspect) ? aspect : 1.0D;
    }

    private static double clampSize(final double value) {
        return Math.max(RopeConfig.MIN_SIZE, Math.min(RopeConfig.MAX_SIZE, value));
    }

    private static double parse(final String raw, final double fallback) {
        if (raw == null || raw.isBlank()) {
            return Double.NaN;
        }
        try {
            final double v = Double.parseDouble(raw.trim());
            return Double.isFinite(v) ? v : Double.NaN;
        } catch (final NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static String fmt(final double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-6D) {
            return String.format(Locale.ROOT, "%d", (long) Math.rint(value));
        }
        final String s = String.format(Locale.ROOT, "%.2f", value);
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '0') {
            end--;
        }
        if (end > 0 && s.charAt(end - 1) == '.') {
            end--;
        }
        return s.substring(0, end);
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);
        final int left = this.width / 2 - W / 2;
        final int top = (this.height - panelHeight()) / 2;
        LtedUi.panel(context, left, top, W, panelHeight());
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, top + row(8,6), TEXT_WHITE);

        // 网络图首次下载完成：锁定比例时按原图比例修正高度（每个 URL 只做一次）。
        final String url = this.config.iconUrl;
        if (!url.isEmpty() && !url.equals(this.aspectAppliedUrl) && RopeIconCache.urlReady(url)) {
            this.aspectAppliedUrl = url;
            if (this.config.lockAspect) {
                final double aspect = RopeIconCache.pixelAspect(url);
                if (aspect > 0.0D && Double.isFinite(aspect)) {
                    this.config.iconHeight = clampSize(this.config.iconWidth / aspect);
                    rewrite(this.heightField, fmt(this.config.iconHeight));
                }
            }
        }

        // ① 颜色
        context.drawText(this.textRenderer, "颜色", left + 10, top + row(31,24), TEXT_GRAY, false);
        context.fill(left + 39, top + row(26,19), left + 57, top + row(44,37), LtedUi.ARGB_GRAY);
        context.fill(left + 40, top + row(27,20), left + 56, top + row(43,36), 0xFF000000 | this.config.color);
        context.drawText(this.textRenderer, String.format(Locale.ROOT, "#%06X", this.config.color & 0xFFFFFF),
                left + 64, top + row(31,24), TEXT_WHITE, false);

        context.fill(left + 10, top + row(52,42), left + W - 10, top + row(53,43), LtedUi.ARGB_GRAY);

        // ② 自定义图标
        context.drawText(this.textRenderer, "自定义图标", left + 10, top + row(59,45), TEXT_GRAY, false);
        final String source = RopeIconCache.sourceOf(this.config);
        final String iconName = source.isEmpty() ? "无（仅颜色带）" : RopeIconCache.displayName(source);
        final String trimmed = this.textRenderer.trimToWidth(iconName, 126);
        context.drawText(this.textRenderer, trimmed, left + 134, top + row(78,63),
                source.isEmpty() ? TEXT_GRAY : TEXT_WHITE, false);

        // ②b 网络 URL 图床
        context.drawText(this.textRenderer, "网络图床", left + 10, top + row(101,87), TEXT_GRAY, false);
        if (url.isEmpty()) {
            context.drawText(this.textRenderer, "可填 http(s) 图片链接（png / jpg / gif 含动图）",
                    left + 10, top + row(120,104), 0xFF777777, false);
        } else {
            final String status = RopeIconCache.statusText(url);
            final String shown = status.isEmpty() ? "尚未连接图床" : status;
            final int color = RopeIconCache.urlReady(url) ? TEXT_OK
                    : (shown.startsWith("连接失败") ? TEXT_WARN : TEXT_GRAY);
            context.drawText(this.textRenderer, this.textRenderer.trimToWidth(shown, W - 20),
                    left + 10, top + row(120,104), color, false);
        }

        // 宽 / 高 / 间距
        context.drawText(this.textRenderer, "宽", left + 10, top + row(142,123), TEXT_GRAY, false);
        context.drawText(this.textRenderer, "高", left + 88, top + row(142,123), TEXT_GRAY, false);
        context.drawText(this.textRenderer, "间距", left + 10, top + row(170,147), TEXT_GRAY, false);
        context.drawText(this.textRenderer, "格（两图标之间空白，0–50）", left + 100, top + row(170,147), TEXT_GRAY, false);

        context.fill(left + 10, top + row(192,164), left + W - 10, top + row(193,165), LtedUi.ARGB_GRAY);

        // ③ 下垂
        context.drawText(this.textRenderer, "下垂", left + 10, top + row(199,171), TEXT_GRAY, false);
        context.drawText(this.textRenderer, "格（0 = 无下垂，0–10）", left + 100, top + row(218,172), TEXT_GRAY, false);

        if (!this.hint.isEmpty()) {
            context.drawText(this.textRenderer, this.textRenderer.trimToWidth(this.hint, W - 20),
                    left + 10, top + row(240,190), TEXT_WARN, false);
        }

        super.render(context, mouseX, mouseY, delta);
    }

    /** ESC（{@code Screen.keyPressed} → 这里）= 原来「完成」：夹紧并保存配置再关。 */
    @Override
    public void close() {
        clampAndRewrite();
        this.config.clamp();
        RopeConfigClient.save(this.config);
        super.close();
    }

    /** 「取消」：不保存直接关。 */
    private void cancelAndClose() {
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
