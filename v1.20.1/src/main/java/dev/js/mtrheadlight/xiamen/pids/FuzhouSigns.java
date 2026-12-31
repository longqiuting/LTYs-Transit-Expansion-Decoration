package dev.js.mtrheadlight.xiamen.pids;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.List;

/** Shared bilingual typography for the fixed fascia and the LCD. All coordinates are design units. */
public final class FuzhouSigns {
    private static final Color INK=new Color(0x1c2628), GREY=new Color(0x91979c);
    public record Route(String name,int rgb,List<String> stops,int current) {
        String stop(int offset) {
            int i=current+offset;
            return i<0 || i>=stops.size()?"":stops.get(i);
        }
    }
    public record Train(String destination,String service,String time) {}
    public record Board(Route route, String station,String date,String clock,List<Train> trains,int cars,String ticker,
                        List<Transfer> changes) {
        public Board(Route route,String station,String date,String clock,List<Train> trains,int cars,String ticker) {
            this(route,station,date,clock,trains,cars,ticker,List.of());
        }
    }

    private final Font font;
    private final BufferedImage logo;
    public FuzhouSigns(Font font,BufferedImage logo) { this.font=font.deriveFont(96f); this.logo=logo; }

    static String zh(String name) { return name.split("[|]",-1)[0].trim(); }
    static String en(String name) {
        String[] parts=name.split("[|]",-1);
        return parts.length>1?parts[1].trim():"";
    }

    void text(Graphics2D g,String str,double x,double y,double width,double height,Color color) {
        if(str==null || str.isBlank() || width<=0) return;
        Shape glyph=font.createGlyphVector(g.getFontRenderContext(),str).getOutline();
        var b=glyph.getBounds2D();
        if(b.isEmpty()) return;
        double sy=height/b.getHeight(), sx=Math.min(sy,width/b.getWidth());
        var tx=AffineTransform.getTranslateInstance(x,y);
        tx.scale(sx,sy);
        tx.translate(-b.getCenterX(),-b.getCenterY());
        g.setColor(color);
        g.fill(tx.createTransformedShape(glyph));
    }

    Graphics2D start(BufferedImage b,int w,int h) {
        var g=canvas(b,w,h);
        g.setColor(Color.WHITE);g.fillRect(0,0,w,h);
        return g;
    }

    private Graphics2D canvas(BufferedImage b,int w,int h) {
        var g=b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.scale(w==0?1:b.getWidth()/(double)w,b.getHeight()/(double)h);
        return g;
    }

    public record Transfer(int index,int rgb,String name) {}

    /** The hanging sign is printed on enamel. The separate LCD retains its own white canvas. */
    public BufferedImage panel(Route line,int blocks,boolean station,boolean reverse,
                               String platform,List<Transfer> changes) {
        int width=blocks*512;
        BufferedImage b=new BufferedImage(Math.min(4096,width),224,BufferedImage.TYPE_INT_ARGB);
        var g=canvas(b,width,224);
        if(station) {
            Color color=new Color(line.rgb);
            int mid=width/2;
            g.setColor(color);
            g.fillRoundRect(mid-169,39,338,146,18,18);
            text(g,zh(line.stop(0)),mid,81,302,59,Color.WHITE);
            g.setColor(Color.WHITE);g.fillRect(mid-151,121,302,2);
            text(g,en(line.stop(0)),mid,150,302,29,Color.WHITE);
            for(int sign:new int[]{-1,1}){
                int off=reverse?-sign:sign;
                String stop=line.stop(off);
                if(stop.isBlank())continue;
                Color c=off>0?INK:GREY;
                int x=mid+sign*345;
                text(g,off>0?"下一站":"上一站",x,55,310,24,c);
                text(g,off>0?"Next Station":"Last Station",x,80,310,17,c);
                text(g,zh(stop),x,126,301,37,c);
                text(g,en(stop),x,164,302,20,c);
            }
        } else {
            // Keep a full map even on a two-pane join. A wider join also carries wayfinding.
            int direction=blocks>=4?Math.min(1060,width/3):0;
            if(direction>0) {
                Graphics2D dest=(Graphics2D)g.create();
                dest.translate(reverse?0:width-direction,0);
                destination(dest,line,direction,platform,reverse);
                dest.dispose();
            }
            g.translate(reverse?direction:0,0);
            fasciaMap(g,line,width-direction,reverse,changes);
        }
        g.dispose();
        return b;
    }

