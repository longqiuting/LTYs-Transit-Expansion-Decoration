#!/usr/bin/env node
/**
 * 2026-12 三批改动同步器（幂等）：把 v1.20.1 Fabric 的三批改动落到 Forge 的 java-gen。
 *
 *   A. 深圳方向徽标：ShenzhenDirectionArrow 的 BADGE_SIDE_RATIO → BADGE_CJK_RATIO(0.32) /
 *      BADGE_EN_RATIO(0.20) + 墨迹堆叠居中。这个类是纯 AWT（不引用 MC / MTR），
 *      所以直接以 common/ 那份为准整体覆盖 java-gen 的副本。
 *   B. BRT「站」后缀全局开关：PidsXiamenSettings#hideStationSuffix（默认 false）+
 *      PidsXiamenRenderer#renderBrtRows 换模板 key gui.mtrlte.pids.bound_for_station_plain +
 *      设置页第 4 行开关（opt.xpids.stationSuffix.on/off）。
 *   C. 半高玻璃正反面：
 *      · 1.20.1（MTR 3.6.6.1，与 Fabric 1.20.1 同代）—— 整个渲染器按 Fabric 版重写
 *        （正面分段 + 背面每格厦门款站名板 + 不调 super），文件在 tools/forge-sync/。
 *      · 三个旧版（MTR 3.2.2）—— 正面本来就三档全自绘，只补「背面每格厦门款站名板」。
 *      · ShenzhenRouteCache 补 xiamenStationPanel / xiamenStationName（旧树缺）。
 *
 * java-gen 是生成物（tools/remap-to-mojmap.sh 会覆盖），所以这些修复放在脚本里：
 * 重跑管线后 → node tools/fix-java-gen*.js 会调用本模块复原同样结果。
 *
 * 用法：
 *   node tools/sync-batch-3.js <java-gen 目录>
 *   JAVA_GEN=<dir> node tools/sync-batch-3.js
 */
'use strict';
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const COMMON_ARROW = path.join(ROOT, 'common/src/main/java/dev/js/mtrheadlight/xiamen/ShenzhenDirectionArrow.java');
const FORGE201_GLASS = path.join(__dirname, 'forge-sync/XiamenApgGlassRenderer.forge201.java');

const P = 'dev/js/mtrheadlight/xiamen';
const REL = {
  arrow: `${P}/ShenzhenDirectionArrow.java`,
  glass: `${P}/XiamenApgGlassRenderer.java`,
  cache: `${P}/sz/ShenzhenRouteCache.java`,
  settings: `${P}/pids/PidsXiamenSettings.java`,
  screen: `${P}/pids/PidsXiamenSettingsScreen.java`,
  pids: `${P}/pids/PidsXiamenRenderer.java`,
};

function readIf(p) {
  return fs.existsSync(p) ? fs.readFileSync(p, 'utf8') : null;
}
function lf(s) {
  return s.split('\r\n').join('\n');
}
function withEol(s, eol) {
  return eol === '\r\n' ? s.split('\n').join('\r\n') : s;
}

