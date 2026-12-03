// 第二轮：1.18.2 差异的逐点手工改写（每一条都断言命中，防止静默漏改）。
const fs = require('fs');
const path = require('path');

const root = process.argv[2];
if (!root) { console.error('usage: node fix-1182.js <src-main-java 目录>'); process.exit(1); }

const edits = [
  // ---------------- 视距 ----------------
  ['dev/js/mtrheadlight/client/RenderDistance.java',
    'client.options.getViewDistance().getValue()',
    'client.options.getViewDistance()'],

  // ---------------- 时钟：joml 矩阵 -> util.math.Matrix4f ----------------
  ['dev/js/mtrheadlight/clock/ClockRenderer.java',
`        final Matrix4f rot = new Matrix4f(
                (float) frame.right.x, (float) frame.right.y, (float) frame.right.z, 0.0F,
                (float) -frame.up.x, (float) -frame.up.y, (float) -frame.up.z, 0.0F,
                (float) frame.normal.x, (float) frame.normal.y, (float) frame.normal.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F);
        final Matrix4f local = new Matrix4f()
                .translation((float) at.x, (float) at.y, (float) at.z)
                .mul(rot)
                .scale(scale);
        final Matrix4f finalMatrix = new Matrix4f(matrices.peek().getPositionMatrix()).mul(local);`,
`        // 1.18.2 的 Matrix4f 还是 util.math 那一份（没有 joml 的 16 参构造器 / mul / translation）：
        // 基向量按列主序灌进 readColumnMajor，再按 T · R · S 的顺序左乘。
        final Matrix4f rot = new Matrix4f();
        rot.readColumnMajor(FloatBuffer.wrap(new float[]{
                (float) frame.right.x, (float) -frame.up.x, (float) frame.normal.x, 0.0F,
                (float) frame.right.y, (float) -frame.up.y, (float) frame.normal.y, 0.0F,
                (float) frame.right.z, (float) -frame.up.z, (float) frame.normal.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F,
        }));
        final Matrix4f local = Matrix4f.translate((float) at.x, (float) at.y, (float) at.z);
        local.multiply(rot);
        local.multiply(Matrix4f.scale(scale, scale, scale));
        final Matrix4f finalMatrix = new Matrix4f(matrices.peek().getPositionMatrix());
        finalMatrix.multiply(local);`],

  ['dev/js/mtrheadlight/clock/ClockRenderer.java',
`        this.textRenderer.draw(label, -width / 2.0F, -4.0F, color | 0xFF000000, false, finalMatrix,
                vertexConsumers, TextRenderer.TextLayerType.NORMAL, 0,
                frame.light);`,
`        // 1.18.2 的 draw 没有 TextLayerType 参数：倒数第三个是 boolean seeThrough（NORMAL = false）。
        this.textRenderer.draw(label, -width / 2.0F, -4.0F, color | 0xFF000000, false, finalMatrix,
                vertexConsumers, false, 0,
                frame.light);`],

  ['dev/js/mtrheadlight/clock/ClockRenderer.java',
    'import net.minecraft.client.util.math.MatrixStack;',
    'import net.minecraft.client.util.math.MatrixStack;\n\nimport java.nio.FloatBuffer;'],

  // ---------------- 福州售票机：跨行 RotationAxis 残留 ----------------
  ['dev/js/mtrheadlight/region/fuzhou/FuzhouMachineRenderer.java',
`            matrices.multiply(net.minecraft.util.math.Vec3f.POSITIVE_Y
                    .rotationDegrees(rotationOf(entity.getCachedState().get(FuzhouMachineBlock.FACING))));`,
`            matrices.multiply(net.minecraft.util.math.Vec3f.POSITIVE_Y
                    .getDegreesQuaternion(rotationOf(entity.getCachedState().get(FuzhouMachineBlock.FACING))));`],

  // ---------------- 音效：1.18.2 的 SoundEvents.* 直接是 SoundEvent ----------------
  ['dev/js/mtrheadlight/xiamen/charger/ChargerBlock.java',
    'SoundEvents.BLOCK_NOTE_BLOCK_BELL.value()',
    'SoundEvents.BLOCK_NOTE_BLOCK_BELL'],

  ['dev/js/mtrheadlight/xiamen/drinks/DrinksMachineBlock.java',
    'SoundEvents.BLOCK_NOTE_BLOCK_BELL.value()',
    'SoundEvents.BLOCK_NOTE_BLOCK_BELL'],

  ['dev/js/mtrheadlight/xiamen/drinks/DrinksMachineBlock.java',
    'world.scheduleBlockTick(base, DrinksMachineObjects.bottom(this.variant), OPEN_TICKS);',
    'world.createAndScheduleBlockTick(base, DrinksMachineObjects.bottom(this.variant), OPEN_TICKS);'],

  ['dev/js/mtrheadlight/xiamen/esb/XiamenEmergencyButton.java',
`        BELL = net.minecraft.util.registry.Registry.register(Registry.SOUND_EVENT, BELL_ID,
                SoundEvent.of(BELL_ID));`,
`        BELL = net.minecraft.util.registry.Registry.register(Registry.SOUND_EVENT, BELL_ID,
                new SoundEvent(BELL_ID));`],

  ['dev/js/mtrheadlight/xiamen/esb/XiamenEmergencyButton.java',
    'net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING.value()',
    'net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING'],

  ['dev/js/mtrheadlight/xiamen/fangsu/FangsuPsdSounds.java',
`        // SoundEvent.of(id) = 不指定传播距离，走 sounds.json 里那个 entry 的默认音量 / 衰减。
        BRT_DOOR = Registry.register(Registry.SOUND_EVENT, BRT_DOOR_ID, SoundEvent.of(BRT_DOOR_ID));`,
`        // new SoundEvent(id) = 不指定传播距离，走 sounds.json 里那个 entry 的默认音量 / 衰减。
        BRT_DOOR = Registry.register(Registry.SOUND_EVENT, BRT_DOOR_ID, new SoundEvent(BRT_DOOR_ID));`],

  ['dev/js/mtrheadlight/xiamen/fangsu/FangsuPsdSoundsClient.java',
    'Random.create(), pos.getX() + 0.5D',
    'new Random(), pos.getX() + 0.5D'],

  ['dev/js/mtrheadlight/xiamen/machine/XiamenBalanceMachineBlock.java',
    'net.minecraft.sound.SoundEvent.of(new net.minecraft.util.Identifier("mtrlte", "ticket_processor_entry")),',
    'new net.minecraft.sound.SoundEvent(new net.minecraft.util.Identifier("mtrlte", "ticket_processor_entry")),'],

  // ---------------- ItemStack.copyWithCount -> compat ----------------
  ['dev/js/mtrheadlight/xiamen/charger/PowerBankItem.java',
    'final ItemStack thrown = stack.copyWithCount(1);',
    'final ItemStack thrown = dev.js.mtrheadlight.compat.Stacks.copyWithCount(stack, 1);'],

  ['dev/js/mtrheadlight/xiamen/charger/PowerBankProjectileEntity.java',
    'this.stack = stack.copyWithCount(1);',
    'this.stack = dev.js.mtrheadlight.compat.Stacks.copyWithCount(stack, 1);'],

  // ---------------- 投掷物：BlockPos / DamageSource ----------------
  ['dev/js/mtrheadlight/xiamen/charger/PowerBankProjectileEntity.java',
    'BlockPos.ofFloored(at.x, at.y, at.z)',
    'new BlockPos(at.x, at.y, at.z)'],

  ['dev/js/mtrheadlight/xiamen/charger/PowerBankProjectileEntity.java',
    'living.damage(world.getDamageSources().thrown(this, owner), BLAST_DAMAGE);',
    'living.damage(net.minecraft.entity.damage.DamageSource.thrownProjectile(this, owner), BLAST_DAMAGE);'],

  // ---------------- 资源读取：1.18.2 的 getResource 不是 Optional ----------------
  ['dev/js/mtrheadlight/xiamen/pids/PidsXiamenConsistTextures.java',
`            final Optional<Resource> resource = manager.getResource(id);
            if (resource.isEmpty()) {
                return null;
            }
            try (InputStream in = resource.get().getInputStream()) {`,
`            if (!dev.js.mtrheadlight.compat.Stacks.exists(manager, id)) {
                return null;
            }
            try (InputStream in = dev.js.mtrheadlight.compat.Stacks.open(manager, id)) {`],

  ['dev/js/mtrheadlight/xiamen/pids/PidsXiamenAds.java',
`                        state = client.getResourceManager().getResource(ad.image()).isPresent()
                                ? "ok" : "MISSING";`,
`                        state = dev.js.mtrheadlight.compat.Stacks.exists(client.getResourceManager(), ad.image())
                                ? "ok" : "MISSING";`],

  ['dev/js/mtrheadlight/xiamen/pids/PidsXiamenTicker.java',
`            final var resource = client.getResourceManager().getResource(CONFIG_ID);
            if (resource.isEmpty()) {
                // 资源包里没有这张表 = 不显示标语，不是错误。
                return Collections.emptyList();
            }
            try (InputStream in = resource.get().getInputStream()) {`,
`            final net.minecraft.resource.ResourceManager resources = client.getResourceManager();
            if (!dev.js.mtrheadlight.compat.Stacks.exists(resources, CONFIG_ID)) {
                // 资源包里没有这张表 = 不显示标语，不是错误。
                return Collections.emptyList();
            }
            try (InputStream in = dev.js.mtrheadlight.compat.Stacks.open(resources, CONFIG_ID)) {`],

  ['dev/js/mtrheadlight/xiamen/pids/PsdLcdAssets.java',
`            final var resource = client.getResourceManager().getResource(id);
            if (resource.isEmpty()) {
                LteLog.LOGGER.debug("[lte] psd lcd: ad image missing {}", id);
                return null;
            }
            try (InputStream in = resource.get().getInputStream()) {`,
`            final net.minecraft.resource.ResourceManager resources = client.getResourceManager();
            if (!dev.js.mtrheadlight.compat.Stacks.exists(resources, id)) {
                LteLog.LOGGER.debug("[lte] psd lcd: ad image missing {}", id);
                return null;
            }
            try (InputStream in = dev.js.mtrheadlight.compat.Stacks.open(resources, id)) {`],

  // ---------------- 文字：TextLayerType / Vector4f ----------------
  ['dev/js/mtrheadlight/xiamen/pids/PidsXiamenText.java',
`            textRenderer.draw(text, 0.0F, 0.0F, color, false,
                    stack.peek().getPositionMatrix(), provider,
                    TextRenderer.TextLayerType.NORMAL, 0,
                    PidsXiamenLayout.FULL_LIGHT);`,
`            // 1.18.2 的 draw 没有 TextLayerType 参数：倒数第三个是 boolean seeThrough（NORMAL = false）。
            textRenderer.draw(text, 0.0F, 0.0F, color, false,
                    stack.peek().getPositionMatrix(), provider,
                    false, 0,
                    PidsXiamenLayout.FULL_LIGHT);`],

  ['dev/js/mtrheadlight/xiamen/pids/PidsXiamenText.java',
`            matrix.transform(this.vector);
            this.raw(this.vector.x(), this.vector.y(), this.vector.z());`,
`            this.vector.transform(matrix);
            this.raw(this.vector.getX(), this.vector.getY(), this.vector.getZ());`],

  // ---------------- 出口标志：1.18.2 叫 isTranslucent ----------------
  ['dev/js/mtrheadlight/xiamen/exit/ExitSignBlock.java',
`    @Override
    public boolean isTransparent(final BlockState state, final BlockView world, final BlockPos pos) {
        return true;
    }`,
`    /** 1.18.2 的名字是 {@code isTranslucent}（1.19 才有 {@code isTransparent}）。 */
    @Override
    public boolean isTranslucent(final BlockState state, final BlockView world, final BlockPos pos) {
        return true;
    }`],

  // ---------------- 按钮：ButtonWidget.builder -> compat.Buttons ----------------
  ['dev/js/mtrheadlight/xiamen/psl/PslScreen.java',
    'ButtonWidget.builder(',
    'dev.js.mtrheadlight.compat.Buttons.builder('],

  ['dev/js/mtrheadlight/xiamen/psl/PslPlatformScreen.java',
    'ButtonWidget.builder(',
    'dev.js.mtrheadlight.compat.Buttons.builder('],

  ['dev/js/mtrheadlight/xiamen/psl/PslPlatformScreen.java',
`    @Override
    protected void init() {`,
`    /** 1.18.2 没有 {@code clearAndInit()}：先清子控件再跑一次 {@link #init()}。 */
    private void rebuild() {
        this.clearChildren();
        this.init();
    }

    @Override
    protected void init() {`],
];

