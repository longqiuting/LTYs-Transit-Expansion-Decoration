import dev.js.mtrheadlight.xiamen.pids.RegionalPidsPainter;
import dev.js.mtrheadlight.xiamen.pids.RegionalPidsPainter.Board;
import dev.js.mtrheadlight.xiamen.pids.RegionalPidsPainter.Train;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Static controls occupy the face of the 16 x 32 unit ticket cabinet.
 *  The service status itself is drawn by TicketScreenText in the game. */
final class CityDevices {
    private final Font font;
    private Graphics2D g;
    private static final int BLACK=0x15171c, WHITE=0xf4f5f2, YELLOW=0xffce47;

    static void build(Path src,Path out,Path hd) throws IOException {
        new CityDevices(src,out,hd);
    }

    private CityDevices(Path src, Path out, Path hd) throws IOException {
        Path assets=src.resolve("assets/mtrlte");
        try {
            font=Font.createFont(Font.TRUETYPE_FONT,assets.resolve("font/lted_heiti.ttf").toFile()).deriveFont(90f);
        } catch(FontFormatException e) { throw new IOException(e); }
        for(boolean sz:new boolean[]{false,true}) {
            String id=sz?"pids_shenzhen":"pids_fuzhou";
            var logo=ImageIO.read(assets.resolve("textures/block/"+(sz?"shenzhen_new":"fuzhou")+"_logo.png").toFile());
            var empty=new Board(sz,"","",0x07864d,"","",0,0,List.of());
            var face=RegionalPidsPainter.paint(empty,font,logo);
            save(face,"block/"+id,out,hd);
            var trains=List.of(new Train(sz?"外环方向":"福州火车站","Outer Ring Direction","2","分钟",true),
                    new Train(sz?"外环方向":"福州火车站","","5","分钟",false));
            var board=new Board(sz,sz?"盐田路站":"帝封江站",sz?"15号线":"滨海快线",0x91ae46,"2026-12-27","10:28",1,sz?6:4,trains);
            var item=RegionalPidsPainter.paint(board,font,logo);
            var icon=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
            g=icon.createGraphics();
            for(int center:new int[]{31,225}) {
                box(center-6,16,12,26,0,0xaeb6bb);
                box(center-11,41,22,7,1,0x82898e);
            }
            box(1,47,254,162,5,BLACK);
            g.drawImage(item.getScaledInstance(244,152,Image.SCALE_AREA_AVERAGING),6,52,null);
            g.dispose();
            write(icon,out,"item/"+id);
        }
        for(boolean off:new boolean[]{false,true}) {
            var sheet=new BufferedImage(1024,2048,BufferedImage.TYPE_INT_ARGB);
            g=sheet.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            machine(off);
            g.dispose();
            save(sheet,"block/ticket_machine_shenzhen"+(off?"_off":""),out,hd);
        }
    }

    private static void write(BufferedImage img,Path root,String name) throws IOException {
        Path dest=root.resolve("assets/mtrlte/textures/"+name+".png");
        Files.createDirectories(dest.getParent());
        ImageIO.write(img,"png",dest.toFile());
    }

    private static void save(BufferedImage img,String name,Path out,Path hd) throws IOException {
        write(img,hd,name);
        double scale=256d/Math.max(img.getWidth(),img.getHeight());
        int w=(int)Math.round(img.getWidth()*scale),h=(int)Math.round(img.getHeight()*scale);
        var small=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var graphics=small.createGraphics();
        graphics.drawImage(img.getScaledInstance(w,h,Image.SCALE_AREA_AVERAGING),0,0,null);
        graphics.dispose();
        write(small,out,name);
    }

