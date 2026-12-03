#!/usr/bin/env node
// 装饰物第三批（PSL / 紧急停车按钮 / 安全出口标志 / 方速屏蔽门）的 jar 自查。
//
// 用法：node tools/check-ported-decor.js [jar 路径]
//   - 不给参数时默认 build/libs 里那个 3.0.0 jar
//   - 把 jar 解到临时目录，然后做这几件事：
//       1. 新包的 class 一个不少（PSL / esb / exit / fangsu / rawmodel / 三个 mixin）
//       2. 每个新方块都有 blockstate + 方块模型 + 物品模型
//       3. 所有 mtrlte: 引用的父模型 / 贴图真的在 jar 里（缺一个就报）
//       4. 方速描述（fangsu_psd/**.json）里的 .obj 与 .mtl 的 map_Kd 贴图都在
//       5. lang 里新方块的 key 都在（中英各一份）
'use strict';

const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');

const root = path.resolve(__dirname, '..');
function findJar() {
  const dir = path.join(root, 'build', 'libs');
  const jars = fs.readdirSync(dir).filter((f) => f.endsWith('.jar') && !f.includes('sources'));
  if (!jars.length) {
    throw new Error('build/libs 里没有 jar');
  }
  return path.join(dir, jars[0]);
}

const jar = process.argv[2] ? path.resolve(process.argv[2]) : findJar();
const out = fs.mkdtempSync(path.join(os.tmpdir(), 'lted-jar-'));

// Windows 上 jar / unzip 用原生路径；node 的 path 已经是反斜杠，可直接给。
// 用 git-bash 那套 unzip 解包（jar.exe 在 MSYS 风格的 JAVA_HOME 下路径不可靠）。
execFileSync('unzip', ['-qq', '-o', jar, '-d', out], { stdio: 'inherit' });

const problems = [];
const notes = [];
function must(rel, why) {
  const p = path.join(out, rel);
  if (!fs.existsSync(p)) {
    problems.push(`缺文件: ${rel}${why ? ` (${why})` : ''}`);
    return false;
  }
  return true;
}

const ASSETS = 'assets/mtrlte';
const PACKAGE = 'dev/js/mtrheadlight';

// ---------------------------------------------------------------- 1. class
const classes = [
  'Lted1182.class',
  'mixin/mtr/PsdDoorAccessor.class',
  'mixin/mtr/PsdDoorOverrideMixin.class',
  'mixin/mtr/TrainDoorLockMixin.class',
  'xiamen/psl/PslAdapters.class',
  'xiamen/psl/PslBlock.class',
  'xiamen/psl/PslBlockEntity.class',
  'xiamen/psl/PslDoorOverride.class',
  'xiamen/psl/PslDoors.class',
  'xiamen/psl/PslNet.class',
  'xiamen/psl/PslObjects.class',
  'xiamen/psl/PslPlatformScreen.class',
  'xiamen/psl/PslRegistry.class',
  'xiamen/psl/PslScreen.class',
  'xiamen/esb/XiamenEmergencyButton.class',
  'xiamen/esb/XiamenEsbObjects.class',
  'xiamen/exit/ExitSignBlock.class',
  'xiamen/exit/ExitSignObjects.class',
  'xiamen/fangsu/FangsuPsdBlocks.class',
  'xiamen/fangsu/FangsuPsdClient.class',
  'xiamen/fangsu/FangsuPsdDef.class',
  'xiamen/fangsu/FangsuPsdDoorBlock.class',
  'xiamen/fangsu/FangsuPsdDoorBlock$FangsuPsdDoorEntity.class',
  'xiamen/fangsu/FangsuPsdDraw.class',
  'xiamen/fangsu/FangsuPsdEndDoorBlock.class',
  'xiamen/fangsu/FangsuPsdEndDoorBlock$FangsuPsdEndDoorEntity.class',
  'xiamen/fangsu/FangsuPsdEndDoorRenderer.class',
  'xiamen/fangsu/FangsuPsdGlassBlock.class',
  'xiamen/fangsu/FangsuPsdGlassBlock$FangsuPsdGlassEntity.class',
  'xiamen/fangsu/FangsuPsdGlassDef.class',
  'xiamen/fangsu/FangsuPsdGlassRenderer.class',
  'xiamen/fangsu/FangsuPsdInteract.class',
  'xiamen/fangsu/FangsuPsdPlacement.class',
  'xiamen/fangsu/FangsuPsdProgress.class',
  'xiamen/fangsu/FangsuPsdRenderer.class',
  'xiamen/fangsu/FangsuPsdSounds.class',
  'xiamen/fangsu/FangsuPsdSoundsClient.class',
  'rawmodel/RawMesh.class',
  'rawmodel/RawModelRenderer.class',
  'rawmodel/RawObjParser.class',
  'client/RenderDistance.class',
];
for (const c of classes) {
  must(`${PACKAGE}/${c}`, 'class');
}
notes.push(`class: ${classes.length} 个逐个检查`);

