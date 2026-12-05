package dev.js.mtrheadlight.region.hk;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.compat.Buttons;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

public final class MosaicScreen extends Screen {
   private static final int GRID = 8;
   private static final String[] FACE_NAMES = new String[]{"\u5317", "\u5357", "\u4e1c", "\u897f", "\u4e0a", "\u4e0b"};
   private static final String[] TOOL_SHORT = new String[]{"\u5237", "\u9009", "\u6876"};
   private static final int TOOL_BRUSH = 0;
   private static final int TOOL_SELECT = 1;
   private static final int TOOL_BUCKET = 2;
   private final BlockPos pos;
   private final int[] colors;
   private final int[] original;
   private int face = 4;
   private int tool = 0;
   private int currentColor = 14277081;
   private boolean eraser = false;
   private int selX0 = -1;
   private int selY0 = -1;
   private int selX1 = -1;
   private int selY1 = -1;
   private final List<Button> faceButtons = new ArrayList();
   private final List<Button> toolButtons = new ArrayList();
   private final List<Button> cellButtons = new ArrayList();
   private Button colorButton;
   private Button eraserButton;

   public MosaicScreen(BlockPos pos, int[] colors) {
      super(new TextComponent("\u9a6c\u8d5b\u514b\u74f7\u7816\u67d3\u8272"));
      this.pos = pos;
      this.colors = (int[])colors.clone();
      this.original = (int[])colors.clone();
   }

   protected void init() {
      int cell = Math.max(14, Math.min(34, (int)(Math.min((float)this.width * 0.62F, (float)this.height * 0.62F) / 8.0F)));
      int canvas = cell * 8;
      int faceW = 38;
      int faceH = 18;
      int sideW = 86;
      int toolsH = 18;
      int bottomH = 18;
      int panelW = 86 + canvas;
      int panelH = 24 + canvas + 8 + 18;
      int left = this.width / 2 - panelW / 2;
      int top = this.height / 2 - panelH / 2;
      int gridX = left + 86;
      int gridY = top + 18 + 6;
      this.faceButtons.clear();

      for(int i = 0; i < 6; ++i) {
         int faceIndex = i;
         Button button = Buttons.builder(new TextComponent(FACE_NAMES[i]), (b) -> {
            this.face = faceIndex;
            this.selX0 = this.selY0 = this.selX1 = this.selY1 = -1;
            this.refresh();
         }).dimensions(left + i % 2 * 40, top + i / 2 * 20, 38, 18).build();
         this.faceButtons.add(button);
         this.addRenderableWidget(button);
      }

      String[] toolNames = TOOL_SHORT;
      this.toolButtons.clear();
      int unit = (canvas - 18) / 6;

      for(int i = 0; i < 3; ++i) {
         int toolIndex = i;
         Button button = Buttons.builder(new TextComponent(toolNames[i]), (b) -> {
            this.tool = toolIndex;
            this.refresh();
         }).dimensions(gridX + i * (unit + 3), top, unit, 18).build();
         this.toolButtons.add(button);
         this.addRenderableWidget(button);
      }

      this.eraserButton = Buttons.builder(new TextComponent("\u64e6"), (b) -> {
         this.eraser = !this.eraser;
         this.refresh();
      }).dimensions(gridX + 3 * (unit + 3), top, unit, 18).build();
      this.addRenderableWidget(this.eraserButton);
      this.colorButton = Buttons.builder(new TextComponent("\u8272"), (b) -> this.minecraft.setScreen(new ColorPickerScreen(this, "\u74f7\u7816\u989c\u8272", this.currentColor, (rgb) -> {
            this.currentColor = rgb & 16777215;
            this.minecraft.setScreen(this);
         }))).dimensions(gridX + 4 * (unit + 3), top, unit * 2 + 3, 18).build();
      this.addRenderableWidget(this.colorButton);
      int bottomY = gridY + canvas + 8;
      int bottomW = (canvas - 9) / 4;
      this.addRenderableWidget(Buttons.builder(new TextComponent("\u590d\u5236"), (b) -> {
         int[] data = new int[64];
         System.arraycopy(this.colors, this.face * 8 * 8, data, 0, data.length);
         MosaicClipboard.setFace(data);
         if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
         }

      }).dimensions(gridX, bottomY, bottomW, 18).build());
      this.addRenderableWidget(Buttons.builder(new TextComponent("\u7c98\u8d34"), (b) -> {
         int[] data = MosaicClipboard.faceData();
         if (data != null && data.length == 64) {
            System.arraycopy(data, 0, this.colors, this.face * 8 * 8, data.length);
         }

      }).dimensions(gridX + bottomW + 3, bottomY, bottomW, 18).build());
      this.addRenderableWidget(Buttons.builder(new TextComponent("\u786e\u8ba4"), (b) -> this.confirm()).dimensions(gridX + 2 * (bottomW + 3), bottomY, bottomW, 18).build());
      this.addRenderableWidget(Buttons.builder(new TextComponent("\u53d6\u6d88"), (b) -> this.onClose()).dimensions(gridX + 3 * (bottomW + 3), bottomY, bottomW, 18).build());
      this.cellButtons.clear();

      for(int row = 0; row < 8; ++row) {
         for(int col = 0; col < 8; ++col) {
            int c = col;
            int r = row;
            Button cellButton = Buttons.builder(new TextComponent(""), (b) -> this.onCell(c, r)).dimensions(gridX + col * cell, gridY + row * cell, cell - 1, cell - 1).build();
            this.cellButtons.add(cellButton);
            this.addRenderableWidget(cellButton);
         }
      }

