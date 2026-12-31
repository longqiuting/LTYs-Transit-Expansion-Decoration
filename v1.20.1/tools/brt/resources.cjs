// Create matching item icons, placement resources and translations. Also used by Preview.java.
const fs=require('fs'),path=require('path'),r=path.resolve(__dirname,'../../src/main/resources')+'/',a=r+'assets/mtrlte/';
const save=(p,obj)=>fs.writeFileSync(p,JSON.stringify(obj,null,2)+'\n'),read=p=>fs.readFileSync(p,'utf8');
const items={},names={};
function add(id,zh,en,parts,template='ticket_gate_brt_in'){
 const png=id.startsWith('fangsu_psd_')?'fangsu_psd/'+id.slice(11):id;
 items[png]=parts;
 names['block.mtrlte.'+id]=['厦门BRT'+zh,'Xiamen BRT '+en];
 save(a+'models/item/'+id+'.json',{parent:'item/generated',textures:{layer0:'mtrlte:item/'+png}});
 if(!fs.existsSync(a+'blockstates/'+id+'.json')){
  save(a+'blockstates/'+id+'.json',{variants:{'':{model:'mtrlte:block/empty'}}});
  const table=r+'data/mtrlte/loot_tables/blocks/';fs.writeFileSync(table+id+'.json',read(table+template+'.json').replaceAll(template,id));
 }
}
for(const left of [true,false]){
 let side=left?'left':'right',zh=left?'（左）':'（右）',en=' ('+side+')';
 for(let [type,cn,eng] of [['direction','方向指示牌','direction sign'],['station','站名牌','station sign'],['map','线路图','route map']])
  add('brt_'+type+'_'+side,cn+zh,eng+en,['sign','@'+type+'_'+side]);
 for(let [type,cn,eng] of [['low','普通低屏蔽门','standard low PSD'],['hqu','华侨大学低屏蔽门','Huaqiao University low PSD'],['high','高屏蔽门','high PSD']]){
  let key='screendoor_'+type+'_'+side;
  add('fangsu_psd_'+key,left?cn+'（双扇）':cn+zh,left?eng+' (pair)':eng+en,[key,key+'_pane'],'fangsu_psd_screendoor_low_left');
  if(!left){
   const path=r+'data/mtrlte/loot_tables/blocks/fangsu_psd_'+key+'.json',table=JSON.parse(read(path));
   table.pools[0].entries[0].conditions[0].properties.paired='false';
   save(path,table);
  }
 }
 const end='brt_end_'+side;
 add(end,'全高屏蔽门独立端门'+zh,'full-height standalone end door'+en,['end_frame_'+side,'end_'+side,'end_'+side+'_pane']);
 const table=r+'data/mtrlte/loot_tables/blocks/'+end+'.json',loot=JSON.parse(read(table));
 loot.pools[0].conditions=[{condition:'minecraft:survives_explosion'},{condition:'minecraft:block_state_property',block:'mtrlte:'+end,properties:{part:'0'}}];
 save(table,loot);
 if(left)add('brt_end_wall','全高屏蔽门延长玻璃','full-height end glass extension',['end_wall','end_wall_pane'],end);
 for(let gate of [false,true]){
  const panel=(gate?'return_gate_':'return_wall_')+side;
  add((gate?'brt_corner_gate_':'brt_corner_')+side,'全高屏蔽门'+(gate?'带门转角':'普通转角')+zh,
      'full-height '+(gate?'corner with end door':'fixed corner')+en,
      ['corner_front_'+side,'corner_front_'+side+'_pane','return_post_'+side,panel,panel+'_pane'],end);
 }
 for(let modern of [true,false]){
  let key=(modern?'hqu_':'psd_')+(left?'right':'left');
  add('eyecandy_xiamen_brt_'+key,(modern?'华侨大学':'普通')+'低屏蔽门机柜'+zh,(modern?'Huaqiao University':'standard')+' PSD cabinet'+en,[key,key+'_off']);
 }

}
for(let type of ['left','right','middle','middle_plain','corner']){
 let name='railing_'+type,word={left:'左部',right:'右部',middle:'中部',middle_plain:'中部（无贴图）',corner:'转角'}[type];
 add('eyecandy_xiamen_brt_'+name,'玻璃栏杆'+word,'glass railing ('+type.replace('_',' ')+')',[name,type==='corner'?'rail_corner_pane':'rail_pane']);
}
add('fangsu_psd_screendoor_high_glass','高屏蔽门玻璃','fixed glass',['glass_left_door','glass_right_glass','glass_inner_left','glass_inner_right']);
add('brt_fascia','高屏蔽门吊板','PSD fascia',['fascia','@destination','lamp_off']);
{
 const path=r+'data/mtrlte/loot_tables/blocks/brt_fascia.json',table=JSON.parse(read(path));
 table.pools[0].conditions=[{condition:'minecraft:survives_explosion'},{condition:'minecraft:block_state_property',block:'mtrlte:brt_fascia',properties:{attached:'false'}}];
 save(path,table);
}
add('brt_grille_corner','金属格栅（外转角）','metal grille (outer corner)',['grille_corner']);
add('brt_grille_inner_corner','金属格栅（内转角）','metal grille (inner corner)',['grille_inner_corner']);
add('brt_perforated_corner','洞洞板扶手（外转角）','perforated railing (outer corner)',['perforated_corner']);
add('brt_perforated_inner_corner','洞洞板扶手（内转角）','perforated railing (inner corner)',['perforated_inner_corner']);
add('brt_grille','金属格栅','metal grille',['grille']);
add('brt_grille_warning','金属格栅（警示牌）','metal grille with safety notice',['grille_warning']);
add('brt_perforated','洞洞板扶手（平地）','perforated railing (flat)',['perforated']);
for(const [piece,label] of [['start','起点'],['middle','中部'],['end','终点']])for(const mirror of [false,true]){
 const mesh='perforated_'+piece+(mirror?'_mirror':'');
 add('brt_'+mesh,'洞洞板扶手（'+label+(mirror?'，镜像':'')+'）','perforated railing ('+piece+(mirror?', mirrored':'')+')',[mesh]);
}
add('ticket_processor_brt','自助票务处理机','self-service ticket terminal',['processor_bottom','processor_top'],'balance_machine_xiamen');
names['block.mtrlte.balance_machine_xiamen']=['厦门自助票务处理机','Xiamen self-service ticket terminal'];
save(a+'models/item/balance_machine_xiamen.json',{parent:'item/generated',textures:{layer0:'mtrlte:item/ticket_processor_brt'}});
add('ticket_machine_brt','嵌墙售票机','recessed ticket machine',['sale_bottom','sale_top'],'ticket_machine_xiamen');
for(let mode of ['in','out','side'])for(let fan of [false,true]){
 const key=fan?'fan_barrier':'barrier',parts=[key+(mode==='side'?'_side':'_closed')];
 if(mode!=='side')parts.push(...(fan?['fan_barrier_outer','fan_barrier_inner']:['@tripod']));
 add('ticket_gate_brt_'+(fan?'fan_':'')+mode,(fan?'翼闸':'三杆闸')+({in:'（进站）',out:'（出站）',side:'侧壳'}[mode]),(fan?'flap':'tripod')+' gate ('+mode+')',parts);
}
for(let brt of [true,false]){
 const id=brt?'brt_stair':'xiamen_marble_stair',texture='mtrlte:block/'+(brt?'brt_stone':'floor_hangzhou_floor');
 names['block.mtrlte.'+id]=brt?['厦门BRT台阶','Xiamen BRT stairs']:['厦门地铁大理石台阶','Xiamen Metro marble stairs'];
 const elements=[];
 for(let k=0;k<4;k++){
  const y=k*4,z=16-y;
  const body={from:[0,y,0],to:[16,y+4,z],faces:{}};
  for(let dir of ['north','south','east','west','up','down']){
   if(dir==='down'&&k>0)continue;
   let uv=dir==='up'?[0,z-4,16,z]:dir==='down'?[0,0,16,16]:[0,12-y,16,16-y];
   body.faces[dir]={texture:'#stone',uv};
  }
  elements.push(body);
  const lip={from:[0,y+3.5,z],to:[16,y+4,z+.5],faces:{}};
  for(let dir of ['south','up','down','east','west'])lip.faces[dir]={texture:'#trim',uv:dir==='up'?[0,0,16,7]:brt?[0,10,16,16]:[0,7,16,10]};
  elements.push(lip);
 }
 save(a+'models/block/'+id+'.json',{parent:'minecraft:block/block',textures:{stone:texture,particle:texture,trim:'mtrlte:block/brt_stair_edge'},elements});
 const variants={};['north','east','south','west'].forEach((f,k)=>variants['facing='+f]={model:'mtrlte:block/'+id,y:k*90});
 save(a+'blockstates/'+id+'.json',{variants});save(a+'models/item/'+id+'.json',{parent:'mtrlte:block/'+id});
 const loot=r+'data/mtrlte/loot_tables/blocks/';fs.writeFileSync(loot+id+'.json',read(loot+'ticket_gate_brt_in.json').replaceAll('ticket_gate_brt_in',id));
}
names['screen.mtrlte.brt_ad']=['厦门BRT机柜广告 · 选择图片','Xiamen BRT cabinet advertisement'];
names['screen.mtrlte.brt_invalid_ad']=['请选择资源包内的 PNG、JPEG 或 GIF 图片（路径不超过 256 字符）','Choose a PNG, JPEG or GIF from a resource pack (path up to 256 characters)'];
const trad=s=>s.replaceAll('镜像','鏡像').replaceAll('终点','終點').replaceAll('起点','起點').replace(/[厦门学屏蔽机柜侧广图线闸进铁处务镂栏属栏墙站标贴属选择]/g,c=>({厦:'廈',门:'門',学:'學',机:'機',柜:'櫃',侧:'側',广:'廣',图:'圖',线:'線',闸:'閘',进:'進',铁:'鐵',处:'處',务:'務',栏:'欄',属:'屬',墙:'牆',标:'標',贴:'貼',选:'選',择:'擇'}[c]||c)).replaceAll('独','獨').replaceAll('带','帶').replaceAll('长','長').replaceAll('双扇','雙扇').replaceAll('台阶','臺階').replaceAll('华侨','華僑').replaceAll('无','無').replaceAll('转','轉').replaceAll('杆','桿').replaceAll('柜','櫃');
for(const lang of ['zh_cn','zh_tw','zh_hk','en_us']){
 const p=a+'lang/'+lang+'.json',prev=read(p),dict=JSON.parse(prev);let s=prev;
 for(let [key,[zh,en]] of Object.entries(names)){
  let value=lang==='en_us'?en:lang==='zh_cn'?zh:trad(zh);
  if(key in dict)s=s.replace(new RegExp('("'+key.replaceAll('.','\\.')+'"\\s*:\\s*)"[^"]*"'),'$1'+JSON.stringify(value));
  else s=s.replace('{','{\n  '+JSON.stringify(key)+': '+JSON.stringify(value)+',');
 }
 JSON.parse(s);fs.writeFileSync(p,s);
}
save(path.join(__dirname,'items.json'),items);
