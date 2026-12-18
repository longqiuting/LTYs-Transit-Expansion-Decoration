// 隔离栏（绳索柱）的注册：方块 + 物品 + 方块实体类型 + 「通用装饰物件」页签条目；
// 以及隐藏的绳索分段方块 mtrlte:rope_segment（无物品 / 不进页签 / 不可破坏）+ 其方块实体类型。
package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/**
 * 隔离栏（绳索柱）{@code mtrlte:rope_fence} 与隐藏绳索分段方块 {@code mtrlte:rope_segment} 的注册入口
 * （两端都要跑）。
 *
 * <p>节点方块 / 物品 / 方块实体类型用同一个 id（和 {@code dep_pole} / 大理石那一族一个规矩）。
 * 物品进「通用装饰物件」页签（{@link XiamenObjects#GENERIC_DECOR_TAB_ID}），由 {@code LteServerDecor}
 * 在 {@link RailingGlassBlocks#register()} 之后调用一次。
 *
 * <p>绳索分段方块是隐藏技术方块：一格一个，形状由 {@link RopeSegmentBlockEntity} 存（服务端算、同步），
 * 无物品、无掉落、不进创造页签、不可被玩家破坏；只注册方块 + 方块实体类型。名称由语言文件
 * {@code block.mtrlte.rope_segment = 隔离栏绳索} 提供（Jade 显示名字而不是空气）。
 *
 * <p>资源：
 * <pre>
 *   blockstates/rope_fence.json            rotation=0..7 共 8 个变体：偶数档完整模型 + y 旋转，奇数档空模型（BER 画）
 *   models/block/rope_fence.json           完整 36 元素（含 ±22.5/±45 元素 rotation；4..7 连接块用 connector 贴图）
 *   models/block/rope_fence_empty.json     仅 particle（奇数档用，柱体交给 BER）
 *   blockstates/rope_segment.json          唯一变体（空模型，不可见）
 *   models/block/rope_segment.json         仅 particle 的空模型
 *   textures/block/rope_fence.png          本体贴图（64×64 原尺寸）
 *   textures/block/rope_fence_connector.png 连接块贴图（32×32）
 * </pre>
 * 模型由 {@code tools/gen-rope-fence-models.js} 从素材 {@code rope_fence.json} 生成。
 * 绳索本身仍由 {@link RopeFenceRenderer} 在两个节点之间拉伸绘制（读每条连接自己的参数快照）。
 */
public final class RopeFenceBlocks {

    /** 模组命名空间。 */
    public static final String NAMESPACE = "mtrlte";

    /** 方块 / 物品 / 方块实体共用的 id（不带命名空间）：{@code mtrlte:rope_fence}。 */
    public static final String ID = "rope_fence";

    /** 隐藏绳索分段方块的 id（不带命名空间）：{@code mtrlte:rope_segment}。 */
    public static final String SEGMENT_ID = "rope_segment";

    public static final Identifier IDENTIFIER = new Identifier(NAMESPACE, ID);

    public static final Identifier SEGMENT_IDENTIFIER = new Identifier(NAMESPACE, SEGMENT_ID);

    private static RopeFenceBlock block;
    private static Item item;
    private static BlockEntityType<RopeFenceBlockEntity> entityType;
    private static RopeSegmentBlock segmentBlock;
    private static BlockEntityType<RopeSegmentBlockEntity> segmentEntityType;
    private static boolean registered;

    private RopeFenceBlocks() {
    }

    public static RopeFenceBlock block() {
        return block;
    }

    public static Item item() {
        return item;
    }

    public static BlockEntityType<RopeFenceBlockEntity> entityType() {
        return entityType;
    }

    public static RopeSegmentBlock segmentBlock() {
        return segmentBlock;
    }

    public static BlockEntityType<RopeSegmentBlockEntity> segmentEntityType() {
        return segmentEntityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 分段方块放置 / 更新 / orphan 自检放到服务端主线程 tick 里做。
        try {
            ServerTickEvents.END_SERVER_TICK.register(server -> RopeSegmentManager.tick());
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the segment tick hook", t);
        }

        // 区块加载时补算路径上之前在未加载区块里跳过的格。
        try {
            ServerChunkEvents.CHUNK_LOAD.register(RopeSegmentManager::onChunkLoad);
            // 退出存档 / 关服时清空管理器里按 World 存的状态（否则旧 ServerWorld 残留会让下一次读档卡在 100%）。
            net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED
                    .register(server -> RopeSegmentManager.clearAll());
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the chunk load hook", t);
        }

        // 分段方块不可破坏：拦掉玩家拆除（含创造模式；硬免 -1 已挡生存挖掘，这里兜创造与边界情况）。
        try {
            PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) ->
                    !(state.getBlock() instanceof RopeSegmentBlock));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the segment break guard", t);
        }

        block = Registry.register(Registries.BLOCK, IDENTIFIER, new RopeFenceBlock());
        item = Registry.register(Registries.ITEM, IDENTIFIER, new BlockItem(block, new Item.Settings()));

        // 方块实体类型必须在方块之后：Fabric 的 builder 会把方块记进去（校验方块的 BE 类型）。
        entityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, IDENTIFIER,
                FabricBlockEntityTypeBuilder.create(RopeFenceBlockEntity::new, block).build());

        // 隐藏绳索分段方块：只注册方块 + BE 类型，不注册物品 / 战利品表 / 创造页签条目。
        segmentBlock = Registry.register(Registries.BLOCK, SEGMENT_IDENTIFIER, new RopeSegmentBlock());
        segmentEntityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, SEGMENT_IDENTIFIER,
                FabricBlockEntityTypeBuilder.create(RopeSegmentBlockEntity::new, segmentBlock).build());

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> entries.add(item));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence: could not add the creative tab entry", t);
        }

        try {
            RopeFenceNet.register();
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence: could not register the config channel", t);
        }

        LteLog.LOGGER.info("[lte] rope fence: block={} be={} segment={} (8 rotations, 45° steps)",
                IDENTIFIER, IDENTIFIER, SEGMENT_IDENTIFIER);
    }
}
