// Millimetre details in model units (16 per block). Positive Z faces the viewer.
const fs=require('fs'),path=require('path'),{quad}=require('../psd/gen-gates.js');
const root=path.resolve(__dirname,'../../src/main/resources/assets/mtrlte/rawmodels');
const uv=(x,y,w,h)=>[x+2,y+2,x+w-2,y+h-2].map(v=>v/64);
const steel=uv(0,0,256,128),[white,red,black,gray,blue,yellow,green,tint,light,coal,brown,wine]=Array.from({length:12},(_,i)=>uv(256+i*64,0,64,128));
let q=[];
function save(id,texture='service'){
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
const tau=2*Math.PI,cos=Math.cos,sin=Math.sin;
const cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x],unit=a=>a.map(v=>v/Math.hypot(...a));
function tube(a,b,r,t,n=8,end=r){
 const axis=unit(b.map((v,i)=>v-a[i])),u=unit(cross(axis,Math.abs(axis[1])>.94?[1,0,0]:[0,1,0])),v=cross(axis,u);
 const dir=i=>u.map((x,j)=>x*cos(tau*i/n)+v[j]*sin(tau*i/n));
 const point=(p,r,i)=>p.map((x,j)=>x+r*dir(i)[j]);
 for(let i=0;i<n;i++){
  const normal=dir(i+.5);face([point(b,end,i),point(a,r,i),point(a,r,i+1),point(b,end,i+1)],normal,t,.82+.13*normal[2]+.06*normal[1]-.065*normal[0]);
 }
}
// Adjacent segments share a ring at the bisector. Transport its basis around
// bends, reusing the initial ring at the seam of a closed guard or hose.
function pipe(ps,r,t,n=8){
 const closed=Math.hypot(...ps[0].map((x,k)=>x-ps.at(-1)[k]))<1e-5;
 const dirs=ps.slice(1).map((p,j)=>unit(p.map((v,k)=>v-ps[j][k])));
 let basis,first,last;
 for(let j=0;j<ps.length;j++){
  const a=dirs[j-1]??(closed?dirs.at(-1):dirs[0]),b=dirs[j]??(closed?dirs[0]:dirs.at(-1));
  const axis=unit(a.map((v,k)=>v+b[k]));
  basis=basis?unit(cross(cross(axis,basis),axis)):unit(cross(axis,Math.abs(axis[1])>.94?[1,0,0]:[0,1,0]));
  const side=cross(axis,basis),vec=i=>basis.map((v,k)=>v*cos(tau*i/n)+side[k]*sin(tau*i/n));
  const ring=closed&&j===ps.length-1?first:Array.from({length:n},(_,i)=>vec(i).map((v,k)=>ps[j][k]+r*v));
  if(j===0)first=ring;
  else for(let i=0;i<n;i++){
   let h=(i+1)%n;const normal=vec(i+.5);
   face([ring[i],last[i],last[h],ring[h]],normal,t,.81+.11*normal[2]+.06*normal[1]-.05*normal[0]);
  }
  last=ring;
 }
}
function collar(y){
 const point=(i,h,r)=>[8+r*cos(i*tau/20),h,8.2+r*sin(i*tau/20)];
 for(let i=0;i<20;i++){
  for(let h of [y,y+.38])face([point(i,h,1.82),point(i+1,h,1.82),point(i+1,h,1.36),point(i,h,1.36)],[0,h===y?-1:1,0],yellow,h===y?.72:1);
  for(let r of [1.36,1.82]){let a=tau*(i+.5)/20,k=r>1.5?1:-1;
   face([point(i,y,r),point(i,y+.38,r),point(i+1,y+.38,r),point(i+1,y,r)],[k*cos(a),0,k*sin(a)],yellow,.82+.1*k*sin(a));}
 }
}
function rim(cx,y,z,r,th,t,a=0,b=tau,n=20){pipe(Array.from({length:n+1},(_,i)=>[cx+sin(a+(b-a)*i/n)*r,y,z+cos(a+(b-a)*i/n)*r]),th,t)}
function wheel(x,y,z,r){
 for(const [rr,t,h] of [[r,black,.32],[r*.68,brown,.34],[r*.3,steel,.39]]){
  tube([x-h,y,z],[x+h,y,z],rr,t,12);
  for(let sign of [-1,1])tube([x+sign*h,y,z],[x+sign*(h+.02),y,z],rr,t,12,.001);
 }
}
function arch(x0,x1,y,h,z,t,r){
 const pts=[[x0,y,z]];
 for(let i=0;i<=5;i++){let a=tau*i/20;pts.push([x0+1-cos(a),h-1+sin(a),z]);}
 for(let i=0;i<=5;i++){let a=tau*i/20;pts.push([x1-1+sin(a),h-1+cos(a),z]);}
 pts.push([x1,y,z]);pipe(pts,r,t,8);
}
// Two luggage bays, with straps laced across the centre.
box(2.25,2.6,-2,13.75,3.24,18,light);
for(const x of [3.2,12.8])for(const z of [-.6,16.6]){
 wheel(x,1,z,1);tube([x,1.68,z],[x,2.6,z],.37,steel);for(let a of [-.52,.38])box(x+a,1,z-.25,x+a+.14,2.01,z+.25,steel);
}
for(const z of [-1.8,17.8]){
 box(2.2,14,z-.22,13.8,14.47,z+.22,light);
 for(let x of [2.47,8,13.53])box(x-.22,3.24,z-.2,x+.22,14,z+.2,light);
 card(2.5,3.24,z,13.5,14,uv(0,384,256,256),true);
}
for(let n of [-1,1]){
 let x=8+5.55*n;side(x,3.24,-1.8,14,17.8,uv(0,384,512,256),1);side(x-.02,3.24,-1.8,14,17.8,uv(0,384,512,256),-1);
 box(x-.21,14,-1.58,x+.21,14.47,17.58,light);
 for(let z of [5.54,10.46])box(x-.18,3.24,z-.17,x+.18,14,z+.17,light);
 for(let i=0;i<2;i++){let z=8+n*(i===0?4.96:-4.96);side(x+n*.27,6,z-3.12,12.24,z+3.12,uv(i*256,128,256,256),n);}
}
arch(2.8,13.2,14.4,19.25,17.8,light,.23);arch(2.8,13.2,14.4,16.9,-1.8,light,.23);
card(3.8,6.7,18.06,12.2,10.64,uv(512,128,512,240));
for(let k of [0,1]){let z=7.81+k*.38;let y=k?13:3.5,h=k?3.5:13;
 for(let n of [-1,1])face([[2.4,y+.58,z],[2.4,y,z],[13.6,h,z],[13.6,h+.58,z]],[0,0,n],black);
}
for(let x of [2.46,13.54])box(x-.29,3.25,7.65,x+.29,14.58,8.35,black);
box(2.54,13.4,7.8,13.46,13.86,8.2,black);save('freight_cart');
// Green water extinguisher, hose reel, tubular foot, valve cage and lance.
for(let x of [3.18,12.82])wheel(x,1.6,5,1.6);
tube([2.7,1.6,5],[13.3,1.6,5],.3,steel);
arch(4.12,11.88,1.57,21.5,4.5,green,.29);
pipe([[4,1.55,5],[4,.2,13],[4.75,.2,14],[11.25,.2,14],[12,.2,13],[12,1.55,5]],.21,green);
const tank=[[1.7,.01],[1.72,3.34],[2,3.96],[2.62,4.3],[11.82,4.3],[12.46,4.18],[13.17,3.86],[13.74,3.36],[14.23,2.61],[14.56,1.61],[14.62,.1]];
for(let i=1;i<tank.length;i++)tube([8,tank[i-1][0],8.2],[8,tank[i][0],8.2],tank[i-1][1],green,24,tank[i][1]);
for(let i=0;i<10;i++){
 let a=(i-5)*.165,b=a+.165,pt=(a,y)=>[8+4.36*sin(a),y,8.2+4.36*cos(a)];
 face([pt(a,10.64),pt(a,4.88),pt(b,4.88),pt(b,10.64)],[sin(a),0,cos(a)],[(512+i*25.6)/64,6.04,(537.6+i*25.6)/64,9.46],.95);
}
for(let y of [2.43,3.09,3.75])rim(8,y,8.2,4.67,.35,black);
for(let y of [14.48,16.85])collar(y);
for(let a of [0,2,4]){let x=8+sin(a)*1.73,z=8.2+cos(a)*1.73;box(x-.19,14.8,z-.18,x+.19,16.9,z+.18,yellow);}
tube([8,14.44,8.2],[8,16.2,8.2],.7,steel);box(7.35,16,7.87,9.55,16.48,8.53,red);
card(7.72,14.95,10.13,9.16,16.39,uv(813,740,164,164));
pipe([[6.89,15.55,9.72],[6.73,15.55,10.68],[6.4,15.1,11.48],[6.32,14.35,12.23],[6.67,13.25,12.68],[7.68,12.06,12.88],[10.44,10.46,12.59],[12,9.6,11.38],[12.74,8.15,9.58],[12.78,6.2,8.21],[12.64,3.63,8.2]],.32,black);
pipe([[8.4,15.66,7.5],[9.88,15.58,7.37],[11.3,14.97,7.38],[12.24,13.8,7.38],[12.97,11.11,7.38]],.29,black);
tube([12.97,11.15,7.38],[13.48,4.32,7.38],.31,steel);tube([13.48,4.32,7.38],[13.69,3.22,7.38],.32,brown,8,.52);
for(let y of [7.8,10.2])box(12.5,y,6.91,13.67,y+.48,7.82,steel);save('fire_cart');
box(6.5,0,6.5,9.5,16,9.5);save('post');
function beam(l,r){box(l,0,6.61,r,1.22,9.39);}
beam(0,16);save('crossbar');beam(-6.5,0);save('crossbar_link');
box(-6.5,7.1,6.98,0,16,9.02,gray);save('pid_link','hanging');
face([[0.3,.055,.3],[.3,.055,15.7],[15.7,.055,15.7],[15.7,.055,.3]],[0,1,0],[0,0,16,16],1);save('transfer','transfer');
// Floor directory with flared base. A separate mesh carries the editable print.
const profile=[[0,3,13],[.42,3.15,12.85],[1,4,12],[2,5.4,10.6],[3,6.4,9.6],[4,7.18,8.82],[4.7,7.36,8.64]];
for(let i=1;i<profile.length;i++){
 const [y,z,w]=profile[i-1],[h,a,b]=profile[i];
 for(let n of [-1,1]){let v=n>0?w:z,u=n>0?b:a;face([[1.35,h,u],[1.35,y,v],[14.65,y,v],[14.65,h,u]],[0,0,n],steel,.88);let x=n>0?14.65:1.35;face([[x,h,a],[x,y,z],[x,y,w],[x,h,b]],[n,0,0],steel,.7);}
}
box(1.35,4.7,7.36,14.65,31,8.64);save('directory');
card(1.7,4.87,8.68,14.3,30.64,[0,0,16,16]);face([[14.3,30.64,7.32],[14.3,4.87,7.32],[1.7,4.87,7.32],[1.7,30.64,7.32]],[0,0,-1],[0,0,16,16]);save('directory_face');
tube([8,0,8],[8,.4,8],4.62,steel,24,4.56);tube([8,.4,8],[8,1.04,8],4.56,steel,24,.95);tube([8,.66,8],[8,18.4,8],.64,steel,12);
box(7,16.46,7.2,9,19,8.5,brown);
function tilt(){for(const a of q)for(const v of a.slice(1)){let y=v[1]-21,z=v[2]-8;v[1]=21+y*cos(.24)+z*sin(.24);v[2]=8-y*sin(.24)+z*cos(.24)}}
let base=q;q=[];box(.35,15.6,7.62,15.65,26.4,8.42);box(.74,15.99,8.42,15.26,26.01,8.54,coal);tilt();q.push(...base);save('notice');
card(.94,16.16,8.58,15.06,25.84,[0,0,16,16]);tilt();save('notice_face');

