// Xiamen lines 4 and 6. Shared XZ hinge centres with the existing swing renderer.
const {quad,U,put,a}=require('./gen-gates.js');
const tex='xiamen_l46_barrier',white=U.trim,red=U.led,steel=U.metal;
const save=(file,o)=>put(a+file+'.json',JSON.stringify(o).replaceAll('},{"name"','},\n{"name"')+'\n');
const raw=(suffix,elements)=>save('rawmodels/'+tex+'_'+suffix,{textures:{tex,particle:tex},elements});
function box(name,from,to,uv,patch={}){
 const faces={};for(const dir of ['north','south','west','east','up','down'])if(patch[dir]||uv)faces[dir]={texture:'#tex',uv:patch[dir]||uv};
 return {name,from,to,faces};
}
// Sweep a bevelled, concave profile. All side quads use the same stations as the two faces.
const rows=[[4.32,5.28],[4.37,5.53],[4.49,5.74],[4.7,5.87],[4.94,5.92],[5.73,5.92],[5.98,5.85],[6.17,5.7]];
for(let n=0;n<=24;n++) {
 const angle=(n-12)*Math.PI/30;
 rows.push([8.55+2.43*Math.sin(angle),6.33-2.68*Math.cos(angle)]);
}
rows.push(...rows.slice(0,8).reverse().map(([y,x])=>[17.1-y,x]));
function blade(left){
 const q=[],s=left?1:-1,X=u=>left?u:12-u,uv=[7,1,11,9];
 for(let i=1;i<rows.length;i++) {
  const [l,a]=rows[i-1],[h,b]=rows[i],p=(x,y,d)=>[X(x),y,8+d*.175];
  for(const d of [-1,1]) quad(q,[p(.35,h,d),p(.35,l,d),p(a,l,d),p(b,h,d)],[0,0,d],.93,uv);
  for(const tip of [false,true]) {
   const x=tip?a:.35,y=tip?b:.35;
   quad(q,[p(x,l,-1),p(x,l,1),p(y,h,1),p(y,h,-1)],[s*(tip?1:-1),0,0],.68,uv);
  }
 }
 for(const d of [-1,1]){
  const [y,x]=rows.at(d==1?-1:0);
  quad(q,[[X(.35),y,7.825],[X(.35),y,8.175],[X(x),y,8.175],[X(x),y,7.825]],[0,d,0],d>0?1:.55,uv);
 }
 return {name:'moulded swing leaf',lted_quads:q};
}
for(const left of [true,false])raw(left?'left':'right',[blade(left)]);
for(const side of [false,true]){
 const x=side?-4:12,cab=[],caps=[],items=[];
 const add=(...args)=>cab.push(box(...args));
 add('plinth',[x+.1,0,-2.16],[x+3.9,.36,18.16],U.dark);
 add('lower bridge',[x+.04,.36,-2.28],[x+3.96,3.92,18.28],steel,{east:[.12,10.2,5.88,12.8],west:[.12,10.2,5.88,12.8]});
 add('top tie',[x+.42,13.28,3.25],[x+3.58,14.54,12.75],steel);
 add('optical rail',[x+.39,13.92,3.35],[x+3.61,14.29,12.65],U.dark);
 for(const xx of [x-.27,x+4.27]) {
  const q=[];
  for(let n=0;n<16;n++) {
   const v=(k,y)=>[xx+.265*Math.cos(k*Math.PI/8),y,8+.265*Math.sin(k*Math.PI/8)];
   const angle=(n+.5)*Math.PI/8;
   quad(q,[v(n,3.92),v(n,13.31),v(n+1,13.31),v(n+1,3.92)],[Math.cos(angle),0,Math.sin(angle)],.8+.16*Math.sin(angle),steel);
  }
  cab.push({name:'hinge',lted_quads:q});
  add('socket',[xx-.38,3.91,7.66],[xx+.38,4.18,8.34],steel);
  items.push(box('hinge',[xx-.24,4.18,7.76],[xx+.24,13.06,8.24],steel));
  add('bearing',[xx-.73,13.06,7.58],[xx+.73,14.62,8.42],steel);
 }
 add('indicator lens',[x+.21,14.54,7.32],[x+3.79,14.84,8.68],white);
 for(const back of [false,true]) {
  const z=u=>back?16-u:u,front=back?'north':'south',Z=(a,b)=>back?[z(b),z(a)]:[a,b];
  function part(name,l,r,y,h,a,b,uv,patch){const [u,v]=Z(a,b);add(name,[x+l,y,u],[x+r,h,v],uv,patch)}
  part('service tower',0,4,3.92,13.82,12.73,18.6,steel,{west:U.body,east:U.body});
  part('gasket',.03,3.97,13.82,13.91,12.76,18.57,U.dark);
  part('cap base',0,4,13.91,14.55,12.73,18.6,steel);
  const points=[[12.73,16],[16.94,15.46],[18.6,14.55]];
  const q=[],tint=[];
  for(let k=0;k<2;k++){
   const [a,h]=points[k],[b,l]=points[k+1];
   const deck=(qs,L,R,uv,d=0)=>quad(qs,[[x+L,h+d,z(a)],[x+L,l+d,z(b)],[x+R,l+d,z(b)],[x+R,h+d,z(a)]],[0,1,0],k?.87:1,uv);
   deck(tint,.09,3.91,white);deck(q,0,.09,steel);deck(q,3.91,4,steel);
   if(!back&&!side)deck(q,.27,3.73,k?[.04,7.81,5.96,9.96]:[.04,.04,5.96,7.79],.012);
  }
  for(const dx of [0,4]){
   const P=(u,y)=>[x+dx,y,z(u)];
   quad(q,[P(12.73,14.55),P(12.73,16),P(16.94,15.46),P(18.6,14.55)],[dx?1:-1,0,0],.67,steel);
  }
  quad(q,[[x,14.55,z(12.73)],[x,16,z(12.73)],[x+4,16,z(12.73)],[x+4,14.55,z(12.73)]],[0,0,back?1:-1],.8,steel);
  cab.push({name:'stainless rim and reader',lted_quads:q});caps.push({name:'enamel',lted_quads:tint});
  const [u,v]=Z(12.73,18.53);
  items.push(box('coloured cap',[x,14.55,u],[x+4,15.63,v],red,back||side?{}:{up:U.screen}));
  part('LED',.73,3.27,6.45,8.99,18.59,18.67,U.dark,{[front]:back||side?[12.04,11.02,15.96,12.98]:[12.04,13.02,15.96,14.98]});cab.at(-1).shade=false;
  if(!back&&!side){
   part('children first',.35,3.65,10.96,13.54,18.6,18.63,null,{south:U.arrow});
   part('ticket return',.69,3.31,9.32,10.66,18.59,18.74,steel,{south:[12.04,15.04,15.96,15.96]});
  }
 }
 raw(side?'side':'frame',cab);raw(side?'side_cap':'cap',caps);
 items.push(...cab.filter(e=>e.from));
 if(!side)for(const left of [true,false])for(const [y,h,d] of [[4.32,5.95,5.8],[5.95,7.1,4.3],[7.1,10,3.65],[10,11.15,4.3],[11.15,12.78,5.8]])
  items.push(box('wing',[left?0:12-d,y,7.82],[left?d:12,h,8.18],U.wing));
 if(side)for(const e of items){e.from[0]+=10;e.to[0]+=10}
 save('models/block/ticket_gate_xiamen_l46'+(side?'_side':'')+'_item',{parent:'block/block',textures:{particle:'mtrlte:block/'+tex,tex:'mtrlte:block/'+tex},elements:items});
}
