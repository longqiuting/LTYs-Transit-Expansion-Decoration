// 「厦门地铁资料取阅栏」（mtrlte:information_access）：两格高、四向、拆一半 = 拆整块，
// 空手右键任一格取一本成书，手持成书右键任一格放回（书消失），刷子右键打开这一块的专属文案配置。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import dev.js.mtrheadlight.dashboard.DashboardState;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 「厦门地铁资料取阅栏」方块：继承 {@link XiamenMachineBlock}（一个 id 两格高，{@code half=lower|upper}，
 * 放置一次摆两半，拆任一半掉 1 个整机物品，物品永远从下半格掉出来）。
 *
 * <h2>几何</h2>
 * <p>素材是 Blockbench 原始导出（{@code rawmodels/information_access_top.json} 15 个元素、
 * {@code information_access_bottom.json} 30 个元素，大量元素绕 x 转了 -32° —— 原版模型格式只允许
 * 单轴 ±22.5° / ±45°，写不进去），所以走 {@link InformationAccessRenderer} 运行时画：
 * blockstate 的 8 个变体（facing × half）只挂一份没有 elements 的粒子模型
 * {@code mtrlte:block/information_access_particle}（世界里看不到，只负责破坏碎屑贴图），
 * 上下两半各一个 {@link InformationAccessBlockEntity} 当锚点。
 *
 * <p>碰撞 / 轮廓按模型包围盒：构造时用 {@link RawModelJson#bounds} 读两半原样导出的旋转后包围盒
 * （{@code minX/maxX/minZ/maxZ}），再交给 {@code XiamenMachineBlock} 按 {@code facing} 四向各转一份
 * —— 换素材自动跟着变，不是手抄的魔数。模型读不到时退回两份兜底盒子。
 *
 * <h2>右键（上半 / 下半任一格都有效）</h2>
 * <ol>
 *   <li><b>手持 MTR 刷子</b>（{@code mtr.Items.BRUSH}，原版 {@code Items.BRUSH} 不算）：
 *       服务端把这一块自己保存的文案推给玩家、客户端开单块编辑界面（{@link InformationAccessNet}）；
 *       保存写进上下两半的 {@link InformationAccessBlockEntity} NBT（服务端权威并同步客户端）；</li>
 *   <li><b>空手</b>：给玩家一本原版成书（{@code minecraft:written_book}，1 本），内容来自这一块
 *       自己的文案 + 仪表板全局「资料内容」，按三档覆盖解析（和售票机同一套；见 {@link InformationAccessBook} /
 *       {@link DashboardSettings#resolvedAccessContent(String, String, boolean)}，是否单独配置过看
 *       {@link InformationAccessBlockEntity#configured()}）；免费、不限次数、可重复取，
 *       不消耗任何手持物（本来也是空的）。背包满时掉在脚下；</li>
 *   <li><b>手持成书</b>（{@code minecraft:written_book}）：免费放回 —— 手上这本直接少 1 本
 *       （不返还任何东西，也就没有刷物品的空间）；</li>
 *   <li><b>手持别的东西</b>：什么都不做（不消耗、也不让原版接着去放方块）。</li>
 * </ol>
 * 以上判断只在服务端做；客户端一律返回 {@link ActionResult#SUCCESS}（只做挥手），避免回弹。
 * 全程静默（没有新文案；取书时播一声原版翻书音效）。
 */
public class InformationAccessBlock extends XiamenMachineBlock implements BlockEntityProvider {

    /** 上半原样导出的 rawmodel 名（算包围盒用；渲染的是按贴图拆好的子网格，见渲染器）。 */
    private static final String TOP_MODEL = "information_access_top";

    /** 下半原样导出的 rawmodel 名（同上）。 */
    private static final String BOTTOM_MODEL = "information_access_bottom";

    /** 模型读不到时的兜底包围盒 {minX, maxX, minZ, maxZ}（取自旋转后包围盒的取整值）。 */
    private static final double[] FALLBACK_LOWER = {0.0D, 16.0D, 0.0D, 12.5D};
    private static final double[] FALLBACK_UPPER = {0.0D, 16.0D, 0.0D, 6.75D};

    public InformationAccessBlock(final AbstractBlock.Settings settings) {
        super(settings, boxOf(BOTTOM_MODEL, FALLBACK_LOWER), boxOf(TOP_MODEL, FALLBACK_UPPER), null);
    }

    /**
     * {@link RawModelJson#bounds} 给的是 {@code {minX, minY, minZ, maxX, maxY, maxZ}}，
     * {@link XiamenMachineBlock} 要的是 {@code {minX, maxX, minZ, maxZ}}（y 恒为整格 0..16）。
     */
    private static double[] boxOf(final String model, final double[] fallback) {
        final float[] b = RawModelJson.bounds(RawModelJson.id(model));
        if (b == null) {
            return fallback;
        }
        return new double[] {b[0], b[3], b[2], b[5]};
    }

    /** 几何由 BER 画，上下两半各要一个方块实体当锚点。 */
    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new InformationAccessBlockEntity(pos, state);
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        // 客户端：只做挥手。返回 SUCCESS 免得被当成没接住而回弹 / 继续走原版物品使用。
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        final ItemStack held = player.getStackInHand(hand);
        // ① 刷子：打开这一块的专属文案配置界面（与售票机 / 时钟 / 安检机同一套刷子开界面做法）。
        if (held.isOf(mtr.Items.BRUSH.get())) {
            if (player instanceof final net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
                final BlockPos base = lowerPos(state, pos);
                InformationAccessNet.sendOpen(serverPlayer, base, entityAt(world, state, pos));
            }
            return ActionResult.SUCCESS;
        }
        if (held.isEmpty()) {
            final MinecraftServer server = world.getServer();
            final DashboardSettings settings = server == null
                    ? DashboardCache.live() : DashboardState.get(server).get();
            final InformationAccessBlockEntity entity = entityAt(world, state, pos);
            final String blockText = entity == null ? "" : entity.text();
            final boolean blockConfigured = entity != null && entity.configured();
            final ItemStack book = InformationAccessBook.create(settings, blockText, blockConfigured);
            if (!player.getInventory().insertStack(book)) {
                player.dropItem(book, false);
            }
            world.playSound(null, pos, SoundEvents.ITEM_BOOK_PAGE_TURN, SoundCategory.BLOCKS, 0.8F, 1.0F);
            return ActionResult.SUCCESS;
        }
        if (held.isOf(Items.WRITTEN_BOOK)) {
            // 免费放回：成书直接消失（不返还物品 → 不存在刷物品）。
            held.decrement(1);
            return ActionResult.SUCCESS;
        }
        // 手持别的东西：静默忽略，不消耗任何手持物，也不让原版继续对方块使用物品。
        return ActionResult.SUCCESS;
    }

    /**
     * 取这一格对应的方块实体：先看点中的那一半，再看它的另一半（上下两半保存时同步成同一份，
     * 任一半都能读到）。都没有就返回 {@code null}。
     */
    private static InformationAccessBlockEntity entityAt(final World world, final BlockState state,
                                                         final BlockPos pos) {
        if (world.getBlockEntity(pos) instanceof final InformationAccessBlockEntity own) {
            return own;
        }
        final BlockPos base = lowerPos(state, pos);
        final BlockPos other = base.equals(pos) ? pos.up() : base;
        return world.getBlockEntity(other) instanceof final InformationAccessBlockEntity partner ? partner : null;
    }
}
