// 生成「厦门地铁资料取阅栏」(mtrlte:information_access) 的资源文件：
//   rawmodels/（原样两半 + 按贴图拆开的渲染用子模型）、贴图、blockstate、物品模型、空战利品表。
// 用法：node tools/gen-information-access.js ["<素材目录>"] ["<resources 目录>"]
//
// 这一版的三条硬规则（改素材后重跑即可，不要手改产物）：
//   ① 素材的 top / bottom 模型各自同时用了 2~3 张贴图（#0 hall_seat、#1 厦门地铁→amtr、
//      #2 information、#3 book），而 RawModelJson 一份网格只认「textures 里第一个非 particle
//      的贴图」。所以按「一个元素实际用哪张脸贴图」把元素拆成几份子模型
//      （information_access_{top,bottom}_{seat,info,amtr,book}.json），每份只留一张贴图，
//      脸贴图统一改写为 #0；这样渲染器按 HALF 各画 2~3 份网格，不改 RawModelJson。
//   ② 「厦门地铁」这张贴图在素材里就叫这个名字（bottom 的 #1），落到资源里改成 ASCII 的
//      amtr（素材文件 amtr.png），在子模型的 textures 里映射 "0": "amtr"。
//   ③ 书页贴图 book.png 不是正方形（2033×3333），素材把整张图写成 uv [0,0,16,32]（u/v 都按
//      贴图宽度归一化）；RawModelJson 按 u/16、v/16 归一化，v 会到 2.0 绕一圈重复采样。
//      所以 book 子模型的 v 统一乘 0.5（32 → 16 = 整张贴图高度），和 Blockbench 里看到的一样。
const fs = require('fs');
const path = require('path');

const argv = process.argv.slice(2).filter((a) => !a.startsWith('--'));
const SRC = argv[0] || path.join(require('os').homedir(),'Desktop','素材','厦门地铁资料取阅栏');
const RES = argv[1] || path.join(__dirname, '..', 'src', 'main', 'resources');

const NS = 'mtrlte';
const ID = 'information_access';
const A = path.join(RES, 'assets', NS);
const D = path.join(RES, 'data', NS);

function writeJson(p, obj) {
  fs.mkdirSync(path.dirname(p), { recursive: true });
  fs.writeFileSync(p, JSON.stringify(obj, null, 2) + '\n', 'utf8');
}

function readJson(p) {
  return JSON.parse(fs.readFileSync(p, 'utf8'));
}

// 每半模型按脸贴图拆成哪几份子模型。
const HALVES = {
  top: {
    file: 'information_access_top.json',
    parts: [
      { key: '#0', suffix: 'seat', texture: 'hall_seat' },
      { key: '#2', suffix: 'info', texture: 'information' },
      { key: '#3', suffix: 'book', texture: 'book', vScale: 0.5 },
    ],
  },
  bottom: {
    file: 'information_access_bottom.json',
    parts: [
      { key: '#0', suffix: 'seat', texture: 'hall_seat' },
      { key: '#1', suffix: 'amtr', texture: 'amtr' },
      { key: '#3', suffix: 'book', texture: 'book', vScale: 0.5 },
    ],
  },
};

