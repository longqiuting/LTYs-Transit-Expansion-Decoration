#!/usr/bin/env node
/*
 * 创造页签归属核对（旧版：v1.18.2 / v1.19.2 / v1.19.4）—— 只读，不改任何文件。
 *
 * 口径与 1.20.1 一致（提交 7caf372）：按城市分区，核心逻辑只看城市。
 *   1) 新增 mtrlte:generic_decor「通用装饰物件」，装与城市无关的通用件：
 *      仪表板 1 + 饮料机 2 + 充电宝 3 + 安检 1 + 出口标志 1 + 时钟 1 + LTE 贴墙标 1 +
 *      非厦门 BRT 端门 8 = 18 件；
 *   2) 深圳屏蔽门 7 件从 core 移到 mtrlte:shenzhen（深圳页 7 + 4 标志/贴墙标 = 11）；
 *   3) 厦门页 fangsu 只留 BRT 7 件；
 *   4) 删除 mtrlte:tools 页签（及 tab_tools 模型 / 贴图 / 语言键），仪表板进通用页；
 *   5) 页签注册顺序：core → generic_decor → 深圳 → 福州 → 香港；
 *   6) 通用页顺序：仪表板第一件（GenericDecorOrder 稳定分桶）。
 *
 * 与 1.20.1 的差别（旧版是精简内容，没有 eyecandy / 栏杆 / 大理石 / 柱子 / DEP / 闸机 / RCC 站台）：
 *   core 51 / generic 18 / 深圳 11 / 福州 3 / 香港 10 = 93 件（无 RCC 页）。
 *
 * 用法：node tools/check-tab-split.js [--jar <path>]
 */
'use strict';

const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const ROOT = path.resolve(__dirname, '..');
const argv = process.argv.slice(2);
function arg(name, fallback) {
    const i = argv.indexOf(name);
    return i >= 0 && argv[i + 1] ? argv[i + 1] : fallback;
}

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
const xiamenSrc = read('xiamen', 'XiamenObjects.java');
const regionalSrc = read('region', 'RegionalTabs.java');
const fangsuSrc = read('xiamen', 'fangsu', 'FangsuPsdBlocks.java');
const ltedSrc = read('decor', 'LtedCoreItems.java');
const orderSrc = read('decor', 'GenericDecorOrder.java');
const tabsSrc = read('TabIcons.java');

const projProps = fs.readFileSync(path.join(ROOT, 'gradle.properties'), 'utf8');
const MC = (projProps.match(/^minecraft_version=(.+)$/m) || [])[1].trim();

// ---------------------------------------------------------------- 清单
const LINE_SUFFIXES = ['', '_l2', '_l3', '_l4', '_l6'];
const xiamenSets = [];
for (const s of LINE_SUFFIXES) {
    for (const b of ['psd_door', 'psd_glass', 'psd_end', 'apg_door', 'apg_glass', 'apg_end']) {
        xiamenSets.push(`${b}_xiamen${s}`);
    }
}

const fangsuCore = [
    'fangsu_psd_brtduanmen_left', 'fangsu_psd_brtduanmen_right',
    'fangsu_psd_screendoor_low_left', 'fangsu_psd_screendoor_low_right',
    'fangsu_psd_screendoor_high_left', 'fangsu_psd_screendoor_high_right',
    'fangsu_psd_screendoor_high_glass',
];
const fangsuGeneric = [];
for (const kind of ['mtrduanmen', 'drlduanmen', 'shlowduanmen', 'shhighduanmen']) {
    fangsuGeneric.push(`fangsu_psd_${kind}_left`, `fangsu_psd_${kind}_right`);
}

const tabs = {
    core: xiamenSets.concat([
        'pids_xiamen_metro', 'pids_xiamen_brt', 'pids_xiamen_pole', 'psd_lcd_xiamen',
        'station_sign_wall_xiamen', 'station_sign_pole_xiamen',
        'station_sign_wall_jiaomei', 'station_sign_pole_jiaomei',
        'xiamen_emergency_button', 'xiamen_psl',
        'ticket_machine_xiamen', 'balance_machine_xiamen',
    ]).concat(fangsuCore).concat(['wall_sign_xiamen', 'wall_sign_jiaomei']),
    generic_decor: [
        'lted_dashboard',
        'drinks_machine_bottom', 'drinks_machine_double_bottom',
        'charger_top', 'charger_bottom', 'power_bank',
        'liquid_scanner', 'xiamen_exit_sign', 'clock', 'wall_sign_lte',
    ].concat(fangsuGeneric),
    shenzhen: [
        'psd_door_shenzhen', 'psd_glass_shenzhen', 'psd_end_shenzhen',
        'apg_door_shenzhen', 'apg_glass_shenzhen', 'apg_glass_shenzhen_plain', 'apg_end_shenzhen',
        'shenzhen_logo', 'shenzhen_new_logo', 'wall_sign_shenzhen', 'wall_sign_shenzhen_new',
    ],
    fuzhou: ['fuzhou_logo', 'wall_sign_fuzhou', 'fuzhou_ticket_machine'],
    mtr_hk: [
        'mtr_hk_logo', 'mtr_corp_logo', 'kcr_logo',
        'wall_sign_mtr_hk', 'wall_sign_mtr_corp', 'wall_sign_kcr',
        'ticket_machine_mtr', 'hk_destination_light', 'hk_destination_light_full', 'hk_mosaic_tile',
    ],
};
const expected = { core: 51, generic_decor: 18, shenzhen: 11, fuzhou: 3, mtr_hk: 10 };

