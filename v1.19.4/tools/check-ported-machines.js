#!/usr/bin/env node
// 第四批（PIDS / 售票机 / 饮料机 / 充电宝 / 时钟 / 港铁马赛克与到站灯 / 地区 logo / 贴墙标）
// 的 jar 自查。
//
// 用法：node tools/check-ported-machines.js [jar 路径]
//   1. class 一个不少（新包的注册 / 渲染 / 网络 / 复制属性）
//   2. 每个新方块都有 blockstate，blockstate 里点到名的模型都在，父模型与贴图逐层解析
//   3. 有物品的方块必须有物品模型（顶层饮料机没有物品，只有下半有）
//   4. lang 里新方块的 key 中英各一份
//   5. rawmodels / 广告表 / 贴图 这类「代码直接读」的资源在 jar 里
'use strict';

const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');

const root = path.resolve(__dirname, '..');

function findJar() {
  const dir = path.join(root, 'build', 'libs');
  const jars = fs.readdirSync(dir).filter((f) => f.endsWith('.jar') && !f.includes('sources'));
  if (!jars.length) throw new Error('build/libs 里没有 jar');
  return path.join(dir, jars[0]);
}

const jar = process.argv[2] ? path.resolve(process.argv[2]) : findJar();
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'lted-jar4-'));
execFileSync('unzip', ['-qq', '-o', jar, '-d', out], { stdio: 'inherit' });

const ASSETS = 'assets/mtrlte';
const PACKAGE = 'dev/js/mtrheadlight';
const problems = [];
const notes = [];

function must(rel, why) {
  if (!fs.existsSync(path.join(out, rel))) {
    problems.push(`缺文件: ${rel}${why ? ` (${why})` : ''}`);
    return false;
  }
  return true;
}

// ---------------------------------------------------------------- 1. class
const classes = [
  // 注册 / 服务端
  'Lted1194.class',
  'TabIcons.class',
  'bind/PidsStationResolver.class',
  'bind/PidsStationIndex.class',
  'bind/MtrTiles.class',
  'bind/MtrBalance.class',
  'rawmodel/RawModelJson.class',
  'clock/ClockBlock.class', 'clock/ClockBlockEntity.class', 'clock/ClockObjects.class',
  'clock/ClockClient.class', 'clock/ClockRenderer.class', 'clock/ClockNet.class',
  'clock/ClockGlobalNet.class', 'clock/ClockConfig.class',
  'machine/MachineConfig.class', 'machine/MachineConfigNet.class', 'machine/MachineConfigurable.class',
  'region/RegionalTabs.class', 'region/RegionalLogos.class', 'region/RegionalLogosClient.class',
  'region/RegionalMachines.class', 'region/MtrTicketMachineBlock.class',
  'region/fuzhou/FuzhouMachines.class', 'region/fuzhou/FuzhouMachineBlock.class',
  'region/fuzhou/FuzhouMachineCopy.class', 'region/fuzhou/FuzhouMachineRenderer.class',
  'region/hk/HkMosaicTiles.class', 'region/hk/MosaicTileBlock.class', 'region/hk/MosaicNet.class',
  'region/hk/MosaicClient.class', 'region/hk/MosaicClipboard.class',
  'region/hk/HkDestinationLights.class', 'region/hk/HkDestinationLightRenderer.class',
  'region/hk/DestinationColors.class',
  'xiamen/pids/PidsXiamenObjects.class', 'xiamen/pids/PidsXiamenBlock.class',
  'xiamen/pids/PidsXiamenBlockEntity.class', 'xiamen/pids/PidsXiamenRenderer.class',
  'xiamen/pids/PidsXiamenClient.class', 'xiamen/pids/PidsCopy.class',
  'xiamen/pids/PsdLcdObjects.class', 'xiamen/pids/PsdLcdBlock.class',
  'xiamen/pids/PsdLcdPainter.class', 'xiamen/pids/PsdLcdTextures.class',
  'xiamen/pids/PidsXiamenConsist.class', 'xiamen/pids/PidsXiamenTicker.class',
  'xiamen/machine/XiamenMachines.class', 'xiamen/machine/XiamenMachineBlock.class',
  'xiamen/machine/XiamenTicketMachineBlock.class', 'xiamen/machine/XiamenBalanceMachineBlock.class',
  'xiamen/machine/XiamenBalanceMachineRenderer.class',
  'xiamen/drinks/DrinksMachineObjects.class', 'xiamen/drinks/DrinksMachineBlock.class',
  'xiamen/drinks/DrinksMachineRenderer.class',
  'xiamen/charger/ChargerObjects.class', 'xiamen/charger/ChargerBlock.class',
  'xiamen/charger/PowerBankItem.class', 'xiamen/charger/PowerBankProjectileEntity.class',
  'xiamen/sign/WallSignObjects.class', 'xiamen/sign/WallSignBlock.class',
  'xiamen/sign/WallSignRenderer.class', 'xiamen/sign/StationSignObjects.class',
  'xiamen/sign/StationSignBlock.class',
  'logo/LogoBlock.class',
];
for (const c of classes) must(`${PACKAGE}/${c}`, 'class');
notes.push(`class: ${classes.length} 个逐个检查`);

