#!/usr/bin/env node
// 1.20.1 -> 1.19.4 机械性改写（第三/四批：PIDS、售票机、饮料机、充电宝、时钟、港铁、贴墙标）。
//
// 只做「同一语义、不同写法」的替换；凡是需要改结构的都不在这里做。
//   1. AbstractBlock.Settings.create()            -> Settings.of(Material.X)   （1.19.4 没有 create）
//   2. RegistryKey.of(RegistryKeys.ITEM_GROUP, X) -> X                        （1.19.4 的 ItemGroupEvents 收 Identifier）
//   3. Registry.register(Registries.ITEM_GROUP, id, FabricItemGroup.builder()...)
//                                                 -> FabricItemGroup.builder(id)...   （页签不在注册表里）
//   4. ServerPlayerEntity#getServerWorld()        -> getWorld()
'use strict';

const fs = require('fs');
const path = require('path');

const root = path.resolve(__dirname, '..', 'src', 'main', 'java', 'dev', 'js', 'mtrheadlight');

/** 每个文件用哪个 Material（null = 不碰，交给人工）。 */
const MATERIAL = {
  'clock/ClockBlock.java': 'WOOD',
  'region/fuzhou/FuzhouMachines.java': 'METAL',
  'region/hk/HkDestinationLights.java': 'METAL',
  'region/hk/HkMosaicTiles.java': 'STONE',
  'region/RegionalLogos.java': 'METAL',
  'region/RegionalMachines.java': 'METAL',
  'xiamen/charger/ChargerObjects.java': 'METAL',
  'xiamen/drinks/DrinksMachineObjects.java': 'METAL',
  'xiamen/machine/XiamenMachines.java': 'METAL',
  'xiamen/pids/PidsXiamenObjects.java': 'METAL',
  'xiamen/pids/PsdLcdObjects.java': 'METAL',
  'xiamen/sign/StationSignObjects.java': 'METAL',
  'xiamen/sign/WallSignObjects.java': 'METAL',
};

function walk(dir, out) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out);
    else if (e.name.endsWith('.java')) out.push(p);
  }
  return out;
}

let touched = 0;
for (const file of walk(root, [])) {
  const rel = path.relative(root, file).replace(/\\/g, '/');
  let text = fs.readFileSync(file, 'utf8');
  const before = text;

  // 1. Settings.create()
  if (MATERIAL[rel]) {
    if (text.includes('AbstractBlock.Settings.create()')) {
      text = text.replace(/AbstractBlock\.Settings\.create\(\)/g,
        `AbstractBlock.Settings.of(Material.${MATERIAL[rel]})`);
      if (!/import net\.minecraft\.block\.Material;/.test(text)) {
        text = text.replace(/(import net\.minecraft\.block\.AbstractBlock;)/,
          '$1\nimport net.minecraft.block.Material;');
      }
    }
  }

  // 2. ItemGroupEvents 的 RegistryKey 包装
  text = text.replace(/RegistryKey\.of\(\s*RegistryKeys\.ITEM_GROUP,\s*([A-Za-z0-9_.]+(?:\(\))?)\s*\)/g, '$1');

  // 4. getServerWorld()
  text = text.replace(/\.getServerWorld\(\)/g, '.getWorld()');

  if (text !== before) {
    fs.writeFileSync(file, text);
    touched++;
    console.log(`改: ${rel}`);
  }
}
console.log(`共 ${touched} 个文件`);
