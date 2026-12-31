// node tools/airport/gate.cjs. Model units, origin north-west, -Z entrance.
const fs=require('fs'),root=__dirname+'/../../src/main/resources/assets/mtrlte/';
const white=[149,1,159,15],black=[138,1,146,15],silver=[138,20,159,83],glass=[138,87,159,141],blue=[136,211,190,252];
const parts={}; let part='frame';
function quad(points,axis,tex=white,shade=1){
 const [l,t,r,b]=tex, uv=[[l,t],[l,b],[r,b],[r,t]];
 const vs=points.map((v,i)=>[...v,uv[i][0]/16,uv[i][1]/16].map(n=>+n.toFixed(5)));
 const a=vs[1].map((n,i)=>n-vs[0][i]),c=vs[2].map((n,i)=>n-vs[0][i]);
 const k=Math.abs(axis)-1,u=(k+1)%3,v=(k+2)%3,d=(a[u]*c[v]-a[v]*c[u])*axis;
 if(!Number.isFinite(d)||!d)throw Error(JSON.stringify(vs));
 if(d<0)vs.reverse(); (parts[part]??=[]).push([shade,...vs]);
}
function front(x,y,z,w,h,tex,tilt=0){quad([[x+w/2,y+h/2,z+tilt],[x+w/2,y-h/2,z-tilt],[x-w/2,y-h/2,z-tilt],[x-w/2,y+h/2,z+tilt]],-3,tex);}
function top(x,y,z,w,h,tex){quad([[x+w/2,y,z+h/2],[x+w/2,y,z-h/2],[x-w/2,y,z-h/2],[x-w/2,y,z+h/2]],2,tex);}
function box(x,y,z,w,h,d,tex=white){
 const p=[x-w/2,y,z-d/2],s=[w,h,d];
 for(let k=0;k<3;k++)for(let i=0;i<=1;i++){
 const u=(k+1)%3,v=(k+2)%3;
 quad([[0,0],[0,1],[1,1],[1,0]].map(([a,b])=>{let q=p.slice();q[k]+=i*s[k];q[u]+=a*s[u];q[v]+=b*s[v];return q;}),(k+1)*(2*i-1),tex,[.82,i?1:.65,.93][k]);}
}
// Subdivide the shell into horizontal strips. Continuous UV across the curved nose.
const profile=[[0,-2.7],[1,-3.05],[3,-3.56],[5,-3.88],[7,-4],[9,-3.96],[11,-3.74],[13,-3.4],[14.65,-3.02],[15.14,-2.84],[15.51,-2.55],[15.79,-2.17],[15.96,-1.74],[16,-1.27]];
for(const side of [1,-1]){
 const x=side===1?1.11:14.89, pivot=8-5.74*side;
 part='frame';
 for(let i=1;i<profile.length;i++){
 const [a,z]=profile[i-1],[b,w]=profile[i],A=143-142*a/16,B=143-142*b/16;
 for(const sign of [1,-1]){let u=x+sign*1.08;
 quad([[u,b,w],[u,a,z],[u,a,7.97],[u,b,7.97]],sign,[1+(w+4)*8.5,B,103,A],sign==side?.93:.85);}
 quad([[x+1.08,b,w],[x+1.08,a,z],[x-1.08,a,z],[x-1.08,b,w]],-3,[109,B,134,A],.91+.09*Math.min(1,(w-z)*1.6));
 }
 top(x,16,3.35,2.16,9.24,white);quad([[x-1.08,0,-2.7],[x+1.08,0,-2.7],[x+1.08,0,7.97],[x-1.08,0,7.97]],-2,white,.65);
 quad([[x-1.08,16,7.97],[x-1.08,0,7.97],[x+1.08,0,7.97],[x+1.08,16,7.97]],3,white,.86);
 // Inset glazing, top rail and foot rail with recessed optical strips.
 for(const y of [0,14.96]){
 box(x,y,13.92,1.39,1.04,11.9);for(const s of [1,-1])box(x+s*.7,y+.45,13.63,.025,.19,10.91,black);
 }
 box(x,1.04,19.34,1.39,13.92,1.06);box(x,1.04,8.43,1.39,13.92,.92);
 part='glass';for(const s of [1,-1]){const X=x+.038*s;quad([[X,14.96,8.89],[X,1.04,8.89],[X,1.04,18.81],[X,14.96,18.81]],s,glass);}
 part='frame';
 // Hinge knuckles with brushed rings.
 for(let j=0;j<10;j++){
 const point=(k,y)=>[pivot+.42*Math.cos(k*Math.PI/5),y,8+.42*Math.sin(k*Math.PI/5)];
 const axis=(j<2||j>=8)?1:(j>=3&&j<7)?-1:j===2?3:-3;
 for(const [lo,hi,t] of [[0,2,white],[2,2.09,silver],[2.09,13.89,white],[13.89,14,silver],[14,16,white]])
 quad([point(j,hi),point(j,lo),point(j+1,lo),point(j+1,hi)],axis,t,.89+.1*Math.sin(j*.628));
 }
 // Entry is at -Z. The right reader is on the west cabinet.
 if(side===1){
 box(x+side*.4,16,7.94,2.37,.09,1.12);box(x,16,1.87,1.93,.12,3.4,black);
 top(x,16.125,1.37,1.81,2.25,[1,211,67,253]);box(x,16.12,2.95,1.87,.32,1.15,black);
 box(x,16.09,7.93,1.41,10.79,1.02);box(x,26.88,7.93,1.31,.1,.92);
 for(const s of [-1,1])box(x+s*.708,18.1,7.93,.021,5.48,.28,black);
 box(x,24.91,7.26,1.54,1.63,.52);front(x,25.72,6.99,1.44,1.51,[201,186,249,232]);
 // Tilted portrait reader, rounded shell and a tapered bracket.
 box(x,19,6.84,1.21,3.51,1.22,silver);
 const Z=y=>5.89+(y-20.91)*.116;
 const rows=[[17.86,1.02],[17.9,1.18],[18,1.29],[18.15,1.33],[23.67,1.33],[23.82,1.29],[23.92,1.18],[23.96,1.02]];
 for(let i=1;i<rows.length;i++){
 const [a,u]=rows[i-1],[b,v]=rows[i];
 for(const s of [1,-1])quad([[x+s*v,b,Z(b)],[x+s*u,a,Z(a)],[x+s*u,a,Z(a)+.49],[x+s*v,b,Z(b)+.49]],s,white,.87);
 for(const s of [0,.49])quad([[x+v,b,Z(b)+s],[x+u,a,Z(a)+s],[x-u,a,Z(a)+s],[x-v,b,Z(b)+s]],s?3:-3,s?white:black);
 }
 for(const [a,w] of [rows[0],rows.at(-1)])quad([[x+w,a,Z(a)],[x-w,a,Z(a)],[x-w,a,Z(a)+.49],[x+w,a,Z(a)+.49]],a<20?-2:2);
 for(let i=0;i<4;i++){
 part=['idle','open','alert','scan'][i];
 front(x,23.66,Z(23.66)-.026,1.57,.24,[48*(i%3)+.5,147.5,48*(i%3)+45.5,155.5],.0139);
 front(x,20.33,Z(20.33)-.026,2.22,3.58,[169,46,247,161],.208);
 }
 }else for(let i=0;i<4;i++){
 part=['idle','open','alert','scan'][i];
 front(x,13.02,-3.451,1.7,1.83,i===3?[199,235,255,255]:[48*i+.5,160.5,48*i+45.5,205.5],.176);
 }
 part='frame'; if(side===1)front(x,13.02,-3.451,1.76,1.83,[146,146,196,196],.176);
 // Contoured acrylic leaf, thin luminous edge. Pivot remains fixed during rotation.
 const leaf=[[2,4.65],[2.06,4.84],[2.21,4.98],[3.4,5.31],[5.5,5.57],[7.8,5.66],[9.6,5.63],[11.8,5.34],[13.72,4.86],[13.9,4.72],[14,4.52]];
 for(const s of [-1,1])for(let j=1;j<leaf.length;j++){
 const [a,u]=leaf[j-1],[b,v]=leaf[j],P=(h,y)=>[pivot+h*side,y,8+s*.06],ax=3*s;
 const key=side===1?'west':'east';part=key;
 quad([P(.31,b),P(.31,a),P(u,a),P(v,b)],ax,[138,87+(14-b)*4.5,159,87+(14-a)*4.5]);
 part=key+'_edge';const Q=(l,r,t,m)=>quad([P(l,b),P(r,a),P(t,a),P(m,b)],ax,blue);
 Q(v-.095,u-.095,u,v);if(j===1||j===leaf.length-1)Q(.31,.31,u-.08,v-.08);
 if(s>0)quad([P(v,b),P(u,a),[pivot+u*side,a,7.94],[pivot+v*side,b,7.94]],side,blue);
 }
}
// The first 9.6 units are the reader cabinet. Reserve a full standing bay and rear swing clearance.
for(const [id,qs] of Object.entries(parts))if(!/^(west|east)/.test(id))for(const q of qs)for(const v of q.slice(1))
 v[2]=+(v[2]<8?.02+(v[2]+4)*9.58/12:9.6+(v[2]-8)*22.38/11.87).toFixed(5);
