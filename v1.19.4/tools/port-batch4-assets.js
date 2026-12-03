#!/usr/bin/env node
// 第四批（PIDS / 售票机 / 饮料机 / 充电宝 / 时钟 / 港铁马赛克与到站灯 / 地区 logo / 贴墙标）
// 的资源搬运：从 ../v1.20.1 的 assets/mtrlte 里按「方块 id → blockstate → 模型 → 贴图」
// 递归解析，只拷真正用得上的文件；lang 按 key 合并（双语），sounds.json 增量合并。
//
// 用法：node v1.19.4/tools/port-batch4-assets.js
'use strict';

const fs = require('fs');
const path = require('path');

const HERE = path.resolve(__dirname, '..');
const SRC = path.resolve(HERE, '..', 'v1.20.1', 'src', 'main', 'resources', 'assets', 'mtrlte');
const DST = path.resolve(HERE, 'src', 'main', 'resources', 'assets', 'mtrlte');
const NS = 'mtrlte';

/** 本批新增的方块 id。 */
const BLOCKS = [
  // 时钟
  'clock',
  // 售票机 / 余额查询机 / 地区机器
  'ticket_machine_xiamen', 'balance_machine_xiamen', 'ticket_machine_mtr', 'fuzhou_ticket_machine',
  // 饮料机 / 充电宝
  'drinks_machine_top', 'drinks_machine_bottom',
  'drinks_machine_double_top', 'drinks_machine_double_bottom',
  'charger_top', 'charger_bottom',
  // PIDS / PSD-LCD
  'pids_xiamen_metro', 'pids_xiamen_brt', 'pids_xiamen_pole', 'psd_lcd_xiamen',
  // 港铁
  'hk_mosaic_tile', 'hk_destination_light', 'hk_destination_light_full',
  // 地区 logo
  'fuzhou_logo', 'shenzhen_logo', 'shenzhen_new_logo',
  'mtr_hk_logo', 'mtr_corp_logo', 'kcr_logo',
  // 贴墙标
  'wall_sign_xiamen', 'wall_sign_jiaomei', 'wall_sign_lte',
  'wall_sign_fuzhou', 'wall_sign_shenzhen', 'wall_sign_shenzhen_new',
  'wall_sign_mtr_hk', 'wall_sign_mtr_corp', 'wall_sign_kcr',
  // 站外标志
  'station_sign_wall_xiamen', 'station_sign_pole_xiamen',
  'station_sign_wall_jiaomei', 'station_sign_pole_jiaomei',
];

/** 只有物品、没有方块模型的条目。 */
const ITEMS = ['power_bank', 'tab_fuzhou', 'tab_shenzhen', 'tab_mtr_hk'];

/** rawmodels 里属于本批的前缀。 */
const RAW_PREFIXES = [
  'balance_machine_', 'charger_', 'drinks_machine_', 'fuzhou_machine_', 'hk_destination_light',
];

const copied = new Set();
const missing = [];
const missingOptional = [];

function src(rel) { return path.join(SRC, rel); }
function dst(rel) { return path.join(DST, rel); }

function copyRaw(rel) {
  if (copied.has(rel)) return true;
  if (!fs.existsSync(src(rel))) {
    missing.push(rel);
    return false;
  }
  fs.mkdirSync(path.dirname(dst(rel)), { recursive: true });
  fs.copyFileSync(src(rel), dst(rel));
  copied.add(rel);
  return true;
}

function readJson(rel) {
  return JSON.parse(fs.readFileSync(src(rel), 'utf8'));
}

/** "mtrlte:block/x" → "block/x"；别的命名空间 → null。 */
function ref(raw) {
  if (typeof raw !== 'string') return null;
  const i = raw.indexOf(':');
  if (i < 0) return null;
  if (raw.slice(0, i) !== NS) return null;
  return raw.slice(i + 1);
}

/** 递归拷一个模型（含父模型 / 贴图 / 元素面贴图 / overrides）。 */
function copyModel(rel, optional) {
  if (copied.has(rel)) return;
  if (!fs.existsSync(src(rel))) {
    if (optional) { missingOptional.push(rel); return; }
    missing.push(rel);
    return;
  }
  copyRaw(rel);
  const json = readJson(rel);
  const parent = ref(json.parent);
  if (parent) copyModel(`models/${parent}.json`);
  for (const v of Object.values(json.textures || {})) {
    const t = ref(v);
    if (!t) continue;
    if (t.endsWith('.png')) copyRaw(`textures/${t.replace(/^textures\//, '')}`);
    else copyRaw(`textures/${t}.png`);
  }
  for (const el of json.elements || []) {
    for (const face of Object.values(el.faces || {})) {
      const t = ref(face && face.texture);
      if (!t) continue;
      if (t.endsWith('.png')) copyRaw(`textures/${t.replace(/^textures\//, '')}`);
      else copyRaw(`textures/${t}.png`);
    }
  }
  for (const o of json.overrides || []) {
    const m = o && o.model ? ref(o.model) : null;
    if (m) copyModel(`models/${m}.json`);
  }
}