// ---------------------------------------------------------------- A. 源码
console.log(`\nA. 源码（MC ${MC}）`);
check(/GENERIC_DECOR_TAB_ID\s*=\s*new Identifier\(NAMESPACE, "generic_decor"\)/.test(xiamenSrc),
    'XiamenObjects: generic_decor id = mtrlte:generic_decor');
check(/FabricItemGroup\.builder\(GENERIC_DECOR_TAB_ID\)[\s\S]{0,400}?itemGroup\.mtrlte\.generic_decor/
        .test(xiamenSrc), 'XiamenObjects: 注册 generic_decor 页签并挂 itemGroup.mtrlte.generic_decor');
check(xiamenSrc.indexOf('FabricItemGroup.builder(CORE_TAB_ID)')
        < xiamenSrc.indexOf('FabricItemGroup.builder(GENERIC_DECOR_TAB_ID)'),
    'XiamenObjects: core 先于 generic_decor 注册');
check(/"xiamen"\.equals\(line\.brand\)/.test(xiamenSrc) && /continue;/.test(xiamenSrc),
    'XiamenObjects: core 回调过滤非厦门线路（深圳那套不混进厦门页）');
check(/RegionalTabs\.SHENZHEN_TAB_ID\)[\s\S]{0,200}?set\(XiamenLine\.SZ\)/.test(xiamenSrc),
    'XiamenObjects: 深圳屏蔽门 7 件进深圳页签');
check(!/nanputuo/i.test(xiamenSrc), 'XiamenObjects: 没有南普陀残留');

check(/isGenericDoor\(/.test(fangsuSrc) && /contains\("brtduanmen"\)/.test(fangsuSrc),
    'FangsuPsdBlocks: 只有厦门 BRT 端门留 core（isGenericDoor）');
check(/GENERIC_DECOR_TAB_ID\)[\s\S]{0,120}?addDoorItems\(entries, true\)/.test(fangsuSrc)
    && /CORE_TAB_ID\)[\s\S]{0,120}?addDoorItems\(entries, false\)/.test(fangsuSrc),
    'FangsuPsdBlocks: 8 端门 → generic，厦门 7 件 → core');

const genericModules = [
    ['decor', 'LtedCoreItems.java'],
    ['clock', 'ClockObjects.java'],
    ['xiamen', 'drinks', 'DrinksMachineObjects.java'],
    ['xiamen', 'charger', 'ChargerObjects.java'],
    ['security', 'SecurityObjects.java'],
    ['xiamen', 'exit', 'ExitSignObjects.java'],
    ['xiamen', 'fangsu', 'FangsuPsdBlocks.java'],
];
for (const parts of genericModules) {
    const src = read(...parts);
    check(/GENERIC_DECOR_TAB_ID/.test(src), `${parts[parts.length - 1]} 挂到 generic_decor`);
}
const wallSignSrc = read('xiamen', 'sign', 'WallSignObjects.java');
check(/add\("wall_sign_lte", "lte_logo", XiamenObjects\.GENERIC_DECOR_TAB_ID\)/.test(wallSignSrc),
    'WallSignObjects: 只有 wall_sign_lte 进 generic_decor');
check(/add\("wall_sign_xiamen", "xiamen_logo", XiamenObjects\.CORE_TAB_ID\)/.test(wallSignSrc)
    && /add\("wall_sign_jiaomei", "jiaomei_logo", XiamenObjects\.CORE_TAB_ID\)/.test(wallSignSrc),
    'WallSignObjects: 厦门 / 角美贴墙标留 core');

check(!/FabricItemGroup|Registries\.ITEM_GROUP/.test(ltedSrc), 'LtedCoreItems: 不再注册任何页签');
check(/GENERIC_DECOR_TAB_ID/.test(ltedSrc), 'LtedCoreItems: 仪表板加进 generic_decor');