const SOURCES = {};
for (const [half, def] of Object.entries(HALVES)) {
  const model = readJson(path.join(SRC, def.file));
  SOURCES[half] = model;

  // 保留 Blockbench 几何，碰撞模型也使用包内的贴图名。
  // 方块的碰撞包围盒就是拿 RawModelJson.bounds 读它算的（渲染不直接画这份）。
  const originalOut = path.join(A, 'rawmodels', `${ID}_${half}.json`);
  fs.mkdirSync(path.dirname(originalOut), { recursive: true });
  for (const [key, value] of Object.entries(model.textures)) {
    if (value === '厦门地铁') model.textures[key] = 'amtr';
  }
  fs.writeFileSync(originalOut, JSON.stringify(model, null, '\t') + '\n', 'utf8');
  console.log(`rawmodel ${ID}_${half}.json  ${model.elements.length} elements (原始几何，算包围盒用)`);

  const seen = new Set();
  for (const part of def.parts) {
    const elements = [];
    for (const el of model.elements) {
      const textures = new Set(Object.values(el.faces || {}).map((face) => face.texture));
      if (!textures.has(part.key)) {
        continue;
      }
      if (textures.size !== 1) {
        throw new Error(`${def.file}: 元素同时用了多张贴图 ${[...textures]}，需要按面拆`);
      }
      const copy = JSON.parse(JSON.stringify(el));
      for (const face of Object.values(copy.faces)) {
        face.texture = '#0';
        if (part.vScale && Array.isArray(face.uv)) {
          face.uv = [face.uv[0], face.uv[1] * part.vScale, face.uv[2], face.uv[3] * part.vScale];
        }
      }
      elements.push(copy);
      seen.add(part.key);
    }
    if (elements.length === 0) {
      continue;
    }
    const out = { textures: { 0: part.texture }, elements };
    const outName = `${ID}_${half}_${part.suffix}.json`;
    writeJson(path.join(A, 'rawmodels', outName), out);
    console.log(`rawmodel ${outName}  ${elements.length} elements (texture ${part.texture}${part.vScale ? `, v×${part.vScale}` : ''})`);
  }
  for (const key of new Set(model.elements.flatMap((el) => Object.values(el.faces || {}).map((f) => f.texture)))) {
    if (!seen.has(key)) {
      console.log(`  (贴图 ${key} 只出现在零面积/粒子面，已忽略)`);
    }
  }
}

// ---------------------------------------------------------------- 贴图
for (const file of ['hall_seat.png', 'information.png', 'book.png', 'amtr.png']) {
  const out = path.join(A, 'textures', 'block', file);
  fs.mkdirSync(path.dirname(out), { recursive: true });
  fs.copyFileSync(path.join(SRC, file), out);
  console.log(`texture textures/block/${file}`);
}

// ---------------------------------------------------------------- blockstate（几何走 BER；变体只提供破坏粒子贴图）
// 照售票机的做法：blockstate 指一个只声明 textures.particle、没有 elements 的小模型，
// 世界里什么都看不到（几何全由 BER 画），但挖掉时飞出来的碎屑用的是我们的贴图而不是紫黑块。
writeJson(path.join(A, 'models', 'block', `${ID}_particle.json`), {
  textures: { particle: `${NS}:block/information` },
});
const variants = {};
for (const facing of ['north', 'east', 'south', 'west']) {
  for (const half of ['lower', 'upper']) {
    variants[`facing=${facing},half=${half}`] = { model: `${NS}:block/${ID}_particle` };
  }
}
writeJson(path.join(A, 'blockstates', `${ID}.json`), { variants });

// ---------------------------------------------------------------- 物品模型（整机 3D 图标）
// 模型里大量元素的角度是 -32°（原版模型格式只允许 ±22.5 / ±45），所以物品用
// builtin/entity + InformationAccessItemRenderer 在运行时画 rawmodel 的下半 + 上半（y+1 格），
// 这里只提供显示变换（与两格高的售票机同一套 display）。
const display = readJson(path.join(A, 'models', 'item', 'ticket_machine_xiamen.json')).display;
writeJson(path.join(A, 'models', 'item', `${ID}.json`), {
  parent: 'builtin/entity',
  textures: { particle: `${NS}:block/hall_seat` },
  display,
});
console.log(`item model item/${ID}.json (builtin/entity + display)`);

// ---------------------------------------------------------------- 战利品表（空池：拆半由 onBreak 手动掉整机）
writeJson(path.join(D, 'loot_tables', 'blocks', `${ID}.json`), {
  type: 'minecraft:block',
  pools: [],
});
console.log(`loot table loot_tables/blocks/${ID}.json (pools: [])`);
