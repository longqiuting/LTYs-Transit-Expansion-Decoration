#!/usr/bin/env node
/**
 * 1.19.2 平台层机械修复器（可重跑、幂等）。
 *
 * 1.19.2 的 Fabric 树没有 fabric-itemgroup-v1（那是 1.19.3+），页签走自带的
 * `dev.js.mtrheadlight.compat.FabricItemGroup` + `compat.ItemGroupEvents`
 * （内部落在 fabric-item-groups-v0 的 FabricItemGroupBuilder 上）。反编译后：
 *
 *   1. 页签：FabricItemGroup.builder(id).displayName(t).icon(i).build() → Reg.tab(id, t, i)
 *   2. 条目：ItemGroupEvents.modifyEntriesEvent(id).register(entries -> …) → Reg.tabEntries(id, entries -> …)
 *      （compat 版 register 是「立刻执行」，Forge 侧改成创造菜单构建时回放；语义等价）
 *   3. compat 两个类的整文件改写：原版引用 FabricItemGroupBuilder（Forge 没有），
 *      改成委托 Reg.tab / Reg.tabEntries，类名与内部类结构保持不变（类集对得上 Fabric jar）。
 *   4. import 清理：删掉 net.fabricmc.*；补 platform import。
 *
 * 用法：
 *   JAVA_GEN=<dir> node tools/fix-java-gen-192.js [--dry-run]
 */
'use strict';

const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const GEN = process.env.JAVA_GEN
  ? path.resolve(process.env.JAVA_GEN)
  : path.join(ROOT, 'forge-v1.19.2/src/main/java-gen');
const DRY = process.argv.includes('--dry-run');
const changed = [];

function walk(dir, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, out);
    else if (entry.name.endsWith('.java')) out.push(full);
  }
  return out;
}

function findClose(s, openIdx) {
  let depth = 0;
  let quote = null;
  for (let i = openIdx; i < s.length; i++) {
    const c = s[i];
    if (quote) {
      if (c === '\\') { i++; continue; }
      if (c === quote) quote = null;
      continue;
    }
    if (c === '"' || c === "'") { quote = c; continue; }
    if (c === '(') depth++;
    else if (c === ')') { depth--; if (depth === 0) return i; }
  }
  return -1;
}

