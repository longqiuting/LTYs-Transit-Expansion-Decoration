package dev.js.mtrheadlight.forge;

import dev.js.mtrheadlight.forge.block.TestBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Material;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Forge 1.19.4 侧入口（骨架阶段）。
 *
 * <p>只证明三件事：ForgeGradle 能拉到 1.19.4-45.x 的 userdev、mods.toml 能被展开、
 * 方块 / 物品的 DeferredRegister 链路能编译并打进 jar。业务内容后续从 v1.19.4 搬。
 */
@Mod(LtedForge.MOD_ID)
public final class LtedForge {

    public static final String MOD_ID = "mtrlte";

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<Block> TEST_BLOCK =
            BLOCKS.register("test_block", () -> new TestBlock(
                    BlockBehaviour.Properties.of(Material.STONE).strength(1.5F)));

    public static final RegistryObject<Item> TEST_BLOCK_ITEM =
            ITEMS.register("test_block", () -> new BlockItem(TEST_BLOCK.get(),
                    new Item.Properties()));

    public LtedForge() {
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
    }
}
