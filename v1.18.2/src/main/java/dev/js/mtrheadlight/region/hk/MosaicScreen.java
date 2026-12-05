// 马赛克瓷砖染色面板：8×8 网格预览、笔刷/选区/油漆桶，确认才提交。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.compat.Buttons;

import dev.js.mtrheadlight.ColorPickerScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.text.LiteralText;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 马赛克瓷砖的染色面板。
 *
 * <h2>为什么每一格都是一个真正的按钮</h2>
 * 之前网格是自己画的矩形、命中判定另算一套坐标，最容易出现「看到的格子和点到的格子差一格」。
 * 现在 64 个格子都是 {@link ButtonWidget}：位置由控件自己持有，渲染时直接按
 * {@code getX()/getY()} 填色 —— 画在哪就点在哪，不存在第二套坐标。
 *
 * <h2>为什么「只预览、确认才提交」</h2>
 * 颜色走原版 tint，是烘进区块网格的；每改一格就重建一次会卡。这里只改本地数组，
 * 点「确认」才把改动合并成一个包发出去。
 */
public final class MosaicScreen extends Screen {

    private static final int GRID = 8;
    private static final String[] FACE_NAMES = {"北", "南", "东", "西", "上", "下"};
    /** 工具按钮的单字标签（画布要占 60% 以上宽度，工具行只留一字）。 */
    private static final String[] TOOL_SHORT = {"刷", "选", "桶"};

    private static final int TOOL_BRUSH = 0;
    private static final int TOOL_SELECT = 1;
    private static final int TOOL_BUCKET = 2;

    private final BlockPos pos;
    private final int[] colors;
    private final int[] original;

    private int face = 4;
    private int tool = TOOL_BRUSH;
    private int currentColor = 0xD9D9D9;
    /** 擦除模式：开着时笔刷/油漆桶都把格子恢复成「没染过」。 */
    private boolean eraser = false;
    private int selX0 = -1;
    private int selY0 = -1;
    private int selX1 = -1;
    private int selY1 = -1;

    private final List<ButtonWidget> faceButtons = new ArrayList<>();
    private final List<ButtonWidget> toolButtons = new ArrayList<>();
    private final List<ButtonWidget> cellButtons = new ArrayList<>();
    private ButtonWidget colorButton;
    private ButtonWidget eraserButton;

    public MosaicScreen(final BlockPos pos, final int[] colors) {
        super(new LiteralText("马赛克瓷砖染色"));
        this.pos = pos;
        this.colors = colors.clone();
        this.original = colors.clone();
    }