    /** Track side of a joined glass run. The white enamel is part of the model. */
    public BufferedImage apgStation(String station,int blocks) {
        int width=Math.min(blocks*1024,4096);
        var b=new BufferedImage(width,192,BufferedImage.TYPE_INT_ARGB);
        var g=canvas(b,blocks*1024,192);
        String english=en(station);
        text(g,zh(station),blocks*512,english.isBlank()?96:68,Math.min(width-80,1420),english.isBlank()?91:74,INK);
        if(!english.isBlank())text(g,english,blocks*512,142,Math.min(width-80,1500),36,INK);
        g.dispose();
        return b;
    }

    /** Narrow enamel rail above the APG glass. Leave short joins entirely to the map. */
    public BufferedImage apgPanel(Route line,int blocks,boolean reverse,String platform,List<Transfer> changes) {
        int width=blocks*1024;
        var image=new BufferedImage(Math.min(4096,width),224,BufferedImage.TYPE_INT_ARGB);
        var g=canvas(image,width,224);
        int wayfinding=blocks>=3?Math.min(860,width/4):0;
        int station=wayfinding==0?0:wayfinding/2;
        if(wayfinding>0) {
            var side=(Graphics2D)g.create();
            side.translate(reverse?0:width-wayfinding,0);
            int arrow=reverse?72:wayfinding-72,dir=reverse?-1:1;
            side.setColor(INK);
            side.setStroke(new BasicStroke(10,BasicStroke.CAP_SQUARE,BasicStroke.JOIN_MITER));
            side.drawLine(arrow-39,112,arrow+39,112);
            side.drawPolyline(new int[]{arrow,arrow+dir*39,arrow},new int[]{73,112,151},3);
            int badge=reverse?143:wayfinding-413;
            side.setColor(new Color(line.rgb));side.fillRoundRect(badge,60,270,104,6,6);
            int center=badge+(platform.isBlank()?135:88);
            text(side,zh(line.name),center,92,158,39,Color.WHITE);
            text(side,en(line.name),center,135,158,18,Color.WHITE);
            if(!platform.isBlank()) {
                side.setColor(Color.WHITE);side.fillOval(badge+174,67,90,90);
                text(side,zh(platform),badge+219,97,65,37,INK);
                text(side,"站台",badge+219,133,60,18,INK);
            }
            int mid=(wayfinding+(reverse?416:-416))/2;
            String last=line.stops.get(line.stops.size()-1);
            text(side,"往"+zh(last),mid,90,wayfinding-451,42,INK);
            if(!en(last).isBlank())text(side,"To "+en(last),mid,136,wayfinding-451,22,INK);
            side.dispose();
            int cx=reverse?width-station/2:station/2;
            g.setColor(new Color(line.rgb));g.fillRoundRect(cx-133,64,266,96,4,4);
            text(g,zh(line.stop(0)),cx,94,242,38,Color.WHITE);
            text(g,en(line.stop(0)),cx,135,242,20,Color.WHITE);
        }
        g.translate(reverse?wayfinding:station,0);
        fasciaMap(g,line,width-wayfinding-station,reverse,changes);
        g.dispose();
        return image;
    }

    public BufferedImage direction(Route line,int blocks,boolean reverse,String platform,boolean low) {
        int width=Math.min(4096,blocks*(low?1024:512));
        var image=new BufferedImage(width,224,BufferedImage.TYPE_INT_ARGB);
        int design=blocks*(low?1024:512);
        var g=canvas(image,design,224);
        int span=Math.min(1472,design-56);
        g.translate((design-span)/2,0);
        destination(g,line,span,platform,reverse);
        g.dispose();
        return image;
    }

    private void destination(Graphics2D g,Route line,int width,String platform,boolean reverse){
        String last=line.stops.get(line.stops.size()-1);
        int extent=platform.isBlank()?135:248;
        int cx=reverse?69:width-69,k=reverse?-1:1;
        g.setColor(INK);
        g.fillPolygon(new int[]{cx+k*54,cx,cx,cx-k*51,cx-k*51,cx,cx},
                new int[]{112,58,98,98,126,126,166},7);
        if(!platform.isBlank()){
            int px=reverse?185:width-185;
            g.setColor(new Color(line.rgb));g.fillOval(px-51,61,102,102);
            text(g,zh(platform),px,93,81,40,Color.WHITE);
            text(g,"站台",px,132,75,21,Color.WHITE);
            text(g,"Platform",px,150,67,10,Color.WHITE);
        }
        int mid=(width+(reverse?extent:-extent))/2;
        text(g,"往"+zh(last),mid,91,width-extent-25,53,INK);
        if(!en(last).isBlank())text(g,"To "+en(last),mid,147,width-extent-25,28,INK);
    }

