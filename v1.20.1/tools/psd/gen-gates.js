// Regenerate the three gate families with node tools/psd/gen-gates.js.
// Raw meshes use XYZUV, in sixteenths of a block/texture. The item variants
// below stay within the vanilla cuboid format and legal rotation angles.
const fs=require('fs'),path=require('path');
const root=path.resolve(__dirname,'../..'),a='src/main/resources/assets/mtrlte/';
function put(file,content){fs.writeFileSync(path.join(root,file),content)}
const round=n=>+n.toFixed(6);
const diff=(a,b)=>a.map((x,i)=>x-b[i]);
const cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x];
const dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0);
function quad(out,pts,normal,shade,uv){
  const [u,v,s,t]=uv;
  const tc=[[u,v],[u,t],[s,t],[s,v]];
  const d=dot(normal,cross(diff(pts[1],pts[0]),diff(pts[2],pts[0])));
  if(Math.abs(d)<1e-10)throw Error('invalid quad');
  const order=d>0?[0,1,2,3]:[0,3,2,1];
  out.push([shade,...order.map(i=>[...pts[i],...tc[i]].map(round))]);
}

// One closed shell. The sloped decks, centre and sidewalls share the same
// six profile vertices at each end. No intersecting covers or internal faces.
function cabinet(x,capY){
  const faces=[],profile=[[-2.6,.58],[18.6,.58],[18.6,capY],[13,15.95],[3,15.95],[-2.6,capY]];
  const point=(i,k)=>[x+4*k,profile[i][1],profile[i][0]];
  for(let k=0;k<2;k++){
    const n=[k?1:-1,0,0];
    quad(faces,(k?[2,1,0,5]:[5,0,1,2]).map(i=>point(i,k)),n,.6,U.body);
    quad(faces,[4,5,2,3].map(i=>point(i,k)),n,.6,U.steelSide);
  }
  for(let i=0;i<6;i++){
    const j=(i+1)%6,[dz,dy]=diff(profile[j],profile[i]);
    quad(faces,[point(i,0),point(j,0),point(j,1),point(i,1)],
        [0,-dz,dy],[.5,.8,.96,1,.96,.8][i],U.metal);
  }
  return {name:'continuous cabinet',lted_quads:faces};
}

// Two concentric sectors retract inside the four-unit cabinet. Each section
// is a closed solid. Fuzhou has a continuous arc, Shenzhen a small shoulder.
function fan(left,inner,sz,open){
  const q=[],angle=open?0:inner?34:17.5,sign=left?1:-1;
  const R=inner?(sz?10.26:10.58):10.6, half=inner?.22:.40;
  const bevel=inner?.07:.105,base=inner?.155:.115;
  const profile=[];
  for(let i=0;i<=6;i++)profile.push([-19.5+18.4*i/6,R]);
  if(!inner&&!sz)profile.push([-.25,R]);
  else profile.push([-.52,R-.052],[-.25,R-.18]);
  // Ring order: bottom/front, shoulder/front, crown/front, crown/back,
  // shoulder/back, bottom/back. All adjoining strips reuse the rim.
  const sections=profile.map(([deg,r])=>{
    const a=(angle+deg)*Math.PI/180;
    const pt=(d,z)=>[(left?0:12)+sign*d*Math.sin(a),3.1+d*Math.cos(a),8+sign*z];
    return [pt(base,half),pt(r-bevel,half),pt(r,half-bevel),
            pt(r,bevel-half),pt(r-bevel,-half),pt(base,-half)];
  });
  const rim=[7.4,.16,11.6,.72],edge=[7.3,1.2,7.6,9.7];
  for(let i=0;i<sections.length-1;i++){
    const a=sections[i],b=sections[i+1];
    const mid=(profile[i][0]+profile[i+1][0])*.5*Math.PI/180+angle*Math.PI/180;
    const radial=[sign*Math.sin(mid),Math.cos(mid),0];
    const du=4.36/(sections.length-1),u=7.28+du*i,v=u+du;
    for(let j=0;j<6;j++){
      const k=(j+1)%6;
      const n=j===0?[0,0,sign]:j===4?[0,0,-sign]:j===5?radial.map(x=>-x):radial;
      const uv=j===0?[u,9.76,v,1.09]:j===4?[u,1.09,v,9.76]:j===5?edge:rim;
      quad(q,[a[j],a[k],b[k],b[j]],n,[.84,.91,.99,.91,.84,.5][j],uv);
    }
  }
  for(let i of [0,sections.length-1]){
    const row=sections[i],a=(angle+profile[i][0])*Math.PI/180;
    const dir=i?1:-1,n=[dir*sign*Math.cos(a),-dir*Math.sin(a),0];
    quad(q,[row[0],row[1],row[4],row[5]],n,.72,[7.5,9.7,7.9,1.1]);
    quad(q,[row[1],row[2],row[3],row[4]],n,.84,rim);
  }
  return {name:inner?'inner fan':'outer fan',lted_quads:q};
}

