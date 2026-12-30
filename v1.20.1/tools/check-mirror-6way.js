#!/usr/bin/env node
// 离线自检：mtrlte:mirror 六向朝向 + 连接判据（不启动游戏、不 gradle build）。
//   1) blockstates/mirror.json：96 个变体齐全，variant 的 x/y 旋转（1.20.1: R_y(-y)·R_x(-x)）
//      把模型局部 +Z（正面）转到 FACING，并把局部 ±X/±Y 边框转到 MirrorBlock 的 left/right/top/bottom 表；
//   2) 形状：模型薄片（局部 z∈[0,1/16]）经同一旋转后 = MirrorBlock 的六向 VoxelShape；
//   3) 连接：遍历 6 朝向 × 4 边 × 周围 26 格邻居 × 6 朝向，用「1/16 薄片盒子的整边面接触」做几何基准，
//      与 MirrorBlock.connects 的判据逐项比对（必须完全一致，不能误连/漏连）。
const fs = require('fs');
const path = require('path');

const T16 = 1 / 16;
const EPS = 1e-9;

// 方向向量（MC: north=-Z, south=+Z, west=-X, east=+X, up=+Y, down=-Y）
const DIR = {
  west: [-1, 0, 0], east: [1, 0, 0],
  down: [0, -1, 0], up: [0, 1, 0],
  north: [0, 0, -1], south: [0, 0, 1],
};
const OPP = { west: 'east', east: 'west', down: 'up', up: 'down', north: 'south', south: 'north' };
const AXIS = { west: 0, east: 0, down: 1, up: 1, north: 2, south: 2 };
const NAMES = ['west', 'east', 'down', 'up', 'north', 'south'];
const SIGN = { west: -1, east: 1, down: -1, up: 1, north: -1, south: 1 };

// MirrorBlock.java 的边框方向表（改 Java 记得同步改这里，下面会和旋转数学对账）
const TABLE = {
  south: { left: 'west', right: 'east', top: 'up', bottom: 'down' },
  west: { left: 'north', right: 'south', top: 'up', bottom: 'down' },
  north: { left: 'east', right: 'west', top: 'up', bottom: 'down' },
  east: { left: 'south', right: 'north', top: 'up', bottom: 'down' },
  up: { left: 'west', right: 'east', top: 'north', bottom: 'south' },
  down: { left: 'west', right: 'east', top: 'south', bottom: 'north' },
};
// blockstates/mirror.json 的旋转表
const ROT = {
  south: { y: 0 }, west: { y: 90 }, north: { y: 180 }, east: { y: 270 },
  up: { x: 90 }, down: { x: 270 },
};
// MirrorBlock.java 的 VoxelShape 表（16 像素制）
const SHAPES = {
  south: { z: [0, 1] }, north: { z: [15, 16] },
  west: { x: [15, 16] }, east: { x: [0, 1] },
  up: { y: [0, 1] }, down: { y: [15, 16] },
};