    private void fasciaMap(Graphics2D g,Route line,int width,boolean reverse,List<Transfer> changes){
        int n=line.stops.size();
        if(n<2)return;
        int pad=Math.min(100,width/12), y=112;
        double step=(width-2d*pad)/(n-1);
        int current=(int)Math.round(pad+(reverse?n-1-line.current:line.current)*step);
        Color route=new Color(line.rgb);
        g.setColor(new Color(0xb5bbbd));g.fillRect(pad,y-4,width-2*pad,8);
        g.setColor(route);g.fillRect(reverse?pad:current,y-5,reverse?current-pad:width-pad-current,10);
        int radius=(int)Math.max(4,Math.min(11,step*.23));
        for(int i=0;i<n;i++){
            int index=reverse?n-1-i:i;
            boolean here=index==line.current;
            int x=(int)Math.round(pad+i*step);
            Color ink=index<line.current?GREY:INK;
            int sign=((i&1)==0?-1:1);
            String stop=line.stops.get(index);
            double maxWidth=Math.min(i==0||i==n-1?2*pad-5:288,1.84*step);
            int r=radius+(here?2:0);
            g.setColor(here?route:ink);g.fillOval(x-r,y-r,2*r,2*r);
            g.setColor(here?new Color(0xffe130):Color.WHITE);g.fillOval(x-r+2,y-r+2,2*r-4,2*r-4);
            if(here){
                int w=(int)Math.min(176,maxWidth);
                int mid=y+sign*49;
                g.setColor(route);g.fillRoundRect(x-w/2,mid-29,w,58,8,8);
                int dx=reverse?-1:1;
                g.setColor(Color.WHITE);
                g.fillPolygon(new int[]{x+dx*(w/2-4),x+dx*(w/2-13),x+dx*(w/2-13)},
                        new int[]{mid,mid-9,mid+9},3);
            }
            double labelWidth=Math.max(8,maxWidth-(here?30:3));
            if(here)labelWidth=Math.min(146,labelWidth);
            Color lettering=here?Color.WHITE:ink;
            text(g,zh(stop),x,y+sign*49-9,labelWidth,Math.min(24,step*.52),lettering);
            text(g,en(stop),x,y+sign*49+14,labelWidth,Math.min(14,step*.33),lettering);
            int row=0;
            for(var change:changes)if(change.index==index && row<2){
                int cy=y-sign*(33+row*32),bw=(int)Math.min(72,.84*step);
                g.setColor(new Color(change.rgb));g.fillRoundRect(x-bw/2,cy-14,bw,28,4,4);
                text(g,zh(change.name),x,cy,bw-5,16,Color.WHITE);
                row++;
            }
        }
    }

    private void route(Graphics2D g,Route line,boolean reverse,int limit) {
        int count=Math.min(limit,line.stops.size());
        if(count==0) return;
        int start=Math.max(0,Math.min(line.stops.size()-count,line.current-count/3));
        double step=920d/Math.max(1,count-1);
        Color color=new Color(line.rgb);
        int pivot=(int)Math.round(40+(reverse?count-1-line.current+start:line.current-start)*step);
        g.setColor(new Color(0xd4d8da));g.fillRoundRect(40,72,920,16,12,12);
        g.setColor(color);g.fillRoundRect(reverse?40:pivot,72,reverse?pivot-40:960-pivot,16,12,12);
        for(int i=0;i<count;i++){
            int index=start+(reverse?count-1-i:i);
            boolean here=index==line.current, above=(i&1)==0;
            int x=(int)Math.round(40+step*i);
            Color c=here?color:index<line.current?GREY:INK;
            g.setColor(here?INK:c);int r=here?14:10;
            g.fillOval(x-r,80-r,2*r,2*r);
            g.setColor(here?color:Color.WHITE);g.fillOval(x-r+3,83-r,2*r-6,2*r-6);
            String name=line.stops.get(index);
            double width=Math.min(i==0||i==count-1?78:160,step*1.8);
            text(g,zh(name),x,above?24:115,width,here?26:21,c);
            text(g,en(name),x,above?49:142,width,12,c);
        }
    }

