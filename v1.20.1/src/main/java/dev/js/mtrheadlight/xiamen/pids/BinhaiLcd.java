package dev.js.mtrheadlight.xiamen.pids;

import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import static dev.js.mtrheadlight.xiamen.pids.FuzhouSigns.*;

/** Binhai Express platform display. Keep ad and scrolling UVs aligned with the Fuzhou renderer. */
final class BinhaiLcd {
    private static final Color WHITE=Color.WHITE, INK=new Color(0x151a1b), GREY=new Color(0x92989b);
    private static final Color PANEL=new Color(0xf8f9f9), DIVIDER=new Color(0xe1e5e5);
    private BinhaiLcd() {}

    static BufferedImage paint(FuzhouSigns type, Board board, int width, int height, boolean imageAd) {
        var image=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
        var g=type.start(image,1920,300);
        try {
            Color line=new Color(board.route().rgb());
            g.setColor(DIVIDER);g.fillRect(0,0,1421,300);
            g.setColor(PANEL);g.fillRect(2,2,146,92);g.fillRect(151,2,148,92);g.fillRect(302,2,107,92);
            type.brand(g,6,14,.36);
            g.setColor(line);g.fillRect(2,64,146,30);
            String name=board.route().name();
            String caption=name.isBlank()?"滨海快线 / Line F1":zh(name)+(en(name).isBlank()?"":" / "+en(name));
            type.text(g,caption,75,79,139,17,WHITE);
            type.text(g,"当前站",180,15,50,13,INK);
            g.setColor(line);g.fillPolygon(new int[]{217,233,225},new int[]{22,22,30},3);
            type.text(g,zh(board.station()),225,46,139,21,INK);
            type.text(g,en(board.station()),225,73,138,12,INK);
            type.text(g,board.clock(),355,41,101,22,INK);
            type.text(g,board.date(),355,73,97,14,INK);
            arrivals(g,type,board,line);
            g.setPaint(new GradientPaint(0,0,new Color(0xf3f4f4),0,254,new Color(0xeceeee)));
            g.fillRect(412,0,1007,254);
            diagram(g,type,board,line);
            consist(g,board.cars());
            g.setColor(line);g.fillRect(412,254,1007,46);
            // The scrolling message and any image ad are separate cached layers.
            if(!imageAd) {
                type.brand(g,1494,61,.94);
                g.setColor(INK);g.fillRect(1454,165,436,2);
                type.text(g,"绿色地铁  幸福穿梭",1672,214,391,34,INK);
            }
        } finally { g.dispose(); }
        return image;
    }

    private static void arrivals(Graphics2D g,FuzhouSigns type,Board board,Color line) {
        g.setColor(PANEL);g.fillRoundRect(2,97,222,201,15,15);
        type.text(g,"开往：",50,123,69,17,INK);
        if(board.trains().isEmpty()) type.text(g,"暂无列车",113,197,186,31,GREY);
        else {
            Train first=board.trains().get(0);
            badge(g,type,first.service(),165,131,85,39,line);
            type.text(g,zh(first.destination()),113,196,208,46,INK);
            type.text(g,first.time(),113,253,200,28,line);
        }
        for(int i=1;i<=2;i++) {
            int y=97+(i-1)*102;
            g.setColor(PANEL);g.fillRoundRect(227,y,182,99,12,12);
            type.text(g,i==1?"第二列车到站时间":"第三列车到站时间",318,y+26,164,17,INK);
            if(i>=board.trains().size()) {type.text(g,"—",318,y+66,68,4,GREY);continue;}
            var train=board.trains().get(i);
            badge(g,type,train.service(),272,y+66,55,24,line);
            type.text(g,train.time(),354,y+66,96,21,line);
        }
    }

    private static void badge(Graphics2D g,FuzhouSigns type,String text,int x,int y,int w,int h,Color line) {
        g.setColor(line);g.fillRoundRect(x-w/2,y-h/2,w,h,h,h);
        type.text(g,text,x,y,w-10,h*.62,WHITE);
    }

