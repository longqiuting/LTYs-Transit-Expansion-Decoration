#!/usr/bin/env node
// 隔离栏（绳索柱）模型离线校验（1.20.1）。
//
// 校验：
//   1. models/block/rope_fence.json 恰好 36 个元素，元素旋转角度全部落在原版合法集
//      {-45, -22.5, 0, 22.5, 45}，轴为 y，origin 为 3 元数组；
//   2. 所有面的 UV 都在 [0, 16] 内且四元组 min/max 顺序正确；
//   3. 连接块（第 4..7 个元素）用 #connector 贴图，其余用 #0，贴图文件都存在；
//   4. blockstate rotation=0..7 齐全：偶数档指向完整模型（y = r×45），奇数档指向空模型；
//      rope_fence_empty.json 无元素、有 particle 贴图；旧的 rope_fence_45.json 不再被引用。
//
// 用法（在 v1.20.1 目录下）：node tools/check-rope-fence-models.js
const fs = require('fs');
const path = require('path');

const ROOT = 'src/main/resources/assets/mtrlte';
const MODEL = path.join(ROOT, 'models/block/rope_fence.json');
const EMPTY = path.join(ROOT, 'models/block/rope_fence_empty.json');
const STATE = path.join(ROOT, 'blockstates/rope_fence.json');
const ALLOWED = new Set([-45, -22.5, 0, 22.5, 45]);

const problems = [];
const read = (p) => JSON.parse(fs.readFileSync(p, 'utf8'));

const model = read(MODEL);
const els = model.elements || [];
if (els.length !== 36) problems.push(`rope_fence.json: 元素数 ${els.length}，应为 36`);

els.forEach((el, i) => {
  if (!Array.isArray(el.from) || !Array.isArray(el.to) || el.from.length !== 3 || el.to.length !== 3) {
    problems.push(`元素 #${i}: from/to 不是 3 元数组`);
  }
  const r = el.rotation;
  if (r) {
    if (r.axis !== 'y') problems.push(`元素 #${i}: rotation.axis=${r.axis}，应为 y`);
    if (!ALLOWED.has(r.angle)) problems.push(`元素 #${i}: rotation.angle=${r.angle} 不在合法集`);
    if (!Array.isArray(r.origin) || r.origin.length !== 3) problems.push(`元素 #${i}: rotation.origin 非法`);
  }
  const faces = el.faces || {};
  if (Object.keys(faces).length === 0) problems.push(`元素 #${i}: 没有面`);
  for (const [name, face] of Object.entries(faces)) {
    const uv = face.uv;
    if (!Array.isArray(uv) || uv.length !== 4 || uv.some(v => typeof v !== 'number' || !Number.isFinite(v))) {
      problems.push(`元素 #${i}.${name}: uv 非法 ${JSON.stringify(uv)}`);
      continue;
    }
    if (uv.some(v => v < 0 || v > 16)) problems.push(`元素 #${i}.${name}: uv 越界 ${JSON.stringify(uv)}`);
    if (uv[0] > uv[2] || uv[1] > uv[3]) problems.push(`元素 #${i}.${name}: uv 顺序颠倒 ${JSON.stringify(uv)}`);
    const expect = i >= 4 && i <= 7 ? '#connector' : '#0';
    if (face.texture !== expect) problems.push(`元素 #${i}.${name}: texture=${face.texture}，应为 ${expect}`);
  }
});

for (const [key, tex] of Object.entries(model.textures || {})) {
  if (typeof tex !== 'string') continue;
  if (!tex.includes(':')) {
    problems.push(`贴图 #${key}=${tex} 不是完整命名空间 id`);
    continue;
  }
  const [ns, p] = tex.split(':');
  const file = path.join('src/main/resources/assets', ns, 'textures', p + '.png');
  if (!fs.existsSync(file)) problems.push(`贴图 #${key}=${tex} 不存在（${file}）`);
}

const angleCounts = {};
for (const el of els) {
  const a = el.rotation ? el.rotation.angle : 0;
  angleCounts[a] = (angleCounts[a] || 0) + 1;
}
for (const a of [-45, -22.5, 0, 22.5, 45]) {
  if (!angleCounts[a]) problems.push(`没有任何元素使用 rotation.angle=${a}`);
}

const empty = read(EMPTY);
if ((empty.elements || []).length !== 0) problems.push('rope_fence_empty.json: elements 应为空');
if (!empty.textures || empty.textures.particle !== 'mtrlte:block/rope_fence') {
  problems.push('rope_fence_empty.json: 缺 particle 贴图 mtrlte:block/rope_fence');
}

const bs = read(STATE);
const variants = bs.variants || {};
for (let r = 0; r < 8; r++) {
  const v = variants['rotation=' + r];
  if (!v) {
    problems.push(`blockstate 缺 rotation=${r}`);
    continue;
  }
  if (r % 2 === 1) {
    if (v.model !== 'mtrlte:block/rope_fence_empty') problems.push(`rotation=${r}: 应指向 rope_fence_empty，实际 ${v.model}`);
    if (v.y) problems.push(`rotation=${r}: 奇数档不应带 blockstate y=${v.y}`);
  } else {
    if (v.model !== 'mtrlte:block/rope_fence') problems.push(`rotation=${r}: 应指向 rope_fence，实际 ${v.model}`);
    if (v.y !== r * 45) problems.push(`rotation=${r}: y=${v.y}，应为 ${r * 45}`);
  }
}
if (Object.keys(variants).length !== 8) problems.push(`blockstate 变体数 ${Object.keys(variants).length}，应为 8`);

if (problems.length) {
  console.error(`✗ ${problems.length} 个问题：`);
  for (const p of problems) console.error('  - ' + p);
  process.exit(1);
}
console.log(`✓ 隔离栏模型校验通过：${els.length} 元素（角度 ${JSON.stringify(angleCounts)}），UV 全在 0..16，blockstate 8 档（偶数档 y=0/90/180/270，奇数档空模型+BER）`);
