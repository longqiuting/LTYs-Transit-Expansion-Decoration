// Shared centreline for the automatic and fixed double-tube railings. Local north is uphill.
const fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte');
const write=(name,data)=>fs.writeFileSync(path.join(root,name+'.json'),JSON.stringify(data,null,2)+'\n');
const faces=['north','east','south','west','up','down'],steel='mtrlte:block/escalator_steel';
const round=n=>+n.toFixed(6);
const ids=['flat','start','middle','end'];
for(const [index,part] of ids.entries())for(const mounted of [false,true]){
 const stair=index===2;
 if(mounted&&!stair)continue;
 const elements=[],dy=mounted?-16:0;
 function bar(from,to,uv){const b={from:from.map(round),to:to.map(round),faces:{}};for(const f of faces)b.faces[f]={texture:'#steel',uv};elements.push(b);return b;}
 const h=z=>18+dy+[0,0,16-z,0][index];
 const z=stair?6:8,base=mounted?-4:0,top=h(z)-.44;
 bar([7.25,base,z-.75],[8.75,top-.75,z+.75],[0,0,3,16]);
 bar([6.52,top-.75,z-.55],[9.48,top,z+.55],[0,4,12,7]);
 bar([6.85,base,z-1.14],[9.15,base+.22,z+1.14],[0,1,8,9]);
 for(const [a,b] of [[0,16]]){
  const c=(a+b)/2,y=h(c),slope=h(a)!==h(b),half=(b-a)/2*(slope?Math.SQRT2:1);
  for(const x of [6.95,9.05])for(const [lo,hi,w] of [[-.55,-.29,.33],[-.29,.29,.55],[.29,.55,.33]]){
   const tube=bar([x-w,y+lo,c-half],[x+w,y+hi,c+half],[0,0,16,4]);
   if(slope)tube.rotation={origin:[8,y,c],axis:'x',angle:45};
  }
 }
 write('models/block/station_handrail_'+part+(mounted?'_mounted':''),{parent:'minecraft:block/block',textures:{particle:steel,steel},elements});
}
for(const suffix of ['_flat','_start','_middle','_end']){
 const variants={};for(const [k,f] of faces.slice(0,4).entries())for(const [seg,part] of ids.entries())for(const mounted of [false,true]){
  variants['facing='+f+',on_stair='+mounted+',segment='+seg]={model:'mtrlte:block/station_handrail_'+part+(mounted&&(seg===2)?'_mounted':''),y:k*90};
 }
 write('blockstates/station_handrail'+suffix,{variants});
}
