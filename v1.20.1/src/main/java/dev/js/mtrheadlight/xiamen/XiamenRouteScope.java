// 「现在画的是不是我们自己的屏蔽门」——线路条带 / 方向面板接管的唯一开关。
package dev.js.mtrheadlight.xiamen;

import mtr.block.BlockAPGGlass;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import net.minecraft.block.BlockState;

/**
 * <b>作用域</b>：MTR 的线路图纹理是全局按 {@code platformId + 参数} 缓存的，
 * {@code RouteMapGenerator.generateRouteMap} 又是静态方法 —— 所以「换掉线路图」这件事默认会
 * 连带把 <b>MTR 原版屏蔽门</b>也换掉（v3 的 bug）。
 *
 * <h2>怎么做到“只作用于我们的方块”</h2>
 * <p>MTR 的 {@code RenderRouteBase#render} 是 {@code final} 改不了，但它每帧调用两个
 * <b>protected、非 final</b> 的钩子，而且顺序固定（javap 3.6.4.2 / 1.20.1，
 * {@code RenderRouteBase#render(T, float, MatrixStack, VertexConsumerProvider, int, int)}）：</p>
 * <pre>
 *    89-105  platformId == 0 ? return          ← 早退，getRenderType 还没被调用
 *   121-175  getTextureNumber ×2 / getShadingColor / getRenderType(BlockView, BlockPos, BlockState)
 *   482      ClientData.DATA_CACHE.getRouteMap(...)   ← 线路条带位图在这条调用链上被“下单”
 *   445/377  getDirectionArrow(...) / getStationName(...)
 *   561      renderAdditional(StoredMatrixTransformations, platformId, ...)
 * </pre>
 * <p>于是我们的渲染器子类（{@link XiamenPsdTopRenderer} / {@link XiamenApgGlassRenderer}）
 * 在 {@code getRenderType} 里 {@link #push(boolean) push(true)}、在 {@code renderAdditional} 里
 * {@link #pop() pop()}，把「这一段渲染是我们的方块」压在 ThreadLocal 上；172 与 561 之间没有任何
 * 提前 return（逐条核对过上面的字节码），所以栈一定是配平的。</p>
 *
 * <p>MTR 自己注册的 {@code RenderPSDTop / RenderAPGGlass} 实例不会走这两个覆盖方法 →
 * 线程里永远是“不是我们的” → {@link dev.js.mtrheadlight.mixin.mtr.RouteMapArtMixin} 一行都不改
 * MTR 的图，原版屏蔽门回到它本来的样子。</p>
 *
 * <h2>为什么要走 mixin 把标记带进工作线程</h2>
 * <p>{@code ClientCache#getResource} 是 {@code CompletableFuture.supplyAsync(supplier)} ——
 * 位图其实是在<b>线程池</b>上画的，ThreadLocal 传不过去。所以
 * {@link dev.js.mtrheadlight.mixin.mtr.RouteAsyncScopeMixin} 在 {@code supplyAsync} 那一刻
 * （仍在渲染线程）把标记读出来，需要时给 supplier 包一层「进池前压栈、跑完出栈」。
 * 两条 mixin + 两个渲染器覆盖方法合起来才是完整的“只作用于我们的方块”：</p>
 * <pre>
 *   render(渲染线程) → getRenderType(push) → getRouteMap → getResource
 *                                                          ↳ supplyAsync 包装（读标记）
 *   线程池 → 包装体 push → generateRouteMap / generateDirectionArrow → pop
 *   render(渲染线程) → renderAdditional(pop)
 * </pre>
 *
 * <h2>为什么还要按线程存</h2>
 * <p>渲染线程和工作线程各自有独立的栈，两边都不会串：包体里压的栈只活在那一个生成任务里，
 * 不会让同一时刻渲染线程上 MTR 自己的面板被误判。</p>
 */
public final class XiamenRouteScope {

    /** {当前压栈深度, 其中“我们的方块”的层数, 方块上的 ARROW_DIRECTION 原值 0..3}。 */
    private static final ThreadLocal<int[]> STATE = ThreadLocal.withInitial(() -> new int[3]);

    private XiamenRouteScope() {
    }

