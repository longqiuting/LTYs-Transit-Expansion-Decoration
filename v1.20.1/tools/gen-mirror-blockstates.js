#!/usr/bin/env node
// 生成 mtrlte:mirror 的 blockstates（6 朝向 × 16 连接 mask = 96 变体）。
//
// 模型 mirror_0..15 是按「朝向 south（正面 +Z、贴片/玻璃在局部 z=0 一侧）」建的：
// bit0=left → 省略局部 x=0..1 边框；bit1=right → 局部 x=15..16；bit2=top → 局部 y=15..16；
// bit3=bottom → 局部 y=0..1。六向朝向复用同一批模型，只改 variant 的 x/y 旋转。
//
// 1.20.1 的 variant 旋转（ModelVariant.Deserializer → ModelRotation.get(x, y)）是
// T = R_y(-y) · R_x(-x)。逐朝向核对 T(局部 +Z 正面) 与 MirrorBlock 的边框方向表：
//   south y=0   : +Z → +Z (south) ；right(+X)=east,  top(+Y)=up
//   west  y=90  : +Z → -X (west)  ；right(+X)=south, top=up
//   north y=180 : +Z → -Z (north) ；right(+X)=west,  top=up
//   east  y=270 : +Z → +X (east)  ；right(+X)=north, top=up
//   up    x=90  : +Z → +Y (up)    ；right(+X)=east,  top(+Y)=-Z (north)
//   down  x=270 : +Z → -Y (down)  ；right(+X)=east,  top(+Y)=+Z (south)
// （与 MirrorBlock.leftOf/rightOf/topOf/bottomOf 保持一致；改这里要同步改那边。）
const fs = require('fs');
const path = require('path');

const FACINGS = [
  { name: 'south', rotation: { y: 0 } },
  { name: 'west', rotation: { y: 90 } },
  { name: 'north', rotation: { y: 180 } },
  { name: 'east', rotation: { y: 270 } },
  { name: 'up', rotation: { x: 90 } },
  { name: 'down', rotation: { x: 270 } },
];

const variants = {};
for (const facing of FACINGS) {
  for (let mask = 0; mask < 16; mask++) {
    const key = `facing=${facing.name},left=${(mask & 1) !== 0},right=${(mask & 2) !== 0},`
      + `top=${(mask & 4) !== 0},bottom=${(mask & 8) !== 0}`;
    variants[key] = {
      model: `mtrlte:block/mirror_${mask}`,
      ...facing.rotation,
    };
  }
}

const out = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'mtrlte', 'blockstates', 'mirror.json');
fs.writeFileSync(out, `${JSON.stringify({ variants }, null, 2)}\n`, 'utf8');
console.log(`wrote ${out}: ${Object.keys(variants).length} variants`);
