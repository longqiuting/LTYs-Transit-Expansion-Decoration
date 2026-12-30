// LTED 仪表板 →「资料取阅栏」的全局文案编辑界面；刷子右键取阅栏时也用它改单块文案。
package dev.js.mtrheadlight.decor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import dev.js.mtrheadlight.dashboard.DashboardSettings;
import dev.js.mtrheadlight.ui.LtedUi;
import dev.js.mtrheadlight.xiamen.access.InformationAccessNet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * 「资料取阅栏·资料编辑」：一个支持多行 / 长文本的大文本框。两种用法共用同一套界面：
 * <ul>
 *   <li><b>全局模式</b>（仪表板「通用设备 → 资料取阅栏」进来，{@code returnTo != null}）：保存后把文案
 *       写回全局配置「厦门地铁资料取阅栏资料内容」（{@link DashboardSettings#setAccessContent(String)}）；</li>
 *   <li><b>单块模式</b>（刷子右键取阅栏，构造器传 {@code BlockPos}）：保存后发 C2S 包
 *       （{@link InformationAccessNet}）写进这一块自己的方块实体 NBT，服务端权威并同步客户端；
 *       关掉后直接回到游戏。</li>
 * </ul>
 *
 * <h2>为什么自己画文本框</h2>
 * <p>原版 {@code TextFieldWidget} 是单行输入框（只能左右滚动），装不下带换行的整段文案。
 * 所以文本框自己画、自己收键盘：
 * <ul>
 *   <li>输入：普通字符、回车换行、Backspace / Delete、方向键（上下按列移动）、Home / End、
 *       Ctrl+V 粘贴（粘贴内容会去掉除换行外的控制字符，并截到
 *       {@link DashboardSettings#MAX_ACCESS_TEXT} 字以内）；</li>
 *   <li>鼠标：点文本框定位光标，滚轮上下翻（行数超出框高时），点「保存」/「取消」照常走按钮；</li>
 *   <li>ESC = 保存并返回（与售票机配置面板一致）；「取消」不保存直接返回。</li>
 * </ul>
 *
 * <h2>输入法模组兼容（为什么还要挂一个看不见的 {@link TextFieldWidget}）</h2>
 * <p>以前点文本框时会把原生焦点清成 {@code null}（{@code setFocused(null)}）。游戏里的输入法模组
 * （IMBlocker 等）是看「当前屏幕的焦点元素是不是 {@code TextFieldWidget}」来决定要不要激活系统
 * 输入法 / 是否转发中文候选的 —— 焦点为空就当成「这里不能打字」，把输入法锁掉，中文一个字也进不来。
 * 现在照售票机 / 时钟等能正常输中文的界面：给屏幕挂一个真正的 {@link TextFieldWidget} 当焦点锚点
 * （{@link InputAnchor}，不绘制、鼠标和键盘仍由本屏统一处理），编辑时始终让它持有焦点
 * （{@code setFocused(anchor)}），于是输入法模组认出这是文本输入，中文 / 选字都正常。
 *
 * <p>自己不存任何配置：构造时拿当前文案，保存时通过回调 / 网络包交出去。
 */
public final class InformationAccessConfigScreen extends Screen {

    /** 文本框行高（px）。 */
    private static final int LINE_H = 10;

    private final Screen returnTo;
    private final Consumer<String> onSave;
    /** 非空 = 单块模式（刷子右键这一块）：保存发给服务端写进这一格的方块实体。 */
    private final BlockPos blockPos;

    /** 焦点锚点：一个真正的 {@link TextFieldWidget}，让输入法模组认出这里是文本输入（见类注释）。 */
    private InputAnchor inputField;

    private String text;
    private int cursor;
    private int scrollLine;
    private boolean editing = true;
    private boolean closed;

    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int boxX;
    private int boxY;
    private int boxW;
    private int boxH;

    /** 折行后的视觉行：{@code [start, end)} 是 {@link #text} 的下标区间。 */
    private record Line(int start, int end, String text) {
    }

    private final List<Line> lines = new ArrayList<>();

    /**
     * 全局模式（仪表板用）。
     *
     * @param returnTo 关闭后回到哪个界面（仪表板）
     * @param initial  当前已保存的文案
     * @param onSave   点「保存」（或 ESC）时回调，参数是编辑后的整段文本
     */
    public InformationAccessConfigScreen(final Screen returnTo, final String initial,
                                         final Consumer<String> onSave) {
        this(returnTo, null, initial, onSave);
    }

    /**
     * 单块模式（刷子右键取阅栏，服务端 {@link InformationAccessNet} 的 OPEN 包叫开）。
     * 保存后发 C2S 包给服务端写进这一块的方块实体 NBT，然后回到游戏。
     *
     * @param pos     刷子点中的那一格（统一用下半格坐标，与服务端校验一致）
     * @param initial 这一块当前保存的文案（没配过是空串）
     */
    public InformationAccessConfigScreen(final BlockPos pos, final String initial) {
        this(null, pos, initial, null);
    }

    private InformationAccessConfigScreen(final Screen returnTo, final BlockPos blockPos,
                                          final String initial, final Consumer<String> onSave) {
        super(Text.translatable(blockPos == null
                ? "screen.mtrlte.information_access.title"
                : "screen.mtrlte.information_access.block_title"));
        this.returnTo = returnTo;
        this.onSave = onSave;
        this.blockPos = blockPos;
        final String value = DashboardSettings.clampAccessText(initial);
        this.text = value;
        this.cursor = value.length();
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        this.panelW = Math.max(200, Math.min(420, this.width - 24));
        this.panelH = Math.max(150, Math.min(260, this.height - 24));
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;
        this.boxX = this.panelX + 10;
        this.boxW = this.panelW - 20;
        this.boxY = this.panelY + 40;
        this.boxH = Math.max(LINE_H * 4 + 8, this.panelH - 40 - 32);

        // 输入法锚点：真正的 TextFieldWidget（不绘制；文本 / 光标仍由本屏自己画、自己管）。
        // 必须 addDrawableChild 进 children，输入法模组看 getFocused() 才认得出这是文本输入。
        this.inputField = new InputAnchor(this.textRenderer, this.boxX, this.boxY, this.boxW, this.boxH,
                Text.translatable("screen.mtrlte.information_access.label"));
        this.inputField.setMaxLength(DashboardSettings.MAX_ACCESS_TEXT);
        this.addDrawableChild(this.inputField);

        final int btnW = Math.max(56, Math.min(84, (this.panelW - 32) / 3));
        final int btnH = 18;
        final int gap = 6;
        final int by = this.panelY + this.panelH - 25;
        final int bx = this.panelX + this.panelW - 10 - btnW * 2 - gap;
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("btn.save"), b -> this.saveAndClose())
                .dimensions(bx, by, btnW, btnH).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("btn.cancel"), b -> this.cancelAndClose())
                .dimensions(bx + btnW + gap, by, btnW, btnH).build());

        this.rebuildLines();
        this.cursor = Math.max(0, Math.min(this.cursor, this.text.length()));
        this.ensureCursorVisible();
        // 打开就处于「正在编辑」状态（和以前一样光标在末尾）；把焦点给锚点，输入法模组才会激活。
        if (this.editing) {
            this.setFocused(this.inputField);
        }
    }

    // ------------------------------------------------------------------ 折行 / 光标

    /** 按文本框宽度重新折行（每个视觉行记住在原文里的下标区间）。 */
    private void rebuildLines() {
        this.lines.clear();
        final int maxWidth = Math.max(20, this.boxW - 10);
        int i = 0;
        while (i < this.text.length()) {
            final int nl = this.text.indexOf('\n', i);
            final int lineEnd = nl < 0 ? this.text.length() : nl;
            this.wrapInto(i, lineEnd, maxWidth);
            i = lineEnd + 1;
        }
        if (this.text.isEmpty()) {
            this.lines.add(new Line(0, 0, ""));
        } else if (this.text.endsWith("\n")) {
            this.lines.add(new Line(this.text.length(), this.text.length(), ""));
        }
    }

    /** 把原文 {@code [start, end)} 这一段按像素宽度折成若干视觉行。 */
    private void wrapInto(final int start, final int end, final int maxWidth) {
        if (end <= start) {
            this.lines.add(new Line(start, start, ""));
            return;
        }
        int segStart = start;
        int i = start;
        while (i < end) {
            final int codePoint = this.text.codePointAt(i);
            final int next = i + Character.charCount(codePoint);
            final int width = this.textRenderer.getWidth(this.text.substring(segStart, next));
            if (width > maxWidth && i > segStart) {
                this.lines.add(new Line(segStart, i, this.text.substring(segStart, i)));
                segStart = i;
                continue;
            }
            i = next;
        }
        this.lines.add(new Line(segStart, end, this.text.substring(segStart, end)));
    }

    /**
     * 光标在第几个视觉行（光标在行尾时仍算该行；<b>软折行边界归下一行开头</b>）。
     *
     * <p>软折行时上一行的 {@code end} 等于下一行的 {@code start}（中间没有换行符），光标落在这个
     * 下标上时，画出来在下一行行首。以前用 {@code cursor <= line.end()} 会把这种边界归到上一行
     * 末尾，导致点第二视觉行首 / 上下键 / Home / End 统统错一行。现在只有「软折行边界」才跳到
     * 下一行；硬换行（下一行 start 隔着 {@code '\n'}，比上一行 end 大）与文末（没有下一行）仍归
     * 上一行。
     */
    private int lineIndexOfCursor() {
        for (int i = 0; i < this.lines.size(); i++) {
            final Line line = this.lines.get(i);
            if (this.cursor < line.end()) {
                return i;
            }
            if (this.cursor == line.end()) {
                final boolean softWrap = i + 1 < this.lines.size()
                        && this.lines.get(i + 1).start() == line.end();
                if (softWrap) {
                    continue;
                }
                return i;
            }
        }
        return Math.max(0, this.lines.size() - 1);
    }

    private int visibleLines() {
        return Math.max(1, (this.boxH - 8) / LINE_H);
    }

    private void ensureCursorVisible() {
        if (this.lines.isEmpty()) {
            return;
        }
        final int idx = this.lineIndexOfCursor();
        final int visible = this.visibleLines();
        if (idx < this.scrollLine) {
            this.scrollLine = idx;
        } else if (idx >= this.scrollLine + visible) {
            this.scrollLine = idx - visible + 1;
        }
        final int maxScroll = Math.max(0, this.lines.size() - visible);
        this.scrollLine = Math.max(0, Math.min(maxScroll, this.scrollLine));
    }

    /** 把光标挪到同一行里横向最接近 {@code mouseX} 的那个字符边界。 */
    private int cursorAt(final double mouseX, final double mouseY) {
        if (this.lines.isEmpty()) {
            return 0;
        }
        final int row = (int) Math.floor((mouseY - (this.boxY + 4)) / LINE_H);
        final int idx = Math.max(0, Math.min(this.lines.size() - 1, this.scrollLine + row));
        final Line line = this.lines.get(idx);
        int best = line.start();
        int bestDist = Integer.MAX_VALUE;
        int p = line.start();
        while (true) {
            final int x = this.boxX + 4 + this.textRenderer.getWidth(this.text.substring(line.start(), p));
            final int dist = (int) Math.abs(mouseX - x);
            if (dist < bestDist) {
                bestDist = dist;
                best = p;
            }
            if (p >= line.end()) {
                break;
            }
            p += Character.charCount(this.text.codePointAt(p));
        }
        return best;
    }

    /** 同一行里横向位置最接近 {@code columnX} 的字符边界（上下方向键 / Home / End 用）。 */
    private int columnAt(final Line line, final int columnX) {
        int best = line.start();
        int bestDist = Integer.MAX_VALUE;
        int p = line.start();
        while (true) {
            final int x = this.textRenderer.getWidth(this.text.substring(line.start(), p));
            final int dist = Math.abs(columnX - x);
            if (dist < bestDist) {
                bestDist = dist;
                best = p;
            }
            if (p >= line.end()) {
                break;
            }
            p += Character.charCount(this.text.codePointAt(p));
        }
        return best;
    }

    // ------------------------------------------------------------------ 编辑操作

    private void insert(final String raw) {
        if (raw == null || raw.isEmpty()) {
            return;
        }
        final StringBuilder clean = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\r') {
                // \r\n → \n；落单的 \r 也是换行
                if (i + 1 < raw.length() && raw.charAt(i + 1) == '\n') {
                    continue;
                }
                c = '\n';
            } else if (c == '\t') {
                c = ' ';
            } else if (c != '\n' && (Character.isISOControl(c) || c == 167)) {
                continue;
            }
            clean.append(c);
        }
        if (clean.length() == 0) {
            return;
        }
        final int room = DashboardSettings.MAX_ACCESS_TEXT - this.text.length();
        if (room <= 0) {
            return;
        }
        String add = clean.length() > room ? clean.substring(0, room) : clean.toString();
        if (!add.isEmpty() && Character.isHighSurrogate(add.charAt(add.length() - 1))) {
            add = add.substring(0, add.length() - 1);
        }
        if (add.isEmpty()) {
            return;
        }
        this.text = this.text.substring(0, this.cursor) + add + this.text.substring(this.cursor);
        this.cursor += add.length();
        this.rebuildLines();
        this.ensureCursorVisible();
    }

    private void backspace() {
        if (this.cursor <= 0) {
            return;
        }
        int prev = this.cursor - 1;
        if (prev > 0 && Character.isLowSurrogate(this.text.charAt(prev))
                && Character.isHighSurrogate(this.text.charAt(prev - 1))) {
            prev--;
        }
        this.text = this.text.substring(0, prev) + this.text.substring(this.cursor);
        this.cursor = prev;
        this.rebuildLines();
        this.ensureCursorVisible();
    }

    private void deleteForward() {
        if (this.cursor >= this.text.length()) {
            return;
        }
        int next = this.cursor + Character.charCount(this.text.codePointAt(this.cursor));
        this.text = this.text.substring(0, this.cursor) + this.text.substring(next);
        this.rebuildLines();
        this.ensureCursorVisible();
    }

    private void moveVertical(final int delta) {
        if (this.lines.isEmpty()) {
            return;
        }
        final int idx = this.lineIndexOfCursor();
        final int target = idx + delta;
        if (target < 0 || target >= this.lines.size()) {
            return;
        }
        final Line current = this.lines.get(idx);
        final int columnX = this.textRenderer.getWidth(
                this.text.substring(current.start(), Math.min(this.cursor, current.end())));
        this.cursor = this.columnAt(this.lines.get(target), columnX);
        this.ensureCursorVisible();
    }

    private void moveHorizontal(final int delta) {
        int next = this.cursor;
        if (delta < 0) {
            if (next > 0) {
                next--;
                if (next > 0 && Character.isLowSurrogate(this.text.charAt(next))
                        && Character.isHighSurrogate(this.text.charAt(next - 1))) {
                    next--;
                }
            }
        } else if (delta > 0 && next < this.text.length()) {
            next += Character.charCount(this.text.codePointAt(next));
        }
        this.cursor = Math.max(0, Math.min(this.text.length(), next));
        this.ensureCursorVisible();
    }

    private boolean handleEditorKey(final int keyCode, final int modifiers) {
        final boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        switch (keyCode) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                this.backspace();
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                this.deleteForward();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                this.insert("\n");
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                this.moveHorizontal(-1);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                this.moveHorizontal(1);
                return true;
            }
            case GLFW.GLFW_KEY_UP -> {
                this.moveVertical(-1);
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                this.moveVertical(1);
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                if (!this.lines.isEmpty()) {
                    this.cursor = this.lines.get(this.lineIndexOfCursor()).start();
                    this.ensureCursorVisible();
                }
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                if (!this.lines.isEmpty()) {
                    this.cursor = this.lines.get(this.lineIndexOfCursor()).end();
                    this.ensureCursorVisible();
                }
                return true;
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl) {
                    final MinecraftClient client = MinecraftClient.getInstance();
                    if (client != null && client.keyboard != null) {
                        this.insert(client.keyboard.getClipboard());
                    }
                    return true;
                }
                return false;
            }
            case GLFW.GLFW_KEY_TAB -> {
                // 编辑中按 Tab 不切到按钮（避免焦点跑到「保存」上被空格误触发）
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean insideBox(final double mouseX, final double mouseY) {
        return mouseX >= this.boxX && mouseX < this.boxX + this.boxW
                && mouseY >= this.boxY && mouseY < this.boxY + this.boxH;
    }

    // ------------------------------------------------------------------ 输入事件

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.saveAndClose();
            return true;
        }
        if (this.editing && this.handleEditorKey(keyCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(final char chr, final int modifiers) {
        if (this.handleTypedChar(chr)) {
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    /** 输入法 / 键盘送来的一个字符：正在编辑就插到光标处（锚点控件也走这里）。 */
    private boolean handleTypedChar(final char chr) {
        if (this.editing && !Character.isISOControl(chr) && chr != 167) {
            this.insert(String.valueOf(chr));
            return true;
        }
        return false;
    }

    /**
     * 原版给「整段插入」留的口子（原版只有书页编辑等少数屏幕覆写；屏幕基类这里是空实现）。
     * 有的输入法 / 宏模组会用 {@code Screen.insertText} 一次送进选好的整段中文，这里接住插到光标处。
     */
    @Override
    protected void insertText(final String text, final boolean override) {
        if (this.editing && text != null && !text.isEmpty()) {
            this.insert(text);
        }
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == 0 && this.insideBox(mouseX, mouseY)) {
            // 自己管文本光标，但焦点必须留在真正的 TextFieldWidget（输入法锚点）上：
            // 清成 null 会被输入法模组当成「不是输入框」而锁掉中文输入。
            this.editing = true;
            if (this.inputField != null) {
                this.setFocused(this.inputField);
            }
            this.cursor = this.cursorAt(mouseX, mouseY);
            this.ensureCursorVisible();
            return true;
        }
        this.editing = false;
        if (this.inputField != null && this.getFocused() == this.inputField) {
            this.setFocused(null);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double amount) {
        if (this.insideBox(mouseX, mouseY)) {
            final int maxScroll = Math.max(0, this.lines.size() - this.visibleLines());
            this.scrollLine = Math.max(0, Math.min(maxScroll,
                    this.scrollLine - (int) Math.signum(amount) * 3));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    // ------------------------------------------------------------------ 保存 / 取消

    /** 「保存」/ ESC：单块模式发给服务端、全局模式交回仪表板，然后回到上一级界面。 */
    private void saveAndClose() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        final String value = DashboardSettings.clampAccessText(this.text);
        if (this.blockPos != null) {
            try {
                if (ClientPlayNetworking.canSend(InformationAccessNet.ID)) {
                    ClientPlayNetworking.send(InformationAccessNet.ID,
                            InformationAccessNet.savePacket(this.blockPos, value));
                }
            } catch (final Throwable ignored) {
                // 发不出去就当没保存，界面照常关闭。
            }
        } else if (this.onSave != null) {
            this.onSave.accept(value);
        }
        this.back();
    }

    /** 「取消」：不改配置，直接回去。 */
    private void cancelAndClose() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        this.back();
    }

    private void back() {
        if (this.client != null) {
            this.client.setScreen(this.returnTo);
        } else {
            super.close();
        }
    }

    /** ESC 走的是 {@code close()}：和「保存」一样（与售票机配置面板一致）。 */
    @Override
    public void close() {
        this.saveAndClose();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ------------------------------------------------------------------ 绘制

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);
        LtedUi.panel(context, this.panelX, this.panelY, this.panelW, this.panelH);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2,
                this.panelY + 8, 0xFFFFFFFF);
        context.drawTextWithShadow(this.textRenderer,
                Text.translatable(this.blockPos == null
                        ? "screen.mtrlte.information_access.label"
                        : "screen.mtrlte.information_access.block_label"),
                this.panelX + 10, this.panelY + 26, 0xFFAAAAAA);

        // 文本框
        context.fill(this.boxX, this.boxY, this.boxX + this.boxW, this.boxY + this.boxH, 0xFF0A0A0A);
        context.drawBorder(this.boxX, this.boxY, this.boxW, this.boxH,
                this.editing ? 0xFF4DA6FF : 0xFF666666);

        context.enableScissor(this.boxX + 1, this.boxY + 1,
                this.boxX + this.boxW - 1, this.boxY + this.boxH - 1);
        for (int i = 0; i < this.lines.size(); i++) {
            final int row = i - this.scrollLine;
            if (row < 0) {
                continue;
            }
            final int y = this.boxY + 4 + row * LINE_H;
            if (y + LINE_H > this.boxY + this.boxH) {
                break;
            }
            context.drawText(this.textRenderer, this.lines.get(i).text(), this.boxX + 4, y,
                    0xFFE0E0E0, false);
        }
        if (this.editing && !this.lines.isEmpty()) {
            final int idx = this.lineIndexOfCursor();
            final int row = idx - this.scrollLine;
            final Line line = this.lines.get(idx);
            if (row >= 0 && row < this.visibleLines()) {
                final int y = this.boxY + 4 + row * LINE_H;
                final int prefixEnd = Math.max(line.start(), Math.min(this.cursor, line.end()));
                final int x = this.boxX + 4
                        + this.textRenderer.getWidth(this.text.substring(line.start(), prefixEnd));
                context.fill(x, y - 1, x + 1, y + 9, 0xFFFFFFFF);
            }
        }
        context.disableScissor();

        super.render(context, mouseX, mouseY, delta);
    }

    // ------------------------------------------------------------------ 输入法锚点

    /**
     * 给输入法模组看的焦点锚点：一个真正的原版 {@link TextFieldWidget}。
     *
     * <p>本屏的文本框是多行自绘的（{@link TextFieldWidget} 装不下换行），但输入法模组
     * （IMBlocker 等）判断「现在是不是在打字」看的是屏幕的焦点元素是不是 {@code TextFieldWidget}。
     * 这个控件什么都不画（{@link #renderButton} 空实现）、鼠标 / 键盘都仍由本屏统一处理
     * （{@link #mouseClicked} / {@link #keyPressed} 返回 false，不让它碰自己的内部缓冲），
     * 只负责在编辑时持有屏幕焦点（{@code setFocused(anchor)}），于是中文输入 / 输入法选字都能正常工作。
     */
    private final class InputAnchor extends TextFieldWidget {

        private InputAnchor(final TextRenderer textRenderer, final int x, final int y,
                            final int width, final int height, final Text message) {
            super(textRenderer, x, y, width, height, message);
        }

        /** 不绘制：文本框（底色 / 折行 / 光标）由屏幕的 render 自己画。 */
        @Override
        public void renderButton(final DrawContext context, final int mouseX, final int mouseY,
                                 final float delta) {
            // 故意留空。
        }

        /** 鼠标交给屏幕：点框定位光标、点按钮走按钮。 */
        @Override
        public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
            return false;
        }

        /** 键盘交给屏幕（屏幕的 keyPressed 已经先处理编辑键再 super）；别让控件改自己的内部缓冲。 */
        @Override
        public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers) {
            return false;
        }

        /** 字符走屏幕的编辑逻辑（正常情况下屏幕的 charTyped 已经先接住；这里是兜底）。 */
        @Override
        public boolean charTyped(final char chr, final int modifiers) {
            return InformationAccessConfigScreen.this.handleTypedChar(chr);
        }

        /** 有输入法模组直接往焦点控件里写整段文字时，也写进屏幕真正的多行缓冲。 */
        @Override
        public void write(final String text) {
            if (InformationAccessConfigScreen.this.editing) {
                InformationAccessConfigScreen.this.insert(text);
            }
        }
    }
}
