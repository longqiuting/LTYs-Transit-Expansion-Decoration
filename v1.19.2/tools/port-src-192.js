#!/usr/bin/env node
/**
 * 1.19.4 → 1.19.2 机械改写（Fabric 树，可重跑、幂等）。
 * 规则来自 v1.19.2/tools/PORTING-1192.md（上一轮同步总结的对照表）+ 本轮新增模块的差异。
 *
 *   node v1.19.2/tools/port-src-192.js v1.19.2/src
 */
'use strict';

const fs = require('fs');
const path = require('path');

const DIR = process.argv[2] ? path.resolve(process.argv[2]) : null;
const DRY = process.argv.includes('--dry-run');
if (!DIR || !fs.existsSync(DIR)) {
  console.error('usage: node tools/port-src-192.js <srcDir> [--dry-run]');
  process.exit(1);
}

function walk(dir, out = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out);
    else if (e.name.endsWith('.java')) out.push(p);
  }
  return out;
}

const COMPAT_PKG = /^package dev\.js\.mtrheadlight\.compat;/m;

/* ---------- 0. 结构性改写（整段精确替换，先做） ---------- */
const STRUCTURAL = [
  // 时钟：1.19.2 的 Matrix4f 没有 16 参构造器，也没有 translation/mul/scale 链
  {
    from: `        final Matrix4f rot = new Matrix4f(
                (float) frame.right.x, (float) frame.right.y, (float) frame.right.z, 0.0F,
                (float) -frame.up.x, (float) -frame.up.y, (float) -frame.up.z, 0.0F,
                (float) frame.normal.x, (float) frame.normal.y, (float) frame.normal.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F);
        final Matrix4f local = new Matrix4f()
                .translation((float) at.x, (float) at.y, (float) at.z)
                .mul(rot)
                .scale(scale);
        final Matrix4f finalMatrix = new Matrix4f(matrices.peek().getPositionMatrix()).mul(local);`,
    to: `        // 1.19.2 的 Matrix4f 没有 16 个 float 的构造器，用 readColumnMajor 直接按列填：
        // 三列分别是 right（文字 +x）、-up（文字 +y 向下）、normal（文字 +z 朝外）。
        final float[] columns = {
                (float) frame.right.x, (float) frame.right.y, (float) frame.right.z, 0.0F,
                (float) -frame.up.x, (float) -frame.up.y, (float) -frame.up.z, 0.0F,
                (float) frame.normal.x, (float) frame.normal.y, (float) frame.normal.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F,
        };
        final Matrix4f rot = new Matrix4f();
        rot.readColumnMajor(FloatBuffer.wrap(columns));
        // local = T(at) × rot × S(scale)；1.19.2 的 multiply 和 JOML 的 mul 一样是「就地右乘」。
        final Matrix4f local = Matrix4f.translate((float) at.x, (float) at.y, (float) at.z);
        local.multiply(rot);
        local.multiply(Matrix4f.scale(scale, scale, scale));
        final Matrix4f finalMatrix = new Matrix4f(matrices.peek().getPositionMatrix());
        finalMatrix.multiply(local);`,
  },
  // DEP 挂墙 / 挂顶：同一个基向量构造函数（16 参），两处文字完全一样
  {
    from: `        return new Matrix4f(
                (float) right.x, (float) right.y, (float) right.z, 0.0F,
                (float) down.x, (float) down.y, (float) down.z, 0.0F,
                (float) into.x, (float) into.y, (float) into.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F);`,
    to: `        // 1.19.2 的 Matrix4f 没有 16 个 float 的构造器，按列主序读进 FloatBuffer。
        final float[] columns = {
                (float) right.x, (float) right.y, (float) right.z, 0.0F,
                (float) down.x, (float) down.y, (float) down.z, 0.0F,
                (float) into.x, (float) into.y, (float) into.z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F,
        };
        final Matrix4f basis = new Matrix4f();
        basis.readColumnMajor(FloatBuffer.wrap(columns));
        return basis;`,
  },
  // 广告分类的勾选框：1.19.2 的 ClickableWidget 没有 setTooltip
  {
    from: `            try {
                box.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(
                        tr("gui.mtrlte.pids_xiamen.ad_category_tip",
                                category.description() == null ? Text.empty() : category.description(),
                                category.ads().size())));
            } catch (Throwable ignored) {
                // 老版本没有 setTooltip 也不影响勾选。
            }`,
    to: `            // 1.19.2 的控件没有悬浮提示 API（ClickableWidget 没有 setTooltip，
            // 也没有 gui.tooltip.Tooltip），分类说明只在按钮文字里给出。`,
  },
  // PackScreen：1.19.2 的构造器是 5 参，且没有 GameOptions#refreshResourcePacks
  {
    from: `            client.setScreen(new PackScreen(client.getResourcePackManager(),
                    manager -> {
                        try {
                            client.options.refreshResourcePacks(manager);
                        } catch (Throwable t) {`,
    to: `            client.setScreen(new PackScreen(self, client.getResourcePackManager(),
                    manager -> {
                        try {
                            // 1.19.2 没有 GameOptions#refreshResourcePacks：直接让客户端按
                            // 当前的包管理器重读资源（packManager 已经在 PackScreen 里改好了）。
                            client.reloadResources();
                        } catch (Throwable t) {`,
  },
];

