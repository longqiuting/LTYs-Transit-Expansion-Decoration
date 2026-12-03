// 1.19.4 -> 1.18.2 机械式移植：把只改包名/工厂名的 API 差异一次性换掉。
// 用法：node port-1182.js <src-main-java 目录>
const fs = require('fs');
const path = require('path');

const root = process.argv[2];
if (!root) { console.error('usage: node port-1182.js <dir>'); process.exit(1); }

function walk(dir, out) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out);
    else if (e.name.endsWith('.java')) out.push(p);
  }
  return out;
}

const rules = [
  // ---- registry (1.19.3+ 的 net.minecraft.registry 包在 1.18.2 是 util.registry) ----
  [/net\.minecraft\.registry\.Registries/g, 'net.minecraft.util.registry.Registry'],
  // RegistryKeys 在 1.18.2 没有对应类；本移植里它只出现在 import 行，直接删掉。
  [/^import net\.minecraft\.registry\.RegistryKeys;[ \t]*\r?\n/gm, ''],
  [/net\.minecraft\.registry\.RegistryKey/g, 'net.minecraft.util.registry.RegistryKey'],
  [/net\.minecraft\.registry\.Registry/g, 'net.minecraft.util.registry.Registry'],
  // 用 Registries.X 静态字段的地方换成 Registry.X（1.18.2 没有 Registries 聚合类）
  [/\bRegistries\./g, 'Registry.'],

  // ---- 文本：1.18.2 没有 Text.translatable / Text.literal 工厂 ----
  [/net\.minecraft\.text\.Text\.translatable\(/g, 'new net.minecraft.text.TranslatableText('],
  [/\bText\.translatable\(/g, 'new net.minecraft.text.TranslatableText('],
  [/net\.minecraft\.text\.Text\.literal\(/g, 'new net.minecraft.text.LiteralText('],
  [/\bText\.literal\(/g, 'new net.minecraft.text.LiteralText('],
  [/\bText\.empty\(\)/g, 'new net.minecraft.text.LiteralText("")'],

  // ---- 随机数：1.19.3+ 的 util.math.random.Random 在 1.18.2 是 java.util.Random ----
  [/net\.minecraft\.util\.math\.random\.Random/g, 'java.util.Random'],

  // ---- 网络包基类 1.19.3+ 在 network.packet.Packet ----
  [/net\.minecraft\.network\.packet\.Packet\b/g, 'net.minecraft.network.Packet'],

  // ---- joml：1.19.3+ 换成 org.joml，1.18.2 还是 util.math ----
  [/org\.joml\.Matrix4f/g, 'net.minecraft.util.math.Matrix4f'],
  [/org\.joml\.Matrix3f/g, 'net.minecraft.util.math.Matrix3f'],
  [/org\.joml\.Vector4f/g, 'net.minecraft.util.math.Vector4f'],

  // ---- 旋转：1.18.2 没有 RotationAxis，用 Vec3f 的四元数工厂 ----
  [/RotationAxis\.POSITIVE_X\.rotationDegrees\(/g, 'Vec3f.POSITIVE_X.getDegreesQuaternion('],
  [/RotationAxis\.POSITIVE_Y\.rotationDegrees\(/g, 'Vec3f.POSITIVE_Y.getDegreesQuaternion('],
  [/RotationAxis\.POSITIVE_Z\.rotationDegrees\(/g, 'Vec3f.POSITIVE_Z.getDegreesQuaternion('],
  [/RotationAxis\.NEGATIVE_X\.rotationDegrees\(/g, 'Vec3f.NEGATIVE_X.getDegreesQuaternion('],
  [/RotationAxis\.NEGATIVE_Y\.rotationDegrees\(/g, 'Vec3f.NEGATIVE_Y.getDegreesQuaternion('],
  [/RotationAxis\.NEGATIVE_Z\.rotationDegrees\(/g, 'Vec3f.NEGATIVE_Z.getDegreesQuaternion('],
  [/RotationAxis\.POSITIVE_X\.rotation\(/g, 'Vec3f.POSITIVE_X.getRadialQuaternion('],
  [/RotationAxis\.POSITIVE_Y\.rotation\(/g, 'Vec3f.POSITIVE_Y.getRadialQuaternion('],
  [/RotationAxis\.POSITIVE_Z\.rotation\(/g, 'Vec3f.POSITIVE_Z.getRadialQuaternion('],
  [/RotationAxis\.NEGATIVE_Y\.rotation\(/g, 'Vec3f.NEGATIVE_Y.getRadialQuaternion('],
  [/net\.minecraft\.util\.math\.RotationAxis/g, 'net.minecraft.util.math.Vec3f'],

  // ---- 玩家朝向：1.19 ItemUsageContext#getHorizontalPlayerFacing ----
  [/getHorizontalPlayerFacing\(\)/g, 'getPlayerFacing()'],

  // ---- 创造页签：1.18.2 只有 fabric-item-groups-v0 ----
  [/import net\.fabricmc\.fabric\.api\.itemgroup\.v1\.ItemGroupEvents;/g,
    'import dev.js.mtrheadlight.compat.ItemGroupEvents;'],
  [/import net\.fabricmc\.fabric\.api\.itemgroup\.v1\.FabricItemGroup;/g,
    'import dev.js.mtrheadlight.compat.FabricItemGroup;'],

  // ---- BlockState#isReplaceable 是 1.19.3+ ----
  [/\.isReplaceable\(\)/g, '.getMaterial().isReplaceable()'],
];

const files = walk(root, []);
let touched = 0;
for (const f of files) {
  const before = fs.readFileSync(f, 'utf8');
  let after = before;
  for (const [re, to] of rules) after = after.replace(re, to);
  // 重复 import（同一 simple name 同包）不合法也无用：去重完全相同的 import 行
  const lines = after.split('\n');
  const seen = new Set();
  const dedup = [];
  for (const line of lines) {
    if (/^import\s+[\w.]+\s*;\s*$/.test(line)) {
      const key = line.trim();
      if (seen.has(key)) continue;
      seen.add(key);
    }
    dedup.push(line);
  }
  after = dedup.join('\n');
  if (after !== before) { fs.writeFileSync(f, after); touched++; }
}
console.log(`rewrote ${touched}/${files.length} files`);
