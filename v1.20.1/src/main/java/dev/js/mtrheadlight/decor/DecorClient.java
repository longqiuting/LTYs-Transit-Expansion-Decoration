// 大理石地板 / 站台的客户端部分：把站台挂到 cutout 渲染层（否则贴图里的 alpha=0 会画成黑块）。
package dev.js.mtrheadlight.decor;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.block.Block;
import net.minecraft.client.render.RenderLayer;

public final class DecorClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        XiamenPlatformModel.register();
        try {
            putCutout(DecorBlocks.marblePlatform());
            putCutout(DecorBlocks.brtPlatform);
            for(Block slab:DecorBlocks.slabPlatforms)putCutout(slab);
            for (StationEscalator kit : new StationEscalator[]{DecorBlocks.lowered, DecorBlocks.metal, DecorBlocks.loweredMetal, DecorBlocks.raised, DecorBlocks.raisedMetal}) {
                if (kit == null) continue;
                putCutout(kit.step);
                putCutout(kit.rail);
            }
            // 镜面透明玻璃层：必须走 cutout，否则透明像素会被画成实心灰块（alpha 未生效）。
            putCutout(MirrorObjects.mirror());
            // 满方块六面镜（mtrlte:mirror_full）：占位贴图是玻璃（cutout），反射层由引擎合成/回退覆盖。
            putCutout(MirrorObjects.mirrorFull());
        } catch (Throwable ignored) {
            // Fabric API 版本不对时静默失效：贴图透明处会被画成黑色，方块照常能放。
        }

        // RCC 三种站台：同样的理由（箭头薄片 + _psd 的 mtr:block/transparent 顶面）。
        try {
            for (final Block block : RccPlatforms.all()) {
                putCutout(block);
            }
        } catch (Throwable ignored) {
            // 同上。
        }
    }

    private static void putCutout(final Block block) {
        if (block != null) {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderLayer.getCutout());
        }
    }
}
