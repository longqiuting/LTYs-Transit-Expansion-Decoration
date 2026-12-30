// 镜面反射渲染器读写 WorldRenderer 的私有字段：
//   - chunkInfos / chunks / chunkBuilder / frustum：捕获期间按镜像视锥重建可见列表，结束后原样恢复；
//   - lastCameraX/Y/Z、lastCameraPitch/Yaw、shouldUpdate、nextUpdateTime：Sodium 路径会跑原版
//     setupTerrain，靠这些簿记让镜像 pass 不触发异步全量重建、又强制按镜像视锥 applyFrustum，
//     结束后还回主视角的值，主 pass 的行为与未捕获时一致。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.render.BuiltChunkStorage;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WorldRenderer.class)
public interface MirrorWorldRendererAccess {

    @Accessor("chunkInfos")
    ObjectArrayList<?> mtrlte$getChunkInfos();

    @Accessor("chunks")
    BuiltChunkStorage mtrlte$getChunks();

    @Accessor("chunkBuilder")
    ChunkBuilder mtrlte$getChunkBuilder();

    @Accessor("frustum")
    Frustum mtrlte$getFrustum();

    @Accessor("frustum")
    void mtrlte$setFrustum(Frustum frustum);

    @Accessor("lastCameraX")
    double mtrlte$getLastCameraX();

    @Accessor("lastCameraX")
    void mtrlte$setLastCameraX(double value);

    @Accessor("lastCameraY")
    double mtrlte$getLastCameraY();

    @Accessor("lastCameraY")
    void mtrlte$setLastCameraY(double value);

    @Accessor("lastCameraZ")
    double mtrlte$getLastCameraZ();

    @Accessor("lastCameraZ")
    void mtrlte$setLastCameraZ(double value);

    @Accessor("lastCameraPitch")
    double mtrlte$getLastCameraPitch();

    @Accessor("lastCameraPitch")
    void mtrlte$setLastCameraPitch(double value);

    @Accessor("lastCameraYaw")
    double mtrlte$getLastCameraYaw();

    @Accessor("lastCameraYaw")
    void mtrlte$setLastCameraYaw(double value);

    @Accessor("shouldUpdate")
    boolean mtrlte$getShouldUpdate();

    @Accessor("shouldUpdate")
    void mtrlte$setShouldUpdate(boolean value);

    @Accessor("nextUpdateTime")
    java.util.concurrent.atomic.AtomicLong mtrlte$getNextUpdateTime();
}
