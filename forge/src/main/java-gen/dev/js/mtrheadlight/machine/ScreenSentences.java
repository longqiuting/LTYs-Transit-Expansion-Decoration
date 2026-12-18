package dev.js.mtrheadlight.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ScreenSentences {
   public static final long FIXED_SLOT_MS = 5000L;
   public static final long FANCY_ERASE_MS = 900L;
   public static final long FANCY_FADE_MS = 900L;
   public static final long FUZHOU_FANCY_ERASE_MS = 1800L;
   private static final Pattern BRACKETED = Pattern.compile("\\[([^\\]]*)\\]");

   private ScreenSentences() {
   }

   public static List<String> parse(String raw) {
      List<String> out = new ArrayList();
      if (raw != null && !raw.isBlank()) {
         Matcher matcher = BRACKETED.matcher(raw);

         while(matcher.find()) {
            String sentence = matcher.group(1).trim();
            if (!sentence.isEmpty()) {
               out.add(sentence);
            }
         }

         if (out.isEmpty()) {
            String single = raw.trim();
            if (!single.isEmpty()) {
               out.add(single);
            }
         }

         return out;
      } else {
         return out;
      }
   }

   public static int fixedIndex(int count, long nowMs) {
      return count <= 0 ? 0 : (int)(nowMs / 5000L % (long)count);
   }

   public static long fixedElapsed(long nowMs) {
      return Math.floorMod(nowMs, 5000L);
   }

   public static float fancyAlpha(long elapsed) {
      return elapsed >= 900L ? 1.0F : Math.max(0.0F, Math.min(1.0F, (float)elapsed / 900.0F));
   }

   public static float fancyVisibleTop(long elapsed) {
      return fancyVisibleTop(elapsed, 900L);
   }

   public static float fancyVisibleTop(long elapsed, long eraseMs) {
      long start = 5000L - eraseMs;
      if (elapsed <= start) {
         return 1.0F;
      } else {
         float p = Math.max(0.0F, Math.min(1.0F, (float)(elapsed - start) / (float)eraseMs));
         return 1.0F - p;
      }
   }

   public static long fancyEraseStart(long eraseMs) {
      return 5000L - eraseMs;
   }
}
