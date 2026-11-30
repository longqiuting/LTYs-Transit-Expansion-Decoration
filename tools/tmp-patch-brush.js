const fs = require('fs');
const root = 'D:/MC-MTR-JS/mtr-headlight/';

// 1) 诊断：确认 supplier 包装是否真的注入（只打一次）
let p = root + 'v1.20.1/src/main/java/dev/js/mtrheadlight/mixin/mtr/RouteMapCacheKeyMixin.java';
let s = fs.readFileSync(p, 'utf8');
if (!s.includes('lte$wrapSupplier')) { console.log('NO WRAPPER'); process.exit(1); }
s = s.replace('        final String brand = XiamenRouteScope.brand();\n        final String kind = XiamenRouteScope.kind();',
    '        final String brand = XiamenRouteScope.brand();\n        final String kind = XiamenRouteScope.kind();\n        dev.js.mtrheadlight.util.LteLog.LOGGER.info("[lte] route map supplier wrapped: brand={} kind={}", brand, kind);');
fs.writeFileSync(p, s);
console.log('diag ok');

// 2) 刷子右键：用 UseBlockCallback 兜底（MTR 的刷子对非原版方块不会走 block.onUse）
p = root + 'v1.20.1/src/main/java/dev/js/mtrheadlight/xiamen/XiamenObjects.java';
s = fs.readFileSync(p, 'utf8');
if (s.includes('UseBlockCallback.EVENT')) { console.log('callback exists'); } else {
    const anchor = '    private static boolean registered;';
    const add = [
        '    private static boolean registered;',
        '',
        '    /**',
        '     * MTR 的刷子对<b>非原版</b>方块不会走 {@code block.onUse}（它自己按方块实例判断后直接消费事件），',
        '     * 所以吊板 / 玻璃的方向切换在这里兜一层：点到我们的屏蔽门方块、手持 MTR 刷子 → 自己 cycle。',
        '     */',
        '    private static void registerBrushCallback() {',
        '        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hit) -> {',
        '            if (world == null || player == null || hit == null) {',
        '                return net.minecraft.util.ActionResult.PASS;',
        '            }',
        '            final net.minecraft.item.ItemStack stack = player.getStackInHand(hand);',
        '            if (stack.getItem() != mtr.Items.BRUSH.get()) {',
        '                return net.minecraft.util.ActionResult.PASS;',
        '            }',
        '            final net.minecraft.util.math.BlockPos pos = hit.getBlockPos();',
        '            final net.minecraft.block.BlockState state = world.getBlockState(pos);',
        '            if (!(state.getBlock() instanceof XiamenPsdBlocks.LineAware)) {',
        '                return net.minecraft.util.ActionResult.PASS;',
        '            }',
        '            if (!state.contains(XiamenPsdBlocks.ARROW_DIRECTION)) {',
        '                return net.minecraft.util.ActionResult.PASS;',
        '            }',
        '            if (world.isClient()) {',
        '                return net.minecraft.util.ActionResult.SUCCESS;',
        '            }',
        '            final net.minecraft.util.math.Direction facing =',
        '                    mtr.block.IBlock.getStatePropertySafe(state, XiamenPsdBlocks.FACING);',
        '            world.setBlockState(pos, state.cycle(XiamenPsdBlocks.ARROW_DIRECTION));',
        '            for (final net.minecraft.util.math.Direction dir : new net.minecraft.util.math.Direction[] {',
        '                    facing.rotateYClockwise(), facing.rotateYCounterclockwise()}) {',
        '                final net.minecraft.util.math.BlockPos next = pos.offset(dir);',
        '                final net.minecraft.block.BlockState nextState = world.getBlockState(next);',
        '                if (nextState.getBlock() == state.getBlock()) {',
        '                    world.setBlockState(next, nextState.cycle(XiamenPsdBlocks.ARROW_DIRECTION));',
        '                }',
        '            }',
        '            return net.minecraft.util.ActionResult.SUCCESS;',
        '        });',
        '    }'
    ].join('\n');
    if (!s.includes(anchor)) { console.log('OBJ ANCHOR MISS'); process.exit(1); }
    s = s.replace(anchor, add);
    // 在 register() 里调用（找 registered = true 附近）
    const callAnchor = '        registered = true;';
    if (s.includes(callAnchor)) {
        s = s.replace(callAnchor, '        registerBrushCallback();\n' + callAnchor);
    } else {
        console.log('CALL ANCHOR MISS');
        process.exit(1);
    }
    fs.writeFileSync(p, s);
    console.log('brush callback ok');
}