    @Override
    protected void init() {
        // 画布优先：格子边长按屏幕算，保证画布占界面 60% 以上（最小 14、最大 34 像素/格）。
        final int cell = Math.max(14, Math.min(34,
                (int) (Math.min(this.width * 0.62F, this.height * 0.62F) / GRID)));
        final int canvas = cell * GRID;

        // 左侧朝向列：2 列 × 3 行的小按钮（宽 38），只在画布左边占一条窄边。
        final int faceW = 38;
        final int faceH = 18;
        final int sideW = faceW * 2 + 2 + 8;

        final int toolsH = 18;
        final int bottomH = 18;
        final int panelW = sideW + canvas;
        final int panelH = toolsH + 6 + canvas + 8 + bottomH;
        final int left = this.width / 2 - panelW / 2;
        final int top = this.height / 2 - panelH / 2;

        final int gridX = left + sideW;
        final int gridY = top + toolsH + 6;

        // 六个面（左列，2 列 × 3 行）
        this.faceButtons.clear();
        for (int i = 0; i < 6; i++) {
            final int index = i;
            final ButtonWidget button = Buttons.builder(new LiteralText(FACE_NAMES[i]), b -> {
                this.face = index;
                this.selX0 = this.selY0 = this.selX1 = this.selY1 = -1;
                refresh();
            }).dimensions(left + (i % 2) * (faceW + 2), top + (i / 2) * (faceH + 2),
                    faceW, faceH).build();
            this.faceButtons.add(button);
            this.addDrawableChild(button);
        }

        // 工具行：画布正上方一行小按钮（单字标签，给画布让宽度）
        final String[] toolNames = TOOL_SHORT;
        this.toolButtons.clear();
        final int unit = (canvas - 6 * 3) / 6;
        for (int i = 0; i < 3; i++) {
            final int index = i;
            final ButtonWidget button = Buttons.builder(new LiteralText(toolNames[i]), b -> {
                this.tool = index;
                refresh();
            }).dimensions(gridX + i * (unit + 3), top, unit, toolsH).build();
            this.toolButtons.add(button);
            this.addDrawableChild(button);
        }

        // 擦除模式开关：开了之后笔刷和油漆桶都变成「擦掉」
        this.eraserButton = Buttons.builder(new LiteralText("擦"), b -> {
            this.eraser = !this.eraser;
            refresh();
        }).dimensions(gridX + 3 * (unit + 3), top, unit, toolsH).build();
        this.addDrawableChild(this.eraserButton);

        // 当前颜色：按钮本身就是色号（宽两格，放得下 #RRGGBB）
        this.colorButton = Buttons.builder(new LiteralText("色"), b ->
                this.client.setScreen(new ColorPickerScreen(this, "瓷砖颜色", this.currentColor, rgb -> {
                    this.currentColor = rgb & 0xFFFFFF;
                    this.client.setScreen(this);
                }))).dimensions(gridX + 4 * (unit + 3), top, unit * 2 + 3, toolsH).build();
        this.addDrawableChild(this.colorButton);

        // 复制 / 粘贴单面（整块复制走 ctrl+中键）与确认 / 取消：画布下面一行紧凑排开
        final int bottomY = gridY + canvas + 8;
        final int bottomW = (canvas - 3 * 3) / 4;
        this.addDrawableChild(Buttons.builder(new LiteralText("复制"), b -> {
            final int[] data = new int[GRID * GRID];
            System.arraycopy(this.colors, this.face * GRID * GRID, data, 0, data.length);
            MosaicClipboard.setFace(data);
            if (this.client != null && this.client.player != null) {
                this.client.player.sendMessage(new TranslatableText("message.mtrlte.mosaic.copied"), true);
            }
        }).dimensions(gridX, bottomY, bottomW, bottomH).build());
        this.addDrawableChild(Buttons.builder(new LiteralText("粘贴"), b -> {
            final int[] data = MosaicClipboard.faceData();
            if (data != null && data.length == GRID * GRID) {
                System.arraycopy(data, 0, this.colors, this.face * GRID * GRID, data.length);
            }
        }).dimensions(gridX + (bottomW + 3), bottomY, bottomW, bottomH).build());
        this.addDrawableChild(Buttons.builder(new LiteralText("确认"), b -> this.confirm())
                .dimensions(gridX + 2 * (bottomW + 3), bottomY, bottomW, bottomH).build());
        this.addDrawableChild(Buttons.builder(new LiteralText("取消"), b -> this.close())
                .dimensions(gridX + 3 * (bottomW + 3), bottomY, bottomW, bottomH).build());

        // 64 个格子：每个都是按钮，画在哪就点在哪
        this.cellButtons.clear();
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                final int c = col;
                final int r = row;
                final ButtonWidget cellButton = Buttons.builder(new LiteralText(""), b ->
                        onCell(c, r)).dimensions(gridX + col * cell, gridY + row * cell,
                        cell - 1, cell - 1).build();
                this.cellButtons.add(cellButton);
                this.addDrawableChild(cellButton);
            }
        }

        refresh();
    }

    /** 点格子：按当前工具处理（笔刷单格、选区起点、油漆桶填充）。 */
    private void onCell(final int col, final int row) {
        if (this.tool == TOOL_BRUSH) {
            paint(col, row, this.currentColor);
        } else if (this.tool == TOOL_SELECT) {
            this.selX0 = this.selX1 = col;
            this.selY0 = this.selY1 = row;
        } else {
            fill();
        }
    }

    private void refresh() {
        for (int i = 0; i < this.faceButtons.size(); i++) {
            this.faceButtons.get(i).setMessage(new LiteralText((this.face == i ? "▶ " : "") + FACE_NAMES[i]));
        }
        final String[] toolNames = TOOL_SHORT;
        for (int i = 0; i < this.toolButtons.size(); i++) {
            this.toolButtons.get(i).setMessage(new LiteralText((this.tool == i ? "▶ " : "") + toolNames[i]));
        }
        if (this.colorButton != null) {
            // 窄屏放不下 7 个字符的色号时退回「色」字，别把文字挤出按钮
            this.colorButton.setMessage(new LiteralText(this.colorButton.getWidth() >= 44
                    ? String.format("#%06X", this.currentColor) : "色"));
        }
        if (this.eraserButton != null) {
            this.eraserButton.setMessage(new LiteralText(this.eraser ? "▶擦" : "擦"));
        }
    }

    @Override
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        // 半透明底：不画原版那层不透明背景，机器与色块都还能看见。
        fill(matrices, 0, 0, this.width, this.height, 0x88101010);
        if (!this.cellButtons.isEmpty()) {
            centeredShadow(matrices, this.title, this.width / 2,
                    this.faceButtons.isEmpty() ? 10 : this.faceButtons.get(0).y - 18, 0xFFFFFF);
        }

        // 先画按钮（格子按钮本身就是命中区），再在上面填色 ——
        // 顺序反了的话色块会被按钮自带的贴图整块盖掉，界面里就一条颜色都看不见。
        super.render(matrices, mouseX, mouseY, delta);

        // 直接在格子按钮自己的位置上填色：和命中区完全一致
        for (int i = 0; i < this.cellButtons.size(); i++) {
            final int col = i % GRID;
            final int row = i / GRID;
            final int rgb = this.colors[indexOf(col, row)];
            final ButtonWidget cell = this.cellButtons.get(i);
            fill(matrices, cell.x, cell.y, cell.x + cell.getWidth(),
                    cell.y + cell.getHeight(), rgb == 0 ? 0xFFCFCFCF : 0xFF000000 | rgb);
            if (inSelection(col, row)) {
                drawBorder(matrices, cell.x, cell.y, cell.getWidth(), cell.getHeight(),
                        0xFFFFD54F);
            } else if (mouseX >= cell.x && mouseX < cell.x + cell.getWidth()
                    && mouseY >= cell.y && mouseY < cell.y + cell.getHeight()) {
                // 鼠标悬停的格子补一圈细边，代替被色块盖住的按钮高亮
                drawBorder(matrices, cell.x, cell.y, cell.getWidth(), cell.getHeight(),
                        0xFFFFFFFF);
            }
        }
    }

    private boolean inSelection(final int col, final int row) {
        if (this.selX0 < 0) {
            return false;
        }
        final int minX = Math.min(this.selX0, this.selX1);
        final int maxX = Math.max(this.selX0, this.selX1);
        final int minY = Math.min(this.selY0, this.selY1);
        final int maxY = Math.max(this.selY0, this.selY1);
        return col >= minX && col <= maxX && row >= minY && row <= maxY;
    }

    /** 拖动沿用「上一个格子 → 这个格子」的方式，避免按住时按钮吞掉拖动事件。 */
    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button,
                                final double dx, final double dy) {
        if (this.tool == TOOL_SELECT || this.tool == TOOL_BRUSH) {
            for (int i = 0; i < this.cellButtons.size(); i++) {
                final ButtonWidget cell = this.cellButtons.get(i);
                if (mouseX >= cell.x && mouseX < cell.x + cell.getWidth()
                        && mouseY >= cell.y && mouseY < cell.y + cell.getHeight()) {
                    final int col = i % GRID;
                    final int row = i / GRID;
                    if (this.tool == TOOL_BRUSH) {
                        paint(col, row, this.currentColor);
                    } else {
                        this.selX1 = col;
                        this.selY1 = row;
                    }
                    return true;
                }
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    private void paint(final int col, final int row, final int rgb) {
        this.colors[indexOf(col, row)] = this.eraser ? 0 : (rgb & 0xFFFFFF);
    }

    /**
     * 面板里看到的 (col,row) → 瓷砖颜色数组的下标。
     *
     * <p>四个侧面在模型里是「第 0 行贴 y=0」，世界渲染时贴图正着落上去 —— 方块最下面一行
     * 才是这个面的第 0 行。所以屏幕最下面一行要取第 0 行，否则侧面的预览和世界差一个新旧
     * （上下颠倒）。上/下两面的 row 走的是 z 轴，不翻。
     *
     * <p>画和点都走这一个函数，避免「看到的格子」和「点到的格子」再分家。
     */
    private int indexOf(final int col, final int row) {
        final int modelRow = this.face < 4 ? GRID - 1 - row : row;
        return this.face * GRID * GRID + modelRow * GRID + col;
    }

    /** 油漆桶：有选区填选区，没选区填整个面。 */
    private void fill() {
        final int minX;
        final int maxX;
        final int minY;
        final int maxY;
        if (this.selX0 >= 0) {
            minX = Math.min(this.selX0, this.selX1);
            maxX = Math.max(this.selX0, this.selX1);
            minY = Math.min(this.selY0, this.selY1);
            maxY = Math.max(this.selY0, this.selY1);
        } else {
            minX = 0;
            maxX = GRID - 1;
            minY = 0;
            maxY = GRID - 1;
        }
        for (int r = minY; r <= maxY; r++) {
            for (int c = minX; c <= maxX; c++) {
                paint(c, r, this.currentColor);
            }
        }
    }

    /** 只把改动过的瓷砖发回去：一次确认 = 一次区块网格重建。 */
    private void confirm() {
        final Map<Integer, Integer> changed = new LinkedHashMap<>();
        for (int i = 0; i < this.colors.length; i++) {
            if (this.colors[i] != this.original[i]) {
                changed.put(i, this.colors[i]);
            }
        }
        if (!changed.isEmpty()) {
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBlockPos(this.pos);
            buf.writeVarInt(changed.size());
            for (final Map.Entry<Integer, Integer> entry : changed.entrySet()) {
                buf.writeVarInt(entry.getKey());
                buf.writeInt(entry.getValue());
            }
            ClientPlayNetworking.send(MosaicNet.CHANNEL_SAVE, buf);
        }
        this.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** 1.19.4 的 drawBorder 在 1.18.2 没有：四边各画 1px。 */
    private static void drawBorder(final MatrixStack matrices, final int x, final int y,
                                   final int w, final int h, final int color) {
        fill(matrices, x, y, x + w, y + 1, color);
        fill(matrices, x, y + h - 1, x + w, y + h, color);
        fill(matrices, x, y, x + 1, y + h, color);
        fill(matrices, x + w - 1, y, x + w, y + h, color);
    }

    /** 1.18.2 的 drawCenteredTextWithShadow 只收 OrderedText：这里按 Text 自己居中。 */
    private void centeredShadow(final MatrixStack matrices, final Text text, final int cx,
                                final int y, final int color) {
        drawTextWithShadow(matrices, this.textRenderer, text,
                cx - this.textRenderer.getWidth(text) / 2, y, color);
    }
}
