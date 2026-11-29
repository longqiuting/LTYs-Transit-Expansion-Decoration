#!/usr/bin/env node
/**
 * 马赛克瓷砖的物品栏图标：MTR4 那种「动态炫彩」效果。
 *
 * 做法：16 帧竖排动画贴图（每帧 16×16），每帧的整体色相往前推一格，格子里按 8×8 马赛克
 * 再给一点随机明暗 —— 放在物品栏里就是缓慢流动的彩虹马赛克。
 *
 * 输出：
 *   assets/mtrlte/textures/item/hk_mosaic_tile_icon.png        （16×256，16 帧）
 *   assets/mtrlte/textures/item/hk_mosaic_tile_icon.png.mcmeta （frametime 4）
 */
'use strict';

const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const ROOT = path.resolve(__dirname, '..');
const OUT = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte');
const FRAMES = 16;
const SIZE = 16;
const GRID = 8;

/** HSB → RGB。 */
function hsb(h, s, b) {
  const i = Math.floor(h * 6);
  const f = h * 6 - i;
  const p = b * (1 - s);
  const q = b * (1 - f * s);
  const t = b * (1 - (1 - f) * s);
  const rgb = [[b, t, p], [q, b, p], [p, b, t], [p, q, b], [t, p, b], [b, p, q]][i % 6];
  return rgb.map((v) => Math.max(0, Math.min(255, Math.round(v * 255))));
}

/** 简易 PNG 编码（RGBA8）。 */
function encodePng(width, height, pixels) {
  const raw = Buffer.alloc(height * (width * 4 + 1));
  for (let y = 0; y < height; y++) {
    raw[y * (width * 4 + 1)] = 0;
    pixels.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  const idat = zlib.deflateSync(raw);
  const chunks = [];
  const table = [];
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[n] = c >>> 0;
  }
  function chunk(type, data) {
    const len = Buffer.alloc(4);
    len.writeUInt32BE(data.length);
    const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    let crc = 0xffffffff;
    for (const byte of body) {
      crc = table[(crc ^ byte) & 0xff] ^ (crc >>> 8);
    }
    const crcBuf = Buffer.alloc(4);
    crcBuf.writeUInt32BE((crc ^ 0xffffffff) >>> 0);
    chunks.push(Buffer.concat([len, body, crcBuf]));
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  chunk('IHDR', ihdr);
  chunk('IDAT', idat);
  chunk('IEND', Buffer.alloc(0));
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), ...chunks]);
}

const pixels = Buffer.alloc(SIZE * FRAMES * SIZE * 4);
const cellPx = SIZE / GRID;
for (let frame = 0; frame < FRAMES; frame++) {
  for (let gy = 0; gy < GRID; gy++) {
    for (let gx = 0; gx < GRID; gx++) {
      // 每格的色相 = 整体进度 + 棋盘对角偏移，明暗随机（固定种子：每格稳定）
      const hue = (frame / FRAMES + (gx + gy) / (GRID * 4)) % 1;
      const bright = 0.78 + 0.22 * (((gx * 7 + gy * 13) % 5) / 4);
      const [r, g, b] = hsb(hue, 0.72, bright);
      for (let py = 0; py < cellPx; py++) {
        for (let px = 0; px < cellPx; px++) {
          const x = gx * cellPx + px;
          const y = frame * SIZE + gy * cellPx + py;
          // 每格左上留一条 1px 深缝，和方块贴图观感一致
          const grout = px === 0 || py === 0;
          const i = (y * SIZE + x) * 4;
          pixels[i] = grout ? Math.round(r * 0.55) : r;
          pixels[i + 1] = grout ? Math.round(g * 0.55) : g;
          pixels[i + 2] = grout ? Math.round(b * 0.55) : b;
          pixels[i + 3] = 255;
        }
      }
    }
  }
}

fs.mkdirSync(path.join(OUT, 'textures/item'), { recursive: true });
fs.mkdirSync(path.join(OUT, 'models/item'), { recursive: true });
fs.writeFileSync(path.join(OUT, 'textures/item/hk_mosaic_tile_icon.png'),
  encodePng(SIZE, SIZE * FRAMES, pixels));
fs.writeFileSync(path.join(OUT, 'textures/item/hk_mosaic_tile_icon.png.mcmeta'),
  JSON.stringify({ animation: { frametime: 4, interpolate: true } }, null, 2) + '\n');
fs.writeFileSync(path.join(OUT, 'models/item/hk_mosaic_tile_icon.json'),
  JSON.stringify({ parent: 'minecraft:item/generated', textures: { layer0: 'mtrlte:item/hk_mosaic_tile_icon' } }, null, 2) + '\n');

console.log(`[mosaic] icon: ${SIZE}x${SIZE * FRAMES}, ${FRAMES} frames, frametime 4`);
