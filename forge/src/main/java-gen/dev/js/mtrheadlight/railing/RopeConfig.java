package dev.js.mtrheadlight.railing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

public final class RopeConfig {
   public static final double MAX_SIZE = 50.0D;
   public static final double MIN_SIZE = 0.05D;
   public static final double MAX_SPACING = 50.0D;
   public static final double MAX_SAG = 10.0D;
   public static final double DEFAULT_SPACING = 0.5D;
   public static final int MAX_URL_LENGTH = 2048;
   public static final int MAX_ICON_LENGTH = 256;
   private static final String TAG_COLOR = "Color";
   private static final String TAG_ICON = "Icon";
   private static final String TAG_ICON_URL = "IconUrl";
   private static final String TAG_ICON_W = "IconWidth";
   private static final String TAG_ICON_H = "IconHeight";
   private static final String TAG_LOCK = "LockAspect";
   private static final String TAG_SPACING = "Spacing";
   private static final String TAG_SAG = "Sag";
   public int color = 0;
   public String icon = "";
   public String iconUrl = "";
   public double iconWidth = 0.1D;
   public double iconHeight = 0.1D;
   public boolean lockAspect = true;
   public double spacing = 0.5D;
   public double sag = 0.0D;

   public RopeConfig copy() {
      RopeConfig out = new RopeConfig();
      out.color = this.color;
      out.icon = this.icon;
      out.iconUrl = this.iconUrl;
      out.iconWidth = this.iconWidth;
      out.iconHeight = this.iconHeight;
      out.lockAspect = this.lockAspect;
      out.spacing = this.spacing;
      out.sag = this.sag;
      out.clamp();
      return out;
   }

   public void clamp() {
      this.color &= 16777215;
      if (this.icon == null) {
         this.icon = "";
      }

      if (this.icon.length() > 256) {
         this.icon = this.icon.substring(0, 256);
      }

      this.iconUrl = sanitizeUrl(this.iconUrl);
      this.iconWidth = clampFinite(this.iconWidth, 0.1D, 0.05D, 50.0D);
      this.iconHeight = clampFinite(this.iconHeight, 0.1D, 0.05D, 50.0D);
      this.spacing = clampFinite(this.spacing, 0.5D, 0.0D, 50.0D);
      this.sag = clampFinite(this.sag, 0.0D, 0.0D, 10.0D);
   }

   private static double clampFinite(double value, double fallback, double min, double max) {
      return !Double.isFinite(value) ? fallback : Math.max(min, Math.min(max, value));
   }

   public static boolean isHttpUrl(String value) {
      if (value == null) {
         return false;
      } else {
         String s = value.trim();
         return s.regionMatches(true, 0, "http://", 0, 7) || s.regionMatches(true, 0, "https://", 0, 8);
      }
   }

   private static String sanitizeUrl(String raw) {
      if (raw == null) {
         return "";
      } else {
         String s = raw.trim();
         if (s.length() > 2048) {
            s = s.substring(0, 2048);
         }

         if (!isHttpUrl(s)) {
            return "";
         } else {
            for(int i = 0; i < s.length(); ++i) {
               char c = s.charAt(i);
               if (c <= ' ' || c == 127) {
                  return "";
               }
            }

            return s;
         }
      }
   }

   public void writeNbt(CompoundTag nbt) {
      nbt.putInt("Color", this.color & 16777215);
      nbt.putString("Icon", this.icon == null ? "" : this.icon);
      nbt.putString("IconUrl", this.iconUrl == null ? "" : this.iconUrl);
      nbt.putDouble("IconWidth", this.iconWidth);
      nbt.putDouble("IconHeight", this.iconHeight);
      nbt.putBoolean("LockAspect", this.lockAspect);
      nbt.putDouble("Spacing", this.spacing);
      nbt.putDouble("Sag", this.sag);
   }

   public static RopeConfig readNbt(CompoundTag nbt) {
      RopeConfig out = new RopeConfig();
      if (nbt == null) {
         return out;
      } else {
         if (nbt.contains("Color")) {
            out.color = nbt.getInt("Color") & 16777215;
         }

         if (nbt.contains("Icon")) {
            out.icon = nbt.getString("Icon");
         }

         if (nbt.contains("IconUrl")) {
            out.iconUrl = nbt.getString("IconUrl");
         }

         if (nbt.contains("IconWidth")) {
            out.iconWidth = nbt.getDouble("IconWidth");
         } else if (nbt.contains("IconWidth", 5)) {
            out.iconWidth = (double)nbt.getFloat("IconWidth");
         }

         if (nbt.contains("IconHeight")) {
            out.iconHeight = nbt.getDouble("IconHeight");
         } else if (nbt.contains("IconHeight", 5)) {
            out.iconHeight = (double)nbt.getFloat("IconHeight");
         }

         if (nbt.contains("LockAspect")) {
            out.lockAspect = nbt.getBoolean("LockAspect");
         }

         if (nbt.contains("Spacing")) {
            out.spacing = nbt.getDouble("Spacing");
         } else if (nbt.contains("Spacing", 5)) {
            out.spacing = (double)nbt.getFloat("Spacing");
         }

         if (nbt.contains("Sag")) {
            out.sag = nbt.getDouble("Sag");
         } else if (nbt.contains("Sag", 5)) {
            out.sag = (double)nbt.getFloat("Sag");
         }

         out.clamp();
         return out;
      }
   }

   public void writeBuf(FriendlyByteBuf buf) {
      buf.writeInt(this.color & 16777215);
      buf.writeUtf(this.icon == null ? "" : this.icon, 256);
      buf.writeUtf(this.iconUrl == null ? "" : this.iconUrl, 2048);
      buf.writeDouble(this.iconWidth);
      buf.writeDouble(this.iconHeight);
      buf.writeBoolean(this.lockAspect);
      buf.writeDouble(this.spacing);
      buf.writeDouble(this.sag);
   }

   public static RopeConfig readBuf(FriendlyByteBuf buf) {
      RopeConfig out = new RopeConfig();
      out.color = buf.readInt() & 16777215;
      out.icon = buf.readUtf(256);
      out.iconUrl = buf.readUtf(2048);
      out.iconWidth = buf.readDouble();
      out.iconHeight = buf.readDouble();
      out.lockAspect = buf.readBoolean();
      out.spacing = buf.readDouble();
      out.sag = buf.readDouble();
      out.clamp();
      return out;
   }
}