function world(elements,x,capY,sz,open){
  let blade=0;
  return elements.flatMap(el=>{
    if(el.name==='cabinet')return [cabinet(x,capY)];
    if(['crown','sloped housing'].includes(el.name))return [];
    if(el.name.endsWith(' fan'))return [fan(blade++<2,el.name==='inner fan',sz,open)];
    return [el];
  });
}
const U={steelSide:[12.1,5.1,15.9,5.9],metal:[12.1,.1,15.9,4.9],dark:[12.1,6.1,15.9,7.9],trim:[12.1,8.1,15.9,9.9],led:[12.1,10.1,15.9,10.9],screen:[.06,.06,5.94,4.94],pad:[.06,5.06,5.94,9.94],scan:[.06,10.06,5.94,12.94],arrow:[.06,13.06,5.94,15.94],wing:[6.02,.02,11.98,9.98],body:[6.04,10.04,11.96,15.96],stop:[12.06,11.06,15.94,13.94],slot:[12.06,14.06,15.94,15.94]};
module.exports={quad,U,put,a};
if (require.main===module) {
for(const city of ['fuzhou','fuzhou_glass','shenzhen']){
 const glass=city=='fuzhou_glass',sz=city=='shenzhen',tex=city+'_barrier';
 for(const mode of ['closed','open','side']){
 const elements=[],side=mode=='side',open=mode=='open',x=side?-4:12;
 function box(name,from,to,base,patch={},angle=0,origin=null,lit=false){
 const faces={};
 for(let dir of ['up','down','north','east','west','south']){
 const mat=patch[dir]||(base=='metal' && (dir=='east'||dir=='west')?'steelSide':base);if(!mat)continue;
 const uv=typeof mat=='string'?U[mat]:mat;
 if(!uv)throw Error(name+JSON.stringify(mat));
 faces[dir]={texture:'#tex',uv};
 }
 const el={name,from,to,faces};if(angle)el.rotation={axis:'x',angle,origin};if(lit)el.shade=false;elements.push(el)
 }
 box('base',[x+.08,0,-2.3],[x+3.92,.58,18.3],'dark');
 const angle=Math.PI/8,run=5.6,capY=15.95-run*Math.tan(angle),slopeEnd=13+run/Math.cos(angle);
 box('cabinet',[x,.58,-2.6],[x+4,capY,18.6],'metal',{east:'body',west:'body'});
 box('crown',[x,capY,3],[x+4,15.95,13],'metal',{up:'metal'});
 if(sz)box('direction strip',[x+1.23,15.93,3.12],[x+2.77,16.025,12.88],'dark',{up:'slot'});
 else box('status',[x+.55,15.95,7.66],[x+3.45,16.14,8.34],'dark',{up:'led'},0,null,true);
 for(let rear of [false,true]){
 const z=rear?-2.61:18.61,dir=rear?'north':'south',sign=rear?-1:1;
 const origin=[x+2,15.95,rear?3:13];
 function reflect(a,b){return rear?[16-b,16-a]:[a,b]}
 function slope(name,y,h,a,b,l,r,m,top,lit=false){
 const [z0,z1]=reflect(a,b);let uv=U[top];
 if(rear)uv=[uv[2],uv[3],uv[0],uv[1]];
 box(name,[x+l,y,z0],[x+r,h,z1],m,{up:uv},sign*22.5,origin,lit)
 }
 slope('sloped housing',13.58,15.95,13,slopeEnd,-.012,4.012,'metal','metal');
 delete elements.at(-1).faces[rear?'south':'north']; // inner end already covered by crown
 // Local +Z faces the approaching passenger on both entry and exit gates.
 if(!rear){
 slope('reader bed',15.91,16.04,13,slopeEnd-.045,.22,3.78,'dark','dark');
 if(!glass && !sz){
   // The blue reader is on the flat deck. The sloping panel has a display and ticket throat.
   const [z0,z1]=reflect(8.78,12.98);
   const top=(key)=>rear?[U[key][2],U[key][3],U[key][0],U[key][1]]:U[key];
   box('reader deck',[x+.19,15.93,z0],[x+3.81,16.035,z1],'dark',{up:top('pad')});
   slope('ticket display',16,16.075,13.14,15.94,.37,3.63,'dark','screen',true);
   slope('inlet',16,16.11,16.03,18.91,.44,3.56,'metal','slot');
   for(const edge of [.54,2.55])slope('ticket guide',16.06,16.42,16.46,18.7,edge,edge+.91,'metal','metal');
 }else{
   slope('ticket display',16,16.075,13.1,15.09,.35,3.65,'dark','screen',true);
   slope('contactless reader',16,16.075,15.14,17.66,.35,3.65,'dark','pad',true);
   slope('QR reader',16,16.075,17.71,18.92,.35,3.65,'dark','scan',true);
 }
 }
 const front=sz?'dark':'metal';
 box('fascia',[x+.18,.575,z-.06],[x+3.82,capY-.11,z+.06],front);
 box('end cap',[x+.03,capY-.12,z-.058],[x+3.97,capY+.018,z+.058],'metal');
 const h=sz?7.2:5.9;
 box('passage indicator',[x+.72,h,z-.1],[x+3.28,h+2.33,z+.1],'dark',{[dir]:rear?'stop':'arrow'},0,null,true);
 if(glass && !rear){
 box('ticket bezel',[x+.56,10.29,z-.13],[x+3.44,12.34,z+.13],'metal',{[dir]:'slot'});
 box('inlet hood',[x+.76,11.98,z-.235],[x+3.24,12.11,z+.235],'metal');
 }
 }
 for(let xx of [x-.03,x+3.94])box('leaf recess',[xx,glass?1.2:2.7,glass?7.36:7.45],[xx+.09,glass?14.1:13.82,glass?8.64:8.55],'dark');
 if(!side){
 for(let left of [true,false]){
 if(!glass){
 // Placeholder order also selects the left and right meshes in world().
 for(const inner of [false,true])elements.push({name:inner?'inner fan':'outer fan'});
 continue;
 }
 let a=left?0:6.08,b=left?5.92:12;
 let uv=U.wing,flip=[uv[2],uv[1],uv[0],uv[3]];
 if(open){
 let xx=left?.08:11.73;
 box('folded glass',[xx,1.44,2.12],[xx+.19,14.04,8],null,{east:left?uv:flip,west:left?flip:uv});
 }else{
 box('swing glass',[a,1.44,7.885],[b,14.04,8.115],null,{south:left?uv:flip,north:left?flip:uv});
 }
 box('pivot',[left?0:11.68,1.15,7.62],[left?.32:12,14.4,8.38],'metal');
 }}
 const write=(file,obj)=>put(a+file+'.json',JSON.stringify(obj,null,0).replaceAll('},{"name"', '},\n{"name"')+'\n');
 const meshes=world(elements,x,capY,sz,open);
 write('rawmodels/'+tex+'_'+mode,{textures:{tex,particle:tex},elements:open&&!glass?meshes.slice(0,-4):meshes});
 if(!glass && mode=='open'){
 for(let [part,els] of [['frame',meshes.slice(0,-4)],['outer',meshes.slice(-4,-3)],['inner',meshes.slice(-3,-2)]])
 write('rawmodels/'+tex+'_'+part,{textures:{tex,particle:tex},elements:els});
 }
 if(glass && mode=='closed'){
 let i=0;
 for(let part of ['frame','left','right']){
 let list=part=='frame'?meshes.filter(e=>e.name!='swing glass'):[elements.filter(e=>e.name=='swing glass')[i++]];
 write('rawmodels/'+tex+'_'+part,{textures:{tex,particle:tex},elements:list});
 }
 }
 if(!open){
 // Vanilla inventory models allow only fixed angles. Use a solid underlay and
 // continuous caps, keeping the two thicknesses visible at the shoulder.
 if(!side&&!glass){
   elements.splice(-4);
   for(const left of [true,false]){
     const point=(d)=>left?d:12-d;
     function strip(lo,hi,y,h,t,angle=0){
       const l=point(lo),r=point(hi);
       box('blade',[Math.min(l,r),y,8-t],[Math.max(l,r),h,8+t],[7.3,1.15,11.67,9.7],{up:[7.3,.12,11,.7]});
       if(angle)elements.at(-1).rotation={axis:'z',origin:[l,h,8],angle:left?-angle:angle};
     }
     strip(-.03,1.96,13.06,13.69,.4);
     for(let [lo,hi,t,drop] of [[1.96,3.2,.4,0],[3.2,sz?5.63:5.84,.22,sz?.32:.04]]){
       strip(lo,lo+(hi-lo)/Math.cos(Math.PI/8),13.69-(lo-1.96)*Math.tan(Math.PI/8)-drop-.66,13.69-(lo-1.96)*Math.tan(Math.PI/8)-drop,t,22.5);
     }
     for(let k=0;k<14;k++){
       const lo=k*.4,hi=lo+.4,tip=lo>=3.2;
       const h=13.69-Math.max(0,hi-1.96)*Math.tan(Math.PI/8)-(tip?(sz?.32:.04):0);
       strip(lo,hi,3.14+lo*1.46,h-.32,tip?.205:.385);
     }
   }
 }
 let target=structuredClone(elements);if(side)for(let el of target){el.from[0]+=10;el.to[0]+=10;if(el.rotation)el.rotation.origin[0]+=10}
 write('models/block/ticket_gate_'+city+(side?'_side':'')+'_item',{parent:'block/block',textures:{particle:'mtrlte:block/'+tex,tex:'mtrlte:block/'+tex},elements:target})
 }
 }
}
// Xiamen uses the same sealed, concentric sectors, with its own opaque red UV island.
// Its two old UV-cut cuboids left a triangular hole along each blade seam.
for(const inner of [false,true]) {
  const wing=fan(true,inner,false,true);
  for(const [, ...points] of wing.lted_quads) for(const v of points) {
    v[3]=round(3.08+(v[3]-7.28)*.036);
    v[4]=round(6.66+v[4]*.077);
  }
  const file='rawmodels/ticket_barrier_'+(inner?'inner':'outer')+'.json';
  put(a+file,JSON.stringify({textures:{tex:'ticket_barrier',particle:'ticket_barrier'},elements:[wing]})+'\n');
}

}
