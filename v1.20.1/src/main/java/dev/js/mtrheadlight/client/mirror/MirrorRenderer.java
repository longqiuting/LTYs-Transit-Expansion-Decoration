// 平面镜反射（全分辨率、多平面、原版渲染路径；开光影时安全降级为不透明玻璃）。
//
// <h2>架构（按 Simply Mirrors Plus 1.20.1 / MIT 的镜面实现整体移植）</h2>
// <ol>
//   <li><b>捕获在 WorldRenderer#render 的 TAIL</b>（见 MirrorWorldRendererMixin）：主画面完成后，把镜像
//       pass 画进按平面裁剪的 target，再合成倒影。选 TAIL 而不是 SMP 的 HEAD 是因为 Fabric API 的
//       WorldRendererMixin 在整次 render 里共用一个 WorldRenderContext，HEAD 里的嵌套 render 会把它
//       覆盖成镜像参数（主视角 MTR 列车会被画歪）；TAIL 时主 pass 的事件都已用主视角参数派发完毕。
//       递归 render 前把 chunkInfos / frustum / 区块簿记 / 两个 dispatcher 相机 / GL 与 RenderSystem
//       状态全部存好，结束后原样恢复，主 pass 和下一帧的行为与未捕获时一致。</li>
//   <li><b>选面与分组</b>（MirrorEngine / MirrorFaceSelector / MirrorSurface）：扫描到的镜面方块按
//       planeKey 分组，同一面墙上的镜子共用一次捕获；每帧最多捕获 LIVE_PLANES 个平面（SMP HIGH: 6）。</li>
//   <li><b>镜像几何</b>（MirrorEngine.capture / MirrorMatrices）：镜像眼位 p' = R(p)，镜像视图
//       V' = V·R_lin（R_lin = I − 2nnᵀ）；Lengyel 斜近平面把近平面换成镜面平面，裁掉镜面背后的几何；
//       再按镜面在主画面上的 NDC 包围矩形裁 target（crop，**不降分辨率**：target 的像素密度与主帧缓冲
//       相同，只是范围缩小到镜面区域）并翻转 x 行（SMP 的 flipped，采样时用同一个矩阵抵消）。</li>
//   <li><b>虚拟相机</b>（MirrorCamera）：真正的 Camera，update 出 focusedEntity / 旋转 / 平面，再按 SMP
//       的规则设镜像眼位与朝向（南北向 yaw' = 180−yaw，东西向 yaw' = −yaw，pitch 不变）。递归调用
//       WorldRenderer#render 时把它作为 camera 参数传入，于是 EntityRenderDispatcher /
//       BlockEntityRenderDispatcher 被 configure 成镜像相机，MTR 通过 Fabric WorldRenderEvents 拿到的
//       context.camera() 和 GameRenderer#getCamera（mixin）也都是它。
//       -> 原版实体、玩家、YSM 模型、BER（售票机/DEP 等）、MTR 列车/轨道全部走同一套镜像矩阵。</li>
//   <li><b>第三人称语义按阶段切换</b>：WorldRenderer 的实体循环里「画不画玩家自己」看的是
//       camera.isThirdPerson()（第一人称主视角下 focusedEntity 会被跳过）；而 MTR 的 TrainRendererBase
//       在「玩家骑在车上」时也读同一个 isThirdPerson() 来选偏移（true 时用玩家眼位，会把列车画歪）。
//       所以 MirrorCamera.isThirdPerson() 只在实体循环阶段返回 true，实体循环一结束（注入点：render 里
//       immediate.draw(RenderLayer.getEntitySolid(...))）就返回 false —— 玩家照画、MTR 偏移也正确。</li>
//   <li><b>主视角语义</b>：同一段捕获窗口里 GameOptions#getPerspective（mixin）也报成第三人称
//       （THIRD_PERSON_BACK）。YSM 的 Molang query.is_first_person 对「本机玩家」读的是主视角、对分身/其他玩家
//       恒为 false；不换的话玩家本体的模型在镜子里会走第一人称专用姿态（头部/脸部部件错位），分身却正常。
//       YSM 的 Molang 相机变量（rotation_to_camera / distance_from_camera）读 GameRenderer#getCamera，
//       按 SMP 非光影路径的语义给它主相机（见 MirrorGameRendererMixin）。</li>
//   <li><b>区块可见性</b>：捕获期间关掉 chunkCullingEnabled。未装 Sodium 时在 setupTerrain HEAD 直接
//       按镜像视锥重建 visible chunk 列表（SMP 的 ReflectionSections 思路，ChunkInfo 按 BuiltChunk
//       缓存复用）；装了 Sodium 时让原版 setupTerrain 继续跑（Sodium 自己的视锥/可见性会在那里更新），
//       并用 lastCamera* 簿记（俯仰/偏航置 NaN）强制它按镜像视锥重新 applyFrustum。</li>
//   <li><b>实体剔除旁路</b>：EntityCulling 会按主视角的异步遮挡结果剔实体，捕获期间通过它的公开 API
//       setRenderBypass(true) 临时旁路（没装就跳过）。</li>
//   <li><b>模型视图 / 光照 / FBO</b>：捕获期间把 modelview 压成单位矩阵（顶点缓冲里已带镜像视图）；
//       MinecraftClient#getFramebuffer 重定向到当前镜像 target（SMP 的 redirect），
//       Framebuffer#beginWrite 强制设置视口；捕获前后完整保存恢复投影、逆视图旋转、雾、颜色、贴图、
//       深度/混合/裁剪/正面绕序、dispatcher 相机、chunkInfos 与视锥引用。</li>
//   <li><b>合成</b>（GlMirrorComposite）：SMP 的合成方式 —— 对每个镜面面片画四边形，片元按「镜像
//       pass 的 view-projection × (镜面角点 − 镜像眼位)」的 (x/z, y/z) 采样镜像 target。Capture 坐标是
//       眼空间坐标的线性函数，GPU 透视插值正好得到逐像素精确的镜像 NDC，偏视角也不会拉花。</li>
//   <li><b>无反射回退</b>：本帧没有画反射的镜子（没被选中 / 超距离 / 掠射被拒 / 光影降级 / 捕获失败 /
//       别的平面）在 TAIL 画一块不透明磨砂玻璃 quad（0.54/16 格，压住 cutout 玻璃边框）。
//       自定义 core shader {@code mirror_fallback} 采样 minecraft:block/glass 贴图但忽略贴图 alpha、
//       强制 alpha=1、不开混合；开光影或 shader 不可用时退回原版 position_color 纯色灰蓝不透明面。</li>
// </ol>
//
// <h2>光影（Iris / Oculus）</h2>
// 开光影时不做镜像捕获、不碰光影管线（不注入 shader 源码、不改 Iris uniform / render target），
// 镜面只画不透明玻璃回退。SMP 的 Iris 兼容方案（TransformPatcher 注入 gl_ClipDistance、
// ProgramUniforms/CapturedRenderingState 相机矩阵覆盖、shadow/fullscreen 暂停裁剪与绕序等）在当前实例
// 实测会让画面黑屏，无法在本环境验证，因此按任务要求采用安全降级路径，本次不实现 Iris 反射。
//
// <h2>安全网</h2>
// 整个捕获 / 合成在 try/catch 里，捕获异常只打一条 warn 并永久禁用（换世界重置）；合成异常记一次并
// 禁用引擎（引擎自身也会记录）。capturing 单帧重入保护：递归 render 再进 TAIL 直接返回。target
// 按平面懒创建、跨帧复用、换世界释放。
package dev.js.mtrheadlight.client.mirror;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.decor.MirrorBlock;
import dev.js.mtrheadlight.decor.MirrorFullBlock;
import dev.js.mtrheadlight.mixin.vanilla.MirrorWorldRendererAccess;
import dev.js.mtrheadlight.util.NearbyBlocks;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltChunkStorage;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** 平面镜反射（多平面、全分辨率、SMP 骨架 + 光影降级）。仅客户端。 */
public final class MirrorRenderer {

