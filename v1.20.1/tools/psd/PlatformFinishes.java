import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Compile the mechanical surfaces from the existing UV masks. No extra in-game passes. */
final class PlatformFinishes {
    private static final String ROOT = "assets/mtrlte/textures/";
    private PlatformFinishes() {}

    static void build(Path out, Path hd) throws IOException {
        Path base=out.resolve(ROOT+"block"), high=hd.resolve(ROOT+"block");
        for (boolean detailed : new boolean[]{false,true}) {
            Path target=detailed?high:base;
            int size=detailed?512:128;
            for (String city : new String[]{"","_sz","_fz"}) {
                for(boolean joint : new boolean[]{false,true}) {
                    String name="psd_top"+(joint?"_edge":"")+city;
                    write(target,name,finish(size,city.equals("_sz")?0xf3efe4:city.equals("_fz")?0xd9dedc:0xe5e8ea,joint,false));
                }
            }
            write(target,"fz_apg_steel",apgSteel(size));
            write(target,"psd_brushed",finish(size,0xb1b6b8,false,true));
            // The renderer fades the current platform colour into this enamel.
            write(target,"psd_lintel_fz",finish(size,0xf3efe5,false,false));
            // Match the two folded metal reveals to the adjacent 7.5-unit lintel.
            for (boolean fz : new boolean[]{false,true}) {
                var panel=finish(size,fz?0xf3efe5:0xe5e8ea,false,false);
                var rim=finish(size,0xb1b6b8,false,true);
                for(int y=0;y<size;y++) {
                    double height=16-7.5*(y+.5)/size;
                    if(height>=8.76 && height<15.62) continue;
                    boolean gasket=height<8.58 || (height>=15.62 && height<15.74);
                    for(int x=0;x<size;x++) panel.setRGB(x,y,gasket?0xff22292d:rim.getRGB(x,y));
                }
                write(target,"psd_lcd_skin"+(fz?"_fz":""),panel);
            }
            // Neutral prismatic diffuser. The renderer supplies the signal colour.
            int w=detailed?256:96,h=w/4;
            var lens=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<h;y++)for(int x=0;x<w;x++) {
                double u=(x+.5)/w,v=(y+.5)/h;
                double highlight=42*Math.exp(-220*(v-.23)*(v-.23));
                double ribs=9*Math.cos(u*48*Math.PI)+6*Math.cos(v*10*Math.PI);
                double edge=Math.min(Math.min(u,1-u)*4,Math.min(v,1-v));
                lens.setRGB(x,y,shade(0xdadada,highlight+ribs-60*v*v-(edge<.06?51:0)));
            }
            write((detailed?hd:out).resolve(ROOT+"entity/psd"),"door_lens",lens);
            write((detailed?hd:out).resolve(ROOT+"entity/psd"),"xm_sill",sill(detailed?2:1));
            var arrows=new BufferedImage(96,72,BufferedImage.TYPE_INT_ARGB);
            var ink=arrows.createGraphics();
            ink.setColor(java.awt.Color.WHITE);
            ink.setStroke(new java.awt.BasicStroke(16));
            for(int x:new int[]{10,50})ink.drawPolyline(new int[]{x+26,x,x+26},new int[]{-3,36,75},3);
            ink.dispose();
            write((detailed?hd:out).resolve(ROOT+"entity/psd"),"corner_chevron",arrows);
            write(target,"psd_graphite",finish(size,0x22292d,false,true));
        }
        // These faces include both block-atlas sprites and the moving leaves' separate UV islands.
        try(var files=Files.list(base)) {
            for(Path file:files.filter(Files::isRegularFile).toList()){
                String name=file.getFileName().toString();
                if(!name.matches("(psd|apg)_(glass|door)_(?!light).*\\.png"))continue;
                Path detail=high.resolve(name);
                boolean hasDetail=Files.isRegularFile(detail);
                BufferedImage src=ImageIO.read((hasDetail?detail:file).toFile());
                boolean bottom=name.contains("_bottom");
                if(!hasDetail && bottom) {
                    int factor=Math.max(1,512/Math.max(src.getWidth(),src.getHeight()));
                    if(factor>1){
                        var large=new BufferedImage(factor*src.getWidth(),factor*src.getHeight(),BufferedImage.TYPE_INT_ARGB);
                        var g=large.createGraphics();
                        g.drawImage(src,0,0,large.getWidth(),large.getHeight(),null);g.dispose();
                        src=large;hasDetail=true;
                    }
                }
                boolean sz=name.contains("_sz");
                if(hasDetail) surface(src,detail,name,sz,false);
                surface(ImageIO.read(file.toFile()),file,name,sz,false);
                if(bottom && name.startsWith("psd_door_") && !sz && !name.contains("_l2")) {
                    String fz=name.replace(".png","_fz.png");
                    surface(src,high.resolve(fz),fz,false,true);
                    var normal=ImageIO.read(file.toFile());
                    if(hasDetail){
                        var g=normal.createGraphics();
                        g.setComposite(java.awt.AlphaComposite.Src);
                        g.drawImage(src,0,0,normal.getWidth(),normal.getHeight(),null);g.dispose();
                    }
                    surface(normal,base.resolve(fz),fz,false,true);
                }
            }
        }
        for(Path root:new Path[]{out,hd}) {
            Path entity=root.resolve(ROOT+"entity/psd");
            try(var files=Files.list(entity)){
                for(Path f:files.filter(p->p.getFileName().toString().startsWith("psd_door_")).toList()){
                    String name=f.getFileName().toString();
                    surface(ImageIO.read(f.toFile()),f,name,false,name.contains("_fz"));
                }
            }
        }
    }

    // Texture-space only. Keep colour prints, lamps, cut-outs and display layers untouched.
    static void devices(Path out, Path hd) throws IOException {
        Path base=out.resolve(ROOT), high=hd.resolve(ROOT);
        // Uniform casing colours for the two Xiamen displays, independent of the screen artwork.
        for (String part:new String[]{"bezel","mount"}) {
            var flat=new BufferedImage(16,16,BufferedImage.TYPE_INT_RGB);
            int rgb=part.equals("bezel") ? 0x22292d : 0xc8cdcf;
            for (int y=0;y<16;y++) for (int x=0;x<16;x++) flat.setRGB(x,y,rgb);
            write(base.resolve("block"),"pids_matte_"+part,flat);
        }
        for (boolean detailed:new boolean[]{false,true}) {
            Path root=detailed?high:base;
            int n=detailed?512:128;
            write(root.resolve("block"),"metal",finish(n,0xc8cdcf,false,true));
            write(root.resolve("block"),"railing",finish(n,0xb1b6b8,false,true));
            for (String dir:new String[]{"fangsu_psd/duanmen","fangsu_psd/screendoor/xiamen"}) {
                Files.createDirectories(root.resolve(dir));
                write(root.resolve(dir),"dkg",finish(n,0x85898b,false,true));
                write(root.resolve(dir),"ltg",finish(n,0xb8bdbe,false,true));
            }
            for (String name:new String[]{"amtr_ticket","amtr_ticket_closed",
                    "brt_barrier","brt_barrier_icon","ticket_barrier","charger","charger_icon","drinks_machine",
                    "fuzhou_ticket_machine","fuzhou_ticket_machine_off","fuzhou_ticket_machine_icon",
                    "ticket_machine_mtr","ticket_machine_mtr_off","ticket_machine_shenzhen","ticket_machine_shenzhen_off",
                    "fuzhou_barrier","fuzhou_glass_barrier","shenzhen_barrier","liquid_scanner","dep_on_wall",
                    "psl_control_panel","psl_control_panel_off","rope_fence","rope_fence_connector",
                    "xiamen_emergency_hotline","xiamen_esb"})
                cabinet(root.resolve("block/"+name+".png"),name,detailed);
            for (String name:new String[]{"eyecandy/dep_on_wall","eyecandies/left","eyecandies/middle","eyecandies/right",
                    "eyecandies/middle-nontexture","eyecandies/leftlangan","eyecandies/rightlangan","eyecandies/stand",
                    "eyecandies/texture","eyecandies/texture200m",
                    "fangsu_psd/screendoor/xiamen/door","fangsu_psd/screendoor/xiamen/door_low",
                    "fangsu_psd/duanmen/drlduanmen","fangsu_psd/duanmen/mtrduanmen",
                    "fangsu_psd/duanmen/shhighduanmen","fangsu_psd/duanmen/shlowduanmen"})
                cabinet(root.resolve(name+".png"),name,detailed);
        }
    }

    private static void cabinet(Path file,String name,boolean detailed) throws IOException {
        // Small sheets are inherited from the default pack when no separate HD image exists.
        if (detailed && !Files.isRegularFile(file)) return;
        var src=ImageIO.read(file.toFile());
        int w=src.getWidth(),h=src.getHeight();
        var dst=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] pixels=src.getRGB(0,0,w,h,null,0,w);
        boolean appliance=name.startsWith("psl_control_panel") || name.equals("drinks_machine");
        boolean gate=name.startsWith("shenzhen_barrier") || name.startsWith("fuzhou_") && name.endsWith("barrier");
        boolean tvm=name.startsWith("ticket_machine_shenzhen");
        boolean vending=name.startsWith("amtr_ticket") || name.startsWith("ticket_machine_mtr")
                || name.equals("fuzhou_ticket_machine") || name.equals("fuzhou_ticket_machine_off");
        boolean xiamenGate=name.equals("ticket_barrier") || name.startsWith("brt_barrier");
        boolean photo=name.startsWith("xiamen_");
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            int offset=y*w+x, rgb=pixels[offset];
            if ((rgb>>>24)!=255) continue;
            int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
            double u=(x+.5)/w,v=(y+.5)/h;
            if (Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>(tvm?14:photo?16:9) || g<49) continue;
            if (gate && (u<.75 && v<.625 || g<165 || g>215)) continue;
            if (tvm && (g<140 || g>222 || (u>.031 && u<.969 && v>.137 && v<.765 &&
                    !(u>.478 && u<.628 && v>.519 && v<.587)))) continue;
            if (photo && v<(name.endsWith("hotline")?.29:.53)) continue;
            // Avoid white lettering and small neutral details around buttons and display artwork.
            if (g>232 && !appliance) continue;
            if (!photo && x>0 && x+1<w && y>0 && y+1<h) {
                int peers=0;
                if (Math.abs((src.getRGB(x-1,y)>>8&255)-g)<7) peers++;
                if (Math.abs((src.getRGB(x+1,y)>>8&255)-g)<7) peers++;
                if (Math.abs((src.getRGB(x,y-1)>>8&255)-g)<7) peers++;
                if (Math.abs((src.getRGB(x,y+1)>>8&255)-g)<7) peers++;
                if (peers<3) continue;
            }
            // The legacy machines pack each major face into about 1/8 of the sheet.
            // Scale the brushing to a single face and keep the original paint/lettering intact.
            if (vending) {
                if (isCabinetBase(name,rgb)) {
                    double h16=128*v;
                    double light=9*Math.cos(h16*.48)+5*Math.sin(h16*1.27)+3*Math.cos(42*u);
                    double mill=brush(x,y,w) + 3*Math.sin(h16*9.6+.18*Math.cos(62*u));
                    pixels[offset]=shade(rgb,(g<85?.55:1)*(light+mill));
                }
                continue;
            }
            if (xiamenGate && g<230) {
                double shine=5*Math.cos(v*23)+2*Math.cos(u*46);
                pixels[offset]=shade(rgb,(g<85?.45:1)*(shine+brush(x,y,w)*.82));
                continue;
            }
            double strength=photo?.54:g<85?.58:1;
            double reflection=7*Math.cos(4*Math.PI*v)+4*Math.sin(14*Math.PI*v)+3*Math.cos(2*Math.PI*u);
            if (g>232) { rgb=0xebeef0; strength=.68; }
            pixels[offset]=shade(rgb,strength*(reflection+1.55*grain(x,y)));
        }
        dst.setRGB(0,0,w,h,pixels,0,w);
        if (xiamenGate)
            GatePrints.xiamenCovers(dst,name.startsWith("brt"));
        ImageIO.write(dst,"png",file.toFile());
    }

    private static boolean isCabinetBase(String name,int color) {
        int rgb=color&0xffffff;
        if (name.startsWith("amtr_ticket")) return rgb==0xbcbcbc;
        if (name.startsWith("ticket_machine_mtr")) return rgb==0x757677 || rgb==0x353637 || rgb==0xdadedf;
        return rgb==0xe1e1e1 || rgb==0x464849 || rgb==0x979b9d;
    }

    // Rows in design pixels: dark sockets (8), illuminated lenses (8), tread (40), edge (8).
    private static BufferedImage sill(int scale) {
        int width=256*scale;
        var image=new BufferedImage(width,64*scale,BufferedImage.TYPE_INT_ARGB);
        for(int x=0;x<width;x++) for(int y=0;y<64*scale;y++) {
            double u=(x+.5)/scale,v=(y+.5)/scale;
            int pixel;
            if(v<16) {
                double dx=((u*28/256)%1-.5)*256/28,dy=v%8-4;
                double r=Math.hypot(dx,dy);
                if(v<8) {
                    pixel=shade(r<1.55?0x646d79:0x1d222a,grain(x,y)-dy*4);
                } else {
                    double halo=Math.exp(-.095*r*r),core=Math.exp(-.54*r*r);
                    int red=(int)(13+142*core),green=(int)(19+42*halo+194*core);
                    int blue=(int)Math.min(255,58+282*halo);
                    pixel=0xff000000 | (red<<16) | (green<<8) | blue;
                }
            } else if(v<56) {
                double t=v-16;
                boolean slot=t>=18 && t<21;
                double ridge=(u+((int)(t/4)%2)*5)%10<8?29*Math.sin(t*Math.PI/2):0;
                double bevel=t<1||t>=39||t>=17&&t<18||t>=21&&t<22?41:0;
                pixel=shade(slot?0x292a31:0xa5a9b1,grain(x,y)+(slot?0:ridge+bevel+9*Math.cos(u*Math.PI/64)));
            } else {
                pixel=shade(0x1c2129,(64-v)*3+grain(x,y));
            }
            image.setRGB(x,y,pixel);
        }
        return image;
    }

    private static void write(Path dir,String name,BufferedImage b) throws IOException {
        ImageIO.write(b,"png",dir.resolve(name+".png").toFile());
    }

    // Edge reveal, folded return, fine horizontal milling and broad reflections on the lacquer.
    private static BufferedImage finish(int n,int rgb,boolean joint,boolean milled) {
        var b=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<n;y++) for(int x=0;x<n;x++) {
            double u=(x+.5)/n,v=(y+.5)/n;
            double light=milled ? 10*Math.cos(10*v)+5*Math.sin(22*v)+grain(x,y)
                    : 3*Math.cos(6*v)-10*Math.exp(-36*v)-7*Math.exp(48*(v-1))+grain(x,y)*.22;
            if(joint && u<.019) light+=u<.008?-54:10;
            if(milled && (v<.014 || v>.986))light+=v<.5?14:-18;
            b.setRGB(x,y,shade(rgb,light));
        }
        return b;
    }

    // A single vertical brush direction on the fixed skirt and sliding leaf.
    static BufferedImage apgSteel(int n) {
        var image=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);
        for(int x=0;x<n;x++) {
            double u=(x+.5)/n;
            double glow=8*Math.sin(7*u)+16*Math.exp(-240*(u-.32)*(u-.32))+10*Math.cos(14*u);
            for(int y=0;y<n;y++) {
                double v=(y+.5)/n;
                double edge=v<.018?14:v>.965?-39:v>.92?-15:0;
                image.setRGB(x,y,shade(0xbfb8ad,glow+grain(y/8,x)+edge-7*v));
            }
        }
        return image;
    }

    // Break up the horizontal strokes without a repeating diagonal pattern on angled faces.
    private static double brush(int x, int y, int width) {
        double u = 64.0 * x / width;
        int i = (int) u;
        double t = u - i;
        return 5 * noise(0, y) + 6 * ((1 - t) * noise(i + 1, y) + t * noise(i + 2, y));
    }

    private static double noise(int x, int y) {
        int hash = x * 0x1f1f1f1f + y * 0x6c8e9cf5;
        hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
        hash = (hash ^ (hash >>> 16)) * 0x45d9f3b;
        return (hash ^ (hash >>> 16)) / 2147483648.0;
    }

    private static double grain(int x,int y){
        return 2.4*Math.sin(3.75*y)+1.9*Math.cos(.09*x+31.3*y)+1.4*Math.sin(.44*x-22.1*y);
    }

    private static int shade(int rgb,double delta) {
        int color=0xff000000;
        for(int shift=0;shift<=16;shift+=8)
            color|=Math.max(0,Math.min(255,((rgb>>shift)&255)+(int)Math.round(delta)))<<shift;
        return color;
    }

    private static void surface(BufferedImage src,Path file,String name,boolean sz,boolean fz) throws IOException {
        int w=src.getWidth(),h=src.getHeight();
        boolean low=name.startsWith("apg"),door=name.contains("_door_"),bottom=name.contains("_bottom");
        boolean sliding=door && !low && !bottom && (name.contains("_left_") || name.contains("_right_"));
        var image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        int[] windows=sliding?DoorPrints.windows(name.contains("_end_")?name.contains("_2_")?2:1:0,name.contains("_left_")):null;
        int design=name.contains("_end_")?320:576,span=design==576?224:name.contains("_2_")?104:96;
        for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
            int pixel=src.getRGB(x,y);
            image.setRGB(x,y,pixel);
            if((pixel>>>24)!=255)continue;
            double u=(x+.5)/w,v=(y+.5)/h;
            if(sliding && v>32d/288){
                double col=u*design;
                if((col>=windows[0] && col<windows[0]+span)||(col>=windows[1] && col<windows[1]+span))continue;
            }
            if(!bottom && !low && !door && v>.856 && (name.contains("_back")?u<.86:u>.14))continue;
            if(low && door && v<.32 && bottom && u>.05 && u<.49)continue;
            int rgb=pixel&0xffffff;
            boolean rubber=rgb==0,metal=rgb==0xcccccc||rgb==0xaaaaaa||rgb==0xc3c3c3||
                    (bottom && (rgb&255)>=115 && (rgb&255)<222 && (rgb&255)*0x010101==rgb);
            if(!rubber&&!metal)continue;
            double shine=grain(x,y);
            if(rubber){
                boolean rim=(x>0 && src.getRGB(x-1,y)!=pixel)||(x+1<w && src.getRGB(x+1,y)!=pixel);
                shine=shine*.48+3*Math.cos(9*v)+(rim?12:0);
                rgb=sz?0x1a1c1d:fz?0x232828:0x191f23;
            } else if(bottom && (low || v>.76)) {
                double t=low?v:(v-.82)/.18;
                shine+=13*Math.cos(7*t)+7*Math.sin(13*t);
                if(!low && !sz && !fz) shine+=8*Math.sin(6*Math.PI*t);
                if(t>.90)shine-=23;
                if(t>.84 && t<.88)shine+=19;
                rgb=sz?0xbcb9af:fz?0xc7c9c4:0xa6aeb3;
            } else {
                shine+=9*Math.cos(2*Math.PI*u*16)+4*Math.sin(v*5);
                rgb=sz?0x96958e:0xb4bcc1;
            }
            image.setRGB(x,y,shade(rgb,shine));
        }
        ImageIO.write(image,"png",file.toFile());
    }
}
