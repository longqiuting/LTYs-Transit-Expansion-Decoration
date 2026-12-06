// PSL 的注册 + 客户端入口（面板接收器）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Material;
import net.minecraft.block.MapColor;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.util.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** 厦门地铁屏蔽门 PSL（{@code mtrlte:xiamen_psl}）。 */
public final class PslObjects {

    public static final String NAMESPACE = "mtrlte";
    public static final Identifier ID = new Identifier(NAMESPACE, "xiamen_psl");

    private static boolean registered;
    private static boolean clientRegistered;

    private static PslBlock block;
    private static BlockEntityType<PslBlockEntity> entityType;

    private PslObjects() {
    }

    public static PslBlock block() {
        return block;
    }

    public static BlockEntityType<PslBlockEntity> entityType() {
        return entityType;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        block = Registry.register(Registry.BLOCK, ID, new PslBlock(AbstractBlock.Settings.of(
                        Material.METAL, MapColor.IRON_GRAY)
                .strength(2.0F, 6.0F)
                .nonOpaque()
                .sounds(BlockSoundGroup.METAL)));
        final Item item = Registry.register(Registry.ITEM, ID, new BlockItem(block, new Item.Settings()));
        entityType = Registry.register(Registry.BLOCK_ENTITY_TYPE, ID,
                FabricBlockEntityTypeBuilder.create(PslBlockEntity::new, block).build());

        try {
            // 1.19.4 的创造页签不是注册表条目：Fabric 的自定义页签按 Identifier 挂事件。
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.CORE_TAB_ID)
                    .register(entries -> entries.add(item));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl could not be added to the Xiamen tab", t);
        }

        PslNet.register();
        LteLog.LOGGER.info("[lte] xiamen psl: {}", ID);
    }

    /** 客户端：收「打开面板」的包。 */
    private static int clientReapply;

    /** 客户端注册：实现在 {@link PslClient}（服务端不能加载客户端类）。 */
    public static void registerClient() {
        PslClient.registerClient();
    }
}
