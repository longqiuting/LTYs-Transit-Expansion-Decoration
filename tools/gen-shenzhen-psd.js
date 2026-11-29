#!/usr/bin/env node
/*
 * 深圳地铁屏蔽门：从「厦门 L1（无后缀）」那一整套模型/方块状态克隆一份 _sz 变体，
 * 并把贴图从 C:/Users/AD/Desktop/素材/深圳地铁屏蔽门 拷进来（文件名加 _sz 后缀）。
 *
 * 为什么用克隆：厦门与深圳的屏蔽门几何/属性/UV 完全一样，差别只有贴图。
 * 所以模型元素一个字节不改，只把 textures 里的 mtrlte:block/<图> 换成 <图>_sz。
 */
'use strict';
const fs = require('fs');
const path = require('path');

const VER = process.argv[2] || 'v1.20.1';
const SRC = process.env.SRC || 'C:/Users/AD/Desktop/素材/深圳地铁屏蔽门';
const RES = path.join(VER, 'src/main/resources/assets/mtrlte');
const MODEL = path.join(RES, 'models/block');
const BLOCKSTATE = path.join(RES, 'blockstates');
const TEX = path.join(RES, 'textures/block');

const SUFFIX = '_sz';

// ---- 1) 贴图
const textures = fs.readdirSync(SRC).filter((f) => f.endsWith('.png'));
for (const f of textures) {
  const to = path.join(TEX, f.replace(/\.png$/, SUFFIX + '.png'));
  fs.copyFileSync(path.join(SRC, f), to);
}
console.log('textures:', textures.length);

// ---- 2) 模型：L1 的 psd_/apg_ 模型各克隆一份 _sz，贴图名加后缀
const baseModels = fs.readdirSync(MODEL)
  .filter((f) => /^(psd|apg)_/.test(f))
  .filter((f) => !/_l[2346]\.json$/.test(f))
  .filter((f) => !f.endsWith(SUFFIX + '.json'));

const exists = (name) => fs.existsSync(path.join(TEX, name + SUFFIX + '.png'));

let cloned = 0;
for (const file of baseModels) {
  const src = JSON.parse(fs.readFileSync(path.join(MODEL, file), 'utf8'));
  const walk = (obj) => {
    if (Array.isArray(obj)) {
      obj.forEach(walk);
      return;
    }
    if (obj && typeof obj === 'object') {
      for (const [k, v] of Object.entries(obj)) {
        if (typeof v === 'string' && v.startsWith('mtrlte:block/')) {
          const name = v.slice('mtrlte:block/'.length);
          if (exists(name)) {
            obj[k] = `mtrlte:block/${name}${SUFFIX}`;
          }
        } else {
          walk(v);
        }
      }
    }
  };
  walk(src);
  fs.writeFileSync(path.join(MODEL, file.replace(/\.json$/, SUFFIX + '.json')),
    JSON.stringify(src, null, 2) + '\n');
  cloned++;
}
console.log('models cloned:', cloned);

// ---- 3) 方块状态：psd_*/apg_* → *_shenzhen，模型名换成 _sz 那份
const blockstates = fs.readdirSync(BLOCKSTATE)
  .filter((f) => /^(psd|apg)_\w*_xiamen\.json$/.test(f))
  .filter((f) => !/_l[2346]/.test(f));

let bsCount = 0;
for (const file of blockstates) {
  const raw = fs.readFileSync(path.join(BLOCKSTATE, file), 'utf8');
  const json = JSON.parse(raw);
  const swap = (apply) => {
    if (!apply || !apply.model) return;
    const m = apply.model.replace('mtrlte:block/', '');
    const withSuffix = m + SUFFIX;
    if (fs.existsSync(path.join(MODEL, withSuffix + '.json'))) {
      apply.model = `mtrlte:block/${withSuffix}`;
    }
  };
  if (json.variants) {
    Object.values(json.variants).forEach((v) => (Array.isArray(v) ? v.forEach(swap) : swap(v)));
  }
  if (json.multipart) {
    json.multipart.forEach((part) => swap(part.apply));
  }
  const out = file.replace(/_xiamen\.json$/, '_shenzhen.json');
  fs.writeFileSync(path.join(BLOCKSTATE, out), JSON.stringify(json, null, 2) + '\n');
  bsCount++;
}
console.log('blockstates:', bsCount);