    void brand(Graphics2D g,int x,int y,double scale) {
        Graphics2D t=(Graphics2D)g.create();
        t.translate(x,y);t.scale(scale,scale);
        if(logo!=null)t.drawImage(logo,0,0,102,96,null);
        text(t,"福州地铁",243,35,271,61,Color.BLACK);
        text(t,"Fuzhou Metro",243,85,226,23,Color.BLACK);
        t.dispose();
    }

    // Two copies of the message. Sliding the UV window never needs a per-frame upload.
    // Repeat the beginning after the end so a single UV window can cross the seam.
    static int tickerPeriod(Board b) {
        return Math.max(1104,Math.min(3072,28*b.ticker.length()+80));
    }
    public BufferedImage ticker(Board b) {
        int period=tickerPeriod(b), width=period+1024;
        var image=new BufferedImage(width,46,BufferedImage.TYPE_INT_ARGB);
        var g=start(image,width,46);
        g.setColor(new Color(b.route.rgb));
        g.fillRect(0,0,width,46);
        for(int x=period/2;x<width+period/2;x+=period)
            text(g,b.ticker,x,23,period-64,25,Color.WHITE);
        g.dispose();
        return image;
    }

    static final float AD_START=1421f/1920f;
    public BufferedImage lcd(Board b,int w,int h,boolean imageAd) {
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        var g=start(image,1920,300);
        Color line=new Color(b.route.rgb);
        g.setColor(new Color(0xd5dcde)); g.fillRect(410,0,2,300);g.fillRect(1419,0,2,300);
        g.fillRect(0,90,410,2); g.fillRect(174,92,2,208);
        brand(g,8,12,.38);
        g.setColor(line);g.fillRect(0,63,155,27);
        text(g,zh(b.route.name),78,76,142,18,Color.WHITE);
        text(g,zh(b.station),221,36,114,31,INK);text(g,en(b.station),221,69,116,14,INK);
        text(g,b.clock,346,34,111,25,INK);text(g,b.date,346,68,115,15,INK);
        text(g,"开往",89,121,119,20,INK);
        String dest=b.trains.isEmpty()? "":b.trains.get(0).destination;
        text(g,zh(dest),87,181,149,45,INK);
        text(g,en(dest),87,226,154,17,INK);
        text(g,b.trains.isEmpty()?"暂无列车":b.trains.get(0).time,87,268,148,24,line);
        for(int i=0;i<3;i++){
            int y=116+i*68;
            text(g,"第"+"一二三".charAt(i)+"列车",224,y,85,18,INK);
            if(i>=b.trains.size()) { text(g,"—",307,y+23,80,5,GREY); continue; }
            var train=b.trains.get(i);
            text(g,zh(train.destination),335,y,132,20,INK);
            g.setColor(line);g.fillRoundRect(207,y+15,78,27,24,24);
            text(g,train.service,246,y+28,65,17,Color.WHITE);
            text(g,train.time,347,y+28,106,19,INK);
        }
        g.translate(414,2);route(g,b.route,false,12);g.translate(-414,-2);
        int n=Math.min(24,b.cars);
        for(int i=0;i<n;i++){
            int x=440+i*950/n, cw=950/n-4;
            g.setColor(new Color(0xe2e7e8));g.fillRoundRect(x,178,cw,50,13,13);
            g.setColor(new Color(0xadb9be));g.fillRect(x+6,215,cw-12,4);
            text(g,Integer.toString(i+1),x+cw/2,199,cw-8,20,INK);
            if(i==n/2 && cw>=73){
                g.setColor(new Color(0xe44667));
                g.fillOval(x+10,190,12,12);g.fillOval(x+20,190,12,12);
                g.fillPolygon(new int[]{x+11,x+31,x+21},new int[]{198,198,210},3);
            }
        }
        g.setColor(line);g.fillRect(412,254,1007,46);
        text(g,b.ticker,916,277,975,25,Color.WHITE);
        if (!imageAd) {
            brand(g,1494,63,.94);
            g.setColor(INK);g.fillRect(1454,167,436,2);
            text(g,"绿色地铁  幸福穿梭",1674,215,389,36,INK);
        }
        g.dispose();
        return image;
    }
}
