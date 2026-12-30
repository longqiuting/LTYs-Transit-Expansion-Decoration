package dev.js.mtrheadlight.decor;

import java.util.Comparator;
import java.util.List;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/**
 * 「通用装饰物件」（{@code mtrlte:generic_decor}）页签的最终顺序。
 *
 * <p>顺序（2026-12 调整）：
 * <ol>
 *   <li><b>通用 eyecandy 11 件</b>：共享单车 8 + 桥墩 + 石柱 + 消防器材柜；</li>
 *   <li><b>挂墙扶手 11 件</b>（{@code railing_wall_*}）；</li>
 *   <li><b>MSD 转角栏杆 4 件</b>（{@code eyecandy_msd_corner_*}，<b>排在挂墙扶手之后</b>）；</li>
 *   <li><b>玻璃栏杆 11 件</b>（{@code railing_glass_*}）；</li>
 *   <li><b>其余</b>（饮料机 / 充电宝 / 安检 / 出口标 / LTE 标识两件 / 时钟 / 大理石 / 柱子 / DEP /
 *       非厦门 BRT 端门 8 件 …），保持原有相对顺序。</li>
 * </ol>
 *
 * <p>为什么需要这一步：各模块（eyecandy / 扶手 / 时钟 / 方速 …）各自往页签追加条目，
 * 「MSD 转角栏杆」和其余通用 eyecandy 在<b>同一个</b> eyecandy 批次里、扶手又要插到它们中间，
 * 单靠注册顺序做不到。所以最后一个模块注册完之后，按 id 前缀把整页条目<b>稳定</b>分桶重排 ——
 * 同桶内保持原有先后（{@code List#sort} 是稳定排序，且 {@code ItemStack} 实例原样保留，NBT 不丢）。
 *
 * <p>由 {@code LteServerDecor} 在<b>所有</b>往这一页加条目的模块之后调用一次。
 */
public final class GenericDecorOrder {

    /** 桶号 = 最终先后。 */
    private static final int BUCKET_EYECANDY = 1;
    private static final int BUCKET_WALL_RAILING = 2;
    private static final int BUCKET_CORNER_RAILING = 3;
    private static final int BUCKET_GLASS_RAILING = 4;
    private static final int BUCKET_ROPE_FENCE = 5;
    private static final int BUCKET_STATION = 6;
    private static final int BUCKET_OTHER = 7;

    private GenericDecorOrder() {
    }

    private static boolean brt(String id) {
        return id.startsWith("fangsu_psd_screendoor_") || id.startsWith("eyecandy_xiamen_brt_railing_")
                || id.startsWith("eyecandy_xiamen_brt_psd_") || id.startsWith("eyecandy_xiamen_brt_hqu_")
                || id.matches("brt_(fascia|corner.*|end.*|direction_.*|map_.*|station_.*|grille.*|perforated.*)");
    }
    public static void pin() {
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,XiamenObjects.CORE_TAB_ID))
                .register(entries -> {
                    List<ItemStack> stacks=entries.getDisplayStacks();
                    stacks.sort(Comparator.comparingInt(stack -> {
                        String id=Registries.ITEM.getId(stack.getItem()).getPath();
                        if(id.startsWith("eyecandy_nanputuo_"))return 4;
                        if(id.contains("psl") || id.contains("psc"))return 3;
                        if(brt(id))return 1;
                        if((id.startsWith("psd_") || id.startsWith("apg_")) && id.contains("xiamen"))return 0;
                        return 2;
                    }));
                });
        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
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
        if ("rope_fence".equals(path)) {
            return BUCKET_ROPE_FENCE;
        }
        if (path.equals("platform") || path.startsWith("platform_") || path.endsWith("_platform")
                || path.endsWith("_floor") || path.endsWith("_stair") || path.endsWith("_escalator") || path.startsWith("station_handrail")) {
            return BUCKET_STATION;
        }
        if (path.startsWith("eyecandy_")) {
            return BUCKET_EYECANDY;
        }
        return BUCKET_OTHER;
    }
}