    // Passenger view looks towards the platform. The destination is at left, past stops at right.
    private static void diagram(Graphics2D g,FuzhouSigns type,Board board,Color line) {
        var route=board.route();
        int n=Math.min(20,route.stops().size());
        if(n==0) { type.text(g,"暂无线路信息",915,93,420,28,GREY);return; }
        int start=Math.max(0,Math.min(route.stops().size()-n,route.current()-n/2));
        double step=900d/Math.max(1,n-1);
        Color faded=new Color(0xc0d9d8);
        for(int k=1;k<n;k++) {
            int a=1365-(int)Math.round(k*step),b=1365-(int)Math.round((k-1)*step);
            g.setColor(start+k>route.current()?line:faded);g.fillRect(a,91,b-a,16);
            int x=(a+b)/2;
            g.setStroke(new BasicStroke(1.6f));g.setColor(WHITE);
            g.drawPolyline(new int[]{x+3,x-3,x+3},new int[]{94,99,104},3);
        }
        for(int k=0;k<n;k++) {
            int index=start+k,x=n==1?915:1365-(int)Math.round(k*step);
            boolean above=((n-1-k)&1)==0,here=index==route.current();
            boolean terminal=k==0 || k==n-1;
            Color active=index<route.current()?faded:line;
            int radius=terminal?15:10;
            g.setColor(active);g.fillOval(x-radius-1,98-radius,2*radius+2,2*radius+2);
            g.setColor(WHITE);g.fillOval(x-radius,99-radius,2*radius,2*radius);
            g.setColor(active);g.fillOval(x-radius+3,102-radius,2*radius-6,2*radius-6);
            if(here) {
                g.setColor(line);g.fillPolygon(new int[]{x-10,x+10,x},new int[]{78,78,85},3);
                g.setColor(WHITE);g.fillOval(x-5,94,10,10);
            }
            // Leave the opposite row clear for interchange badges between neighbouring labels.
            double space=Math.min(terminal?99:151,step*1.85);
            if(!board.changes().isEmpty() && n>1) space=Math.min(space,step*1.22);
            type.text(g,zh(route.stops().get(index)),x,above?57:137,space,here?20:16,here?line:INK);
            int row=0;
            int total=0;
            for(var transfer:board.changes()) if(transfer.index()==index && total<3) total++;
            int badgeWidth=(int)Math.min(21,step*.72/Math.max(1,total)-1);
            for(var transfer:board.changes()) if(transfer.index()==index && row<total) {
                int cx=x+(2*row-total+1)*(badgeWidth+1)/2;
                String label=zh(transfer.name()).replace("号线","").replace("號線","");
                g.setColor(new Color(transfer.rgb()));
                int cy=above?139:56;
                g.fillRoundRect(cx-badgeWidth/2,cy-14,badgeWidth,28,badgeWidth,badgeWidth);
                type.text(g,label,cx,cy,badgeWidth-4,16,WHITE);
                row++;
            }
        }
    }

    private static void consist(Graphics2D g,int cars) {
        int count=Math.min(24,cars);
        if(count<=0) return;
        var shell=new Path2D.Double();
        shell.moveTo(432,224);shell.quadTo(438,176,484,176);shell.lineTo(1347,176);
        shell.quadTo(1393,176,1399,224);shell.closePath();
        g.setPaint(new GradientPaint(0,177,WHITE,0,224,new Color(0xd1d3d4)));
        g.fill(shell);g.setColor(DIVIDER);g.draw(shell);
        g.setColor(new Color(0xc2c6c7));
        for(int i=0;i<2;i++) {
            int x=i==0?459:1334;
            g.fillRoundRect(x,190,37,19,8,8);
        }
        for(int i=1;i<count;i++) {
            int x=432+967*i/count;
            g.setColor(DIVIDER);g.fillRect(x-2,177,5,47);
            g.setColor(WHITE);g.fillRect(x,177,2,47);
        }
        int x=432+967*((count-1)/2*2+1)/(2*count);
        g.setColor(new Color(0xd73764));g.fillOval(x-6,192,7,7);g.fillOval(x,192,7,7);
        g.fillPolygon(new int[]{x-6,x+7,x},new int[]{196,196,204},3);
    }
}
