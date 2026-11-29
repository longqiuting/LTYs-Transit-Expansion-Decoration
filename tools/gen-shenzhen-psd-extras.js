#!/usr/bin/env node
/*
 * 深圳地铁屏蔽门的两件事：
 *   1) 物品栏图标（素材给的 amtr_1_*.png → item/，并写 6 个 item 模型）
 *   2) 红色门灯贴图（把现有橙色门灯 / 白光门灯染成红色，文件名按 _sz / _red 规则）
 *
 * 门灯命名规则（跟 XiamenTextures 的替换规则一致）：
 *   · 全高 PSD：mtr:textures/block/light_on.png  → mtrlte:block/light_on_sz.png
 *   · 半高 APG：apg_door_light_on_<color>.png     → apg_door_light_on_red.png
 */
'use strict';
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const VER = process.argv[2] || 'v1.20.1';
const ITEM_SRC = process.env.ITEM_SRC || 'C:/Users/AD/Desktop/素材/深圳地铁屏蔽门物品栏贴图';
const RES = path.join(VER, 'src/main/resources/assets/mtrlte');
const TEX_BLOCK = path.join(RES, 'textures/block');
const TEX_ITEM = path.join(RES, 'textures/item');
const MODEL_ITEM = path.join(RES, 'models/item');

// ---------------------------------------------------------------- 1) 物品栏图标
const ITEMS = [
  ['amtr_1_psd_door_1.png', 'psd_door_shenzhen'],
  ['amtr_1_psd_glass_1.png', 'psd_glass_shenzhen'],
  ['amtr_1_psd_glass_end_1.png', 'psd_end_shenzhen'],
  ['amtr_1_apg_door.png', 'apg_door_shenzhen'],
  ['amtr_1_apg_glass.png', 'apg_glass_shenzhen'],
  ['amtr_1_apg_glass_end.png', 'apg_end_shenzhen'],
];

for (const [src, id] of ITEMS) {
  const from = path.join(ITEM_SRC, src);
  if (!fs.existsSync(from)) {
    console.error('!! 缺物品栏素材（跳过）', from);
    continue;
  }
  const texName = id.replace(/^psd_|^apg_/, '');
  const texId = `sz_${id}`;
  fs.copyFileSync(from, path.join(TEX_ITEM, `${texId}.png`));
  fs.writeFileSync(path.join(MODEL_ITEM, `${id}.json`), JSON.stringify({
    parent: 'item/generated',
    textures: { layer0: `mtrlte:item/${texId}` },
  }, null, 2) + '\n');
  console.log('item', id, '<-', texName || src);
}

// ---------------------------------------------------------------- 2) 红色门灯
// 读 PNG → 乘色 → 写回（只处理 8 位 RGBA/RGB、无隔行的常见方块贴图）
function decodePng(buf) {
  let pos = 8;
  let width = 0, height = 0, colorType = 6, bitDepth = 8;
  const idat = [];
  while (pos < buf.length) {
    const len = buf.readUInt32BE(pos);
    const type = buf.toString('ascii', pos + 4, pos + 8);
    const data = buf.subarray(pos + 8, pos + 8 + len);
    if (type === 'IHDR') {
      width = data.readUInt32BE(0);
      height = data.readUInt32BE(4);
      bitDepth = data[8];
      colorType = data[9];
    } else if (type === 'IDAT') {
      idat.push(data);
    } else if (type === 'IEND') {
      break;
    }
    pos += 12 + len;
  }
  if (bitDepth !== 8) throw new Error('只支持 8 位深度');
  const channels = colorType === 6 ? 4 : colorType === 2 ? 3 : colorType === 4 ? 2 : 1;
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const stride = width * channels;
  const out = Buffer.alloc(stride * height);
  let prev = Buffer.alloc(stride);
  for (let y = 0; y < height; y++) {
    const filter = raw[y * (stride + 1)];
    const line = raw.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1));
    const cur = Buffer.alloc(stride);
    for (let x = 0; x < stride; x++) {
      const a = x >= channels ? cur[x - channels] : 0;
      const b = prev[x];
      const c = x >= channels ? prev[x - channels] : 0;
      let v = line[x];
      switch (filter) {
        case 1: v += a; break;
        case 2: v += b; break;
        case 3: v += (a + b) >> 1; break;
        case 4: {
          const p = a + b - c;
          const pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
          v += (pa <= pb && pa <= pc) ? a : (pb <= pc ? b : c);
          break;
        }
        default: break;
      }
      cur[x] = v & 0xFF;
    }
    cur.copy(out, y * stride);
    prev = cur;
  }
  return { width, height, channels, pixels: out };
}

function encodePng(width, height, channels, pixels) {
  const colorType = channels === 4 ? 6 : channels === 3 ? 2 : channels === 2 ? 4 : 0;
  const stride = width * channels;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0;
    pixels.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const idat = zlib.deflateSync(raw, { level: 9 });
  const chunk = (type, data) => {
    const out = Buffer.alloc(12 + data.length);
    out.writeUInt32BE(data.length, 0);
    out.write(type, 4, 'ascii');
    data.copy(out, 8);
    out.writeUInt32BE(crc32(Buffer.concat([Buffer.from(type, 'ascii'), data])) >>> 0, 8 + data.length);
    return out;
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = colorType;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]),
    chunk('IHDR', ihdr),
    chunk('IDAT', idat),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

let CRC_TABLE = null;
function crc32(buf) {
  if (!CRC_TABLE) {
    CRC_TABLE = new Int32Array(256);
    for (let n = 0; n < 256; n++) {
      let c = n;
      for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1;
      CRC_TABLE[n] = c;
    }
  }
  let c = -1;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xFF] ^ (c >>> 8);
  return c ^ -1;
}

function tintRed(file) {
  const src = path.join(TEX_BLOCK, file);
  if (!fs.existsSync(src)) {
    console.error('!! 缺门灯底图（跳过）', file);
    return;
  }
  const img = decodePng(fs.readFileSync(src));
  for (let i = 0; i < img.pixels.length; i += img.channels) {
    // 保留红通道，压掉绿蓝 → 红色灯带
    img.pixels[i + 1] = Math.round(img.pixels[i + 1] * 0.16);
    if (img.channels >= 3) img.pixels[i + 2] = Math.round(img.pixels[i + 2] * 0.16);
  }
  fs.writeFileSync(path.join(TEX_BLOCK, file.replace(/\.png$/, '_red.png')), encodePng(img.width, img.height, img.channels, img.pixels));
  console.log('light red', file, '->', file.replace(/\.png$/, '_red.png'));
}

tintRed('light_on.png');
tintRed('light_off.png');
tintRed('apg_door_light_on.png');
tintRed('apg_door_light_off.png');

// 全高 PSD 走的是「原文件名 + 变体后缀」，所以 _red 再拷一份成 _sz
for (const base of ['light_on', 'light_off']) {
  const red = path.join(TEX_BLOCK, `${base}_red.png`);
  if (fs.existsSync(red)) {
    fs.copyFileSync(red, path.join(TEX_BLOCK, `${base}_sz.png`));
    console.log('light sz', `${base}_sz.png`);
  }
}
