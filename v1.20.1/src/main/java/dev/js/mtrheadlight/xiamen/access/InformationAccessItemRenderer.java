// 「厦门地铁资料取阅栏」的物品图标：把 rawmodel 的下半 + 上半（y+1 格）叠成整机 3D 画出来。
package dev.js.mtrheadlight.xiamen.access;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

/**
 * 「厦门地铁资料取阅栏」的整机 3D 物品图标（物品栏 / 掉落物 / 中键选取 / 手持都是它）。
 *
 * <h2>为什么不用原版 block 模型当图标</h2>
 * <p>素材里大量元素绕 x 转了 -32°，而原版模型 JSON 的 {@code rotation.angle} 只允许
 * {@code -45 / -22.5 / 0 / 22.5 / 45}（{@code ModelElement.Deserializer} 会直接报错），吸附角度又会让
 * 倾斜的展示架变形。所以物品模型 {@code models/item/information_access.json} 只声明
 * {@code parent: builtin/entity} + display 变换，真正的几何由这里用 {@link RawModelJson} 画 ——
 * 和世界里 BER 用的是同一份子网格，图标里看到的机器和放下去的一模一样。
 *
 * <h2>矩阵</h2>
 * <p>进入这里时 {@code matrices} 已经由 {@code ItemRenderer} 套好了物品模型 {@code display}
 * 变换和 {@code (-0.5, -0.5, -0.5)} 平移（{@code builtin/entity} 也一样走那一步）；rawmodel 的
 * 每格 16 单位在 {@code RawModelRenderer} 里除以 16 → 1 个方块单位，所以下半直接画，
 * 上半先往上平移 1.0 格再画。
 */
public final class InformationAccessItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

    @Override
    public void render(final ItemStack stack, final ModelTransformationMode mode, final MatrixStack matrices,
                       final VertexConsumerProvider vertexConsumers, final int light, final int overlay) {
        InformationAccessRenderer.renderHalf(matrices, vertexConsumers, false, light, overlay);
        matrices.push();
        matrices.translate(0.0D, 1.0D, 0.0D);
        InformationAccessRenderer.renderHalf(matrices, vertexConsumers, true, light, overlay);
        matrices.pop();
    }
}
