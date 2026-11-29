// 马赛克瓷砖染色面板：8×8 网格预览、笔刷/选区/油漆桶，确认才提交。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.ColorPickerScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 马赛克瓷砖的染色面板。
 *
 * <h2>为什么「只预览、确认才提交」</h2>
 * 颜色走原版 tint，是烘进区块网格的：每改一格就要重建一次区块网格。拖动涂抹时如果每格都提交，
 * 一秒能重建几十次，必卡。所以面板里所有改动只写本地数组、立刻重绘网格预览，点「确认」才
 * 把所有改动<b>合并成一个包</b>发出去 —— 一次交互只重建一次网格。
 *
 * <h2>工具</h2>
 * <ul>
 *   <li><b>笔刷</b>：点/拖，单格上色；</li>
 *   <li><b>选区</b>：框出一块矩形，配合油漆桶批量填；</li>
 *   <li><b>油漆桶</b>：有选区填选区，没选区填整个面。</li>
 * </ul>
 */
public final class MosaicScreen extends Screen {

    private static final int GRID = 8;
    private static final int CELL = 22;
    private static final String[] FACE_NAMES = {"北", "南", "东", "西", "上", "下"};

    private static final int TOOL_BRUSH = 0;
    private static final int TOOL_SELECT = 1;
    private static final int TOOL_BUCKET = 2;

    private final BlockPos pos;
    private final int[] colors;
    private final int[] original;

    private int face = 4; // 默认上面
    private int tool = TOOL_BRUSH;
    private int currentColor = 0xD9D9D9;
    private int selX0 = -1;
    private int selY0 = -1;
    private int selX1 = -1;
    private int selY1 = -1;

    private final List<ButtonWidget> faceButtons = new ArrayList<>();
    private final List<ButtonWidget> toolButtons = new ArrayList<>();
    private ButtonWidget colorButton;

    public MosaicScreen(final BlockPos pos, final int[] colors) {
        super(Text.literal("马赛克瓷砖染色"));
        this.pos = pos;
        this.colors = colors.clone();
        this.original = colors.clone();
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 170;
        final int top = this.height / 2 - 120;

        // 六个面的切换
        this.faceButtons.clear();
        for (int i = 0; i < 6; i++) {
            final int index = i;
            final ButtonWidget button = ButtonWidget.builder(Text.literal(FACE_NAMES[i]), b -> {
                this.face = index;
                this.selX0 = this.selY0 = this.selX1 = this.selY1 = -1;
                refresh();
            }).dimensions(left, top + i * 22, 56, 20).build();
            this.faceButtons.add(button);
            this.addDrawableChild(button);
        }

        // 工具
        final String[] toolNames = {"笔刷", "选区", "油漆桶"};
        this.toolButtons.clear();
        for (int i = 0; i < 3; i++) {
            final int index = i;
            final ButtonWidget button = ButtonWidget.builder(Text.literal(toolNames[i]), b -> {
                this.tool = index;
                refresh();
            }).dimensions(left + 64 + i * 58, top, 54, 20).build();
            this.toolButtons.add(button);
            this.addDrawableChild(button);
        }

        // 颜色入口（色板去掉，直接从取色面板选）
        this.colorButton = ButtonWidget.builder(Text.literal("颜色…"), b ->
                this.client.setScreen(new ColorPickerScreen(this, "瓷砖颜色", this.currentColor, rgb -> {
                    this.currentColor = rgb & 0xFFFFFF;
                    this.client.setScreen(this);
                }))).dimensions(left + 244, top, 90, 20).build();
        this.addDrawableChild(this.colorButton);

        // 复制 / 粘贴：做同一面反复用
        this.addDrawableChild(ButtonWidget.builder(Text.literal("复制本面"), b -> {
            final int[] data = new int[GRID * GRID];
            System.arraycopy(this.colors, this.face * GRID * GRID, data, 0, data.length);
            MosaicClipboard.setFace(data);
            this.client.player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
        }).dimensions(left + 64, top + 24, 62, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("粘贴本面"), b -> {
            final int[] data = MosaicClipboard.faceData();
            if (data != null) {
                System.arraycopy(data, 0, this.colors, this.face * GRID * GRID, data.length);
            }
        }).dimensions(left + 130, top + 24, 62, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("复制整块"), b -> {
            MosaicClipboard.setBlock(this.colors);
            this.client.player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
        }).dimensions(left + 196, top + 24, 62, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("粘贴整块"), b -> {
            final int[] data = MosaicClipboard.blockData();
            if (data != null) {
                System.arraycopy(data, 0, this.colors, 0, data.length);
            }
        }).dimensions(left + 262, top + 24, 62, 20).build());

        // 确认 / 取消
        this.addDrawableChild(ButtonWidget.builder(Text.literal("确认"), b -> this.confirm())
                .dimensions(left + 64, top + 8 * CELL + 58, 100, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("取消"), b -> this.close())
                .dimensions(left + 172, top + 8 * CELL + 34, 100, 20).build());

        refresh();
    }

