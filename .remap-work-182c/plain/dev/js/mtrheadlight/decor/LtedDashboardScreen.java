package dev.js.mtrheadlight.decor;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.clock.ClockClient;
import dev.js.mtrheadlight.compat.Buttons;
import dev.js.mtrheadlight.xiamen.XiamenPanelCache;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenAdSetScreen;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenSettingsScreen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;

public final class LtedDashboardScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int ROW_H = 20;
   private static final int PITCH = 24;
   private static final int GAP = 8;
   private static final int RESET_W = 20;
   private static final int MIN_COLUMN = 176;
   private static final int MAX_COLUMN = 320;
   private static final int HEADER_H = 16;
   private static final int NOTE_H = 12;
   private static final int CONTENT_TOP = 46;
   private static final int FOOTER_H = 36;
   private final Screen parent;
   private int colX;
   private int colW;
   private int scroll;
   private int contentHeight;
   private int maxScroll;
   private int versionY;
   private final List<LtedDashboardScreen.Header> headers = new ArrayList();
   private final List<LtedDashboardScreen.Note> notes = new ArrayList();

   public LtedDashboardScreen(Screen parent) {
      super(tr("screen.mtrlte.lted_dashboard"));
      this.parent = parent;
   }

   private static MutableComponent tr(String key, Object... args) {
      return new TranslatableComponent(key, args);
   }

   public static void open() {
      openAsync((Consumer<String>)null);
   }

   public static void openAsync(Consumer<String> reporter) {
      Minecraft client = Minecraft.getInstance();
      Runnable task = () -> {
         String failure = null;

         try {
            Screen parent = client.screen;
            Screen screen = new LtedDashboardScreen(parent);
            client.setScreen(screen);
            if (client.screen != screen) {
               failure = "\u754c\u9762\u88ab\u7acb\u523b\u66ff\u6362\u6389\u4e86\uff08\u5f53\u524d\uff1a" + (client.screen == null ? "\u65e0\uff08\u6e38\u620f\u754c\u9762\uff09" : client.screen.getClass().getSimpleName()) + "\uff09";
            }
         } catch (Throwable var5) {
            LteLog.LOGGER.warn("[lte] could not open the LTED dashboard", var5);
            failure = summarize(var5);
         }

         if (failure != null) {
            LteLog.LOGGER.warn("[lte] LTED dashboard did not stay open: {}", failure);
         }

         if (reporter != null) {
            reporter.accept(failure);
         }

      };
      if (client.isSameThread()) {
         client.tell(task);
      } else {
         client.execute(task);
      }

   }

   private static String summarize(Throwable t) {
      Throwable root = t;

      for(int depth = 0; depth < 8 && root.getCause() != null && root.getCause() != root; ++depth) {
         root = root.getCause();
      }

      StringBuilder sb = new StringBuilder(t.getClass().getSimpleName());
      appendMessage(sb, t.getMessage());
      if (root != t) {
         sb.append(" \u2190 ").append(root.getClass().getSimpleName());
         appendMessage(sb, root.getMessage());
      }

      return sb.length() > 220 ? sb.substring(0, 217) + "\u2026" : sb.toString();
   }

   private static void appendMessage(StringBuilder sb, String raw) {
      if (raw != null) {
         String first = raw.split("\\R", 2)[0].trim();
         if (!first.isEmpty()) {
            sb.append(": ").append(first.length() > 160 ? first.substring(0, 157) + "\u2026" : first);
         }

      }
   }

   protected void init() {
      this.headers.clear();
      this.notes.clear();
      this.scroll = Math.max(0, Math.min(this.scroll, Math.max(0, this.maxScroll)));
      int maxCol = Math.max(176, this.width - 24);
      this.colW = Math.min(320, maxCol);
      this.colX = this.width / 2 - this.colW / 2;
      int viewBottom = this.height - 36;
      int y = 46 - this.scroll;
      y = this.header(y, "screen.mtrlte.lted.sec.display");
      y = this.actionRow(y, tr("screen.mtrlte.pids_xiamen"), (b) -> this.openPidsSettings());
      y = this.actionRow(y, tr("screen.mtrlte.pids_ad_set"), (b) -> this.openAdSet());
      y = this.note(y, "screen.mtrlte.lted.psd_lcd.none");
      y = this.header(y, "screen.mtrlte.lted.sec.clock");
      y = this.actionRow(y, tr("screen.mtrlte.clock.global"), (b) -> this.openClockGlobal());
      y = this.header(y, "screen.mtrlte.lted.sec.device");
      y = this.note(y, "screen.mtrlte.lted.device.none");
      y = this.header(y, "screen.mtrlte.lted.sec.other");
      y = this.toggleRow(y, "screen.mtrlte.lted.strip", (cfg) -> cfg.xiamenRouteStrip, (cfg, v) -> cfg.xiamenRouteStrip = v);
      y = this.toggleRow(y, "screen.mtrlte.lted.names_below", (cfg) -> cfg.routeStripNamesBelow, (cfg, v) -> cfg.routeStripNamesBelow = v);
      y = this.doorLightRow(y);
      y = this.toggleRow(y, "screen.mtrlte.lted.door_sound", (cfg) -> cfg.fangsuDoorSound, (cfg, v) -> cfg.fangsuDoorSound = v);
      this.contentHeight = y - (46 - this.scroll);
      this.versionY = y + 2;
      int footerY = this.height - 30;
      this.addRenderableWidget(Buttons.builder(tr("gui.done"), (b) -> this.onClose()).dimensions(this.colX, footerY, this.colW, 20).build());
      int visible = this.height - 36 - 46;
      this.maxScroll = Math.max(0, this.contentHeight + 16 - visible);
      if (this.scroll > this.maxScroll) {
         this.scroll = this.maxScroll;
      }

      if (this.scroll < 0) {
         this.scroll = 0;
      }

   }

   private int header(int yGuess, String key) {
      this.headers.add(new LtedDashboardScreen.Header(yGuess, key));
      return yGuess + 16;
   }

   private int note(int yGuess, String key) {
      this.notes.add(new LtedDashboardScreen.Note(yGuess, key));
      return yGuess + 12;
   }

   private boolean inView(int y) {
      return y + 20 > 46 && y < this.height - 36;
   }

   private int actionRow(int yGuess, Component label, OnPress action) {
      int w = this.colW - 20 - 8;
      if (this.inView(yGuess)) {
         this.addRenderableWidget(Buttons.builder(label, action).dimensions(this.colX, yGuess, w, 20).build());
      }

      return yGuess + 24;
   }

   private int toggleRow(int yGuess, String labelKey, Function<DecorConfig, Boolean> getter, LtedDashboardScreen.BoolSetter setter) {
      if (!this.inView(yGuess)) {
         return yGuess + 24;
      } else {
         int w = this.colW - 20 - 8;
         boolean[] value = new boolean[]{Boolean.TRUE.equals(getter.apply(DecorConfig.get()))};
         Button[] holder = new Button[]{(Button)this.addRenderableWidget(Buttons.builder(toggleLabel(labelKey, value[0]), (b) -> {
            value[0] = !value[0];
            setter.set(DecorConfig.get(), value[0]);
            saveDecor();
            b.setMessage(toggleLabel(labelKey, value[0]));
         }).dimensions(this.colX, yGuess, w, 20).build())};
         this.addRenderableWidget(Buttons.builder(tr("btn.resetOne"), (b) -> {
            DecorConfig def = DecorConfig.defaults();
            boolean d = Boolean.TRUE.equals(getter.apply(def));
            value[0] = d;
            setter.set(DecorConfig.get(), d);
            saveDecor();
            holder[0].setMessage(toggleLabel(labelKey, d));
         }).dimensions(this.colX + w + 8, yGuess, 20, 20).tooltip(tr("screen.mtrlte.lted.reset")).build());
         return yGuess + 24;
      }
   }

   private int doorLightRow(int yGuess) {
      if (!this.inView(yGuess)) {
         return yGuess + 24;
      } else {
         int w = this.colW - 20 - 8;
         Button[] holder = new Button[]{(Button)this.addRenderableWidget(Buttons.builder(this.doorLightLabel(), (b) -> {
            DecorConfig cfg = DecorConfig.get();
            String var4 = DecorConfig.normalizeDoorLightColor(cfg.doorLightColor);
            String var10000;
            switch(var4) {
            case "orange":
               var10000 = "green";
               break;
            case "green":
               var10000 = "blue";
               break;
            default:
               var10000 = "orange";
            }

            String next = var10000;
            cfg.doorLightColor = next;
            saveDecor();
            b.setMessage(this.doorLightLabel());
         }).dimensions(this.colX, yGuess, w, 20).build())};
         this.addRenderableWidget(Buttons.builder(tr("btn.resetOne"), (b) -> {
            DecorConfig.get().doorLightColor = DecorConfig.defaults().doorLightColor;
            saveDecor();
            holder[0].setMessage(this.doorLightLabel());
         }).dimensions(this.colX + w + 8, yGuess, 20, 20).tooltip(tr("screen.mtrlte.lted.reset")).build());
         return yGuess + 24;
      }
   }

   private Component doorLightLabel() {
      return tr("screen.mtrlte.lted.door_light", tr("screen.mtrlte.lted.door_light." + DecorConfig.normalizeDoorLightColor(DecorConfig.get().doorLightColor)));
   }

   private static Component toggleLabel(String labelKey, boolean on) {
      return tr("screen.mtrlte.lted.toggle", tr(labelKey), tr(on ? "config.on" : "config.off"));
   }

   private static void saveDecor() {
      try {
         DecorConfig.get().save();
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] could not save the decor config", var2);
      }

      try {
         XiamenPanelCache.clear();
      } catch (Throwable var1) {
      }

   }

   private void openPidsSettings() {
      Minecraft client = this.minecraft;
      if (client != null) {
         client.setScreen(new PidsXiamenSettingsScreen(this));
      }
   }

   private void openAdSet() {
      Minecraft client = this.minecraft;
      if (client != null) {
         client.setScreen(new PidsXiamenAdSetScreen(this));
      }
   }

   private void openClockGlobal() {
      Minecraft client = this.minecraft;
      if (client != null) {
         ClockClient.openGlobalScreen(client);
      }
   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.drawVanillaBackground(matrices);
      super.render(matrices, mouseX, mouseY, delta);
      this.drawCentered(matrices, this.title, this.width / 2, 16, 16777215);
      this.drawCentered(matrices, this.hint(), this.width / 2, 30, 11579568);

      for(LtedDashboardScreen.Header h : this.headers) {
         if (h.y >= 30 && h.y <= this.height - 36) {
            drawString(matrices, this.font, tr(h.key), this.colX, h.y + 3, 16765056);
         }
      }

      for(LtedDashboardScreen.Note n : this.notes) {
         if (n.y >= 34 && n.y <= this.height - 36) {
            drawString(matrices, this.font, tr(n.key), this.colX, n.y + 1, 9474192);
         }
      }

      drawString(matrices, this.font, this.versionText(), this.colX, this.versionY, 8421504);
   }

   private Component hint() {
      return this.maxScroll <= 0 ? tr("screen.mtrlte.lted_dashboard.hint") : tr("screen.mtrlte.lted_dashboard.hint.scroll");
   }

   private Component versionText() {
      String version = "?";

      try {
         version = (String)FabricLoader.getInstance().getModContainer("mtrlte").map((c) -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
      } catch (Throwable var3) {
      }

      return tr("screen.mtrlte.lted.version", version, FabricLoader.getInstance().getModContainer("minecraft").map((c) -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
   }

   private void drawVanillaBackground(PoseStack matrices) {
      this.renderBackground(matrices);
   }

   private void drawCentered(PoseStack matrices, Component text, int cx, int y, int color) {
      this.centeredShadow(matrices, text, cx, y, color);
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
      if (this.maxScroll > 0) {
         int before = this.scroll;
         this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll - (int)Math.signum(amount) * 24));
         if (this.scroll != before) {
            this.init(this.minecraft, this.width, this.height);
         }

         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, amount);
      }
   }

   public void onClose() {
      Minecraft client = this.minecraft;
      if (client != null) {
         client.setScreen(this.parent);
      }

   }

   private void centeredShadow(PoseStack matrices, Component text, int cx, int y, int color) {
      drawString(matrices, this.font, text, cx - this.font.width(text) / 2, y, color);
   }

   @FunctionalInterface
   private interface BoolSetter {
      void set(DecorConfig var1, boolean var2);
   }

   private static record Header(int y, String key) {
   }

   private static record Note(int y, String key) {
   }
}