    /** 进入一次线路图渲染。{@code ours = true} 表示这次画的是本模组的屏蔽门方块。 */
    public static void push(final boolean ours) {
        final int[] state = STATE.get();
        state[0]++;
        if (ours) {
            state[1]++;
        }
    }

    /** 退出一次线路图渲染（与 {@link #push(boolean)} 严格配对；多调也不会把计数器压成负数）。 */
    public static void pop() {
        BRAND.remove();
        KIND.remove();
        final int[] state = STATE.get();
        if (state[0] > 0) {
            state[0]--;
        }
        if (state[1] > state[0]) {
            state[1] = state[0];
        }
        if (state[0] == 0) {
            state[1] = 0;
            state[2] = 0;
        }
    }

    /**
     * 记下<b>这一格方块</b>的 {@code ARROW_DIRECTION}（刷子右键 cycle 的 0/1/2/3）。
     *
     * <p>为什么非要自己记一份：MTR 调 {@code getRouteMap} 时只传
     * {@code flip = (arrowDirection == 2)}（javap {@code RenderRouteBase#render:462-482}：
     * {@code iload 20; iconst_2; if_icmpne}），也就是<b>只有方向 2 会镜像</b>；
     * 而刷子的 1 / 3 同样是“列车朝左”，条带却一点不变 —— 终点三角自然也就“没跟着翻”。
     * 我们自己把方向值带进来，条带 / 站位 / 站名 / 终点三角就都能用<b>同一条</b>镜像规则。</p>
     */
    private static final ThreadLocal<String> BRAND = new ThreadLocal<>();
    /** 线路图是在 ForkJoinPool 工作线程上生成的 —— ThreadLocal 传不过去，这里留一份“最近一次”兜底。 */
    private static volatile String lastBrand;
    private static volatile String lastKind;
    /** 站台 id → {品牌, 部件}：线路图在别的线程生成，按站台查才不会串品牌。 */
    private static final java.util.concurrent.ConcurrentHashMap<Long, String[]> PLATFORM_INFO =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 在一个「带品牌/部件/方向」的上下文里执行任务：key 在渲染线程算，图在 ForkJoinPool 生成，
     * 靠这个把上下文原样带过去（<b>每个 key 各自一份</b>，不会串品牌）。
     */
    public static <T> T callWith(final String brand, final String kind, final int direction,
                                 final java.util.function.Supplier<T> supplier) {
        final String oldBrand = BRAND.get();
        final String oldKind = KIND.get();
        final int[] state = STATE.get();
        final int[] snapshot = state.clone();
        try {
            BRAND.set(brand);
            KIND.set(kind);
            state[0] = 1;
            state[1] = 1;
            state[2] = direction & 0x3;
            return supplier.get();
        } finally {
            if (oldBrand == null) {
                BRAND.remove();
            } else {
                BRAND.set(oldBrand);
            }
            if (oldKind == null) {
                KIND.remove();
            } else {
                KIND.set(oldKind);
            }
            System.arraycopy(snapshot, 0, state, 0, snapshot.length);
        }
    }

    /** 请求参数 → {品牌, 部件}：getRouteMap 入参在渲染线程算 key 时是准的，生成图时按同一组参数反查。 */
    private static final java.util.concurrent.ConcurrentHashMap<String, String[]> REQUEST_INFO =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 渲染线程：getRouteMap 被调用时记下这一次请求的品牌/部件。 */
    public static void rememberRequest(final long platformId, final boolean vertical, final boolean flip,
                                       final float aspectRatio, final String brand, final String kind) {
        if (brand == null && kind == null) {
            return;
        }
        REQUEST_INFO.put(requestKey(platformId, vertical, flip, aspectRatio),
                new String[] {brand, kind});
    }

    private static String requestKey(final long platformId, final boolean vertical, final boolean flip,
                                     final float aspectRatio) {
        return platformId + "|" + vertical + "|" + flip + "|" + Float.floatToIntBits(aspectRatio);
    }

    /** 生成图时按请求参数找回品牌；找不到再退回站台表 / 线程局部。 */
    public static String brandOf(final long platformId, final boolean vertical, final boolean flip,
                                 final float aspectRatio) {
        final String[] info = REQUEST_INFO.get(requestKey(platformId, vertical, flip, aspectRatio));
        return info != null && info[0] != null ? info[0] : brandFor(platformId);
    }

