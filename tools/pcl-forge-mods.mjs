import fs from 'node:fs';
import path from 'node:path';

const HOME = 'C:/Users/AD/Desktop/PCL/.minecraft';
const VERS = path.join(HOME, 'versions');
const TMP = path.join(process.env.LOCALAPPDATA, 'Temp', 'mcsetup');
const REPO = 'D:/MC-MTR-JS/mtr-headlight';

const specs = [
  { dir: '1.18.2-Forge 40.2.21', mc: '1.18.2', forge: '40.2.21', vanilla: '18.0.2', nid: '20220404.173914', arch: 'architectury-4.12.94-forge.jar', rel: '2022-02-28 18:42' },
  { dir: '1.19.2-Forge 43.4.0', mc: '1.19.2', forge: '43.4.0', vanilla: '19.0.2', nid: '20220805.130853', arch: 'architectury-6.6.92-forge.jar', rel: '2022-08-05 21:46' },
  { dir: '1.19.4-Forge 45.4.5', mc: '1.19.4', forge: '45.4.5', vanilla: '19.0.4', nid: '20230314.122449', arch: 'architectury-8.2.91-forge.jar', rel: '2023-03-14 20:56' },
];

for (const s of specs) {
  const vdir = path.join(VERS, s.dir);
  const mods = path.join(vdir, 'mods');
  fs.mkdirSync(mods, { recursive: true });

  const copy = (src, dstName) => {
    if (!fs.existsSync(src)) throw new Error('missing ' + src);
    fs.copyFileSync(src, path.join(mods, dstName));
  };
  copy(path.join(REPO, `forge-v${s.mc}/build/libs/lted-forge-${s.mc}-3.0.0.jar`), 'LTYs-Transit-Expansion-3.0.0.jar');
  copy(path.join(REPO, `libs/MTR-forge-${s.mc}-3.2.2-hotfix-1.jar`), `MTR-forge-${s.mc}-3.2.2-hotfix-1.jar`);
  copy(path.join(TMP, s.arch), s.arch);

  fs.mkdirSync(path.join(vdir, 'PCL'), { recursive: true });
  fs.writeFileSync(path.join(vdir, 'PCL', 'config.json'), '{\n  "InstanceMigratedJava": true\n}');
  const ini = [
    'State:6',
    `VersionVanillaName:${s.mc}`,
    'VersionArgumentIndieV2:True',
    `VersionVanilla:${s.vanilla}`,
    `Info:正式版 ${s.mc}, Forge ${s.forge}`,
    'VersionLiteLoader:False',
    'Logo:pack://application:,,,/Plain Craft Launcher 2;component/Images/Blocks/Anvil.png',
    `ReleaseTime:${s.rel}`,
    `VersionForge:${s.forge}`,
    '',
  ].join('\n');
  fs.writeFileSync(path.join(vdir, 'PCL', 'Setup.ini'), ini);
  console.log('ready', s.dir, fs.readdirSync(mods).join(' | '));
}
