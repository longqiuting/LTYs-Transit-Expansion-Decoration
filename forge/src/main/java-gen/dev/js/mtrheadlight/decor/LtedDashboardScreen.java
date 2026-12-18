package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.clock.ClockClient;
import dev.js.mtrheadlight.clock.ClockConfig;
import dev.js.mtrheadlight.clock.ClockGlobalCache;
import dev.js.mtrheadlight.clock.ClockGlobalConfig;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.dashboard.DashboardClient;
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
import java.awt.Desktop;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public final class LtedDashboardScreen extends Screen {
   private static final int ROW_H = 20;
   private static final int PITCH = 22;
   private static final int SIDE_W = 92;
   private static final int TAB_H = 24;
   private static final int HEADER_H = 26;
   private static final int FOOTER_H = 30;
   private final Screen parent;
   private LtedDashboardScreen.Page page = LtedDashboardScreen.Page.FORMAT;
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
   private static final int LIST_MAX_H = 114;
   private static final int LIST_PAD = 2;
   private final Map<String, Integer> listScroll = new HashMap();
   private String draggingListId;
   private int listScrollGrab = -1;
   private final List<LtedDashboardScreen.Item> items = new ArrayList();
   private DashboardSettings dashDraft;
   private ClockGlobalConfig clockDraft;
   private int cursor;

   public LtedDashboardScreen(Screen parent) {
      super(tr("screen.mtrlte.dash.title"));
      this.parent = parent;
   }

   private static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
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
         client.execute(task);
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

   private DashboardSettings dash() {
      if (this.dashDraft == null) {
         this.dashDraft = DashboardCache.get();
      }

      return this.dashDraft;
   }

   private void saveDash() {
      DashboardClient.save(this.dash());
   }

   private ClockGlobalConfig clockDraft() {
      if (this.clockDraft == null) {
         this.clockDraft = ClockGlobalCache.get();
      }

      return this.clockDraft;
   }

   private void saveClock() {
      ClockGlobalConfig cfg = this.clockDraft();
      cfg.clamp();
      ClockGlobalCache.set(cfg);
      ClockClient.sendGlobalSave(cfg);
   }

   protected void init() {
      this.panelW = Math.max(280, Math.min(this.width - 16, 720));
      this.panelH = Math.max(180, this.height - 16);
      this.panelX = (this.width - this.panelW) / 2;
      this.panelY = (this.height - this.panelH) / 2;
      this.contentX = this.panelX + 92 + 8;
      this.contentW = this.panelW - 92 - 16;
      this.contentTop = this.panelY + 26;
      this.contentBottom = this.panelY + this.panelH - 30;
      this.buildItems();
      this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));

      for(LtedDashboardScreen.Item item : this.items) {
         int ys = this.contentTop + item.y() - this.scroll;
         if (ys >= this.contentTop && ys + item.h() <= this.contentBottom) {
            if (item instanceof LtedDashboardScreen.ToggleItem) {
               LtedDashboardScreen.ToggleItem t = (LtedDashboardScreen.ToggleItem)item;
               this.addRenderableWidget(Button.builder((Component)t.label().get(), (b) -> {
                  t.toggle().run();
                  this.rebuildWidgets();
               }).bounds(this.contentX, ys, this.contentW, 20).build());
            } else if (item instanceof LtedDashboardScreen.ActionItem) {
               LtedDashboardScreen.ActionItem a = (LtedDashboardScreen.ActionItem)item;
               this.addRenderableWidget(Button.builder(a.label(), (b) -> {
                  a.action().run();
                  this.rebuildWidgets();
               }).bounds(this.contentX, ys, this.contentW, 20).build());
            } else if (item instanceof LtedDashboardScreen.SplitItem) {
               LtedDashboardScreen.SplitItem s = (LtedDashboardScreen.SplitItem)item;
               int gap = 4;
               int toggleW = Math.max(64, Math.round((float)this.contentW * 0.3F));
               int leftW = Math.max(80, this.contentW - toggleW - 4);
               this.addRenderableWidget(Button.builder(s.label(), (b) -> {
                  s.action().run();
                  this.rebuildWidgets();
               }).bounds(this.contentX, ys, leftW, 20).build());
               this.addRenderableWidget(Button.builder((Component)s.toggleLabel().get(), (b) -> {
                  s.toggle().run();
                  this.rebuildWidgets();
               }).bounds(this.contentX + leftW + 4, ys, toggleW, 20).build());
            } else if (item instanceof LtedDashboardScreen.IntFieldItem) {
               LtedDashboardScreen.IntFieldItem f = (LtedDashboardScreen.IntFieldItem)item;
               EditBox field = new EditBox(this.font, this.contentX + this.contentW - 96, ys + 1, 96, 18, f.label());
               field.setMaxLength(9);
               field.setValue(String.valueOf(f.getter().getAsInt()));
               field.setResponder((text) -> {
                  try {
                     int value = Integer.parseInt(text.trim());
                     f.setter().accept(value);
                  } catch (Throwable var3) {
                  }

               });
               this.addRenderableWidget(field);
            } else if (item instanceof LtedDashboardScreen.TextFieldItem) {
               LtedDashboardScreen.TextFieldItem f = (LtedDashboardScreen.TextFieldItem)item;
               EditBox field = new EditBox(this.font, this.contentX + this.contentW - 160, ys + 1, 160, 18, f.label());
               field.setMaxLength(96);
               field.setValue(f.getter().get() == null ? "" : (String)f.getter().get());
               field.setResponder((text) -> f.setter().accept(text));
               this.addRenderableWidget(field);
            }
         }
      }

      int closeW = 120;
      this.addRenderableWidget(Button.builder(tr("screen.mtrlte.dash.close"), (b) -> this.onClose()).bounds(this.contentX + (this.contentW - 120) / 2, this.panelY + this.panelH - 25, 120, 18).build());
   }

   private void buildItems() {
      this.items.clear();
      switch(this.page.ordinal()) {
      case 0:
         this.buildFormat();
         break;
      case 1:
         this.buildAds();
         break;
      case 2:
         this.buildClock();
         break;
      case 3:
         this.buildDevice();
         break;
      case 4:
         this.buildPsd();
         break;
      case 5:
         this.buildPerm();
         break;
      case 6:
         this.buildSponsor();
      }

      this.contentHeight = 0;

      for(LtedDashboardScreen.Item item : this.items) {
         this.contentHeight = Math.max(this.contentHeight, item.y() + item.h());
      }

      this.maxScroll = Math.max(0, this.contentHeight - (this.contentBottom - this.contentTop));
   }

   private int next(int h) {
      int y = this.cursor;
      this.cursor += h;
      return y;
   }

   private void addToggle(String labelKey, Supplier<Component> value, Runnable toggle) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.ToggleItem(y, () -> tr("screen.mtrlte.lted.toggle", tr(labelKey), value.get()), toggle));
   }

   private void addSimpleToggle(String labelKey, BooleanSupplier getter, Consumer<Boolean> setter) {
      this.addToggle(labelKey, () -> tr(getter.getAsBoolean() ? "config.on" : "config.off"), () -> setter.accept(!getter.getAsBoolean()));
   }

   private void addAction(Component label, Runnable action) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.ActionItem(y, label, action));
   }

   private void addCheck(Component label, boolean checked, Runnable toggle) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.CheckItem(y, label, checked, toggle));
   }

   private void addListWindow(String id, List<LtedDashboardScreen.ListRow> rows) {
      if (!rows.isEmpty()) {
         int y = this.cursor;
         int h = 114;
         this.cursor += 118;
         this.items.add(new LtedDashboardScreen.ListWindowItem(id, y, rows));
      }
   }

   private void addNote(String key) {
      int y = this.next(14);
      this.items.add(new LtedDashboardScreen.NoteItem(y, tr(key), -5592406));
   }

   private void addSection(String key) {
      int y = this.next(18);
      this.items.add(new LtedDashboardScreen.SectionItem(y, key));
   }

   private void addIntField(String labelKey, IntSupplier getter, IntConsumer setter) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.IntFieldItem(y, tr(labelKey), getter, setter));
   }

   private void addTextField(String labelKey, Supplier<String> getter, Consumer<String> setter) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.TextFieldItem(y, tr(labelKey), getter, setter));
   }

   private void buildFormat() {
      this.cursor = 0;
      this.addSimpleToggle("screen.mtrlte.dash.format.local_time", PidsXiamenSettings::localTime, (v) -> PidsXiamenSettings.setLocalTime(v));
      this.addToggle("screen.mtrlte.dash.format.mode", () -> tr(PidsXiamenSettings.arriving() ? "screen.mtrlte.dash.format.mode.arriving" : "screen.mtrlte.dash.format.mode.countdown"), () -> PidsXiamenSettings.setArriving(!PidsXiamenSettings.arriving()));
      this.addToggle("screen.mtrlte.dash.format.station_suffix", () -> tr(PidsXiamenSettings.hideStationSuffix() ? "screen.mtrlte.dash.format.suffix.hide" : "screen.mtrlte.dash.format.suffix.show"), () -> PidsXiamenSettings.setHideStationSuffix(!PidsXiamenSettings.hideStationSuffix()));
      this.cursor += 4;
   }

   private void buildAds() {
      this.cursor = 0;
      PidsAdSet set = PidsAdSetCache.get();
      this.addToggle("screen.mtrlte.dash.ads.set", () -> PidsAdSetCache.get().enabled() ? tr("screen.mtrlte.dash.ads.set.on", PidsAdSetCache.get().size()) : tr("config.off"), () -> {
         PidsAdSet next = PidsAdSetCache.get();
         next.setEnabled(!next.enabled());
         PidsAdSetCache.save(next);
      });
      this.addToggle("screen.mtrlte.dash.ads.force", () -> tr(overrideKey(PidsXiamenSettings.adOverride())), () -> PidsXiamenSettings.setAdOverride((PidsXiamenSettings.adOverride() + 1) % 3));
      this.addSection("screen.mtrlte.dash.ads.pick");
      this.cursor += 2;
      List<PidsXiamenAds.Ad> all = PidsXiamenAds.allAds();
      if (all.isEmpty()) {
         this.addNote("screen.mtrlte.dash.ads.empty");
      } else {
         List<LtedDashboardScreen.ListRow> rows = new ArrayList();
         rows.add(new LtedDashboardScreen.ListRow(tr("screen.mtrlte.dash.select_all"), allSelectedAd(all), () -> {
            PidsAdSet next = PidsAdSetCache.get();
            if (allSelectedAd(all)) {
               next.clear();
            } else {
               for(PidsXiamenAds.Ad ad : all) {
                  if (ad.image() != null) {
                     next.add(ad.image().toString());
                  }
               }
            }

            PidsAdSetCache.save(next);
         }));

         for(PidsXiamenAds.Ad ad : all) {
            if (ad.image() != null) {
               String image = ad.image().toString();
               Component label = (Component)(ad.text() != null && !ad.text().getString().isBlank() ? ad.text() : Component.literal(image));
               boolean on = set.contains(image);
               rows.add(new LtedDashboardScreen.ListRow(label, on, () -> {
                  PidsAdSet next = PidsAdSetCache.get();
                  if (next.contains(image)) {
                     next.remove(image);
                  } else {
                     next.add(image);
                  }

                  PidsAdSetCache.save(next);
               }));
            }
         }

         this.addListWindow("ads", rows);
      }

      this.cursor += 4;
   }

   private static boolean allSelectedAd(List<PidsXiamenAds.Ad> all) {
      if (all.isEmpty()) {
         return false;
      } else {
         PidsAdSet set = PidsAdSetCache.get();

         for(PidsXiamenAds.Ad ad : all) {
            if (ad.image() != null && !set.contains(ad.image().toString())) {
               return false;
            }
         }

         return true;
      }
   }

   private void buildClock() {
      this.cursor = 0;
      this.addSimpleToggle("screen.mtrlte.dash.clock.global", () -> this.clockDraft().enabled, (v) -> {
         this.clockDraft().enabled = v;
         this.saveClock();
      });
      this.addSimpleToggle("screen.mtrlte.dash.clock.local_time", () -> this.clockDraft().config.timeSource == ClockConfig.TimeSource.REAL, (v) -> {
         this.clockDraft().config.timeSource = v ? ClockConfig.TimeSource.REAL : ClockConfig.TimeSource.MC;
         this.saveClock();
      });
      this.addToggle("screen.mtrlte.dash.clock.glow", () -> tr(this.clockDraft().config.glow.labelKey()), () -> {
         ClockConfig.GlowMode[] modes = ClockConfig.GlowMode.values();
         this.clockDraft().config.glow = modes[(this.clockDraft().config.glow.ordinal() + 1) % modes.length];
         this.saveClock();
      });
      this.addSimpleToggle("screen.mtrlte.dash.clock.redstone", () -> this.clockDraft().config.redstone, (v) -> {
         this.clockDraft().config.redstone = v;
         this.saveClock();
      });
      this.addToggle("screen.mtrlte.dash.clock.chime", () -> tr(chimeLabelKey(this.clockDraft().config)), () -> {
         ClockConfig cfg = this.clockDraft().config;
         if (!cfg.chime) {
            cfg.chime = true;
            cfg.chimeMode = ClockConfig.ChimeMode.SINGLE;
         } else if (cfg.chimeMode == ClockConfig.ChimeMode.SINGLE) {
            cfg.chimeMode = ClockConfig.ChimeMode.HOURLY;
         } else {
            cfg.chime = false;
            cfg.chimeMode = ClockConfig.ChimeMode.SINGLE;
         }

         this.saveClock();
      });
      this.addTextField("screen.mtrlte.dash.clock.sound", () -> this.clockDraft().config.chimeSound, (text) -> {
         ResourceLocation id = ResourceLocation.tryParse(text == null ? "" : text.trim());
         if (id != null) {
            this.clockDraft().config.chimeSound = id.toString();
            this.saveClock();
         }

      });
      this.addAction(tr("screen.mtrlte.dash.clock.preview"), ClockClient::sendGlobalPreview);
      this.cursor += 4;
   }

   private static String chimeLabelKey(ClockConfig cfg) {
      if (!cfg.chime) {
         return "screen.mtrlte.dash.clock.chime.off";
      } else {
         return cfg.chimeMode == ClockConfig.ChimeMode.HOURLY ? "screen.mtrlte.dash.clock.chime.hourly" : "screen.mtrlte.dash.clock.chime.single";
      }
   }

   private void buildDevice() {
      this.cursor = 0;
      DashboardSettings s = this.dash();
      this.addSection("screen.mtrlte.dash.device.liquid");
      List<ResourceLocation> liquids = LiquidScannerConfigScreen.listLiquids();
      List<LtedDashboardScreen.ListRow> liquidRows = new ArrayList();
      liquidRows.add(new LtedDashboardScreen.ListRow(tr("screen.mtrlte.dash.select_all"), this.allLiquidsSelected(liquids), () -> {
         DashboardSettings d = this.dash();
         if (this.allLiquidsSelected(liquids)) {
            d.setLiquidConfiscate(Set.of());
         } else {
            Set<String> ids = new LinkedHashSet();

            for(ResourceLocation id : liquids) {
               ids.add(id.toString());
            }

            d.setLiquidConfiscate(ids);
         }

         this.saveDash();
      }));

      for(ResourceLocation id : liquids) {
         String key = id.toString();
         boolean on = s.liquidConfiscate().contains(key);
         liquidRows.add(new LtedDashboardScreen.ListRow(LiquidScannerConfigScreen.liquidName(id), on, () -> {
            DashboardSettings d = this.dash();
            Set<String> ids = new LinkedHashSet(d.liquidConfiscate());
            if (!ids.remove(key)) {
               ids.add(key);
            }

            d.setLiquidConfiscate(ids);
            this.saveDash();
         }));
      }

      this.addListWindow("liquid", liquidRows);
      this.cursor += 6;
      this.addSection("screen.mtrlte.dash.device.drinks");
      DrinksMachinePotions.Preset[] presets = DrinksMachinePotions.Preset.values();
      List<LtedDashboardScreen.ListRow> drinkRows = new ArrayList();
      drinkRows.add(new LtedDashboardScreen.ListRow(tr("screen.mtrlte.dash.select_all"), this.allPresetsSelected(presets), () -> {
         DashboardSettings d = this.dash();
         if (this.allPresetsSelected(presets)) {
            d.setDrinkPresets(Set.of());
         } else {
            Set<String> ids = new LinkedHashSet();

            for(DrinksMachinePotions.Preset p : presets) {
               ids.add(p.id());
            }

            d.setDrinkPresets(ids);
         }

         this.saveDash();
      }));

      for(DrinksMachinePotions.Preset p : presets) {
         boolean on = s.drinkPresets().contains(p.id());
         drinkRows.add(new LtedDashboardScreen.ListRow(p.displayName(), on, () -> {
            DashboardSettings d = this.dash();
            Set<String> ids = new LinkedHashSet(d.drinkPresets());
            if (!ids.remove(p.id())) {
               ids.add(p.id());
            }

            d.setDrinkPresets(ids);
            this.saveDash();
         }));
      }

      this.addListWindow("drinks", drinkRows);
      this.cursor += 6;
      this.addSection("screen.mtrlte.dash.device.charger");
      this.addSimpleToggle("screen.mtrlte.dash.powerbank.throw", () -> this.dash().powerBankThrow(), (v) -> {
         this.dash().setPowerBankThrow(v);
         this.saveDash();
      });
      this.addSimpleToggle("screen.mtrlte.dash.powerbank.explode", () -> this.dash().powerBankExplode(), (v) -> {
         this.dash().setPowerBankExplode(v);
         this.saveDash();
      });
      this.addIntField("screen.mtrlte.dash.powerbank.fee", () -> this.dash().feePerPeriod(), (v) -> {
         this.dash().setFeePerPeriod(v);
         this.saveDash();
      });
      this.addIntField("screen.mtrlte.dash.powerbank.buyout", () -> this.dash().buyoutFee(), (v) -> {
         this.dash().setBuyoutFee(v);
         this.saveDash();
      });
      this.cursor += 6;
   }

   private boolean allLiquidsSelected(List<ResourceLocation> liquids) {
      if (liquids.isEmpty()) {
         return false;
      } else {
         Set<String> ids = this.dash().liquidConfiscate();

         for(ResourceLocation id : liquids) {
            if (!ids.contains(id.toString())) {
               return false;
            }
         }

         return true;
      }
   }

   private boolean allPresetsSelected(DrinksMachinePotions.Preset[] presets) {
      if (presets.length == 0) {
         return false;
      } else {
         Set<String> ids = this.dash().drinkPresets();

         for(DrinksMachinePotions.Preset p : presets) {
            if (!ids.contains(p.id())) {
               return false;
            }
         }

         return true;
      }
   }

   private static void saveDecor() {
      try {
         DecorConfig.get().save();
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] could not save the decor config", var1);
      }

   }

   private void buildPsd() {
      this.cursor = 0;
      this.addSection("screen.mtrlte.dash.psd.section.psd");
      this.addSimpleToggle("screen.mtrlte.lted.door_sound", () -> DecorConfig.get().fangsuDoorSound, (v) -> {
         DecorConfig.get().fangsuDoorSound = v;
         saveDecor();
      });
      this.addSimpleToggle("screen.mtrlte.dash.psd.line_strip", PidsXiamenSettings::lineStrip, PidsXiamenSettings::setLineStrip);
      this.cursor += 6;
      this.addSection("screen.mtrlte.dash.psd.section.ticket");
      this.addTicketRow(0);
      this.addTicketRow(1);
      this.addTicketRow(2);
      this.cursor += 4;
   }

   private void addTicketRow(int kind) {
      int y = this.next(22);
      this.items.add(new LtedDashboardScreen.SplitItem(y, tr(TicketMachineDefaults.keyOf(kind)), () -> this.openTicketOverride(kind), () -> tr("screen.mtrlte.lted.toggle", tr("screen.mtrlte.dash.ticket.force"), tr(overrideKey(this.dash().ticketOverride(kind)))), () -> {
         DashboardSettings d = this.dash();
         d.setTicketOverride(kind, (d.ticketOverride(kind) + 1) % 3);
         this.saveDash();
      }));
   }

   private static String overrideKey(int mode) {
      return mode == 1 ? "config.on" : (mode == 2 ? "config.force" : "config.off");
   }

   private void openTicketOverride(int kind) {
      if (this.minecraft != null) {
         MachineConfig current = this.dash().ticketConfig(kind) == null ? TicketMachineDefaults.of(kind) : this.dash().ticketConfig(kind);
         this.minecraft.setScreen(new MachineConfigScreen(this, current, (cfg) -> {
            DashboardSettings d = this.dash();
            d.setTicketConfig(kind, cfg);
            this.saveDash();
         }));
      }
   }

   private void buildPerm() {
      this.cursor = 0;
      this.cursor += 4;
      this.addSection("screen.mtrlte.dash.perm.psl");
      this.buildPlayerList(DashboardScope.PSL);
      this.cursor += 6;
      this.addSection("screen.mtrlte.dash.perm.esb");
      this.buildPlayerList(DashboardScope.ESB);
      this.cursor += 6;
      this.addSection("screen.mtrlte.dash.perm.edit");
      this.buildPlayerList(DashboardScope.EDIT);
      this.cursor += 4;
   }

   private void buildPlayerList(DashboardScope scope) {
      Map<UUID, String> players = this.knownPlayers();
      if (players.isEmpty()) {
         this.addNote("screen.mtrlte.dash.perm.no_players");
      } else {
         Minecraft client = Minecraft.getInstance();
         LocalPlayer self = client.player;
         UUID selfUuid = self == null ? null : self.getUUID();
         boolean selfOp4 = self != null && self.hasPermissions(4);
         boolean singleplayer = client.isLocalServer();
         boolean allAllowed = true;

         for(UUID uuid : players.keySet()) {
            if (!DashboardRules.shownAllowed(this.dash(), scope, uuid, selfUuid, selfOp4, singleplayer)) {
               allAllowed = false;
               break;
            }
         }

         boolean all = allAllowed;
         List<LtedDashboardScreen.ListRow> rows = new ArrayList();
         rows.add(new LtedDashboardScreen.ListRow(tr("screen.mtrlte.dash.select_all"), all, () -> {
            DashboardSettings d = this.dash();

            for(UUID uuid : players.keySet()) {
               if (!DashboardRules.isOwnerUuid(d, uuid)) {
                  d.setOverride(scope, uuid, !all);
               }
            }

            this.saveDash();
         }));

         for(Entry<UUID, String> e : players.entrySet()) {
            UUID uuid = (UUID)e.getKey();
            boolean on = DashboardRules.shownAllowed(this.dash(), scope, uuid, selfUuid, selfOp4, singleplayer);
            rows.add(new LtedDashboardScreen.ListRow(Component.literal((String)e.getValue()), on, () -> {
               if (!DashboardRules.isOwnerUuid(this.dash(), uuid)) {
                  DashboardSettings d = this.dash();
                  d.setOverride(scope, uuid, !on);
                  this.saveDash();
               }
            }));
         }

         this.addListWindow("perm." + scope.name(), rows);
      }
   }

   private Map<UUID, String> knownPlayers() {
      Map<UUID, String> out = new LinkedHashMap();

      for(Entry<UUID, String> e : this.dash().known().entrySet()) {
         out.put((UUID)e.getKey(), (String)e.getValue());
      }

      try {
         Minecraft client = Minecraft.getInstance();
         if (client.player != null) {
            out.put(client.player.getUUID(), client.player.getGameProfile().getName());
         }

         if (client.getConnection() != null) {
            for(PlayerInfo entry : client.getConnection().getOnlinePlayers()) {
               out.put(entry.getProfile().getId(), entry.getProfile().getName());
            }
         }
      } catch (Throwable var5) {
      }

      return out;
   }

   private void buildSponsor() {
      this.cursor = 0;
      this.addAction(tr("screen.mtrlte.dash.sponsor"), LtedDashboardScreen::openSponsor);
      this.addNote("screen.mtrlte.dash.sponsor.hint");
      this.cursor += 8;
      this.addNote("screen.mtrlte.dash.sponsor.thanks");
   }

   private static void openSponsor() {
      try {
         Util.getPlatform().openUri(new URI("https://ifdian.net/a/ltylqt2020"));
      } catch (Throwable var3) {
         try {
            Desktop.getDesktop().browse(new URI("https://ifdian.net/a/ltylqt2020"));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] could not open the sponsor page", var2);
         }
      }

   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      context.fill(this.panelX, this.panelY, this.panelX + this.panelW, this.panelY + this.panelH, -15592942);
      context.renderOutline(this.panelX, this.panelY, this.panelW, this.panelH, -10066330);
      this.drawSidebar(context, mouseX, mouseY);
      context.drawString(this.font, tr("screen.mtrlte.dash.title"), this.contentX, this.panelY + 8, -1);
      LtedUi.divider(context, this.contentX, this.contentTop - 2, this.contentW);
      super.render(context, mouseX, mouseY, delta);
      context.enableScissor(this.contentX, this.contentTop, this.contentX + this.contentW, this.contentBottom);

      for(LtedDashboardScreen.Item item : this.items) {
         int ys = this.contentTop + item.y() - this.scroll;
         if (ys + item.h() > this.contentTop && ys < this.contentBottom) {
            if (item instanceof LtedDashboardScreen.CheckItem) {
               LtedDashboardScreen.CheckItem c = (LtedDashboardScreen.CheckItem)item;
               this.drawCheckRow(context, c, ys, mouseX, mouseY);
            } else if (item instanceof LtedDashboardScreen.ListWindowItem) {
               LtedDashboardScreen.ListWindowItem w = (LtedDashboardScreen.ListWindowItem)item;
               this.drawListWindow(context, w, ys, mouseX, mouseY);
            } else if (item instanceof LtedDashboardScreen.NoteItem) {
               LtedDashboardScreen.NoteItem n = (LtedDashboardScreen.NoteItem)item;
               context.drawString(this.font, this.font.plainSubstrByWidth(n.label().getString(), this.contentW - 4), this.contentX + 4, ys + 2, n.color());
            } else if (item instanceof LtedDashboardScreen.SectionItem) {
               LtedDashboardScreen.SectionItem sec = (LtedDashboardScreen.SectionItem)item;
               context.drawString(this.font, this.font.plainSubstrByWidth(tr(sec.key()).getString(), this.contentW - 4), this.contentX + 2, ys + 3, -1);
            } else if (item instanceof LtedDashboardScreen.IntFieldItem) {
               LtedDashboardScreen.IntFieldItem f = (LtedDashboardScreen.IntFieldItem)item;
               context.drawString(this.font, this.font.plainSubstrByWidth(f.label().getString(), this.contentW - 104), this.contentX + 4, ys + 6, -1);
            } else if (item instanceof LtedDashboardScreen.TextFieldItem) {
               LtedDashboardScreen.TextFieldItem f = (LtedDashboardScreen.TextFieldItem)item;
               context.drawString(this.font, this.font.plainSubstrByWidth(f.label().getString(), this.contentW - 168), this.contentX + 4, ys + 6, -1);
            }
         }
      }

      context.disableScissor();
      this.drawScrollbar(context);
   }

   private void drawSidebar(GuiGraphics context, int mouseX, int mouseY) {
      int x = this.panelX;
      int w = 92;
      int top = this.panelY + 8;
      LtedDashboardScreen.Page[] pages = LtedDashboardScreen.Page.values();

      for(int i = 0; i < pages.length; ++i) {
         int ty = top + i * 24;
         boolean active = pages[i] == this.page;
         boolean hovered = mouseX >= x && mouseX < x + 92 && mouseY >= ty && mouseY < ty + 24;
         if (active) {
            context.fill(x, ty, x + 92, ty + 24, -14803426);
            context.fill(x, ty + 2, x + 3, ty + 24 - 2, -11688193);
         } else if (hovered) {
            context.fill(x, ty, x + 92, ty + 24, -15198184);
         }

         String label = this.font.plainSubstrByWidth(tr(pages[i].key).getString(), 80);
         context.drawString(this.font, label, x + 8, ty + 8, active ? -1 : -5592406);
      }

      LtedUi.divider(context, x + 92, this.panelY + 4, 1);
      context.fill(x + 92, this.panelY, x + 92 + 1, this.panelY + this.panelH, -10066330);
   }

   private void drawCheckRow(GuiGraphics context, LtedDashboardScreen.CheckItem c, int ys, int mouseX, int mouseY) {
      boolean hovered = mouseX >= this.contentX && mouseX < this.contentX + this.contentW && mouseY >= ys && mouseY < ys + 20;
      if (hovered) {
         context.fill(this.contentX, ys, this.contentX + this.contentW, ys + 20, 587202559);
      }

      String text = this.font.plainSubstrByWidth(c.label().getString(), this.contentW - 30);
      context.drawString(this.font, Component.literal(text), this.contentX + 4, ys + 6, c.checked() ? -1 : -5592406);
      int bx = this.contentX + this.contentW - 16;
      int by = ys + 5;
      context.fill(bx, by, bx + 10, by + 10, -15066598);
      context.renderOutline(bx, by, 10, 10, -6645094);
      if (c.checked()) {
         context.fill(bx + 2, by + 2, bx + 8, by + 8, -13057458);
         context.renderOutline(bx + 2, by + 2, 6, 6, -2555939);
      }

   }

   private void drawListWindow(GuiGraphics context, LtedDashboardScreen.ListWindowItem w, int ys, int mouseX, int mouseY) {
      int x = this.contentX;
      int width = this.contentW;
      int bottom = ys + w.h();
      if (bottom > this.contentTop && ys < this.contentBottom) {
         int winTop = Math.max(ys, this.contentTop);
         int winBottom = Math.min(bottom, this.contentBottom);
         int innerTop = ys + 2;
         int innerBottom = bottom - 2;
         int sc = this.listScrollOf(w);
         boolean scrollable = w.scrollable();
         context.disableScissor();
         context.enableScissor(x, winTop, x + width, winBottom);
         context.fill(x, ys, x + width, bottom, -15461356);
         context.renderOutline(x, ys, width, w.h(), -11184811);
         context.disableScissor();
         int clipTop = Math.max(innerTop, this.contentTop);
         int clipBottom = Math.min(innerBottom, this.contentBottom);
         if (clipTop < clipBottom) {
            context.enableScissor(x + 1, clipTop, x + width - 1, clipBottom);
            int textMax = width - (scrollable ? 44 : 34);
            boolean inWindow = mouseX >= x && mouseX < x + width && mouseY >= winTop && mouseY < winBottom;

            for(int i = 0; i < w.rows.size(); ++i) {
               int rowTop = innerTop + i * 22 - sc;
               if (rowTop + 20 > clipTop && rowTop < clipBottom) {
                  LtedDashboardScreen.ListRow row = (LtedDashboardScreen.ListRow)w.rows.get(i);
                  boolean hovered = inWindow && mouseY >= Math.max(rowTop, clipTop) && mouseY < Math.min(rowTop + 20, clipBottom);
                  if (hovered) {
                     context.fill(x + 1, rowTop, x + width - (scrollable ? 7 : 1), rowTop + 20, 587202559);
                  }

                  String text = this.font.plainSubstrByWidth(row.label().getString(), textMax);
                  context.drawString(this.font, Component.literal(text), x + 4, rowTop + 6, row.checked() ? -1 : -5592406);
                  int bx = x + width - (scrollable ? 20 : 16);
                  int by = rowTop + 5;
                  context.fill(bx, by, bx + 10, by + 10, -15066598);
                  context.renderOutline(bx, by, 10, 10, -6645094);
                  if (row.checked()) {
                     context.fill(bx + 2, by + 2, bx + 8, by + 8, -13057458);
                     context.renderOutline(bx + 2, by + 2, 6, 6, -2555939);
                  }
               }
            }

            context.disableScissor();
         }

         if (scrollable) {
            context.enableScissor(x, winTop, x + width, winBottom);
            int trackX = x + width - 7;
            int trackH = Math.max(1, innerBottom - innerTop);
            context.fill(trackX, innerTop, trackX + 6, innerTop + trackH, 1090519039);
            int thumbH = listThumbH(w);
            int thumbY = innerTop + (trackH - thumbH) * sc / Math.max(1, w.maxScroll());
            context.fill(trackX, thumbY, trackX + 6, thumbY + thumbH, -4210753);
            context.disableScissor();
         }

         context.enableScissor(this.contentX, this.contentTop, this.contentX + this.contentW, this.contentBottom);
      }
   }

   private int listScrollOf(LtedDashboardScreen.ListWindowItem w) {
      int v = this.listScroll.getOrDefault(w.id, 0);
      return Math.max(0, Math.min(w.maxScroll(), v));
   }

   private static int listThumbH(LtedDashboardScreen.ListWindowItem w) {
      int view = Math.max(1, w.h() - 4);
      return Math.max(12, view * view / Math.max(1, w.contentH()));
   }

   private void applyListScrollFromMouse(LtedDashboardScreen.ListWindowItem w, int ys, double my, int grab) {
      int innerTop = ys + 2;
      int innerH = Math.max(1, w.h() - 4);
      int thumb = listThumbH(w);
      int track = Math.max(1, innerH - thumb);
      double py = grab < 0 ? my - (double)innerTop - (double)thumb / 2.0D : my - (double)grab - (double)innerTop;
      int v = (int)Math.round(Math.max(0.0D, Math.min((double)track, py)) * (double)w.maxScroll() / (double)track);
      this.listScroll.put(w.id, Math.max(0, Math.min(w.maxScroll(), v)));
   }

   private LtedDashboardScreen.ListWindowItem findListWindow(String id) {
      for(LtedDashboardScreen.Item item : this.items) {
         if (item instanceof LtedDashboardScreen.ListWindowItem) {
            LtedDashboardScreen.ListWindowItem w = (LtedDashboardScreen.ListWindowItem)item;
            if (w.id.equals(id)) {
               return w;
            }
         }
      }

      return null;
   }

   private void drawScrollbar(GuiGraphics context) {
      if (this.maxScroll > 0) {
         int x = this.contentX + this.contentW + 2;
         int top = this.contentTop;
         int h = this.contentBottom - this.contentTop;
         context.fill(x, top, x + 6, top + h, 1090519039);
         int barH = this.scrollThumbH();
         int barY = top + (h - barH) * this.scroll / Math.max(1, this.maxScroll);
         context.fill(x, barY, x + 6, barY + barH, -4210753);
      }
   }

   private int scrollThumbH() {
      int h = this.contentBottom - this.contentTop;
      int view = Math.max(1, h);
      int total = Math.max(1, this.contentHeight);
      return Math.max(14, view * view / total);
   }

   private boolean hitScrollBar(double mx, double my) {
      int x = this.contentX + this.contentW + 2;
      return this.maxScroll > 0 && mx >= (double)(x - 2) && mx < (double)(x + 8) && my >= (double)this.contentTop && my < (double)this.contentBottom;
   }

   private void applyScrollFromMouse(double my, int grab) {
      int h = this.contentBottom - this.contentTop;
      int thumb = this.scrollThumbH();
      int track = Math.max(1, h - thumb);
      double py = grab < 0 ? my - (double)this.contentTop - (double)thumb / 2.0D : my - (double)grab - (double)this.contentTop;
      this.scroll = Math.max(0, Math.min(this.maxScroll, (int)Math.round(Math.max(0.0D, Math.min((double)track, py)) * (double)this.maxScroll / (double)track)));
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0 && this.hitScrollBar(mouseX, mouseY)) {
         int h = this.contentBottom - this.contentTop;
         int thumb = this.scrollThumbH();
         int thumbY = this.contentTop + (h - thumb) * this.scroll / Math.max(1, this.maxScroll);
         this.scrollGrab = mouseY >= (double)thumbY && mouseY < (double)(thumbY + thumb) ? (int)(mouseY - (double)thumbY) : -1;
         this.draggingScrollBar = true;
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         this.rebuildWidgets();
         return true;
      } else {
         if (button == 0) {
            for(LtedDashboardScreen.Item item : this.items) {
               if (item instanceof LtedDashboardScreen.ListWindowItem) {
                  LtedDashboardScreen.ListWindowItem w = (LtedDashboardScreen.ListWindowItem)item;
                  int ys = this.contentTop + w.y() - this.scroll;
                  if (!(mouseX < (double)this.contentX) && !(mouseX >= (double)(this.contentX + this.contentW)) && !(mouseY < (double)Math.max(ys, this.contentTop)) && !(mouseY >= (double)Math.min(ys + w.h(), this.contentBottom))) {
                     if (w.scrollable()) {
                        int trackX = this.contentX + this.contentW - 7;
                        if (mouseX >= (double)(trackX - 2) && mouseX <= (double)(trackX + 8)) {
                           int innerTop = ys + 2;
                           int innerH = w.h() - 4;
                           int thumbH = listThumbH(w);
                           int thumbY = innerTop + (innerH - thumbH) * this.listScrollOf(w) / Math.max(1, w.maxScroll());
                           this.listScrollGrab = mouseY >= (double)thumbY && mouseY < (double)(thumbY + thumbH) ? (int)(mouseY - (double)thumbY) : -1;
                           this.draggingListId = w.id;
                           this.applyListScrollFromMouse(w, ys, mouseY, this.listScrollGrab);
                           return true;
                        }
                     }

                     int innerTop = ys + 2;
                     int innerBottom = ys + w.h() - 2;
                     if (mouseY >= (double)innerTop && mouseY < (double)innerBottom) {
                        int rel = (int)(mouseY - (double)innerTop + (double)this.listScrollOf(w));
                        if (rel >= 0) {
                           int idx = rel / 22;
                           int rowTop = innerTop + idx * 22 - this.listScrollOf(w);
                           if (idx < w.rows.size() && mouseY >= (double)rowTop && mouseY < (double)(rowTop + 20)) {
                              ((LtedDashboardScreen.ListRow)w.rows.get(idx)).toggle().run();
                              this.rebuildWidgets();
                              return true;
                           }
                        }
                     }
                  }
               }
            }
         }

         if (button == 0 && mouseX >= (double)this.panelX && mouseX < (double)(this.panelX + 92)) {
            int top = this.panelY + 8;
            int idx = (int)((mouseY - (double)top) / 24.0D);
            LtedDashboardScreen.Page[] pages = LtedDashboardScreen.Page.values();
            if (mouseY >= (double)top && idx >= 0 && idx < pages.length) {
               if (pages[idx] != this.page) {
                  this.page = pages[idx];
                  this.scroll = 0;
                  this.listScroll.clear();
                  this.draggingListId = null;
                  this.listScrollGrab = -1;
                  if (this.page == LtedDashboardScreen.Page.CLOCK) {
                     this.clockDraft = ClockGlobalCache.get();
                  }

                  if (this.page == LtedDashboardScreen.Page.PERM || this.page == LtedDashboardScreen.Page.DEVICE) {
                     this.dashDraft = DashboardCache.get();
                  }

                  this.rebuildWidgets();
               }

               return true;
            }
         }

         if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
         } else {
            if (button == 0 && mouseX >= (double)this.contentX && mouseX < (double)(this.contentX + this.contentW) && mouseY >= (double)this.contentTop && mouseY < (double)this.contentBottom) {
               for(LtedDashboardScreen.Item item : this.items) {
                  if (item instanceof LtedDashboardScreen.CheckItem) {
                     LtedDashboardScreen.CheckItem c = (LtedDashboardScreen.CheckItem)item;
                     int ys = this.contentTop + item.y() - this.scroll;
                     if (mouseY >= (double)ys && mouseY < (double)(ys + 20)) {
                        c.toggle().run();
                        this.rebuildWidgets();
                        return true;
                     }
                  }
               }
            }

            return false;
         }
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.draggingListId != null) {
         LtedDashboardScreen.ListWindowItem w = this.findListWindow(this.draggingListId);
         if (w != null) {
            int ys = this.contentTop + w.y() - this.scroll;
            this.applyListScrollFromMouse(w, ys, mouseY, this.listScrollGrab);
         } else {
            this.draggingListId = null;
         }

         return true;
      } else if (this.draggingScrollBar) {
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         this.rebuildWidgets();
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.draggingListId != null) {
         this.draggingListId = null;
         this.listScrollGrab = -1;
         return true;
      } else if (this.draggingScrollBar) {
         this.draggingScrollBar = false;
         return true;
      } else {
         return super.mouseReleased(mouseX, mouseY, button);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
      for(LtedDashboardScreen.Item item : this.items) {
         if (item instanceof LtedDashboardScreen.ListWindowItem) {
            LtedDashboardScreen.ListWindowItem w = (LtedDashboardScreen.ListWindowItem)item;
            if (w.scrollable()) {
               int ys = this.contentTop + w.y() - this.scroll;
               if (mouseX >= (double)this.contentX && mouseX < (double)(this.contentX + this.contentW) && mouseY >= (double)Math.max(ys, this.contentTop) && mouseY < (double)Math.min(ys + w.h(), this.contentBottom)) {
                  int before = this.listScrollOf(w);
                  int next = Math.max(0, Math.min(w.maxScroll(), before - (int)Math.signum(amount) * 22));
                  if (next != before) {
                     this.listScroll.put(w.id, next);
                  }

                  return true;
               }
            }
         }
      }

      if (this.maxScroll > 0 && mouseX >= (double)this.panelX && mouseX < (double)(this.panelX + this.panelW) && mouseY >= (double)this.contentTop && mouseY < (double)this.contentBottom) {
         int before = this.scroll;
         this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll - (int)Math.signum(amount) * 22));
         if (this.scroll != before) {
            this.rebuildWidgets();
         }

         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, amount);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      Minecraft client = this.minecraft;
      if (client != null) {
         client.setScreen(this.parent);
      }

   }

   private static record ActionItem(int y, Component label, Runnable action) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }

   private static record CheckItem(int y, Component label, boolean checked, Runnable toggle) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }

   private static record IntFieldItem(int y, Component label, IntSupplier getter, IntConsumer setter) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }

   private interface Item {
      int y();

      int h();
   }

   private static record ListRow(Component label, boolean checked, Runnable toggle) {
   }

   private static final class ListWindowItem implements LtedDashboardScreen.Item {
      final String id;
      final int y;
      final int h;
      final List<LtedDashboardScreen.ListRow> rows;

      ListWindowItem(String id, int y, List<LtedDashboardScreen.ListRow> rows) {
         this.id = id;
         this.y = y;
         this.rows = rows;
         this.h = 114;
      }

      public int y() {
         return this.y;
      }

      public int h() {
         return this.h;
      }

      int contentH() {
         return 4 + Math.max(1, this.rows.size()) * 22;
      }

      boolean scrollable() {
         return this.contentH() > this.h;
      }

      int maxScroll() {
         return Math.max(0, this.contentH() - this.h);
      }
   }

   private static record NoteItem(int y, Component label, int color) implements LtedDashboardScreen.Item {
      public int h() {
         return 12;
      }
   }

   private static enum Page {
      FORMAT("screen.mtrlte.dash.tab.format"),
      ADS("screen.mtrlte.dash.tab.ads"),
      CLOCK("screen.mtrlte.dash.tab.clock"),
      DEVICE("screen.mtrlte.dash.tab.device"),
      PSD("screen.mtrlte.dash.tab.psd"),
      PERM("screen.mtrlte.dash.tab.perm"),
      SPONSOR("screen.mtrlte.dash.tab.sponsor");

      final String key;

      private Page(final String key) {
         this.key = key;
      }
   }

   private static record SectionItem(int y, String key) implements LtedDashboardScreen.Item {
      public int h() {
         return 16;
      }
   }

   private static record SplitItem(int y, Component label, Runnable action, Supplier<Component> toggleLabel, Runnable toggle) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }

   private static record TextFieldItem(int y, Component label, Supplier<String> getter, Consumer<String> setter) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }

   private static record ToggleItem(int y, Supplier<Component> label, Runnable toggle) implements LtedDashboardScreen.Item {
      public int h() {
         return 20;
      }
   }
}
