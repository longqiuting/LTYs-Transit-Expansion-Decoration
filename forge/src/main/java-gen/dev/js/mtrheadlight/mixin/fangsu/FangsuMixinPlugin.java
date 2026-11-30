// 没装方速时整份 mixin 配置直接跳过（软依赖）。
package dev.js.mtrheadlight.mixin.fangsu;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * 只在装了方速时才应用这些 mixin。
 *
 * <p>Fabric 侧用 {@code FabricLoader.isModLoaded("fangsu")}；这里不能这么写 ——
 * mixin 配置插件的 {@code onLoad} 早于模组表稳定，早期访问 {@code ModList} 有风险，
 * 而且插件在配置准备阶段加载本模组的类会牵连其它模组的 mixin（见 {@code MtrMixinPlugin} 的注释）。
 * 所以判定改成<b>类存在性探测</b>（{@code com/fangsu/...} 的 class 资源在不在），
 * 并且延迟到第一次 {@link #shouldApplyMixin} 才做：
 * <ul>
 *   <li>没装方速 → 恒 false，配置里的注入一条都不应用、也不报错；</li>
 *   <li>装的是改过包名的分支 → 同样探测不到 → 跳过（不会因为缺类让游戏崩）。</li>
 * </ul>
 */
public final class FangsuMixinPlugin implements IMixinConfigPlugin {

    /** 0 = 还没探测，1 = 有方速，2 = 没有。 */
    private static int state;

    @Override
    public void onLoad(final String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        return present();
    }

    private static boolean present() {
        if (state == 0) {
            state = classPresent("com.fangsu.blockEntities.BlockEntityScreendoor") ? 1 : 2;
        }
        return state == 1;
    }

    /** 只查 class 资源，不加载类 —— 插件阶段绝不能触发目标模组的静态初始化。 */
    private static boolean classPresent(final String className) {
        try {
            final String path = className.replace('.', '/') + ".class";
            ClassLoader own = FangsuMixinPlugin.class.getClassLoader();
            if (own != null && own.getResource(path) != null) {
                return true;
            }
            final ClassLoader ctx = Thread.currentThread().getContextClassLoader();
            return ctx != null && ctx.getResource(path) != null;
        } catch (final Throwable t) {
            return false;
        }
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass,
                         final String mixinClassName, final IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass,
                          final String mixinClassName, final IMixinInfo mixinInfo) {
    }
}
