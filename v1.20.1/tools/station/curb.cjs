// Boarding edge faces north. Both slabs keep the same bumper cross section.
const fs=require('node:fs'),path=require('node:path');
const dir=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte/models/block');
const sides=['north','south','west','east','up','down'];
for(const [suffix,base,top] of [['',0,16],['_slab_top',8,16],['_slab_bottom',0,8]]) {
 const elements=[];
 const add=(from,to,id,uv,skip=[])=>{
  const faces={};
  for(const face of sides)if(!skip.includes(face))faces[face]={texture:'#'+id,uv};
  elements.push({from,to,faces});return faces;
 };
 const body=add([0,base,1.5],[16,top,16],'stone',[0,16-top+base,16,16]);
 body.up={texture:'#stone',uv:[0,0,14.5,16],rotation:90};
 body.down={...body.up,rotation:270};
 // Rubber backing and two shallow lips. Leave 1/4 unit clear of the lane.
 add([0,top-2.5,1.13],[16,top,1.5],'trim',[0,12.5,16,15.5],['south']);
 add([0,top-2.33,.42],[16,top-.06,1.13],'trim',[0,.1,16,7.9],['south']);
 for(const y of [top-2.14,top-.61])add([0,y,.25],[16,y+.36,.42],'trim',[0,8.25,16,11.75],['south']);
 add([0,top+.05859,5],[16,top+.05859,8],'warning',[16,3,0,0],sides.slice(0,4).concat('down'));
 const textures={particle:'mtrlte:block/brt_stone',stone:'mtrlte:block/brt_stone',trim:'mtrlte:block/brt_bumper',warning:'mtrlte:block/warning'};
 fs.writeFileSync(path.join(dir,'brt_platform'+suffix+'.json'),JSON.stringify({textures,elements},null,2)+'\n');
}