    /**
     * 无反射时的不透明玻璃层：玻璃正面之<b>前</b> 0.04 模型像素（0.54/16 格），压住 cutout 玻璃边框，
     * 让整块镜面看起来是一块不透明磨砂玻璃而不是透空板。仍在镜框正面（1/16 格）之后。
     */
    private static final float FALLBACK_DEPTH = (0.5F + 0.04F) / 16.0F;

    /** 参与反射的镜子最远距离（格）。 */
    static final double MAX_MIRROR_DISTANCE = 28.0;
    private static final double MAX_MIRROR_DISTANCE_SQ = MAX_MIRROR_DISTANCE * MAX_MIRROR_DISTANCE;
    /** 合成 / 回退四边形在裁剪空间裁剪 w 的下限（约视空间 0.02 格）：侧看时顶点落到相机后面也能正确裁出可见部分。 */
    private static final float CLIP_EPS_W = 0.02F;

    private static final Direction[] MIRROR_FACES = Direction.values();
    private static final int SCAN_RADIUS_H = 20;
    private static final int SCAN_RADIUS_V = 9;
    private static final int SCAN_INTERVAL_FRAMES = 12;

    /** 不透明磨砂玻璃回退的着色（乘在 minecraft:block/glass 贴图上 → 灰蓝磨砂玻璃）。 */
    private static final float FROST_R = 0.72F;
    private static final float FROST_G = 0.80F;
    private static final float FROST_B = 0.88F;

    private static boolean failed;
    /** 捕获窗口标记：渲染线程读写；YSM 的模型姿态是在它自己的 Worker 线程上算的（Molang 求值），也会读它，所以 volatile。 */
    private static volatile boolean capturing;

    /**
     * 捕获窗口的相机快照：{@code mirror} = 镜像虚拟相机，{@code main} = 捕获期间的主相机。
     * 两个引用作为一个不可变对象用<b>单次</b> volatile 写发布 / 清除（读方也只做一次 volatile 读），
     * 这样 YSM 的 Worker 线程（Molang 求值经 GameRenderer#getCamera 的 mixin 读相机）不会读到
     * 「capturing=true 但主相机还没发布」或「主相机已清但 capturing 还看得见」的首尾撕裂组合。
     * 发布 / 清理顺序（都在 captureInto 里）：先 {@code capturing = true} 再写快照；先清快照再 {@code capturing = false}
     * —— 快照的生命周期严格落在捕获窗口之内，两步之间的空档 worker 读不到快照 = 放行原版主相机，
     * 与窗口内 YSM 应得的主相机一致，不会越过捕获窗口拿到镜像相机。
     */
    public record CaptureCameras(Camera mirror, Camera main) {
    }

    /** 捕获窗口相机快照；非捕获期为 null。 */
    private static volatile CaptureCameras captureCameras;
    /**
     * 断线清理标记：DISCONNECT 回调在 Netty 网络线程上只 {@link #UNLOAD_PENDING}{@code .set(true)}，
     * 真正的清空与 FBO 释放由渲染线程的 {@link #drainPendingUnload()} 做。
     */
    private static final AtomicBoolean UNLOAD_PENDING = new AtomicBoolean();
    /** 捕获期间 MinecraftClient#getFramebuffer 的重定向目标（SMP 的 MirrorRenderer.redirect）。 */
    private static Framebuffer redirect;
    private static ClientWorld lastWorld;
    /** 本帧 WorldRenderer#render 的 limitTime / 光照贴图（递归 render 用同一份，和主 pass 一致）。 */
    private static long frameLimitTime;
    private static LightmapTextureManager frameLightmap;
    private static int frameCounter;
    private static boolean compositeWarned;
    private static final List<MirrorRef> CANDIDATES = new ArrayList<>();
    /** 扫描时按 CANDIDATES 重建的面片表，交给 MirrorEngine 选面/分组/裁剪。 */
    private static final List<MirrorSurface> SURFACES = new ArrayList<>();
    private static final double[] CORNERS = new double[12];
    /** 四边形 4 个角的 uv（与 CORNERS 对应：左下(0,1) 右下(1,1) 右上(1,0) 左上(0,0)）。 */
    private static final float[] CORNER_UVS = {0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F, 0.0F, 0.0F};
    /** 回退玻璃用的三角形顶点（每个 float[5]：相机相对 x,y,z + 块内 u,v [0,1]）。 */
    private static final List<float[]> FALLBACK_VERTICES = new ArrayList<>();
    private static final MirrorCamera MIRROR_CAMERA = new MirrorCamera();

