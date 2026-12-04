#!/usr/bin/env node
/*
 * 装饰模块资源闭包自检（v1.19.4 第五批：eyecandy / 扶手 / 栏杆 / 柱子 / 大理石 /
 * DEP / RCC / 闸机 / 标志块）。
 *
 * 只读：把产物 jar 解到临时目录，然后逐项检查
 *   1. 每个新模块的 blockstate 引用的模型都真实存在；
 *   2. 模型 parent 链一路追到根（mtrlte: / mtr: / minecraft:），mtrlte: 的一律要求在 jar 里；
 *   3. 模型用到的 mtrlte: 贴图都在 jar 里（mtr: / minecraft: 由宿主 / 原版提供，只记录不判错）；
 *   4. 每个新方块都有物品模型（无物品形态的吊板 / 顶板除外）；
 *   5. eyecandies 描述文件里的每件都找得到 .obj，且 obj 里 map_Kd 指的贴图都在 jar 里；
 *   6. 新方块在 zh_cn / en_us 里都有名字。
 *
 * 用法：node tools/check-new-decor-assets.js [--jar <path>]
 */
'use strict';

const fs = require('fs');
const os = require('os');
const path = require('path');
const { execFileSync } = require('child_process');

const ROOT = path.resolve(__dirname, '..');
const argv = process.argv.slice(2);
function arg(name, fallback) {
    const i = argv.indexOf(name);
    return i >= 0 && argv[i + 1] ? argv[i + 1] : fallback;
}
function findJar() {
    const dir = path.join(ROOT, 'build', 'libs');
    const jars = fs.readdirSync(dir).filter((f) => f.endsWith('.jar') && !f.endsWith('-sources.jar'));
    if (jars.length !== 1) throw new Error(`expected exactly one jar in ${dir}, found ${jars.join(', ')}`);
    return path.join(dir, jars[0]);
}
const JAR = arg('--jar', findJar());
const OUT = fs.mkdtempSync(path.join(os.tmpdir(), 'lted-assets-'));
execFileSync('unzip', ['-qq', '-o', JAR, '-d', OUT], { stdio: 'inherit' });

const problems = [];
let checkedModels = 0;
let checkedTextures = 0;

const ASSETS = 'assets/mtrlte';
const has = (rel) => fs.existsSync(path.join(OUT, rel));
const readJson = (rel) => JSON.parse(fs.readFileSync(path.join(OUT, rel), 'utf8'));

// ---------------------------------------------------------------- 模型 / 贴图闭包
const modelCache = new Map();
function modelExists(ns, name) {
    const key = `${ns}:${name}`;
    if (!modelCache.has(key)) {
        if (ns === 'mtrlte') {
            modelCache.set(key, has(`${ASSETS}/models/${name}.json`));
        } else {
            // 宿主（mtr）与原版（minecraft）的模型不在本 jar 里，视为存在。
            modelCache.set(key, true);
        }
    }
    return modelCache.get(key);
}

function loadModel(ns, name) {
    if (ns !== 'mtrlte') return null;
    return readJson(`${ASSETS}/models/${name}.json`);
}

function walkModel(ns, name, chain) {
    checkedModels++;
    if (!modelExists(ns, name)) {
        problems.push(`缺模型 ${ns}:${name}（引用链 ${chain.join(' -> ')}）`);
        return;
    }
    const model = loadModel(ns, name);
    if (!model) return;
    const parent = model.parent;
    if (parent && parent.includes(':')) {
        const [pns, pname] = parent.split(':');
        walkModel(pns, pname, chain.concat(`${ns}:${name}`));
    } else if (parent) {
        walkModel('minecraft', parent, chain.concat(`${ns}:${name}`));
    }
    const textures = model.textures || {};
    for (const value of Object.values(textures)) {
        if (typeof value !== 'string' || value.startsWith('#')) continue;
        checkedTextures++;
        if (value.startsWith('mtrlte:')) {
            const rel = `${ASSETS}/textures/${value.slice('mtrlte:'.length)}.png`;
            if (!has(rel)) problems.push(`缺贴图 ${value}（模型 ${ns}:${name}）`);
        }
    }
}

function checkBlockstate(rel) {
    const bs = readJson(rel);
    const variants = bs.variants ? Object.values(bs.variants) : [];
    if (bs.multipart) {
        for (const part of bs.multipart) {
            (Array.isArray(part.apply) ? part.apply : [part.apply]).forEach((v) => variants.push(v));
        }
    }
    for (const v of variants) {
        if (v && v.model) {
            const [ns, name] = v.model.includes(':') ? v.model.split(':') : ['minecraft', v.model];
            walkModel(ns, name, [rel]);
        }
    }
}

// 本批新模块的方块 id 前缀（只检查这些，不去碰 1.19.4 原有的批次）
const PREFIXES = [
    'railing_wall_', 'railing_glass_', 'marble_', 'amtr_pole_', 'dep_',
    'ticket_gate_', 'platform', 'eyecandy_',
];
const LOGO_BLOCKS = ['xiamen_logo', 'jiaomei_logo', 'lte_logo', 'fuzhou_logo',
    'shenzhen_logo', 'shenzhen_new_logo', 'mtr_hk_logo', 'mtr_corp_logo', 'kcr_logo'];

