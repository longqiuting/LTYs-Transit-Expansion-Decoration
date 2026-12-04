#!/usr/bin/env node
// Rebuild a PCL-style *flattened* Forge version json (no inheritsFrom).
// Usage: node tools/pcl-forge-install.mjs <mcver> <forgever> "<dirName>"
// Assumes the official Forge installer already ran (--installClient) so that
// versions/<mc>-forge-<fv>/<mc>-forge-<fv>.json and the forge libraries exist,
// and that a vanilla <mc>.json is present in the version dir or in
// %LOCALAPPDATA%/Temp/mcsetup/<mc>.json.
import fs from 'node:fs';
import path from 'node:path';
import https from 'node:https';
import crypto from 'node:crypto';

const MC = process.argv[2];
const FV = process.argv[3];
const DIR = process.argv[4];
if (!MC || !FV || !DIR) {
  console.error('usage: pcl-forge-install.mjs <mcver> <forgever> "<dirName>"');
  process.exit(2);
}
const HOME = 'C:/Users/AD/Desktop/PCL/.minecraft';
const VERS = path.join(HOME, 'versions');
const LIBS = path.join(HOME, 'libraries');
const tmpCandidates = [
  path.join(process.env.LOCALAPPDATA || '', 'Temp', 'mcsetup', `${MC.replace(/\./g, '')}.json`),
  path.join(VERS, `${MC}-forge-${FV}`, `${MC}-forge-${FV}.json`),
];

function readJsonLocal(p) {
  for (const c of [p]) if (fs.existsSync(c)) return JSON.parse(fs.readFileSync(c, 'utf8'));
  throw new Error('missing ' + p);
}
function findFirst(list) {
  for (const p of list) if (fs.existsSync(p)) return p;
  throw new Error('none found: ' + list.join(', '));
}

const vanillaPath =
  fs.existsSync(path.join(VERS, MC, `${MC}.json`)) && path.join(VERS, MC, `${MC}.json`);
let vanilla;
if (vanillaPath) vanilla = readJsonLocal(vanillaPath);
else vanilla = readJsonLocal(findFirst([
  path.join(process.env.LOCALAPPDATA || '', 'Temp', 'mcsetup', `${MC.replace(/\./g, '')}.json`),
]));

const forge = readJsonLocal(path.join(VERS, `${MC}-forge-${FV}`, `${MC}-forge-${FV}.json`));

// --- merge libraries: child overrides matching group:artifact:classifier ---
function libKey(l) {
  const [g, a, v, c] = l.name.split(':');
  return `${g}:${a}:${c || ''}`;
}
const merged = new Map();
for (const l of vanilla.libraries) merged.set(libKey(l), l);
for (const l of forge.libraries) merged.set(libKey(l), l); // child wins, keeps insertion order of first set
const libraries = [...merged.values()];

// --- merge arguments ---
function stripCp(arr) {
  const out = [];
  for (let i = 0; i < arr.length; i++) {
    if (arr[i] === '-cp' && arr[i + 1] === '${classpath}') { i++; continue; }
    out.push(arr[i]);
  }
  return out;
}
const jvm = [...stripCp(forge.arguments.jvm), ...stripCp(vanilla.arguments.jvm), '-cp', '${classpath}'];
const game = [...forge.arguments.game, ...vanilla.arguments.game];

const out = {
  id: DIR,
  type: vanilla.type || 'release',
  time: vanilla.time,
  releaseTime: vanilla.releaseTime,
  mainClass: forge.mainClass,
  minimumLauncherVersion: 21,
  complianceLevel: 1,
  javaVersion: vanilla.javaVersion,
  assets: vanilla.assets,
  assetIndex: vanilla.assetIndex,
  downloads: vanilla.downloads,
  logging: vanilla.logging,
  arguments: { game, jvm },
  libraries,
  clientVersion: vanilla.id,
  _comment_: `flattened by pcl-forge-install.mjs from ${vanilla.id} + ${forge.id}`,
};

const outDir = path.join(VERS, DIR);
fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(path.join(outDir, `${DIR}.json`), JSON.stringify(out, null, 2));
console.log('wrote', path.join(outDir, `${DIR}.json`), 'libs', libraries.length);

// --- client jar ---
const srcJar = path.join(VERS, MC, `${MC}.jar`);
const dstJar = path.join(outDir, `${DIR}.jar`);
if (!fs.existsSync(dstJar)) {
  if (!fs.existsSync(srcJar)) throw new Error('vanilla client jar missing: ' + srcJar);
  fs.copyFileSync(srcJar, dstJar);
  console.log('copied client jar');
}

// --- verify/download all library artifacts allowed on windows ---
function osAllowed(rules) {
  if (!rules) return true;
  let allow = false;
  for (const r of rules) {
    const os = r.os || {};
    const matchArch = !os.arch || os.arch === 'x86_64';
    const matchName = !os.name || os.name === 'windows';
    const applies = matchArch && matchName;
    if (applies) allow = r.action === 'allow';
  }
  return allow;
}
const download = (url, dest) => new Promise((resolve, reject) => {
  fs.mkdirSync(path.dirname(dest), { recursive: true });
  const file = fs.createWriteStream(dest);
  https.get(url, (res) => {
    if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
      file.close(); fs.unlinkSync(dest);
      return download(res.headers.location, dest).then(resolve, reject);
    }
    if (res.statusCode !== 200) { file.close(); return reject(new Error(url + ' -> ' + res.statusCode)); }
    res.pipe(file);
    file.on('finish', () => file.close(resolve));
  }).on('error', (e) => { file.close(); try { fs.unlinkSync(dest); } catch {} reject(e); });
});

let missing = 0, fetched = 0;
for (const l of libraries) {
  if (!osAllowed(l.rules)) continue;
  const art = l.downloads && l.downloads.artifact;
  if (!art || !art.path) continue;
  const dest = path.join(LIBS, art.path);
  if (fs.existsSync(dest)) {
    if (art.sha1) {
      const h = crypto.createHash('sha1').update(fs.readFileSync(dest)).digest('hex');
      if (h !== art.sha1) { fs.unlinkSync(dest); }
    }
  }
  if (!fs.existsSync(dest)) {
    missing++;
    await download(art.url, dest);
    fetched++;
    if (art.sha1) {
      const h = crypto.createHash('sha1').update(fs.readFileSync(dest)).digest('hex');
      if (h !== art.sha1) throw new Error('sha1 mismatch ' + art.path);
    }
  }
}
console.log(`libs verified; ${missing} missing, ${fetched} downloaded`);
