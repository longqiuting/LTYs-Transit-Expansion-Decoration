// Xiamen door renderer — 直接复用 MTR 的 RenderPSDAPGDoor（几何 / 盒子 UV / 贴图 id / 门灯 / 动画全部同一份代码）。
package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.client.RenderDistance;

import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/**
 * 厦门门扇的渲染器 —— <b>不自己画</b>，直接继承 MTR 的 {@code mtr.render.RenderPSDAPGDoor}。
 *
 * <h2>为什么改成继承（以前是自己照抄几何，结果门扇透明）</h2>
 * <p>MTR 的门扇渲染器本身就是 {@code BlockEntityRenderer<TileEntityPSDAPGDoorBase>}，构造器是
 * public 的 {@code RenderPSDAPGDoor(BlockEntityRenderDispatcher dispatcher, int type)}；而我们的方块实体
 * 本来就继承 {@code BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase}、方块继承
 * {@code BlockPSDAPGDoorBase}（列车开门用的 {@code instanceof} 判据要求如此）。
 * 所以只要在注册 BER 时把 {@code context.getRenderDispatcher()} 交给父类，MTR 就会<b>用同一份代码</b>
 * 画我们的门：
 * <ul>
 *   <li>贴图 id 由 MTR 自己 {@code String.format} 出来（见 {@code psd_door_*_*.png}），前缀是 {@code mtr:}；
 *       本类实现 {@link IXiamenTextureNamespace} 并返回 {@code "mtrlte"}，于是
 *       {@code RenderPsdDoorTextureMixin} 会把这些 id 换成<b>模组自带的副本</b>
 *       （{@code mtrlte:textures/block/psd_door_*}，来自「厦门地铁一号线车辆」资源包）；
 *       哪张图模组里没有就自动退回 {@code mtr:}，所以不会出现紫黑格；</li>
 *   <li>盒子 UV（{@code ModelSingleCube(36, 18, 0, 0, 0, 16, 16, 2)}）、{@code rotateX(180)} 的
 *       朝向翻转、{@code open} 平移、门灯 {@code QueuedRenderLayer.LIGHT}/{@code EXTERIOR}、
 *       「暂停使用」牌，全部与 MTR 逐字节一致；</li>
 *   <li>渲染层是 MTR 的 {@code MoreRenderLayers.getExterior(id)} = {@code RenderLayer.getEntityCutout(id)}
 *       （带背面剔除，不是 {@code NoCull}），走 {@code RenderTrains.scheduleRender} 的批处理 ——
 *       和 MTR 自己的门同一个通道，所以深度/透明度排序也一致。</li>
 * </ul>
 * 以前那份「照抄几何」的版本里，正面/背面是两个独立 quad、层用 {@code entityCutoutNoCull}、
 * 还自己算了 UV 与正反配对，任何一处差一点都会表现成「门扇透明/只有玻璃」。现在这些差异<b>按定义不存在</b>。
 *
 * <h2>门扇贴图是「玻璃 + 橙色横幅」这件事本身不是 bug</h2>
 * <p>厦门包与南北组包里的 {@code psd_door_top_left_1.png}（576×288 = 36×18 单位 ×16）经像素统计：
 * 整张 45% 像素 alpha=0，门板<b>中部整片是 alpha=0</b>（玻璃），只有顶部橙色警示横幅
 * （排队候车 / 灯闪铃响）与底部橙色腰线、白色开启箭头是不透明的。MTR 原版那张（72×36）
 * 更极端：79% alpha=0，只剩一圈黑框。也就是说「能看见玻璃后面的东西」是资源包的设计，
 * 真正要保证的是「橙色横幅 + 腰线 + 箭头必须画出来」—— 这正是 MTR 渲染器负责的部分。
 *
 */
public class RenderPsdDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase>
        implements IXiamenTextureNamespace {

    @Override
    public boolean rendersOutsideBoundingBox(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return RenderDistance.blocks();
    }

    @Override
    public boolean isInRenderDistance(final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, final net.minecraft.util.math.Vec3d cameraPos) {
        return RenderDistance.inRange(entity, cameraPos);
    }

    /** MTR 的 door type：0 = PSD（{@code psd_door_*_1.png}），1 = PSD 二代（{@code _2}），2 = APG，3/4 = 电梯门。 */
    private static final int TYPE = 0;


    public RenderPsdDoor(BlockEntityRendererFactory.Context context) {
        // 关键的一行：把 MTR 自己的渲染器叫来画我们的方块实体。
        super(context.getRenderDispatcher(), TYPE);
    }

    /**
     * 贴图命名空间：模组自带的那一份（{@code mtrlte:textures/block/psd_door_*}）。
     *
     * <p>MTR 的渲染器内部只会拼 {@code mtr:}，{@code RenderPsdDoorTextureMixin} 在
     * {@code new Identifier(...)} 之前拦下来问这个方法要命名空间。返回 {@code "mtrlte"} 时
     * {@link XiamenTextures} 还会逐张确认资源存在，缺图就自动退回 {@code mtr:}。
     */
    @Override
    public String lte$textureNamespace() {
        return XiamenTextures.MOD_NAMESPACE;
    }

    @Override
    public void render(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        final String variant = XiamenObjects.textureVariantOf(entity.getCachedState().getBlock());
        // 画之前把「这张门该用哪个命名空间 / 哪个线路变体 / 哪个颜色的门灯」塞进 XiamenTextures，
        // MTR 内部拼 id 时由 mixin 换掉。五条线路共用一个渲染器实例，变体与门灯颜色都按方块实例区分。
        XiamenTextures.withVariant(variant,
                XiamenDoorLights.colorFor(entity.getCachedState().getBlock(), entity.getPos()),
                () -> this.drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay));
    }

    /** 真正调用 MTR 渲染器的那一步（放在独立方法里：lambda 体内不能用 {@code super}）。 */
    private void drawInMtr(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta,
                           MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, int overlay) {
        super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
    }
}