// ---- 旋转：T = R_y(-y) · R_x(-x)（ModelRotation: quaternionf.rotateYXZ(-y, -x, 0)）----
function rotate(xDeg, yDeg, v) {
  let [x, y, z] = v;
  const rx = (-xDeg * Math.PI) / 180;
  let y1 = y * Math.cos(rx) - z * Math.sin(rx);
  let z1 = y * Math.sin(rx) + z * Math.cos(rx);
  y = y1; z = z1;
  const ry = (-yDeg * Math.PI) / 180;
  const x2 = x * Math.cos(ry) + z * Math.sin(ry);
  const z2 = -x * Math.sin(ry) + z * Math.cos(ry);
  return [x2, y, z2];
}
function dirOfVec(v) {
  for (const n of NAMES) {
    const d = DIR[n];
    if (Math.abs(v[0] - d[0]) < EPS && Math.abs(v[1] - d[1]) < EPS && Math.abs(v[2] - d[2]) < EPS) return n;
  }
  throw new Error('not an axis dir: ' + v);
}
function dirVec(n) { return DIR[n].slice(); }
function add(a, b) { return [a[0] + b[0], a[1] + b[1], a[2] + b[2]]; }
function dot(a, b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

// 把整数像素坐标盒 [x0,x1]×[y0,y1]×[z0,z1]（0..16）按 T 绕方块中心旋转，返回旋转后的像素盒
function rotateBoxPixels(xDeg, yDeg, box) {
  const lo = [Infinity, Infinity, Infinity];
  const hi = [-Infinity, -Infinity, -Infinity];
  for (const x of [box.x[0], box.x[1]]) {
    for (const y of [box.y[0], box.y[1]]) {
      for (const z of [box.z[0], box.z[1]]) {
        const v = [x / 16 - 0.5, y / 16 - 0.5, z / 16 - 0.5];
        const r = rotate(xDeg, yDeg, v);
        for (let a = 0; a < 3; a++) {
          const p = (r[a] + 0.5) * 16;
          lo[a] = Math.min(lo[a], p);
          hi[a] = Math.max(hi[a], p);
        }
      }
    }
  }
  return { x: [lo[0], hi[0]], y: [lo[1], hi[1]], z: [lo[2], hi[2]] };
}

// 方块局部像素盒到「相对本格原点」的 0..1 格坐标盒
function boxOfFacing(facing) {
  // 模型基态（south）：薄片在局部 z∈[0,1] 像素
  return rotateBoxPixels(ROT[facing].x || 0, ROT[facing].y || 0,
    { x: [0, 16], y: [0, 16], z: [0, 1] });
}

// 朝向 facing 的方块在局部坐标（0..1）的薄片盒
function slab(facing) {
  const b = boxOfFacing(facing);
  return { x: [b.x[0] / 16, b.x[1] / 16], y: [b.y[0] / 16, b.y[1] / 16], z: [b.z[0] / 16, b.z[1] / 16] };
}

// 邻居格偏移（整数格）对应的盒子平移
function shiftedBox(box, off) {
  return {
    x: [box.x[0] + off[0], box.x[1] + off[0]],
    y: [box.y[0] + off[1], box.y[1] + off[1]],
    z: [box.z[0] + off[2], box.z[1] + off[2]],
  };
}

// 两个闭盒的接触：返回 {touching, zeroAxes, posAxes, overlaps}
function contact(a, b) {
  const overlaps = [0, 1, 2].map((ax) => {
    const key = ['x', 'y', 'z'][ax];
    return Math.min(a[key][1], b[key][1]) - Math.max(a[key][0], b[key][0]);
  });
  const zeroAxes = [];
  const posAxes = [];
  for (let i = 0; i < 3; i++) {
    if (overlaps[i] < -EPS) return { touching: false };
    if (Math.abs(overlaps[i]) <= EPS) zeroAxes.push(i);
    else posAxes.push(i);
  }
  return { touching: zeroAxes.length === 1 && posAxes.length === 2, zeroAxes, posAxes, overlaps };
}

// 几何基准：本块 facing 的薄片在边框方向 e 上的「边框条」= 薄片靠 e 面的 1/16 条
function borderBar(facing, e) {
  const s = slab(facing);
  const ax = AXIS[e];
  const key = ['x', 'y', 'z'][ax];
  const bar = { x: s.x.slice(), y: s.y.slice(), z: s.z.slice() };
  if (SIGN[e] > 0) { bar[key][0] = 1 - T16; bar[key][1] = 1; }
  else { bar[key][0] = 0; bar[key][1] = T16; }
  return bar;
}

// 几何基准：facing 方块在 e 边是否与周围某个镜子相连
// （边框条与邻格薄片有整边面接触：一个轴零重叠，另一轴重叠恰为 1 格 = 整条边）
function geometricConnected(facing, e, neighborOff, neighborFacing) {
  // 背靠背（邻块朝 -facing、和本块平行反向贴住整面）是两个方向各自的镜面，不是转角。
  if (neighborFacing === OPP[facing]) return false;
  const bar = borderBar(facing, e);
  const nb = shiftedBox(slab(neighborFacing), neighborOff);
  const c = contact(bar, nb);
  if (!c.touching) return false;
  return c.posAxes.some((ax) => Math.abs(c.overlaps[ax] - 1) < 1e-6);
}

// MirrorBlock.connects 的镜像实现
function ruleConnected(facing, e, neighborOff, neighborFacing) {
  const ev = dirVec(e);
  const fv = dirVec(facing);
  if (neighborOff[0] === ev[0] && neighborOff[1] === ev[1] && neighborOff[2] === ev[2]) {
    if (neighborFacing === facing || neighborFacing === e) return true;
  }
  const back = dirVec(OPP[facing]);
  if (neighborOff[0] === back[0] && neighborOff[1] === back[1] && neighborOff[2] === back[2]) {
    if (neighborFacing === OPP[e]) return true;
  }
  return false;
}

let failures = 0;
function check(cond, msg) {
  if (!cond) { failures++; console.log('FAIL:', msg); }
}

// ---- 1) 旋转 / 边框方向表 / 形状 ----
for (const f of NAMES) {
  const r = ROT[f];
  const x = r.x || 0;
  const y = r.y || 0;
  const front = dirOfVec(rotate(x, y, [0, 0, 1]));
  check(front === f, `rotation ${f}: +Z -> ${front}`);
  const left = dirOfVec(rotate(x, y, [-1, 0, 0]));
  const right = dirOfVec(rotate(x, y, [1, 0, 0]));
  const top = dirOfVec(rotate(x, y, [0, 1, 0]));
  const bottom = dirOfVec(rotate(x, y, [0, -1, 0]));
  const t = TABLE[f];
  check(left === t.left, `${f}.left: table ${t.left} vs rotation ${left}`);
  check(right === t.right, `${f}.right: table ${t.right} vs rotation ${right}`);
  check(top === t.top, `${f}.top: table ${t.top} vs rotation ${top}`);
  check(bottom === t.bottom, `${f}.bottom: table ${t.bottom} vs rotation ${bottom}`);
  // 四条边框方向两两垂直且都在镜面内
  check(dot(dirVec(f), dirVec(t.left)) === 0 && dot(dirVec(f), dirVec(t.top)) === 0, `${f}: border dirs not in plane`);
  check(dot(dirVec(t.left), dirVec(t.top)) === 0, `${f}: left/top not perpendicular`);
  // 形状
  const box = boxOfFacing(f);
  const sh = SHAPES[f];
  for (const key of ['x', 'y', 'z']) {
    const want = sh[key] || [0, 16];
    check(Math.abs(box[key][0] - want[0]) < 1e-6 && Math.abs(box[key][1] - want[1]) < 1e-6,
      `${f} shape ${key}: got [${box[key]}] want [${want}]`);
  }
}

// ---- 2) blockstates ----
const bsPath = path.join(__dirname, '..', 'src', 'main', 'resources', 'assets', 'mtrlte', 'blockstates', 'mirror.json');
const bs = JSON.parse(fs.readFileSync(bsPath, 'utf8')).variants;
check(Object.keys(bs).length === 96, `blockstates variants = ${Object.keys(bs).length}, want 96`);
for (const f of NAMES) {
  for (let m = 0; m < 16; m++) {
    const key = `facing=${f},left=${!!(m & 1)},right=${!!(m & 2)},top=${!!(m & 4)},bottom=${!!(m & 8)}`;
    const v = bs[key];
    check(!!v, `missing variant ${key}`);
    if (!v) continue;
    check(v.model === `mtrlte:block/mirror_${m}`, `${key} model ${v.model}`);
    check((v.x || 0) === (ROT[f].x || 0) && (v.y || 0) === (ROT[f].y || 0),
      `${key} rotation x=${v.x || 0},y=${v.y || 0}`);
  }
}

// ---- 3) 连接判据 vs 几何 ----
const NEIGHBORS = [];
for (let dx = -1; dx <= 1; dx++)
  for (let dy = -1; dy <= 1; dy++)
    for (let dz = -1; dz <= 1; dz++)
      if (dx || dy || dz) NEIGHBORS.push([dx, dy, dz]);

let geometricHits = 0;
let ruleHits = 0;
for (const f of NAMES) {
  for (const borderName of ['left', 'right', 'top', 'bottom']) {
    const e = TABLE[f][borderName];
    for (const off of NEIGHBORS) {
      for (const g of NAMES) {
        const geo = geometricConnected(f, e, off, g);
        const rule = ruleConnected(f, e, off, g);
        if (geo) geometricHits++;
        if (rule) ruleHits++;
        if (geo !== rule) {
          failures++;
          console.log(`FAIL conn f=${f} ${borderName}(${e}) off=[${off}] g=${g}: geo=${geo} rule=${rule}`);
        }
      }
    }
  }
}

console.log(`checked 6 facings x 4 borders x 26 offsets x 6 facings; geometricHits=${geometricHits} ruleHits=${ruleHits}; failures=${failures}`);
if (failures > 0) process.exit(1);
console.log('mirror 6-way + corner connection check: OK');
