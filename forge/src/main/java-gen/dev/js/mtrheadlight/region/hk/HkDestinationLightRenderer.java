// 终点站指示灯发光层：整个方块按终点站色满亮，进站前 10 格淡入、列车离开站台后淡出。
package dev.js.mtrheadlight.region.hk;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 终点站指示灯的渲染：把素材那份模型再用<b>满亮 + 终点站色</b>画一层。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code HkDestinationLightRenderer.java} 一一对应）：
 * {@code MatrixStack} → {@code PoseStack}，{@code VertexConsumerProvider} → {@code MultiBufferSource}，
 * {@code RotationAxis.POSITIVE_Y} → {@code Axis.YP}，{@code RenderLayer.getEntityCutout} →
 * {@code RenderType.entityCutout}，{@code MAX_LIGHT_COORDINATE} → {@code LightTexture.FULL_BRIGHT}，
 * {@code getRenderDistance/isInRenderDistance} → {@code getViewDistance/shouldRender}。
 *
 * <h2>为什么整块都变色发光</h2>
 * 把同一份模型取 lightmap 满亮、顶点色乘上终点站色；整份网格沿法线外扩一点避免 z-fighting。
 *
 * <h2>旋转为什么取负</h2>
 * 方块模型的 {@code y} 旋转和 {@code Axis.YP} 的方向是相反的 —— 直接用 {@code +90}
 * 会得到镜像位置，所以这里一律取负。
 */
public final class HkDestinationLightRenderer implements BlockEntityRenderer<HkDestinationLightBlockEntity> {

    /** 淡入时长（秒）。 */
    private static final float FADE_IN_SECONDS = 0.45F;
    /** 淡出时长（秒）。 */
    private static final float FADE_OUT_SECONDS = 0.8F;
    /** 状态表上限，超了整表清空（灯带很多也不会一直涨）。 */
    private static final int LIMIT = 2048;

    /** 每个方块的淡入淡出状态。 */
    private static final class Fade {
        private float alpha;
        private int rgb;
        private long lastMs;
    }

    private static final Map<Long, Fade> FADES = new ConcurrentHashMap<>();
    /** 发光层的半透明 RenderType，按贴图缓存（每帧新建会往缓冲区表里塞新键）。 */
    private static final Map<ResourceLocation, RenderType> TRANSLUCENT = new ConcurrentHashMap<>();

    public HkDestinationLightRenderer(final BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(final HkDestinationLightBlockEntity entity, final float tickDelta,
                       final PoseStack matrices, final MultiBufferSource vertexConsumers,
                       final int light, final int overlay) {
        if (entity.getLevel() == null) {
            return;
        }
        final long key = entity.getBlockPos().asLong();
        final int target = DestinationColors.colorAt(entity.getLevel(), entity.getBlockPos());
        final float alpha = advance(key, target);

        final boolean full = entity.getBlockState().getBlock() instanceof HkDestinationLightFullBlock;
        final RawMesh mesh = RawModelJson.get(RawModelJson.id(full
                ? "hk_destination_light_full" : "hk_destination_light"));
        if (mesh == null) {
            return;
        }

        matrices.pushPose();
        // 方块模型的 y 旋转与 YP 反向，这里取负才对得上
        matrices.translate(0.5D, 0.0D, 0.5D);
        matrices.mulPose(Axis.YP.rotationDegrees(-yaw(entity.getBlockState())));
        matrices.translate(-0.5D, 0.0D, -0.5D);

        final VertexConsumer consumer = vertexConsumers.getBuffer(
                TRANSLUCENT.computeIfAbsent(mesh.texture(), RenderType::entityCutout));
        final int rgb = FADES.get(key) == null ? target : FADES.get(key).rgb;
        // 整块变色：未亮 = 纯白，亮 = 目标色，中间按 alpha 插值 —— 不叠贴片，视觉上就是方块本身在变
        final float t = alpha;
        final float r = (1.0F - t) + ((rgb >> 16) & 0xFF) / 255.0F * t;
        final float g = (1.0F - t) + ((rgb >> 8) & 0xFF) / 255.0F * t;
        final float b = (1.0F - t) + (rgb & 0xFF) / 255.0F * t;
        RawModelRenderer.render(matrices, consumer, mesh, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, true, r, g, b, 1.0F, 0.0F);
        matrices.popPose();
    }

    /**
     * 推进这个方块的淡入淡出，返回当前 alpha。
     *
     * <p>目标色为 0 = 该灭：alpha 往下走；目标色非 0 = 亮：alpha 往上走，并记住颜色。
     * 前一列车刚解除占用、后一列车已经在等的时候，目标色直接从 0 之外换到新颜色，
     * alpha 保持 1 —— 也就是「不灭灯直接换色」。
     */
    private static float advance(final long key, final int target) {
        final long now = System.currentTimeMillis();
        final Fade fade = FADES.computeIfAbsent(key, k -> {
            final Fade created = new Fade();
            created.lastMs = now;
            return created;
        });
        final float dt = Math.min(0.25F, Math.max(0.0F, (now - fade.lastMs) / 1000.0F));
        fade.lastMs = now;

        if (target != 0) {
            fade.rgb = target;
            fade.alpha = Math.min(1.0F, fade.alpha + dt / FADE_IN_SECONDS);
        } else {
            fade.alpha = Math.max(0.0F, fade.alpha - dt / FADE_OUT_SECONDS);
        }
        if (FADES.size() > LIMIT) {
            FADES.clear();
        }
        return fade.alpha;
    }

    /** 断线 / 换存档：状态整表清空。 */
    public static void clear() {
        FADES.clear();
    }

    private static float yaw(final BlockState state) {
        // 满方块款没有 facing 属性 —— 直接读会抛异常（放置即崩）
        if (!state.hasProperty(HkDestinationLightBlock.FACING)) {
            return 0.0F;
        }
        final Direction facing = state.getValue(HkDestinationLightBlock.FACING);
        return switch (facing) {
            case EAST -> 90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    /** 灯带很小，但要在站台另一端也看得到：给足渲染距离。 */
    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public boolean shouldRender(final HkDestinationLightBlockEntity entity, final Vec3 cameraPos) {
        return entity.getBlockPos().distToCenterSqr(cameraPos.x, cameraPos.y, cameraPos.z) < 128.0D * 128.0D;
    }
}