/* 1) FabricItemGroup.builder(id).displayName(t).icon(i).build() → Reg.tab(id, t, i) */
function rewriteTabBuilder(src) {
  const NEEDLE = 'FabricItemGroup.builder(';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 200) {
    const open = i + 'FabricItemGroup.builder'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const id = src.slice(open + 1, close).trim();
    const rest = src.slice(close + 1);

    const tm = /^\s*\.(displayName|title)\(/.exec(rest);
    if (!tm) { i = close + 1; continue; }
    const tOpen = close + 1 + rest.indexOf('.') + 1 + tm[1].length;
    const tClose = findClose(src, tOpen);
    if (tClose < 0) break;
    const title = src.slice(tOpen + 1, tClose).trim();

    const afterTitle = src.slice(tClose + 1);
    if (!/^\s*\.icon\(/.test(afterTitle)) { i = close + 1; continue; }
    const iOpen = tClose + 1 + afterTitle.indexOf('.') + 1 + 'icon'.length;
    const iClose = findClose(src, iOpen);
    if (iClose < 0) break;
    const icon = src.slice(iOpen + 1, iClose).trim();

    const afterIcon = src.slice(iClose + 1);
    if (!/^\s*\.build\(\)/.test(afterIcon)) { i = close + 1; continue; }
    const end = iClose + 1 + afterIcon.indexOf('.build()') + '.build()'.length;

    const repl = `Reg.tab(${id}, ${title}, ${icon})`;
    src = src.slice(0, i) + repl + src.slice(end);
    i += repl.length;
  }
  return src;
}

/* 2) ItemGroupEvents.modifyEntriesEvent(id).register(arg) → Reg.tabEntries(id, arg) */
function rewriteTabEntries(src) {
  const NEEDLE = 'ItemGroupEvents.modifyEntriesEvent(';
  let i = 0;
  let guard = 0;
  while ((i = src.indexOf(NEEDLE, i)) !== -1 && guard++ < 500) {
    const open = i + 'ItemGroupEvents.modifyEntriesEvent'.length;
    const close = findClose(src, open);
    if (close < 0) break;
    const id = src.slice(open + 1, close).trim();
    const rest = src.slice(close + 1);
    if (!/^\s*\.register\(/.test(rest)) { i = close + 1; continue; }
    const rOpen = close + 1 + rest.indexOf('.register(') + '.register'.length;
    const rClose = findClose(src, rOpen);
    if (rClose < 0) break;
    const arg = src.slice(rOpen + 1, rClose).trim();
    const repl = `Reg.tabEntries(${id}, ${arg})`;
    src = src.slice(0, i) + repl + src.slice(rClose + 1);
    i += repl.length;
  }
  return src;
}

/* 3) compat 两个类：整文件改写成委托 Reg 的 Forge 版 */
const COMPAT_FABRIC_ITEM_GROUP = `package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tab}，类形状与 Fabric 树一致。 */
public final class FabricItemGroup {

    private FabricItemGroup() {
    }

    public static Builder builder(final ResourceLocation id) {
        return new Builder(id);
    }

    public static final class Builder {

        private final ResourceLocation id;
        private Component displayName;
        private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;

        private Builder(final ResourceLocation id) {
            this.id = id;
        }

        public Builder displayName(final Component name) {
            this.displayName = name;
            return this;
        }

        public Builder icon(final Supplier<ItemStack> icon) {
            this.icon = icon;
            return this;
        }

        public CreativeModeTab build() {
            return Reg.tab(this.id, this.displayName, this.icon);
        }
    }
}
`;

const COMPAT_ITEM_GROUP_EVENTS = `package dev.js.mtrheadlight.compat;

import dev.js.mtrheadlight.forge.platform.Reg;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** 1.19.2 兼容层（Forge 构建版）：委托 {@link Reg#tabEntries}，类形状与 Fabric 树一致。 */
public final class ItemGroupEvents {

    private ItemGroupEvents() {
    }

    public static ModifyEntries modifyEntriesEvent(final ResourceLocation id) {
        return new ModifyEntries(id);
    }

    public static final class ModifyEntries {

        private final ResourceLocation id;

        private ModifyEntries(final ResourceLocation id) {
            this.id = id;
        }

        public void register(final Consumer<Entries> appender) {
            Reg.tabEntries(this.id, entries -> appender.accept(new Entries(entries)));
        }
    }

    public static final class Entries {

        private final Reg.TabEntries entries;

        private Entries(final Reg.TabEntries entries) {
            this.entries = entries;
        }

        public void add(final Item item) {
            if (item != null) {
                this.entries.add(item);
            }
        }

        public void add(final Block block) {
            if (block != null) {
                add(block.asItem());
            }
        }

        public void add(final ItemStack stack) {
            this.entries.add(stack);
        }

        public List<ItemStack> getDisplayStacks() {
            return this.entries.getDisplayStacks();
        }
    }
}
`;

const FILE_OVERRIDES = {
  'dev/js/mtrheadlight/compat/FabricItemGroup.java': COMPAT_FABRIC_ITEM_GROUP,
  'dev/js/mtrheadlight/compat/ItemGroupEvents.java': COMPAT_ITEM_GROUP_EVENTS,
};

const PLATFORM = 'dev.js.mtrheadlight.forge.platform.';

function ensureImports(out) {
  const needed = [];
  if (/\bReg\./.test(out)) needed.push(`import ${PLATFORM}Reg;`);
  if (/\bTicks\./.test(out) && !out.includes('import ' + PLATFORM + 'Ticks;')) needed.push(`import ${PLATFORM}Ticks;`);
  for (const imp of needed) {
    if (out.includes(imp)) continue;
    const nl = out.indexOf('\n');
    out = out.slice(0, nl + 1) + imp + '\n' + out.slice(nl + 1);
  }
  return out;
}

function transform(src) {
  let out = src;
  out = rewriteTabBuilder(out);
  out = rewriteTabEntries(out);
  // 删掉纯 Fabric 的 import（compat 自己的 import 保留：那是本模块的类）
  out = out.replace(/^import net\.fabricmc\.[^\n]*\r?\n/gm, '');
  out = out.replace(/^import dev\.js\.mtrheadlight\.compat\.ItemGroupEvents;\r?\n/gm, '');
  out = out.replace(/^import dev\.js\.mtrheadlight\.compat\.FabricItemGroup;\r?\n/gm, '');
  return ensureImports(out);
}

for (const file of walk(GEN)) {
  const rel = path.relative(GEN, file).replace(/\\/g, '/');
  const before = fs.readFileSync(file, 'utf8');
  let after;
  if (FILE_OVERRIDES[rel] !== undefined) {
    after = FILE_OVERRIDES[rel];
  } else if (rel.includes('/compat/')) {
    after = before; // compat 下其它类原样
  } else {
    after = transform(before);
  }
  if (after === before) continue;
  if (!DRY) fs.writeFileSync(file, after, 'utf8');
  changed.push(rel);
}

console.log(`${DRY ? '[dry-run] ' : ''}${changed.length} file(s) rewritten`);
for (const rel of changed) console.log(`  ${rel}`);
