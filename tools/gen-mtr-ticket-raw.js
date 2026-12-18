// 港铁新售票机：把新素材转成 rawmodels/（运行时网格），并拷贝贴图。
// 用法: node tools/gen-mtr-ticket-raw.js
//   C:\Users\AD\Desktop\素材\港铁新售票机\new_ticket_machine_{bottom,top}.json
//   → v1.20.1/src/main/resources/assets/mtrlte/rawmodels/mtr_ticket_{bottom,top}.json
// 说明：bottom.json 现在把整台（bottom + top）都放在一个文件里（groups: bottom / top），
//       这里只取 bottom 组；上段用 top.json（它本来就是 0..16 局部坐标，含 screen 元素）。
const fs = require('fs');
const path = require('path');

const SRC = 'C:/Users/AD/Desktop/素材/港铁新售票机';
const ROOT = path.resolve(__dirname, '..');
const RAW = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte/rawmodels');
const TEX = path.join(ROOT, 'v1.20.1/src/main/resources/assets/mtrlte/textures/block');

const TEX_NAME = 'textures/block/ticket_machine_mtr';

function convert(elements, outName) {
  const out = {
    textures: { 0: TEX_NAME, particle: TEX_NAME },
    texture_size: [16, 16],
    elements: elements.map((e) => {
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
  const faceCount = out.elements.reduce((n, e) => n + Object.keys(e.faces).length, 0);
  console.log(`${outName}: elements=${out.elements.length} faces=${faceCount}`);
}

const bottom = JSON.parse(fs.readFileSync(path.join(SRC, 'new_ticket_machine_bottom.json'), 'utf8'));
const top = JSON.parse(fs.readFileSync(path.join(SRC, 'new_ticket_machine_top.json'), 'utf8'));

let bottomElements = bottom.elements;
const groups = bottom.groups || [];
const bottomGroup = groups.find((g) => g && g.name === 'bottom');
if (bottomGroup && Array.isArray(bottomGroup.children)) {
  const ids = bottomGroup.children.filter((c) => typeof c === 'number');
  bottomElements = ids.map((i) => bottom.elements[i]).filter(Boolean);
}

convert(bottomElements, 'mtr_ticket_bottom');
convert(top.elements, 'mtr_ticket_top');

for (const png of ['new_ticket_machine.png', 'new_ticket_machine_off.png']) {
  const dest = png.endsWith('_off.png') ? 'ticket_machine_mtr_off.png' : 'ticket_machine_mtr.png';
  fs.copyFileSync(path.join(SRC, png), path.join(TEX, dest));
  console.log(`copied ${png} -> ${dest}`);
}
