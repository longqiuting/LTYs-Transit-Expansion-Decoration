// node tools/gen-shenzhen-ticket.js
// +Z is the passenger side. All heights are measured from the floor, including upper parts.
// UVs are in 16ths of CityDevices' 1024 x 2048 image, and must also work at 128 x 256.
const fs = require('node:fs'), path = require('node:path');
const root = path.join(__dirname, '../src/main/resources/assets/mtrlte');
const id = 'ticket_machine_shenzhen';
const clean = (_,v) => typeof v === 'number' ? +v.toFixed(6) : v;
const back = 2, left = .52, right = 16-left, nose = 15.12, display = 9.31;
const angle = Math.PI/8, slope = Math.tan(angle), cos = Math.cos(angle);
const desk = y => nose - (y-12.25)*slope;
const guide = desk(25.25);
const steel = [1.26,12.7,5.5,15.37], black = [1,10.42,2.89,11.5];
const gold = [6,10.72,9.9,10.805], chrome = [1.1,12.65,1.35,13.9];
const faceUV = (l,b,r,t) => [l,(32-t)/2,r,(32-b)/2];
const flat = z => () => z;

function body(upper) {
    const offset = upper ? 16 : 0, quads = [], elements = [];
    function quad(k,points,uv) {
        const [u,v,r,b] = uv;
        const coords = [[u,v],[u,b],[r,b],[r,v]];
        const result = points.map(([x,y,z],i) => [x,y-offset,z,...coords[i]]);
        if (result.some(p=>p.some(c=>!Number.isFinite(c)||c<-.00001||c>16.00001)))
            throw Error(JSON.stringify(result));
        quads.push([k,...result]);
    }
    function front(l,b,r,t,z,uv=faceUV(l,b,r,t),shade=.9) {
        quad(shade,[[l,t,z(t)],[l,b,z(b)],[r,b,z(b)],[r,t,z(t)]],uv);
    }
    // Emit the two luminous faces as standard elements. All side walls and lips stay unlit.
    function screen(l,b,r,t,z,tilted) {
        const height = (t-b)/(tilted ? cos : 1), y=b-offset;
        elements.push({name:tilted?'touch screen':'status display',from:[l,y,z-.01],to:[r,y+height,z],
            ...(tilted?{rotation:{axis:'x',angle:-22.5,origin:[l,y,z]}}:{}),
            shade:false,faces:{south:{texture:'#tex',uv:faceUV(l,b,r,t)}}});
    }
    function shelf(l,r,y,z0,z1,uv=steel,top=true){
        const p=[[l,y,z0],[l,y,z1],[r,y,z1],[r,y,z0]];
        quad(top?1:.56,top?p:p.reverse(),uv);
    }
    // Rectangular aperture, then connect concentric contours with bevels / returns.
    function panel(b,t,z,hole) {
        const [x0,y0,x1,y1]=hole;
        front(left,b,right,y0,z);
        front(left,y1,right,t,z);
        front(left,y0,x0,y1,z);
        front(x1,y0,right,y1,z);
    }
    function loop([l,b,r,t],z,d=0) {
        return [[l,t,z(t)+d],[l,b,z(b)+d],[r,b,z(b)+d],[r,t,z(t)+d]];
    }
    function join(a,b,uv,shades=[.71,.52,.79,.98]) {
        for(let i=0;i<a.length;i++){
            const j=(i+1)%a.length;
            quad(shades[i%shades.length],[a[i],a[j],b[j],b[i]],uv);
        }
    }
    // Both cheeks are strips with a continuous rolled edge. Keep the same cut at Y=16.
    const profile=upper?[
        [16,15.31],[18,15.04],[20,14.64],[22,14.13],[24,13.53],[25.25,13.10],
        [27.6,12.2],[29.6,11.38],[31.48,10.55],[31.78,10.37],[31.94,10.17],[32,9.96]
    ]:[[0,14.835],[7.52,14.835],[7.52,15.44],[10.75,15.53],[12.25,15.54],[14,15.48],[16,15.31]];
    const inner = y=>y<=12.25?nose:y<=25.25?desk(y):y<=27.6?guide:9.65;
    for(let i=1;i<profile.length;i++){
        const [b,z0]=profile[i-1], [t,z1]=profile[i];
        if(b===t) {
            for (const x of [0,right]) {
                const edge=x===0 ? [[0,-.08],[.085,0],[.46,0],[left,-.055]] : [[right,-.055],[15.54,0],[15.915,0],[16,-.08]];
                for(let j=1;j<edge.length;j++) {
                    const [xl,dl]=edge[j-1], [xr,dr]=edge[j];
                    quad(.54,[[xl,b,14.78],[xr,b,14.78],[xr,b,z1+dr],[xl,b,z1+dl]],chrome);
                }
            }
            continue;
        }
        for(const east of [false,true]){
            const x=east?16:0, s=east?-1:1, rim=x+s*left;
            const chamfer=t<=7.52 ? .055 : .08;
            const outside=[[x,t,z1-chamfer],[x,b,z0-chamfer],[x,b,back],[x,t,back]];
            const sideUV=[.07,(32-t)/2,.43,(32-b)/2];
            quad(.78,east?outside:outside.reverse(),sideUV);
            // Chamfer and front highlight. Specular stripe follows the bend in the rail.
            const strips=t<=7.52 ? [[0,-.055],[.085,-.055],[.46,-.055],[left,-.055]] : [[0,-.08],[.085,0],[.46,0],[left,-.055]];
            for(let j=0;j<3;j++){
                const [a,da]=strips[j], [c,dc]=strips[j+1];
                const lip=[[x+s*a,t,z1+da],[x+s*a,b,z0+da],[x+s*c,b,z0+dc],[x+s*c,t,z1+dc]];
                const k=[.72,.96,.68][j] * (1-.09*Math.min(1,(z0-z1)/(t-b)));
                quad(k,east?lip.reverse():lip,[15.55,(32-t)/2,15.94,(32-b)/2]);
            }
            if(b>=7.52){
                const ib=b===27.6?9.65:inner(b);
                const inside=[[rim,t,z1-.055],[rim,b,z0-.055],[rim,b,ib],[rim,t,inner(t)]];
                quad(.63,east?inside.reverse():inside,sideUV);
            }
        }
    }
    quad(.68,[[16,offset+16,back],[16,offset,back],[0,offset,back],[0,offset+16,back]],steel);
    if(upper){
        front(left,16,right,25.25,desk);
        front(left,25.25,right,27.6,flat(guide));
        shelf(left,right,27.6,9.65,guide);
        const window=[1,28.37,15,31.35];
        panel(27.6,32,flat(9.65),window);
        join(loop(window,flat(9.65)),loop([1.09,28.44,14.91,31.28],flat(display)),black,[.65,.87,.67,.48]);
        screen(1.09,28.44,14.91,31.28,display,false);
        shelf(0,16,32,back,9.65);
        for(const x of [0,right]){
            const edge = x===0 ? [[0,9.88],[.085,9.96],[.46,9.96],[left,9.905]]
                               : [[right,9.905],[15.54,9.96],[15.915,9.96],[16,9.88]];
            for(let i=1;i<edge.length;i++){
                const [x0,z0]=edge[i-1], [x1,z1]=edge[i];
                quad(1,[[x0,32,9.65],[x0,32,z0],[x1,32,z1],[x1,32,9.65]],chrome);
            }
        }
        const glass=[2.18,18.27,11.59,23.98];
        join(loop([1.98,18.04,11.79,24.19],desk),loop(glass,desk,.071),black);
        screen(...glass,desk(glass[1])+.071,true);
        // Coin acceptor. The annular face is UV mapped to the circular art, not a square label.
        const coin=(r,d)=>Array.from({length:16},(_,i)=>{
            const a=i*Math.PI/8, y=19.5625+r*Math.sin(a);
            return [13+r*Math.cos(a),y,desk(y)+d];
        });
        const base=coin(.58,0), rim=coin(.52,.21), hub=coin(.375,.245);
        for(let i=0;i<16;i++){
            const n=(i+1)%16, k=.73+.22*Math.sin((i+.5)*Math.PI/8);
            quad(k,[base[i],base[n],rim[n],rim[i]],steel);
            quad(k,[rim[i],rim[n],hub[n],hub[i]],chrome);
        }
        // Cap the ring with a single flat disk in eight sectors.
        const center=[13,19.5625,desk(19.5625)+.245];
        for(let i=0;i<16;i+=2){
            quads.push([.96,...[hub[i],hub[i+1],hub[(i+2)%16],center].map(([x,y,z])=>[x,y-offset,z,x,(32-y)/2])]);
        }
    } else {
        shelf(0,16,0,back,14.78,steel,false);
        front(left,0,right,7.52,flat(14.78));
        shelf(left,right,7.52,14.78,nose,black,false);
        // A real pocket for tickets and change, with a projecting yellow frame.
        const tray=[5.5,8.08,10.5,10.63], mouth=[5.78,8.36,10.22,10.35], well=[5.9,8.47,10.1,10.22];
        panel(7.52,12.25,flat(nose),tray);
        join(loop(tray,flat(nose)),loop(tray,flat(15.23)),gold);
        join(loop(tray,flat(15.23)),loop(mouth,flat(15.23)),gold,[.94]);
        join(loop(mouth,flat(15.23)),loop(well,flat(14.25)),steel,[.56,.84,.52,.36]);
        front(...well,flat(14.25));
        front(left,12.25,right,16,desk);
        const bezel=[7.04,12.53,10.66,15.98], lip=[7.19,12.68,10.51,15.83];
        const socket=[7.45,12.92,10.25,15.57], reader=[7.62,13.12,10.08,15.4];
        join(loop(bezel,desk),loop(lip,desk,.39),chrome);
        join(loop(lip,desk,.39),loop(socket,desk,.39),chrome,[.98]);
        join(loop(socket,desk,.39),loop(reader,desk,.12),steel,[.58,.97,.57,.46]);
        // Bring the banknote mechanism up from the back of the recess.
        front(...reader,y=>desk(y)+.12);
        const slot=[7.68,14.66,10.01,15.04];
        join(loop(slot,y=>desk(y)+.12),loop(slot,y=>desk(y)+.34),steel);
        front(...slot,y=>desk(y)+.34);
    }
    const model={textures:{tex:id,particle:id},elements:[{name:'formed stainless cabinet',lted_quads:quads},...elements]};
    fs.writeFileSync(path.join(root,'rawmodels/shenzhen_ticket_'+(upper?'top':'bottom')+'.json'),
        JSON.stringify(model,clean).replace(/\]\],\[(?=[01][,.])/g,']],\n[')+'\n');
}
body(false);
body(true);