// ---------------------------------------------------------------- 2/3. 方块
const BLOCKS = [
  'clock',
  'ticket_machine_xiamen', 'balance_machine_xiamen', 'ticket_machine_mtr', 'fuzhou_ticket_machine',
  'drinks_machine_top', 'drinks_machine_bottom',
  'drinks_machine_double_top', 'drinks_machine_double_bottom',
  'charger_top', 'charger_bottom',
  'pids_xiamen_metro', 'pids_xiamen_brt', 'pids_xiamen_pole', 'psd_lcd_xiamen',
  'hk_mosaic_tile', 'hk_destination_light', 'hk_destination_light_full',
  'fuzhou_logo', 'shenzhen_logo', 'shenzhen_new_logo', 'mtr_hk_logo', 'mtr_corp_logo', 'kcr_logo',
  'wall_sign_xiamen', 'wall_sign_jiaomei', 'wall_sign_lte', 'wall_sign_fuzhou',
  'wall_sign_shenzhen', 'wall_sign_shenzhen_new', 'wall_sign_mtr_hk',
  'wall_sign_mtr_corp', 'wall_sign_kcr',
  'station_sign_wall_xiamen', 'station_sign_pole_xiamen',
  'station_sign_wall_jiaomei', 'station_sign_pole_jiaomei',
];
/** 没有物品形态的方块（顶层饮料机：只有下半注册了物品）。 */
const NO_ITEM = new Set(['drinks_machine_top', 'drinks_machine_double_top']);
/** 只有物品、没有方块的条目。 */
const ITEMS_ONLY = ['power_bank', 'tab_fuzhou', 'tab_shenzhen', 'tab_mtr_hk'];

function readJson(rel) {
  return JSON.parse(fs.readFileSync(path.join(out, rel), 'utf8'));
}

function resolveRef(raw) {
  if (typeof raw !== 'string' || !raw.startsWith('mtrlte:')) return null;
  return raw.slice('mtrlte:'.length);
}

const modelSeen = new Set();
const textureSeen = new Set();

function collectModel(rel, why) {
  if (modelSeen.has(rel)) return;
  if (!must(rel, why)) return;
  modelSeen.add(rel);
  const json = readJson(rel);
  const p = resolveRef(json.parent);
  if (p) collectModel(`${ASSETS}/models/${p}.json`, `父模型（被 ${rel} 引用）`);
  for (const v of Object.values(json.textures || {})) {
    const t = resolveRef(v);
    if (!t) continue;
    const tex = t.endsWith('.png')
      ? `${ASSETS}/${t.startsWith('textures/') ? t : `textures/${t}`}`
      : `${ASSETS}/textures/${t}.png`;
    textureSeen.add(tex);
  }
  for (const el of json.elements || []) {
    for (const face of Object.values(el.faces || {})) {
      const t = resolveRef(face && face.texture);
      if (!t) continue;
      textureSeen.add(t.endsWith('.png')
        ? `${ASSETS}/${t.startsWith('textures/') ? t : `textures/${t}`}`
        : `${ASSETS}/textures/${t}.png`);
    }
  }
  for (const o of json.overrides || []) {
    const m = o && resolveRef(o.model);
    if (m) collectModel(`${ASSETS}/models/${m}.json`, `overrides（${rel}）`);
  }
}

