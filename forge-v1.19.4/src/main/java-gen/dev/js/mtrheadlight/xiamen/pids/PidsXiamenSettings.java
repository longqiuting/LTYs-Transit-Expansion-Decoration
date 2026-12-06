package dev.js.mtrheadlight.xiamen.pids;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.js.mtrheadlight.LteLog;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import dev.js.mtrheadlight.forge.platform.Env;

public final class PidsXiamenSettings {
   private static final String FILE_NAME = "lte_xiamen_pids.json";
   private static final Gson GSON = (new GsonBuilder()).setPrettyPrinting().create();
   private static volatile boolean localTime = true;
   private static volatile boolean arriving = true;
   private static volatile boolean advertisements = true;
   private static volatile boolean lineStrip = true;
   /** 全局广告集是否**强制**覆盖单屏自己勾的分类（默认关）。 */
   private static volatile boolean forceAdSet;
   /** BRT 竖排框「开往 X 站」里的「站」显不显示（默认 false = 显示）。只换模板，不裁站名。 */
   private static volatile boolean hideStationSuffix;
   private static volatile boolean loaded;

   private PidsXiamenSettings() {
   }

   private static Path file() {
      return Env.configDir().resolve("lte_xiamen_pids.json");
   }

   public static boolean localTime() {
      load();
      return localTime;
   }

   public static boolean arriving() {
      load();
      return arriving;
   }

   public static boolean advertisements() {
      load();
      return advertisements;
   }

   public static void setLocalTime(boolean on) {
      localTime = on;
      save();
   }

   public static void setArriving(boolean on) {
      arriving = on;
      save();
   }

   public static void setAdvertisements(boolean on) {
      advertisements = on;
      save();
   }

   public static boolean lineStrip() {
      load();
      return lineStrip;
   }

   public static void setLineStrip(boolean on) {
      lineStrip = on;
      save();
   }

   /** PIDS 站名结尾的「站」/ Station 隐不隐藏（默认 false = 显示）。 */
   public static boolean hideStationSuffix() {
      load();
      return hideStationSuffix;
   }

   public static void setHideStationSuffix(boolean on) {
      hideStationSuffix = on;
      save();
   }

   /** 全局广告集是否**强制**覆盖（无视单屏自己勾的分类）。默认关。 */
   public static boolean forceAdSet() {
      load();
      return forceAdSet;
   }

   public static void setForceAdSet(boolean on) {
      forceAdSet = on;
      save();
   }

   /**
    * 一块屏这一帧实际要播的广告表。两层，前面的盖后面的：
    * <ol>
    *   <li><b>全局广告集</b>（{@link PidsAdSetCache#activeAds()}）：仪表板里「其他 → 全局广告集」
    *       配的那一组有序图片。开着且有至少一张图能解析 → 没单独配过的屏直接听它；
    *       配过的屏（{@code perScreen}）只有开了「强制覆盖」才被盖掉；</li>
    *   <li>这块屏自己的（{@code PidsXiamenBlockEntity#getAds()}）。</li>
    * </ol>
    */
   public static List<PidsXiamenAds.Ad> applyAdOverride(List<PidsXiamenAds.Ad> own, boolean perScreen) {
      List<PidsXiamenAds.Ad> set = PidsAdSetCache.activeAds();
      boolean hasSet = set != null && !set.isEmpty();
      // 全局广告集生效时：没单独配过的屏自然听它；配过的屏只有开了「强制覆盖」才被盖掉。
      return hasSet && (!perScreen || forceAdSet) ? set : own;
   }

   private static void load() {
      if (!loaded) {
         loaded = true;

         try {
            Path path = file();
            if (Files.isRegularFile(path, new LinkOption[0])) {
               Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8);

               label77: {
                  try {
                     JsonObject json = (JsonObject)GSON.fromJson(reader, JsonObject.class);
                     if (json == null) {
                        break label77;
                     }

                     localTime = bool(json, "localTime", localTime);
                     arriving = bool(json, "arriving", arriving);
                     advertisements = bool(json, "advertisements", advertisements);
                     lineStrip = bool(json, "lineStrip", lineStrip);
                     hideStationSuffix = bool(json, "hideStationSuffix", hideStationSuffix);
                     forceAdSet = bool(json, "forceAdSet", forceAdSet);
                  } catch (Throwable var5) {
                     if (reader != null) {
                        try {
                           reader.close();
                        } catch (Throwable var4) {
                           var5.addSuppressed(var4);
                        }
                     }

                     throw var5;
                  }

                  if (reader != null) {
                     reader.close();
                  }

                  LteLog.LOGGER.info("[lte] xiamen pids settings: localTime={} arriving={} ads={} lineStrip={}", new Object[]{localTime, arriving, advertisements, lineStrip});
                  return;
               }

               if (reader != null) {
                  reader.close();
               }

            }
         } catch (Throwable var6) {
            LteLog.LOGGER.warn("[lte] xiamen pids settings: could not read {}", "lte_xiamen_pids.json", var6);
         }
      }
   }

   private static boolean bool(JsonObject json, String key, boolean fallback) {
      try {
         return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : fallback;
      } catch (Throwable var4) {
         return fallback;
      }
   }

   private static String string(JsonObject json, String key, String fallback) {
      try {
         if (json.has(key) && !json.get(key).isJsonNull()) {
            String value = json.get(key).getAsString();
            return value != null && !value.isBlank() ? value : fallback;
         } else {
            return fallback;
         }
      } catch (Throwable var4) {
         return fallback;
      }
   }

   public static void save() {
      try {
         Path path = file();
         Path parent = path.getParent();
         if (parent != null) {
            Files.createDirectories(parent);
         }

         JsonObject json = new JsonObject();
         json.addProperty("localTime", localTime);
         json.addProperty("arriving", arriving);
         json.addProperty("advertisements", advertisements);
         json.addProperty("lineStrip", lineStrip);
         json.addProperty("hideStationSuffix", hideStationSuffix);
         json.addProperty("forceAdSet", forceAdSet);

         Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8);

         try {
            GSON.toJson(json, writer);
         } catch (Throwable var7) {
            if (writer != null) {
               try {
                  writer.close();
               } catch (Throwable var6) {
                  var7.addSuppressed(var6);
               }
            }

            throw var7;
         }

         if (writer != null) {
            writer.close();
         }
      } catch (Throwable var8) {
         LteLog.LOGGER.warn("[lte] xiamen pids settings: could not write {}", "lte_xiamen_pids.json", var8);
      }

   }
}
