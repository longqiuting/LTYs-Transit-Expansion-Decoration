#!/usr/bin/env node
// 把 v1.19.4/src 整体同步到 v1.19.2/src（保留 1.19.2 独有的 compat/ 层）。
//
// 用法（在仓库根或任意目录跑都行）：node v1.19.2/tools/sync-src-1192.js
'use strict';
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..', '..');
const SRC = path.join(ROOT, 'v1.19.4', 'src');
const DST = path.join(ROOT, 'v1.19.2', 'src');
const KEEP = path.join('main', 'java', 'dev', 'js', 'mtrheadlight', 'compat');

// 先备份 compat 到一个临时目录
const TMP = path.join(ROOT, 'v1.19.2', '.compat-backup');
fs.rmSync(TMP, { recursive: true, force: true });
fs.cpSync(path.join(DST, KEEP), TMP, { recursive: true });

fs.rmSync(DST, { recursive: true, force: true });
fs.cpSync(SRC, DST, { recursive: true });
fs.cpSync(TMP, path.join(DST, KEEP), { recursive: true });
fs.rmSync(TMP, { recursive: true, force: true });

// 入口类改名 Lted1194 → Lted1192
const dir = path.join(DST, 'main', 'java', 'dev', 'js', 'mtrheadlight');
fs.renameSync(path.join(dir, 'Lted1194.java'), path.join(dir, 'Lted1192.java'));
const entry = path.join(dir, 'Lted1192.java');
fs.writeFileSync(entry, fs.readFileSync(entry, 'utf8').replace(/Lted1194/g, 'Lted1192'));

// fabric.mod.json：用 1.19.2 自己的（版本 / 入口 / client 列表），不照抄 1.19.4 的
const modJson = path.join(DST, 'main', 'resources', 'fabric.mod.json');
const mod = JSON.parse(fs.readFileSync(modJson, 'utf8'));
mod.name = "LTY's Transit Expansion Decoration (1.19.2)";
mod.description = 'LTY\u2019s Transit Expansion Decoration（LTED）1.19.2 版本。内容：厦门地铁 1/2/3/4/6 号线 + 深圳地铁的屏蔽门（全高 PSD + 半高 APG，含深圳无线路图玻璃），以及 PSL 就地控制盘、紧急停车按钮、安全出口标志、方速屏蔽门的搬运版（BRT 低 / 高滑动门、BRT 玻璃、MTR 低 / 迪士尼 / 上海电动栏杆 / 上海屏蔽门端门），外加 PIDS / 售票机 / 饮料机 / 充电宝 / 时钟 / 港铁马赛克与到站灯 / 地区 logo / 贴墙标 / eyecandy / 扶手栏杆 / 柱子 / 大理石 / 发车倒数器 / 闸机。';
mod.entrypoints.main = ['dev.js.mtrheadlight.Lted1192'];
mod.depends.minecraft = '~1.19.2';
fs.writeFileSync(modJson, JSON.stringify(mod, null, 2) + '\n');
console.log('synced');