/* ---------- 1. 逐条机械替换（顺序敏感） ---------- */
const RULES = [
  // --- 全限定名先归位（避免后面「按短名替换」把前缀搅坏） ---
  [/\bnet\.minecraft\.registry\.Registries\./g, 'Registry.'],
  [/\bnet\.minecraft\.registry\.Registry\./g, 'Registry.'],
  [/\bnet\.minecraft\.util\.math\.RotationAxis\./g, 'RotationAxis.'],
  [/\bnet\.minecraft\.client\.gui\.tooltip\.Tooltip\.of\(/g, 'Tooltip.of('],
  [/\bnet\.minecraft\.sound\.SoundEvent\.of\(/g, 'new net.minecraft.sound.SoundEvent('],
  [/\bdev\.js\.mtrheadlight\.compat\.ItemGroupEvents\.Entries\b/g, 'ItemGroupEvents.Entries'],
  [/\bnet\.minecraft\.item\.ItemGroup\.Entries\b/g, 'ItemGroupEvents.Entries'],

  // --- import 搬家 ---
  [/^import net\.minecraft\.registry\.Registries;\r?\n/gm, ''],
  [/^import net\.minecraft\.registry\.Registry;\r?\n/gm, 'import net.minecraft.util.registry.Registry;\n'],
  [/^import net\.minecraft\.registry\.RegistryKey;\r?\n/gm, 'import net.minecraft.util.registry.RegistryKey;\n'],
  [/^import net\.minecraft\.registry\.RegistryKeys;\r?\n/gm, ''],
  [/^import net\.fabricmc\.fabric\.api\.itemgroup\.v1\.FabricItemGroup;\r?\n/gm,
    'import dev.js.mtrheadlight.compat.FabricItemGroup;\n'],
  [/^import net\.fabricmc\.fabric\.api\.itemgroup\.v1\.ItemGroupEvents;\r?\n/gm,
    'import dev.js.mtrheadlight.compat.ItemGroupEvents;\n'],
  [/^import net\.minecraft\.client\.gui\.tooltip\.Tooltip;\r?\n/gm,
    'import dev.js.mtrheadlight.compat.Tooltip;\n'],
  [/^import net\.minecraft\.util\.math\.RotationAxis;\r?\n/gm,
    'import dev.js.mtrheadlight.compat.RotationAxis;\n'],
  [/^import net\.minecraft\.network\.packet\.Packet;\r?\n/gm, 'import net.minecraft.network.Packet;\n'],
  [/^import net\.minecraft\.network\.packet\.PacketByteBuf;\r?\n/gm, 'import net.minecraft.network.PacketByteBuf;\n'],
  [/^import org\.joml\.Matrix3f;\r?\n/gm, 'import net.minecraft.util.math.Matrix3f;\n'],
  [/^import org\.joml\.Matrix4f;\r?\n/gm, 'import net.minecraft.util.math.Matrix4f;\n'],
  [/^import org\.joml\.Vector3f;\r?\n/gm, 'import net.minecraft.util.math.Vec3f;\n'],
  [/^import org\.joml\.Vector4f;\r?\n/gm, 'import net.minecraft.util.math.Vector4f;\n'],

  // --- 短名替换 ---
  [/\bRegistries\./g, 'Registry.'],
  [/\bItemGroup\.Entries\b/g, 'ItemGroupEvents.Entries'],
  [/\bButtonWidget\.builder\(/g, 'ButtonWidgetBuilder.create('],
  [/\.getHorizontalPlayerFacing\(\)/g, '.getPlayerFacing()'],
  [/\bSoundEvent\.of\(/g, 'new SoundEvent('],
  [/SoundEvents\.([A-Z0-9_]+)\.value\(\)/g, 'SoundEvents.$1'],
  [/\bworld\.getDamageSources\(\)\.thrown\(/g, 'net.minecraft.entity.damage.DamageSource.thrownProjectile('],
  [/\bworld\.scheduleBlockTick\(/g, 'world.createAndScheduleBlockTick('],
  [/\.isReplaceable\(\)/g, '.getMaterial().isReplaceable()'],
  [/BlockPos\.ofFloored\(([^,]+),\s*([^,]+),\s*([^)]+)\)/g,
    'new BlockPos(MathHelper.floor($1), MathHelper.floor($2), MathHelper.floor($3))'],
  [/TextRenderer\.TextLayerType\.NORMAL/g, 'false'],
  [/TextRenderer\.TextLayerType\.SEE_THROUGH/g, 'true'],
  // 矩阵：1.19.2 是 multiply(...)，JOML 是 mul(...)
  [/\.mul\(/g, '.multiply('],
  // Block#isTransparent(BlockState, BlockView, BlockPos) 在 1.19.2 叫 isTranslucent
  [/public boolean isTransparent\((final BlockState state, final BlockView world, final BlockPos pos)\)/g,
    'public boolean isTranslucent($1)'],

  // --- 画字 / 画框（1.19.2 没有 Text 重载 / 没有 drawBorder） ---
  [/^(\s*)(?:this\.)?drawCenteredTextWithShadow\(/gm, '$1GuiText.drawCenteredWithShadow('],
  [/^(\s*)(?:this\.)?drawBorder\(/gm, '$1GuiText.drawBorder('],

  // --- 控件坐标：1.19.2 是 public 字段（只有 MosaicScreen 用到 getter 写法） ---
  [/\bcell\.getX\(?\)/g, 'cell.x'],
  [/\bcell\.getY\(?\)/g, 'cell.y'],
  [/\.get\(0\)\.getY\(?\)/g, '.get(0).y'],

  // --- 注释里的版本号 / API 名归位 ---
  [/\bLted1194\b/g, 'Lted1192'],
  [/ItemPlacementContext#getHorizontalPlayerFacing\(\)/g, 'ItemPlacementContext#getPlayerFacing()'],
  [/1\.19\.4 的 ItemGroup 不在注册表里：FabricItemGroup\.builder\(Identifier\)\.build\(\) 会自行登记。/g,
    '1.19.2 的创造页签落到 fabric-item-groups-v0（见 compat/FabricItemGroup），builder(...).build() 自行登记。'],
  [/\/\/ 1\.19\.4 的 ItemGroup 不在注册表里（没有 Registry\.ITEM_GROUP）：\n\s*\/\/ FabricItemGroup\.builder\(Identifier\)\.build\(\) 会自行登记。/g,
    '// 1.19.2 的创造页签落到 fabric-item-groups-v0（见 compat/FabricItemGroup）：\n        // 页签顺序 = 注册顺序，条目由各模块用 compat/ItemGroupEvents 先登记。'],

  // --- 文本输入框：1.19.2 没有 placeholder，只有 suggestion ---
  [/\.setPlaceholder\(/g, '.setPlaceholder_('],
];

/* 多行替换：Settings.of(Material).mapColor(MapColor) → of(Material, MapColor) */
function fixSettings(src) {
  return src.replace(
    /AbstractBlock\.Settings\.of\((Material\.[A-Z_]+)\)\s*\r?\n\s*\.mapColor\((MapColor\.[A-Z_]+)\)/g,
    'AbstractBlock.Settings.of($1, $2)');
}

/* ItemStack#copyWithCount(n) → copy() + setCount(n)（1.19.2 没有） */
function fixCopyWithCount(src) {
  return src.replace(
    /^([ \t]*)((?:final[ \t]+)?(?:[\w.]+[ \t]+)?([\w.]+))[ \t]*=[ \t]*([\w.$]+)\.copyWithCount\(([^)]+)\);/gm,
    '$1$2 = $4.copy();\n$1$3.setCount($5);');
}

/* setPlaceholder(x) → setSuggestion(x.getString()) */
function fixPlaceholder(src) {
  let out = src;
  let idx;
  let guard = 0;
  while ((idx = out.indexOf('.setPlaceholder_(')) !== -1 && guard++ < 50) {
    const open = idx + '.setPlaceholder_'.length;
    let depth = 0;
    let end = -1;
    for (let i = open; i < out.length; i++) {
      if (out[i] === '(') depth++;
      else if (out[i] === ')') { depth--; if (depth === 0) { end = i; break; } }
    }
    if (end < 0) break;
    const arg = out.slice(open + 1, end);
    out = out.slice(0, idx) + '.setSuggestion(' + arg + '.getString())' + out.slice(end + 1);
  }
  return out;
}

/* Vector4f：1.19.2 是 vec.transform(matrix) / getX() */
function fixVector4f(src) {
  let out = src.replace(/\b(\w+)\.transform\(this\.vector\)/g, 'this.vector.transform($1)');
  out = out.replace(/this\.vector\.x\(\)/g, 'this.vector.getX()')
           .replace(/this\.vector\.y\(\)/g, 'this.vector.getY()')
           .replace(/this\.vector\.z\(\)/g, 'this.vector.getZ()');
  return out;
}

/* ---------- 补 import ---------- */
const IMPORTS = [
  [/\bGuiText\./, 'import dev.js.mtrheadlight.compat.GuiText;'],
  [/\bButtonWidgetBuilder\./, 'import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;'],
  [/\bItemGroupEvents\./, 'import dev.js.mtrheadlight.compat.ItemGroupEvents;'],
  [/\bFabricItemGroup\./, 'import dev.js.mtrheadlight.compat.FabricItemGroup;'],
  [/\bTooltip\.of\(/, 'import dev.js.mtrheadlight.compat.Tooltip;'],
  [/\bRotationAxis\./, 'import dev.js.mtrheadlight.compat.RotationAxis;'],
  [/\bRegistry\./, 'import net.minecraft.util.registry.Registry;'],
  [/\bRegistryKey\b/, 'import net.minecraft.util.registry.RegistryKey;'],
  [/\bMathHelper\./, 'import net.minecraft.util.math.MathHelper;'],
  [/\bIdentifier\b/, 'import net.minecraft.util.Identifier;'],
  [/\bFloatBuffer\b/, 'import java.nio.FloatBuffer;'],
];

function ensureImports(src) {
  let list = IMPORTS;
  if (COMPAT_PKG.test(src)) {
    list = IMPORTS.filter(([, imp]) => !imp.startsWith('import dev.js.mtrheadlight.compat.'));
  }
  return addAll(src, list);
}

function addAll(src, list) {
  let out = src;
  for (const [re, imp] of list) {
    if (!re.test(out)) continue;
    if (out.includes(imp + '\n') || out.includes(imp + '\r\n')) continue;
    // 插在最后一根 import 之后（没有 import 就插在 package 之后的空行处）
    const lines = out.split('\n');
    const pkgIdx = lines.findIndex((l) => /^package\s/.test(l));
    if (pkgIdx < 0) continue;
    let lastImport = -1;
    for (let i = pkgIdx + 1; i < lines.length && i < 300; i++) {
      if (/^import\s/.test(lines[i])) lastImport = i;
      else break;
    }
    if (lastImport >= 0) lines.splice(lastImport + 1, 0, imp);
    else lines.splice(pkgIdx + 1, 0, '', imp);
    out = lines.join('\n');
  }
  return out;
}

function tidyImports(src) {
  const lines = src.split('\n');
  const pkg = lines.findIndex((l) => /^package\s/.test(l));
  if (pkg < 0) return src;
  let i = pkg + 1;
  const imports = [];
  while (i < lines.length) {
    const l = lines[i];
    if (/^import\s/.test(l)) { imports.push(l); i++; continue; }
    if (l.trim() === '') { i++; continue; }
    break;
  }
  if (!imports.length) return src;
  const uniq = [...new Set(imports)];
  lines.splice(pkg + 1, i - pkg - 1, '', ...uniq, '');
  return lines.join('\n');
}

function transformJava(src) {
  // 1.19.4 的源是 CRLF（git 检出），统一成 LF 再匹配，写回也是 LF
  let out = src.split('\r\n').join('\n');
  for (const s of STRUCTURAL) {
    if (out.includes(s.from)) out = out.split(s.from).join(s.to);
  }
  for (const [re, to] of RULES) out = out.replace(re, to);
  out = fixSettings(out);
  out = fixCopyWithCount(out);
  out = fixPlaceholder(out);
  out = fixVector4f(out);
  out = ensureImports(out);
  out = tidyImports(out);
  return out;
}

let touched = 0;
for (const file of walk(DIR)) {
  const before = fs.readFileSync(file, 'utf8');
  let after = before;
  const rel = path.relative(DIR, file).split(path.sep).join('/');
  // compat/ 是 1.19.2 独有的实现，一行都不动
  if (file.endsWith('.java') && !rel.includes('/compat/')) after = transformJava(before);
  if (after === before) continue;
  if (!DRY) fs.writeFileSync(file, after, 'utf8');
  touched++;
}
console.log(`共 ${touched} 个文件`);
