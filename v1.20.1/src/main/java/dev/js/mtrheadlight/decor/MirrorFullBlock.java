// 通用装饰：满方块六面全反射镜（mtrlte:mirror_full）
package dev.js.mtrheadlight.decor;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;

/**
 * 满方块六面镜：无朝向 / 无连接状态，碰撞与轮廓就是普通 1×1×1 满方块。
 *
 * <p>反射面不放方块状态里：客户端 {@code MirrorRenderer.scan()} 看到这个方块就给它加六个整面
 * （法线朝上/下/东南西北，depth=0、whole=true，平面在方块表面），可见性 / 朝向 / 遮挡交给
 * {@code MirrorEngine} 的选面与视线检查处理。相邻满方块之间的内部面由引擎的 isExposed 过滤掉。
 */
public class MirrorFullBlock extends Block {

    public MirrorFullBlock(final AbstractBlock.Settings settings) {
        super(settings);
    }
}