      this.refresh();
   }

   private void onCell(int col, int row) {
      if (this.tool == 0) {
         this.paint(col, row, this.currentColor);
      } else if (this.tool == 1) {
         this.selX0 = this.selX1 = col;
         this.selY0 = this.selY1 = row;
      } else {
         this.fill();
      }

   }

   private void refresh() {
      for(int i = 0; i < this.faceButtons.size(); ++i) {
         ((Button)this.faceButtons.get(i)).setMessage(new TextComponent((this.face == i ? "\u25b6 " : "") + FACE_NAMES[i]));
      }

      String[] toolNames = TOOL_SHORT;

      for(int i = 0; i < this.toolButtons.size(); ++i) {
         ((Button)this.toolButtons.get(i)).setMessage(new TextComponent((this.tool == i ? "\u25b6 " : "") + toolNames[i]));
      }

      if (this.colorButton != null) {
         this.colorButton.setMessage(new TextComponent(this.colorButton.getWidth() >= 44 ? String.format("#%06X", this.currentColor) : "\u8272"));
      }

      if (this.eraserButton != null) {
         this.eraserButton.setMessage(new TextComponent(this.eraser ? "\u25b6\u64e6" : "\u64e6"));
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      fill(matrices, 0, 0, this.width, this.height, -2012213232);
      if (!this.cellButtons.isEmpty()) {
         this.centeredShadow(matrices, this.title, this.width / 2, this.faceButtons.isEmpty() ? 10 : ((Button)this.faceButtons.get(0)).y - 18, 16777215);
      }

      super.render(matrices, mouseX, mouseY, delta);

      for(int i = 0; i < this.cellButtons.size(); ++i) {
         int col = i % 8;
         int row = i / 8;
         int rgb = this.colors[this.indexOf(col, row)];
         Button cell = (Button)this.cellButtons.get(i);
         fill(matrices, cell.x, cell.y, cell.x + cell.getWidth(), cell.y + cell.getHeight(), rgb == 0 ? -3158065 : -16777216 | rgb);
         if (this.inSelection(col, row)) {
            drawBorder(matrices, cell.x, cell.y, cell.getWidth(), cell.getHeight(), -10929);
         } else if (mouseX >= cell.x && mouseX < cell.x + cell.getWidth() && mouseY >= cell.y && mouseY < cell.y + cell.getHeight()) {
            drawBorder(matrices, cell.x, cell.y, cell.getWidth(), cell.getHeight(), -1);
         }
      }

   }

   private boolean inSelection(int col, int row) {
      if (this.selX0 < 0) {
         return false;
      } else {
         int minX = Math.min(this.selX0, this.selX1);
         int maxX = Math.max(this.selX0, this.selX1);
         int minY = Math.min(this.selY0, this.selY1);
         int maxY = Math.max(this.selY0, this.selY1);
         return col >= minX && col <= maxX && row >= minY && row <= maxY;
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
      if (this.tool == 1 || this.tool == 0) {
         for(int i = 0; i < this.cellButtons.size(); ++i) {
            Button cell = (Button)this.cellButtons.get(i);
            if (mouseX >= (double)cell.x && mouseX < (double)(cell.x + cell.getWidth()) && mouseY >= (double)cell.y && mouseY < (double)(cell.y + cell.getHeight())) {
               int col = i % 8;
               int row = i / 8;
               if (this.tool == 0) {
                  this.paint(col, row, this.currentColor);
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

   private void paint(int col, int row, int rgb) {
      this.colors[this.indexOf(col, row)] = this.eraser ? 0 : rgb & 16777215;
   }

   private int indexOf(int col, int row) {
      int modelRow = this.face < 4 ? 7 - row : row;
      return this.face * 8 * 8 + modelRow * 8 + col;
   }

   private void fill() {
      int minX;
      int maxX;
      int minY;
      int maxY;
      if (this.selX0 >= 0) {
         minX = Math.min(this.selX0, this.selX1);
         maxX = Math.max(this.selX0, this.selX1);
         minY = Math.min(this.selY0, this.selY1);
         maxY = Math.max(this.selY0, this.selY1);
      } else {
         minX = 0;
         maxX = 7;
         minY = 0;
         maxY = 7;
      }

      for(int r = minY; r <= maxY; ++r) {
         for(int c = minX; c <= maxX; ++c) {
            this.paint(c, r, this.currentColor);
         }
      }

   }

   private void confirm() {
      Map<Integer, Integer> changed = new LinkedHashMap();

      for(int i = 0; i < this.colors.length; ++i) {
         if (this.colors[i] != this.original[i]) {
            changed.put(i, this.colors[i]);
         }
      }

      if (!changed.isEmpty()) {
         FriendlyByteBuf buf = Net.buf();
         buf.writeBlockPos(this.pos);
         buf.writeVarInt(changed.size());

         for(Entry<Integer, Integer> entry : changed.entrySet()) {
            buf.writeVarInt(entry.getKey());
            buf.writeInt(entry.getValue());
         }

         Net.sendToServer(MosaicNet.CHANNEL_SAVE, buf);
      }

      this.onClose();
   }

   public boolean isPauseScreen() {
      return false;
   }

   private static void drawBorder(PoseStack matrices, int x, int y, int w, int h, int color) {
      fill(matrices, x, y, x + w, y + 1, color);
      fill(matrices, x, y + h - 1, x + w, y + h, color);
      fill(matrices, x, y, x + 1, y + h, color);
      fill(matrices, x + w - 1, y, x + w, y + h, color);
   }

   private void centeredShadow(PoseStack matrices, Component text, int cx, int y, int color) {
      drawString(matrices, this.font, text, cx - this.font.width(text) / 2, y, color);
   }
}
