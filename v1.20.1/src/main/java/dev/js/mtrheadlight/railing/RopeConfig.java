// 隔离栏绳索的自定义配置（每玩家一份）：颜色 / 自定义图标与宽高间距 / 下垂。
package dev.js.mtrheadlight.railing;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;

/**
 * 一根绳索的渲染参数（纯数据，不碰方块 / 世界 / 网络）。
 *
 * <ul>
 *   <li>{@link #color} —— 绳索带颜色 {@code 0xRRGGBB}，默认 {@code 0x000000} 纯黑；</li>
 *   <li>{@link #icon} —— 已加载的资源包图片 id（任意 namespace 下的 png / jpg / jpeg / gif，
 *       如 {@code minecraft:textures/item/apple.png}），空串 = 不用资源包图标；</li>
 *   <li>{@link #iconUrl} —— 网络图床图片 URL（仅 http / https，png / jpg / gif 含动图）；
 *       非空时渲染优先用它，空串 = 不用网络图；</li>
 *   <li>{@link #iconWidth} / {@link #iconHeight} —— 图标宽高（格），各自 0.05..{@value #MAX_SIZE}；</li>
 *   <li>{@link #lockAspect} —— 锁定比例：改宽按原图比例算高；</li>
 *   <li>{@link #spacing} —— 两图标之间的空白（格），0..{@value #MAX_SPACING}，默认 0.5；</li>
 *   <li>{@link #sag} —— 下垂参数（格），0..{@value #MAX_SAG}，0 = 无下垂，默认 0。</li>
 * </ul>
 */
public final class RopeConfig {

    /** 图标单边最大尺寸（格）。 */
    public static final double MAX_SIZE = 50.0D;
    /** 图标单边最小尺寸（格）。 */
    public static final double MIN_SIZE = 0.05D;
    /** 间距范围（格）。 */
    public static final double MAX_SPACING = 50.0D;
    /** 下垂范围（格）。 */
    public static final double MAX_SAG = 10.0D;
    /** 默认间距。 */
    public static final double DEFAULT_SPACING = 0.5D;
    /** 网络图床 URL 最大长度。 */
    public static final int MAX_URL_LENGTH = 2048;
    /** 资源包图标 id 最大长度。 */
    public static final int MAX_ICON_LENGTH = 256;

    private static final String TAG_COLOR = "Color";
    private static final String TAG_ICON = "Icon";
    private static final String TAG_ICON_URL = "IconUrl";
    private static final String TAG_ICON_W = "IconWidth";
    private static final String TAG_ICON_H = "IconHeight";
    private static final String TAG_LOCK = "LockAspect";
    private static final String TAG_SPACING = "Spacing";
    private static final String TAG_SAG = "Sag";

    /** 绳索带颜色（0xRRGGBB），默认纯黑。 */
    public int color = 0x000000;
    /** 资源包图标 id（任意 namespace 下的已加载图片），空串 = 不用资源包图标。 */
    public String icon = "";
    /** 网络图床 URL（仅 http/https），非空时优先于 {@link #icon}。 */
    public String iconUrl = "";
    /** 图标宽（格）。 */
    public double iconWidth = 0.1D;
    /** 图标高（格）。 */
    public double iconHeight = 0.1D;
    /** 锁定原图比例。 */
    public boolean lockAspect = true;
    /** 两图标之间的空白（格）。 */
    public double spacing = DEFAULT_SPACING;
    /** 下垂参数（格，0 = 无下垂）。 */
    public double sag = 0.0D;

    public RopeConfig() {
    }