for (const b of BLOCKS) {
  const bs = `${ASSETS}/blockstates/${b}.json`;
  if (!must(bs, 'blockstate')) continue;
  const json = readJson(bs);
  const models = new Set();
  for (const v of Object.values(json.variants || {})) {
    for (const e of (Array.isArray(v) ? v : [v])) {
      if (e && typeof e.model === 'string') models.add(e.model);
    }
  }
  for (const arr of Object.values(json.multipart || {})) {
    for (const part of (Array.isArray(arr) ? arr : [arr])) {
      if (!part || !part.apply) continue;
      for (const a of (Array.isArray(part.apply) ? part.apply : [part.apply])) {
        if (a && typeof a.model === 'string') models.add(a.model);
      }
    }
  }
  if (!models.size) problems.push(`blockstate ${b} 没有任何模型引用`);
  for (const m of models) {
    const rel = resolveRef(m);
    if (rel) collectModel(`${ASSETS}/models/${rel}.json`, `blockstate ${b} 的模型`);
  }
  if (!NO_ITEM.has(b)) {
    collectModel(`${ASSETS}/models/item/${b}.json`, `物品模型 ${b}`);
  }
}
for (const id of ITEMS_ONLY) {
  collectModel(`${ASSETS}/models/item/${id}.json`, `物品模型 ${id}`);
}
for (const t of textureSeen) must(t, '贴图');
notes.push(`方块: ${BLOCKS.length} 个（blockstate + 方块模型 + 物品模型）`);
notes.push(`模型: ${modelSeen.size} 个 json / 贴图 ${textureSeen.size} 张，全部解析到 jar 内`);

// 代码直接读的资源。
for (const rel of [
  `${ASSETS}/pids_xiamen_ads.json`,
  `${ASSETS}/pids_xiamen_ticker.json`,
  `${ASSETS}/textures/block/white.png`,
  `${ASSETS}/textures/block/flat_white.png`,
  `${ASSETS}/rawmodels/balance_machine_bottom.json`,
  `${ASSETS}/rawmodels/balance_machine_top.json`,
  `${ASSETS}/rawmodels/charger_bottom.json`,
  `${ASSETS}/rawmodels/charger_top.json`,
  `${ASSETS}/rawmodels/drinks_machine_top.json`,
  `${ASSETS}/rawmodels/drinks_machine_bottom_closed.json`,
  `${ASSETS}/rawmodels/drinks_machine_bottom_opened.json`,
  `${ASSETS}/rawmodels/fuzhou_machine_top.json`,
  `${ASSETS}/rawmodels/fuzhou_machine_bottom.json`,
  `${ASSETS}/rawmodels/hk_destination_light.json`,
  `${ASSETS}/rawmodels/hk_destination_light_full.json`,
  `${ASSETS}/sounds/ticket_processor_entry.ogg`,
]) must(rel, '代码直接读的资源');

// 广告表里的广告图。
try {
  const ads = readJson(`${ASSETS}/pids_xiamen_ads.json`);
  let n = 0;
  for (const g of Object.values(ads)) {
    for (const ad of (g && g.advertisements) || []) {
      const p = resolveRef(ad && ad.image);
      if (p) { must(`${ASSETS}/${p}`, '广告图'); n++; }
    }
  }
  notes.push(`广告表: ${n} 张广告图核对通过`);
} catch (e) {
  problems.push(`广告表读不了: ${e.message}`);
}

// ---------------------------------------------------------------- 4. lang
const itemBlocks = BLOCKS.filter((b) => !NO_ITEM.has(b));
for (const lang of ['zh_cn', 'en_us']) {
  const json = readJson(`${ASSETS}/lang/${lang}.json`);
  for (const b of BLOCKS) {
    if (!(`block.mtrlte.${b}` in json)) problems.push(`lang/${lang}.json 缺 block.mtrlte.${b}`);
  }
  for (const b of itemBlocks) {
    // 方块物品的 key 可能只写 block.*（本模组一直这样），两选一即可
    if (!(`item.mtrlte.${b}` in json) && !(`block.mtrlte.${b}` in json)) {
      problems.push(`lang/${lang}.json 缺 item.mtrlte.${b}`);
    }
  }
  for (const id of ITEMS_ONLY) {
    if (!(`item.mtrlte.${id}` in json)) problems.push(`lang/${lang}.json 缺 item.mtrlte.${id}`);
  }
  for (const k of ['itemGroup.mtrlte.fuzhou', 'itemGroup.mtrlte.shenzhen', 'itemGroup.mtrlte.mtr_hk']) {
    if (!(k in json)) problems.push(`lang/${lang}.json 缺 ${k}`);
  }
}
notes.push('lang: zh_cn / en_us 的方块 / 物品 / 页签 key 逐个检查');

// ---------------------------------------------------------------- 汇总
console.log(`jar: ${jar}`);
for (const n of notes) console.log(`  - ${n}`);
if (problems.length) {
  console.log(`\n✗ ${problems.length} 处问题:`);
  for (const p of problems) console.log('  ' + p);
  process.exit(1);
}
console.log('\n✓ 资源引用零缺失，class 齐备');
