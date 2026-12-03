package dev.js.mtrheadlight.forge.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Material;

/**
 * 工具链样品方块：只用来证明 1.19.4 Forge 的方块注册链路能编译进 jar。
 * 正式内容搬过来之后可以删掉。
 */
public class TestBlock extends Block {

    public TestBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    public TestBlock() {
        this(BlockBehaviour.Properties.of(Material.STONE).strength(1.5F));
    }
}
