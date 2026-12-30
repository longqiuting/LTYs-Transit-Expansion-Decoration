// Build the P+M kiosk in model units, with concentric front and rear skins.
const fs = require('fs');
const r = require('path').resolve(__dirname, '../../src/main/resources/assets/mtrlte');
let obj='',count=0;const fmt=x=>+x.toFixed(7);
function quad(pts,uv,n){let [a,b,c]=pts,u=b.map((k,i)=>k-a[i]),v=c.map((k,i)=>k-a[i]),d=n.reduce((s,k,i)=>s+k*(u[(i+1)%3]*v[(i+2)%3]-v[(i+1)%3]*u[(i+2)%3]),0);if(Math.abs(d)<1e-8)throw Error('degenerate');
 let [l,t,h,w]=uv;for(let [x,y,z] of pts)obj+=`v ${fmt((x-8)/16)} ${fmt(y/16)} ${fmt((z-8)/16)}\n`;for(let [x,y] of [[l,t],[l,w],[h,w],[h,t]])obj+=`vt ${fmt(x/1024)} ${fmt(1-y/1024)}\n`;obj+='f '+(d>0?[1,2,3,4]:[1,4,3,2]).map(k=>`${count+k}/${count+k}`).join(' ')+'\n';count+=4;}
const blue=[10,15,490,106],trim=[515,24,660,77],dark=[720,24,975,77],metal=[544,100,941,122];
function face(l,h,y,a,z,b,uv){quad([[h,a,b],[h,y,z],[l,y,z],[l,a,b]],uv,[0,0,-1])}
function body(l,h,y,a,z,b,back,uv=blue,print=uv){
 if(print)face(l,h,y,a,z,b,print);
 for(let x of [l,h])quad([[x,a,b],[x,y,z],[x,y,back],[x,a,back]],uv,[x==l?-1:1,0,0]);
 quad([[l,a,back],[l,y,back],[h,y,back],[h,a,back]],uv,[0,0,1]);
}
function cap(l,h,y,z,b,uv,up=1){quad([[l,y,z],[l,y,b],[h,y,b],[h,y,z]],uv,[0,up,0])}
body(3.6,12.4,0,.56,5.16,5.16,11.1,trim);cap(3.6,12.4,0,5.16,11.1,trim,-1);cap(3.6,12.4,.56,5.16,11.1,blue);
const front = 6.7, thickness = 2.3, radius = 16, bend = 0.60;
body(4,12,.56,16,front,front,front+thickness,blue,[3,134,479,1019]);
const point = (x,t,d=0) => [x,16+(radius-d)*Math.sin(t),front+radius-(radius-d)*Math.cos(t)];
const left=5.28,right=10.72,lo=.20,hi=.43;
const glass = (x,t) => {
  const p = point(x,lo,.10), q = point(x,hi,.10);
  return p.map((v,i)=>v+(q[i]-v)*(t-lo)/(hi-lo));
};
const edge = (x,y,a,b) => quad([point(y,b),point(y,a),point(x,a),point(x,b)],[3+59.5*(12-y),150,3+59.5*(12-x),200],[0,0,-1]);
for (const [start,end,n] of [[0,lo,7],[lo,hi,8],[hi,bend,6]]) {
  for(let i=0;i<n;i++) {
    const a=start+(end-start)*i/n,b=start+(end-start)*(i+1)/n;
    for (const x of [4,12]) quad([point(x,b),point(x,a),point(x,a,thickness),point(x,b,thickness)],blue,[x<8?-1:1,0,0]);
    quad([point(4,b,thickness),point(4,a,thickness),point(12,a,thickness),point(12,b,thickness)],blue,[0,0,1]);
    if (start!==lo) edge(4,12,a,b);
    else {
      edge(4,left,a,b); edge(right,12,a,b);
      for (const x of [left,right]) quad([point(x,b),point(x,a),glass(x,a),glass(x,b)],dark,[x<8?1:-1,0,0]);
    }
  }
}
for (const t of [lo,hi]) quad([point(left,t),glass(left,t),glass(right,t),point(right,t)],dark,[0,t===lo?1:-1,0]);
quad([glass(right,hi),glass(right,lo),glass(left,lo),glass(left,hi)],[490,140,1020,495],[0,0,-1]);
quad([point(4,bend),point(4,bend,thickness),point(12,bend,thickness),point(12,bend)],blue,[0,1,0]);
fs.writeFileSync(r+'/eyecandies/pm.obj',obj);

