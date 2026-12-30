// Generate LTED station finishes, escalator state references and metal balustrades.
const fs=require('node:fs'),path=require('node:path');
const root=path.resolve(__dirname,'../../src/main/resources'), a=root+'/assets/mtrlte/', data=root+'/data/';
const load=p=>JSON.parse(fs.readFileSync(p,'utf8')), save=(p,o)=>fs.writeFileSync(p,JSON.stringify(o,null,2)+'\n');
const model=(id,obj)=>save(a+'models/block/'+id+'.json',obj);
const state=(id,variants)=>save(a+'blockstates/'+id+'.json',{variants});
const directions=['north','east','south','west'],faces=[...directions,'up','down'];
const all='north east south west up down';
function box(from,to,key,sides=all,uv) {
 const b={from,to,faces:{}};
 for(const f of sides.split(' ')) b.faces[f]={texture:'#'+key,...(uv?{uv}:{})};
 return b;
}
function loot(id,item=id,left=false){
 let obj=load(data+'mtrlte/loot_tables/blocks/marble_floor.json');const entry=obj.pools[0].entries[0];entry.name='mtrlte:'+item;
 if(left)entry.conditions=[{condition:'minecraft:block_state_property',block:'mtrlte:'+id,properties:{side:'left'}}];
 save(data+'mtrlte/loot_tables/blocks/'+id+'.json',obj);
}
const floor='mtrlte:block/floor_hangzhou_floor';
for(const [key,stone] of [['marble',floor],['brt','mtrlte:block/brt_stone']]){
 const id=key+'_floor',p=key+'_platform';
 model(id,{parent:'minecraft:block/cube_all',textures:{all:stone}});
 state(id,{'':{model:'mtrlte:block/'+id}});
 // The original 61-element platform is authoritative, including the edge strips and warning plate.
 if(key==='brt'){
  const platform=load(a+'models/block/marble_platform.json');
  platform.textures.stone=platform.textures.particle=stone;
  for(const face of Object.values(platform.elements[0].faces)){
   face.texture='#stone';face.uv=face.uv.map(v=>v*2);
  }
  model(p,platform);
  const bs=load(a+'blockstates/marble_platform.json');
  for(const el of bs.multipart)if(el.apply.model==='mtrlte:block/marble_platform')el.apply.model='mtrlte:block/brt_platform';
  save(a+'blockstates/brt_platform.json',bs);
  for(const k of [id,p]){save(a+'models/item/'+k+'.json',{parent:'mtrlte:block/'+k});loot(k)}
 }
}
const stair=load(a+'models/block/xiamen_marble_stair.json');stair.textures.stone=stair.textures.particle=floor;model('xiamen_marble_stair',stair);
const orientations=['landing_bottom','landing_top','flat','transition_bottom','transition_top','slope'];
const steel='mtrlte:block/escalator_steel',black='mtrlte:block/black';
const objects=['smooth_stone_stair','station_handrail'];
const smooth=structuredClone(stair);
smooth.textures.stone=smooth.textures.particle='minecraft:block/smooth_stone';
smooth.textures.trim='minecraft:block/gray_concrete';
model(objects[0],smooth);
state(objects[0],Object.fromEntries(directions.map((f,i)=>['facing='+f,{model:'mtrlte:block/'+objects[0],y:i*90}])));
loot(objects[0]);require('./rails.cjs');
const details='mtrlte:block/escalator_details';
// Split at the middle to allow a kink on either transition. Joint faces remain open.
for(const right of [false,true])for(const landing of [false,true]){
 const elements=[], x=right?13.5:2.5;
 function segment(width,lo,hi,z,end,material,caps=''){
  const sides='east west'+(z<8||!landing||hi===2.8?' up down':(lo===14.95||lo===2.8?' down':''));
  elements.push(box([x-width/2,lo,z],[x+width/2,hi,end],material,sides+caps));
 }
 for(const z of landing?[0]:[0,8]){
  segment(5,landing?.2:0,2.8,z,z+8,'steel');
  segment(2.55,2.8,14.95,z,z+8,'steel');
  segment(2.65,3.2,3.55,z,z+8,'rubber');
  segment(3.15,14.95,16,z,z+8,'rubber');
  const inner=x+(right?-1.282:1.282);
  elements.push(box([inner,13.34,z],[inner,14.3,z+8],'details',right?'west':'east',[0,.2,16,3.8]));
 }
 if(landing){
  // The return has a quarter-round nose. EscalatorBake bends these segments at load time.
  segment(5,.2,2.8,8,13,'steel',' south');
  const cuts=[2.8,3.55,11,12.3,13.5,14.53,14.95,15.33,15.7,15.93,16];
  for(let n=1;n<cuts.length;n++){
   const lo=cuts[n-1],hi=cuts[n];
   if(lo<14.95)segment(2.55,lo,hi,8,12,'steel');
   segment(3.15,lo,hi,lo<14.95?12:8,13,'rubber',' south');
  }
  elements.push(box([x-1.38,5.5,13.01],[x+1.38,8.26,13.01],'details','south',right?[8,8,16,16]:[0,8,8,16]));
  elements.push(box([0,0,0],[16,.2,16],'steel','up east west south',[0,0,16,16]));
 }
 model('escalator_panel_'+(landing?'end_':'')+(right?'right':'left'),{parent:'minecraft:block/block',textures:{particle:steel,steel,rubber:black,details},elements});
}
for(const style of ['metal','lowered']){
 const id=style+'_escalator',steps={},rails={};
 for(const [i,f] of directions.entries())for(const o of orientations)for(const side of ['left','right']){
  const top=o==='landing_top',landing=o.startsWith('landing_'),opposite=side==='right'?'left':'right',s=top?opposite:side;
  const props=`facing=${f},orientation=${o},side=${side}`;
  const rot=i*90;
  if(style==='metal')rails[props]={model:'mtrlte:block/escalator_panel_'+(landing?'end_':'')+s,y:(rot+(top?180:0))%360};
  else rails[props]={model:'mtr:block/escalator_side_'+(landing?'landing_'+s:o==='flat'?'flat':o+'_'+s),y:(rot+90+(top||o==='flat'&&side==='right'?180:0))%360};
  for(const direction of [true,false])for(const status of [true,false]){
   const speed=!status?'stop':direction?'up':'down';
   const shape=o==='transition_top'?'slope':o;
   steps[`direction=${direction},${props},status=${status}`]={model:'mtr:block/escalator_step_'+(landing?'landing':`${shape}_${side}_${speed}`),y:landing?rot%180:(rot+90)%360};
  }
 }
 state(id+'_step',steps);state(id+'_side',rails);loot(id+'_step',id,true);
 const elements=[];
 for(let n=0;n<4;n++)elements.push(box([3,0,12-n*4],[13,2+n*3,16-n*4],'tread',all,[0,4,16,8]));
 for(const x of [1.75,14.25]){
  for(const [low,hi,width,k] of [[0,2,2.5,'steel'],[2,8,1.4,'steel'],[8,9,2,'rail']]){
   if(style==='lowered'&&low===2)continue;
   let e=box([x-width/2,low+1.7,0],[x+width/2,hi+1.7,16],k);
   e.rotation={axis:'x',angle:45,origin:[x,5,8],rescale:true};elements.push(e);
  }
 }
 const shift=style==='lowered'?-2:0;
 save(a+'models/item/'+id+'.json',{parent:'minecraft:block/block',textures:{steel,rail:black,tread:details,particle:steel},elements,display:{gui:{rotation:[28,225,0],translation:[0,shift,0],scale:[.58,.58,.58]}}});
}
const pick=data+'minecraft/tags/blocks/mineable/pickaxe.json',tags=load(pick);
for(const name of [...objects,'ticket_processor_brt','brt_floor','brt_platform','brt_stair','xiamen_marble_stair','metal_escalator_step','metal_escalator_side','lowered_escalator_step','lowered_escalator_side'])if(!tags.values.includes('mtrlte:'+name))tags.values.push('mtrlte:'+name);
save(pick,tags);
const names={smooth_stone_stair:['平滑石台阶','平滑石臺階','Smooth Stone Station Stairs'],station_handrail:['不锈钢双管扶手（自动）','不鏽鋼雙管扶手（自動）','Stainless Steel Twin Handrail (Auto)'],brt_floor:['厦门BRT地板','廈門BRT地板','Xiamen BRT Floor'],brt_platform:['厦门BRT站台','廈門BRT月臺','Xiamen BRT Platform'],metal_escalator:['自动扶梯（金属侧板）','自動扶梯（金屬側板）','Escalator (Metal Panels)'],lowered_escalator:['自动扶梯（下沉半格）','自動扶梯（下沉半格）','Escalator (Half Block Lower)']};
for(const locale of ['zh_cn','zh_hk','zh_tw','en_us']){
 const file=a+'lang/'+locale+'.json',t=load(file),idx=locale==='en_us'?2:locale==='zh_cn'?0:1;
 for(const [id,name] of Object.entries(names)){
  if(id.endsWith('escalator')){t['item.mtrlte.'+id]=name[idx];for(const piece of ['step','side'])t[`block.mtrlte.${id}_${piece}`]=name[idx]}
  else t['block.mtrlte.'+id]=name[idx];
 }
 save(file,t);
}
