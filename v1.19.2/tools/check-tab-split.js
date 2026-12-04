#!/usr/bin/env node
/*
 * 创造页签归属核对（v1.19.4）—— 只读，不改任何文件。
 *
 * 口径与 1.20.1 完全一致（提交 7caf372 之后的口径）：
 *   1) mtrlte:generic_decor「通用装饰物件」装与城市无关的通用件；
 *   2) 南普陀 34 件并进 mtrlte:core（排在厦门条目之后），不再有 nanputuo_decor；
 *   3) 地区页签 shenzhen / fuzhou / mtr_hk 内容不动；
 *   4) RCC 三种站台仍是独立页签 mtrlte:rcc_platform；
 *   5) 页签注册顺序：core → generic_decor → 深圳 → 福州 → 香港 → RCC。
 *
 * 与 1.20.1 的两点差异（都是有意为之）：
 *   - 厦门柱子 amtr_pole_bottom / amtr_pole_middle 归 core（1.20.1 刚修正的口径）；
 *   - 1.19.4 的 ItemGroup 不在注册表里，页签用 FabricItemGroup.builder(Identifier) 建，
 *     图标物品 tab_core 与 1.20.1 同一套（TabIcons）。
 *
 * 件数：core 106 / generic_decor 61 / 深圳 11 / 福州 3 / 香港 10 / RCC 3 = 194 件
 * （1.20.1 的 104 / 63 差在柱子那 2 件换了页签）。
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
const eyecandySrc = read('xiamen', 'eyecandy', 'EyecandyBlocks.java');
const poleSrc = read('pole', 'PoleBlocks.java');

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

// eyecandy：厦门包 26 件里，15 件公共装饰进 generic，11 件本地留 core；南普陀 34 件进 core。
const eyecandyGeneric = [
    'eyecandy_msd_corner_railing', 'eyecandy_msd_corner_railing_mirror',
    'eyecandy_msd_corner_railing_2', 'eyecandy_msd_corner_railing_2_mirror',
    'eyecandy_shared_bike', 'eyecandy_shared_bike_luotianyi',
    'eyecandy_shared_bike_lezhengling', 'eyecandy_shared_bike_lezhenglongya',
    'eyecandy_shared_bike_yanhe', 'eyecandy_shared_bike_zhiyumoke',
    'eyecandy_shared_bike_moqingxian', 'eyecandy_shared_bike_hatsunemiku',
    'eyecandy_stone_bollard', 'eyecandy_xiamen_brt_fire_cabinet', 'eyecandy_bridge_pier_20',
];
const eyecandyXiamenCore = [
    'eyecandy_xiamen_metro_100m_sign', 'eyecandy_xiamen_metro_sign',
    'eyecandy_xiamen_brt_psd_right', 'eyecandy_xiamen_brt_psd_left',
    'eyecandy_xiamen_brt_railing_middle', 'eyecandy_xiamen_brt_railing_left',
    'eyecandy_xiamen_brt_railing_right', 'eyecandy_xiamen_brt_railing_middle_plain',
    'eyecandy_xiamen_bin', 'eyecandy_xiamen_metro_pm_kiosk',
    'eyecandy_xiamen_brt_railing_corner',
];
const nanputuo = [
    'eyecandy_nanputuo_book_stand', 'eyecandy_nanputuo_digital_display_onwall',
    'eyecandy_nanputuo_digital_display_stand', 'eyecandy_nanputuo_jixiang_box',
    'eyecandy_nanputuo_money_box_1', 'eyecandy_nanputuo_money_box_2',
    'eyecandy_nanputuo_sign_on_wall_1', 'eyecandy_nanputuo_sign_on_wall_2',
    'eyecandy_nanputuo_sign_on_wall_small',
    'eyecandy_nanputuo_sign_stand_1', 'eyecandy_nanputuo_sign_stand_2',
    'eyecandy_nanputuo_sign_stand_3', 'eyecandy_nanputuo_sign_stand_4',
    'eyecandy_nanputuo_sign_stand_5', 'eyecandy_nanputuo_sign_stand_6',
    'eyecandy_nanputuo_sign_stand_7', 'eyecandy_nanputuo_sign_stand_8',
    'eyecandy_nanputuo_sign_stand_small_1', 'eyecandy_nanputuo_sign_stand_small_2',
    'eyecandy_nanputuo_sign_stand_small_3', 'eyecandy_nanputuo_sign_stand_small_4',
    'eyecandy_nanputuo_stone_zhu', 'eyecandy_nanputuo_stone_zhu_warning_1',
    'eyecandy_nanputuo_stone_zhu_warning_2',
    'eyecandy_nanputuo_warning_stand_1', 'eyecandy_nanputuo_warning_stand_2',
    'eyecandy_nanputuo_warning_stand_3', 'eyecandy_nanputuo_warning_stand_4',
    'eyecandy_nanputuo_warning_stand_5', 'eyecandy_nanputuo_warning_stand_6',
    'eyecandy_nanputuo_warning_stand_7',
    'eyecandy_nanputuo_window_1', 'eyecandy_nanputuo_window_2',
    'eyecandy_nanputuo_zhixiang_stand',
];

const railings = [];
for (const kind of ['wall', 'glass']) {
    for (const shape of ['flat', 'start', 'start_mirror', 'stair', 'stair_mirror',
        'end', 'end_mirror', 'corner', 'corner_mirror', 'corner_2', 'corner_2_mirror']) {
        railings.push(`railing_${kind}_${shape}`);
    }
}

const tabs = {
    core: xiamenSets.concat([
        'pids_xiamen_metro', 'pids_xiamen_brt', 'pids_xiamen_pole', 'psd_lcd_xiamen',
        'station_sign_wall_xiamen', 'station_sign_pole_xiamen',
        'station_sign_wall_jiaomei', 'station_sign_pole_jiaomei',
        'xiamen_emergency_button', 'xiamen_psl',
        'ticket_machine_xiamen', 'balance_machine_xiamen',
    ]).concat(fangsuCore).concat([
        'wall_sign_xiamen', 'wall_sign_jiaomei',
        'xiamen_logo', 'jiaomei_logo',
    ]).concat(eyecandyXiamenCore).concat(nanputuo).concat([
        'amtr_pole_bottom', 'amtr_pole_middle',
        'ticket_gate_xiamen_in', 'ticket_gate_xiamen_out',
        'ticket_gate_brt_in', 'ticket_gate_brt_out',
        'ticket_gate_xiamen_side', 'ticket_gate_brt_side',
    ]),
    generic_decor: [
        'lted_dashboard',
        'drinks_machine_bottom', 'drinks_machine_double_bottom',
        'charger_top', 'charger_bottom', 'power_bank',
        'liquid_scanner', 'xiamen_exit_sign', 'clock',
        'wall_sign_lte', 'lte_logo',
    ].concat(fangsuGeneric).concat(eyecandyGeneric).concat(railings).concat([
        'marble_floor', 'marble_platform',
        'dep_on_wall', 'dep_on_roof', 'dep_pole',
    ]),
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
    rcc_platform: ['platform', 'platform_indented', 'platform_type_quartz'],
};
const expected = { core: 106, generic_decor: 61, shenzhen: 11, fuzhou: 3, mtr_hk: 10, rcc_platform: 3 };
const order = ['core', 'generic_decor', 'shenzhen', 'fuzhou', 'mtr_hk', 'rcc_platform'];

// ---------------------------------------------------------------- A. 源码
console.log(`\nA. 源码（MC ${MC}）`);
const genericBlock = eyecandySrc.match(/GENERIC_KEYS\s*=\s*new LinkedHashSet<>\(List\.of\(([\s\S]*?)\)\);/);
check(!!genericBlock, 'EyecandyBlocks.GENERIC_KEYS 存在');
const genericKeys = genericBlock
    ? [...genericBlock[1].matchAll(/"([a-z0-9_]+)"/g)].map((m) => m[1])
    : [];
check(genericKeys.length === 15, 'GENERIC_KEYS 恰好 15 个', `实际 ${genericKeys.length}`);

const res = path.join(ROOT, 'src', 'main', 'resources');
function jsonKeys(rel) {
    const raw = fs.readFileSync(path.join(res, rel), 'utf8');
    return [...raw.matchAll(/^\s*"([a-z0-9_]+)"\s*:\s*\{/gm)].map((m) => m[1]);
}
const firstJson = jsonKeys('assets/mtrlte/eyecandies/first.json');
const nanputuoJson = jsonKeys('assets/mtrlte/eyecandies/nanputuo.json');
check(firstJson.length === 26, 'eyecandies/first.json 26 件', `实际 ${firstJson.length}`);
check(nanputuoJson.length === 34, 'eyecandies/nanputuo.json 34 件', `实际 ${nanputuoJson.length}`);
check(genericKeys.every((k) => firstJson.includes(k)), 'GENERIC_KEYS 每个 key 都在 first.json 里');
check(!/new Identifier\(NAMESPACE, "nanputuo_decor"\)/.test(eyecandySrc),
    'EyecandyBlocks 不再注册 nanputuo_decor 页签');

check(/GENERIC_DECOR_TAB_ID\s*=\s*new Identifier\(NAMESPACE, "generic_decor"\)/.test(xiamenSrc),
    'XiamenObjects: generic_decor id = mtrlte:generic_decor');
check(/FabricItemGroup\.builder\(GENERIC_DECOR_TAB_ID\)[\s\S]{0,400}?itemGroup\.mtrlte\.generic_decor/
        .test(xiamenSrc), 'XiamenObjects: 注册 generic_decor 页签并挂 itemGroup.mtrlte.generic_decor');
check(xiamenSrc.indexOf('FabricItemGroup.builder(CORE_TAB_ID)')
        < xiamenSrc.indexOf('FabricItemGroup.builder(GENERIC_DECOR_TAB_ID)'),
    'XiamenObjects: core 先于 generic_decor 注册');
check(/\"xiamen\"\.equals\(line\.brand\)/.test(xiamenSrc) && /continue;/.test(xiamenSrc),
    'XiamenObjects: core 回调过滤非厦门线路（深圳那套不混进厦门页）');
check(/RegionalTabs\.SHENZHEN_TAB_ID\)[\s\S]{0,200}?set\(XiamenLine\.SZ\)/.test(xiamenSrc),
    'XiamenObjects: 深圳屏蔽门 7 件进深圳页签');
check(/TabIcons\.core\(\)/.test(xiamenSrc), 'XiamenObjects: core 页签图标 = TabIcons.core()');
check(/eyecandy_shared_bike_luotianyi/.test(xiamenSrc), 'XiamenObjects: generic 页签图标 = 蓝色共享单车');

check(/isGenericDoor\(/.test(fangsuSrc) && /contains\(\"brtduanmen\"\)/.test(fangsuSrc),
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
    ['xiamen', 'eyecandy', 'EyecandyBlocks.java'],
    ['logo', 'LogoObjects.java'],
    ['railing', 'RailingWallBlocks.java'],
    ['railing', 'RailingGlassBlocks.java'],
    ['decor', 'DecorBlocks.java'],
    ['xiamen', 'dep', 'DepOnWallObjects.java'],
    ['xiamen', 'dep', 'DepOnRoofObjects.java'],
    ['xiamen', 'dep', 'DepPoleObjects.java'],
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

// 柱子：amtr_pole 归 core（1.20.1 刚修正的口径）
check(/XiamenObjects\.CORE_TAB_ID/.test(poleSrc) && !/GENERIC_DECOR_TAB_ID/.test(poleSrc),
    'PoleBlocks: amtr_pole 两件进 core');
// 闸机：6 件进 core
check(/XiamenObjects\.CORE_TAB_ID/.test(read('xiamen', 'ticket', 'XiamenTicketGates.java')),
    'XiamenTicketGates: 6 件进 core');
// RCC：独立页签
const rccSrc = read('decor', 'RccPlatforms.java');
check(/new Identifier\(NAMESPACE, "rcc_platform"\)/.test(rccSrc)
    && /itemGroup\.mtrlte\.rcc_platform/.test(rccSrc),
    'RccPlatforms: 独立页签 mtrlte:rcc_platform');

check(!/TOOLS_ID|public static Item tools\(\)/.test(tabsSrc), 'TabIcons: 删掉 tools 图标');

const idx = (src, needle) => src.indexOf(needle);
check(idx(regionalSrc, 'register(SHENZHEN_TAB_ID') < idx(regionalSrc, 'register(FUZHOU_TAB_ID')
    && idx(regionalSrc, 'register(FUZHOU_TAB_ID') < idx(regionalSrc, 'register(MTR_HK_TAB_ID'),
    'RegionalTabs: 深圳 → 福州 → 香港');

const entryFile = path.join(ROOT, 'src', 'main', 'java', 'dev', 'js', 'mtrheadlight',
    `Lted${MC.replace(/\./g, '')}.java`);
const entrySrc = fs.readFileSync(entryFile, 'utf8');
check(/GenericDecorOrder\.pin\(\)/.test(entrySrc), `${path.basename(entryFile)}: 调 GenericDecorOrder.pin()`);
for (const mod of ['RailingWallBlocks::register', 'RailingGlassBlocks::register',
    'DecorBlocks::register', 'PoleBlocks::register', 'RccPlatforms::register',
    'DepOnWallObjects::register', 'DepOnRoofObjects::register', 'DepPoleObjects::register',
    'XiamenTicketGates::register', 'EyecandyBlocks::register', 'LogoObjects::register']) {
    check(idx(entrySrc, mod) > 0, `入口: 注册了 ${mod.split('::')[0]}`);
    check(idx(entrySrc, mod) < idx(entrySrc, 'GenericDecorOrder.pin()'),
        `入口: ${mod.split('::')[0]} 排在通用页重排之前`);
}
check(idx(entrySrc, 'XiamenObjects.register()') < idx(entrySrc, 'RegionalTabs::register'),
    '入口: core/generic 页签先于地区页签');

check(/BUCKET_DASHBOARD = 0/.test(orderSrc) && /lted_dashboard/.test(orderSrc),
    'GenericDecorOrder: 仪表板第 0 桶');
check(/stacks\.sort\(Comparator\.comparingInt\(GenericDecorOrder::bucketOf\)\)/.test(orderSrc),
    'GenericDecorOrder: 稳定排序');
check(orderSrc.indexOf('path.startsWith("eyecandy_msd_corner_")')
    < orderSrc.indexOf('return BUCKET_EYECANDY'),
    'GenericDecorOrder: 转角栏杆先于「eyecandy_ 一律算通用 eyecandy」判断');

const langZh = JSON.parse(fs.readFileSync(
    path.join(res, 'assets', 'mtrlte', 'lang', 'zh_cn.json'), 'utf8'));
const langEn = JSON.parse(fs.readFileSync(
    path.join(res, 'assets', 'mtrlte', 'lang', 'en_us.json'), 'utf8'));
check(!('itemGroup.mtrlte.tools' in langZh) && !('itemGroup.mtrlte.tools' in langEn),
    'lang: 删掉 itemGroup.mtrlte.tools');
check(langZh['itemGroup.mtrlte.generic_decor'] === '通用装饰物件',
    'zh_cn generic_decor = 通用装饰物件');
check(langEn['itemGroup.mtrlte.generic_decor'] === 'Generic Decorations',
    'en_us generic_decor = Generic Decorations');
check(langZh['itemGroup.mtrlte.rcc_platform'] !== undefined, 'lang: 有 itemGroup.mtrlte.rcc_platform');

check(!fs.existsSync(path.join(res, 'assets', 'mtrlte', 'models', 'item', 'tab_tools.json')),
    '资源: 删掉 models/item/tab_tools.json');
check(!fs.existsSync(path.join(res, 'assets', 'mtrlte', 'textures', 'item', 'tab_tools.png')),
    '资源: 删掉 textures/item/tab_tools.png');

// ---------------------------------------------------------------- B. 数量
console.log('\nB. 页签件数');
const ICONS = new Set([
    'tab_core', 'tab_fuzhou', 'tab_shenzhen', 'tab_mtr_hk', 'tab_kcr', 'tab_mtr_corp',
    'tab_shenzhen_new', 'hk_mosaic_tile_icon', 'hk_mosaic_tile_icon3d',
]);
// 未挂页签、也没有方块用到的遗留物品模型（1.20.1 同样带着，不算缺件）。
const EXTRA_MODELS = new Set([
    'eyecandy_tianjin_rolling_shutter_corner',
    'eyecandy_tianjin_rolling_shutter_corner_bottom',
]);
const modelDir = path.join(res, 'assets', 'mtrlte', 'models', 'item');
const models = fs.readdirSync(modelDir).filter((f) => f.endsWith('.json'))
    .map((f) => f.replace(/\.json$/, ''));
const listed = new Set();
let total = 0;
for (const tab of order) {
    const ids = tabs[tab];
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
check(total === 194, '页签内条目总数 194', `实际 ${total}`);
check(listed.size === total, '条目无重复', `${listed.size} / ${total}`);

const unlisted = models.filter((m) => !listed.has(m) && !ICONS.has(m) && !EXTRA_MODELS.has(m));
check(unlisted.length === 0, '没有未挂页签的普通物品', unlisted.join(', ') || 'none');
check(models.length - ICONS.size - EXTRA_MODELS.size === total,
    '模型数 - 图标 - 遗留 = 页签条目数（资产与清单一致）',
    `${models.length} - ${ICONS.size} - ${EXTRA_MODELS.size} = ${models.length - ICONS.size - EXTRA_MODELS.size}`);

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
    'itemGroup.mtrlte.mtr_hk', 'itemGroup.mtrlte.rcc_platform', 'itemGroup.mtrlte.shenzhen',
].join(','), 'jar 页签标题键 = core/generic_decor/fuzhou/mtr_hk/rcc/shenzhen（没有 tools）',
jarTabKeys.join(','));
check(!names.some((n) => /tab_tools/.test(n)), 'jar 里没有 tab_tools 资源（模型 / 贴图）');

// 解包后按常量池字符串检索（比逐个 javap 快，且对字符串常量足够）
const os = require('os');
const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'tabcheck-'));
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
const refs = new Set();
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
        refs.add(path.relative(tmp, f).replace(/\\/g, '/').replace(/\.class$/, '').replace(/\//g, '.'));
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
    'dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlocks',
    'dev.js.mtrheadlight.logo.LogoObjects',
    'dev.js.mtrheadlight.railing.RailingWallBlocks',
    'dev.js.mtrheadlight.railing.RailingGlassBlocks',
    'dev.js.mtrheadlight.decor.DecorBlocks',
    'dev.js.mtrheadlight.xiamen.dep.DepOnWallObjects',
    'dev.js.mtrheadlight.xiamen.dep.DepOnRoofObjects',
    'dev.js.mtrheadlight.xiamen.dep.DepPoleObjects',
];
for (const cls of genericRetarget) {
    check(refs.has(cls), `jar 字节码 ${cls.split('.').pop()} 引用 GENERIC_DECOR_TAB_ID`);
}

// 页签图标物品：tab_core（core）与蓝色共享单车（generic）
const tabIconModels = [...ICONS].filter((k) => k.startsWith('tab_'));
for (const icon of tabIconModels) {
    check(names.includes(`assets/mtrlte/models/item/${icon}.json`), `jar 里有页签图标模型 ${icon}.json`);
    check(names.includes(`assets/mtrlte/textures/item/${icon}.png`), `jar 里有页签图标贴图 ${icon}.png`);
}

console.log('');
if (failures === 0) {
    console.log(`核对通过：106 / 61 / 11 / 3 / 10 / 3，共 194 件（MC ${MC}，柱子归 core，无 tools、无 nanputuo）。`);
    process.exit(0);
}
console.log(`核对失败：${failures} 项。`);
process.exit(1);
