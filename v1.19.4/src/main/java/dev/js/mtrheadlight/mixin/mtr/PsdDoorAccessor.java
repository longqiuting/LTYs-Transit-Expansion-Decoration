// MTR 3.2.2 的屏蔽门方块实体没有 getOpenValue()（1.20.1 的 3.6.4 才加），
// 这里把私有的 open 字段（0..32）读出来，给方速滑动门的开关门音效做边沿判定。
package dev.js.mtrheadlight.mixin.mtr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** {@code mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase#open} 的只读访问器。 */
@Mixin(targets = "mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase")
public interface PsdDoorAccessor {

    /** 当前 open 值（0 = 关，{@code BlockPSDAPGDoorBase.MAX_OPEN_VALUE} = 开到底）。 */
    @Accessor("open")
    int lte$openValue();
}