part='frame';top(8,.028,17.8,6.3,6.3,[78,207,127,256]);
for(const s of [1,-1]){
 const x=8-5.74*s;
 box(x,0,26,.78,16,.9);box(x,1.86,26,.81,.1,.93,silver);box(x,14,26,.81,.1,.93,silver);
 box(x-.33*s,0,26,.62,16,.68);
}
// Gold design split at the joint. Separate UV islands on each face, clear of the illuminated edge.
for(const s of [1,-1]){
 part=(s===1?'west':'east')+'_gold';
 for(const d of [-1,1]){
 const z=8+d*.078,L=s===1?7.93:13.25,R=s===1?2.75:8.07;
 quad([[L,10.76,z],[L,5.24,z],[R,5.24,z],[R,10.76,z]],3*d,s===1?[128,0,256,256]:[0,0,128,256]);
 }
}

for(const [id,quads] of Object.entries(parts))fs.writeFileSync(root+'rawmodels/xiangan_'+id+'.json',JSON.stringify({textures:{tex:id.endsWith('_gold')?'xiangan_gold':'xiangan_gate'},elements:[{lted_quads:quads}]})+'\n');


// Place the two cabinets on opposite edges. Only the floor marker moves to the new centre.
for (const [name,qs] of Object.entries(parts))if(!/^(east|west)/.test(name)){
 const wide=qs.map(([shade,...points])=>{
  const x=points.reduce((n,v)=>n+v[0],0)/4;
  return [shade,...points.map(([a,...v])=>[a+(Math.abs(x-8)<.01?8:x>8?16:0),...v])];
 });
 fs.writeFileSync(root+'rawmodels/xiangan_wide_'+name+'.json',JSON.stringify({textures:{tex:'xiangan_gate'},elements:[{lted_quads:wide}]})+'\n');
}
