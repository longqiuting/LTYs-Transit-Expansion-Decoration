// 镜面捕获引擎：移植自 Simply Mirrors Plus 1.20.1（MIT，malidev）client/MirrorEngine（去掉 SMP 的
// 预览/背景/配置/时域历史/嵌套反射，保留骨架）：
//
//   1) 选面分组（visiblePlanes）：MirrorFaceSelector 选出视锥内、朝向相机、28 格内的镜面面片，按
//      planeKey 分组 —— 同一面墙上的所有镜子是一组，共用一次捕获（SMP 的 Group/Slot）；
//   2) 视线（inSight）：MirrorSight.any 做 DDA，被挡住的平面 4 帧内不再重复试；
//   3) 每帧最多捕获 LIVE_PLANES 个平面（SMP HIGH: livePlanes = 6）：crop() 算出镜面在**主画面**上的
//      NDC 包围矩形（外扩 4 像素、按 32 对齐、不变分辨率），fit() 拿到/复用该尺寸的 target（按平面
//      planeKey 缓存在 Slot 里，5 秒没用到就释放），capture() 生成镜像眼位 / 视图 / 斜近平面投影，
//      再交给平台回调 captureInto 真正递归渲染；
//   4) composite()：把本帧每个成功的 Slot 交给平台回调合成到主画面，返回成功画出的平面 key 集合
//      （回退层跳过这些平面）。
//
// 与 SMP 一致的数学（别改）：
//   - 镜像眼位 eye' = 镜面平面反射 parent.eye；
//   - 镜像视图 view' = parent.view · R（R = I − 2nnᵀ）；原版 view 只含旋转、顶点是相机相对坐标，
//     配上眼位 eye' 正好等价于「镜像相机看被镜像的世界」；
//   - 投影 = parent 投影的 z 行换成 Lengyel 斜近平面（近平面 = 镜面平面，裁掉镜面背后的几何）；
//   - 再 crop.apply（把镜面的屏幕包围矩形映射到 target 的 [-1,1]）+ flipped（x 行取负），
//     合成时用同一个（crop+翻转后的）view-projection 采样，所以 Capture 坐标和 target 像素一一对应。
package dev.js.mtrheadlight.client.mirror;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class MirrorEngine {

    /** 每帧最多捕获的镜面平面数（同面镜墙仍共用一次捕获；满方块角最多 3 个可见面）。 */
    static final int LIVE_PLANES = 3;
    // 只有视点、投影、裁剪区域全部静止时才复用；摄像机或手持视角晃动仍逐帧捕获。
    private static final long STILL_NANOS = 33_000_000L;
    /** 倒影渲染分辨率比例（相对主画面裁剪区域）：0.5 降像素到 1/4。 */
    static final float RESOLUTION_SCALE = 0.5F;
    /** 保留的平面槽位上限（SMP HIGH: cachedPlanes = 24）。 */
    static final int MAX_SLOTS = 24;
    /** 槽位多少纳秒没再被看到就释放 target（SMP: 5 秒）。 */
    private static final long UNUSED_NANOS = 5_000_000_000L;
    /** 被挡住的平面多少帧内不再重复做视线检查（SMP: 4）。 */
    private static final int HIDDEN_RECHECK = 4;

    interface Platform {
        Framebuffer createTarget(int width, int height);

        void destroyTarget(Framebuffer target);

        /** 把一次镜像 pass 渲染进 capture.into；抛异常 = 捕获失败（调用方整体降级）。 */
        boolean captureInto(Capture capture);

        void compositeInto(Framebuffer source, float[] viewProjection, double[] eye,
                           float[] captureViewProjection, double[] captureEye, List<MirrorSurface> faces);

        /** 该格是否挡住了满方块一整面：实心不透明满方块、满方块镜、或紧贴的薄镜方块。 */
        boolean coversFullFace(int x, int y, int z);

        /** 视线 DDA 用：不透明满方块或满方块镜（满方块镜是实心立方体，会挡住后面的镜子 / 内部面）。 */
        boolean solid(int x, int y, int z);
    }

    private final Platform platform;
    private final MirrorSight.Solid solid;
    private final Map<String, Slot> slots = new LinkedHashMap<>();
    private final Map<String, int[]> sight = new HashMap<>();
    private final List<Slot> planes = new ArrayList<>();
    private float[] frameVp;
    private final double[] corners = new double[12];
    private List<MirrorSurface> surfaces = Collections.emptyList();
    private Pass root;
    private int mainWidth;
    private int mainHeight;
    private int frame;
    private int currentFrame = -1;
    private boolean failed;

    MirrorEngine(Platform platform) {
        this.platform = platform;
        this.solid = platform::solid;
    }

    boolean isFailed() {
        return this.failed;
    }

    void setFailed(boolean failed) {
        this.failed = failed;
    }

    /**
     * 本帧的捕获：选面、分组、裁剪、逐个平面捕获。捕获在平台回调里边渲染边保存/恢复状态。
     *
     * @param surfaces 扫描到的镜面面片（会被按到相机的距离排序）
     * @param now      System.nanoTime()
     */
    void beginFrame(Pass root, List<MirrorSurface> surfaces, int mainWidth, int mainHeight, long now) {
        this.root = root;
        this.surfaces = surfaces;
        this.mainWidth = mainWidth;
        this.mainHeight = mainHeight;
        this.planes.clear();
        this.currentFrame = this.frame++;
        if (this.failed || surfaces.isEmpty()) {
            // 本帧没有可捕获的平面也要按时间回收不再使用的槽位：否则 target 会一直滞留到换世界
            // （最多 MAX_SLOTS 个 color+depth FBO）。planes 为空，不会释放本帧还要用的 target。
            this.releaseUnused(now);
            return;
        }
        double[] eye = root.eye;
        this.frameVp = root.viewProjection();
        for (Group group : this.visiblePlanes(root)) {
            if (this.planes.size() >= LIVE_PLANES) {
                break;
            }
            Crop area = this.crop(group.faces, frameVp, eye, mainWidth, mainHeight);
            if (area == null || !this.inSight(group, eye, this.currentFrame)) {
                continue;
            }
            Slot slot = this.slots.get(group.key);
            if (slot == null) {
                slot = new Slot();
                slot.key = group.key;
                this.slots.put(group.key, slot);
            }
            slot.faces = group.faces;
            slot.area = area;
            slot.lastSeen = now;
            this.planes.add(slot);
        }
        this.releaseUnused(now);
        this.evictExtraSlots();
        for (Slot slot : this.planes) {
            Crop crop = slot.area;
            if (slot.canReuse(now, this.currentFrame, frameVp, eye)) {
                slot.renderedFrame = this.currentFrame;
                continue;
            }
            slot.renderedFrame = -1;
            slot.target = this.fit(slot.target, crop);
            if (slot.target == null) {
                continue;
            }
            if (this.capture(root, slot.faces, slot.target, crop)) {
                slot.capturedViewProjection = flipped(crop.apply(frameVp));
                slot.sourceVp = frameVp;
                slot.capturedArea = crop;
                slot.capturedAt = now;
                slot.capturedEye = (double[]) eye.clone();
                slot.renderedFrame = this.currentFrame;
            }
        }
    }

    /**
     * 把本帧成功捕获的平面合成进主画面。
     *
     * @return 成功画出倒影的平面 key（回退层跳过这些平面）
     */
    Set<String> composite() {
        Set<String> done = new HashSet<>();
        if (this.root == null || this.failed) {
            this.root = null;
            this.planes.clear();
            return done;
        }
        try {
            float[] vp = frameVp;
            for (Slot slot : this.planes) {
                if (slot.target == null || slot.renderedFrame != this.currentFrame) {
                    continue;
                }
                this.platform.compositeInto(slot.target, vp, this.root.eye,
                        slot.capturedViewProjection, slot.capturedEye, slot.faces);
                done.add(slot.key);
            }
        } catch (RuntimeException e) {
            this.fail(e);
        } finally {
            this.root = null;
            this.planes.clear();
        }
        return done;
    }

    /**
     * 放弃本帧（没做捕获时调用：无镜面 / 开光影降级 / 引擎失败 / 窗口过小）。清掉上一帧的 root / 平面表，
     * 并按时间回收不再使用的槽位 —— 不走 beginFrame 的路径也要释放 target，否则会滞留到换世界。
     * 本帧没有要捕获的平面，所以这里没有不能释放的 target。
     *
     * @param now System.nanoTime()
     */
    void abortFrame(long now) {
        this.root = null;
        this.planes.clear();
        this.releaseUnused(now);
    }

    private void fail(Throwable t) {
        if (this.failed) {
            return;
        }
        this.failed = true;
        LteLog.LOGGER.warn("[lte] mirror reflection disabled for this world after a rendering error", t);
    }

    private List<Group> visiblePlanes(Pass view) {
        List<MirrorSurface> selected = MirrorFaceSelector.select(this.surfaces, frameVp,
                view.eye[0], view.eye[1], view.eye[2], Integer.MAX_VALUE,
                MirrorRenderer.MAX_MIRROR_DISTANCE, this::isExposed);
        // Sort only candidates surviving frustum, distance and exposure tests.
        selected.sort((a, b) -> Double.compare(distanceSq(a, view.eye), distanceSq(b, view.eye)));
        if (selected.size() > MirrorFaceSelector.MAX_VISIBLE_FACES)
            selected.subList(MirrorFaceSelector.MAX_VISIBLE_FACES, selected.size()).clear();
        LinkedHashMap<String, Group> groups = new LinkedHashMap<>();
        for (MirrorSurface face : selected) {
            String key = face.planeKey();
            Group group = groups.get(key);
            if (group == null) {
                group = new Group(key);
                groups.put(key, group);
            }
            group.faces.add(face);
        }
        return new ArrayList<>(groups.values());
    }

    /**
     * 满方块面（depth=0、whole）只在「朝向的相邻格没有被别的镜子/实心方块挡住」时算暴露：
     * 相邻满方块之间的内部面不参与分组捕获（否则会画出方块内部那一层倒影），紧贴薄镜背面的面
     * 也让给薄镜自己的反射/回退。薄镜面保持原样（depth ≠ 0，不在这里过滤）。
     */
    private boolean isExposed(MirrorSurface face) {
        if (!face.whole || face.depth != 0.0) {
            return true;
        }
        return !this.platform.coversFullFace(face.x + face.nx, face.y + face.ny, face.z + face.nz);
    }

    private boolean inSight(Group group, double[] eye, int thisFrame) {
        int[] known = this.sight.get(group.key);
        if (known != null && known[1] == 0 && thisFrame - known[0] < HIDDEN_RECHECK) {
            return false;
        }
        boolean seen = MirrorSight.any(group.faces, eye[0], eye[1], eye[2], this.solid);
        if (seen) {
            this.sight.remove(group.key);
        } else {
            if (this.sight.size() > 256) {
                this.sight.clear();
            }
            this.sight.put(group.key, new int[]{thisFrame, 0});
        }
        return seen;
    }

    /**
     * 镜面在**主画面**上的 NDC 包围矩形（x0,y0..x1,y1）以及与主帧缓冲同像素密度的 target 尺寸。
     * 有角点落到相机后面（w ≤ 0.001）就当作整屏（whole）。
     */
    Crop crop(List<MirrorSurface> faces, float[] viewProjection, double[] eye, int baseWidth, int baseHeight) {
        double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
        double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
        boolean whole = false;
        for (int i = 0; i < faces.size() && !whole; i++) {
            faces.get(i).writeCorners(this.corners);
            for (int c = 0; c < 12; c += 3) {
                double dx = this.corners[c] - eye[0], dy = this.corners[c + 1] - eye[1], dz = this.corners[c + 2] - eye[2];
                double w = viewProjection[3] * dx + viewProjection[7] * dy + viewProjection[11] * dz + viewProjection[15];
                if (w <= 0.001) {
                    whole = true;
                    break;
                }
                double x = (viewProjection[0] * dx + viewProjection[4] * dy + viewProjection[8] * dz + viewProjection[12]) / w;
                double y = (viewProjection[1] * dx + viewProjection[5] * dy + viewProjection[9] * dz + viewProjection[13]) / w;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y);
            }
        }
        if (!whole) {
            if (x0 >= 1 || x1 <= -1 || y0 >= 1 || y1 <= -1) return null;
            double padX = 4.0 / (double) baseWidth;
            double padY = 4.0 / (double) baseHeight;
            x0 = Math.max(-1.0, x0 - padX);
            x1 = Math.min(1.0, x1 + padX);
            y0 = Math.max(-1.0, y0 - padY);
            y1 = Math.min(1.0, y1 + padY);
            if (x1 - x0 <= 0.0 || y1 - y0 <= 0.0) {
                whole = true;
            }
        }
        if (whole) {
            x0 = -1.0;
            y0 = -1.0;
            x1 = 1.0;
            y1 = 1.0;
        }
        int width = snap(baseWidth * (x1 - x0) / 2.0, baseWidth);
        int height = snap(baseHeight * (y1 - y0) / 2.0, baseHeight);
        return new Crop(x0, y0, x1, y1, width, height);
    }

    /** 按 32 对齐、夹在 [16, limit]。 */
    private static int snap(double size, int limit) {
        int stepped = (int) Math.ceil(Math.max(16.0, size) / 32.0) * 32;
        return Math.max(16, Math.min(limit, stepped));
    }

    /** 复用尺寸合适的旧 target（crop ~ 2×crop 之间），否则按 grown() 新建（SMP 原样）。 */
    private Framebuffer fit(Framebuffer image, Crop crop) {
        int wantWidth = Math.max(16, Math.round(crop.width * RESOLUTION_SCALE));
        int wantHeight = Math.max(16, Math.round(crop.height * RESOLUTION_SCALE));
        if (image != null) {
            int width = image.textureWidth;
            int height = image.textureHeight;
            if (width >= wantWidth && height >= wantHeight
                    && width <= wantWidth * 2 && height <= wantHeight * 2) {
                return image;
            }
            this.platform.destroyTarget(image);
        }
        return this.platform.createTarget(grown(wantWidth), grown(wantHeight));
    }

    /** target 比 crop 略大一圈（+25% 再按 32 对齐），避免尺寸来回抖动反复重建。 */
    private static int grown(int size) {
        return (size + size / 4 + 32 - 1) / 32 * 32;
    }

    /**
     * 生成一次镜像 pass 的矩阵并交给平台渲染（SMP MirrorEngine.capture 原样）。
     */
    private boolean capture(Pass parent, List<MirrorSurface> faces, Framebuffer into, Crop crop) {
        Pass self = mirrorPass(parent, faces.get(0), crop);
        self.target = into;
        return this.platform.captureInto(new Capture(parent, self, faces.get(0), into, self.cull));
    }

    /**
     * SMP MirrorEngine.capture 的矩阵部分（单独拆成静态方法，方便离线自检）：
     * <ul>
     *   <li>eye' = 镜面平面反射 parent.eye；</li>
     *   <li>view' = parent.view · R（R = I − 2nnᵀ）；</li>
     *   <li>projection' = parent 投影的 z 行换成 Lengyel 斜近平面（近平面 = 镜面平面），</li>
     *   <li>再 crop.apply（镜面屏幕包围矩形 → target 的 [-1,1]）+ flipped（x 行取负）；</li>
     *   <li>cull = parent.cull 做同样的 crop + 翻转（不含斜近平面，SMP 的 capture.perspective）。</li>
     * </ul>
     */
    static Pass mirrorPass(Pass parent, MirrorSurface surface, Crop crop) {
        double[] eye = surface.plane().reflectPoint(parent.eye[0], parent.eye[1], parent.eye[2]);
        float[] view = MirrorMatrices.multiply(parent.view, ReflectionTransform.matrix(surface.nx, surface.ny, surface.nz));
        // 斜近平面：只换 z 行，x/y/w 行不动 —— 镜面上点的 NDC 与主 pass 一致，合成才能逐像素对齐。
        float[] projection = (float[]) parent.cull.clone();
        float[] clipped = MirrorMatrices.oblique(parent.cull, view, surface.nx, surface.ny, surface.nz,
                surface.px - eye[0], surface.py - eye[1], surface.pz - eye[2], false, false);
        for (int column = 0; column < 4; column++) {
            projection[column * 4 + 2] = clipped[column * 4 + 2];
        }
        Pass self = new Pass(null, eye, view, flipped(crop.apply(projection)), parent.depth + 1, parent.tickDelta);
        self.cull = flipped(crop.apply(parent.cull));
        return self;
    }

    private static float[] flipped(float[] matrix) {
        float[] out = (float[]) matrix.clone();
        for (int column = 0; column < 4; column++) {
            out[column * 4] = -out[column * 4];
        }
        return out;
    }

    private static double distanceSq(MirrorSurface s, double[] eye) {
        double x = s.cx - eye[0];
        double y = s.cy - eye[1];
        double z = s.cz - eye[2];
        return x * x + y * y + z * z;
    }

    private void releaseUnused(long now) {
        if (slots.isEmpty()) return;
        slots.values().removeIf(slot -> {
            if (now - slot.lastSeen <= UNUSED_NANOS) {
                return false;
            }
            if (slot.target != null) {
                this.platform.destroyTarget(slot.target);
            }
            return true;
        });
    }

    private void evictExtraSlots() {
        while (this.slots.size() > MAX_SLOTS) {
            Map.Entry<String, Slot> oldest = null;
            for (Map.Entry<String, Slot> entry : this.slots.entrySet()) {
                if (oldest != null && entry.getValue().lastSeen >= oldest.getValue().lastSeen) {
                    continue;
                }
                oldest = entry;
            }
            if (oldest == null) {
                return;
            }
            if (oldest.getValue().target != null) {
                this.platform.destroyTarget(oldest.getValue().target);
            }
            this.slots.remove(oldest.getKey());
        }
    }

    /** 释放全部 target 与缓存（换世界 / 退世界 / 致命错误后）。不改 failed 标记（调用方决定是否重置）。 */
    void releaseAll() {
        for (Slot slot : this.slots.values()) {
            if (slot.target != null) {
                this.platform.destroyTarget(slot.target);
            }
        }
        this.slots.clear();
        this.sight.clear();
        this.planes.clear();
        this.root = null;
        this.surfaces = Collections.emptyList();
        this.frame = 0;
    }

    // ------------------------------------------------------------------ 数据结构

    private static final class Group {
        final String key;
        final List<MirrorSurface> faces = new ArrayList<>();

        Group(String key) {
            this.key = key;
        }
    }

    static final class Slot {
        String key = "";
        Framebuffer target;
        List<MirrorSurface> faces;
        long lastSeen;
        int renderedFrame = -1;
        float[] capturedViewProjection;
        double[] capturedEye;
        Crop area, capturedArea;
        float[] sourceVp;
        long capturedAt;

        boolean canReuse(long now, int frame, float[] vp, double[] eye) {
            return target != null && renderedFrame >= 0 && renderedFrame == frame - 1
                    && now - capturedAt < STILL_NANOS
                    && java.util.Arrays.equals(capturedEye, eye) && java.util.Arrays.equals(sourceVp, vp)
                    && area.width == capturedArea.width && area.height == capturedArea.height
                    && area.x0 == capturedArea.x0 && area.x1 == capturedArea.x1
                    && area.y0 == capturedArea.y0 && area.y1 == capturedArea.y1;
        }
    }

    /** 一次 pass 的相机参数。根 pass 的 eye/view/projection 就是主相机的；cull 初始等于 projection。 */
    static final class Pass {
        final Camera camera;
        final double[] eye;
        final float[] view;
        final float[] projection;
        float[] cull;
        final int depth;
        final float tickDelta;
        Framebuffer target;

        Pass(Camera camera, double[] eye, float[] view, float[] projection, int depth, float tickDelta) {
            this.camera = camera;
            this.eye = eye;
            this.view = view;
            this.projection = projection;
            this.cull = projection;
            this.depth = depth;
            this.tickDelta = tickDelta;
        }

        float[] viewProjection() {
            return MirrorMatrices.multiply(this.projection, this.view);
        }
    }

    static final class Crop {
        final double x0;
        final double y0;
        final double x1;
        final double y1;
        final int width;
        final int height;

        Crop(double x0, double y0, double x1, double y1, int width, int height) {
            this.x0 = x0;
            this.y0 = y0;
            this.x1 = x1;
            this.y1 = y1;
            this.width = width;
            this.height = height;
        }

        /** 把矩阵的 x/y 行重映射：NDC 的 [x0,x1]×[y0,y1] 映射到 [-1,1]（w 行不动）。 */
        float[] apply(float[] matrix) {
            double sx = 2.0 / (this.x1 - this.x0);
            double sy = 2.0 / (this.y1 - this.y0);
            double tx = -(this.x1 + this.x0) / (this.x1 - this.x0);
            double ty = -(this.y1 + this.y0) / (this.y1 - this.y0);
            float[] out = (float[]) matrix.clone();
            for (int column = 0; column < 4; column++) {
                int at = column * 4;
                out[at] = (float) (sx * (double) matrix[at] + tx * (double) matrix[at + 3]);
                out[at + 1] = (float) (sy * (double) matrix[at + 1] + ty * (double) matrix[at + 3]);
            }
            return out;
        }
    }

    static final class Capture {
        final Pass parent;
        final Pass self;
        final MirrorSurface surface;
        final Framebuffer into;
        /** 剔除视锥用的投影：未斜切、已 crop + 翻转（SMP 的 capture.perspective）。 */
        final float[] perspective;

        Capture(Pass parent, Pass self, MirrorSurface surface, Framebuffer into, float[] perspective) {
            this.parent = parent;
            this.self = self;
            this.surface = surface;
            this.into = into;
            this.perspective = perspective;
        }
    }
}
