package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenRouteScope;
import dev.js.mtrheadlight.xiamen.sign.WallSignLogos;
import mtr.client.ClientCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import java.util.function.Supplier;

/**
 * 给<b>我们自己的</b>线路图纹理单独开一个缓存键，避免和 MTR 原版屏蔽门的图互相顶掉。
 *
 * <h2>为什么需要</h2>
 * <p>MTR 的纹理缓存（{@code ClientCache#getRouteMap / #getDirectionArrow}）按
 * <b>{@code platformId + 面板参数}</b> 做 key（javap 3.6.4.2 / 1.20.1）：</p>
 * <pre>
 *   getRouteMap:       ldc  "route_map_%s_%s_%s_%s_%s"        → String.format → getResource(key, …)
 *   getDirectionArrow: ldc  "direction_arrow_%s_%s_…_%s"      → String.format → getResource(key, …)
 * </pre>
 * <p>同一个站台上如果既有我们的吊板 / 玻璃、又有 MTR 自己那块 PSD 吊板，两者的平台 id 和几何参数
 * 完全一样 → 谁先生成，另一块就显示谁那张图。所以这里在<b>我们渲染</b>时给 key 加一个后缀
 * （{@link XiamenRouteScope#cacheKeySuffix()}），两张图各自缓存、互不干扰；MTR 那块拿到的还是
 * 原来的 key，行为和以前一字不差。</p>
 *
 * <p>只拦 {@code String.format}（JDK 方法，开发 / 生产字节码一致，注解处理器能当场校验目标），
 * 与 {@code RenderPsdDoorTextureMixin} 是同一个思路。注入丢失时 {@code defaultRequire: 0} +
 * {@code required: false} 兜底 —— 最坏情况和不加这个 mixin 一样，不会崩。</p>
 */
@Mixin(value = ClientCache.class, remap = false)
public abstract class RouteMapCacheKeyMixin {

    /**
     * 把「算 key 时的品牌 / 部件 / 方向」包进纹理生成任务里：MTR 把生成丢到别的线程，
     * 不这么做的话深圳和厦门会互相串图（同一个站台上两种门时尤其明显）。
     */
    @ModifyVariable(method = "getResource", at = @At("HEAD"), argsOnly = true, index = 2, remap = false,
            require = 0)
    private Supplier<?> lte$wrapSupplier(final Supplier<?> supplier) {
        if (!XiamenRouteScope.active() || XiamenRouteScope.brand() == null) {
            return supplier;
        }
        final String brand = XiamenRouteScope.brand();
        final String kind = XiamenRouteScope.kind();
        LteLog.LOGGER.info("[lte] route map supplier wrapped: brand={} kind={}", brand, kind);
        final int direction = XiamenRouteScope.arrowDirection();
        return () -> XiamenRouteScope.callWith(brand, kind, direction, supplier);
    }

    /** 渲染线程上记下「这一次 getRouteMap 请求是哪个品牌/部件」（出图在别的线程，按参数反查）。 */
    @Inject(method = "getRouteMap", at = @At("HEAD"), remap = false, require = 0)
    private void lte$rememberRequest(final long platformId, final boolean vertical, final boolean flip,
                                     final float aspectRatio, final boolean transparentWhite,
                                     final CallbackInfo ci) {
        if (XiamenRouteScope.active()) {
            XiamenRouteScope.rememberRequest(platformId, vertical, flip, aspectRatio,
                    XiamenRouteScope.brand(), XiamenRouteScope.kind());
        }
    }

    /** {@code route_map_…} / {@code direction_arrow_…} / {@code station_name_entrance_…} 的 key：我们的加后缀。 */
    @Redirect(
            method = {"getRouteMap", "getDirectionArrow", "getStationNameEntrance"},
            at = @At(value = "INVOKE", target = "Ljava/lang/String;format", remap = false),
            remap = false)
    private String lte$scopedKey(final String format, final Object[] args) {
        final String key = String.format(format, args);
        if (XiamenRouteScope.active() && args.length > 0 && args[0] instanceof Long) {
            XiamenRouteScope.rememberPlatform(((Long) args[0]).longValue(),
                    XiamenRouteScope.brand(), XiamenRouteScope.kind());
        }
        final String suffix = XiamenRouteScope.cacheKeySuffix() + WallSignLogos.cacheKeySuffix();
        return suffix.isEmpty() ? key : key + suffix;
    }
}