    private static final GlMirrorComposite COMPOSITE = new GlMirrorComposite();
    private static final MirrorEngine ENGINE = new MirrorEngine(new MirrorEngine.Platform() {
        @Override
        public Framebuffer createTarget(int width, int height) {
            return createMirrorTarget(width, height);
        }

        @Override
        public void destroyTarget(Framebuffer target) {
            destroyMirrorTarget(target);
        }

        @Override
        public boolean captureInto(MirrorEngine.Capture capture) {
            return MirrorRenderer.captureInto(capture);
        }

        @Override
        public void compositeInto(Framebuffer source, float[] viewProjection, double[] eye,
                                  float[] captureViewProjection, double[] captureEye, List<MirrorSurface> faces) {
            COMPOSITE.draw(source.getColorAttachment(), viewProjection, eye[0], eye[1], eye[2],
                    captureViewProjection, captureEye[0], captureEye[1], captureEye[2], faces);
        }

        @Override
        public boolean coversFullFace(int x, int y, int z) {
            ClientWorld world = lastWorld;
            if (world == null || y < world.getBottomY() || y >= world.getTopY()) {
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = world.getBlockState(pos);
            // 满方块镜的内部面、薄镜方块背面的面、以及贴着不透明满方块的面都算被挡住。
            return state.getBlock() instanceof MirrorFullBlock
                    || state.getBlock() instanceof MirrorBlock
                    || state.isOpaqueFullCube(world, pos);
        }

        @Override
        public boolean solid(int x, int y, int z) {
            ClientWorld world = lastWorld;
            if (world == null || y < world.getBottomY() || y >= world.getTopY()) {
                return false;
            }
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = world.getBlockState(pos);
            // 满方块镜是实心立方体：视线 DDA 里挡住它后面的镜子 / 它自己的内部面。
            return state.getBlock() instanceof MirrorFullBlock || state.isOpaqueFullCube(world, pos);
        }
    });

    /**
     * 自定义 core shader（1.20.1 的 ShaderProgram 固定从 {@code minecraft:shaders/core/<name>.json} 加载，
     * 所以资源放在 assets/minecraft/shaders/core/ 下）。懒创建、失败后记一次 warn 并永久降级。
     */
    private static ShaderProgram fallbackProgram;
    private static boolean fallbackProgramTried;
    private static boolean fallbackProgramWarned;

    /**
     * 镜像 pass 的实体循环阶段标记：WorldRenderer 自己画实体时虚拟相机按第三人称语义（让玩家自己进反射），
     * 实体循环结束后立刻置 false，MTR 等模组读 isThirdPerson() 时得到第一人称语义（用相机自身位置做偏移）。
     */
    private static boolean entityPhase;

    // ---- Iris 检测（只用公开的 IrisApi，反射调用，没有编译期依赖）----
    private static boolean irisResolved;
    private static Object irisApiInstance;
    private static Method irisIsShaderPackInUse;
    /** 当前是否有光影包在生效：生效时只画不透明玻璃回退，完全不碰光影管线。 */
    private static boolean irisPackActive;
    private static boolean irisStateLogged;

    // ---- EntityCulling 旁路（可选 mod；反射调用它的公开 API）----
    private static boolean ecResolved;
    private static Method ecIsRenderBypass;
    private static Method ecSetRenderBypass;

    // ---- Sodium / 地形渲染器检测 ----
    private static Boolean terrainRendererPresent;

    // ---- WorldRenderer$ChunkInfo 反射构造（包私有内部类，只能用反射）+ 按 BuiltChunk 缓存（SMP ReflectionSections）----
    private static boolean chunkInfoResolved;
    private static Constructor<?> chunkInfoCtor;
    private static final Map<ChunkBuilder.BuiltChunk, Object> CHUNK_INFO_CACHE = new IdentityHashMap<>();
    private static BuiltChunkStorage chunkInfoCacheStorage;

    private MirrorRenderer() {
    }

    /** 客户端初始化时挂断线清理（换世界在渲染钩子里也会检测）。 */
    public static void registerLifecycle() {
        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onWorldUnload());
        } catch (Throwable ignored) {
            // Fabric API 缺失时忽略：最坏情况只是 target 留到下次换世界再释放。
        }
        try {
            // 断线回标题界面后 WorldRenderer#render 不再被调用（onWorldRenderTail 走不到），
            // 客户端 tick 在客户端主线程（= 渲染线程）上把待释放的镜像 FBO 清掉。
            ClientTickEvents.END_CLIENT_TICK.register(client -> drainPendingUnload());
        } catch (Throwable ignored) {
            // 缺这个事件时还有 onWorldRenderTail 开头那条清理路径（重连后第一帧生效）。
        }
    }

    /**
     * 断线/退世界（任意线程 —— Fabric 的 DISCONNECT 回调通常在 Netty 网络线程上）：<b>只</b>置标记。
     * 不在回调线程上碰 CANDIDATES / SURFACES / 渲染状态，也不释放 GL target。
     */
    public static void onWorldUnload() {
        UNLOAD_PENDING.set(true);
    }

    /**
     * 在渲染线程上执行断线清理：清扫描缓存、重置世界锚点并释放全部镜像 target。
     * 由 {@link #onWorldRenderTail} 开头（在 world == null 的提前返回之前）与客户端 tick 钩子调用，
     * 所以回标题 / 重连 / 退出世界里都能走到。非渲染线程调用直接返回并保留标记，绝不跨线程操作 GL。
     */
    public static void drainPendingUnload() {
        if (!UNLOAD_PENDING.get()) {
            return;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        if (!UNLOAD_PENDING.getAndSet(false)) {
            return;
        }
        try {
            lastWorld = null;
            CANDIDATES.clear();
            SURFACES.clear();
            frameCounter = 0;
            releaseAll();
        } catch (Throwable ignored) {
            // 清理失败不影响游戏。
        }
    }

    /** 捕获期间给 {@code MinecraftClient#getFramebuffer} 的 mixin 用：返回当前应写入的帧缓冲。 */
    public static Framebuffer activeFramebuffer() {
        return redirect;
    }

    /** 镜像捕获（递归的那次 WorldRenderer#render）是否正在进行。 */
    public static boolean isCapturing() {
        return capturing;
    }

    /**
     * 捕获期间给 {@code GameRenderer#getCamera} 的 mixin 用：返回镜像虚拟相机。
     * 这样按 {@code gameRenderer.getCamera()} 取景的渲染器（YSM、MTR 的 TrainRendererBase、粒子/雾等）
     * 拿到的都是镜像相机（镜像眼点 + 反射后的朝向）。
     */
    public static Camera activeCamera() {
        CaptureCameras window = captureCameras;
        return window == null ? null : window.mirror();
    }

    /** 捕获期间的主相机（YSM 表达式 / distance_from_camera 用），非捕获期为 null。 */
    public static Camera activeMainCamera() {
        CaptureCameras window = captureCameras;
        return window == null ? null : window.main();
    }

    /**
     * 捕获窗口的相机快照（单次 volatile 读）。给 {@code GameRenderer#getCamera} 的 mixin 用：
     * null = 非捕获期（放行原版）；非 null 时调用方从同一个快照里选 mirror / main，
     * 不会出现 mirror 与 main 分属两个捕获窗口（或一个已发布一个已清）的撕裂。
     */
    public static CaptureCameras captureCameras() {
        return captureCameras;
    }

    /** 是否装了 Sodium（或在用它的世界渲染器）。装了就得不走自建 chunk 列表那条路。 */
    public static boolean terrainRendererPresent() {
        if (terrainRendererPresent == null) {
            boolean found = false;
            for (String name : new String[]{"net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer",
                    "me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer"}) {
                try {
                    Class.forName(name, false, MirrorRenderer.class.getClassLoader());
                    found = true;
                } catch (Throwable ignored) {
                    // 没装
                }
            }
            terrainRendererPresent = found;
        }
        return terrainRendererPresent;
    }

    /**
     * 给 {@code MirrorWorldRendererCullingMixin} 用：按镜像视锥从 BuiltChunkStorage 的全部 BuiltChunk
     * 重建 WorldRenderer 的 visible chunk 列表（SMP ReflectionSections.fill）。
     * ChunkInfo 按 BuiltChunk 缓存复用（和 SMP 一样，避免每帧几千个对象）。
     *
     * @return true = 列表已重建（调用方应 cancel 原版 setupTerrain）；false = 做不了（让原版继续跑）
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static boolean rebuildVisibleChunks(ObjectArrayList<?> chunkInfos, BuiltChunkStorage storage, Frustum frustum) {
        if (chunkInfos == null || storage == null || storage.chunks == null || frustum == null) {
            return false;
        }
        Constructor<?> ctor = chunkInfoConstructor();
        if (ctor == null) {
            return false;
        }
        try {
            if (chunkInfoCacheStorage != storage) {
                CHUNK_INFO_CACHE.clear();
                chunkInfoCacheStorage = storage;
            }
            ObjectArrayList raw = chunkInfos;
            raw.clear();
            for (ChunkBuilder.BuiltChunk chunk : storage.chunks) {
                if (chunk == null || !frustum.isVisible(chunk.getBoundingBox())) {
                    continue;
                }
                Object info = CHUNK_INFO_CACHE.get(chunk);
                if (info == null) {
                    info = ctor.newInstance(chunk, null, 0);
                    CHUNK_INFO_CACHE.put(chunk, info);
                }
                raw.add(info);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Constructor<?> chunkInfoConstructor() {
        if (!chunkInfoResolved) {
            chunkInfoResolved = true;
            try {
                // 不能用 Class.forName("...WorldRenderer$ChunkInfo")：生产环境类名是 intermediary 名，
                // 字符串常量不会跟着 remap。按构造器签名在 WorldRenderer 的内部类里找（同 SMP 的 find()）。
                for (Class<?> inner : WorldRenderer.class.getDeclaredClasses()) {
                    for (Constructor<?> candidate : inner.getDeclaredConstructors()) {
                        Class<?>[] types = candidate.getParameterTypes();
                        if (types.length == 3 && types[0] == ChunkBuilder.BuiltChunk.class
                                && types[1] == Direction.class && types[2] == int.class) {
                            candidate.setAccessible(true);
                            chunkInfoCtor = candidate;
                            return chunkInfoCtor;
                        }
                    }
                }
            } catch (Throwable t) {
                chunkInfoCtor = null;
            }
        }
        return chunkInfoCtor;
    }

    // ------------------------------------------------------------------ target

    private static Framebuffer createMirrorTarget(int width, int height) {
        try {
            SimpleFramebuffer target = new SimpleFramebuffer(Math.max(1, width), Math.max(1, height), true, false);
            target.setTexFilter(GL11.GL_LINEAR);
            if (target.fbo <= 0) {
                return null;
            }
            return target;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void destroyMirrorTarget(Framebuffer target) {
        try {
            target.delete();
        } catch (Throwable ignored) {
            // ignore
        }
    }

    private static void releaseAll() {
        ENGINE.releaseAll();
        ENGINE.setFailed(false);
        CHUNK_INFO_CACHE.clear();
        chunkInfoCacheStorage = null;
        failed = false;
        redirect = null;
    }

    // ------------------------------------------------------------------ 入口（WorldRenderer TAIL）

    /**
     * 由 WorldRenderer 的 TAIL 注入调用（见 MirrorWorldRendererMixin）：主画面画完后，在同一帧里
     * 1) 扫描/选镜面平面并逐个捕获镜像 pass 进各自的 target；2) 合成倒影；3) 给没画反射的镜子画不透明玻璃回退。
     *
     * <p>为什么放在 TAIL（而不是像 SMP 那样在 HEAD）：Fabric API 的 WorldRendererMixin 在整个 render
     * 期间用一个共享的 WorldRenderContext。若在 HEAD 做嵌套 render，会把它覆盖成镜像参数；放在 TAIL 时
     * 主 pass 的 START / AFTER_SETUP / BEFORE_ENTITIES / AFTER_ENTITIES / AFTER_TRANSLUCENT 都已经用
     * 主视角参数派发完毕，主视角渲染不受影响。
     */
    public static void onWorldRenderTail(WorldRenderer worldRenderer, MatrixStack viewStack, float tickDelta,
                                         long limitTime, Camera camera, GameRenderer gameRenderer,
                                         LightmapTextureManager lightmapTextureManager, Matrix4f projectionMatrix) {
        if (capturing) {
            return;
        }
        // 断线回调（Netty 线程）只置 UNLOAD_PENDING；真正的清空 / FBO 释放在这里（渲染线程）做。
        // 必须放在下面 world == null 的提前返回之前：即使没有 world 也要能走到清理路径。
        drainPendingUnload();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        // 换世界/重连的第一帧：重置光影检测状态。
        if (client.world != null && client.world != lastWorld) {
            irisResolved = false;
            irisApiInstance = null;
            irisIsShaderPackInUse = null;
            irisPackActive = false;
            irisStateLogged = false;
        }
        // 每帧刷新一次光影开关状态（反射调 IrisApi#isShaderPackInUse，开销可忽略）。
        updateIrisState();
        entityPhase = false;

        ClientWorld world = client.world;
        if (world == null || client.player == null || camera == null || worldRenderer == null
                || viewStack == null || gameRenderer == null || lightmapTextureManager == null
                || projectionMatrix == null) {
            return;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }

        Matrix4f mainView = null;
        Vec3d camPos = null;

        // ---- 1) 捕获 ----
        if (irisPackActive) {
            // 开光影：不做镜像捕获、不碰光影管线；下面仍会给镜子画不透明玻璃回退。
            if (!irisStateLogged) {
                irisStateLogged = true;
                LteLog.LOGGER.info("[lte] mirror reflection: shader pack is active - planar reflection skipped, opaque glass fallback shown");
            }
        } else {
            irisStateLogged = false;
        }
        Set<String> reflectedKeys = Collections.emptySet();
        try {
            if (world != lastWorld) {
                lastWorld = world;
                releaseAll();
                CANDIDATES.clear();
                SURFACES.clear();
                frameCounter = 0;
                // 换世界后给之前加载失败的自定义 shader 一次重试机会（已加载成功的会被 getter 直接复用）。
                fallbackProgramTried = false;
            }
            frameCounter++;
            if (frameCounter % SCAN_INTERVAL_FRAMES == 1) {
                scan(client, world);
            }
            if (CANDIDATES.isEmpty()) {
                // 即使附近没有镜子，也要让引擎回收过期的反射缓冲。
                ENGINE.abortFrame(System.nanoTime());
                return;
            }
            mainView = new Matrix4f(viewStack.peek().getPositionMatrix());
            camPos = camera.getPos();
            if (!irisPackActive && !failed && !ENGINE.isFailed()) {
                frameLimitTime = limitTime;
                frameLightmap = lightmapTextureManager;
                reflectedKeys = captureForFrame(client, camera, projectionMatrix, tickDelta, mainView, camPos);
            } else {
                ENGINE.abortFrame(System.nanoTime());
            }
        } catch (Throwable t) {
            failCapture(client, t);
        }

        // ---- 2) 回退（没画反射的镜子） ----
        if (mainView == null || camPos == null) {
            return;
        }
        try {
            // 回退层走 Tessellator / BufferRenderer，画进当前绑定的帧缓冲：先确保是主帧缓冲。
            bindMainFramebuffer(client);
            drawFallbacks(client, world, reflectedKeys, mainView, projectionMatrix, camPos);
        } catch (Throwable t) {
            if (!compositeWarned) {
                compositeWarned = true;
                LteLog.LOGGER.warn("[lte] mirror composite/fallback failed (reflection capture keeps running)", t);
            }
        }
    }

    /**
     * 本帧的捕获 + 合成。
     *
     * @return 成功画出倒影的平面 key（回退层跳过这些平面）
     */
    private static Set<String> captureForFrame(MinecraftClient client, Camera camera, Matrix4f projectionMatrix,
                                               float tickDelta, Matrix4f mainView, Vec3d camPos) {
        int fbW = client.getWindow().getFramebufferWidth();
        int fbH = client.getWindow().getFramebufferHeight();
        if (fbW < 16 || fbH < 16) {
            ENGINE.abortFrame(System.nanoTime());
            return Collections.emptySet();
        }
        MirrorEngine.Pass root = new MirrorEngine.Pass(camera,
                new double[]{camPos.x, camPos.y, camPos.z}, toArray(mainView), toArray(projectionMatrix), 0, tickDelta);
        ENGINE.beginFrame(root, SURFACES, fbW, fbH, System.nanoTime());
        if (ENGINE.isFailed()) {
            failed = true;
            ENGINE.abortFrame(System.nanoTime());
            return Collections.emptySet();
        }
        // 创建 / 释放 target 会改绑 FBO（initFbo / delete 结尾都把 FBO 绑回 0），合成前把主帧缓冲绑回来。
        bindMainFramebuffer(client);
        Set<String> keys = ENGINE.composite();
        if (ENGINE.isFailed()) {
            failed = true;
        }
        return keys;
    }

    /** 把主帧缓冲（含完整视口）绑回来；捕获中途提前返回时 FBO 可能停在 0 或某个 target 上。 */
    private static void bindMainFramebuffer(MinecraftClient client) {
        try {
            client.getFramebuffer().beginWrite(true);
        } catch (Throwable ignored) {
            // ignore
        }
    }

    /**
     * 实体循环结束（WorldRenderer#render 里画完实体后调用 {@code RenderLayer.getEntitySolid} 的位置，见
     * MirrorWorldRendererMixin）：虚拟相机从这里起按第一人称语义回答 isThirdPerson()，MTR 的列车偏移才正确。
     */
    public static void onEntityPhaseEnd() {
        if (capturing) {
            entityPhase = false;
        }
    }

    private static void failCapture(MinecraftClient client, Throwable t) {
        failed = true;
        ENGINE.releaseAll();
        ENGINE.setFailed(true);
        CHUNK_INFO_CACHE.clear();
        chunkInfoCacheStorage = null;
        redirect = null;
        try {
            // 异常路径兜底：确保后续 GUI 绘制回到主帧缓冲。
            client.getFramebuffer().beginWrite(true);
        } catch (Throwable ignored) {
            // ignore
        }
        LteLog.LOGGER.warn("[lte] mirror reflection disabled after render error", t);
    }

    // ------------------------------------------------------------------ 扫描 / 生命周期

    private static void scan(MinecraftClient client, ClientWorld world) {
        CANDIDATES.clear();
        SURFACES.clear();
        if (client.player == null) {
            return;
        }
        NearbyBlocks.scan(world, client.player.getBlockPos(), SCAN_RADIUS_H, SCAN_RADIUS_V, SCAN_RADIUS_V,
                state -> state.getBlock() instanceof MirrorBlock || state.getBlock() instanceof MirrorFullBlock,
                (chunk, pos, state) -> {
                    if (state.getBlock() instanceof MirrorBlock) {
                        addFace(pos, state.get(MirrorBlock.FACING), false);
                    } else {
                        for (Direction facing : MIRROR_FACES) addFace(pos, facing, true);
                    }
                });
    }

    private static void addFace(BlockPos pos, Direction facing, boolean fullBlock) {
        MirrorSurface surface = fullBlock ? MirrorSurface.ofFullFace(pos, facing) : MirrorSurface.of(pos, facing);
        CANDIDATES.add(new MirrorRef(pos, facing, surface, fullBlock));
        SURFACES.add(surface);
    }

    private static void updateIrisState() {
        boolean wasActive = irisPackActive;
        try {
            if (!irisResolved) {
                irisResolved = true;
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApiInstance = api.getMethod("getInstance").invoke(null);
                irisIsShaderPackInUse = api.getMethod("isShaderPackInUse");
            }
            if (irisApiInstance != null && irisIsShaderPackInUse != null) {
                irisPackActive = Boolean.TRUE.equals(irisIsShaderPackInUse.invoke(irisApiInstance));
            }
        } catch (Throwable t) {
            // 没有 Iris / API 变了：当作"未开光影"。
            irisResolved = true;
            irisApiInstance = null;
            irisIsShaderPackInUse = null;
            irisPackActive = false;
        }
        if (wasActive != irisPackActive) {
            LteLog.LOGGER.info("[lte] mirror reflection: Iris shader pack {} - planar reflection {}",
                    irisPackActive ? "enabled" : "disabled",
                    irisPackActive ? "skipped (opaque glass fallback)" : "active");
        }
    }

    // ------------------------------------------------------------------ EntityCulling 旁路

    private static void resolveEntityCulling() {
        if (ecResolved) {
            return;
        }
        ecResolved = true;
        try {
            Class<?> api = Class.forName("dev.tr7zw.entityculling.versionless.api.EntityCullingAPIVersionless");
            ecIsRenderBypass = api.getMethod("isRenderBypass");
            ecSetRenderBypass = api.getMethod("setRenderBypass", boolean.class);
        } catch (Throwable ignored) {
            ecIsRenderBypass = null;
            ecSetRenderBypass = null;
        }
    }

    /** @return 是否成功切到旁路（true 时调用方负责用 restoreEntityCullingBypass 恢复）。 */
    private static boolean applyEntityCullingBypass() {
        resolveEntityCulling();
        if (ecIsRenderBypass == null || ecSetRenderBypass == null) {
            return false;
        }
        try {
            ecSetRenderBypass.invoke(null, true);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void restoreEntityCullingBypass(boolean applied, boolean previous) {
        if (!applied || ecSetRenderBypass == null) {
            return;
        }
        try {
            ecSetRenderBypass.invoke(null, previous);
        } catch (Throwable ignored) {
            // ignore
        }
    }

    private static boolean readEntityCullingBypass() {
        if (ecIsRenderBypass == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(ecIsRenderBypass.invoke(null));
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 捕获（SMP DirectRenderer.capture）

    /**
     * 把一次镜像 pass（MirrorEngine 生成好的 eye / view / 斜近平面投影）渲染进 capture.into。
     * 对照 Simply Mirrors Plus 的 DirectRenderer.capture：
     * <ul>
     *   <li>虚拟相机：update(world, cameraEntity, true, false, tickDelta) 后按 SMP 规则设镜像眼位与朝向；</li>
     *   <li>GL/客户端状态：chunkCullingEnabled=false、正面绕序 CW（det=-1 绕序翻转）、
     *       MinecraftClient#getFramebuffer 重定向到 target、WorldRenderer 簿记、EntityCulling 旁路；</li>
     *   <li>清屏（天空底色 + 深度）→ setupFrustum(镜像剔除投影) → worldRenderer.render(...)；</li>
     *   <li>结束后原样恢复全部状态（含两个 dispatcher 相机、chunkInfos、视锥、投影/雾/颜色/贴图、FBO 视口）。</li>
     * </ul>
     */
    private static boolean captureInto(MirrorEngine.Capture capture) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client == null ? null : client.world;
        if (world == null || client.player == null) {
            return false;
        }
        MirrorEngine.Pass parent = capture.parent;
        MirrorEngine.Pass self = capture.self;
        MirrorSurface surface = capture.surface;
        Framebuffer target = capture.into;
        if (target == null || target.fbo <= 0) {
            return false;
        }
        Camera parentCamera = parent.camera;
        float tickDelta = parent.tickDelta;

        Vec3d mirrorEye = new Vec3d(self.eye[0], self.eye[1], self.eye[2]);
        Matrix4f mirrorView = new Matrix4f().set(self.view);
        Matrix4f renderProjection = new Matrix4f().set(self.projection);
        Matrix4f cullProjection = new Matrix4f().set(capture.perspective);

        // 虚拟相机：眼点在镜面后方（镜像眼点），朝向 = SMP 的镜像 yaw/pitch 规则；
        // focusedEntity = 相机实体（通常是玩家自己），按第三人称语义构造（isThirdPerson 由 MirrorCamera 按阶段回答）。
        Entity camEntity = client.getCameraEntity() != null ? client.getCameraEntity() : client.player;
        MIRROR_CAMERA.update(client.world, camEntity, true, false, tickDelta);
        float mirrorYaw;
        float mirrorPitch;
        if (surface.ny != 0) {
            // 水平镜面（法线朝上/下）：反射方向 = (dx, -dy, dz)，yaw 不变、pitch 取反。
            mirrorYaw = parentCamera.getYaw();
            mirrorPitch = -parentCamera.getPitch();
        } else {
            mirrorYaw = surface.nz != 0 ? 180.0F - parentCamera.getYaw() : -parentCamera.getYaw();
            mirrorPitch = parentCamera.getPitch();
        }
        MIRROR_CAMERA.setPose(mirrorEye, mirrorYaw, mirrorPitch);

        MatrixStack mirrorMatrices = new MatrixStack();
        mirrorMatrices.multiplyPositionMatrix(mirrorView);
        mirrorMatrices.peek().getNormalMatrix().set(new Matrix3f(mirrorView));

        WorldRenderer worldRenderer = client.worldRenderer;
        MirrorWorldRendererAccess access = (MirrorWorldRendererAccess) (Object) worldRenderer;

        // ---- 保存将被改动的全部状态 ----
        double savedLastX = access.mtrlte$getLastCameraX();
        double savedLastY = access.mtrlte$getLastCameraY();
        double savedLastZ = access.mtrlte$getLastCameraZ();
        double savedLastPitch = access.mtrlte$getLastCameraPitch();
        double savedLastYaw = access.mtrlte$getLastCameraYaw();
        boolean savedShouldUpdate = access.mtrlte$getShouldUpdate();
        java.util.concurrent.atomic.AtomicLong nextUpdateTime = access.mtrlte$getNextUpdateTime();
        long savedNextUpdateTime = nextUpdateTime.get();
        boolean savedChunkCulling = client.chunkCullingEnabled;
        ObjectArrayList<?> chunkInfos = access.mtrlte$getChunkInfos();
        List<Object> savedChunkInfos = copyChunkInfos(chunkInfos);
        Frustum savedFrustum = access.mtrlte$getFrustum();

        // 注意：必须在 redirect 设置之前拿主帧缓冲，否则 getFramebuffer 的 mixin 会返回镜像 target。
        Framebuffer mainFb = client.getFramebuffer();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix3f savedInvView = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        float savedFogStart = RenderSystem.getShaderFogStart();
        float savedFogEnd = RenderSystem.getShaderFogEnd();
        float[] savedFogColor = RenderSystem.getShaderFogColor().clone();
        FogShape savedFogShape = RenderSystem.getShaderFogShape();
        float[] savedColor = RenderSystem.getShaderColor().clone();
        int[] savedTextures = new int[12];
        EntityRenderDispatcher entityDispatcher = client.getEntityRenderDispatcher();
        BlockEntityRenderDispatcher blockEntityDispatcher = client.getBlockEntityRenderDispatcher();
        Camera savedEntityDispatcherCamera = entityDispatcher != null ? entityDispatcher.camera : null;
        Camera savedBlockEntityDispatcherCamera = blockEntityDispatcher != null ? blockEntityDispatcher.camera : null;
        int savedFrontFace = GL11.glGetInteger(GL11.GL_FRONT_FACE);

        boolean ok = false;
        boolean ecBypassApplied = false;
        boolean ecPrevBypass = false;
        try {
            // 捕获窗口相机快照：在 capturing=true 之后整体发布（清理时先清快照再降 capturing），
            // 快照生命周期落在窗口内；worker 单次读快照不会拿到半发布 / 半清理的 mirror+main。
            // 放在 try 里：即使设置过程（如快照分配）抛异常，finally 也会把状态复原。
            capturing = true;
            captureCameras = new CaptureCameras(MIRROR_CAMERA, parentCamera);
            entityPhase = true;
            redirect = target;
            for (int i = 0; i < savedTextures.length; i++) {
                savedTextures[i] = RenderSystem.getShaderTexture(i);
            }

            // EntityCulling：按主视角异步遮挡剔实体的 mod 在镜像 pass 里会把倒影里的实体/方块实体整批剔掉，
            // 捕获期间临时旁路它的 isCulled()（见它的公开 API setRenderBypass）。
            resolveEntityCulling();
            ecPrevBypass = readEntityCullingBypass();
            ecBypassApplied = applyEntityCullingBypass();

            // 区块图簿记（Sodium 路径会跑原版 setupTerrain，需要这些）：
            // 让本次镜像 pass 不触发"按虚拟相机位置重排整张区块可见图"的异步全量更新，
            // 又强制它按镜像视锥重新 applyFrustum（lastCameraPitch/Yaw = NaN 恒不等）。
            // 捕获结束后把簿记原样还回去（主 pass 这一帧已经跑完），下一帧主 pass 照常按主相机决定更新。
            access.mtrlte$setLastCameraX(Math.floor(mirrorEye.x / 8.0));
            access.mtrlte$setLastCameraY(Math.floor(mirrorEye.y / 8.0));
            access.mtrlte$setLastCameraZ(Math.floor(mirrorEye.z / 8.0));
            access.mtrlte$setLastCameraPitch(Double.NaN);
            access.mtrlte$setLastCameraYaw(Double.NaN);
            access.mtrlte$setShouldUpdate(false);
            nextUpdateTime.set(Long.MAX_VALUE); // 屏蔽 "区块重建超时 → 全量更新" 分支

            client.chunkCullingEnabled = false; // 不按主视角的遮挡关系剔除区块

            // 镜像 pass 的投影 = crop+翻转+斜近平面（实体走 RenderSystem 投影，地形走 render 参数里的投影）。
            RenderSystem.setProjectionMatrix(renderProjection, VertexSorter.BY_DISTANCE);
            RenderSystem.setInverseViewRotationMatrix(new Matrix3f(mirrorView).invert());

            // 实体 / 方块实体走 Immediate + BufferRenderer，着色器用 RenderSystem.getModelViewMatrix()；
            // 主 pass 里它是单位矩阵（顶点已带视图矩阵写入缓冲）。捕获期间显式压入单位矩阵，保证一致。
            MatrixStack mvStack = RenderSystem.getModelViewStack();
            mvStack.push();
            try {
                mvStack.loadIdentity();
                RenderSystem.applyModelViewMatrix();

                // SMP：清成天空底色 + 清深度，然后绑定 target 视口。
                target.setClearColor(0.615F, 0.718F, 0.792F, 1.0F);
                RenderSystem.depthMask(true);
                target.clear(MinecraftClient.IS_SYSTEM_MAC);
                target.beginWrite(true);

                // 剔除视锥用「未斜切、已 crop + 翻转」的投影（SMP capture.perspective）。
                worldRenderer.setupFrustum(mirrorMatrices, mirrorEye, cullProjection);

                // 注意：新版捕获的投影已做 x 翻转（crop+flipped，det=-1），镜像视图矩阵本身也是反射（det=-1），
                // 两者相乘后屏幕绕序仍是 CCW；这里再切 GL_CW 会把所有单面几何（地形、MTR 车体外壳）全剔掉。
                GL11.glFrontFace(GL11.GL_CCW);
                try {
                    worldRenderer.render(mirrorMatrices, tickDelta, frameLimitTime, false, MIRROR_CAMERA,
                            client.gameRenderer, frameLightmap, renderProjection);
                    ok = true;
                } finally {
                    GL11.glFrontFace(savedFrontFace);
                }
            } finally {
                mvStack.pop();
                RenderSystem.applyModelViewMatrix();
            }
        } finally {
            // 清理顺序与发布相反：先清快照再降 capturing 标记（快照生命周期 ⊆ 捕获窗口）。
            // 两步之间读快照的 worker 拿到 null → 放行原版主相机，仍等于窗口内 YSM 应得的 main 相机。
            captureCameras = null;
            capturing = false;
            entityPhase = false;
            redirect = null;

            restoreEntityCullingBypass(ecBypassApplied, ecPrevBypass);

            // 恢复主帧缓冲与视口
            try {
                mainFb.beginWrite(true);
            } catch (Throwable ignored) {
                // ignore
            }

            // 恢复投影 / 视图相关 uniform
            RenderSystem.setProjectionMatrix(savedProjection, VertexSorter.BY_DISTANCE);
            RenderSystem.setInverseViewRotationMatrix(savedInvView);
            RenderSystem.setShaderFogStart(savedFogStart);
            RenderSystem.setShaderFogEnd(savedFogEnd);
            RenderSystem.setShaderFogColor(savedFogColor[0], savedFogColor[1], savedFogColor[2], savedFogColor[3]);
            RenderSystem.setShaderFogShape(savedFogShape);
            RenderSystem.setShaderColor(savedColor[0], savedColor[1], savedColor[2], savedColor[3]);
            for (int i = 0; i < savedTextures.length; i++) {
                RenderSystem.setShaderTexture(i, savedTextures[i]);
            }
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            GL11.glFrontFace(savedFrontFace);

            // 递归的 WorldRenderer#render 会把两个 dispatcher 的相机换成镜像相机；下一次主 pass 会在
            // HEAD 里自己再 configure 一次，这里先换回主相机只是防御（异常路径 / 别的调用方）。
            try {
                if (entityDispatcher != null && savedEntityDispatcherCamera != null) {
                    entityDispatcher.configure(client.world, savedEntityDispatcherCamera, client.targetedEntity);
                }
                if (blockEntityDispatcher != null && savedBlockEntityDispatcherCamera != null) {
                    blockEntityDispatcher.configure(client.world, savedBlockEntityDispatcherCamera,
                            client.crosshairTarget);
                }
            } catch (Throwable ignored) {
                // ignore
            }

            // 恢复区块可见列表、视锥引用与簿记（主 pass 这一帧已跑完；下一帧按主相机自会重新计算）。
            client.chunkCullingEnabled = savedChunkCulling;
            restoreChunkInfos(chunkInfos, savedChunkInfos);
            try {
                access.mtrlte$setFrustum(savedFrustum);
            } catch (Throwable ignored) {
                // ignore
            }
            access.mtrlte$setLastCameraX(savedLastX);
            access.mtrlte$setLastCameraY(savedLastY);
            access.mtrlte$setLastCameraZ(savedLastZ);
            access.mtrlte$setLastCameraPitch(savedLastPitch);
            access.mtrlte$setLastCameraYaw(savedLastYaw);
            access.mtrlte$setShouldUpdate(savedShouldUpdate);
            nextUpdateTime.set(savedNextUpdateTime);
        }
        return ok;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<Object> copyChunkInfos(ObjectArrayList<?> chunkInfos) {
        List<Object> copy = new ArrayList<>();
        if (chunkInfos != null) {
            for (Object info : chunkInfos) {
                copy.add(info);
            }
        }
        return copy;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void restoreChunkInfos(ObjectArrayList<?> chunkInfos, List<Object> saved) {
        if (chunkInfos == null || saved == null) {
            return;
        }
        try {
            ObjectArrayList raw = chunkInfos;
            raw.clear();
            raw.addAll(saved);
        } catch (Throwable ignored) {
            // ignore
        }
    }

    private static float[] toArray(Matrix4f matrix) {
        return matrix.get(new float[16]);
    }

    // ------------------------------------------------------------------ 回退（不透明玻璃）

    /**
     * 给本帧没有画反射的镜子画不透明磨砂玻璃 quad（玻璃贴图 + 灰蓝着色，贴图 alpha 被忽略、输出 alpha=1）。
     * 覆盖：本帧没有捕获（光影降级 / 没选到平面 / 捕获失败 / 超距离 / 被挡住）、别的平面的镜子、
     * 掠射被拒的那一面。
     *
     * <p>用自定义 core shader {@code mirror_fallback}：采样 minecraft:block/glass 贴图的 RGB（玻璃贴图
     * 透明像素的灰底也按不透明画出）、强制 alpha=1、不开混合，所以看到的是整块实心玻璃板而不是透明框架。
     * 开光影（约定完全不碰光影管线）或贴图 / shader 不可用时，退回原版 position_color 纯色灰蓝不透明面。
     */
    private static void drawFallbacks(MinecraftClient client, ClientWorld world, Set<String> reflectedKeys,
                                      Matrix4f mainView, Matrix4f mainProjection, Vec3d camPos) {
        FALLBACK_VERTICES.clear();
        Matrix4f camToClip = new Matrix4f(mainProjection).mul(mainView);
        Frustum frustum = new Frustum(new Matrix4f(mainView), new Matrix4f(mainProjection));
        frustum.setPosition(camPos.x, camPos.y, camPos.z);
        float[] in = new float[4 * 9];
        float[] clipped = new float[8 * 9];

        for (int i = 0; i < CANDIDATES.size(); i++) {
            MirrorRef ref = CANDIDATES.get(i);
            BlockState state = world.getBlockState(ref.pos);
            if (ref.full) {
                // 满方块面只看方块类型（没有 FACING 状态）：方块还在就有效。
                if (!(state.getBlock() instanceof MirrorFullBlock)) {
                    continue;
                }
                // 被相邻满方块 / 薄镜 / 不透明满方块盖住的那一面是内部面或背面，不画回退。
                BlockPos neighborPos = ref.pos.offset(ref.facing);
                BlockState neighbor = world.getBlockState(neighborPos);
                if (neighbor.getBlock() instanceof MirrorFullBlock
                        || neighbor.getBlock() instanceof MirrorBlock
                        || neighbor.isOpaqueFullCube(world, neighborPos)) {
                    continue;
                }
            } else if (!(state.getBlock() instanceof MirrorBlock) || state.get(MirrorBlock.FACING) != ref.facing) {
                continue;
            }
            if (reflectedKeys.contains(ref.surface.planeKey())) {
                continue; // 这面墙这一帧有倒影
            }
            if (!ref.surface.frontFacing(camPos.x, camPos.y, camPos.z, 0.05)) {
                continue;
            }
            double dx = ref.surface.cx - camPos.x;
            double dy = ref.surface.cy - camPos.y;
            double dz = ref.surface.cz - camPos.z;
            if (dx * dx + dy * dy + dz * dz > MAX_MIRROR_DISTANCE_SQ) {
                continue;
            }
            if (!frustum.isVisible(new Box(ref.pos))) {
                continue;
            }

            if (ref.full) {
                // 满方块面：回退 quad 与合成 quad 同位置（表面外 0.001 格，writeCorners 自带），不和方块面 z-fight。
                ref.surface.writeCorners(CORNERS);
            } else {
                fillCorners(ref.pos, ref.facing, FALLBACK_DEPTH);
            }
            // 属性：clip xyzw + 相机相对位置 xyz + 块内 uv。
            for (int c = 0; c < 4; c++) {
                float px = (float) (CORNERS[c * 3] - camPos.x);
                float py = (float) (CORNERS[c * 3 + 1] - camPos.y);
                float pz = (float) (CORNERS[c * 3 + 2] - camPos.z);
                int o = c * 9;
                in[o] = camToClip.m00() * px + camToClip.m10() * py + camToClip.m20() * pz + camToClip.m30();
                in[o + 1] = camToClip.m01() * px + camToClip.m11() * py + camToClip.m21() * pz + camToClip.m31();
                in[o + 2] = camToClip.m02() * px + camToClip.m12() * py + camToClip.m22() * pz + camToClip.m32();
                in[o + 3] = camToClip.m03() * px + camToClip.m13() * py + camToClip.m23() * pz + camToClip.m33();
                in[o + 4] = px;
                in[o + 5] = py;
                in[o + 6] = pz;
                in[o + 7] = CORNER_UVS[c * 2];
                in[o + 8] = CORNER_UVS[c * 2 + 1];
            }
            int n = clipQuad(in, 4, clipped);
            if (n < 3) {
                continue;
            }
            for (int t = 1; t + 1 < n; t++) {
                addFallbackVertex(clipped, 0);
                addFallbackVertex(clipped, t);
                addFallbackVertex(clipped, t + 1);
            }
        }
        if (FALLBACK_VERTICES.isEmpty()) {
            return;
        }

        Sprite sprite = resolveGlassSprite(client);
        // 开光影时不碰光影管线：不加载/不使用自定义 shader，直接画原版 position_color 纯色不透明面。
        ShaderProgram glassProgram = irisPackActive ? null : fallbackProgram(client);
        int savedTex0 = RenderSystem.getShaderTexture(0);
        float[] savedColor = RenderSystem.getShaderColor().clone();
        MatrixStack mvStack = RenderSystem.getModelViewStack();
        mvStack.push();
        try {
            mvStack.loadIdentity();
            mvStack.multiplyPositionMatrix(mainView);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(mainProjection, VertexSorter.BY_DISTANCE);

            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false); // 只盖住镜面本身，不改主场景深度
            RenderSystem.disableBlend(); // 不透明
            RenderSystem.disableCull();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            if (glassProgram != null && sprite != null) {
                // 自定义 shader：采样玻璃贴图 RGB、忽略贴图 alpha、强制 alpha=1（不透明磨砂玻璃板）。
                RenderSystem.setShader(() -> glassProgram);
                RenderSystem.setShaderTexture(0, SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
                float u0 = sprite.getMinU();
                float u1 = sprite.getMaxU();
                float v0 = sprite.getMinV();
                float v1 = sprite.getMaxV();
                buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE);
                for (int i = 0; i < FALLBACK_VERTICES.size(); i++) {
                    float[] v = FALLBACK_VERTICES.get(i);
                    buffer.vertex((double) v[0], (double) v[1], (double) v[2])
                            .color(FROST_R, FROST_G, FROST_B, 1.0F)
                            .texture(u0 + (u1 - u0) * v[3], v0 + (v1 - v0) * v[4])
                            .next();
                }
            } else {
                // 开光影 / 拿不到玻璃贴图（资源重载/被删）/ 自定义 shader 加载失败：
                // 退成纯色灰蓝不透明面（原版 position_color，alpha=1，不 discard），至少不是透空板。
                RenderSystem.setShader(GameRenderer::getPositionColorProgram);
                buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
                for (int i = 0; i < FALLBACK_VERTICES.size(); i++) {
                    float[] v = FALLBACK_VERTICES.get(i);
                    buffer.vertex((double) v[0], (double) v[1], (double) v[2])
                            .color(FROST_R, FROST_G, FROST_B, 1.0F)
                            .next();
                }
            }
            BufferRenderer.drawWithGlobalProgram(buffer.end());
        } finally {
            RenderSystem.setShaderTexture(0, savedTex0);
            RenderSystem.setShaderColor(savedColor[0], savedColor[1], savedColor[2], savedColor[3]);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            mvStack.pop();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(mainProjection, VertexSorter.BY_DISTANCE);
        }
    }

    /** 取（懒加载）不透明玻璃回退用自定义 core shader（采样玻璃贴图、忽略 alpha、强制不透明）。 */
    private static ShaderProgram fallbackProgram(MinecraftClient client) {
        if (fallbackProgram == null && !fallbackProgramTried) {
            fallbackProgramTried = true;
            try {
                fallbackProgram = new ShaderProgram(client.getResourceManager(), "mirror_fallback",
                        VertexFormats.POSITION_COLOR_TEXTURE);
            } catch (Throwable t) {
                if (!fallbackProgramWarned) {
                    fallbackProgramWarned = true;
                    LteLog.LOGGER.warn("[lte] mirror fallback shader minecraft:shaders/core/mirror_fallback failed to load; solid opaque fallback used", t);
                }
            }
        }
        return fallbackProgram;
    }

    private static Sprite resolveGlassSprite(MinecraftClient client) {
        try {
            AbstractTexture texture = client.getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
            if (texture instanceof SpriteAtlasTexture atlas) {
                return atlas.getSprite(new Identifier("minecraft", "block/glass"));
            }
        } catch (Throwable ignored) {
            // 拿不到就用纯色回退
        }
        return null;
    }

    /** 裁剪带 uv 的四边形（属性布局见 drawFallbacks），返回顶点数。 */
    private static int clipQuad(float[] in, int count, float[] out) {
        int stride = 9;
        int outCount = 0;
        for (int i = 0; i < count; i++) {
            int a = i * stride;
            int b = ((i + 1) % count) * stride;
            float aw = in[a + 3];
            float bw = in[b + 3];
            boolean aIn = aw >= CLIP_EPS_W;
            boolean bIn = bw >= CLIP_EPS_W;
            if (aIn) {
                System.arraycopy(in, a, out, outCount * stride, stride);
                outCount++;
            }
            if (aIn != bIn) {
                float t = (CLIP_EPS_W - aw) / (bw - aw);
                int o = outCount * stride;
                for (int k = 0; k < stride; k++) {
                    out[o + k] = in[a + k] + t * (in[b + k] - in[a + k]);
                }
                out[o + 3] = CLIP_EPS_W;
                outCount++;
            }
        }
        return outCount;
    }

    private static void addFallbackVertex(float[] clipped, int index) {
        int o = index * 9;
        FALLBACK_VERTICES.add(new float[]{clipped[o + 4], clipped[o + 5], clipped[o + 6],
                clipped[o + 7], clipped[o + 8]});
    }

    // ------------------------------------------------------------------ 镜面几何

    /** 填 4 个世界坐标角点（12 个 double 进 {@link #CORNERS}），平面在方块朝向的正面、离背面边 depth 格。 */
    private static void fillCorners(BlockPos pos, Direction facing, float depth) {
        double x0 = pos.getX();
        double y0 = pos.getY();
        double z0 = pos.getZ();
        double x1 = x0 + 1.0;
        double y1 = y0 + 1.0;
        double z1 = z0 + 1.0;
        switch (facing) {
            case SOUTH -> {
                double z = z0 + depth;
                setCorner(0, x0, y0, z);
                setCorner(1, x1, y0, z);
                setCorner(2, x1, y1, z);
                setCorner(3, x0, y1, z);
            }
            case NORTH -> {
                double z = z1 - depth;
                setCorner(0, x0, y0, z);
                setCorner(1, x1, y0, z);
                setCorner(2, x1, y1, z);
                setCorner(3, x0, y1, z);
            }
            case EAST -> {
                double x = x0 + depth;
                setCorner(0, x, y0, z0);
                setCorner(1, x, y0, z1);
                setCorner(2, x, y1, z1);
                setCorner(3, x, y1, z0);
            }
            case WEST -> {
                double x = x1 - depth;
                setCorner(0, x, y0, z0);
                setCorner(1, x, y0, z1);
                setCorner(2, x, y1, z1);
                setCorner(3, x, y1, z0);
            }
            case UP -> {
                // 贴地面、正面朝上：背面在 y0，镜面在 y0 + depth。
                double y = y0 + depth;
                setCorner(0, x0, y, z0);
                setCorner(1, x1, y, z0);
                setCorner(2, x1, y, z1);
                setCorner(3, x0, y, z1);
            }
            case DOWN -> {
                // 贴天花板、正面朝下：背面在 y1，镜面在 y1 - depth。
                double y = y1 - depth;
                setCorner(0, x0, y, z0);
                setCorner(1, x1, y, z0);
                setCorner(2, x1, y, z1);
                setCorner(3, x0, y, z1);
            }
            default -> {
                setCorner(0, x0, y0, z0);
                setCorner(1, x1, y0, z0);
                setCorner(2, x1, y1, z0);
                setCorner(3, x0, y1, z0);
            }
        }
    }

    private static void setCorner(int index, double x, double y, double z) {
        CORNERS[index * 3] = x;
        CORNERS[index * 3 + 1] = y;
        CORNERS[index * 3 + 2] = z;
    }

    // ------------------------------------------------------------------ 数据结构

    /** 扫描到的镜面方块（位置 + 朝向/面法线 + 预建的 MirrorSurface，planeKey 用于回退跳过）。 */
    private static final class MirrorRef {
        final BlockPos pos;
        /** 薄镜：FACING 六向之一（面法线）；满方块面：六向之一（面法线）。 */
        final Direction facing;
        final MirrorSurface surface;
        /** true = 满方块六面镜的一个面（不校验 FACING）；false = 薄镜。 */
        final boolean full;

        MirrorRef(BlockPos pos, Direction facing, MirrorSurface surface, boolean full) {
            this.pos = pos;
            this.facing = facing;
            this.surface = surface;
            this.full = full;
        }
    }

    /**
     * 镜像虚拟相机：Camera 的 setPos / setRotation 是 protected，继承一个就够，不需要 mixin。
     * isThirdPerson() 按阶段回答：实体循环阶段 true（WorldRenderer 才会画玩家自己），
     * 之后 false（MTR 的 TrainRendererBase 用 camera.getPos() 做列车偏移，避免取到玩家眼位）。
     */
    private static final class MirrorCamera extends Camera {
        void setPose(Vec3d pos, float yaw, float pitch) {
            this.setPos(pos);
            this.setRotation(yaw, pitch);
        }

        @Override
        public boolean isThirdPerson() {
            return super.isThirdPerson() && entityPhase;
        }
    }
}
