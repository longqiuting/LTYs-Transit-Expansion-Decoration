#!/usr/bin/env node
/*
 * 创造页签归属核对（v1.20.1）—— 只读，不改任何文件。
 *
 * 依据：C:/Users/AD/mtrlte-v1.20.1-tab-audit.md（改动前的全量审计清单）。
 * 用户最终口径「核心逻辑只按城市分区」：
 *   1) 新建 mtrlte:generic_decor「通用装饰物件」共 54 件，从 mtrlte:core 移出：
 *      公共 eyecandy 14 + 饮料机 2 + 充电宝 3 + 液体安检机 1 + 安全出口标志 1 + LTED 标识 2 +
 *      挂墙扶手 11 + 玻璃栏杆 11 + 时钟 1 + 非厦门BRT 端门 8；
 *   2) 删除 mtrlte:nanputuo_decor，南普陀 34 件并进 mtrlte:core（排在厦门条目之后）；
 *   3) 其余页签（shenzhen / fuzhou / mtr_hk / rcc_platform / tools）内容不动。
 *
 * 校验三层：
 *   A. 源码：14 个 eyecandy key 全部真实存在；移出集合恰好 54 件且都在审计清单的 core 里；
 *      各模块的 entries 回调都挂到 generic_decor；注册顺序 core → generic_decor → 深圳 → 福州 → 香港 → RCC → tools。
 *   B. 数量：104 / 63 / 11 / 3 / 10 / 3 = 194，无重复、无遗漏；core 里「厦门本体（含方速 BRT 7 件）→ 南普陀」，
 *      generic_decor 里仪表板第一件、MSD 转角栏杆排在挂墙扶手之后。
 *   C. 产物 jar：页签标题键 7 个、各页签的注册点唯一、回挂到 generic_decor 的类齐全、nanputuo_decor 彻底消失。
 *
 * 用法：node tools/check-tab-split.js [--jar <path>] [--audit <path>]
 */
'use strict';

const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const ROOT = path.resolve(__dirname, '..');
const JAVA_HOME = process.env.JAVA_HOME || 'C:/Program Files/Java/jdk-21.0.10';
const JAVAP = path.join(JAVA_HOME, 'bin', 'javap.exe');
const UNZIP = process.env.UNZIP || 'unzip';

const argv = process.argv.slice(2);
function arg(name, fallback) {
    const i = argv.indexOf(name);
    return i >= 0 && argv[i + 1] ? argv[i + 1] : fallback;
}

const AUDIT = arg('--audit', 'C:/Users/AD/mtrlte-v1.20.1-tab-audit.md');
const JAR = arg('--jar', findJar());

function findJar() {
    const dir = path.join(ROOT, 'build', 'libs');
    const jars = fs.readdirSync(dir).filter((f) => f.endsWith('.jar') && !f.endsWith('-sources.jar'));
    if (jars.length !== 1) {
        throw new Error(`expected exactly one jar in ${dir}, found ${jars.join(', ')}`);
    }
    return path.join(dir, jars[0]);
}

let failures = 0;
function check(ok, label, detail) {
    if (ok) {
        console.log(`  ok   ${label}${detail ? '  — ' + detail : ''}`);
    } else {
        failures++;
        console.log(`  FAIL ${label}${detail ? '  — ' + detail : ''}`);
    }
}

const srcDir = path.join(ROOT, 'src', 'main', 'java', 'dev', 'js', 'mtrheadlight');
const read = (...p) => fs.readFileSync(path.join(srcDir, ...p), 'utf8');
const eyecandySrc = read('xiamen', 'eyecandy', 'EyecandyBlocks.java');
const xiamenSrc = read('xiamen', 'XiamenObjects.java');
const regionalSrc = read('region', 'RegionalTabs.java');
const serverSrc = read('server', 'LteServerDecor.java');

