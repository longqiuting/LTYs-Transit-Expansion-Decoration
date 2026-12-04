#!/usr/bin/env node
// Launch a flattened PCL version json directly (bypassing PCL UI) for smoke tests.
// Usage: node tools/pcl-launch-forge.mjs "<dirName>" [xmx]
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';

const DIR = process.argv[2];
const XMX = process.argv[3] || '4G';
const HOME = 'C:/Users/AD/Desktop/PCL/.minecraft';
const VDIR = path.join(HOME, 'versions', DIR);
const json = JSON.parse(fs.readFileSync(path.join(VDIR, `${DIR}.json`), 'utf8'));

const LIBS = path.join(HOME, 'libraries');
const natives = path.join(VDIR, `${DIR}-natives`);
fs.mkdirSync(natives, { recursive: true });
fs.mkdirSync(path.join(VDIR, 'logs'), { recursive: true });

function osAllowed(rules) {
  if (!rules) return true;
  let allow = false;
  for (const r of rules) {
    const os = r.os || {};
    const okArch = !os.arch || os.arch === 'x86_64';
    const okName = !os.name || os.name === 'windows';
    if (okArch && okName) allow = r.action === 'allow';
  }
  return allow;
}

const cp = [];
for (const l of json.libraries) {
  if (!osAllowed(l.rules)) continue;
  const art = l.downloads && l.downloads.artifact;
  if (!art || !art.path) continue;
  cp.push(path.join(LIBS, art.path));
}
cp.push(path.join(VDIR, `${DIR}.jar`));

const vars = {
  '${natives_directory}': natives,
  '${library_directory}': LIBS,
  '${classpath}': cp.join(';'),
  '${classpath_separator}': ';',
  '${launcher_name}': 'PCL',
  '${launcher_version}': '408',
  '${version_name}': DIR,
  '${game_directory}': VDIR,
  '${assets_root}': path.join(HOME, 'assets'),
  '${assets_index_name}': json.assets,
  '${auth_player_name}': 'LTY',
  '${auth_uuid}': '00000FFFFFFFFFFFFFFFFFFFFFF1184B',
  '${auth_access_token}': '00000FFFFFFFFFFFFFFFFFFFFFF1184B',
  '${auth_xuid}': '',
  '${clientid}': '',
  '${user_type}': 'msa',
  '${version_type}': 'PCL',
  '${resolution_width}': '854',
  '${resolution_height}': '480',
  '${quickPlayPath}': path.join(VDIR, 'quickPlay', 'log.txt'),
  '${quickPlaySingleplayer}': '',
  '${quickPlayMultiplayer}': '',
  '${quickPlayRealms}': '',
};

function sub(s) {
  let out = s;
  for (const [k, v] of Object.entries(vars)) out = out.split(k).join(v);
  return out;
}
function expand(arg) {
  if (typeof arg === 'string') return [sub(arg)];
  if (!arg || !arg.rules) return [];
  const features = {
    is_demo_user: false,
    has_custom_resolution: true,
    has_quick_plays_support: false,
    is_quick_play_singleplayer: false,
    is_quick_play_multiplayer: false,
    is_quick_play_realms: false,
  };
  const featureHit = arg.rules.some((r) => {
    if (!r.features) return false;
    return Object.entries(r.features).every(([k, v]) => features[k] === v);
  });
  if (!featureHit) return [];
  const v = arg.value;
  return Array.isArray(v) ? v.map(sub) : [sub(v)];
}

const jvm = [];
for (const a of json.arguments.jvm) jvm.push(...expand(a));
const game = [];
for (const a of json.arguments.game) game.push(...expand(a));

const args = [
  `-Xmx${XMX}`,
  '-XX:+UseG1GC',
  '-Dlog4j2.formatMsgNoLookups=true',
  '-Dstdout.encoding=utf-8',
  '-Dstderr.encoding=utf-8',
  '-Dfml.ignoreInvalidMinecraftCertificates=True',
  '-Dfml.ignorePatchDiscrepancies=True',
  // LWJGL 3.2.2 (1.18.2) only looks at org.lwjgl.librarypath for its DLLs.
  `-Dorg.lwjgl.librarypath=${natives}`,
  ...jvm.filter((x) => !x.startsWith('-Xmx')),
  json.mainClass,
  ...game,
];

const logPath = path.join(VDIR, 'logs', 'launch-smoke.log');
const out = fs.createWriteStream(logPath);
const java = 'C:/Program Files/Java/jdk-17/bin/java.exe';
console.log('launching:', java, args.slice(0, 6).join(' '), '...');
const child = spawn(java, args, { cwd: VDIR, windowsHide: true });
child.stdout.pipe(out);
child.stderr.pipe(out);
child.on('exit', (code) => {
  fs.appendFileSync(logPath, `\n[exit code ${code}]\n`);
  console.log('exit', code);
});
console.log('pid', child.pid, 'log', logPath);
