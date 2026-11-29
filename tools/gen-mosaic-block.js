#!/usr/bin/env node
/**
 * 港铁彩虹马赛克瓷砖 —— 生成「每块小瓷砖单独染色」用的方块模型。
 *
 * <h2>为什么模型要拆成 384 个 element</h2>
 * 原版的 {@code tintindex} 是<b>按面</b>生效的：一个 face 只能有一个颜色。要让 6 个面 × 8×8
 * = 384 块小瓷砖各自染色，就只能一块瓷砖一个 element、每个 element 只留朝外的那一个面，
 * 并给这个面一个唯一的 tintindex。
 *
 * <h2>为什么不在 JSON 里写 uv</h2>
 * 不写 uv 时，原版会按 element 的位置自动推导 UV（乘 texture_size）—— 每块瓷砖正好落在
 * 贴图里自己那一小块上，还不用担心六个面各自的 UV 朝向写反。贴图 32×32、每块瓷砖 4×4 像素，
 * 所以格子在模型空间是 2×2。
 *
 * 用法：
 *   node tools/gen-mosaic-block.js [--texture <png>] [--name hk_mosaic_tile] [--grid 8]
 */
'use strict';

const fs = require('fs');
const path = require('path');

const args = process.argv.slice(2);
function argValue(flag, fallback) {
  const index = args.indexOf(flag);
  return index >= 0 && index + 1 < args.length ? args[index + 1] : fallback;
}

const ROOT = path.resolve(__dirname, '..');
const OUT = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte');
const NAME = argValue('--name', 'hk_mosaic_tile');
const GRID = Number(argValue('--grid', '8'));
const SRC = argValue('--texture', 'C:/Users/AD/Desktop/素材/港铁彩虹马赛克瓷砖/mosaic_tile.png');

const CELL = 16 / GRID;           // 每块瓷砖在模型空间里的边长（8 → 2）
const THICK = 0.01;               // 薄片厚度：0 厚 element 烘不出面

/** 六个面各自的一组 element：只在朝外的那一面留一个 face。 */
const FACES = ['north', 'south', 'east', 'west', 'up', 'down'];

/** 每块瓷砖在贴图里占的 UV 区间（贴图 16 单位制，8 格 → 每格 2 单位）。 */
function slice(face, col, row) {
  const u0 = col * CELL;
  const v0 = row * CELL;
  switch (face) {
    case 'north': return [16 - u0 - CELL, 16 - v0 - CELL, 16 - u0, 16 - v0];
    case 'south': return [u0, 16 - v0 - CELL, u0 + CELL, 16 - v0];
    case 'east':  return [u0, 16 - v0 - CELL, u0 + CELL, 16 - v0];
    case 'west':  return [16 - u0 - CELL, 16 - v0 - CELL, 16 - u0, 16 - v0];
    case 'down':  return [u0, 16 - v0 - CELL, u0 + CELL, 16 - v0];
    default:      return [u0, v0, u0 + CELL, v0 + CELL]; // up：行 0 在远侧
  }
}

/** 生成一个瓷砖薄片（uv 显式给出，不依赖自动推导）。 */
function tile(face, index, col, row, x0, y0, z0, x1, y1, z1) {
  return {
    from: [x0, y0, z0],
    to: [x1, y1, z1],
    faces: { [face]: { uv: slice(face, col, row), texture: '#all', tintindex: index } },
  };
}

function buildElements() {
  const elements = [];
  let tint = 0;
  for (const face of FACES) {
    for (let row = 0; row < GRID; row++) {
      for (let col = 0; col < GRID; col++) {
        const a = col * CELL;
        const b = row * CELL;
        let element;
        switch (face) {
          case 'north': // z = 0 那一面（朝 -Z 外）
            element = tile(face, tint, col, row, a, b, 0, a + CELL, b + CELL, THICK);
            break;
          case 'south': // z = 16
            element = tile(face, tint, col, row, a, b, 16 - THICK, a + CELL, b + CELL, 16);
            break;
          case 'west': // x = 0
            element = tile(face, tint, col, row, 0, b, a, THICK, b + CELL, a + CELL);
            break;
          case 'east': // x = 16
            element = tile(face, tint, col, row, 16 - THICK, b, a, 16, b + CELL, a + CELL);
            break;
          case 'down': // y = 0
            element = tile(face, tint, col, row, a, 0, b, a + CELL, THICK, b + CELL);
            break;
          default: // up, y = 16
            element = tile(face, tint, col, row, a, 16 - THICK, b, a + CELL, 16, b + CELL);
            break;
        }
        elements.push(element);
        tint++;
      }
    }
  }
  return elements;
}

const model = {
  textures: { all: `mtrlte:block/${NAME}`, particle: `mtrlte:block/${NAME}` },
  elements: buildElements(),
};

fs.mkdirSync(path.join(OUT, 'models/block'), { recursive: true });
fs.mkdirSync(path.join(OUT, 'blockstates'), { recursive: true });
fs.mkdirSync(path.join(OUT, 'models/item'), { recursive: true });
fs.mkdirSync(path.join(OUT, 'textures/block'), { recursive: true });

fs.writeFileSync(path.join(OUT, `models/block/${NAME}.json`), JSON.stringify(model, null, 2) + '\n');
fs.writeFileSync(path.join(OUT, `blockstates/${NAME}.json`),
  JSON.stringify({ variants: { '': { model: `mtrlte:block/${NAME}` } } }, null, 2) + '\n');
// 物品栏：3D 立方体 + 动态炫彩贴图（icon3d 由 tools/gen-mosaic-item.js 生成）
fs.writeFileSync(path.join(OUT, `models/item/${NAME}.json`), JSON.stringify({
  parent: `mtrlte:item/${NAME}_icon3d`,
  display: {
    gui: { rotation: [30, 225, 0], translation: [0, 0, 0], scale: [0.625, 0.625, 0.625] },
    ground: { rotation: [0, 0, 0], translation: [0, 3, 0], scale: [0.25, 0.25, 0.25] },
    fixed: { rotation: [0, 0, 0], translation: [0, 0, 0], scale: [0.5, 0.5, 0.5] },
    thirdperson_righthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [0.375, 0.375, 0.375] },
    thirdperson_lefthand: { rotation: [75, 45, 0], translation: [0, 2.5, 0], scale: [0.375, 0.375, 0.375] },
    firstperson_righthand: { rotation: [0, 45, 0], translation: [0, 0, 0], scale: [0.4, 0.4, 0.4] },
    firstperson_lefthand: { rotation: [0, 45, 0], translation: [0, 0, 0], scale: [0.4, 0.4, 0.4] },
  },
}, null, 2) + '\n');

if (fs.existsSync(SRC)) {
  fs.copyFileSync(SRC, path.join(OUT, `textures/block/${NAME}.png`));
}

console.log(`[mosaic] ${NAME}: ${model.elements.length} elements, grid ${GRID}x${GRID}, cell ${CELL}`);
console.log(`[mosaic] tintindex 总数 = ${GRID * GRID * 6}（每面 ${GRID * GRID}）`);