module.exports = function syncBatch3(genDir, opts) {
  const gen = path.resolve(genDir);
  const dry = !!(opts && opts.dryRun);
  const changed = [];
  const skipped = [];

  function save(rel, before, after, why) {
    if (before === after) return false;
    if (!dry) fs.writeFileSync(path.join(gen, rel), after, 'utf8');
    changed.push(`${rel}  (${why})`);
    return true;
  }
  function edit(rel, fn) {
    const raw = readIf(path.join(gen, rel));
    if (raw == null) {
      skipped.push(`${rel}（树里没有）`);
      return;
    }
    const eol = raw.indexOf('\r\n') >= 0 ? '\r\n' : '\n';
    const before = lf(raw);
    const after = fn(before);
    save(rel, before, after == null ? before : after, 'sync-batch-3');
  }
  function insertAfter(s, anchor, add) {
    if (s.includes(add)) return s; // 幂等：已经加过
    const i = s.indexOf(anchor);
    return i < 0 ? s : s.slice(0, i + anchor.length) + add + s.slice(i + anchor.length);
  }
  function insertBefore(s, anchor, add) {
    if (s.includes(add)) return s;
    const i = s.indexOf(anchor);
    return i < 0 ? s : s.slice(0, i) + add + s.slice(i);
  }
  /** 只在 marker 还没出现时插一次（部分已应用的树也能补齐，重复跑不叠加）。 */
  function once(s, marker, fn) {
    return s.includes(marker) ? s : fn(s);
  }

  /* ==================== A. 深圳徽标字号（纯 AWT，整体以 common 为准） ==================== */
  {
    const target = path.join(gen, REL.arrow);
    const src = readIf(COMMON_ARROW);
    if (readIf(target) != null && src != null) {
      const eol = (readIf(target) || '').indexOf('\r\n') >= 0 ? '\r\n' : '\n';
      const want = withEol(lf(src), eol);
      const have = readIf(target);
      if (have !== want) {
        if (!dry) fs.writeFileSync(target, want, 'utf8');
        changed.push(`${REL.arrow}  (BADGE_CJK_RATIO 0.32 / BADGE_EN_RATIO 0.20 + 墨迹堆叠居中，取自 common)`);
      }
    } else {
      skipped.push(`${REL.arrow}（没有 common 源或树里没有副本）`);
    }
  }

  /* ==================== B. BRT「站」后缀全局开关 ==================== */
  edit(REL.settings, function (s) {
    s = once(s, 'private static volatile boolean hideStationSuffix;', function (t) {
      return insertAfter(t,
        '   private static volatile boolean forceAdSet;\n',
        '   /** BRT 竖排框「开往 X 站」里的「站」显不显示（默认 false = 显示）。只换模板，不裁站名。 */\n' +
        '   private static volatile boolean hideStationSuffix;\n');
    });
    s = once(s, 'public static boolean hideStationSuffix()', function (t) {
      return insertAfter(t,
        '   public static void setLineStrip(boolean on) {\n' +
        '      lineStrip = on;\n' +
        '      save();\n' +
        '   }\n',
        '\n' +
        '   /** PIDS 站名结尾的「站」/ Station 隐不隐藏（默认 false = 显示）。 */\n' +
        '   public static boolean hideStationSuffix() {\n' +
        '      load();\n' +
        '      return hideStationSuffix;\n' +
        '   }\n\n' +
        '   public static void setHideStationSuffix(boolean on) {\n' +
        '      hideStationSuffix = on;\n' +
        '      save();\n' +
        '   }\n');
    });
    s = once(s, 'bool(json, "hideStationSuffix"', function (t) {
      return insertAfter(t,
        '                     lineStrip = bool(json, "lineStrip", lineStrip);\n',
        '                     hideStationSuffix = bool(json, "hideStationSuffix", hideStationSuffix);\n');
    });
    s = once(s, 'json.addProperty("hideStationSuffix"', function (t) {
      return insertAfter(t,
        '         json.addProperty("lineStrip", lineStrip);\n',
        '         json.addProperty("hideStationSuffix", hideStationSuffix);\n');
    });
    return s;
  });

  edit(REL.pids, function (s) {
    if (s.includes('bound_for_station_plain')) return s;
    const lines = s.split('\n');
    for (let i = 0; i < lines.length; i++) {
      const line = lines[i];
      if (line.indexOf('gui.mtrlte.pids.bound_for_station') < 0 || line.indexOf('drawFlow') < 0) continue;
      const indent = line.slice(0, line.length - line.trimStart().length);
      const translator = /new TranslatableComponent\(/.test(line)
        ? 'new TranslatableComponent'
        : 'Component.translatable';
      const replaced = line
        .replace(/Component\.translatable\("gui\.mtrlte\.pids\.bound_for_station", new Object\[\]\{destination\}\)\.getString\(\)/, 'boundFor')
        .replace(/\(new TranslatableComponent\("gui\.mtrlte\.pids\.bound_for_station", new Object\[\]\{destination\}\)\)\.getString\(\)/, 'boundFor');
      if (replaced === line) return s; // 形态不认，宁可不改
      const head = indent + 'String boundFor = ' + translator +
        '(PidsXiamenSettings.hideStationSuffix() ? "gui.mtrlte.pids.bound_for_station_plain" : "gui.mtrlte.pids.bound_for_station", ' +
        'new Object[]{destination}).getString();';
      lines.splice(i, 1, head, replaced);
      return lines.join('\n');
    }
    return s;
  });

  edit(REL.screen, function (s) {
    if (s.includes('stationSuffix')) return s;
    // 1) 行数：1.20.1 / 1.19.4 / 1.19.2 都是 3 行 → 4；1.18.2 已经是 4。
    s = s.replace(/(private static final int ROWS = )(\d+);/, function (m, a, n) {
      return a + Math.max(4, parseInt(n, 10)) + ';';
    });
    // 2) 固定高度的两块（1.19.2 的 block = 70）跟着行数走。
    s = s.replace(/int block = 70;/, 'int block = ROWS * 25 - 5;');
    // 3) 第四行开关：插在「返回」按钮之前。
    const row =
      '      y += 25;\n' +
      '      // 标签写的是「现在是什么」：开关开（true）= 隐藏「站」，所以跟别的行反过来取键。\n' +
      '      this.addButton(y, () -> tr(PidsXiamenSettings.hideStationSuffix() ? "opt.xpids.stationSuffix.off" : "opt.xpids.stationSuffix.on"), (b) -> {\n' +
      '         PidsXiamenSettings.setHideStationSuffix(!PidsXiamenSettings.hideStationSuffix());\n' +
      '         this.reinit();\n' +
      '      });\n';
    return insertBefore(s, '      int fy = this.height - 34;', row);
  });

  /* ==================== C. 半高玻璃正反面 ==================== */
  // C-0. ShenzhenRouteCache：补 xiamenStationPanel / xiamenStationName（旧树缺）。
  edit(REL.cache, function (s) {
    if (s.includes('xiamenStationPanel')) return s;
    s = insertAfter(s,
      "   private static final char KIND_DIRECTION = 'd';\n",
      "   /** 部件：站名板（不依赖线路数据，只读本站站名）。 */\n" +
      "   private static final char KIND_NAME = 'n';\n");
    s = insertBefore(s,
      '   private static ResourceLocation get(',
      '   /** 厦门款「本站站名」段：白底 + 中文大 + 英文小（XiamenDirectionPanel#paint），缓存键带品牌 xm。 */\n' +
      '   public static ResourceLocation xiamenStationPanel(long platformId, int direction, float aspectRatio, boolean transparent) {\n' +
      '      return get(BRAND_XIAMEN, \'t\', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> XiamenDirectionPanel.paint(data.currentCjk, data.currentEn, aspect));\n' +
      '   }\n\n' +
      '   /** 厦门款站名板（不依赖线路数据）：只要站台能对应到车站就一定有图；玻璃正面 / 背面共用。 */\n' +
      '   public static ResourceLocation xiamenStationName(long platformId, float aspectRatio, boolean transparent) {\n' +
      '      return get(BRAND_XIAMEN, \'n\', platformId, 0, aspectRatio, transparent, false, (data, dir, aspect, clear) -> {\n' +
      '         Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);\n' +
      '         if (station == null || station.name == null || station.name.isEmpty()) {\n' +
      '            return null;\n' +
      '         } else {\n' +
      '            return XiamenDirectionPanel.paint(XiamenStripPainter.cjkPart(station.name), XiamenStripPainter.enPart(station.name), aspect);\n' +
      '         }\n' +
      '      });\n' +
      '   }\n\n');
    // get(...) 多一个 needsRouteData：画家拿到 null 也能画（站名板）。
    s = s.replace(/(private static ResourceLocation get\(String brand, char kind, long platformId, int direction, float aspectRatio, boolean transparent)(, ShenzhenRouteCache\.Painter painter\))/,
      '$1, boolean needsRouteData$2');
    // 已有 5 个调用点补 true。
    s = s.replace(/, transparent, \(data, dir, aspect, clear\) ->/g, ', transparent, true, (data, dir, aspect, clear) ->');
    // 取数据那一段改成按 needsRouteData 分支。
    s = s.replace(
      '               ShenzhenRouteData data = ShenzhenRouteData.load(platformId);\n' +
      '               if (data == null) {\n' +
      '                  return null;\n' +
      '               } else if (kind != \'t\' && !data.hasRoute()) {\n' +
      '                  return null;\n' +
      '               } else {\n',
      '               ShenzhenRouteData data;\n' +
      '               if (needsRouteData) {\n' +
      '                  data = ShenzhenRouteData.load(platformId);\n' +
      '                  if (data == null) {\n' +
      '                     return null;\n' +
      '                  }\n\n' +
      '                  if (kind != \'t\' && !data.hasRoute()) {\n' +
      '                     return null;\n' +
      '                  }\n' +
      '               } else {\n' +
      '                  data = null;\n' +
      '               }\n\n' +
      '               {\n');
    // 导入：站名板要 ClientData / Station / XiamenDirectionPanel / XiamenStripPainter。
    for (const imp of [
      'import dev.js.mtrheadlight.xiamen.XiamenDirectionPanel;',
      'import dev.js.mtrheadlight.xiamen.XiamenStripPainter;',
      'import mtr.client.ClientData;',
      'import mtr.data.Station;',
    ]) {
      if (!s.includes(imp + '\n')) {
        s = s.replace(/(import dev\.js\.mtrheadlight\.xiamen\.XiamenDirectionArrow;\n)/, '$1' + imp + '\n');
      }
    }
    return s;
  });

  // C-1. 玻璃渲染器。
  {
    const raw = readIf(path.join(gen, REL.glass));
    if (raw == null) {
      skipped.push(`${REL.glass}（树里没有）`);
    } else {
      const eol = raw.indexOf('\r\n') >= 0 ? '\r\n' : '\n';
      const s = lf(raw);
      if (s.includes('XM_DIRECTION')) {
        // 1.20.1（MTR 3.6.6.1）：整份按 Fabric 版重写。
        const want = withEol(lf(fs.readFileSync(FORGE201_GLASS, 'utf8')), eol);
        if (raw !== want) {
          if (!dry) fs.writeFileSync(path.join(gen, REL.glass), want, 'utf8');
          changed.push(`${REL.glass}  (正面分段 + 背面每格厦门款站名板 + 不调 super，按 1.20.1 版重写)`);
        }
      } else {
        // 三个旧版（MTR 3.2.2）：正面已三档全自绘，只补背面站名板。
        edit(REL.glass, function (t) {
          if (t.includes('drawBackStationName')) return t;
          // 厦门分支
          t = insertBefore(t,
            '                  this.renderColorStrip(storedMatrixTransformations, platformId, state, facing, color, light);\n' +
            '                  return;\n',
            '                  // 背面（玻璃另一侧）：每一格都画厦门款站名板，与正面是什么段无关。\n' +
            '                  this.drawBackStationName(storedMatrixTransformations, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);\n\n');
          // 深圳分支
          t = insertBefore(t,
            '            this.renderColorStrip(stored, platformId, state, facing, color, light);\n' +
            '         }\n' +
            '      }\n' +
            '   }\n\n' +
            '   private void drawPanel(',
            '            // 背面（玻璃另一侧）：每一格都画厦门款站名板。\n' +
            '            this.drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);\n\n');
          // drawPanel：加 back 版本 + drawBackStationName。
          const oldPanel =
            '   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {\n' +
            '      RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {\n' +
            '         stored.transform(matrices);\n' +
            '         IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, 0.0F, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, 0.0F, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);\n' +
            '         matrices.popPose();\n' +
            '      });\n' +
            '   }\n';
          const newPanel =
            '   /** 玻璃背面那一层：每一格都画厦门款站名板（z = 0.125，左右切片与 u 一起对调 → 字是正的）。 */\n' +
            '   private void drawBackStationName(StoredMatrixTransformations stored, long platformId, float aspect, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {\n' +
            '      ResourceLocation back = ShenzhenRouteCache.xiamenStationPanel(platformId, 0, aspect, false);\n' +
            '      if (back != null) {\n' +
            '         this.drawPanel(stored, back, leftBlocks, rightBlocks, facing, color, light, width, true);\n' +
            '      }\n\n' +
            '   }\n\n' +
            '   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {\n' +
            '      this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width, false);\n' +
            '   }\n\n' +
            '   /** 画一层面板：正面（z = 0）或背面（z = 0.125，左右切片与 u 一起对调）。 */\n' +
            '   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width, boolean back) {\n' +
            '      float z = back ? 0.125F : 0.0F;\n' +
            '      RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {\n' +
            '         stored.transform(matrices);\n' +
            '         if (back) {\n' +
            '            IDrawing.drawTexture(matrices, vertexConsumer, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), this.topPadding, z, leftBlocks == 0 ? this.sidePadding : 0.0F, 1.0F - this.bottomPadding, z, ((float)rightBlocks - (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)leftBlocks + (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);\n' +
            '         } else {\n' +
            '            IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, z, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, z, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);\n' +
            '         }\n\n' +
            '         matrices.popPose();\n' +
            '      });\n' +
            '   }\n';
          if (t.includes(oldPanel)) t = t.replace(oldPanel, newPanel);
          return t;
        });
      }
    }
  }

  return { changed, skipped };
};

if (require.main === module) {
  const gen = process.argv[2] || process.env.JAVA_GEN;
  if (!gen) {
    console.error('用法：node tools/sync-batch-3.js <java-gen 目录>');
    process.exit(2);
  }
  const r = module.exports(gen, { dryRun: process.argv.includes('--dry-run') });
  console.log(`${process.argv.includes('--dry-run') ? '[dry-run] ' : ''}${r.changed.length} file(s) updated`);
  for (const c of r.changed) console.log('  ' + c);
  for (const s of r.skipped) console.log('  skipped: ' + s);
}
