package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.LteLog;
import java.util.HashSet;
import java.util.Set;
import mtr.client.ClientData;
import mtr.client.IDrawing;
import mtr.data.RailwayData;
import mtr.mappings.ScreenMapper;
import mtr.packet.PacketTrainDataGuiClient;
import mtr.screen.PIDSConfigScreen;
import mtr.screen.WidgetBetterCheckbox;
import mtr.screen.WidgetBetterTextField;
import mtr.screen.WidgetBetterTextField.TextFieldFilter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PidsXiamenConfigScreen extends ScreenMapper {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int ROW_H = 20;
   private static final int MAX_COLUMN = 360;
   private static final int FOOTER_H = 34;
   private final BlockPos dataPos;
   private final BlockPos partnerPos;
   private final Set<Long> platformIds = new HashSet();
   private final Set<Long> initialPlatforms = new HashSet();
   private int displayPage;
   private int initialPage;
   private long[] adCategories = new long[0];
   /** 单独挑的那张广告（空 = 没挑，按分类播）。 */
   private String adImage = "";
   /** 这块屏实际会播几张广告（单张 = 1；按分类 = 勾选分类拼接后的条数）。 */
   private int adCount;
   private WidgetBetterCheckbox selectAll;
   private WidgetBetterCheckbox lineStripBox;
   private Button filterButton;
   private Button adsButton;
   /** 「单张广告…」：广告分类入口下面一行，打开 PidsXiamenAdImageScreen。 */
   private Button adImageButton;
   private WidgetBetterTextField pageInput;
   private boolean hasStation;
   private int colX;
   private int colW;
   private int stripY;
   private int platformY;
   private int filterY;
   private int noStationY;
   private int pageY;
   private int adsY;

   public PidsXiamenConfigScreen(BlockPos dataPos, BlockPos partnerPos) {
      super(tr("gui.mtrlte.pids_xiamen.config_title"));
      this.dataPos = dataPos;
      this.partnerPos = partnerPos;
      this.readEntity();
   }

   private static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
   }

   private void readEntity() {
      try {
         Minecraft client = Minecraft.getInstance();
         if (client.level != null) {
            BlockEntity live = client.level.getBlockEntity(this.dataPos);
            if (live instanceof PidsXiamenBlockEntity) {
               PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)live;
               Set<Long> liveLted = pids.getPlatformIds();
               if (liveLted != null) {
                  this.platformIds.addAll(liveLted);
                  this.initialPlatforms.addAll(liveLted);
               }

               this.displayPage = Math.max(0, pids.getDisplayPage());
               this.initialPage = this.displayPage;
               this.readAds(pids);
               return;
            }
         }

      } catch (Throwable var4) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not read the block entity for the screen", var4);
      }
   }

   private WidgetBetterCheckbox selectAll() {
      if (this.selectAll == null) {
         this.selectAll = new WidgetBetterCheckbox(0, 0, 0, 20, tr("gui.mtr.automatically_detect_nearby_platform"), (checked) -> {
            if (checked) {
               this.platformIds.clear();
            }

         });
      }

      return this.selectAll;
   }

   private boolean isLcdBlock() {
      try {
         Minecraft client = Minecraft.getInstance();
         return client.level != null && client.level.getBlockState(this.dataPos).getBlock() instanceof PsdLcdBlock;
      } catch (Throwable var2) {
         return false;
      }
   }

   private boolean hasStation() {
      try {
         return RailwayData.getStation(ClientData.STATIONS, ClientData.DATA_CACHE, this.dataPos) != null;
      } catch (Throwable var2) {
         return false;
      }
   }

   protected void init() {
      if (this.pageInput != null) {
         this.displayPage = parsePage(this.pageInput.getValue(), this.displayPage);
      }

      this.refreshAds();
      this.colW = Math.min(360, this.width - 48);
      this.colX = this.width / 2 - this.colW / 2;
      int y = 66;
      this.stripY = -1;
      if (this.isLcdBlock()) {
         this.stripY = y;
         this.lineStripBox = new WidgetBetterCheckbox(0, 0, 0, 20, tr("gui.mtrlte.psd_lcd.line_strip"), (checked) -> PidsXiamenSettings.setLineStrip(checked));
         this.lineStripBox.setChecked(PidsXiamenSettings.lineStrip());
         IDrawing.setPositionAndWidth(this.lineStripBox, this.colX, y, this.colW);
         this.addDrawableChild(this.lineStripBox);
         y += 30;
      }

      this.platformY = y;
      WidgetBetterCheckbox box = this.selectAll();
      IDrawing.setPositionAndWidth(box, this.colX, y, this.colW);
      box.setChecked(this.platformIds.isEmpty());
      this.addDrawableChild(box);
      y += 30;
      this.hasStation = this.hasStation();
      this.filterY = y;
      this.filterButton = PIDSConfigScreen.getPlatformFilterButton(this.dataPos, this.selectAll, this.platformIds, this);
      if (this.filterButton != null) {
         IDrawing.setPositionAndWidth(this.filterButton, this.colX, y, this.colW);
         this.filterButton.setMessage(tr("gui.mtrlte.pids_xiamen.pick_platforms"));
         this.filterButton.active = this.hasStation;
         this.addDrawableChild(this.filterButton);
      }

      y += 30;
      this.noStationY = y - 4;
      if (!this.hasStation) {
         y += 16;
      }

      this.pageY = y;
      this.pageInput = new WidgetBetterTextField(TextFieldFilter.POSITIVE_INTEGER, "1", 3);
      this.pageInput.setValue(String.valueOf(this.displayPage + 1));
      IDrawing.setPositionAndWidth(this.pageInput, this.colX + 96, y, 56);
      this.addDrawableChild(this.pageInput);
      y += 30;
      this.adsY = y;
      this.adsButton = Button.builder(this.adsLabel(), (b) -> this.openAds()).bounds(this.colX, y, this.colW, 20).build();
      this.addDrawableChild(this.adsButton);
      y += 30;
      // 单张广告：和上面一行互斥 —— 挑了单张只播它（不轮播），选「不指定」就回到分类。
      // 文字里直接带上当前挑的那张，省掉一行标签。
      this.adImageButton = Button.builder(this.adImageLabel(), (b) -> this.openAdImage()).bounds(this.colX, y, this.colW, 20).build();
      this.addDrawableChild(this.adImageButton);
      y += 30;
      int fy = this.height - 34;
      this.addDrawableChild(Button.builder(tr("gui.done"), (b) -> this.onClose()).bounds(this.colX, fy, this.colW, 20).build());
   }

   private MutableComponent adsLabel() {
      return tr("gui.mtrlte.pids_xiamen.pick_ads_count", this.adCategories.length, this.adCount);
   }

   /** 单张广告按钮的文字：「单张广告…」+ 当前挑的那张（没挑就只留入口文字）。 */
   private MutableComponent adImageLabel() {
      MutableComponent base = tr("btn.pids_ad_image");
      if (this.adImage == null || this.adImage.isEmpty()) {
         return base;
      }

      PidsXiamenAds.Ad ad = PidsXiamenAds.adWithImage(this.adImage);
      Component name = (Component)(ad != null && ad.text() != null && !ad.text().getString().isBlank()
              ? ad.text() : Component.literal(this.adImage));
      return (MutableComponent)base.append(Component.literal(" \u00b7 ")).append(name);
   }

   /** 广告分类 + 单张 + 实际张数（只刷新这几样，不动站台 / 页码的初值快照）。 */
   private void readAds(PidsXiamenBlockEntity pids) {
      try {
         this.adCategories = pids.getAdCategories();
         this.adImage = pids.getAdImage();
         // 单张 = 1 张；按分类 = 拼接后的条数（图不在资源包里时会退回分类，getAds 已经处理好）。
         this.adCount = pids.getAds().size();
      } catch (Throwable var3) {
         this.adCategories = new long[0];
         this.adImage = "";
         this.adCount = 0;
      }

   }

   private void refreshAds() {
      try {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.level != null) {
            BlockEntity var3 = client.level.getBlockEntity(this.dataPos);
            if (var3 instanceof PidsXiamenBlockEntity) {
               PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var3;
               this.readAds(pids);
               if (this.adsButton != null) {
                  this.adsButton.setMessage(this.adsLabel());
               }

               if (this.adImageButton != null) {
                  this.adImageButton.setMessage(this.adImageLabel());
               }
            }
         }
      } catch (Throwable var4) {
         LteLog.LOGGER.debug("[lte] xiamen pids: could not refresh the advertisement state", var4);
      }

   }

   private void openAds() {
      if (this.minecraft != null) {
         try {
            Minecraft client = Minecraft.getInstance();
            if (client.level != null) {
               BlockEntity var3 = client.level.getBlockEntity(this.dataPos);
               if (var3 instanceof PidsXiamenBlockEntity) {
                  PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var3;
                  this.readAds(pids);
               }
            }
         } catch (Throwable var4) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not refresh the advertisement state", var4);
         }

         this.minecraft.setScreen(new PidsXiamenAdsScreen(this.dataPos, this));
      }
   }

   /**
    * 打开「选择单张广告」（{@link PidsXiamenAdImageScreen}）。
    *
    * <p>那一页挑一张就发 C2S 并关回来；这里回读一次，让按钮文字上的「当前那张」跟上
    * （方块实体同步到客户端可能晚一两 tick，所以回到本界面时 init() 还会再 refreshAds()）。
    */
   private void openAdImage() {
      if (this.minecraft != null) {
         this.refreshAds();
         this.minecraft.setScreen(new PidsXiamenAdImageScreen(this, this.dataPos));
      }
   }

   private static String readMessage(PidsXiamenBlockEntity pids, int index) {
      try {
         String text = pids.getMessage(index);
         return text == null ? "" : text;
      } catch (Throwable var3) {
         return "";
      }
   }

   private static boolean readHideArrival(PidsXiamenBlockEntity pids, int index) {
      try {
         return pids.getHideArrival(index);
      } catch (Throwable var3) {
         return false;
      }
   }

   private static int parsePage(String text, int fallback) {
      try {
         return Math.max(0, Integer.parseInt(text.trim()) - 1);
      } catch (Throwable var3) {
         return fallback;
      }
   }

   private void sendToServer() {
      try {
         if (this.selectAll != null && this.selectAll.selected()) {
            this.platformIds.clear();
         }

         int page;
         String[] messages;
         boolean[] hideArrival;
         label41: {
            page = this.pageInput == null ? this.displayPage : parsePage(this.pageInput.getValue(), this.displayPage);
            Minecraft client = Minecraft.getInstance();
            if (client.level != null) {
               BlockEntity maxArrivals = client.level.getBlockEntity(this.dataPos);
               if (maxArrivals instanceof PidsXiamenBlockEntity) {
                  PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)maxArrivals;
                  int maxArrivalsLted = Math.max(0, pids.getMaxArrivals());
                  int lines = Math.max(1, pids.getLinesPerArrival());
                  messages = new String[maxArrivalsLted * lines];

                  for(int i = 0; i < messages.length; ++i) {
                     messages[i] = readMessage(pids, i);
                  }

                  hideArrival = new boolean[maxArrivalsLted];
                  int i = 0;

                  while(true) {
                     if (i >= maxArrivalsLted) {
                        break label41;
                     }

                     hideArrival[i] = readHideArrival(pids, i);
                     ++i;
                  }
               }
            }

            messages = new String[0];
            hideArrival = new boolean[0];
         }

         PacketTrainDataGuiClient.sendPIDSConfigC2S(this.dataPos, this.partnerPos, messages, hideArrival, this.platformIds, page);
      } catch (Throwable var9) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not send the config", var9);
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      drawString(matrices, this.font, tr("gui.mtrlte.pids_xiamen.platforms", this.platformIds.size()), this.colX, this.platformY - 12, 11579568);
      if (!this.hasStation) {
         drawString(matrices, this.font, tr("gui.mtrlte.pids_xiamen.no_station"), this.colX, this.noStationY, 16752029);
      }

      drawString(matrices, this.font, tr("gui.mtrlte.pids_xiamen.display_page"), this.colX, this.pageY + 6, 16777215);
      super.render(matrices, mouseX, mouseY, delta);
      drawCenteredString(matrices, this.font, this.title, this.width / 2, 24, 16777215);
      drawCenteredString(matrices, this.font, tr("gui.mtrlte.pids_xiamen.hint"), this.width / 2, 40, 9474192);
      drawCenteredString(matrices, this.font, tr("hint.author"), this.width / 2, this.height - 14, 11579568);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      int page = this.pageInput == null ? this.displayPage : parsePage(this.pageInput.getValue(), this.displayPage);
      boolean changed = page != this.initialPage || !this.platformIds.equals(this.initialPlatforms);
      if (changed) {
         this.sendToServer();
      }

      if (this.minecraft != null) {
         this.minecraft.setScreen((Screen)null);
      }

   }
}