    private void refresh() {
        for (int i = 0; i < this.faceButtons.size(); i++) {
            this.faceButtons.get(i).setMessage(Text.literal((this.face == i ? "▶ " : "") + FACE_NAMES[i]));
        }
        final String[] toolNames = {"笔刷", "选区", "油漆桶"};
        for (int i = 0; i < this.toolButtons.size(); i++) {
            this.toolButtons.get(i).setMessage(Text.literal((this.tool == i ? "▶ " : "") + toolNames[i]));
        }
        if (this.colorButton != null) {
            this.colorButton.setMessage(Text.literal(String.format("自定义 #%06X", this.currentColor)));
        }
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2,
                this.height / 2 - 136, 0xFFFFFF);

        final int left = this.width / 2 - 170;
        final int top = this.height / 2 - 120;
        final int gridX = left + 64;
        final int gridY = top + 54;

        // 8×8 网格：有颜色的画颜色，没染过的画贴图原色（浅灰）
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                final int index = this.face * GRID * GRID + row * GRID + col;
                final int rgb = this.colors[index];
                final int shade = rgb == 0 ? 0xFFCFCFCF : 0xFF000000 | rgb;
                final int x = gridX + col * CELL;
                final int y = gridY + row * CELL;
                context.fill(x, y, x + CELL - 1, y + CELL - 1, shade);
                if (inSelection(col, row)) {
                    context.drawBorder(x, y, CELL, CELL, 0xFFFFD54F);
                }
            }
        }
        context.drawBorder(gridX - 1, gridY - 1, GRID * CELL + 2, GRID * CELL + 2, 0xFF808080);

        super.render(context, mouseX, mouseY, delta);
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

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        final int[] cell = cellAt(mouseX, mouseY);
        if (cell != null) {
            if (this.tool == TOOL_BRUSH) {
                paint(cell[0], cell[1], this.currentColor);
            } else if (this.tool == TOOL_SELECT) {
                this.selX0 = this.selX1 = cell[0];
                this.selY0 = this.selY1 = cell[1];
            } else {
                fill(cell[0], cell[1]);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button,
                                final double dx, final double dy) {
        final int[] cell = cellAt(mouseX, mouseY);
        if (cell != null) {
            if (this.tool == TOOL_BRUSH) {
                paint(cell[0], cell[1], this.currentColor);
                return true;
            }
            if (this.tool == TOOL_SELECT) {
                this.selX1 = cell[0];
                this.selY1 = cell[1];
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    private int[] cellAt(final double mouseX, final double mouseY) {
        final int left = this.width / 2 - 170 + 64;
        final int top = this.height / 2 - 120 + 54;
        final int col = (int) ((mouseX - left) / CELL);
        final int row = (int) ((mouseY - top) / CELL);
        if (col < 0 || col >= GRID || row < 0 || row >= GRID) {
            return null;
        }
        return new int[]{col, row};
    }

    private void paint(final int col, final int row, final int rgb) {
        this.colors[this.face * GRID * GRID + row * GRID + col] = rgb & 0xFFFFFF;
    }

    /** 油漆桶：有选区填选区，没选区填整个面。 */
    private void fill(final int col, final int row) {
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
}
