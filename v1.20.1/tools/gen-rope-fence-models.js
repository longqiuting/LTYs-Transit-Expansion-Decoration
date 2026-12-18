// 隔离栏（绳索柱）素材 → 原版方块模型 + 8 变体 blockstate。
//
// 用法：node tools/gen-rope-fence-models.js <rope_fence.json> <models/block 目录> <blockstates 目录>
//
// 素材 rope_fence.json（Blockbench 导出）的 36 个元素全部要保留：
//   0..3    本体（底座 / 底环 / 柱子 / 柱顶），0°
//   4..7    "point" 组的连接块（西 / 北 / 南 / 东），贴图换成 rope_fence_connector
//   8..35   绕 Y 轴各角度（±22.5 / ±45 / 0）的柱体分段 —— 和 0..3 一起拼出近似的圆柱，
//           丢掉它们圆柱就塌成一片扁片。每个元素自带 rotation，原版 element rotation 合法
//           （±22.5 / ±45），原样写进模型。
//
// 8 个状态 rotation=0..7 → 角度 = rotation × 45°，每档 45°：
//   偶数 r（0/90/180/270°）：blockstate 变体用完整模型 + "y" = r×45（原版 blockstate 只支持 90° 步进）。
//   奇数 r（45/135/225/315°）：blockstate 变体指到空模型 rope_fence_empty（只有 particle 贴图，
//           不重复画本体），柱体由 BER（RopeFenceRenderer）用完整模型按任意 yaw = r×45 渲染。
const fs = require('fs');
const path = require('path');

const src = process.argv[2];
const blockDir = process.argv[3];
const stateDir = process.argv[4];
if (!src || !blockDir || !stateDir) {
    console.error('usage: node gen-rope-fence-models.js <rope_fence.json> <models/block> <blockstates>');
    process.exit(1);
}

const bb = JSON.parse(fs.readFileSync(src, 'utf8'));
const elements = bb.elements || [];
if (elements.length !== 36) {
    console.error('rope_fence.json: expected 36 elements, got ' + elements.length);
    process.exit(1);
}
const point = (bb.groups || []).find(g => g && g.name === 'point');
const connectorIdx = new Set((point && point.children) || [4, 5, 6, 7]);
const CONNECTOR_UV = [1, 1, 6.5, 3]; // rope_fence_connector.png 顶部那一条棕色木纹（32px 贴图的 2..13 x 2..5 像素）

const round = n => Math.round(n * 1000) / 1000;

function convert(index) {
    const el = elements[index];
    const connector = connectorIdx.has(index);
    const faces = {};
    for (const [name, face] of Object.entries(el.faces || {})) {
        if (!face || !face.uv) {
            continue;
        }
        faces[name] = {
            uv: connector ? CONNECTOR_UV.slice() : face.uv.map(round),
            texture: connector ? '#connector' : '#0'
        };
    }
    const out = { from: el.from.slice(), to: el.to.slice(), faces };
    if (el.rotation && (el.rotation.angle || 0) !== 0) {
        out.rotation = {
            origin: el.rotation.origin.slice(),
            axis: el.rotation.axis || 'y',
            angle: el.rotation.angle,
            rescale: Boolean(el.rotation.rescale)
        };
    }
    return out;
}

function model() {
    return {
        credit: 'Converted from rope_fence.json (Blockbench)',
        textures: {
            '0': 'mtrlte:block/rope_fence',
            connector: 'mtrlte:block/rope_fence_connector',
            particle: 'mtrlte:block/rope_fence'
        },
        elements: elements.map((_, i) => convert(i))
    };
}

/** 奇数档（BER 渲染）用的空模型：没有元素，只留 particle 贴图（破坏粒子正常）。 */
function emptyModel() {
    return {
        credit: 'Empty model for BER-rendered 45° rope_fence states',
        textures: {
            particle: 'mtrlte:block/rope_fence'
        },
        elements: []
    };
}

const write = (dir, name, value) => {
    fs.mkdirSync(dir, { recursive: true });
    fs.writeFileSync(path.join(dir, name), JSON.stringify(value, null, 2) + '\n');
};

write(blockDir, 'rope_fence.json', model());
write(blockDir, 'rope_fence_empty.json', emptyModel());

const variants = {};
for (let r = 0; r < 8; r++) {
    const odd = r % 2 === 1;
    variants['rotation=' + r] = odd
        ? { model: 'mtrlte:block/rope_fence_empty' }
        : { model: 'mtrlte:block/rope_fence', y: r * 45 };
}
write(stateDir, 'rope_fence.json', { variants });
console.log('rope_fence: model with ' + model().elements.length + ' elements, empty model, blockstate 8 variants');
