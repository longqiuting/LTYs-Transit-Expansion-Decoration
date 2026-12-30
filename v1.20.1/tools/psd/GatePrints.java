import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.io.IOException;

/** One 16-unit UV sheet for each cabinet, used for held items and world meshes. */
final class GatePrints {
    private static final Color STEEL=new Color(0xbfc3c5), DARK=new Color(0x14202b), GREEN=new Color(0x40fc70),
            WHITE=Color.WHITE, RED=new Color(0xd32238), GOLD=new Color(0xffc347);
    private final Font font;
    private final BufferedImage logo;
    private final Graphics2D g;
    private final boolean sz,glass;

    static void build(Path src,Path out,Path pack) throws IOException {
        for(String city:new String[]{"fuzhou","fuzhou_glass","shenzhen","xiamen_l46"}) {
            var sheet=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_ARGB);
            var art=new GatePrints(src,city,sheet);
            if (city.equals("xiamen_l46")) art.modern(); else art.paint();
            art.g.dispose();
            var small=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
            Graphics2D g=small.createGraphics();
            g.drawImage(sheet.getScaledInstance(256,256,Image.SCALE_AREA_AVERAGING),0,0,null);
            g.dispose();
            String file="assets/mtrlte/textures/block/"+city+"_barrier.png";
            ImageIO.write(sheet,"png",pack.resolve(file).toFile());
            ImageIO.write(small,"png",out.resolve(file).toFile());
        }
    }

    // UVs of both long faces in ticket_barrier and brt_barrier, shared by the gate and side cabinet.
    static void xiamenCovers(BufferedImage sheet,boolean brt) {
        var g=sheet.createGraphics();
        g.scale(sheet.getWidth()/256d,sheet.getHeight()/256d);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        for(int side=0;side<2;side++) {
            var face=(Graphics2D)g.create();
            face.translate(0,side*(brt?60:52));
            int height=brt?56:52;
            face.clipRect(0,0,64,height);
            face.setColor(new Color(0x657077));
            face.fill(new Rectangle2D.Double(0,height-3,64,3));
            face.setColor(new Color(0xe1e5e6));
            face.fill(new Rectangle2D.Double(0,height-3.5,64,.5));
            if (brt) {
                // The axle is part of the moving model. Keep the recessed rotor well clear.
                if (side==0) hatch(face,4,5,56,45,true);
            } else {
                // Retractable wings pass between two service doors on the inner side.
                int width=side==0 ? 26 : 14;
                hatch(face,4,6,width,40,false);
                hatch(face,60-width,6,width,40,true);
                // The inner slot has its own raised bezel in the mesh.
            }
            face.dispose();
        }
        g.dispose();
    }

    private static void hatch(Graphics2D g,int x,int y,int w,int h,boolean vents) {
        var edge=new RoundRectangle2D.Double(x+.5,y+.5,w-1,h-1,2,2);
        g.setStroke(new BasicStroke(.9f));
        g.setColor(new Color(0xe6e9ea));g.translate(.65,.75);g.draw(edge);g.translate(-.65,-.75);
        g.setColor(new Color(0x535c62));g.draw(edge);
        for (int dx:new int[]{3,w-4}) for(int dy:new int[]{3,h-4}) {
            g.setColor(new Color(0xe5e8e9));g.fill(new Ellipse2D.Double(x+dx-.5,y+dy-.2,2,2));
            g.setColor(new Color(0x60696e));g.fill(new Ellipse2D.Double(x+dx-.5,y+dy-.5,1.7,1.7));
            g.setStroke(new BasicStroke(.32f));g.setColor(new Color(0xcbd0d3));
            g.draw(new Line2D.Double(x+dx,y+dy+.7,x+dx+.7,y+dy));
        }
        int cx=x+w/2;
        g.setColor(new Color(0xe3e6e8));g.fillRoundRect(cx-4,y+4,8,4,2,2);
        g.setColor(new Color(0x333d43));g.fillRoundRect(cx-4,y+4,8,3,2,2);
        g.setColor(new Color(0x899296));g.fillRect(cx-3,y+4,6,1);
        if (vents) for(int i=0;i<4;i++) {
            int start=cx-Math.min(10,(w-7)/2), level=y+h-8-2*i;
            g.setColor(new Color(0xe2e6e7));g.fillRect(start,level+1,2*(cx-start),1);
            g.setColor(new Color(0x5c656a));g.fillRect(start,level,2*(cx-start),1);
        }
    }

    private GatePrints(Path src,String city,BufferedImage img) throws IOException {
        sz=city.equals("shenzhen");
        glass=city.endsWith("glass");
        try {
            font=Font.createFont(Font.TRUETYPE_FONT,src.resolve("assets/mtrlte/font/lted_heiti.ttf").toFile()).deriveFont(80f);
        } catch(FontFormatException e) { throw new IOException(e); }
        logo=ImageIO.read(src.resolve("assets/mtrlte/textures/block/fuzhou_logo.png").toFile());
        g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    private void rect(int x,int y,int w,int h,Color c) { g.setColor(c);g.fillRect(x,y,w,h); }
    private void round(int x,int y,int w,int h,int r,Color c) {g.setColor(c);g.fillRoundRect(x,y,w,h,r,r);}
    private void label(String s,int x,int y,int w,int h,Color c) {
        var ink=font.createGlyphVector(g.getFontRenderContext(),s).getOutline();
        var bounds=ink.getBounds2D();
        var t=AffineTransform.getTranslateInstance(x,y);
        t.scale(w/bounds.getWidth(),h/bounds.getHeight());t.translate(-bounds.getCenterX(),-bounds.getCenterY());
        g.setColor(c);g.fill(t.createTransformedShape(ink));
    }

    private void modern() {
        g.scale(4,4);
        var rng=new java.util.Random(46);
        for(int y=0;y<1024;y++) {
            int v=(int)(184+10*Math.cos(.026*y)+rng.nextGaussian()*5);
            g.setColor(new Color(v,v+2,v+4));
            g.fill(new Rectangle2D.Double(0,y*.25,256,.25));
        }
        hatch(g,99,163,90,90,false);
        hatch(g,5,165,86,38,false);
        rect(192,96,64,32,DARK);
        rect(192,128,64,32,WHITE);
        rect(96,0,96,160,new Color(0xaa2337));
        rect(192,160,64,16,new Color(0xe4474c));
        round(4,5,88,70,4,DARK);
        rect(9,10,78,60,new Color(0x233237));
        label("厦门地铁",48,33,52,12,WHITE);
        label("AMTR",48,50,26,7,WHITE);
        // Transparent surrounds on the reader expose the independently tinted cap.
        g.setComposite(AlphaComposite.Clear); g.fillRect(0,80,96,80); g.setComposite(AlphaComposite.SrcOver);
        label("请刷卡",48,90,34,8,WHITE);
        g.setColor(GREEN);g.setStroke(new BasicStroke(2));
        for(int d:new int[]{6,11,16}) for(int angle:new int[]{-42,138}) g.drawArc(48-d,110-d,2*d,2*d,angle,84);
        g.fillOval(46,108,4,4);
        label("扫二维码",48,129,30,6,WHITE);
        round(31,135,34,22,3,DARK);rect(36,138,24,16,Color.BLACK);
        label("≫",19,146,11,11,WHITE); label("≪",77,146,11,11,WHITE);
        round(0,208,96,48,4,new Color(0xffce25));
        label("免票儿童走前面",48,216,84,9,DARK);label("Children go first",48,225,71,5,DARK);
        label("←",29,241,24,13,DARK);
        for(int i=0;i<2;i++) {
            int x=53+i*16,y=238-i*6;
            g.fillOval(x-3,y-4,6,6);g.fillRoundRect(x-3,y+3,6,248-y,2,2);
            for(int d:new int[]{-1,1}) g.drawLine(x,246,x+d*4,253);
        }
        for(int i=0;i<2;i++) {
            int top=176+32*i;
            rect(192,top,64,32,new Color(0x071514));
            for(int y=-7;y<=7;y++)for(int x=-7;x<=7;x++) {
                boolean on=i==0 ? Math.abs(Math.abs(x)-Math.abs(y))<=1 && Math.abs(x)<6
                        : Math.abs(x+y)<=1 && Math.abs(x)<6 || (x<=-4 && y>=-2 && y<6 || y>=4 && x<=2 && x>-6);
                if (on) rect(223+4*x,top+15+2*y,3,2,i==0?new Color(0xff372f):GREEN);
            }
        }
        rect(196,243,56,10,DARK);rect(201,245,46,6,Color.BLACK);
    }

    private void paint(){
        Color blue=new Color(0x017fc9);
        rect(0,0,384,1024,DARK);
        round(19,22,346,276,20,Color.BLACK);
        round(32,34,320,251,14,glass?blue:WHITE);
        rect(32,43,320,61,blue);
        if(!sz)g.drawImage(logo,42,50,49,46,null);
        label(sz?"深圳地铁":"福州地铁",202,75,158,32,WHITE);
        label(sz?"深 圳 通":"请使用车票",192,156,219,45,glass?WHITE:DARK);
        label(sz?"Shenzhen Tong":"Please tap your card",192,205,226,20,glass?WHITE:blue);
        for(int i=0;i<3;i++)round(96+70*i,236,46,30,9,new Color[]{GREEN,GOLD,RED}[i]);
        rect(0,320,384,320,sz?DARK:glass?new Color(0x714579):new Color(0x686c72));
        if(sz) {
            round(30,32,324,250,12,new Color(0x233138));
            g.setPaint(new GradientPaint(45,60,new Color(0x7de2f3),277,222,new Color(0xffd668)));
            g.fillRoundRect(44,49,296,219,9,9);
            label("欢迎乘坐地铁",192,146,250,45,new Color(0xb86316));
            label("Welcome to the Metro",192,197,214,18,new Color(0x96551c));
            round(18,333,348,294,20,new Color(0x313539));
            round(21,336,342,288,18,new Color(0x101318));
            Color lime=new Color(0x85d35c);
            g.setColor(lime);
            g.setStroke(new BasicStroke(8,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            for(int radius:new int[]{46,69,92})for(int start:new int[]{-25,155})
                g.drawArc(192-radius,412-radius,2*radius,2*radius,start,50);
            g.fillOval(186,406,12,12);
            label("请 刷 卡",192,512,177,47,GOLD);
            label("S L I D E",192,552,104,17,GOLD);
            g.setColor(lime);
            g.fillPolygon(new int[]{164,192,220},new int[]{590,572,590},3);
            rect(165,595,54,5,lime);rect(165,605,54,5,lime);
        } else if(!glass) {
            rect(0,320,384,320,new Color(0x19578a));
            round(13,413,152,115,10,new Color(0x93c4cd));
            round(18,418,142,105,7,new Color(0x305a8c));
            round(224,413,146,115,9,new Color(0x85d6c6));
            round(236,427,122,86,7,new Color(0x152635));
            label(")))  刷卡区",89,469,117,28,WHITE);
            label("乘车码扫描区",295,557,131,21,WHITE);
            label("请刷卡",89,557,72,21,WHITE);
            round(176,449,35,49,6,RED);
            rect(18,360,345,3,new Color(0x76a4be));
        } else {
            g.rotate(-.21,192,480);
            round(62,393,260,169,28,glass?new Color(0xd4e13a):RED);
            label(")))  刷卡区  (((",192,456,207,41,glass?DARK:WHITE);
            label("Tap your card",192,514,175,24,glass?DARK:WHITE);
            g.rotate(.21,192,480);
        }
        rect(18,648,348,65,sz?new Color(0x0d9654):new Color(0x155c98));
        label("乘车码扫描区",192,680,206,35,WHITE);
        round(63,724,258,94,13,Color.BLACK);
        round(80,736,224,69,9,new Color(0xdffaff));
        if(sz){
            rect(0,640,384,192,DARK);
            round(11,650,362,172,18,new Color(0x058343));
            label("乘车码扫描区",142,706,220,37,WHITE);
            label("QR Code Scan Area",142,746,207,19,WHITE);
            g.setColor(WHITE);g.fillPolygon(new int[]{90,194,142},new int[]{768,768,795},3);
            round(281,671,65,128,12,WHITE);round(286,681,55,100,7,new Color(0x71bcac));
        }
        g.setColor(GREEN);
        g.fillPolygon(new int[]{117,124,151,151,246,266,179,213,206},
                new int[]{1002,926,921,955,883,907,976,975,998},9);
        if(glass) {
            g.setClip(384,0,384,640);
            g.setColor(new Color(0xabbec3));g.setStroke(new BasicStroke(12));
            g.drawRoundRect(391,8,370,624,30,30);
            g.setColor(new Color(0xd5eeee));g.setStroke(new BasicStroke(4));g.drawLine(410,145,522,28);
            g.drawLine(410,192,554,40);
            g.drawImage(logo,598,173,314,296,null);
            g.setClip(null);
        } else {
            // Opaque wing surface and the lighter bevel along its rim.
            Color red = new Color(sz ? 0xc32635 : 0xd81649);
            Color edge = new Color(sz ? 0xe24a50 : 0xf44771);
            g.setPaint(new GradientPaint(384,53,red,384,640,new Color(sz ? 0xa21725 : 0xad0b38)));
            g.fillRect(384,53,384,587);
            rect(384,0,384,53,edge);
            rect(384,53,63,587,red);
            rect(447,53,4,587,red.darker());
            rect(453,53,3,587,edge);
        }
        // Reserve UV row 5 for coplanar cabinet, crown and slope sides.
        // Stretching a separate highlight across every angled part leaves visible wedges.
        g.setPaint(new GradientPaint(768,0,new Color(0xcdd0d1),1024,0,new Color(0xb5babc)));
        g.fillRect(768,0,256,320);
        rect(768,320,256,64,STEEL);
        rect(768,384,256,128,DARK);rect(768,512,256,128,glass?STEEL:sz?DARK:new Color(0x8d193b));
        rect(768,640,256,64,GREEN);rect(768,704,256,192,DARK);
        g.setColor(RED);g.fillOval(815,716,162,162);rect(831,783,130,27,WHITE);
        rect(768,896,256,128,STEEL);
        round(788,906,218,64,10,new Color(0x444a50));round(801,920,192,32,8,Color.BLACK);
        rect(788,970,218,44,RED);label("投 票 口",898,991,116,25,WHITE);
        if(!sz && !glass) {
            rect(768,896,256,128,STEEL);
            round(865,901,62,116,14,new Color(0x545967));
            round(875,907,42,104,7,DARK);
            rect(880,916,32,45,new Color(0x71bbce));
            rect(880,961,32,33,WHITE);
        }
        if (sz) {
            // Longitudinal direction panel on the polished steel deck.
            rect(768,896,256,128,new Color(0x11161d));
            for (int y : new int[]{913,1007}) {
                int dy = y < 960 ? -1 : 1;
                rect(871,y-6,50,12,new Color(0x6a727c));
                g.setColor(new Color(0x6a727c));
                g.fillPolygon(new int[]{821,896,971},new int[]{y+dy*4,y+dy*12,y+dy*4},3);
            }
            rect(786,958,220,4,GREEN);
        }
        rect(384,640,384,384,STEEL);
        // Light brushed finish confined to the access panels, with plain borders.
        for (int y=667; y<994; y+=3) {
            int offset = (y*31 % 7)-3;
            rect(409,y,336,1,new Color(STEEL.getRGB()+offset*0x010101));
        }
        for(int x:new int[]{406,544,609,745}) {
            rect(x,666,2,328,new Color(0x5a5753));
            for(int y:new int[]{682,980})round(x+6,y,6,7,6,DARK);
        }
        round(453,694,64,13,13,DARK);round(632,694,64,13,13,DARK);
        // The lateral service doors have sensors and fasteners only.
        // The Fuzhou ticket inlet is mapped exclusively on the end fascia.
        for(int x:new int[]{424,685}) {
            round(x,727,34,10,9,new Color(0x444a4e));
            round(x+3,728,28,6,6,DARK);
        }
    }
}