check(!/TOOLS_ID|public static Item tools\(\)/.test(tabsSrc), 'TabIcons: 删掉 tools 图标');

const idx = (src, needle) => src.indexOf(needle);
check(idx(regionalSrc, 'register(SHENZHEN_TAB_ID') < idx(regionalSrc, 'register(FUZHOU_TAB_ID')
    && idx(regionalSrc, 'register(FUZHOU_TAB_ID') < idx(regionalSrc, 'register(MTR_HK_TAB_ID'),
    'RegionalTabs: 深圳 → 福州 → 香港');

const entryFile = path.join(ROOT, 'src', 'main', 'java', 'dev', 'js', 'mtrheadlight',
    `Lted${MC.replace(/\./g, '')}.java`);
const entrySrc = fs.readFileSync(entryFile, 'utf8');
check(/GenericDecorOrder\.pin\(\)/.test(entrySrc), `${path.basename(entryFile)}: 调 GenericDecorOrder.pin()`);
check(idx(entrySrc, 'GenericDecorOrder.pin()') > idx(entrySrc, 'SecurityObjects::register'),
    '入口: 通用页重排排在所有加条目的模块之后');
check(idx(entrySrc, 'XiamenObjects.register()') < idx(entrySrc, 'RegionalTabs::register'),
    '入口: core/generic 页签先于地区页签');

check(/BUCKET_DASHBOARD = 0/.test(orderSrc) && /lted_dashboard/.test(orderSrc),
    'GenericDecorOrder: 仪表板第 0 桶');
check(/stacks\.sort\(Comparator\.comparingInt\(GenericDecorOrder::bucketOf\)\)/.test(orderSrc),
    'GenericDecorOrder: 稳定排序');

const langZh = JSON.parse(fs.readFileSync(
    path.join(ROOT, 'src', 'main', 'resources', 'assets', 'mtrlte', 'lang', 'zh_cn.json'), 'utf8'));
const langEn = JSON.parse(fs.readFileSync(
    path.join(ROOT, 'src', 'main', 'resources', 'assets', 'mtrlte', 'lang', 'en_us.json'), 'utf8'));
check(!('itemGroup.mtrlte.tools' in langZh) && !('itemGroup.mtrlte.tools' in langEn),
    'lang: 删掉 itemGroup.mtrlte.tools');
check(langZh['itemGroup.mtrlte.generic_decor'] === '通用装饰物件',
    'zh_cn generic_decor = 通用装饰物件', String(langZh['itemGroup.mtrlte.generic_decor']));
check(langEn['itemGroup.mtrlte.generic_decor'] === 'Generic Decorations',
    'en_us generic_decor = Generic Decorations', String(langEn['itemGroup.mtrlte.generic_decor']));
check(!('item.mtrlte.tab_tools' in langZh), 'lang: 没有 item.mtrlte.tab_tools');

const res = path.join(ROOT, 'src', 'main', 'resources');
check(!fs.existsSync(path.join(res, 'assets', 'mtrlte', 'models', 'item', 'tab_tools.json')),
    '资源: 删掉 models/item/tab_tools.json');
check(!fs.existsSync(path.join(res, 'assets', 'mtrlte', 'textures', 'item', 'tab_tools.png')),
    '资源: 删掉 textures/item/tab_tools.png');
check(!fs.existsSync(path.join(res, 'hd', 'mtrlte', 'textures', 'item', 'tab_tools.png')),
    '资源: hd 目录也没有 tab_tools.png（本来就没有）');

// ---------------------------------------------------------------- B. 数量
console.log('\nB. 页签件数');
const ICONS = new Set([
    'tab_core', 'tab_fuzhou', 'tab_shenzhen', 'tab_mtr_hk', 'tab_kcr', 'tab_mtr_corp',
    'tab_shenzhen_new', 'hk_mosaic_tile_icon3d',
]);
const modelDir = path.join(res, 'assets', 'mtrlte', 'models', 'item');
const models = fs.readdirSync(modelDir).filter((f) => f.endsWith('.json'))
    .map((f) => f.replace(/\.json$/, ''));
const listed = new Set();
let total = 0;
for (const [tab, ids] of Object.entries(tabs)) {
    total += ids.length;
    const ok = ids.length === expected[tab];
    check(ok, `${tab.padEnd(14)} ${expected[tab]} 件`, ok ? '' : `实际 ${ids.length}`);
    for (const id of ids) {
        if (listed.has(id)) {
            failures++;
            console.log(`  FAIL 重复条目 ${id}`);
        }
        listed.add(id);
        if (!models.includes(id)) {
            failures++;
            console.log(`  FAIL 清单里的 ${id} 没有物品模型`);
        }
    }
}
check(total === 93, '页签内条目总数 93', `实际 ${total}`);
check(listed.size === total, '条目无重复', `${listed.size} / ${total}`);