// One pivot per side. The 18.4-degree shells overlap slightly at full extension.
// Radial rings keep both faces and the chamfered crown joined as the fan folds.
for(let i=0;i<3;i++){
 const half=.4-i*.13,bevel=.062,base=.12+i*.05;
 const arc=Array.from({length:10},(_,j)=>[-18.4+j*1.95,12.55]);
 arc.push([-.46,12.54],[-.2,12.51],[-.08,12.455]);
 const rings=arc.map(([a,r])=>{
  const theta=a*Math.PI/180,pt=(d,z)=>[d*sin(theta),d*cos(theta),z];
  return [pt(base,half),pt(r-bevel,half),pt(r,half-bevel),pt(r,bevel-half),pt(r-bevel,-half),pt(base,-half)];
 });
 const shade=[.97,.89,.81][i];
 for(let j=1;j<rings.length;j++){
  const a=rings[j-1],b=rings[j],theta=(arc[j-1][0]+arc[j][0])*Math.PI/360;
  const radial=[sin(theta),cos(theta),0];
  for(let k=0;k<6;k++){
   const l=(k+1)%6,n=k===0?[0,0,1]:k===4?[0,0,-1]:k===5?radial.map(v=>-v):radial;
   const tex=k===0?[.2,15.8,15.8,.2]:k===4?[.2,.2,15.8,15.8]:[.2,.2,15.8,1.4];
   face([a[k],a[l],b[l],b[k]],n,tex,[shade,1,.92,1,shade,.65][k]);
  }
 }
 for(const j of [0,rings.length-1]){
  const a=rings[j],theta=arc[j][0]*Math.PI/180,d=j?1:-1,n=[d*cos(theta),-d*sin(theta),0];
  face([a[0],a[1],a[4],a[5]],n,[1,15,4,1],.68);
  face([a[1],a[2],a[3],a[4]],n,[1,1,4,2],.87);
 }
 save('wide_wing_'+i,'wing');
}
