// Run after gen-gates.js. Verify directed edges, winding, UVs and both animated endpoints.
const fs = require('fs'), path = require('path');
function data(file) {
  return JSON.parse(fs.readFileSync(path.resolve(__dirname, '../../src/main/resources/assets/mtrlte', file+'.json'), 'utf8'));
}
const assert=require('assert/strict');
let solids=0,checks=0;
for(const city of ['fuzhou','shenzhen','fuzhou_glass','xiamen_l46']){
 const read=m=>data('rawmodels/'+city+'_barrier_'+m).elements;
 const modern=city==='xiamen_l46',glass=modern||city.endsWith('glass');
 for(const m of modern?['left','right']:['side','closed','open','frame',...(glass?['left','right']:['outer','inner'])]){
 const elems=read(m);
 for(let e of elems){
 if(!e.lted_quads)continue;
 const edges=new Map();let volume=0;
 for(let [shade,...q] of e.lted_quads){
 assert(shade>0&&shade<=1&&q.length===4);
 let [p,b,c,d]=q;
 const vol=(a,b,c)=>a[0]*(b[1]*c[2]-b[2]*c[1])+a[1]*(b[2]*c[0]-b[0]*c[2])+a[2]*(b[0]*c[1]-b[1]*c[0]);
 volume+=vol(p,b,c)+vol(p,c,d);
 for(let i=0;i<4;i++){
 assert(q[i].length===5&&q[i].slice(3).every(v=>v>=0&&v<=16));
 let a=q[i].slice(0,3).join(','),b=q[(i+1)%4].slice(0,3).join(',');
 const key=a+'>'+b;assert(a!=b&&!edges.has(key),city+' '+e.name+' '+key); edges.set(key,b+'>'+a);
 }
 }
 assert(volume>0);
 for(let opposite of edges.values())assert(edges.has(opposite),'open mesh '+opposite);
 solids++;
 }}
 for(let item of ['','_side']){
 for(let e of data('models/block/ticket_gate_'+city+item+'_item').elements){
 assert(e.from.every((v,i)=>v<e.to[i]&&v>=-16&&e.to[i]<=32));
 assert(!e.rotation||[22.5,-22.5,45,-45].includes(e.rotation.angle))
 }}
 if(modern){
   for(const left of [true,false])for(let step=0;step<=90;step++){
     const angle=step*Math.PI/180;
     for(const [, ...points] of read(left?'left':'right')[0].lted_quads)for(const [x,y,z] of points){
       const dx=(left?x:12-x)-.27;
       const distance=.27+dx*Math.cos(angle)+(z-8)*Math.sin(angle);
       assert(distance>0 && distance<6 && y>4.18 && y<13.06,'cabinet or blade overlap');
       checks++;
     }
   }
 }
 if(glass)continue;
 for(const [i,kind] of ['outer','inner'].entries()){
 const local=read(kind)[0].lted_quads;
 for(const right of [0,1]){
 // At the fully retracted endpoint neither wing is visible.
 assert.deepEqual(read('open'),read('frame'));
 const end=read('closed').filter(e=>e.name===kind+' fan')[right].lted_quads;
 for(let t=0;t<=100;t++){
 let a=(i?34:17.5)*t/100*Math.PI/180;
 for(let [k,q] of local.entries())for(let j=1;j<=4;j++){
 const [x,y,z]=q[j],X=x*Math.cos(a)+(y-3.1)*Math.sin(a),Y=3.1+(y-3.1)*Math.cos(a)-x*Math.sin(a);
 assert(X>=-3.99&&X<=5.99&&Y>2.7&&Y<13.82&&Math.abs(z-8)<.55);
 if(t===0)assert(X<0);
 if(t===100){
 const point=end[k][j];
 assert([right?12-X:X,Y,right?16-z:z].every((v,i)=>Math.abs(v-point[i])<.000003),'pose');
 }
 checks++;
 }
 }
 }
 }
}
console.log(solids+' watertight meshes, '+checks+' points cleared, all endpoints matched')