const unlisted = models.filter((m) => !listed.has(m) && !ICONS.has(m));
check(unlisted.length === 0, '没有未挂页签的普通物品', unlisted.join(', ') || 'none');
check(models.length - ICONS.size === total,
    '模型数 - 页签图标数 = 页签条目数（资产与清单一致）',
    `${models.length} - ${ICONS.size} = ${models.length - ICONS.size}`);

// ---------------------------------------------------------------- C. jar
console.log('\nC. 产物 jar: ' + path.relative(ROOT, JAR));
function jarEntry(entry) {
    return execFileSync('unzip', ['-p', JAR, entry], { maxBuffer: 64 * 1024 * 1024 }).toString('utf8');
}
const names = execFileSync('unzip', ['-Z1', JAR], { maxBuffer: 64 * 1024 * 1024 })
    .toString('utf8').split(/\r?\n/);

const jarLangZh = JSON.parse(jarEntry('assets/mtrlte/lang/zh_cn.json'));
const jarTabKeys = Object.keys(jarLangZh).filter((k) => k.startsWith('itemGroup.mtrlte.')).sort();
check(jarTabKeys.join(',') === [
    'itemGroup.mtrlte.core', 'itemGroup.mtrlte.fuzhou', 'itemGroup.mtrlte.generic_decor',
    'itemGroup.mtrlte.mtr_hk', 'itemGroup.mtrlte.shenzhen',
].join(','), 'jar 页签标题键 = core/generic_decor/fuzhou/mtr_hk/shenzhen（没有 tools）',
jarTabKeys.join(','));
check(!('itemGroup.mtrlte.tools' in jarLangZh), 'jar 里没有 itemGroup.mtrlte.tools');
check(!names.some((n) => /tab_tools/.test(n)), 'jar 里没有 tab_tools 资源（模型 / 贴图）');

// 解包后按常量池字符串检索（比逐个 javap 快，且对字符串常量足够）
const tmp = fs.mkdtempSync(path.join(process.env.TEMP || '/tmp', 'tabcheck-'));
execFileSync('unzip', ['-o', '-q', JAR, '-d', tmp], { maxBuffer: 64 * 1024 * 1024 });
const classFiles = [];
(function walk(dir) {
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
        const p = path.join(dir, e.name);
        if (e.isDirectory()) walk(p);
        else if (e.name.endsWith('.class')) classFiles.push(p);
    }
})(tmp);

let stray = 0;
const refs = new Map();
for (const f of classFiles) {
    const buf = fs.readFileSync(f);
    const s = buf.toString('latin1');
    if (s.includes('nanputuo_decor')) {
        stray++;
        console.log(`  FAIL ${path.relative(tmp, f)} 仍引用 nanputuo_decor`);
    }
    if (s.includes('itemGroup.mtrlte.tools')) {
        stray++;
        console.log(`  FAIL ${path.relative(tmp, f)} 仍引用 itemGroup.mtrlte.tools`);
    }
    if (s.includes('GENERIC_DECOR_TAB_ID')) {
        refs.set(path.relative(tmp, f).replace(/\\/g, '/').replace(/\.class$/, '').replace(/\//g, '.'), true);
    }
}
check(stray === 0, `jar 里 ${classFiles.length} 个 .class 都不再引用 nanputuo_decor / itemGroup.mtrlte.tools`);

const genericRetarget = [
    'dev.js.mtrheadlight.decor.LtedCoreItems',
    'dev.js.mtrheadlight.decor.GenericDecorOrder',
    'dev.js.mtrheadlight.clock.ClockObjects',
    'dev.js.mtrheadlight.xiamen.drinks.DrinksMachineObjects',
    'dev.js.mtrheadlight.xiamen.charger.ChargerObjects',
    'dev.js.mtrheadlight.security.SecurityObjects',
    'dev.js.mtrheadlight.xiamen.exit.ExitSignObjects',
    'dev.js.mtrheadlight.xiamen.sign.WallSignObjects',
    'dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdBlocks',
    'dev.js.mtrheadlight.xiamen.XiamenObjects',
];
for (const cls of genericRetarget) {
    check(refs.has(cls), `jar 字节码 ${cls.split('.').pop()} 引用 GENERIC_DECOR_TAB_ID`);
}

console.log('');
if (failures === 0) {
    console.log(`核对通过：51 / 18 / 11 / 3 / 10，共 93 件（MC ${MC}，无 tools、无 nanputuo）。`);
    process.exit(0);
}
console.log(`核对失败：${failures} 项。`);
process.exit(1);
