package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.LinkedHashMap;
import java.util.Map;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import dev.js.mtrheadlight.forge.platform.Ticks;
import dev.js.mtrheadlight.forge.platform.Hud;

public final class XiamenEsbClient {
   private static final int COLOR = 16733525;
   private static final int COLOR_RECOVERED = -11141291;
   private static final long RECOVERED_MILLIS = 5000L;
   private static long recoveredUntil;
   private static final int BASE_Y_OFFSET = 59;
   private static final int LINE_HEIGHT = 12;
   private static final Map<Long, String> ALERTS = new LinkedHashMap();
   private static boolean clientRegistered;

   private XiamenEsbClient() {
   }

   public static void register() {
      if (!clientRegistered) {
         clientRegistered = true;

         try {
            Net.registerClient(XiamenEsbNet.CHANNEL, (client, buf) -> {
               byte kind = buf.readByte();
               long platformId;
               String text;
               long[] ids;
               String[] texts;
               if (kind == 0) {
                  platformId = buf.readLong();
                  text = buf.readUtf(32767);
                  ids = null;
                  texts = null;
               } else if (kind == 1) {
                  platformId = buf.readLong();
                  text = null;
                  ids = null;
                  texts = null;
               } else {
                  if (kind != 2) {
                     return;
                  }

                  int count = buf.readVarInt();
                  ids = new long[count];
                  texts = new String[count];

                  for(int i = 0; i < count; ++i) {
                     ids[i] = buf.readLong();
                     texts[i] = buf.readUtf(32767);
                  }

                  platformId = 0L;
                  text = null;
               }

               client.execute(() -> apply(kind, platformId, text, ids, texts));
            });
         } catch (Throwable var4) {
            LteLog.LOGGER.warn("[lte] esb alert channel unavailable on the client", var4);
         }

         try {
            Net.onDisconnect(() -> {
               ALERTS.clear();
               recoveredUntil = 0L;
            });
         } catch (Throwable var3) {
            LteLog.LOGGER.debug("[lte] esb alert disconnect hook unavailable", var3);
         }

         try {
            Hud.register(XiamenEsbClient::render);
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] esb alert hud renderer unavailable", var2);
         }

         try {
            Ticks.client((client) -> {
               if (client.level == null && (!ALERTS.isEmpty() || recoveredUntil != 0L)) {
                  ALERTS.clear();
                  recoveredUntil = 0L;
               }

            });
         } catch (Throwable var1) {
            LteLog.LOGGER.debug("[lte] esb alert tick hook unavailable", var1);
         }

      }
   }

   private static void apply(byte kind, long platformId, String text, long[] ids, String[] texts) {
      Long key = platformId;
      if (kind == 0) {
         ALERTS.put(key, text == null ? "" : text);
      } else if (kind == 1) {
         ALERTS.remove(key);
         recoveredUntil = System.currentTimeMillis() + 5000L;
      } else if (kind == 2) {
         ALERTS.clear();
         recoveredUntil = 0L;
         if (ids != null && texts != null) {
            for(int i = 0; i < ids.length && i < texts.length; ++i) {
               ALERTS.put(ids[i], texts[i] == null ? "" : texts[i]);
            }
         }
      }

   }

   private static void render(GuiGraphics context, float tickDelta) {
      boolean recovered = recoveredUntil != 0L && System.currentTimeMillis() < recoveredUntil;
      if (!ALERTS.isEmpty() || recovered) {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.player != null && !client.options.hideGui) {
            Font textRenderer = client.font;
            int centerX = context.guiWidth() / 2;
            int y = context.guiHeight() - 59;

            for(String line : ALERTS.values()) {
               if (line != null && !line.isEmpty()) {
                  context.drawCenteredString(textRenderer, Component.literal(line), centerX, y, 16733525);
               }
               y -= 12;
            }

            if (recovered) {
               context.drawCenteredString(textRenderer, Component.literal("\u5df2\u6062\u590d\u8fd0\u884c"), centerX, y, -11141291);
            }

         }
      }
   }
}
