package dev.js.mtrheadlight.security;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/** Registration for the generic liquid scanner and Xiamen airport checkpoint. */
public final class SecurityObjects {

    /** 模组命名空间。 */
    public static final String NAMESPACE = "mtrlte";

    /** 方块 / 物品共用的 id：{@code mtrlte:liquid_scanner}。 */
    public static final Identifier LIQUID_SCANNER_ID = new Identifier(NAMESPACE, "liquid_scanner");

    private static final Identifier AIRPORT_ID = new Identifier(NAMESPACE, "xiangan_security_gate");
    static AirportGate airportGate;
    static BlockEntityType<AirportGateEntity> airportType;
    private static LiquidScannerBlock liquidScanner;
    private static Item liquidScannerItem;
    private static BlockEntityType<LiquidScannerBlockEntity> liquidScannerEntityType;
    private static boolean registered;

    private SecurityObjects() {
    }

    public static LiquidScannerBlock liquidScanner() {
        return liquidScanner;
    }

    public static Item liquidScannerItem() {
        return liquidScannerItem;
    }

    /** 方块实体类型 {@code mtrlte:liquid_scanner}（同一个 id、另一个注册表，和 PIDS 的做法一致）。 */
    public static BlockEntityType<LiquidScannerBlockEntity> liquidScannerEntityType() {
        return liquidScannerEntityType;
    }

    /** 方块 + 方块物品 + 创造页签条目，{@code main} 入口（{@code LteServerDecor}）调一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        liquidScanner = Registry.register(Registries.BLOCK, LIQUID_SCANNER_ID, new LiquidScannerBlock());
        // 物品 id 与方块 id 相同（{@code liquid_scanner}），与原版箱子 / 熔炉的命名习惯一致。
        liquidScannerItem = Registry.register(Registries.ITEM, LIQUID_SCANNER_ID,
                new LiquidScannerItem(liquidScanner, new Item.Settings()));
        // block entity：存「这台机器直接没收哪些液体」+ 灯的结果状态由 blockstate 承载（不需要实体参与）。
        liquidScannerEntityType = Registry.register(Registries.BLOCK_ENTITY_TYPE, LIQUID_SCANNER_ID,
                FabricBlockEntityTypeBuilder.create(LiquidScannerBlockEntity::new, liquidScanner).build());

        // 配置通道（刷子开界面 / 保存名单）。两端都注册：客户端只收，服务端只收发。
        LiquidScannerNet.register();

        airportGate = Registry.register(Registries.BLOCK, AIRPORT_ID, new AirportGate());
        Item gateItem = Registry.register(Registries.ITEM, AIRPORT_ID,
                new net.minecraft.item.BlockItem(airportGate, new Item.Settings()));
        var wideId=new Identifier(NAMESPACE,"xiangan_security_gate_wide");
        var wide=Registry.register(Registries.BLOCK,wideId,new WideAirportGate());
        var wideItem=Registry.register(Registries.ITEM,wideId,new net.minecraft.item.BlockItem(wide,new Item.Settings()));
        airportType = Registry.register(Registries.BLOCK_ENTITY_TYPE, AIRPORT_ID,
                FabricBlockEntityTypeBuilder.create(AirportGateEntity::new, airportGate,wide).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, XiamenObjects.CORE_TAB_ID))
                .register(entries -> {entries.add(gateItem);entries.add(wideItem);});
        AirportNet.register();

        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> entries.add(liquidScannerItem));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] liquid scanner could not be added to the generic decor tab", t);
        }

        LteLog.LOGGER.info("[lte] security: {}", LIQUID_SCANNER_ID);
    }
}
