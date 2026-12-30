package dev.js.mtrheadlight.xiamen.pids;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

/** Regional screen art. The same painter supplies the inventory thumbnails. */
public final class RegionalPidsPainter {
    public static final int WIDTH = 960, HEIGHT = 600;
    public record Train(String destination, String english, String count, String unit, boolean express) {}
    public record Board(boolean shenzhen, String station, String route, int rgb, String date,
                        String clock, int weather, int cars, List<Train> trains) {}
    private static final Color INK = new Color(0x10171e), GREEN = new Color(0x087348);
    private static final Color RULE = new Color(0xc4cbd0), WHITE = Color.WHITE;
    private final Graphics2D g;
    private final Font font;
    private final Board b;

    public static BufferedImage paint(Board board, Font font, BufferedImage logo) {
        return paint(board, font, logo, false);
    }

    public static BufferedImage paint(Board board, Font font, BufferedImage logo, boolean showAd) {
        var img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        var g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            var artist = new RegionalPidsPainter(g, font, board);
            if (board.shenzhen) artist.shenzhen(logo, showAd);
            else artist.fuzhou(logo);
        } finally {
            g.dispose();
        }
        return img;
    }

    private RegionalPidsPainter(Graphics2D graphics, Font base, Board board) {
        g = graphics;
        font = base;
        b = board;
    }

    private void text(String value, int x, int y, int w, int h, Color c) {
        if (value == null || value.isBlank()) return;
        Font f = font.deriveFont(h >= 20 ? Font.BOLD : Font.PLAIN, (float) h);
        if (f.canDisplayUpTo(value) >= 0) f = new Font(Font.SANS_SERIF, f.getStyle(), h);
        var glyph = f.createGlyphVector(g.getFontRenderContext(), value).getOutline();
        var box = glyph.getBounds2D();
        double s = Math.min(1, w / Math.max(1, box.getWidth()));
        var old = g.getTransform();
        g.translate(x, y);
        g.scale(s,Math.max(s,.78));
        g.translate(-box.getCenterX(),-box.getCenterY());
        g.setColor(c);
        g.fill(glyph);
        g.setTransform(old);
    }

    private void box(int x,int y,int w,int h,int r,Color c) {
        g.setColor(c);
        g.fillRoundRect(x,y,w,h,r,r);
    }

    private void person(int x,int y,int size,Color c) {
        g.setColor(c);
        g.fillOval(x-size/2,y-size,size,size);
        box(x-size/2-1,y+1,size+2,size+3,size/2,c);
    }

    private void shenzhen(BufferedImage logo, boolean showAd) {
        box(0,0,960,600,0,new Color(0xf2f4f7));
        if (logo!=null) g.drawImage(logo,25,35,41,42,null);
        text("深 圳 地 铁",131,46,110,21,INK);
        text("SHENZHEN METRO",131,70,112,12,INK);
        String line = b.route.replace("深圳地铁","").trim();
        Color badge = new Color(b.rgb);
        box(207,26,123,62,12,badge);
        Color contrast = badge.getRed()*299+badge.getGreen()*587+badge.getBlue()*114 > 170000 ? INK : WHITE;
        if (line.matches("[0-9]+号线")) {
            String number = line.substring(0,line.length()-2);
            text(number,245,57,58,42,contrast);
            text("号线",299,44,44,19,contrast);
            text("Line "+number,299,69,48,14,contrast);
        } else text(line.isBlank()?"地铁":line,268,57,112,24,contrast);
        Train first = b.trains.isEmpty()?null:b.trains.get(0);
        text(first==null?b.station:"开往 "+first.destination,445,45,207,24,INK);
        text(first==null?"Waiting for service":first.english,445,73,207,16,INK);
        text("→",572,57,35,34,INK);
        box(601,30,1,56,0,RULE);
        text("站外天气",661,47,93,16,INK);
        text("Weather",661,70,88,14,INK);
        if (b.weather==0) {
            g.setColor(new Color(0xeca92c));
            g.fillOval(718,40,33,33);
        } else {
            box(712,49,43,15,14,new Color(0x516275));
            g.fillOval(720,36,24,24);
            g.setColor(new Color(0x168ed3));
            g.setStroke(new BasicStroke(3));
            for(int i=0;i<3;i++) g.drawLine(722+i*12,68,718+i*12,76);
        }
        text(new String[]{"晴","雨","雷雨"}[b.weather],796,46,66,18,INK);
        text(new String[]{"Sunny","Rain","Storm"}[b.weather],796,70,66,14,INK);
        text(b.clock,892,57,110,35,INK);
        box(0,114,960,1,0,RULE);
        for(int i=0;i<2;i++){
            int y=187+108*i;
            box(36,y-50,412,101,14,new Color(0xe1e5ea));
            text(i==0?"即将进站":"下一班",128,y-16,146,27,INK);
            text(i==0?"Arriving":"Next",128,y+19,140,18,INK);
            Train row=i<b.trains.size()?b.trains.get(i):null;
            if(row==null || row.unit.isEmpty()) text(row==null?"—":row.count,325,y,208,35,INK);
            else {
                text(row.count,281,y,109,79,INK);
                text(row.unit,382,y-12,88,24,INK);
                text((row.unit.startsWith("秒") || row.unit.startsWith("s"))?"sec":"min",382,y+21,72,18,INK);
            }
        }
        box(488,135,1,210,0,RULE);
        if (showAd) {
            box(498,120,450,212,0,new Color(0x102921));
            box(498,332,450,34,0,GREEN);
        } else {
            waitingArea();
        }
        box(20,369,920,1,0,RULE);
        text("本次列车拥挤程度",133,397,222,22,INK);
        cars(true);
    }

    private void waitingArea() {
        text("请在两侧候车",721,165,380,28,INK);
        text("Please wait on both sides",721,201,400,19,INK);
        g.setColor(GREEN);
        g.setStroke(new BasicStroke(3));
        g.drawRoundRect(647,232,148,87,8,8);
        for(int x:new int[]{654,752}) box(x,241,36,58,7,new Color(0x73928a));
        person(721,270,14,GREEN);
        box(713,282,6,29,3,GREEN);
        box(723,282,6,29,3,GREEN);
        text("←",619,275,40,41,GREEN);
        text("→",824,275,40,41,GREEN);
    }

    private void fuzhou(BufferedImage logo) {
        g.setPaint(new GradientPaint(0,0,new Color(0x091668),770,525,new Color(0x0638bd)));
        g.fillRect(0,0,960,600);
        Color rule=new Color(0x456acb);
        box(279,0,2,600,0,rule);
        String route=b.route.startsWith("福州地铁")?b.route:"福州地铁"+b.route;
        text(route,139,27,256,23,WHITE);
        text(b.station,139,65,260,32,WHITE);
        text(b.date+"    "+b.clock,139,101,250,19,WHITE);
        box(11,118,258,3,0,WHITE);
        for(int i=0;i<3;i++){
            int y=new int[]{125,306,452}[i];
            if(i>0) box(8,y,264,2,0,rule);
            text(new String[]{"本趟列车开往","下一趟列车开往","第三趟列车开往"}[i],93,y+21,166,17,WHITE);
            if(i>=b.trains.size()){
                text("—",140,y+78,180,29,WHITE);
                continue;
            }
            Train row=b.trains.get(i);
            box(198,y+7,73,27,4,row.express?new Color(0xe5761e):new Color(0x307ac7));
            text(row.express?"大站快车":"普通列车",234,y+21,68,15,WHITE);
            text(row.destination,139,y+(i==0?68:57),257,i==0?35:26,WHITE);
            int cy=y+(i==0?132:106);
            if(row.unit.isEmpty()) text(row.count,140,cy,252,30,WHITE);
            else {
                text(row.count,64,cy,103,i==0?77:48,WHITE);
                text(row.unit+"到达",194,cy,146,25,WHITE);
            }
        }
        box(285,5,670,374,0,new Color(0x102c86));
        if(logo!=null) g.drawImage(logo,568,88,104,104,null);
        text("福 州 地 铁",620,239,480,38,WHITE);
        text("FUZHOU METRO",620,280,450,20,WHITE);
        text("请先下后上，注意站台间隙",620,401,610,20,WHITE);
        cars(false);
    }

    // Use the actual consist. Until occupancy data is available every car is comfortable.
    private void cars(boolean sz) {
        if(b.cars<=0){
            text("暂无编组信息",sz?480:620,sz?500:480,360,22,sz?INK:WHITE);
            return;
        }
        int rows=(b.cars+7)/8, cols=(b.cars+rows-1)/rows;
        int left=sz?18:294, width=sz?924:654, height=(sz?174:121)/rows;
        for(int i=0;i<b.cars;i++){
            int col=i%cols, row=i/cols;
            int n=Math.min(cols,b.cars-row*cols);
            int w=width/n, x=left+w*col+w/2, y=(sz?418:422)+row*height;
            if(sz&&col>0) box(x-w/2,y+9,1,height-16,0,RULE);
            if(!sz) box(x-w/2+3,y+4,w-6,height-8,14,new Color(0xf4fafb));
            int label=Math.min(20,height/4);
            // Position glyph centres within the padded card, including multi-row consists.
            int inset=4, inner=height-2*inset;
            int numberY=sz?y+height/7:y+inset+inner/(rows==1?6:4);
            int comfortY=sz?y+height*3/4:y+inset+inner*(rows==1?5:3)/(rows==1?6:4);
            text((i+1)+" 车厢",x,numberY,w-10,label,INK);
            if(sz&&rows==1) text("Car "+(i+1),x,y+41,w-10,14,INK);
            if(rows==1){
                int cy=y+height/2;
                if(sz){
                    g.setColor(RULE);
                    g.setStroke(new BasicStroke(1));
                    g.drawRoundRect(x-w/2+13,cy-21,w-26,42,6,6);
                }
                for(int p=-1;p<=1;p++) person(x+p*17,cy-1,12,GREEN);
            }
            text("舒适",x,comfortY,w-8,label,GREEN);
            if(sz&&rows==1) text("Comfortable",x,y+154,w-8,14,GREEN);
        }
    }
}
