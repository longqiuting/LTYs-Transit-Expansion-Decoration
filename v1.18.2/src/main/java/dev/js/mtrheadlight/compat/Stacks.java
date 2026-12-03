// 1.18.2 兼容层：几处「1.19.4 有、1.18.2 没有」的小工具，避免在每个调用点重复写降级。
package dev.js.mtrheadlight.compat;

import java.io.IOException;
import java.io.InputStream;

import net.minecraft.item.ItemStack;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

public final class Stacks {

    private Stacks() {
    }

    /** 1.19.4 的 {@code ItemStack#copyWithCount(n)}：1.18.2 要自己 copy + setCount。 */
    public static ItemStack copyWithCount(final ItemStack stack, final int count) {
        final ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    // ------------------------------------------------------------------
    // 资源读取：1.18.2 的 ResourceManager#getResource 直接返回 Resource（缺失时
    // 由 getInputStream 抛异常），没有 Optional；用 containsResource 判存在。
    // ------------------------------------------------------------------

    /** 这个 id 在（资源包合并后的）资源管理器里存不存在。 */
    public static boolean exists(final ResourceManager manager, final Identifier id) {
        return manager != null && id != null && manager.containsResource(id);
    }

    /** 打开一个已经确认存在的资源。 */
    public static InputStream open(final ResourceManager manager, final Identifier id) throws IOException {
        final Resource resource = manager.getResource(id);
        return resource.getInputStream();
    }
}
