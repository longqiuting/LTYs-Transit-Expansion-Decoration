// Each horizontal tile owns only its visible tread. Edging is inset, never extends into a neighbour.
const fs=require('fs'),path=require('path');
const root=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte/models/block');
for(const name of ['brt_stair','xiamen_marble_stair','smooth_stone_stair']){
 const textures=JSON.parse(fs.readFileSync(path.join(root,name+'.json'))).textures;
 for(let inverted of [false,true])for(let shape of ['straight','inner_left','inner_right','outer_left','outer_right']){
  const elements=[],left=shape.endsWith('left'),inner=shape.startsWith('inner'),outer=shape.startsWith('outer');
  function height(i,j){if(i<0||i>3||j<0||j>3)return 0;let side=left?4-i:i+1;return 4*(inner?Math.max(side,4-j):outer?Math.min(side,4-j):4-j)}
  function piece(x,y,z,u,v,w,faces){
   if(inverted){let t=y;y=16-v;v=16-t;let {up,down}=faces;delete faces.up;delete faces.down;if(up)faces.down=up;if(down)faces.up=down;}
   if(Object.keys(faces).length)elements.push({from:[x,y,z],to:[u,v,w],faces});
  }
  for(let i=0;i<4;i++)for(let j=0;j<4;j++){
   const h=height(i,j),x=i*4,z=j*4,u=x+4,w=z+4;
   let top=[x,z,u,w];
   for(let [key,di,dj] of [['south',0,1],['north',0,-1],['east',1,0],['west',-1,0]]){
    let adjacent=height(i+di,j+dj);if(adjacent>=h)continue;
    // Across the side of a straight or inner flight the next block continues the same tread.
    let edge=(adjacent>0 || h===4 && (dj===1 && !inner || inner && i===(left?3:0)&&j===3 || outer&&di===(left?1:-1)));
    let start=di?z:x;
    piece(x,adjacent,z,u,h-(edge?.5:0),w,{[key]:{texture:'#stone',uv:[start,16-h+(edge?.5:0),start+4,16-adjacent]}});
    if(edge){
     piece(x,h-.5,z,u,h,w,{[key]:{texture:'#trim',uv:[start,10,start+4,16]}});
     let strip=[...top];if(dj){strip[1]=top[3]-.5;top[3]-=.5;}
     else if(di>0){strip[0]=top[2]-.5;top[2]-=.5;}else{strip[2]=top[0]+.5;top[0]+=.5;}
     piece(strip[0],h-.5,strip[1],strip[2],h,strip[3],{up:{texture:'#trim',uv:[start,0,start+4,7],rotation:di?90:0}});
    }
   }
   piece(top[0],h-.5,top[1],top[2],h,top[3],{up:{texture:'#stone',uv:top}});
  }
  piece(0,0,0,16,4,16,{down:{texture:'#stone',uv:[0,0,16,16]}});
  const key=shape==='straight'&&!inverted?name:name+'_'+shape+'_'+(inverted?'top':'bottom');
  fs.writeFileSync(path.join(root,key+'.json'),JSON.stringify({parent:'minecraft:block/block',ambientocclusion:false,textures,elements}).replaceAll('},{"from"','},\n{"from"')+'\n');
 }
}