    private void box(int x,int y,int w,int h,int r,int rgb) {
        g.setColor(new Color(rgb));
        g.fillRoundRect(x,y,w,h,r,r);
    }
    private void label(String s,int x,int y,int w,int h,int rgb) {
        var glyph=font.createGlyphVector(g.getFontRenderContext(),s).getOutline();
        var b=glyph.getBounds2D();
        var t=AffineTransform.getTranslateInstance(x,y);
        t.scale(w/b.getWidth(),h/b.getHeight());
        t.translate(-b.getCenterX(),-b.getCenterY());
        g.setColor(new Color(rgb));
        g.fill(t.createTransformedShape(glyph));
    }
    private void steel(int x,int y,int w,int h) {
        g.setPaint(new GradientPaint(x,y,new Color(0xdcdad0),x+w,y+h/8f,new Color(0x92989e)));
        g.fillRect(x,y,w,h);
    }
    private void machine(boolean off) {
        steel(0,0,1024,2048);
        box(32,282,960,1285,0,0x0d0e12);
        box(53,1570,918,457,0,0x34363a);
        steel(57,1574,910,449);
        // The status LCD sits behind a separate beveled metal opening.
        box(63,40,898,194,4,0x05070a);
        g.setPaint(new GradientPaint(70,48,new Color(0x27313d),70,228,new Color(0x10141b)));
        g.fillRect(69,46,886,182);
        if(!off){
            label("购票指引   PURCHASE GUIDANCE",670,79,400,23,0xffec9b);
            String[] steps={"选站","数量","支付","取票"};
            for(int i=0;i<4;i++){
                int x=485+130*i;
                box(x-37,108,74,73,11,YELLOW);
                label(steps[i],x,144,56,27,BLACK);
                label(Integer.toString(i+1),x,201,12,16,YELLOW);
                if(i<3)label("›",x+65,144,18,27,WHITE);
            }
        }
        label("支持多种方式购票    Multi-mode ticketing",506,316,621,36,YELLOW);
        String[] modes={"扫码支付","线上购票","现金购票"};
        for(int i=0;i<3;i++){
            int x=123+i*302;
            box(x-30,355,59,55,8,YELLOW);
            label(new String[]{"扫","票","¥"}[i],x,382,42,37,BLACK);
            label(modes[i],x+132,366,149,21,YELLOW);
            label(new String[]{"Scan to pay","Online ticket","Cash payment"}[i],x+132,399,155,17,WHITE);
        }
        box(32,433,960,831,0,0x191a20);
        for(int y=453;y<1110;y+=14)
            for(int x=52;x<976;x+=14) box(x,y,4,4,4,0x101116);
        box(127,500,628,394,17,0x080b10);
        box(140,513,602,366,7,0x25272b);
        if(!off) map();
        // Printed insertion pictograms on the black sloping glass.
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(WHITE));
        g.drawOval(811,707,32,32);
        g.drawOval(817,712,21,21);
        g.drawPolyline(new int[]{861,854,845,835,828,839,830,825,839,858,861},
                new int[]{754,737,733,722,725,742,737,741,754,754,754},11);
        g.drawRect(184,1082,61,64);
        g.drawRect(191,1089,47,40);
        g.drawPolyline(new int[]{220,212,209,207,204,198,202,207,229,241,238,227,224,220},
                new int[]{1167,1155,1140,1137,1137,1140,1157,1178,1178,1164,1147,1135,1136,1167},14);
        label("¥",215,1108,21,23,WHITE);
        label("硬币",834,644,88,37,WHITE);
        label("COIN",834,685,81,21,WHITE);
        box(794,760,76,76,76,0x898f90);box(800,766,64,64,64,WHITE);
        box(806,772,52,52,52,0x4d5052);box(825,773,14,50,10,0x050708);
        label("◀",899,796,25,36,WHITE);
        label("纸币",318,1073,110,42,WHITE);label("BANKNOTE",318,1115,146,25,WHITE);
        for(int i=0;i<3;i++){
            box(276,1141+i*34,84,29,3,YELLOW);
            label(new String[]{"¥5","¥10","¥20"}[i],318,1155+i*34,61,22,BLACK);
        }
        box(452,1026,229,219,20,0xd4d2c9);box(476,1045,181,181,10,0x313538);
        steel(490,1063,153,138);
        box(492,1088,149,19,7,0x090b10);
        box(500,1116,131,70,5,0xbfc3bf);
        label("◀",728,1127,28,45,WHITE);
        box(32,1267,960,300,0,0x26262a);
        box(347,1281,61,65,6,YELLOW);
        box(355,1290,45,29,4,BLACK);
        box(360,1294,35,19,2,0x75b16c);
        label("▼",377,1332,15,12,BLACK);
        label("收取车票和找零",550,1303,253,30,WHITE);
        label("TAKE TICKETS AND CHANGE",550,1336,253,15,WHITE);
        box(352,1368,320,163,15,YELLOW);
        box(371,1387,282,125,11,0x13171a);
        box(378,1396,268,108,7,0x535559);
        box(378,1396,268,49,7,0x2d3036);
        // UV strips for the formed side panels (left edge) and brushed lip (right edge).
        float[] stops={0,.09f,.15f,.24f,.36f,.52f,.67f,.76f,.87f,1};
        int[] tones={0xc1c3c0,0xaeb1b3,0xd2d1c9,0x9fa0a0,0x898784,0xb0aaa1,0x888784,0xb7b3ad,0xacaba7,0x959491};
        Color[] shades=java.util.Arrays.stream(tones).mapToObj(Color::new).toArray(Color[]::new);
        g.setPaint(new LinearGradientPaint(0,0,0,2048,stops,shades));
        g.fillRect(0,0,33,2048);
        g.setPaint(new LinearGradientPaint(991,0,1024,0,new float[]{0,.19f,.48f,.89f,1},
                new Color[]{new Color(0x9c9893),new Color(0xebe8e0),new Color(0xe5e2dc),
                        new Color(0xbbb8b0),new Color(0x918f88)}));
        g.fillRect(991,0,33,2048);
    }

    // Schematic on the idle display. The normal MTR/Fangsu UI handles station selection.
    private void map(){
        box(141,514,600,364,0,0xf1f3f4);
        box(141,514,600,34,0,0x008648);
        label("深圳地铁     SHENZHEN METRO",277,531,237,17,WHITE);
        label("自动售票",672,531,102,17,WHITE);
        label("请点击地图或线路按钮选择目的地",392,571,311,20,BLACK);
        int[] palette={0x0c9a5c,0xec682a,0x2c87c5,0xd43145,0xa34fa8,0x43b990,0x2557a8,0xc57827};
        int[][] paths={{160,780,243,780,312,711,530,711,595,646},{182,679,246,679,316,749,590,749},
                {235,599,235,640,438,640,573,775},{168,723,221,723,309,635,309,599},
                {405,600,405,790,460,845},{225,810,264,849,389,849,498,740,498,602},
                {341,824,341,744,475,610,591,610},{207,609,370,772,540,772,600,832}};
        for(int i=0;i<paths.length;i++){
            int[] p=paths[i];
            for(int k=2;k<p.length;k+=2){
                g.setColor(new Color(palette[i]));
                g.setStroke(new BasicStroke(4));
                g.drawLine(p[k-2],p[k-1],p[k],p[k+1]);
                for(int j=0;j<5;j++){
                    int x=p[k-2]+(p[k]-p[k-2])*j/5,y=p[k-1]+(p[k+1]-p[k-1])*j/5;
                    box(x-4,y-4,8,8,8,0x444444);box(x-2,y-2,4,4,4,WHITE);
                }
            }
            box(622,602+27*i,95,23,4,palette[i]);
            label((i+1)+"号线",670,613+27*i,62,16,WHITE);
        }
        label("线路选择",670,573,87,19,BLACK);
        box(621,830,96,27,4,0x237ecc);
        label("English",669,844,69,16,WHITE);
    }
}