// ---------------------------------------------------------------- 2/3. 方块
const blocks = [
  'xiamen_psl',
  'xiamen_emergency_button',
  'xiamen_exit_sign',
  'fangsu_psd_brtduanmen_left',
  'fangsu_psd_brtduanmen_right',
  'fangsu_psd_drlduanmen_left',
  'fangsu_psd_drlduanmen_right',
  'fangsu_psd_mtrduanmen_left',
  'fangsu_psd_mtrduanmen_right',
  'fangsu_psd_shhighduanmen_left',
  'fangsu_psd_shhighduanmen_right',
  'fangsu_psd_shlowduanmen_left',
  'fangsu_psd_shlowduanmen_right',
  'fangsu_psd_screendoor_high_left',
  'fangsu_psd_screendoor_high_right',
  'fangsu_psd_screendoor_low_left',
  'fangsu_psd_screendoor_low_right',
  'fangsu_psd_screendoor_high_glass',
];

function readJson(rel) {
  return JSON.parse(fs.readFileSync(path.join(out, rel), 'utf8'));
}

/** mtrlte: 引用 → jar 里的相对路径。 */
function resolveRef(ref) {
  if (!ref.startsWith('mtrlte:')) {
    return null; // 别的命名空间（mtr: / minecraft:）不归本模组管
  }
  return ref.slice('mtrlte:'.length);
}

const modelRefs = new Map(); // rel -> Set(父模型 rel)
const textureRefs = new Set(); // 贴图 rel
function collectModel(rel, why) {
  if (!must(rel, why)) {
    return;
  }
  const json = readJson(rel);
  if (typeof json.parent === 'string') {
    const p = resolveRef(json.parent);
    if (p) {
      const parentRel = `${ASSETS}/models/${p}.json`;
      modelRefs.set(parentRel, rel);
    }
  }
  if (json.textures) {
    for (const v of Object.values(json.textures)) {
      if (typeof v !== 'string' || v.startsWith('#')) {
        continue;
      }
      const t = resolveRef(v);
      if (t) {
        // 原版约定：textures/<path>.png；MTR 的资源有时写 textures/block/xxx.png（带扩展名）
        if (t.endsWith('.png')) {
          textureRefs.add(`${ASSETS}/${t.startsWith('textures/') ? t : `textures/${t}`}`);
        } else {
          textureRefs.add(`${ASSETS}/textures/${t}.png`);
        }
      }
    }
  }
  if (Array.isArray(json.elements)) {
    for (const el of json.elements) {
      for (const face of Object.values(el.faces || {})) {
        const t = resolveRef(face.texture);
        if (t) {
          textureRefs.add(`${ASSETS}/textures/${t}.png`);
        }
      }
    }
  }
}

for (const b of blocks) {
  const bs = `${ASSETS}/blockstates/${b}.json`;
  if (!must(bs, 'blockstate')) {
    continue;
  }
  const json = readJson(bs);
  const models = new Set();
  for (const v of Object.values(json.variants || {})) {
    const list = Array.isArray(v) ? v : [v];
    for (const entry of list) {
      if (entry && typeof entry.model === 'string') {
        models.add(entry.model);
      }
    }
  }
  for (const m of models) {
    const rel = resolveRef(m);
    if (rel) {
      collectModel(`${ASSETS}/models/${rel}.json`, `blockstate ${b} 的模型`);
    }
  }
  // 物品模型（BlockItem）：吊板 / 玻璃那种「只有方块的」也必须有一个
  collectModel(`${ASSETS}/models/item/${b}.json`, `物品模型 ${b}`);
}
for (const [rel, from] of modelRefs) {
  must(rel, `父模型（被 ${from} 引用）`);
}
for (const rel of textureRefs) {
  must(rel, '贴图');
}
notes.push(`方块: ${blocks.length} 个（blockstate + 方块模型 + 物品模型 + 贴图）`);
notes.push(`模型引用: ${modelRefs.size} 个父模型 / ${textureRefs.size} 张贴图`);