let ok = 0;
let already = 0;
const failures = [];
for (const [rel, from, to] of edits) {
  const file = path.join(root, rel);
  const text = fs.readFileSync(file, 'utf8');
  // 仓库里的 Java 是 CRLF；脚本里的模板串是 LF —— 按目标文件的行尾对齐后再比。
  const eol = text.includes('\r\n') ? '\r\n' : '\n';
  const fromEol = from.split('\n').join(eol);
  const toEol = to.split('\n').join(eol);
  if (text.indexOf(fromEol) >= 0) {
    fs.writeFileSync(file, text.split(fromEol).join(toEol));
    ok++;
  } else if (text.indexOf(toEol) >= 0) {
    already++;
  } else {
    failures.push(`${rel} :: NOT FOUND -> ${from.split('\n')[0].slice(0, 70)}`);
  }
}
// clearAndInit -> rebuild（只在这一个文件里出现）
{
  const file = path.join(root, 'dev/js/mtrheadlight/xiamen/psl/PslPlatformScreen.java');
  const text = fs.readFileSync(file, 'utf8');
  const n = (text.match(/this\.clearAndInit\(\);/g) || []).length;
  fs.writeFileSync(file, text.split('this.clearAndInit();').join('this.rebuild();'));
  console.log(`clearAndInit -> rebuild: ${n} 处`);
}

console.log(`applied ${ok}/${edits.length}`);
if (failures.length) { console.error(failures.join('\n')); process.exit(2); }