    public static String kindOf(final long platformId, final boolean vertical, final boolean flip,
                                final float aspectRatio) {
        final String[] info = REQUEST_INFO.get(requestKey(platformId, vertical, flip, aspectRatio));
        return info != null && info[1] != null ? info[1] : kindFor(platformId);
    }

    /** 渲染线程上（key 生成时）把「这个站台属于哪个品牌/部件」记下来。 */
    public static void rememberPlatform(final long platformId, final String brand, final String kind) {
        if (brand == null && kind == null) {
            return;
        }
        PLATFORM_INFO.put(Long.valueOf(platformId), new String[] {brand, kind});
    }

    /** 按站台查品牌；查不到再退回线程局部的值。 */
    public static String brandFor(final long platformId) {
        final String[] info = PLATFORM_INFO.get(Long.valueOf(platformId));
        return info != null && info[0] != null ? info[0] : brand();
    }

    public static String kindFor(final long platformId) {
        final String[] info = PLATFORM_INFO.get(Long.valueOf(platformId));
        return info != null && info[1] != null ? info[1] : kind();
    }

    /** 当前渲染的是哪个品牌的门（{@code xiamen} / {@code shenzhen}），吊板版式按它分流。 */
    public static void brand(final String brand) {
        BRAND.set(brand);
        lastBrand = brand;
    }

    private static final ThreadLocal<String> KIND = new ThreadLocal<>();

    /** {@code top} = 吊板，{@code glass} = 半高玻璃。 */
    public static void kind(final String kind) {
        KIND.set(kind);
    }

    public static String kind() {
        final String value = KIND.get();
        return value == null ? lastKind : value;
    }

    public static String brand() {
        final String value = BRAND.get();
        return value == null ? lastBrand : value;
    }

    public static void arrow(final int direction) {
        STATE.get()[2] = direction & 0x3;
    }

    /** 这一格方块当前的 {@code ARROW_DIRECTION}（0 = 不镜像，1/2/3 = 镜像）。 */
    public static int arrowDirection() {
        return STATE.get()[2];
    }

    /**
     * 从方块状态里读 {@code ARROW_DIRECTION}（吊板是 {@code BlockPSDTop} 的、玻璃是
     * {@code BlockAPGGlass} 的，同名不同实例；{@code getStatePropertySafe} 对“不含该属性”的
     * state 返回默认值 0，所以两块都能安全地问一遍）。
     */
    public static int arrowOf(final BlockState state) {
        if (state == null) {
            return 0;
        }
        return Math.max(IBlock.getStatePropertySafe(state, BlockPSDTop.ARROW_DIRECTION),
                IBlock.getStatePropertySafe(state, BlockAPGGlass.ARROW_DIRECTION));
    }

    /**
     * 当前这次渲染是不是<b>本模组的</b>屏蔽门 / 吊板 / 玻璃。
     *
     * <p>返回 {@code false} 时所有接管入口（{@code XiamenRouteStrip#paint / directionArrow /
     * colorStrip}）都直接返回 {@code null}，MTR 照它原来的样子画。</p>
     */
    public static boolean active() {
        return STATE.get()[1] > 0;
    }

    /** 调试用：当前栈深。 */
    public static int depth() {
        return STATE.get()[0];
    }

    /**
     * 给纹理缓存键用的后缀（我们的图和 MTR 的图必须分开缓存，否则同一个站台会互相顶掉）。
     *
     * <p>v7 起后缀里带上<b>方向值</b>：MTR 的 key 只含 {@code flip}（方向 2 才 true），
     * 方向 0 / 1 / 3 会撞成同一个 key —— 那三个形态的图必须各自缓存，否则刷子 cycle 到 1 / 3 时
     * 会拿到方向 0 的旧图，看上去就是“条带没翻、箭头也没翻”。</p>
     */
    public static String cacheKeySuffix() {
        if (!active()) {
            return "";
        }
        // 品牌 / 吊板或玻璃也必须进 key：否则深圳会直接拿到厦门那张缓存图（同一站台同一方向）。
        return "_lte9" + STATE.get()[2]
                + "_" + (brand() == null ? "" : brand())
                + "_" + (kind() == null ? "" : kind());
    }
}
