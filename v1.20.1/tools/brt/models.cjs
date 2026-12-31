// Run after Artwork.java. Geometry is in sixteenths, facing the platform (+Z).
const fs=require('fs'),path=require('path'),{quad}=require('../psd/gen-gates.js');
const assets=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte');
const file=name=>path.join(assets,'rawmodels',name+'.json');
const uv=(x,y,w,h)=>[x+2,y+2,x+w-2,y+h-2].map(n=>n/64);
const steel=uv(0,0,256,128),[dark,rubber,white,glass,yellow,amber,green,red,blue,navy,wine,ivory,edge,silver,frost,ink]=Array.from({length:16},(_,i)=>uv(i%8*32,128+Math.floor(i/8)*64,32,64));
let q=[],tex='station',transform=(x,y,z)=>[x,y,z];
function write(name){
 if(!q.length)throw Error(name);
 const json={textures:{tex:'brt_'+tex},elements:[{name,lted_quads:q}]};
 fs.writeFileSync(file('brt_'+name),JSON.stringify(json).replaceAll('],[0.','],\n[0.')+'\n');q=[];
}
function plane(pts,n,t,shade=.9){quad(q,pts.map(p=>transform(...p)),n,shade,t)}
function front(x,y,z,u,v,t){plane([[x,v,z],[x,y,z],[u,y,z],[u,v,z]],[0,0,1],t)}
function back(x,y,z,u,v,t){plane([[u,v,z],[u,y,z],[x,y,z],[x,v,z]],[0,0,-1],t)}
function box(x,y,z,u,v,w,t=steel){
 if(!(x<u&&y<v&&z<w)) throw Error([x,y,z,u,v,w]);
 front(x,y,w,u,v,t);back(x,y,z,u,v,t);
 for(let l of [x,u])plane([[l,v,z],[l,y,z],[l,y,w],[l,v,w]],[l===x?-1:1,0,0],t,.72);
 for(let h of [y,v])plane([[x,h,z],[x,h,w],[u,h,w],[u,h,z]],[0,h===y?-1:1,0],t,h===y?.59:1);
}
// Circular rail section. End faces are inset into posts or meet the next module.
function pipe(x,y,z,end,r,axis='x',t=steel,n=16,half=false){
 const v=(a,l)=>axis==='x'?[l,y+r*Math.cos(a),z+r*Math.sin(a)]:axis==='z'?[x+r*Math.sin(a),y+r*Math.cos(a),l]:[x+r*Math.cos(a),l,z+r*Math.sin(a)];
 for(let i=0;i<n;i++){
  const a=half?-Math.PI/2+Math.PI*i/n:Math.PI*2*i/n,b=a+Math.PI*(half?1:2)/n,mid=(a+b)/2,lo=axis==='x'?x:axis==='y'?y:z;
  const normal=v(mid,lo).map((u,i)=>u-[x,y,z][i]);
  plane([v(a,lo),v(b,lo),v(b,end),v(a,end)],normal,t,.75+.23*Math.cos(mid));
 }
}
function pane(x,y,z,u,v,t=glass){front(x,y,z,u,v,t);back(x,y,z,u,v,t)}
function sloped(x,u,z1,y1,z2,y2,t){plane([[x,y1,z1],[x,y2,z2],[u,y2,z2],[u,y1,z1]],[0,1,0],t,1)}
// A closed deck swept along X. The front and rear sloping faces share exact edges with both sides.
function wedge(x,u,z,w,base,h,k,t){
 boxSides(x,u,z,w,base,base,h,k,t);
 sloped(x,u,z,h,w,k,t);plane([[x,base,z],[x,base,w],[u,base,w],[u,base,z]],[0,-1,0],t,.6);
 front(x,base,w,u,k,t);back(x,base,z,u,h,t);
}
function boxSides(x,u,z,w,l,r,h,k,t){
 for(let xx of [x,u])plane([[xx,h,z],[xx,l,z],[xx,r,w],[xx,k,w]],[xx===x?-1:1,0,0],t,.75);
}
function decal(left,x,y,h){front(x,y,4.16,x+h*.82,y+h,uv(left?268:586,5,292,354))}
for(let left of [true,false]){
 const side=left?'left':'right';
 for(let family of ['low','hqu','high']){
  let high=family==='high',modern=family==='hqu',name='screendoor_'+family+'_'+side;
  transform=(x,y,z)=>[x,y+(high||modern?0:1.7),high?z:z+2.65];
  // Original door_low.obj: a 2 px frame around the 12 x 11 px opening, 7 px plinth.
  const standard=!high&&!modern;
  const h=high?40:modern?20.65:20,base=high?.52:modern?.9:7,rim=high?.46:modern?.59:2;
  if(standard){
   // Brushed perimeter and dark recessed gasket. Keep the moving profile inside z=1..2.
   box(0,0,1,16,.48,2,edge);
   box(0,.48,1,16,base-1.48,2,steel);
   box(.42,base-1.48,1.07,15.58,base,1.93,dark);
   box(0,h-.57,1,16,h,2,steel);
   box(.42,h-rim,1.07,15.58,h-.57,1.93,dark);
   for(let x of [0,15.58])box(x,base-1.48,1,x+.42,h-.57,2,steel);
   for(let x of [.42,14])box(x,base,1.07,x+1.58,h-rim,1.93,dark);
   // Seal only the exposed front/back, leaving no duplicate end face on either leaf.
   const a=left?15.8:0,b=left?16:.2;
   front(a,.12,2.036,b,h-.04,rubber);back(a,.12,.964,b,h-.04,rubber);
  }else{
   box(.015,0,1,15.985,base,2,high?dark:steel);
   box(.015,h-rim,1,15.985,h,2,dark);
   for(let x of [.015,15.985-rim])box(x,base,1,x+rim,h-rim,2,dark);
  }
  if(high){
   const x=left?0:15.985;
   box(x,0,1,x+.015,h,2,dark);
   box(left?15.985:0,0,1,left?16:.015,h,2,rubber);
  }
  const y=high?18.6:modern?14.8:11.45;
  pane(rim+.015,y,1.61,15.985-rim,y+(standard?2.52:2.21),uv(0,384+(high||modern?256:0)+(left?0:128),768,116));
  if(high||modern)pane(6.26,y-4.12,1.61,9.74,y-.64,uv(880,0,144,144));
  write(name);pane(.015+rim,base,1.5,15.985-rim,h-rim);write(name+'_pane');transform=(x,y,z)=>[x,y,z];
 }
 const end='end_'+side,pin=left?1.1:14.9,start=left?1.1:.01,stop=left?15.99:14.9;
 box(left?0:14.95,0,2.8,left?1.05:16,40,4.2,steel);
 for(let y of [3.8,19.3,35.2]){
  pipe(pin,y,3.5,y+1.52,.49,'y',silver);
  box(pin-.32,y+.09,3.04,pin+.32,y+1.43,3.96,edge);
 }
 write('end_frame_'+side);
 box(start,0,2.92,stop,3.4,4.08,steel);box(start,39.1,2.92,stop,40,4.08,dark);
 for(let x of [start,stop-.68])box(x,3.4,2.92,x+.68,39.1,4.08,dark);
 for(let x of [start+1,stop-1.8])box(x,12.8,1.45,x+.8,13.85,3.49,edge);
 box(start+.79,12.92,1.04,stop-.79,13.75,1.56,silver);
 pane(start+.68,14.6,3.63,stop-.68,15.56,uv(0,896,1024,64));
 write(end);pane(start+.68,3.4,3.5,stop-.68,39.1);write(end+'_pane');
 // A narrow gasket bridges the sliding track (z=1..2) and the fixed pane (z=3..4).
 const jamb=left?0:15.6;
 box(jamb,0,2.001,jamb+.4,40,2.79,rubber);
 box(jamb+.04,0,2.79,jamb+.36,40,3.02,dark);
 write('jamb_'+side);
 for(let form of ['door','frame','glass']){
  const x=left?0:8,u=x+8;
  box(x,0,3,u,3.4,4);box(x,39.45,3,u,40,4,dark);
  if(form!=='glass'){
   box(jamb,3.4,3,jamb+.4,39.45,4,dark);
   box(jamb+.04,0,2.001,jamb+.36,40,3,rubber);
  }
  if(form==='door')decal(left,x+2,16.65,5.3);
  let band=uv(0,896,1024,64);band[left?2:0]=8;
  pane(x,14.6,3.65,u,15.56,band);
  write('glass_'+side+'_'+form);
 }
 pane(left?0:8,3.4,3.5,left?8:16,39.45);write('glass_inner_'+side);
 // Legacy cabinet ids are from the road side, so the right id is left on the platform.
 for(let modern of [true,false]){
  const name=(modern?'hqu_':'psd_')+side;
  // Match the steel-to-rubber joint on the raised sliding leaf (1.7 + 7 - 1.48).
  const base=modern?1.1:7.22,h=modern?20.79:21.94,z=2.35,w=5.95;
  // Hollow pocket. At full travel the far edge stops 0.8 units short of the back post.
  const top=modern?h:20.63,seal=modern?.25:.42;
  for(const [a,b] of [[z,3.59],[4.71,w]]){
   box(0,0,a,16,base,b);box(0,base,a,.9,h,b);box(15.1,base,a,16,h,b);
   if(!modern)box(.9,top,a,15.1,h,b);
   for(let x of [.9,15.1-seal])box(x,base,a+.05,x+seal,top,b-.05,dark);
   for(let y of [base,top-seal])box(.9+seal,y,a+.05,15.1-seal,y+seal,b-.05,dark);
  }
  // The pocket closure has its own end cap. Avoid the coplanar outer faces at adjoining cabinets.
  const cap=left?15.34:0;
  box(cap,0,3.59,cap+.66,h,4.71);
  const a=left?0:.66,b=left?15.34:16;
  if(!modern)box(a,0,3.59,b,1.65,4.71);
  box(a,modern?20.70:21.75,3.59,b,h,4.71);
  if(!modern){
   // Inset service hatch, trim and key plate below the glass.
   for(let x of [.9,15.02])front(x,.62,5.964,x+.08,base-.67,edge);
   for(let y of [.55,base-.67])front(.9,y,5.964,15.1,y+.07,edge);
   front(7.24,3.22,5.975,8.76,4.34,edge);front(7.34,3.32,5.99,8.66,4.24,rubber);
   
  }
  box(0,h,z,16,h+.54,w);
  if(modern){
   pipe(.01,h+.54,4.15,15.99,1.79,'x',steel,16,true);
   for(let x of [.01,15.99])for(let k=0;k<16;k++){
    const p=(n,r)=>[x,h+.54+r*Math.sin(n*Math.PI/16),4.15+r*Math.cos(n*Math.PI/16)];
    plane([p(k,.01),p(k,1.79),p(k+1,1.79),p(k+1,.01)],[x<8?-1:1,0,0],steel,.7);
   }
  }else{
   box(.04,h+.54,2.42,15.96,h+1.21,5.88);
   let x=left?1:13;front(x,h+.07,5.965,x+2,h+1.18,uv(896,150,128,99));
  }
  // The id denotes the road-side view. Put the compact lens next to the sliding pocket.
  const cx=left?1.78:14.22,y=h+(modern?2.33:1.21);
  box(cx-1.01,y-(modern?.15:0),3.55,cx+1.01,y+.08,4.75,edge);
  // Remove internal mating faces, then make each exposed end one continuous metal skin.
  q=q.filter(face=>{
   const pts=face.slice(1),same=(i,v)=>pts.every(p=>p[i]===v);
   if(same(0,left?16:0))return false;
   if((same(2,3.59)||same(2,4.71)) && pts.every(p=>left?p[0]>=15.34:p[0]<=.66))return false;
   return true;
  });
  const xx=left?16:0;
  plane([[xx,h+.54,z],[xx,0,z],[xx,0,w],[xx,h+.54,w]],[left?1:-1,0,0],steel,.76);
  write(name);
  for(let on of [true,false]){
   box(cx-.93,y+.08,3.63,cx+.93,y+.46,4.67,on?amber:ivory);
   box(cx-.83,y+.46,3.72,cx+.83,y+.53,4.58,on?amber:ivory);
   write(name+(on?'_on':'_off'));
  }
 }
}
// Straight extension. Both L variants share this front pane and a stationary side jamb.
function endFront(name,start,stop){
 box(start,0,3,stop,3.4,4);box(start,39.45,3,stop,40,4,dark);
 for(let x of [start,stop-.32])box(x,3.4,3,x+.32,39.45,4,dark);
 pane(start+.32,14.6,3.65,stop-.32,15.56,uv(0,896,1024,64));write(name);
 pane(start+.32,3.4,3.5,stop-.32,39.45);write(name+'_pane');
}
endFront('end_wall',0,16);
for(let left of [true,false]){
 const side=left?'left':'right',x=left?3.5:12.5,bar=left?1.46:14.54;
 function sidePane(px,y,h,z,w,t){
  for(let sign of [-1,1])plane([[px,h,z],[px,y,z],[px,y,w],[px,h,w]],[sign,0,0],sign<0?t:[t[2],t[1],t[0],t[3]]);
 }
 endFront('corner_front_'+side,left?4.2:0,left?16:11.8);
 // The two straight frames terminate in a single radiused corner extrusion.
 const corners=[];
 for(let k=0;k<4;k++)for(let j=0;j<=4;j++){
  const a=(k+j/4)*Math.PI/2;
  corners.push([x+(k===0||k===3?.49:-.49)+.21*Math.cos(a),3.85+(k<2?.84:-.84)+.21*Math.sin(a)]);
 }
 for(let i=0;i<corners.length;i++){
  const [a,b]=corners[i],[c,d]=corners[(i+1)%corners.length],n=[d-b,0,a-c];
  plane([[a,40,b],[a,0,b],[c,0,d],[c,40,d]],n,steel,.76+.17*Math.abs(n[2])/Math.hypot(...n));
  for(let y of [0,40])plane([[a,y,b],[c,y,d],[x+(c-x)*.001,y,3.85+(d-3.85)*.001],[x+(a-x)*.001,y,3.85+(b-3.85)*.001]],[0,y?1:-1,0],steel);
 }
 for(let y of [3.8,19.3,35.2])pipe(x,y,4.9,y+1.52,.44,'y',silver);
 write('return_post_'+side);
 for(let gate of [false,true]){
  const name=(gate?'return_gate_':'return_wall_')+side;
  box(x-.58,0,4.9,x+.58,3.4,16,steel);
  box(x-.58,39.1,4.9,x+.58,40,16,dark);
  for(let z of [4.9,15.32])box(x-.58,3.4,z,x+.58,39.1,z+.68,dark);
  sidePane(x+(left?.14:-.14),14.6,15.56,5.58,15.32,uv(0,896,1024,64));
  if(gate){
   for(let z of [6.1,14.1])box(Math.min(bar,x),12.8,z,Math.max(bar,x),13.85,z+.72,edge);
   box(bar-.27,12.92,5.91,bar+.27,13.75,15.02,silver);
  }
  write(name);sidePane(x,3.4,39.1,5.58,15.32,glass);write(name+'_pane');
 }
}
// Platform handrails and grille.
for(let type of ['middle','middle_plain','left','right']){

 const L=type==='left', R=type==='right';
 pipe(L?2.16:0,17.42,4,R?13.84:16,.56);pipe(0,2.05,4,16,.32);
 if(L||R) {
  const s=L?-1:1,c=L?2.16:13.84;
  const bend=(a,b)=>[c+s*(1.48+.56*Math.cos(b))*Math.cos(a),15.94+(1.48+.56*Math.cos(b))*Math.sin(a),4+.56*Math.sin(b)];
  for(let i=0;i<12;i++)for(let k=0;k<12;k++){
   let a=i*Math.PI/24,b=k*Math.PI/6,A=a+Math.PI/24,B=b+Math.PI/6;
   let points=[bend(a,b),bend(A,b),bend(A,B),bend(a,B)];
   plane(L?points.reverse():points,[s*Math.cos(a)*Math.cos(b),Math.sin(a)*Math.cos(b),Math.sin(b)],steel,.77+.18*Math.sin(a)*Math.cos(b));
  }
 }
 pipe(15.31,.15,4,R?15.95:17.3,.48,'y');box(14.66,0,3.32,15.97,.38,4.68);
 {pipe(.68,.15,4,L?15.95:17.3,.48,'y');box(.04,0,3.32,1.32,.38,4.68)}

 pane(1.15,13.45,4.12,14.84,14,yellow);
 if(type==='left'||type==='right'){
  const left=type==='left',x=left?7:1.1;decal(left,left?1.5:9.9,6.1,5.65);
  front(x,6.2,4.18,x+7.35,9.5,uv(0,left?258:315,255,56));
 }
 write('railing_'+type);
}
pane(0,2,4,16,17.25);write('rail_pane');
// The straight pane runs four units in from the edge on both arms of a bend.
for(const inner of [false,true]){
 const x=inner?4:12,z=inner?12:4,stem=inner?'inner_corner':'corner';
 for(const [h,r] of [[17.42,.56],[2.05,.32]]){
  pipe(0,h,z,x,r);pipe(x,h,z,16,r,'z');
 }
 for(const [a,c] of [[.68,z],[x,z],[x,15.32]]){
  pipe(a,.15,c,17.4,.48,'y');box(a-.64,0,c-.64,a+.64,.38,c+.64);
 }
 pane(.64,13.45,z+.12,x-.52,14,yellow);sidePane(x-.12,13.45,14,z+.52,15.26,yellow);
 write('railing_'+stem);
 pane(0,2,z,x,17.25);sidePane(x,2,17.25,z,16,glass);write('rail_'+stem+'_pane');
}
for(let warning of [false,true]){
 box(0,0,3,16,2.3,5,frost);box(0,2.3,3.5,16,2.86,4.5);
 for(let k=0;k<9;k++)pipe(.64+1.84*k,2.86,4,16.98,k%8?.205:.45,'y',steel,10);
 pipe(0,17.39,4,16,.59);
 if(warning){box(.02,11,4.46,15.98,12.68,4.81,ink);front(.04,11.06,4.83,15.96,12.61,uv(0,960,1024,64))}
 write(warning?'grille_warning':'grille');
}
// Round braces sit on the street side of the sheet. Each diagonal goes from the
// high foot to the low head, leaving the short stainless handrail supports vertical.
function brace(x,y,u,v,z,r,t){
 const len=Math.hypot(u-x,v-y),nx=(y-v)/len,ny=(u-x)/len;
 const p=(x,y,k)=>[x+r*nx*Math.cos(k),y+r*ny*Math.cos(k),z+r*Math.sin(k)];
 for(let i=0;i<12;i++){
  const lo=i*Math.PI/6,hi=(i+1)*Math.PI/6,mid=(lo+hi)/2;
  plane([p(x,y,lo),p(u,v,lo),p(u,v,hi),p(x,y,hi)],[nx*Math.cos(mid),ny*Math.cos(mid),Math.sin(mid)],t,.81+.16*ny*Math.cos(mid));
 }
}
// Clear every stair nose (4-unit riser and half-unit projection) with one continuous profile.
for(const part of ['flat','start','middle','end','finish','approach'])for(const mirrored of (part==='flat'?[false]:[false,true])){
 const kind='perforated'+(part==='flat'?'':'_'+part)+(mirrored?'_mirror':'');
 const finish=part==='finish', approach=part==='approach';
 const stair=part==='start'||part==='middle'||finish;
 const rise=x=>finish?Math.min(16.025,x+4.56):stair?x+4.56:approach?Math.max(0,x-11.44):0;
 const foot=rise,cuts=finish?[0,11.465,16]:approach?[0,11.44,16]:[0,16];
 for(let k=1;k<cuts.length;k++){
  const a=cuts[k-1],b=cuts[k];
  transform=(x,y,z)=>[x,y+rise(x),z];
  box(a,14.42,1.33,b,15.82,4.3,blue);
  pipe(a,17.58,2.82,b,.34);pipe(a,13.12,6,b,.43);
  // Cap exposed tubes slightly inside the cut to avoid coincident faces on continuous panels.
  for(const x of [a+.008,b-.008])for(const [y,z,r] of [[17.58,2.82,.34],[13.12,6,.43]])for(let j=0;j<16;j++){
   const P=(i,R)=>[x,y+R*Math.cos(i*Math.PI/8),z+R*Math.sin(i*Math.PI/8)];
   plane([P(j,r),P(j+1,r),P(j+1,.001),P(j,.001)],[x<a+.01?-1:1,0,0],silver);
  }
  transform=(x,y,z)=>[x,y,z];
  paneSegment(a,b);
  transform=(x,y,z)=>[x,y+foot(x),z];box(a,0,1.28,b,1.7,4.25,blue);transform=(x,y,z)=>[x,y,z];
 }
 function paneSegment(a,b){
  const pts=[[a,14.42+rise(a),2.27],[a,1.7+foot(a),2.27],[b,1.7+foot(b),2.27],[b,14.42+rise(b),2.27]];
  const ink=uv(768+16*a,384,16*(b-a),512);
  plane(pts,[0,0,1],ink);plane(pts,[0,0,-1],ink);
 }
 for(const x of [.15,15.85])box(x-.14,1.68+rise(x),1.97,x+.14,14.44+rise(x),2.57,blue);
 if(stair)for(let k=0;k<4;k++)box(4*k+.42,4*k+4,1.75,4*k+1.08,rise(4*k+1.08),3.94,blue);

 transform=(x,y,z)=>[x,y,z];
 const post=stair?10:8,h=rise(post);
 box(post-.34,h+15.78,2.54,post+.34,h+17.62,3.09);
 box(post-.34,h+12.27,3.7,post+.34,h+12.87,6.12);
 pipe(post,foot(post)+.7,3.87,h+14.9,.38,'y',blue,12);
 for(const k of [0,8]){
  const x=k+.65,from=k+7.47,to=k+.9;
  pipe(x,foot(x)+1.04,1.74,rise(x)+15,.35,'y',blue,12);
  brace(from,foot(from)+1.37,to,rise(to)+14.81,1.74,.33,blue);
 }
 if(mirrored)q=q.map(([light,...points])=>[light,...points.reverse().map(([x,...v])=>[+(16-x).toFixed(6),...v])]);
 write(kind);
}
// Clip the profiles on the corner bisector x+z=16 and reflect only the finished leg.
// Both rails meet exactly at their own offsets, including the inner grab bar.
for(const inside of [false,true])for(const sheet of [false,true]){
 const cut=z=>inside?z:+(16-z).toFixed(6);
 const run=(build)=>{
  const start=q.length; build();
  const part=q.splice(start).filter(face=>!face.slice(1).every(v=>v[0]===16));
  for(const face of part){for(const v of face.slice(1))if(v[0]===16)v[0]=cut(v[2]);q.push(face);}
 };
 if(sheet){
  run(()=>{
   box(0,0,1.28,16,1.7,4.25,blue);box(0,14.42,1.33,16,15.82,4.3,blue);
   pipe(0,17.58,2.82,16,.34);pipe(0,13.12,6,16,.43);
   pane(0,1.7,2.27,16,14.42,uv(768,384,220,512));
  });
  box(.01,1.7,1.97,.29,14.42,2.57,blue);
  for(const x of inside?[]:[.65,7.4]){
   pipe(x,1.04,1.74,15,.35,'y',blue,12);
   brace(x+5.63,1.37,x+.25,14.81,1.74,.33,blue);
  }
  if(inside){
   pipe(.73,1.12,1.74,15,.35,'y',blue,12);
   box(.47,15.82,2.54,1.04,17.6,3.09);
   box(.47,12.27,2.55,1.04,12.87,6.12);
  }else{
  box(6.36,15.82,2.54,7.04,17.62,3.09);
  box(6.36,12.27,3.7,7.04,12.87,6.12);
  pipe(6.7,.7,3.87,14.9,.38,'y',blue,12);
  }
 }else{
  run(()=>{box(0,0,3,16,2.3,5,frost);box(0,2.3,3.5,16,2.86,4.5);pipe(0,17.39,4,16,.59)});
  for(let k=0;k<(inside?2:6);k++)pipe(.64+1.89*k,2.86,4,16.98,k?.205:.45,'y',steel,10);
 }
 // Recess the end caps slightly, so they never overlap the caps of adjacent straight rails.
 for(const [y,z,r] of sheet?[[17.58,2.82,.34],[13.12,6,.43]]:[[17.39,4,.59]]){
  const point=(i,r)=>[.008,y+r*Math.cos(i*Math.PI/8),z+r*Math.sin(i*Math.PI/8)];
  for(let j=0;j<16;j++)plane([point(j,r),point(j+1,r),point(j+1,.001),point(j,.001)],[-1,0,0],silver,.8);
 }
 const leg=q.slice();
 for(const [shade,...pts] of leg)q.push([shade,...pts.reverse().map(([x,y,z,u,v])=>[cut(z),y,cut(x),u,v])]);
 if(inside && sheet)box(1.97,1.7,1.97,2.57,14.42,2.57,blue);
 else if(sheet)box(13.42,1.7,1.98,14.02,14.42,2.58,blue);
 else pipe(inside?4:12,2.86,4,17.39,.45,'y',steel,12);
 write((sheet?'perforated':'grille')+(inside?'_inner_corner':'_corner'));
}
// Leave the entire sign window open. Only the back, rim and edges remain.
back(0,3.45,3.05,16,12.55,dark);boxSides(0,16,3.05,4.92,3.45,3.45,12.55,12.55,dark);
for(const y of [3.17,12.55])box(0,y,3.05,16,y+.28,4.92,dark);
box(.01,3,3.1,15.99,3.17,4.9,rubber);box(.01,12.83,3.1,15.99,13,4.9,rubber);write('sign');
// The fixed upper cover starts above the information strip. The lower curve,
// map and lamp keep the same local origin so the lettering remains undistorted.
for(const tall of [false,true]){
const top=tall?24:16;
box(0,.85,.4,16,top,5.6,white);
if(tall){
 front(0,13.94,5.608,16,14.04,silver);
 front(0,14.04,5.608,.045,top,silver);
 back(0,13.94,.392,16,14.04,silver);
}
for(let i=0;i<12;i++){
 const p=(x,n)=>[x,.85-.85*Math.sin(n*Math.PI/24),4.75+.85*Math.cos(n*Math.PI/24)];
 plane([p(0,i),p(0,i+1),p(16,i+1),p(16,i)],[0,-1,1],white,.96-i*.025);
 for(let x of [0,16])plane([p(x,i),p(x,i+1),[x,p(x,i+1)[1],.4],[x,p(x,i)[1],.4]],[x?1:-1,0,0],white,.76);
}
back(0,0,.4,16,.85,white);plane([[0,0,.4],[0,0,4.75],[16,0,4.75],[16,0,.4]],[0,-1,0],silver);write(tall?'fascia_tall':'fascia');
if(tall)for(let left of [true,false]){
 const x=left?.4:10.4;
 box(x,.85,5.6,x+5.2,24,16,white);
 box(x,0,5.6,x+5.2,.85,16,silver);
 const edge=left?5.608:10.392;
 plane([[edge,14.04,5.6],[edge,13.94,5.6],[edge,13.94,16],[edge,14.04,16]],[left?1:-1,0,0],silver);
 write('fascia_return_'+(left?'left':'right'));
}
}
for(let on of [true,false]){box(6.57,1.36,5.66,9.43,2.35,5.88,rubber);box(6.72,1.49,5.88,9.28,2.22,5.99,on?amber:ivory);write(on?'lamp_on':'lamp_off')}
// Readers are fitted only on the approach deck. The reverse deck has a blank black panel.
tex='gates';
const arrow=uv(16,788,186,182),cross=uv(218,788,186,182),go=uv(420,788,186,182);
for(const mode of ['closed','open','side']){
 const side=mode==='side',x=side?-4:12,lit=mode==='open';
 // Continuous cylindrical end columns and an inset centre bridge at the rotor.
 for(const sign of [-1,1]){
  const z=8+sign*8.6,lo=sign>0?10.32:z,hi=sign>0?z:5.68;
  const h=d=>15.96-Math.max(0,Math.abs(d-8)-2.32)*.226;
  for(let xx of [x,x+4])plane([[xx,h(lo),lo],[xx,.24,lo],[xx,.24,hi],[xx,h(hi),hi]],[xx===x?-1:1,0,0],steel,.76);
  if(sign>0)back(x,.24,lo,x+4,h(lo),steel);else front(x,.24,hi,x+4,h(hi),steel);
  sloped(x,x+4,lo,h(lo),hi,h(hi),steel);
  plane([[x,.24,lo],[x,.24,hi],[x+4,.24,hi],[x+4,.24,lo]],[0,-1,0],edge,.62);
  const pt=(i,r,bottom)=>{const a=Math.PI*i/24,dx=r*Math.cos(a),d=z+sign*Math.min(r*Math.sin(a),1.82);return [x+2+dx,bottom?.24:h(d),d]};
  for(let i=0;i<24;i++){
   const a=Math.PI*(i+.5)/24;
   plane([pt(i,2,false),pt(i,2,true),pt(i+1,2,true),pt(i+1,2,false)],[Math.cos(a),0,sign*Math.sin(a)],[.1+i*.157,.05,.1+(i+1)*.157,1.95],.81+.085*Math.cos(2*a));
   for(let b of [false,true])plane([pt(i,2,b),pt(i,.012,b),pt(i+1,.012,b),pt(i+1,2,b)],[0,b?-1:1,0],b?edge:silver,b?.59:.91);
  }
  if(!side){
   const depth=8+sign*10.434;
   if(sign===1){
    front(x+1.22,10.98,depth,x+2.78,11.81,rubber);front(x+1.29,11.09,depth+.012,x+2.71,11.69,dark);
   }else back(x+1.2,6.5,depth,x+2.8,8.32,cross);
  }
 }
 box(x+.06,.25,5.68,x+3.94,.98,10.32);box(x+.03,13.98,5.68,x+3.97,15.96,10.32);
 box(x+1.78,.98,5.68,x+3.91,13.98,10.32);
 if(!side){
  box(x-.02,13.27,7.08,x+1.78,13.97,8.92,rubber);
  sloped(x+.16,x+3.84,10.32,15.993,17.24,14.429,uv(285,6,320,704));
  sloped(x+.16,x+3.84,-1.24,14.429,5.68,15.993,dark);
  box(x+.28,15.96,8.59,x+3.72,16.02,9.29,lit?green:ivory);
 }
 write('barrier_'+mode);
 box(x+.15,0,-2.35,x+3.85,.48,18.35,rubber);
 box(x,.48,-2.6,x+4,14,18.6);
 for(let s of [-1,1]){
  const xx=x+(s>0?4:0);
  // Thin, recessed-looking service cover seams and paired optical eyes.
  for(const z of [1.25,7.38,8.62,14.75])box(xx-.012,.54,z,xx+.012,13.95,z+.048,edge);
  box(xx-.03,10.05,-2.38,xx+.03,10.86,18.38,rubber);
  for(const z of [-.5,4.55,11.45,16.5])box(xx-.054,10.16,z-.33,xx+.054,10.75,z+.33,ink);
  box(xx-.018,2.98,7.47,xx+.018,13.95,8.53,dark);
 }
 wedge(x,x+4,-2.6,6,14,14.42,15.84,steel);box(x,14,6,x+4,15.84,10);
 wedge(x,x+4,10,18.6,14,15.84,14.42,steel);
 box(x+.1,15.84,7.32,x+3.9,15.98,8.68,lit?green:white);
 if(!side){
  sloped(x+.1,x+3.9,-2.56,14.46,5.94,15.862,dark);
  sloped(x+.1,x+3.9,10.06,15.862,18.56,14.46,uv(642,0,370,860));
  front(x+.35,9.22,18.622,x+3.65,13.64,uv(0,270,252,207));
  front(x+.63,4.34,18.625,x+3.37,6.81,lit?go:arrow);back(x+.65,6,-2.625,x+3.35,8.5,cross);
  box(x+1.02,2.4,18.6,x+2.98,3.05,18.685,dark);
 }
 write('fan_barrier_'+mode);
}
// Reuse the tested double-sector motion, with slim ruby mouldings and BRT UVs.
for(let part of ['outer','inner']){
 let el=JSON.parse(fs.readFileSync(file('ticket_barrier_'+part))).elements[0];
 q=el.lted_quads.map(([shade,...p])=>[shade,...p.map(([x,y,z])=>[x,y,8+(z-8)*.75,...(part==='outer'?wine:red).slice(0,2)])]);
 write('fan_barrier_'+part);
}
tex='machines';
// Sweep the side profile through the curved red pedestal and the inclined display.
function faceOnSlope(x,u,y,h,z,w,t){plane([[x,h,z],[x,y,w],[u,y,w],[u,h,z]],[0,0,1],t)}
const rear=1.3;
function profile(rows,t,art){
 for(let i=1;i<rows.length;i++){
  let [y,f]=rows[i-1],[h,r]=rows[i];
  for(let x of [3,13])plane([[x,h,rear],[x,y,rear],[x,y,f],[x,h,r]],[x===3?-1:1,0,0],t,.74);
  plane([[3,h,rear],[3,y,rear],[13,y,rear],[13,h,rear]],[0,0,-1],t,.82);
  faceOnSlope(3,13,y,h,r,f,t);
  if(art && y>=.8 && h<=12.86){
   const v=k=>art[3]+(art[1]-art[3])*(k-.8)/12.06;
   faceOnSlope(3.37,12.63,y,h,r+.026,f+.026,[art[0],v(h),art[2],v(y)]);
  }
 }
}
box(3.15,0,rear,12.85,.33,12.25,dark);
const body=[[.33,12.4],[.8,12.21],[2,11.63],[4,11.2],[5.5,11.16],[7,11.44],[9,12.22],[11,13.32],[12.86,14.24],[13.46,14.36]];
profile(body,red,uv(645,0,365,672));
plane([[3,.33,rear],[3,.33,12.4],[13,.33,12.4],[13,.33,rear]],[0,-1,0],red,.65);
box(5.02,12.99,14.23,7.27,13.17,14.38,dark);
box(3,13.46,rear,13,16,10.94,red);
box(3,13.46,10.94,3.82,16,14.36,red);box(12.14,13.46,10.94,13,16,14.36,red);
// Seal the reader recess against both curved halves. The sill and soffit span the full opening.
box(3.82,13.46,10.94,8.08,16,14.27,rubber);
front(3.84,13.49,14.29,8.06,15.88,uv(0,400,252,190));
box(8.08,13.46,10.94,12.14,13.65,14.31,wine);
front(8.08,13.65,10.96,12.14,16,dark);
sloped(3.82,8.08,14.27,13.46,14.36,13.46,red);
sloped(8.08,12.14,14.31,13.46,14.36,13.46,red);
plane([[3.82,16,10.94],[3.82,16,14.36],[12.14,16,14.36],[12.14,16,10.94]],[0,-1,0],wine,.65);
write('processor_bottom');
profile([[0,14.36],[.24,14.35],[.49,14.21],[.68,13.9]],red);
profile([[.68,13.9],[1.4,13.6],[5.5,11.89],[10,10.015],[15.42,7.755],[15.69,7.57],[15.83,7.31]],dark);
sloped(3,13,rear,15.83,7.31,15.83,dark);
faceOnSlope(4.68,11.32,2.31,14.29,8.266,13.26,uv(284,0,340,604));
faceOnSlope(4.2,11.8,.83,2.12,13.34,13.88,uv(0,270,252,112));write('processor_top');
// Concourse ticketing equipment. Keep the wall machine's LED plane aligned
// with XiamenTicketMachineRenderer, including on existing saved machines.
tex='recessed';
const inox=uv(0,0,256,128),onyx=uv(460,8,30,100),graphite=uv(260,0,56,125),plum=uv(328,0,50,125);
function casing(y,h,z,w,t){
 for(const l of [.015,15.1])box(l,y,z,l+.885,h,w,t);
}
for(let off of [false,true]){
 box(.9,0,0,15.1,16,9.4,inox);
 casing(0,16,0,12.51,inox);
 box(.94,.33,9.4,15.06,6.9,10.27,inox);
 box(.92,.05,9.4,15.08,.33,10.14,graphite);
 box(.91,6.9,9.4,15.09,7.21,12.9,graphite);
 box(.91,7.21,9.4,15.09,11.61,15,inox);
 // Recessed ticket collection slot and projecting contactless reader.
 box(4.93,8.03,15,11.07,11.08,15.12,onyx);
 front(5.08,8.19,15.135,10.92,10.92,uv(562,910,352,114));
 box(1.69,11.61,10.22,9.14,11.75,14.79,onyx);
 sloped(1.71,9.12,10.26,11.766,14.76,11.766,uv(0,910,556,114));
 box(.91,11.61,9.4,15.09,16,10.19,inox);
 front(1.33,12.49,10.215,6.1,14.72,uv(0,728,360,135));
 box(6.42,12.08,10.19,8.92,15.02,10.96,onyx);
 front(6.46,12.11,10.979,8.88,14.99,uv(368,728,190,174));
 front(9,12.39,10.214,10.3,14.84,uv(564,728,100,142));
 box(10.62,12.6,10.19,12.08,14.98,11.27,onyx);
 front(10.62,12.6,11.29,12.08,14.98,uv(670,728,102,155));
 front(12.17,12.86,10.21,13.57,14.85,uv(772,728,108,140));
 box(.91,15.46,10.19,15.09,16,10.53,inox);
 write('sale_bottom'+(off?'_off':''));
 casing(0,16,0,12.51,inox);
 box(.9,0,0,15.1,16,8.68,inox);
 // The left strip and LCD lie on the same incline, 1.6 units deep.
 faceOnSlope(.9,15.1,0,8.2,8.73,10.33,onyx);
 for(let x of [.9,15.1])plane([[x,8.2,8.68],[x,0,8.68],[x,0,10.33],[x,8.2,8.73]],[x<8?-1:1,0,0],onyx);
 function panel(x,u,y,h,t){faceOnSlope(x,u,y,h,8.76+(8.2-h)*1.6/8.2,8.76+(8.2-y)*1.6/8.2,t)}
 panel(1.14,3.36,.77,7.45,uv(656,352,172,368));
 panel(3.62,12.88,.77,7.45,off?graphite:uv(0,352,648,368));
 box(.9,8.2,8.68,15.1,10.44,9.78,inox);
 box(.9,10.44,8.68,15.1,10.83,12.29,inox);
 box(.9,10.83,8.68,15.1,15.32,12.44,onyx);
 front(1.63,11.36,12.48,14.37,14.85,off?onyx:uv(0,132,1024,216));
 box(.9,15.32,8.68,15.1,16,12.51,inox);
 write('sale_top'+(off?'_off':''));
}
tex='concourse';
// Rounded front corners, with continuous side and top skins.
function cabinetCurve(x,u,y,h,z,w,r,t){
 const pts=[[x,z],[x,w-r]];
 for(let i=1;i<=6;i++)pts.push([x+r-r*Math.cos(i*Math.PI/12),w-r+r*Math.sin(i*Math.PI/12)]);
 for(let i=6;i>=0;i--)pts.push([u-r+r*Math.cos(i*Math.PI/12),w-r+r*Math.sin(i*Math.PI/12)]);
 pts.push([u,z]);
 for(let i=1;i<pts.length;i++){
  let [a,b]=pts[i-1],[c,d]=pts[i];
  // Continue the grain across the bevel instead of repeating a whole sheet on each facet.
  const at=s=>t[0]+(s-x)/(u-x)*(t[2]-t[0]);
  const strip=c>a?[at(a),t[1],at(c),t[3]]:t;
  plane([[a,h,b],[a,y,b],[c,y,d],[c,h,d]],[b-d,0,c-a],strip,.71+.22*(c-a)/Math.hypot(c-a,d-b));
  if(c>a)for(let k of [y,h])plane([[a,k,z],[a,k,b],[c,k,d],[c,k,z]],[0,k===h?1:-1,0],strip,k===h?1:.6);
 }
 back(x,y,z,u,h,t);
}
function roundedHeader(x,u,z,w,h,t,depth=2.15){
 let head=h-depth,edge=head-.55;
 box(x,edge,z,u,head,w-.35,inox);
 const stops=[0,.22,.43,.57,.655,.7];
 const v=y=>t[3]-(y-head)*(t[3]-t[1])/(h-head);
 const clip=s=>t[0]+s*(t[2]-t[0])/(u-x);
 for(let i=1;i<stops.length+1;i++){
  let y=i===1?head:h-.7+stops[i-2],k=h-.7+stops[i-1];
  let r=m=>m<h-.7?0:.7-Math.sqrt(Math.max(0,.49-(m-h+.7)**2));
  let a=r(y),b=r(k);
  for(const side of [-1,1]){
   let l=side<0?x+a:u-a,j=side<0?x+b:u-b;
   plane([[j,k,z],[l,y,z],[l,y,w],[j,k,w]],[side,0,0],inox,.76+b*.26);
  }
  plane([[x+b,k,z],[x+a,y,z],[u-a,y,z],[u-b,k,z]],[0,0,-1],inox);
  let start=q.length;
  plane([[x+b,k,w],[x+a,y,w],[u-a,y,w],[u-b,k,w]],[0,0,1],[clip(b),v(k),clip(u-x-b),v(y)],1);
  for(let pt of q[start].slice(1))pt[3]=+clip(pt[0]-x).toFixed(6);
 }
 sloped(x+.7,u-.7,z,h,w,h,inox);
}
// Passenger service terminal with a recessed waist, a projecting purple desk and a lower rail.
cabinetCurve(2.05,13.95,0,.45,3.12,10.5,.85,graphite);
cabinetCurve(1.87,14.13,.45,7.31,3,9.97,.92,inox);
cabinetCurve(1.87,14.13,7.31,13.54,3,9.97,.92,inox);
// Reader tray and the three raised pads use separate crops from the rectified desktop.
cabinetCurve(2.96,13.04,9.97,12.17,9.97,14.34,.72,inox);
cabinetCurve(3.02,12.98,12.17,12.23,9.97,14.28,.72,plum);
sloped(3.39,12.61,10.03,12.247,13.97,12.247,uv(0,930,416,92));
for(const [a,c,y,z,h] of [[30,78,45,84,.12],[117,229,22,83,.14],[258,377,6,79,.29]]){
 let l=3.26+a*9.48/416,r=3.26+c*9.48/416,t=10.03+y*4.02/92,b=10.03+z*4.02/92;
 box(l,12.23,t,r,12.23+h,b,onyx);
 sloped(l,r,t,12.25+h,b,12.25+h,uv(a,930+y,c-a,z-y));
}
for(let x of [2.42,13.58])pipe(x,7.64,9.25,11.06,.26,'z',inox);
pipe(2.22,7.64,11.06,13.78,.32,'x',inox);
for(let x of [2.22,13.78])for(let i=0;i<16;i+=2){
 const ring=k=>[x,7.64+.32*Math.cos(k*Math.PI/8),11.06+.32*Math.sin(k*Math.PI/8)];
 plane([[x,7.64,11.06],ring(i),ring(i+1),ring(i+2)],[x<8?-1:1,0,0],inox,.77);
}
box(1.87,13.54,3,14.13,28.74,9.64,inox);
box(1.91,13.54,9.64,14.09,29.29,9.98,onyx);
front(6.55,14.12,10.01,13.59,29.13,uv(0,132,446,792));
front(3.14,16.67,10.01,6.31,26.38,uv(452,269,166,490));
box(3.56,15.37,9.98,5.97,15.86,10.2,graphite);
roundedHeader(1.87,14.13,3,9.99,32,uv(452,132,570,130),2.71);
write('passenger_terminal');
// The stainless processor is a separate model. Keep both older S-shaped IDs.
// IMG_140440: the rear is plumb. The base flares toward the reader ledge,
// then the whole black face and yellow crown lean back as a single plane.
const rearMetro=5.3;
cabinetCurve(3.34,12.66,0,.45,5.42,9.73,.93,graphite);
cabinetCurve(3.24,12.76,.45,.94,rearMetro,9.84,1,inox);
transform=(x,y,z)=>[x,y,z===rearMetro?z:z+(y-.94)*.145];
cabinetCurve(3.2,12.8,.94,16,rearMetro,9.84,1.06,inox);
box(6.45,11.88,9.84,9.55,13.46,9.94,graphite);
// Use a level slot, independent of the perspective of the original cabinet photo.
box(6.55,11.98,9.94,9.45,13.36,10.05,onyx);
box(6.68,12.26,10.05,9.32,13.17,10.085,graphite);
box(6.78,12.52,10.085,9.22,13.02,10.105,onyx);
box(6.66,12.16,10.05,9.34,12.32,10.36,graphite);
box(6.66,12.29,10.36,9.34,12.34,10.4,inox);
write('metro_processor_bottom');
transform=(x,y,z)=>[x,y,z===rearMetro?z:z-y*.135];
box(3.2,0,rearMetro,12.8,13.95,9.78,inox);
box(3.23,0,9.78,12.77,14.5,10.12,onyx);
front(4.72,3.22,10.154,11.28,14.45,uv(624,268,398,628));
front(3.48,.56,10.154,12.52,2.76,uv(502,0,490,128));
roundedHeader(3.2,12.8,rearMetro,10.13,16,uv(424,930,595,92),1.5);
transform=(x,y,z)=>[x,y,z];
sloped(3.64,12.36,10.12,.025,11.76,.025,uv(456,868,154,54));
write('metro_processor_top');
box(.04,0,0,15.96,32,1.21,graphite);
box(.12,.09,1.21,15.88,31.91,1.52,onyx);
box(.14,26.99,1.52,15.86,27.15,1.65,graphite);
write('exit_information');
front(.25,.22,1.56,15.75,31.78,[0,0,16,16]);
write('exit_face');
// Circular arms at 120 degrees about the original inclined spindle.
tex='gates';
for(let i=0;i<3;i++){
 const a=i*2*Math.PI/3,c=Math.cos(a),s=Math.sin(a);
 transform=(x,y,z)=>{
  let X=x-11.47,Y=y-12.85,Z=z-8,across=(Y-X)/Math.SQRT2,along=(X+Y)/Math.SQRT2,v=c*across-s*Z;
  return [11.47+(along-v)/Math.SQRT2,12.85+(along+v)/Math.SQRT2,8+s*across+c*Z];
 };
 // Rotate normals as vectors too when winding the two lower arms.
 for(let k=0;k<16;k++){
  const p=(m,x,r=.24)=>[x,12.85+r*Math.cos(m*Math.PI/8),8+r*Math.sin(m*Math.PI/8)];
  const v=transform(...p(k+.5,11.47)).map((u,i)=>u-[11.47,12.85,8][i]);
  plane([p(k,1.28),p(k+1,1.28),p(k+1,11.47),p(k,11.47)],v,steel,.76+.21*Math.cos(k*Math.PI/8));
  const normal=transform(10.47,12.85,8).map((u,i)=>u-[11.47,12.85,8][i]);
  plane([p(k,1.28),p(k+1,1.28),p(k+1,1.28,.005),p(k,1.28,.005)],normal,silver);
 }
}
transform=(x,y,z)=>[11.47+(x-y)/Math.SQRT2,12.85+(x+y)/Math.SQRT2,8+z];
for(let i=0;i<24;i++){
 const p=(k,x,r=.665)=>[x,r*Math.cos(k*Math.PI/12),r*Math.sin(k*Math.PI/12)];
 plane([p(i,-.57),p(i+1,-.57),p(i+1,1.02),p(i,1.02)],transform(...p(i+.5,0)).map((u,i)=>u-[11.47,12.85,8][i]),steel);
 for(let end of [-.57,1.02])plane([p(i,end),p(i+1,end),p(i+1,end,.005),p(i,end,.005)],[end,end,0],rubber);
}
write('barrier_rotor');