const blockstates = fs.readdirSync(path.join(OUT, `${ASSETS}/blockstates`))
    .filter((f) => f.endsWith('.json'))
    .map((f) => f.replace(/\.json$/, ''));

const ours = blockstates.filter((id) => PREFIXES.some((p) => id.startsWith(p))
    || LOGO_BLOCKS.includes(id));
console.log(`发现 ${ours.length} / ${blockstates.length} 个本批 blockstate`);
for (const id of ours) {
    checkBlockstate(`${ASSETS}/blockstates/${id}.json`);
}

// ---------------------------------------------------------------- 物品模型
const NO_ITEM = new Set([
    // 屏蔽门顶板一族没有物品形态（1.19.4 原有）
    'psd_top_xiamen', 'psd_top_xiamen_l2', 'psd_top_xiamen_l3', 'psd_top_xiamen_l4',
    'psd_top_xiamen_l6', 'psd_top_shenzhen',
]);
for (const id of ours) {
    if (NO_ITEM.has(id)) continue;
    if (!has(`${ASSETS}/models/item/${id}.json`)) problems.push(`缺物品模型 ${id}`);
}

// ---------------------------------------------------------------- eyecandies
const eyecandyDir = `${ASSETS}/eyecandies`;
const descriptors = fs.readdirSync(path.join(OUT, eyecandyDir)).filter((f) => f.endsWith('.json'));
let pieces = 0;
for (const descriptor of descriptors) {
    const json = JSON.parse(fs.readFileSync(path.join(OUT, eyecandyDir, descriptor), 'utf8'));
    for (const [key, entry] of Object.entries(json)) {
        pieces++;
        // 描述文件里写的是素材包命名空间（mtrsteamloco:eyecandies/sign.obj），加载时会被改写成
        // assets/mtrlte/eyecandies/sign.obj —— 这里按同一规则检查。
        const raw = entry.model || entry.obj || `${key}.obj`;
        const model = path.basename(raw.replace(/\\/g, '/'));
        const rel = `${eyecandyDir}/${model}`;
        if (!has(rel)) {
            problems.push(`eyecandy ${descriptor}:${key} 缺几何 ${model}`);
            continue;
        }
        if (entry.textureId) {
            const tex = path.basename(entry.textureId.replace(/\\/g, '/'));
            const texCandidates = [
                `${ASSETS}/textures/eyecandies/${tex}`,
                `${eyecandyDir}/${tex}`,
            ];
            if (!texCandidates.some((c) => has(c))) {
                problems.push(`eyecandy ${descriptor}:${key} 缺贴图 ${tex}`);
            }
        }
        const obj = fs.readFileSync(path.join(OUT, rel), 'utf8');
        for (const m of obj.matchAll(/^mtllib\s+(.+)$/gm)) {
            const mtlRel = `${eyecandyDir}/${path.basename(m[1].trim())}`;
            // 素材里的 .mtl 只是导出残留：本模组渲染时统一用描述文件的 textureId，
            // 所以 mtl 不存在不算缺件（1.20.1 的 jar 里也只有 left/right 两份）。
            if (!has(mtlRel)) {
                continue;
            }
            const mtl = fs.readFileSync(path.join(OUT, mtlRel), 'utf8');
            for (const kd of mtl.matchAll(/map_Kd\s+(.+)$/gm)) {
                const tex = kd[1].trim().replace(/\\/g, '/');
                const candidates = [
                    `${eyecandyDir}/${path.basename(tex)}`,
                    `${ASSETS}/textures/eyecandies/${path.basename(tex)}`,
                ];
                if (!candidates.some((c) => has(c))) {
                    problems.push(`eyecandy ${model} 的贴图 ${tex} 不在 jar 里`);
                }
            }
        }
    }
}
console.log(`eyecandies 描述文件 ${descriptors.length} 份 / ${pieces} 件`);

// ---------------------------------------------------------------- lang
const zh = readJson(`${ASSETS}/lang/zh_cn.json`);
const en = readJson(`${ASSETS}/lang/en_us.json`);
// 1.20.1 素材里遗留、没有任何代码注册的两块天津卷帘门（模型 / blockstate 跟着素材走）。
const KNOWN_STALE = new Set([
    'eyecandy_tianjin_rolling_shutter_corner',
    'eyecandy_tianjin_rolling_shutter_corner_bottom',
]);
for (const id of ours) {
    if (KNOWN_STALE.has(id)) continue;
    if (!(`block.mtrlte.${id}` in zh)) problems.push(`zh_cn 缺 block.mtrlte.${id}`);
    if (!(`block.mtrlte.${id}` in en)) problems.push(`en_us 缺 block.mtrlte.${id}`);
}

console.log(`模型 ${checkedModels} 次引用 / 贴图 ${checkedTextures} 处`);
if (problems.length) {
    console.log(`\n✗ 资源闭包有 ${problems.length} 处缺失：`);
    for (const p of problems.slice(0, 40)) console.log(`  - ${p}`);
    process.exit(1);
}
console.log('\n✓ 本批资源闭包零缺失（blockstate → 模型 → parent → 贴图 / obj → mtl → 贴图 / 物品模型 / lang）');
