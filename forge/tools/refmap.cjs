// Join Yarn intermediary with the very same SRG table ForgeGradle uses for production.
const fs=require('node:fs');
const srg=new Map(), members=new Map(), classes=new Map();
let owner;
for(const line of fs.readFileSync('build/extractSrg/output.srg','utf8').split(/\r?\n/)) {
  if(!line || line.startsWith('\t\t')) continue;
  const [left,desc,right]=line.trim().split(' ');
  if(!line.startsWith('\t')) { owner=left; srg.set(left,desc); }
  else srg.set(owner+'.'+left+(right?desc:''),right||desc);
}
for(const line of fs.readFileSync(process.argv[2],'utf8').split(/\r?\n/)) {
  const parts=line.split('\t');
  if(parts[0]==='c') {
    owner=parts[1]; classes.set(parts[2],srg.get(owner));
  } else if(parts[1]==='f'||parts[1]==='m') {
    const value=srg.get(owner+'.'+parts[3]+(parts[1]==='m'?parts[2]:''));
    if(value) members.set(parts[4],value);
  }
}
const {mappings}=JSON.parse(fs.readFileSync('../v1.20.1/build/classes/java/main/lte.refmap.json'));
for(const [type,entries] of Object.entries(mappings)) {
  if(!type.includes('/vanilla/')) {delete mappings[type];continue;}
  for(const [key,value] of Object.entries(entries)) {
    entries[key]=value.replace(/net\/minecraft\/class_\d+(?:\$class_\d+)*/g,s=>classes.get(s)||s)
      .replace(/(field|method)_\d+/g,s=>members.get(s)||s);
    if(/(?:field|method|class)_\d+/.test(entries[key])) throw Error('Missing Forge mapping '+value);
  }
}
if(!Object.keys(mappings).some(k=>k.endsWith('MirrorWorldRendererAccess'))) throw Error('Missing mirror refmap');
fs.mkdirSync('build/bridge/resources',{recursive:true});
fs.writeFileSync('build/bridge/resources/lted.refmap.json',JSON.stringify({mappings,data:{searge:mappings}},null,2));