    public RopeConfig copy() {
        final RopeConfig out = new RopeConfig();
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

    /** 压回合法范围（坏数据 / 手改包都在两端过这一道）。 */
    public void clamp() {
        this.color &= 0xFFFFFF;
        if (this.icon == null) {
            this.icon = "";
        }
        if (this.icon.length() > MAX_ICON_LENGTH) {
            this.icon = this.icon.substring(0, MAX_ICON_LENGTH);
        }
        this.iconUrl = sanitizeUrl(this.iconUrl);
        this.iconWidth = clampFinite(this.iconWidth, 0.1D, MIN_SIZE, MAX_SIZE);
        this.iconHeight = clampFinite(this.iconHeight, 0.1D, MIN_SIZE, MAX_SIZE);
        this.spacing = clampFinite(this.spacing, DEFAULT_SPACING, 0.0D, MAX_SPACING);
        this.sag = clampFinite(this.sag, 0.0D, 0.0D, MAX_SAG);
    }

    private static double clampFinite(final double value, final double fallback,
                                      final double min, final double max) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, value));
    }

    /** 是否是 http:// / https:// 链接（大小写不敏感，只做前缀判断）。 */
    public static boolean isHttpUrl(final String value) {
        if (value == null) {
            return false;
        }
        final String s = value.trim();
        return s.regionMatches(true, 0, "http://", 0, 7) || s.regionMatches(true, 0, "https://", 0, 8);
    }

    /** 压掉非法 URL：只留 http(s)、无空白/控制字符、限长。 */
    private static String sanitizeUrl(final String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim();
        if (s.length() > MAX_URL_LENGTH) {
            s = s.substring(0, MAX_URL_LENGTH);
        }
        if (!isHttpUrl(s)) {
            return "";
        }
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c <= 0x20 || c == 0x7F) {
                return "";
            }
        }
        return s;
    }

    // ------------------------------------------------------------------ NBT

    public void writeNbt(final NbtCompound nbt) {
        nbt.putInt(TAG_COLOR, this.color & 0xFFFFFF);
        nbt.putString(TAG_ICON, this.icon == null ? "" : this.icon);
        nbt.putString(TAG_ICON_URL, this.iconUrl == null ? "" : this.iconUrl);
        nbt.putDouble(TAG_ICON_W, this.iconWidth);
        nbt.putDouble(TAG_ICON_H, this.iconHeight);
        nbt.putBoolean(TAG_LOCK, this.lockAspect);
        nbt.putDouble(TAG_SPACING, this.spacing);
        nbt.putDouble(TAG_SAG, this.sag);
    }

    public static RopeConfig readNbt(final NbtCompound nbt) {
        final RopeConfig out = new RopeConfig();
        if (nbt == null) {
            return out;
        }
        if (nbt.contains(TAG_COLOR)) {
            out.color = nbt.getInt(TAG_COLOR) & 0xFFFFFF;
        }
        if (nbt.contains(TAG_ICON)) {
            out.icon = nbt.getString(TAG_ICON);
        }
        if (nbt.contains(TAG_ICON_URL)) {
            out.iconUrl = nbt.getString(TAG_ICON_URL);
        }
        if (nbt.contains(TAG_ICON_W)) {
            out.iconWidth = nbt.getDouble(TAG_ICON_W);
        } else if (nbt.contains(TAG_ICON_W, 5)) { // 兼容浮点 tag（旧/手改存档）
            out.iconWidth = nbt.getFloat(TAG_ICON_W);
        }
        if (nbt.contains(TAG_ICON_H)) {
            out.iconHeight = nbt.getDouble(TAG_ICON_H);
        } else if (nbt.contains(TAG_ICON_H, 5)) {
            out.iconHeight = nbt.getFloat(TAG_ICON_H);
        }
        if (nbt.contains(TAG_LOCK)) {
            out.lockAspect = nbt.getBoolean(TAG_LOCK);
        }
        if (nbt.contains(TAG_SPACING)) {
            out.spacing = nbt.getDouble(TAG_SPACING);
        } else if (nbt.contains(TAG_SPACING, 5)) {
            out.spacing = nbt.getFloat(TAG_SPACING);
        }
        if (nbt.contains(TAG_SAG)) {
            out.sag = nbt.getDouble(TAG_SAG);
        } else if (nbt.contains(TAG_SAG, 5)) {
            out.sag = nbt.getFloat(TAG_SAG);
        }
        out.clamp();
        return out;
    }

    // ------------------------------------------------------------------ 网络

    public void writeBuf(final PacketByteBuf buf) {
        buf.writeInt(this.color & 0xFFFFFF);
        buf.writeString(this.icon == null ? "" : this.icon, MAX_ICON_LENGTH);
        buf.writeString(this.iconUrl == null ? "" : this.iconUrl, MAX_URL_LENGTH);
        buf.writeDouble(this.iconWidth);
        buf.writeDouble(this.iconHeight);
        buf.writeBoolean(this.lockAspect);
        buf.writeDouble(this.spacing);
        buf.writeDouble(this.sag);
    }

    public static RopeConfig readBuf(final PacketByteBuf buf) {
        final RopeConfig out = new RopeConfig();
        out.color = buf.readInt() & 0xFFFFFF;
        out.icon = buf.readString(MAX_ICON_LENGTH);
        out.iconUrl = buf.readString(MAX_URL_LENGTH);
        out.iconWidth = buf.readDouble();
        out.iconHeight = buf.readDouble();
        out.lockAspect = buf.readBoolean();
        out.spacing = buf.readDouble();
        out.sag = buf.readDouble();
        out.clamp();
        return out;
    }
}
