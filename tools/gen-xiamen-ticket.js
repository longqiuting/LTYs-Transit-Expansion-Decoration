// 厦门地铁售票机：把 Blockbench 素材转成 rawmodels/（运行时网格），并拷贴图。
//
// 用法: node tools/gen-xiamen-ticket.js
//   C:\Users\AD\Desktop\素材\厦门地铁售票机\amtr_ticket_{bottom,top}.json
//   → v1.20.1/src/main/resources/assets/mtrlte/rawmodels/xiamen_ticket_{bottom,top}.json
//
// 说明：
//   * 素材 UV 已经是 0..16 空间（texture_size 只是元数据），直接沿用；
//   * 20° 的单轴旋转原版模型吃不下，rawmodels 运行时照着算（RawModelJson 支持任意单轴 / 三轴）；
//   * top 里的 screen 元素原样留在本体里（给文字垫底），屏幕文字由渲染器另画一层；
//   * 贴图原图直拷、不缩放；关机贴图沿用 amtr_ticket_closed。
const fs = require('fs');
const path = require('path');

const SRC = 'C:/Users/AD/Desktop/素材/厦门地铁售票机';
const ROOT = path.resolve(__dirname, '..');
const RAW = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte/rawmodels');
const TEX = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte/textures/block');

const TEX_NAME = 'textures/block/amtr_ticket';

function convert(file, outName) {
  const m = JSON.parse(fs.readFileSync(path.join(SRC, file), 'utf8'));
  const out = {
    textures: { 0: TEX_NAME, particle: TEX_NAME },
    texture_size: [16, 16],
    elements: m.elements.map((e) => {
      const faces = {};
      for (const [k, v] of Object.entries(e.faces || {})) {
        const f = { uv: v.uv, texture: '#0' };
        if (v.cullface) f.cullface = v.cullface;
        if (v.rotation) f.rotation = v.rotation;
        if (v.tintindex !== undefined) f.tintindex = v.tintindex;
        faces[k] = f;
      }
      const el = { from: e.from, to: e.to, faces };
      if (e.rotation) el.rotation = e.rotation;
      if (e.shade !== undefined) el.shade = e.shade;
      return el;
    }),
  };
  fs.writeFileSync(path.join(RAW, outName + '.json'), JSON.stringify(out, null, 2) + '\n');
  const faces = out.elements.reduce((n, e) => n + Object.keys(e.faces).length, 0);
  console.log(`${outName}: elements=${out.elements.length} faces=${faces}`);
}

convert('amtr_ticket_bottom.json', 'xiamen_ticket_bottom');
convert('amtr_ticket_top.json', 'xiamen_ticket_top');

for (const png of ['amtr_ticket.png', 'amtr_ticket_closed.png']) {
  fs.copyFileSync(path.join(SRC, png), path.join(TEX, png));
  console.log(`copied ${png}`);
}
