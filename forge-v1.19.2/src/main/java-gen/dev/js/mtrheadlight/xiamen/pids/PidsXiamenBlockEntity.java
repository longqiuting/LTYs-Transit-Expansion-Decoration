package dev.js.mtrheadlight.xiamen.pids;

import java.util.Arrays;
import java.util.List;
import mtr.data.IPIDS.TileEntityPIDS;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class PidsXiamenBlockEntity extends TileEntityPIDS {
   private static final String ADVERTISEMENT_INDEX_TAG = "xiamen_advertisement_index";
   private static final String AD_CATEGORIES_TAG = "xiamen_ad_categories";
   private static final String AD_IMAGE_TAG = "xiamen_ad_image";
   private static final int MAX_AD_IMAGE = 256;
   private int advertisementIndex;
   private long[] adCategories;
   /**
    * 玩家单独挑的<b>一张</b>广告（{@code PidsXiamenAds.Ad#image()} 的字符串）；空 = 按分类播。
    *
    * <p>它和 {@link #adCategories} 互斥：勾分类会清掉这张，挑这张会清掉分类 ——
    * 「分类」是轮播一组，「单张」是只播它，两者不能同时生效。
    */
   private String adImage;
   private final PidsXiamenBlock.Kind kind;

   public PidsXiamenBlockEntity(BlockPos pos, BlockState state) {
      super(PidsXiamenObjects.entityType(), pos, state);
      this.kind = kindOf(state);
   }

   private static PidsXiamenBlock.Kind kindOf(BlockState state) {
      if (state != null) {
         Block block = state.getBlock();
         if (block instanceof PidsXiamenBlock pidsBlock) {
            return pidsBlock.kind();
         }
      }

      return PidsXiamenBlock.Kind.METRO;
   }

   protected PidsXiamenBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, PidsXiamenBlock.Kind kind) {
      super(type, pos, state);
      this.kind = kind == null ? PidsXiamenBlock.Kind.METRO : kind;
   }

   public int getMaxArrivals() {
      return PidsXiamenLayout.rowsOf(this.kind == PidsXiamenBlock.Kind.BRT);
   }

   public int getLinesPerArrival() {
      return 1;
   }

   public int getAdvertisementIndex() {
      return this.advertisementIndex;
   }

   public void setAdvertisementIndex(int index) {
      this.advertisementIndex = Math.max(0, index);
      this.setChanged();
   }

   public long[] getAdCategories() {
      long[] value = this.adCategories;
      return value == null ? new long[0] : (long[])value.clone();
   }

   /** 这块屏是否被刷子单独配过广告（{@code false} = 吃默认分类 / 全局覆盖）。 */
   public boolean hasOwnAdSelection() {
      long[] value = this.adCategories;
      return value != null && value.length > 0 || this.hasAdImage();
   }

   /** 单独挑的那张广告；空串 = 没挑（按分类播）。 */
   public String getAdImage() {
      String value = this.adImage;
      return value == null ? "" : value;
   }

   /**
    * 单独挑一张广告（{@code PidsXiamenAds.Ad#image()} 的字符串）；空 / {@code null} = 取消。
    *
    * <p>挑了单张就把分类清空（两者互斥）。
    */
   public void setAdImage(String image) {
      String clean = normalizeImage(image);
      this.adImage = clean;
      if (clean != null) {
         this.adCategories = null;
      }

      this.setChanged();
   }

   private boolean hasAdImage() {
      String value = this.adImage;
      return value != null && !value.isEmpty();
   }

   /** 空 / 全空白 → {@code null}；否则截到 256 字符（和网络包的上限一致）。 */
   private static String normalizeImage(String image) {
      if (image == null) {
         return null;
      } else {
         String trimmed = image.trim();
         if (trimmed.isEmpty()) {
            return null;
         } else {
            return trimmed.length() > 256 ? trimmed.substring(0, 256) : trimmed;
         }
      }
   }

   /**
    * 这块屏此刻要播的广告。
    *
    * <p>先看单张：{@code xiamen_ad_image} 非空且能在广告表里解析到 → 就它（一张 = 不轮播）；
    * 解析不到（资源包里那张图被换掉了）→ 退回分类，别让屏上一片空白。
    * 否则按勾选的分类拼接（没勾 = 默认分类）。
    */
   public List<PidsXiamenAds.Ad> getAds() {
      if (this.hasAdImage()) {
         PidsXiamenAds.Ad ad = PidsXiamenAds.adWithImage(this.adImage);
         if (ad != null) {
            return java.util.Collections.singletonList(ad);
         }
      }

      return PidsXiamenAds.adsFor(this.adCategories);
   }

   /**
    * 勾选的分类；{@code null} / 空数组 = 回到默认分类。顺序保留、重复去掉。
    * 勾分类 = 回到「按分类轮播」，所以会清掉单张（两者互斥）。
    */
   public void setAdCategories(long[] ids) {
      if (ids != null && ids.length != 0) {
         long[] clean = Arrays.stream(ids).distinct().toArray();
         this.adCategories = clean.length == 0 ? null : clean;
      } else {
         this.adCategories = null;
      }

      if (this.adCategories != null) {
         this.adImage = null;
      }

      this.setChanged();
   }

   public void readCompoundTag(CompoundTag nbt) {
      super.readCompoundTag(nbt);
      this.advertisementIndex = nbt.contains("xiamen_advertisement_index") ? nbt.getInt("xiamen_advertisement_index") : 0;
      this.adCategories = nbt.contains("xiamen_ad_categories") ? nbt.getLongArray("xiamen_ad_categories") : null;
      this.adImage = nbt.contains("xiamen_ad_image") ? nbt.getString("xiamen_ad_image") : null;
   }

   public void writeCompoundTag(CompoundTag nbt) {
      super.writeCompoundTag(nbt);
      nbt.putInt("xiamen_advertisement_index", this.advertisementIndex);
      if (this.adCategories != null && this.adCategories.length > 0) {
         nbt.putLongArray("xiamen_ad_categories", this.adCategories);
      }

      if (this.hasAdImage()) {
         nbt.putString("xiamen_ad_image", this.adImage);
      }

   }
}
