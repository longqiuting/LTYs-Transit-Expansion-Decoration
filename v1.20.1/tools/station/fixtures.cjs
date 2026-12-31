// Millimetre details in model units (16 per block). Positive Z faces the viewer.
const fs=require('fs'),path=require('path'),{quad}=require('../psd/gen-gates.js');
const root=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte/rawmodels');
const uv=(x,y,w,h)=>[x+2,y+2,x+w-2,y+h-2].map(v=>v/64);
const steel=uv(0,0,256,128),[white,red,black,gray,blue,yellow,bronze,tint,light,coal,brown,wine]=Array.from({length:12},(_,i)=>uv(256+i*64,0,64,128));
let q=[];
function save(id,texture='hall'){
 if(!q.length)throw Error(id);
 fs.writeFileSync(path.join(root,'xm_'+id+'.json'),JSON.stringify({textures:{tex:'xm_'+texture},elements:[{name:id,lted_quads:q}]}).replaceAll('],[0.','],\n[0.')+'\n');q=[];
}
function face(pts,n,t,s=.9){quad(q,pts,n,s,t)}
function card(l,y,z,r,h,t,both=false){
 face([[l,h,z],[l,y,z],[r,y,z],[r,h,z]],[0,0,1],t);
 if(both)face([[r,h,z-.025],[r,y,z-.025],[l,y,z-.025],[l,h,z-.025]],[0,0,-1],t);
}
function side(x,y,z,h,w,t,n){let [a,b]=n===1?[w,z]:[z,w];face([[x,h,a],[x,y,a],[x,y,b],[x,h,b]],[n,0,0],t,.8)}
function box(l,y,z,r,h,w,t=steel){
 if(!(l<r&&h>y&&w>z))throw Error([l,y,z,r,h,w]);
 card(l,y,w,r,h,t); face([[r,h,z],[r,y,z],[l,y,z],[l,h,z]],[0,0,-1],t);
 side(l,y,z,h,w,t,-1);side(r,y,z,h,w,t,1);
 for(let k of [y,h])face([[l,k,z],[l,k,w],[r,k,w],[r,k,z]],[0,k===y?-1:1,0],t,k===y?.65:1);
}
// Left and right leaves move 12 units into the jambs. Keep the seal on the moving part.
for(const odd of [false,true])for(const right of [false,true])for(const top of [false,true]){
 const id=(odd?'lift_odd_':'lift_')+(right?'right':'left')+(top?'_top':'_bottom'),x=right?(odd?-8:0):4,u=x+(odd?20:12);
 const l=x+1.26+(odd?4:0),r=u-1.26-(odd?4:0);
 for(let a of [x,u-1.12])box(a,0,.16,a+1.12,16,1.89);
 box(x+1.12,top?13.7:0,.16,u-1.12,top?16:2.15,1.89);
 for(let a of [x+1.12,u-1.24])box(a,top?0:2.15,.76,a+.12,top?13.7:16,1.24,gray);
 if(top){box(x+1.24,13.57,.76,u-1.24,13.7,1.24,gray);let t=uv(right?512:0,128,512,136);
  card(l,.16,1.09,r,2.68,t);
  face([[r,2.68,.91],[r,.16,.91],[l,.16,.91],[l,2.68,.91]],[0,0,-1],t)}
 else box(x+1.24,2.15,.76,u-1.24,2.28,1.24,gray);
 save(id);
 card(x+1.24,top?0:2.28,1,u-1.24,top?2.4:16,[0,7.2,16,13.8],true);
 if(top)card(x+1.24,2.4,1,u-1.24,13.57,[0,.1,16,6.8],true);
 save(id+'_glass','glazing');
}
box(3.45,0,3.5,12.55,.55,12.5,white);box(4.55,.55,5.1,11.45,30.8,10.9,white);
box(4.95,.98,10.9,11.05,16.31,11.02,gray);card(5,1.03,11.045,11,16.26,uv(0,264,342,752));
box(4.94,17.02,10.9,11.06,30.05,11.06,red);card(5.47,19.12,11.08,10.3,28.95,uv(344,264,368,472));
card(5.17,17.21,11.08,10.83,18.91,uv(344,738,420,94));card(5.13,30.08,10.92,10.87,30.77,uv(344,840,420,64));
for(let x of [4.53,11.47])side(x,1.1,5.78,29.5,10.22,uv(768,264,128,752),x<8?-1:1);
for(let y of [6.1,21.7]){
 for(let h of [y,y+3.5])box(10.52,h,11.02,10.74,h+.17,11.42);
 box(10.52,y,11.42,10.74,y+3.67,11.58);
}
box(7.08,30.8,7.01,8.92,31,8.99,wine);box(7.18,31,7.14,8.82,31.85,8.86,red);box(7.27,31.85,7.28,8.73,31.96,8.72,wine);
save('aed');card(5.47,19.12,11.19,10.3,28.95,[0,1,16,6]);save('aed_glass','glazing');
// Stadium cross section. The open ends have a real inner wall and a narrow folded lip.
function caps(y,h,t,r=3.14){
 for(let d of [-1,1])for(let i=0;i<12;i++){
  let a=i*Math.PI/12,b=(i+1)*Math.PI/12,m=(a+b)/2;
  const v=(a,y,r)=>[8+d*(4.41+Math.sin(a)*r),y,8+Math.cos(a)*r];
  for(let k of [r,r-.24]){
   let s=k===r?1:-1;
   face([v(a,h,k),v(a,y,k),v(b,y,k),v(b,h,k)],[s*d*Math.sin(m),0,s*Math.cos(m)],[t[0]+i*(t[2]-t[0])/12,t[1],t[0]+(i+1)*(t[2]-t[0])/12,t[3]],k===r?.77+.16*Math.cos(m):.61);
  }
  for(let k of [y,h])face([v(a,k,r),v(a,k,r-.24),v(b,k,r-.24),v(b,k,r)],[0,k===h?1:-1,0],t,k===h?1:.6);
 }
}
for(let clear of [true,false]){
 const id=clear?'bin_window':'bin_solid';
 caps(0,13.32,steel);caps(13.32,13.4,black,3.09);caps(13.4,15.2,steel);
 for(let z of [4.86,10.9]){
  box(3.59,0,z,12.41,clear?1.93:13.32,z+.24);
  if(clear)for(let x of [3.59,12.04])box(x,1.93,z,x+.37,13.32,z+.24);
  box(3.59,13.32,z+.04,12.41,13.4,z+.2,black);box(3.59,13.4,z,12.41,15.2,z+.24);
 }
 box(7.79,clear?1.93:.55,clear?4.89:5.1,8.21,15.2,clear?11.11:10.9);
 // Join both semicircles to the rectangular base, inside the curved steel shell.
 box(3.59,.02,5.1,12.41,.5,10.9,gray);
 for(const d of [-1,1])for(let j=0;j<6;j++){
  const v=(k,y,s)=>[8+d*(4.41+2.93*Math.sin(k*Math.PI/12)),y,8+s*Math.max(.035,2.93*Math.cos(k*Math.PI/12))];
  for(const y of [.02,.5])face([v(j,y,-1),v(j,y,1),v(j+1,y,1),v(j+1,y,-1)],[0,y>.1?1:-1,0],gray,.73);
 }
 for(let i=0;i<2;i++){
  let c=i?10.18:5.82;
  if(clear){
   box(c-1.49,10.1,10.95,c+1.49,13.41,11.15);card(c-1.47,10.15,11.17,c+1.47,13.35,uv(i?592:400,450,188,164));
   box(c-1.76,.5,5.21,c+1.76,1.02,10.8,gray);
  }else{
   card(c-1.55,3.16,11.17,c+1.55,11.81,uv(i?198:0,450,196,550));
   for(let z of [5.12,10.76])box(i?8.21:2.65,12.17,z,i?13.35:7.79,13.79,z+.1,i?yellow:blue);
   for(let x of [i?8.21:2.57,i?13.35:7.71])box(x,12.17,5.22,x+.08,13.79,10.76,i?yellow:blue);
   box(i?8.21:2.42,1,5.14,i?13.58:7.79,12.05,10.86,i?yellow:blue);

  }
 }
 save(id,'bins');
}
// Contents grow from the base. The bag print is separate from the glazing.
for(const outdoor of [false,true]){
 for(let j=0;j<2;j++){
  const l=outdoor?(j?9.14:1.9):(j?8.28:3.98),u=outdoor?(j?14.1:6.86):(j?12.02:7.72);
  const z=outdoor?5.59:5.32,w=outdoor?10.41:10.59,h=outdoor?3.32:13.22;
  const t=uv(j?723:420,641,210,295);
  box(l,0,z,u,h,w,t);
  for(let k=0;k<3;k++){
   let a=l+.14+(u-l-.25)*k/3;
   box(a,h,z+.16+(k%2)*.51,a+(u-l)*.27,h+.19+.18*((j+k)%3),w-.35,t);
  }
 }
 save(outdoor?'bin_outdoor_fill':'bin_fill','bins');
}
// Recessed translucent windows on both faces of each chamber. Keep the divider and labels clear.
for(const [l,r] of [[3.96,7.79],[8.21,12.04]])for(const z of [4.94,11.09]){
 card(l,1.93,z,r,13.32,[0,14.3,16,15.9],true);
}
save('bin_window_glass','glazing');
// Existing street bin, including two separate apertures and the raised cigarette stub box.
box(.66,0,4.73,15.34,.78,11.27,bronze);
box(1.11,.78,4.85,14.89,6.94,11,black);
for(let x of [.66,14.89])box(x,.78,4.73,x+.45,12.84,11.27,bronze);
for(let i=0;i<2;i++){
 let x=i?8.36:1.11,u=i?14.89:7.64;
 box(x,.78,11,u,8.97,11.25,i?bronze:steel);card(x+.02,.82,11.27,u-.02,8.94,uv(i?268:0,128,268,314));
 let lock=i?x+.52:u-.52;
 box(lock-.31,5.78,11.25,lock+.31,6.65,11.41,steel);box(lock-.1,6.12,11.41,lock+.1,6.4,11.44,gray);
 box(x,6.94,4.74,u,8.97,5.15,bronze);
 for(let z of [4.73,10.54])box(x,8.97,z,u,9.44,z+.73,bronze);
 for(let a of [x,u-.7])box(a,8.97,5.46,a+.7,9.44,10.54,bronze);
}
box(7.64,.78,4.74,8.36,9.44,11.26,coal);box(6.96,9.44,5.18,9.04,15.74,11.27,gray);
card(6.98,9.46,11.29,9.02,15.73,uv(536,128,124,314));
for(let d of [-1,1]){
 const c=8+d*6.25;
 box(d<0?c:9.04,13.48,4.73,d<0?6.96:c,13.93,11.27,bronze);
 for(let i=0;i<8;i++){
  let a=i*Math.PI/16,b=(i+1)*Math.PI/16,m=(a+b)/2;
  const v=(a,r,z)=>[c+d*r*Math.cos(a),12.84+r*Math.sin(a),z];
  for(let r of [.64,1.09]){let s=r===.64?-1:1;face([v(a,r,4.73),v(a,r,11.27),v(b,r,11.27),v(b,r,4.73)],[s*d*Math.cos(m),s*Math.sin(m),0],uv(650,0,38,128),.8+.18*Math.sin(m))}
  for(let z of [4.73,11.27])face([v(a,.64,z),v(b,.64,z),v(b,1.09,z),v(a,1.09,z)],[0,0,z<8?-1:1],bronze);
 }
}
save('bin_outdoor','bins');
// A continuous curved seat pan, rolled lips and two oval dividers. Posts stand below the outer seats.
for(let i=0;i<20;i++){
 const pt=(n,x,h)=>{let a=(n-10)*Math.PI/26;return [x,h+1.31*(1-Math.cos(a)),8+5.4*Math.sin(a)]};
 for(let h of [6.83,7.31])face([pt(i,.09,h),pt(i+1,.09,h),pt(i+1,15.91,h),pt(i,15.91,h)],[0,h>7?1:-1,0],[steel[0],steel[1]+i*(steel[3]-steel[1])/20,steel[2],steel[1]+(i+1)*(steel[3]-steel[1])/20],h>7?.93-.065*Math.cos((i-9.5)*.26):.69);
 for(let x of [.09,15.91])face([pt(i,x,6.83),pt(i+1,x,6.83),pt(i+1,x,7.31),pt(i,x,7.31)],[x<8?-1:1,0,0],steel,.82);
 if(i===0||i===19){let n=i===0?0:20;face([pt(n,.09,7.31),pt(n,.09,6.83),pt(n,15.91,6.83),pt(n,15.91,7.31)],[0,0,i===0?-1:1],steel)}
}
box(.08,5.63,7.06,15.92,6.84,8.94,gray);save('seat');
for(let [y,h,r] of [[0,.31,1.85],[.31,4.71,1.08],[4.71,5.64,.84]])for(let i=0;i<16;i++){
 let a=i*Math.PI/8,b=(i+1)*Math.PI/8,m=(a+b)/2;
 const v=(a,y,r)=>[8+r*Math.sin(a),y,8+r*Math.cos(a)];
 face([v(a,h,r),v(a,y,r),v(b,y,r),v(b,h,r)],[Math.sin(m),0,Math.cos(m)],steel,.77+.19*Math.sin(3*m));
 if(h<5)face([v(a,h,r),v(b,h,r),v(b,h,.8),v(a,h,.8)],[0,1,0],steel);
}
save('leg');
for(let i=0;i<32;i++){
 const v=(n,x,r)=>[x,9.93+(2.98-r)*Math.sin(n*Math.PI/16),8+(4.87-r)*Math.cos(n*Math.PI/16)];
 let m=(i+.5)*Math.PI/16;
 for(let x of [15.59,16.41])face([v(i,x,0),v(i+1,x,0),v(i+1,x,.46),v(i,x,.46)],[x<16?-1:1,0,0],steel,.83);
 for(let r of [0,.46]){let s=r?-1:1;face([v(i,15.59,r),v(i+1,15.59,r),v(i+1,16.41,r),v(i,16.41,r)],[0,s*Math.sin(m),s*Math.cos(m)],steel,.86+.12*s*Math.sin(m))}
}
save('arm');
box(1.52,.42,.03,14.48,31.58,.62,tint);save('map');
card(1.44,.36,.66,14.56,31.64,[0,0,16,16]);save('map_face');
card(0,0,.12,16,16,[0,0,16,16]);save('name_face');
