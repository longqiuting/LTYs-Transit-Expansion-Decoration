// 装饰方块（大理石地板 / 大理石站台）的注册点。
package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;

/** Station flooring, MTR-compatible platforms and escalators. */
public final class DecorBlocks {

    /** 模组命名空间。 */
    public static final String NAMESPACE = "mtrlte";

    /** 方块 / 物品共用的 id：{@code mtrlte:marble_floor}。 */
    public static final Identifier MARBLE_FLOOR_ID = new Identifier(NAMESPACE, "marble_floor");

    /** 方块 / 物品共用的 id：{@code mtrlte:marble_platform}。 */
    public static final Identifier MARBLE_PLATFORM_ID = new Identifier(NAMESPACE, "marble_platform");

    private static Block marbleFloor;
    private static Item marbleFloorItem;
    private static MarblePlatformBlock marblePlatform;
    private static Item marblePlatformItem;
    static MarblePlatformBlock brtPlatform;
    static final java.util.List<Block> slabPlatforms=new java.util.ArrayList<>();
    static StationEscalator lowered, metal, loweredMetal, raised, raisedMetal;
    private static boolean registered;

    public static boolean isLoweredStep(net.minecraft.block.BlockState state) {
        return state.contains(StationEscalator.BRIDGE) && state.getBlock() instanceof mtr.block.BlockEscalatorStep;
    }

    private DecorBlocks() {
    }

    public static Block marbleFloor() {
        return marbleFloor;
    }

    public static Item marbleFloorItem() {
        return marbleFloorItem;
    }

    public static MarblePlatformBlock marblePlatform() {
        return marblePlatform;
    }

    public static Item marblePlatformItem() {
        return marblePlatformItem;
    }

    /** 方块 + 方块物品 + 创造页签条目，{@code LteServerDecor} 入口调一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 大理石地板：整格、石头音效、要镐（data/minecraft/tags/blocks/mineable/pickaxe.json 里有它）。
        marbleFloor = Registry.register(Registries.BLOCK, MARBLE_FLOOR_ID,
                new Block(stoneSettings()));
        marbleFloorItem = Registry.register(Registries.ITEM, MARBLE_FLOOR_ID,
                new BlockItem(marbleFloor, new Item.Settings()));

        // 大理石站台：属性 / 朝向 / 门型 / 箭头全部继承 MTR 的 BlockPlatform，这里只给方块属性。
        // 设置项与 MTR 的 mtr:platform 逐字一致（create().requiresTool().hardness(2.0f)），
        // 只多一个 mapColor / sounds —— MTR 那边没写，本方的材质是灰白石材，写了更贴。
        marblePlatform = Registry.register(Registries.BLOCK, MARBLE_PLATFORM_ID,
                new MarblePlatformBlock(AbstractBlock.Settings.create()
                        .mapColor(MapColor.STONE_GRAY)
                        .requiresTool()
                        .strength(2.0F, 6.0F)
                        .sounds(BlockSoundGroup.STONE)));
        marblePlatformItem = Registry.register(Registries.ITEM, MARBLE_PLATFORM_ID,
                new BlockItem(marblePlatform, new Item.Settings()));

        var floorId = new Identifier(NAMESPACE, "brt_floor");
        var platformId = new Identifier(NAMESPACE, "brt_platform");
        Block brtFloor = Registry.register(Registries.BLOCK, floorId, new Block(stoneSettings()));
        brtPlatform = Registry.register(Registries.BLOCK, platformId,
                new MarblePlatformBlock(stoneSettings().strength(2.0F, 6.0F).nonOpaque(),true));
        var floorItem = Registry.register(Registries.ITEM, floorId, new BlockItem(brtFloor, new Item.Settings()));
        var platformItem = Registry.register(Registries.ITEM, platformId, new BlockItem(brtPlatform, new Item.Settings()));
        var slabs=new java.util.ArrayList<Item>();
        for(String base:new String[]{"marble_floor","marble_platform","brt_floor","brt_platform"}) {
            var id=new Identifier(NAMESPACE,base+"_slab");
            boolean platform=base.endsWith("platform");
            Block slab=platform?new PlatformSlab(stoneSettings().strength(2,6).nonOpaque(),base.equals("brt_platform")):new net.minecraft.block.SlabBlock(stoneSettings());
            Registry.register(Registries.BLOCK,id,slab);
            if(platform)slabPlatforms.add(slab);
            slabs.add(Registry.register(Registries.ITEM,id,new BlockItem(slab,new Item.Settings())));
        }
        lowered = StationEscalator.register(true);
        metal = StationEscalator.register(false);
        loweredMetal = StationEscalator.register(true,true);
        raised = StationEscalator.registerRaised(false);
        raisedMetal = StationEscalator.registerRaised(true);

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> {
                        entries.add(marbleFloorItem);
                        entries.add(marblePlatformItem);
                        entries.add(floorItem);
                        entries.add(platformItem);
                        for(Item slab:slabs)entries.add(slab);
                    });
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,new Identifier("mtr","mtr_escalators_lifts")))
                    .register(entries -> {
                        entries.add(lowered);
                        entries.add(metal);
                        entries.add(loweredMetal);
                    });
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] station decor could not be added to creative tabs", t);
        }

        LteLog.LOGGER.info("[lte] decor: {} / {}", MARBLE_FLOOR_ID, MARBLE_PLATFORM_ID);
    }

    /**
     * 石质方块的通用属性：整格、要工具、镐子能挖。
     *
     * <p>{@code requiresTool()} 意味着「没有正确工具就不掉落」——所以这两个方块必须出现在
     * {@code mineable/pickaxe} 标签里（{@code data/minecraft/tags/blocks/mineable/pickaxe.json}），
     * 掉落表 {@code data/mtrlte/loot_tables/blocks/*.json} 只写「炸不掉就掉自己」。
     */
    private static AbstractBlock.Settings stoneSettings() {
        return AbstractBlock.Settings.create()
                .mapColor(MapColor.STONE_GRAY)
                .requiresTool()
                .strength(1.5F, 6.0F)
                .sounds(BlockSoundGroup.STONE);
    }
}
