// 没装 metropolis 时整份 mixin 配置直接跳过（软依赖）。
package dev.js.mtrheadlight.mixin.metropolis;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** 只在装了 metropolis 时才应用这些 mixin（判定方式同 {@code FangsuMixinPlugin}：类存在性探测）。 */
public final class MetropolisMixinPlugin implements IMixinConfigPlugin {

    /** 0 = 还没探测，1 = 有 metropolis，2 = 没有。 */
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
            state = classPresent("team.dovecotmc.metropolis.block.BlockPSDSmallDoorSemiAuto") ? 1 : 2;
        }
        return state == 1;
    }

    private static boolean classPresent(final String className) {
        try {
            final String path = className.replace('.', '/') + ".class";
            ClassLoader own = MetropolisMixinPlugin.class.getClassLoader();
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