function copyBlock(id) {
  copyRaw(`blockstates/${id}.json`);
  if (fs.existsSync(src(`blockstates/${id}.json`))) {
    const bs = readJson(`blockstates/${id}.json`);
    for (const v of Object.values(bs.variants || {})) {
      for (const entry of (Array.isArray(v) ? v : [v])) {
        const m = entry && entry.model ? ref(entry.model) : null;
        if (m) copyModel(`models/${m}.json`);
      }
    }
    for (const arr of Object.values(bs.multipart || {})) {
      const list = Array.isArray(arr) ? arr : [arr];
      for (const part of list) {
        if (part && part.apply) {
          for (const a of (Array.isArray(part.apply) ? part.apply : [part.apply])) {
            const m = a && a.model ? ref(a.model) : null;
            if (m) copyModel(`models/${m}.json`);
          }
        }
      }
    }
  }
  copyModel(`models/item/${id}.json`, true);
}

function copyItem(id) {
  copyModel(`models/item/${id}.json`, true);
}

for (const id of BLOCKS) copyBlock(id);
for (const id of ITEMS) copyItem(id);

// 代码里直接引用的贴图（不走模型）。
for (const t of ['block/white', 'block/flat_white']) {
  copyRaw(`textures/${t}.png`);
}

// PIDS 的广告表 / 标语表 + 广告图（表里写了哪些就拷哪些）。
copyRaw('pids_xiamen_ads.json');
copyRaw('pids_xiamen_ticker.json');
try {
  const ads = readJson('pids_xiamen_ads.json');
  for (const group of Object.values(ads)) {
    if (!group || typeof group !== 'object' || !Array.isArray(group.advertisements)) continue;
    for (const ad of group.advertisements) {
      const p = ad && ref(ad.image);
      if (p) copyRaw(p);
    }
  }
} catch (e) {
  console.log(`广告表解析失败：${e.message}`);
}

// rawmodels：只拷本批用到的。
for (const name of fs.readdirSync(src('rawmodels'))) {
  if (RAW_PREFIXES.some((p) => name.startsWith(p))) copyRaw(`rawmodels/${name}`);
}

// ---------------------------------------------------------------- lang
const EXTRA_PREFIXES = [
  'message.mtrlte.charger.', 'message.mtrlte.drinks_machine.', 'message.mtrlte.ticket_machine.',
  'message.mtrlte.balance_machine', 'message.mtrlte.pids.', 'message.mtrlte.mosaic.',
  'tooltip.mtrlte.power_bank.', 'tooltip.mtrlte.pids.hint',
  'tooltip.mtrlte.jiaomei_logo', 'tooltip.mtrlte.lte_logo',
  'advertisement.', 'ticker.',
];
const EXTRA_KEYS = new Set([
  'itemGroup.mtrlte.fuzhou', 'itemGroup.mtrlte.shenzhen', 'itemGroup.mtrlte.mtr_hk',
]);
const IDS = new Set([...BLOCKS, ...ITEMS]);

function wanted(key, idSet) {
  if (key.startsWith('screen.') || key.includes('.screen.')) return false;
  if (EXTRA_KEYS.has(key)) return true;
  if (EXTRA_PREFIXES.some((p) => key.startsWith(p))) return true;
  // block.mtrlte.<id> / item.mtrlte.<id> / tooltip 里带 id 的
  for (const id of idSet) {
    if (key === `block.mtrlte.${id}` || key === `item.mtrlte.${id}` || key.endsWith(`.${id}`)) return true;
  }
  return false;
}

let langAdded = 0;
for (const lang of ['zh_cn', 'en_us']) {
  const rel = `lang/${lang}.json`;
  const from = readJson(rel);
  const toPath = dst(rel);
  const to = fs.existsSync(toPath) ? JSON.parse(fs.readFileSync(toPath, 'utf8')) : {};
  let added = 0;
  for (const [k, v] of Object.entries(from)) {
    if (!wanted(k, IDS)) continue;
    if (!(k in to)) {
      to[k] = v;
      added++;
    }
  }
  fs.writeFileSync(toPath, `${JSON.stringify(to, null, 2)}\n`);
  console.log(`${rel}: +${added}`);
  langAdded += added;
}

// ---------------------------------------------------------------- sounds.json
const soundsPath = dst('sounds.json');
const sounds = JSON.parse(fs.readFileSync(soundsPath, 'utf8'));
if (!sounds.ticket_processor_entry) {
  sounds.ticket_processor_entry = { sounds: [{ name: 'mtrlte:ticket_processor_entry', pitch: 0.5 }] };
  fs.writeFileSync(soundsPath, `${JSON.stringify(sounds, null, 2)}\n`);
  console.log('sounds.json: +ticket_processor_entry');
}
copyRaw('sounds/ticket_processor_entry.ogg');

// ---------------------------------------------------------------- 汇总
let bytes = 0;
for (const rel of copied) bytes += fs.statSync(dst(rel)).size;
console.log(`\n拷贝 ${copied.size} 个文件 / ${(bytes / 1024).toFixed(0)} KiB；lang 新增 ${langAdded} 条`);
if (missing.length) {
  console.log(`\n✗ 源里缺 ${missing.length} 个文件:`);
  for (const m of missing.slice(0, 40)) console.log('  ' + m);
  process.exit(1);
}
