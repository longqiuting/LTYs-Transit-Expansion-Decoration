// 镜面反射 × 区块可见性（对照 Simply Mirrors Plus 的 ReflectionCullingMixin / ReflectionSections）：
// 捕获期间关闭区块遮挡剔除（smartCull），并在未装 Sodium 时直接按镜像视锥从 ViewArea 的全部 BuiltChunk
// 重建 WorldRenderer 的 visible chunk 列表（不依赖主视角的遮挡结果，镜子照到主视角背后也能画出来）。
// 装了 Sodium（或 chunkBuilder/chunks 还没准备好）时压完开关就放行，让原版/Sodium 的 setupTerrain 继续跑
// （此时 MirrorRenderer 另外用 lastCamera* 簿记强制它按镜像视锥 applyFrustum）。
// 重建走 MirrorRenderer#rebuildVisibleChunks（ChunkInfo 按 BuiltChunk 缓存复用，同 SMP 的 ReflectionSections）。
// 字段一律走 MirrorWorldRendererAccess 的 @Accessor（带 refmap），不用 @Shadow 字段，避免生产环境映射缺失。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BuiltChunkStorage;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderer.class, priority = 1100)
public abstract class MirrorWorldRendererCullingMixin {

    @Inject(method = "setupTerrain", at = @At("HEAD"), cancellable = true)
    private void mtrlte$mirrorTerrain(Camera camera, Frustum frustum, boolean hasForcedFrustum,
                                      boolean spectator, CallbackInfo ci) {
        if (!MirrorRenderer.isCapturing()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            client.chunkCullingEnabled = false;
        }
        if (MirrorRenderer.terrainRendererPresent()) {
            return; // Sodium 路径：让原版 setupTerrain 继续跑（Sodium 的可见性在那里按传入视锥更新）
        }
        MirrorWorldRendererAccess access = (MirrorWorldRendererAccess) (Object) this;
        BuiltChunkStorage storage = access.mtrlte$getChunks();
        ChunkBuilder builder = access.mtrlte$getChunkBuilder();
        ObjectArrayList<?> infos = access.mtrlte$getChunkInfos();
        if (builder == null || storage == null) {
            return;
        }
        if (MirrorRenderer.rebuildVisibleChunks(infos, storage, frustum)) {
            ci.cancel(); // 已按镜像视锥重建可见列表：跳过原版按主视角遮挡图挑区块
        }
    }
}