// ------------------------------------------------- 2b. blockstate 是否覆盖全部状态
// 少一个 variant 的后果是「那个状态没有模型」—— 游戏里看不见 / 紫黑块，静态检查能抓。
const stateCases = [
  // [blockstate, 必须出现的 variant 片段, 期望的 variant 数]
  ['xiamen_psl', ['facing=north,half=lower,power=true,arrow=0',
    'facing=west,half=upper,power=false,arrow=3'], 64],
  ['xiamen_exit_sign', ['facing=north,arrow=0', 'facing=east,arrow=2'], 12],
  ['xiamen_emergency_button', ['facing=north', 'facing=west'], 4],
];
for (const [name, mustHave, count] of stateCases) {
  const rel = `${ASSETS}/blockstates/${name}.json`;
  if (!fs.existsSync(path.join(out, rel))) {
    continue; // 上面已经报过缺文件
  }
  const variants = Object.keys(readJson(rel).variants || {});
  if (variants.length !== count) {
    problems.push(`blockstate ${name} 只有 ${variants.length} 个 variant（应为 ${count}）`);
  }
  for (const key of mustHave) {
    if (!variants.includes(key)) {
      problems.push(`blockstate ${name} 缺 variant: ${key}`);
    }
  }
}
notes.push('blockstate: psl 64 / exit sign 12 / esb 4 个状态全覆盖');

// ---------------------------------------------------------------- 4. 方速描述
const fangsuDir = `${ASSETS}/fangsu_psd`;
const descriptors = [];
(function walk(dir) {
  for (const e of fs.readdirSync(path.join(out, dir), { withFileTypes: true })) {
    const rel = `${dir}/${e.name}`;
    if (e.isDirectory()) {
      walk(rel);
    } else if (e.name.endsWith('.json')) {
      descriptors.push(rel);
    }
  }
})(fangsuDir);

let objCount = 0;
/** 描述里的 "model" 可能在顶层（滑动门）或在 content[] 里（端门），统一递归找。 */
function findModels(node, out) {
  if (Array.isArray(node)) {
    node.forEach((child) => findModels(child, out));
  } else if (node && typeof node === 'object') {
    for (const [k, v] of Object.entries(node)) {
      if (k === 'model' && typeof v === 'string') {
        out.add(v);
      } else {
        findModels(v, out);
      }
    }
  }
  return out;
}
for (const rel of descriptors) {
  const json = readJson(rel);
  const models = new Set();
  findModels(json, models);
  for (const rawModel of models) {
    const m = resolveRef(rawModel);
    if (!m) {
      continue;
    }
    objCount++;
    must(`${ASSETS}/${m}`, `描述 ${rel} 的 .obj`);
    const mtl = `${ASSETS}/${m}`.replace(/\.obj$/, '.mtl');
    if (must(mtl, `描述 ${rel} 的 .mtl`)) {
      const dir = path.posix.dirname(m);
      const text = fs.readFileSync(path.join(out, mtl), 'utf8');
      for (const line of text.split(/\r?\n/)) {
        const match = /^map_Kd\s+(.+)$/.exec(line.trim());
        if (match) {
          must(`${ASSETS}/textures/${dir}/${match[1]}`, `.mtl 贴图（${mtl}）`);
        }
      }
    }
  }
}
notes.push(`方速描述: ${descriptors.length} 份 json / ${objCount} 个 .obj（含 .mtl 与 map_Kd 贴图）`);

// ---------------------------------------------------------------- 5. lang
for (const lang of ['zh_cn', 'en_us']) {
  const json = readJson(`${ASSETS}/lang/${lang}.json`);
  const need = [
    ...blocks.map((b) => `block.mtrlte.${b}`),
    'message.mtrlte.psl.isolated',
    'message.mtrlte.psl.reset',
    'message.mtrlte.exit_sign.arrow.1',
    'block.mtrlte.fangsu_psd_glass_form.glass',
  ];
  for (const key of need) {
    if (!(key in json)) {
      problems.push(`lang/${lang}.json 缺 key: ${key}`);
    }
  }
}
notes.push('lang: zh_cn / en_us 的新方块 key 逐个检查');

// ---------------------------------------------------------------- 汇总
console.log(`jar: ${jar}`);
console.log(`解包: ${out}`);
for (const n of notes) {
  console.log(`  - ${n}`);
}
if (problems.length) {
  console.log(`\n✗ ${problems.length} 处问题:`);
  for (const p of problems) {
    console.log('  ' + p);
  }
  process.exit(1);
}
console.log('\n✓ 资源引用零缺失，class 齐备');