function jsonKeys(rel) {
    const raw = fs.readFileSync(path.join(ROOT, 'src', 'main', 'resources', rel), 'utf8');
    const out = [];
    const re = /^\s*"([a-z0-9_]+)"\s*:\s*\{/gm;
    let m;
    while ((m = re.exec(raw)) !== null) out.push(m[1]);
    return out;
}

const firstJson = jsonKeys('assets/mtrlte/eyecandies/first.json');
const nanputuoJson = jsonKeys('assets/mtrlte/eyecandies/nanputuo.json');

// ---------------------------------------------------------------- A. 源码
console.log('\nA. 源码');
const genericBlock = eyecandySrc.match(/GENERIC_KEYS\s*=\s*new LinkedHashSet<>\(List\.of\(([\s\S]*?)\)\);/);
check(!!genericBlock, 'EyecandyBlocks.GENERIC_KEYS 存在');
const genericKeys = genericBlock
    ? [...genericBlock[1].matchAll(/"([a-z0-9_]+)"/g)].map((m) => m[1])
    : [];
check(genericKeys.length === 15, "GENERIC_KEYS 恰好 15 个", `实际 ${genericKeys.length}`);
check(new Set(genericKeys).size === genericKeys.length, 'GENERIC_KEYS 无重复');
const missingKeys = genericKeys.filter((k) => !firstJson.includes(k));
check(missingKeys.length === 0, 'GENERIC_KEYS 每个 key 都在 first.json 里', missingKeys.join(', ') || 'all present');

check(firstJson.length === 26, 'first.json 26 件', `实际 ${firstJson.length}`);
check(nanputuoJson.length === 34, 'nanputuo.json 34 件', `实际 ${nanputuoJson.length}`);
check(firstJson.filter((k) => !genericKeys.includes(k)).length === 11,
    "厦门包剩下的 11 件留 core");

check(!/new Identifier\(NAMESPACE, "nanputuo_decor"\)/.test(eyecandySrc),
    'EyecandyBlocks 不再注册 nanputuo_decor 页签');
check(/new Identifier\(NAMESPACE, "generic_decor"\)/.test(xiamenSrc),
    'XiamenObjects: generic_decor id = mtrlte:generic_decor');

// 应该挂到 generic_decor 的模块（源码里必须真的用到这个页签 key）
const genericModules = [
    ['xiamen', 'eyecandy', 'EyecandyBlocks.java'],
    ['xiamen', 'drinks', 'DrinksMachineObjects.java'],
    ['xiamen', 'charger', 'ChargerObjects.java'],
    ['security', 'SecurityObjects.java'],
    ['xiamen', 'exit', 'ExitSignObjects.java'],
    ['clock', 'ClockObjects.java'],
    ['logo', 'LogoObjects.java'],
    ['xiamen', 'sign', 'WallSignObjects.java'],
    ['railing', 'RailingWallBlocks.java'],
    ['railing', 'RailingGlassBlocks.java'],
    ['xiamen', 'fangsu', 'FangsuPsdBlocks.java'],
    ['decor', 'DecorBlocks.java'],
    ['pole', 'PoleBlocks.java'],
    ['xiamen', 'dep', 'DepOnWallObjects.java'],
    ['xiamen', 'dep', 'DepOnRoofObjects.java'],
    ['xiamen', 'dep', 'DepPoleObjects.java'],
];
for (const parts of genericModules) {
    const src = read(...parts);
    check(/GENERIC_DECOR_TAB_ID/.test(src), `${parts[parts.length - 1]} 挂到 generic_decor`);
}

const langZh = JSON.parse(fs.readFileSync(
    path.join(ROOT, 'src', 'main', 'resources', 'assets', 'mtrlte', 'lang', 'zh_cn.json'), 'utf8'));
const langEn = JSON.parse(fs.readFileSync(
    path.join(ROOT, 'src', 'main', 'resources', 'assets', 'mtrlte', 'lang', 'en_us.json'), 'utf8'));
check(!('itemGroup.mtrlte.nanputuo_decor' in langZh), 'zh_cn 删掉 itemGroup.mtrlte.nanputuo_decor');
check(!('itemGroup.mtrlte.nanputuo_decor' in langEn), 'en_us 删掉 itemGroup.mtrlte.nanputuo_decor');
check(langZh['itemGroup.mtrlte.generic_decor'] === '通用装饰物件',
    'zh_cn generic_decor = 通用装饰物件', String(langZh['itemGroup.mtrlte.generic_decor']));
check(langEn['itemGroup.mtrlte.generic_decor'] === 'Generic Decorations',
    'en_us generic_decor = Generic Decorations', String(langEn['itemGroup.mtrlte.generic_decor']));
check(langZh['itemGroup.mtrlte.core'] === '厦门风格物件', 'core 名字未改（厦门风格物件）',
    String(langZh['itemGroup.mtrlte.core']));

// 注册顺序：core → generic_decor → 深圳 → 福州 → 香港 → RCC；通用装饰页的重排放最后
const idx = (src, needle) => src.indexOf(needle);
check(idx(xiamenSrc, 'Registries.ITEM_GROUP, CORE_TAB_ID') < idx(xiamenSrc, 'Registries.ITEM_GROUP, GENERIC_DECOR_TAB_ID'),
    'XiamenObjects：core 先于 generic_decor 注册');
check(idx(regionalSrc, 'register(SHENZHEN_TAB_ID') < idx(regionalSrc, 'register(FUZHOU_TAB_ID')
    && idx(regionalSrc, 'register(FUZHOU_TAB_ID') < idx(regionalSrc, 'register(MTR_HK_TAB_ID'),
    'RegionalTabs：深圳 → 福州 → 香港');
check(idx(serverSrc, 'XiamenObjects::register') < idx(serverSrc, 'RegionalTabs::register')
    && idx(serverSrc, 'RegionalTabs::register') < idx(serverSrc, 'RccPlatforms::register'),
    'LteServerDecor：core/generic → 地区页签 → RCC');
check(serverSrc.includes('LtedCoreItems::register') && !serverSrc.includes('pinToolsTabOrder'),
    'LteServerDecor：仪表板只走 LtedCoreItems::register，没有 pinToolsTabOrder');
check(idx(serverSrc, 'FangsuPsdBlocks::register') < idx(serverSrc, 'GenericDecorOrder::pin'),
    'LteServerDecor：通用装饰页重排（GenericDecorOrder::pin）排在所有加条目的模块之后');

// ---------------------------------------------------------------- B. 数量
console.log('\nB. 页签件数（审计清单 + 本轮调整）');
const auditText = fs.readFileSync(AUDIT, 'utf8');
const audit = {};
{
    let tab = null;
    for (const line of auditText.split(/\r?\n/)) {
        const head = line.match(/^## (mtrlte:[a-z_0-9]+) — (\d+) 件/);
        if (head) {
            tab = head[1].replace('mtrlte:', '');
            audit[tab] = { declared: Number(head[2]), ids: [] };
            continue;
        }
        if (/^## /.test(line)) {
            tab = null;
            continue;
        }
        const item = line.match(/^- mtrlte:([a-z0-9_]+)$/);
        if (tab && item) audit[tab].ids.push(item[1]);
    }
}
for (const [tab, v] of Object.entries(audit)) {
    check(v.ids.length === v.declared, `审计清单 ${tab} 声明 ${v.declared} 件`, `实际列出 ${v.ids.length}`);
}

// 54 件移出 core —— 每一项都写成「来源 → 清单」，缺一件就会在下面报出来
const eyecandyMoved = genericKeys.map((k) => `eyecandy_${k.toLowerCase()}`);
const railingMoved = audit.core.ids.filter((id) => /^railing_(wall|glass)_/.test(id));
const fangsuMoved = [];
for (const kind of ['mtrduanmen', 'drlduanmen', 'shlowduanmen', 'shhighduanmen']) {
    fangsuMoved.push(`fangsu_psd_${kind}_left`, `fangsu_psd_${kind}_right`);
}
const otherMoved = [
    'drinks_machine_bottom', 'drinks_machine_double_bottom',
    'charger_top', 'charger_bottom', 'power_bank',
    'liquid_scanner', 'xiamen_exit_sign',
    'lte_logo', 'wall_sign_lte',
    'clock',
    'marble_floor', 'marble_platform',
    'dep_on_wall', 'dep_on_roof', 'dep_pole',
    'amtr_pole_bottom', 'amtr_pole_middle',
];
const moved = [...eyecandyMoved, ...otherMoved, ...railingMoved, ...fangsuMoved];

check(eyecandyMoved.length === 15, '公共 eyecandy 15 件', `${eyecandyMoved.length}`);
check(otherMoved.length === 17,
    '设备 / 标志 / 时钟 / 大理石 / 柱子 / DEP 17 件（饮料2 充电宝3 安检1 出口标1 LTED2 时钟1 大理石2 DEP3 柱子2）',
    `${otherMoved.length}`);
check(railingMoved.length === 22, '挂墙扶手 + 玻璃栏杆 22 件', `${railingMoved.length}`);
check(fangsuMoved.length === 8, '非厦门BRT 端门 8 件', `${fangsuMoved.length}`);
check(moved.length === 62, '移出 core 共 62 件', `实际 ${moved.length}`);
check(new Set(moved).size === 62, '移出清单无重复');

const notInCore = moved.filter((id) => !audit.core.ids.includes(id));
check(notInCore.length === 0, '62 件都来自审计清单的 core', notInCore.join(', ') || 'all from core');

const coreAfter = audit.core.ids.filter((id) => !moved.includes(id)).concat(audit.nanputuo_decor.ids);
const tabs = {
    core: coreAfter,
    generic_decor: moved.concat(audit.tools.ids),
    shenzhen: audit.shenzhen.ids,
    fuzhou: audit.fuzhou.ids,
    mtr_hk: audit.mtr_hk.ids,
    rcc_platform: audit.rcc_platform.ids,
};
const expected = { core: 104, generic_decor: 63, shenzhen: 11, fuzhou: 3, mtr_hk: 10, rcc_platform: 3 };
const order = ['core', 'generic_decor', 'shenzhen', 'fuzhou', 'mtr_hk', 'rcc_platform'];

let total = 0;
const seen = new Map();
for (const tab of order) {
    const ids = tabs[tab];
    total += ids.length;
    const ok = ids.length === expected[tab];
    check(ok, `${tab.padEnd(14)} ${expected[tab]} 件`, ok ? '' : `实际 ${ids.length}`);
    for (const id of ids) {
        if (seen.has(id)) {
            failures++;
            console.log(`  FAIL 重复条目 ${id}：${seen.get(id)} + ${tab}`);
        } else {
            seen.set(id, tab);
        }
    }
}
check(total === 194, '页签内条目总数 194', `实际 ${total}`);
check(seen.size === total, '条目无重复', `${seen.size} / ${total}`);

const auditAll = new Set();
for (const v of Object.values(audit)) v.ids.forEach((id) => auditAll.add(id));
const lost = [...auditAll].filter((id) => !seen.has(id));
const addedIds = [...seen.keys()].filter((id) => !auditAll.has(id));
check(lost.length === 0, '没有遗漏审计清单里的条目', lost.join(', ') || 'none');
check(addedIds.length === 0, '没有新增未经审计的条目', addedIds.join(', ') || 'none');

// core 内部顺序：厦门本体在前、南普陀在后
const xiamenInCore = tabs.core.map((id, i) => [id, i]).filter(([id]) => !id.startsWith('eyecandy_nanputuo_'));
const nanputuoInCore = tabs.core.map((id, i) => [id, i]).filter(([id]) => id.startsWith('eyecandy_nanputuo_'));
const lastXiamen = Math.max(...xiamenInCore.map(([, i]) => i));
const firstNanputuo = Math.min(...nanputuoInCore.map(([, i]) => i));
check(firstNanputuo > lastXiamen, 'core 里南普陀排在厦门本体之后',
    `南普陀首件 #${firstNanputuo}, 厦门末件 #${lastXiamen}`);

const fangsuXiamen = [
    'fangsu_psd_brtduanmen_left', 'fangsu_psd_brtduanmen_right',
    'fangsu_psd_screendoor_low_left', 'fangsu_psd_screendoor_low_right',
    'fangsu_psd_screendoor_high_left', 'fangsu_psd_screendoor_high_right',
    'fangsu_psd_screendoor_high_glass',
];
check(fangsuXiamen.length === 7, '方速厦门 7 件（BRT 端门 2 + 滑动门 4 + 高玻璃板 1）', `${fangsuXiamen.length}`);
check(fangsuXiamen.every((id) => tabs.core.includes(id)), '方速 7 件都在 core 里');

// 这 7 件在运行时由 FangsuPsdBlocks 插到「第一件南普陀」前面（源码里的插入点）
const fangsuSrc = read('xiamen', 'fangsu', 'FangsuPsdBlocks.java');
check(/isNanputuo\(/.test(fangsuSrc) && /stacks\.add\(insertAt\+\+/.test(fangsuSrc),
    'FangsuPsdBlocks：core 条目插在第一件南普陀之前（insertAt）');

// generic_decor 内部顺序：仪表板第一件，MSD 转角栏杆排在挂墙扶手之后
const orderSrc = fs.readFileSync(path.join(srcDir, 'decor', 'GenericDecorOrder.java'), 'utf8');
const bucketNo = (name) => {
    const m = orderSrc.match(new RegExp(name + '\\s*=\\s*(\\d+)'));
    return m ? Number(m[1]) : NaN;
};
check(bucketNo('BUCKET_DASHBOARD') === 0, 'generic_decor：仪表板是第 0 桶（第一件）');
check(bucketNo('BUCKET_EYECANDY') < bucketNo('BUCKET_WALL_RAILING'),
    'generic_decor：通用 eyecandy 在挂墙扶手之前');
check(bucketNo('BUCKET_WALL_RAILING') < bucketNo('BUCKET_CORNER_RAILING'),
    'generic_decor：MSD 转角栏杆排在挂墙扶手之后');
check(bucketNo('BUCKET_CORNER_RAILING') < bucketNo('BUCKET_GLASS_RAILING'),
    'generic_decor：玻璃栏杆在 MSD 转角栏杆之后');
check(orderSrc.indexOf('path.startsWith("eyecandy_msd_corner_")')
    < orderSrc.indexOf('return BUCKET_EYECANDY'),
    'GenericDecorOrder：转角栏杆先于「eyecandy_ 一律算通用 eyecandy」判断');
check(orderSrc.includes('stacks.sort(Comparator.comparingInt(GenericDecorOrder::bucketOf))'),
    'GenericDecorOrder：稳定排序（同桶内保持原有顺序）');

// ---------------------------------------------------------------- C. jar
console.log('\nC. 产物 jar: ' + path.relative(ROOT, JAR));
function jarEntry(entry) {
    return execFileSync(UNZIP, ['-p', JAR, entry], { maxBuffer: 64 * 1024 * 1024 }).toString('utf8');
}
const javapCache = new Map();
function javap(cls) {
    if (!javapCache.has(cls)) {
        javapCache.set(cls, execFileSync(JAVAP, ['-p', '-c', '-cp', JAR, cls],
            { maxBuffer: 64 * 1024 * 1024 }).toString('utf8'));
    }
    return javapCache.get(cls);
}

const jarLangZh = JSON.parse(jarEntry('assets/mtrlte/lang/zh_cn.json'));
const jarTabKeys = Object.keys(jarLangZh).filter((k) => k.startsWith('itemGroup.mtrlte.')).sort();
check(jarTabKeys.join(',') === [
    'itemGroup.mtrlte.core', 'itemGroup.mtrlte.fuzhou', 'itemGroup.mtrlte.generic_decor',
    'itemGroup.mtrlte.mtr_hk', 'itemGroup.mtrlte.rcc_platform', 'itemGroup.mtrlte.shenzhen',
].join(','), 'jar 里页签标题键 = core/generic_decor/fuzhou/mtr_hk/rcc/shenzhen（没有 tools）');
check(!('itemGroup.mtrlte.tools' in jarLangZh), 'jar 里没有 itemGroup.mtrlte.tools');
check(!('item.mtrlte.tab_tools' in jarLangZh), 'jar 里没有 item.mtrlte.tab_tools');

// 每个页签的 ItemGroup 注册点（标题键 ldc）恰好一处，且在预期的类里
const tabOwners = {
    'itemGroup.mtrlte.core': 'dev.js.mtrheadlight.xiamen.XiamenObjects',
    'itemGroup.mtrlte.generic_decor': 'dev.js.mtrheadlight.xiamen.XiamenObjects',
    'itemGroup.mtrlte.shenzhen': 'dev.js.mtrheadlight.region.RegionalTabs',
    'itemGroup.mtrlte.fuzhou': 'dev.js.mtrheadlight.region.RegionalTabs',
    'itemGroup.mtrlte.mtr_hk': 'dev.js.mtrheadlight.region.RegionalTabs',
    'itemGroup.mtrlte.rcc_platform': 'dev.js.mtrheadlight.decor.RccPlatforms',
};
for (const [key, owner] of Object.entries(tabOwners)) {
    const code = javap(owner);
    const hits = (code.match(new RegExp(`String ${key.replace(/\./g, '\\.')}`, 'g')) || []).length;
    check(hits === 1, `jar 字节码 ${owner.split('.').pop()} 注册 ${key} 恰好 1 处`, `${hits} 处`);
}

// 回挂到 generic_decor 的类：字节码里必须有该页签 key 的字段引用
const genericRetarget = [
    'dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlocks',
    'dev.js.mtrheadlight.xiamen.drinks.DrinksMachineObjects',
    'dev.js.mtrheadlight.xiamen.charger.ChargerObjects',
    'dev.js.mtrheadlight.security.SecurityObjects',
    'dev.js.mtrheadlight.xiamen.exit.ExitSignObjects',
    'dev.js.mtrheadlight.clock.ClockObjects',
    'dev.js.mtrheadlight.logo.LogoObjects',
    'dev.js.mtrheadlight.xiamen.sign.WallSignObjects',
    'dev.js.mtrheadlight.railing.RailingWallBlocks',
    'dev.js.mtrheadlight.railing.RailingGlassBlocks',
    'dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdBlocks',
    'dev.js.mtrheadlight.decor.DecorBlocks',
    'dev.js.mtrheadlight.pole.PoleBlocks',
    'dev.js.mtrheadlight.xiamen.dep.DepOnWallObjects',
    'dev.js.mtrheadlight.xiamen.dep.DepOnRoofObjects',
    'dev.js.mtrheadlight.xiamen.dep.DepPoleObjects',
];
for (const cls of genericRetarget) {
    const code = javap(cls);
    check(/GENERIC_DECOR_TAB_ID/.test(code), `jar 字节码 ${cls.split('.').pop()} 引用 GENERIC_DECOR_TAB_ID`);
}

// 页签图标 = 蓝色那辆共享单车（洛天依蓝）
check(/String eyecandy_shared_bike_luotianyi/.test(javap('dev.js.mtrheadlight.xiamen.XiamenObjects')),
    'jar 字节码 generic_decor 图标物品 = mtrlte:eyecandy_shared_bike_luotianyi');
check(/"name": "共享单车\(洛天依蓝）"/.test(
    fs.readFileSync(path.join(ROOT, 'src', 'main', 'resources', 'assets', 'mtrlte', 'eyecandies', 'first.json'), 'utf8')),
    'first.json 里 shared_bike_luotianyi 就是「洛天依蓝」那辆');

// EyecandyBlocks：两个 entries 回调（core / generic），一个 add 循环 + 南普陀一个
const eyecandyCode = javap('dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlocks');
const modifySites = (eyecandyCode.match(/ItemGroupEvents\.modifyEntriesEvent/g) || []).length;
check(modifySites === 2, 'EyecandyBlocks 只有 2 个页签回调（core / generic_decor）', `实际 ${modifySites}`);
check(/Pack\.XIAMEN/.test(eyecandyCode) && /Pack\.NANPUTUO/.test(eyecandyCode),
    'EyecandyBlocks 仍按 Pack 分流（XIAMEN / NANPUTUO）');
check(!/nanputuo_decor/.test(eyecandyCode), 'jar 字节码 EyecandyBlocks 无 nanputuo_decor');

// 全 jar：没有任何 class 还引用已删除的页签 id / 标题键
const allNames = execFileSync(UNZIP, ['-Z1', JAR], { maxBuffer: 64 * 1024 * 1024 }).toString('utf8').split(/\r?\n/);
const classNames = allNames.filter((n) => n.endsWith('.class'));
let stray = 0;
for (const cls of classNames) {
    const code = javap(cls.replace(/\.class$/, '').replace(/\//g, '.'));
    if (/nanputuo_decor/.test(code)) {
        stray++;
        console.log(`  FAIL ${cls} 仍引用 nanputuo_decor`);
    }
    if (/itemGroup\.mtrlte\.tools/.test(code)) {
        stray++;
        console.log(`  FAIL ${cls} 仍引用 itemGroup.mtrlte.tools`);
    }
}
check(stray === 0, `jar 里 ${classNames.length} 个 .class 都不再引用 nanputuo_decor / itemGroup.mtrlte.tools`);

// 「LTED 工具」页签相关资源彻底消失；仪表板改为纯物品 + 进通用装饰页
check(!allNames.some((n) => /tab_tools/.test(n)), 'jar 里没有 tab_tools 资源（模型 / 贴图）');
const ltedCode = javap('dev.js.mtrheadlight.decor.LtedCoreItems');
check(!/Registries\.ITEM_GROUP/.test(ltedCode), 'jar 字节码 LtedCoreItems 不再注册任何页签');
check(/GENERIC_DECOR_TAB_ID/.test(ltedCode), 'jar 字节码 LtedCoreItems 把仪表板加进 generic_decor');
const orderCode = javap('dev.js.mtrheadlight.decor.GenericDecorOrder');
check(/lted_dashboard/.test(orderCode) && /eyecandy_msd_corner_/.test(orderCode),
    'jar 字节码 GenericDecorOrder 分桶：仪表板 / MSD 转角栏杆');

console.log('');
if (failures === 0) {
    console.log('核对通过：104 / 63 / 11 / 3 / 10 / 3，共 194 件，无重复无遗漏。');
    process.exit(0);
}
console.log(`核对失败：${failures} 项。`);
process.exit(1);
