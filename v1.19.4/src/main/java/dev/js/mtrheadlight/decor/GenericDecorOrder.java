package dev.js.mtrheadlight.decor;

import java.util.Comparator;
import java.util.List;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/**
 * 「通用装饰物件」（{@code mtrlte:generic_decor}）页签的最终顺序。
 *
 * <p>顺序（与 1.20.1 同一套口径）：
 * <ol>
 *   <li><b>LTED 仪表板</b>（{@code lted_dashboard}，第一位）；</li>
 *   <li>通用 eyecandy 15 件（含 MSD 转角栏杆以外的单车 / 桥墩 / 石墩 / 消防柜）；</li>
 *   <li>挂墙扶手 11 件；</li>
 *   <li>MSD 转角栏杆 4 件；</li>
 *   <li>玻璃栏杆 11 件；</li>
 *   <li><b>其余</b>（饮料机 / 充电宝 / 安检 / 出口标 / LTE 贴墙标与标志块 / 时钟 / 大理石 /
 *       DEP / 非厦门 BRT 端门），保持原有相对顺序。</li>
 * </ol>
 *
 * <p>为什么要这一步：仪表板由 {@code LtedCoreItems} 在入口最前面注册，其余模块各自追加；
 * 想保证「仪表板永远第一」而不依赖入口里的调用顺序，就在所有模块注册完之后按 id 前缀
 * <b>稳定</b>分桶重排（{@code List#sort} 是稳定排序，同桶内保持原有先后）。
 *
 * <p>由各版本的入口在<b>所有</b>往这一页加条目的模块之后调用一次。
 */
public final class GenericDecorOrder {

    /** 桶号 = 最终先后。 */
    private static final int BUCKET_DASHBOARD = 0;
    private static final int BUCKET_EYECANDY = 1;
    private static final int BUCKET_WALL_RAILING = 2;
    private static final int BUCKET_CORNER_RAILING = 3;
    private static final int BUCKET_GLASS_RAILING = 4;
    private static final int BUCKET_OTHER = 5;

    private GenericDecorOrder() {
    }

    public static void pin() {
        try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID)
                    .register(entries -> {
                        final List<ItemStack> stacks = entries.getDisplayStacks();
                        stacks.sort(Comparator.comparingInt(GenericDecorOrder::bucketOf));
                    });
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] generic decor order: could not reorder the tab", t);
        }
    }

    /** 一件物品属于哪一桶（见类注释的顺序表）。 */
    private static int bucketOf(final ItemStack stack) {
        final Identifier id = Registries.ITEM.getId(stack.getItem());
        if (!XiamenObjects.NAMESPACE.equals(id.getNamespace())) {
            return BUCKET_OTHER;
        }
        final String path = id.getPath();
        if ("lted_dashboard".equals(path)) {
            return BUCKET_DASHBOARD;
        }
        // 转角栏杆必须先于「eyecandy_ 一律算通用 eyecandy」判断。
        if (path.startsWith("eyecandy_msd_corner_")) {
            return BUCKET_CORNER_RAILING;
        }
        if (path.startsWith("railing_wall_")) {
            return BUCKET_WALL_RAILING;
        }
        if (path.startsWith("railing_glass_")) {
            return BUCKET_GLASS_RAILING;
        }
        if (path.startsWith("eyecandy_")) {
            return BUCKET_EYECANDY;
        }
        return BUCKET_OTHER;
    }
}
