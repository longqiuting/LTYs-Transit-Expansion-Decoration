package dev.js.mtrheadlight.xiamen;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.List;

/** Bilingual BRT artwork. Paint the entire board once so the two crops share their baseline. */
final class BrtSigns {
    record Route(String name,int rgb,List<String> stops,int current,List<dev.js.mtrheadlight.xiamen.pids.FuzhouSigns.Transfer> changes) {
        String stop(int offset) {
            int n=current+offset;
            return n<0 || n>=stops.size()?"":stops.get(n);
        }
        String destination() { return stops.get(stops.size()-1); }
    }
    private static final int WHITE=0xffffff, NAVY=0x192334, RED=0xcd3024;
    private static final Font FALLBACK=java.util.stream.Stream.of("SimHei","Microsoft YaHei","Noto Sans CJK SC","Source Han Sans SC","PingFang SC","SansSerif")
            .map(n->new Font(n,Font.PLAIN,12)).filter(f->!f.getFamily().equals("Dialog") && f.canDisplay('站')).findFirst().orElse(new Font(Font.SANS_SERIF,Font.PLAIN,12));
    private static final Font HEI=loadHei();
    private static Font loadHei() {
        try(var in=BrtSigns.class.getResourceAsStream("/assets/mtrlte/font/lted_heiti.ttf")) {
            if(in!=null)return Font.createFont(Font.TRUETYPE_FONT,in);
        } catch(java.io.IOException | FontFormatException ignored) {}
        return FALLBACK;
    }
    private final Graphics2D g;
    private BrtSigns(BufferedImage img) {
        g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }
    private static String cn(String s) { int k=s.indexOf('|'); return (k<0?s:s.substring(0,k)).trim(); }
    private static String en(String s) { int k=s.indexOf('|'); return k<0?"":cn(s.substring(k+1)); }
    private void color(int rgb) { g.setColor(new Color(rgb)); }
    private void box(int x,int y,int w,int h,int rgb) { color(rgb);g.fillRect(x,y,w,h); }
    private void text(String s,int x,int y,int width,int size,int rgb) {
        if(s.isBlank())return;
        g.setFont((HEI.canDisplayUpTo(s)<0?HEI:FALLBACK).deriveFont(size>=36?Font.BOLD:Font.PLAIN,(float)size));
        var fm=g.getFontMetrics();int w=fm.stringWidth(s);
        var before=g.getTransform();g.translate(x,y);g.scale(Math.min(1,width/(double)Math.max(w,1)),1);
        color(rgb);g.drawString(s,-w/2,(fm.getAscent()-fm.getDescent())/2);g.setTransform(before);
    }
    private static final BufferedImage LOGO=logo();
    private static BufferedImage logo(){
        try(var stream=BrtSigns.class.getResourceAsStream("/assets/mtrlte/textures/block/xiamen_logo.png")) {
            return stream==null?null:javax.imageio.ImageIO.read(stream);
        } catch(java.io.IOException e) { return null; }
    }
    private void brand() {
        box(0,0,1280,92,0xfafafa);
        if(LOGO!=null) {
            int width=80*LOGO.getWidth()/LOGO.getHeight();
            g.drawImage(LOGO,72-width/2,6,width,80,null);
        }
        text("厦门地铁 AMTR",285,46,310,45,NAVY);
        color(RED);g.fillPolygon(new int[]{1100,1162,1280,1280},new int[]{92,0,0,92},4);
        text("BRT",1200,46,120,55,WHITE);
    }
    private void arrows(int x,int d) {
        color(WHITE);
        for(int i=0;i<2;i++,x+=d*58)g.fillPolygon(new int[]{x,x+44*d,x+96*d,x+44*d,x,x+52*d},new int[]{160,160,227,294,294,227},6);
    }
    private void stairs(boolean reverse) {
        int x=reverse?1065:34;
        color(WHITE);g.setStroke(new BasicStroke(5));
        for(int i=0;i<2;i++)g.drawRoundRect(x+99*i,182,88,88,10,10);
        g.setStroke(new BasicStroke(10,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.drawPolyline(new int[]{x+12,x+23,x+62,x+76},new int[]{251,251,210,210},4);
        g.fillOval(x+24,196,13,13);g.drawLine(x+30,218,x+30,236);
        g.setStroke(new BasicStroke(5));
        for(int i=0;i<4;i++)g.drawPolyline(new int[]{x+110+i*14,x+124+i*14,x+124+i*14},new int[]{255-i*12,255-i*12,243-i*12},3);
        g.fillOval(x+116,201,12,12);g.drawLine(x+122,220,x+122,241);
    }
    private void guide(String type,Route line,boolean reverse) {
        box(0,0,1280,360,0x393a3f);brand();
        if(type.equals("station")) {
            arrows(175,-1);arrows(1105,1);
            if(line==null)return;
            for(int n=-1;n<=1;n++) {
                String s=line.stop(reverse?-n:n);int x=640+n*347;
                text(cn(s),x,n==0?196:207,n==0?410:205,n==0?109:40,WHITE);
                text(en(s),x,n==0?287:257,n==0?400:210,n==0?40:24,WHITE);
            }
        } else {
            stairs(reverse);arrows(reverse?176:1104,reverse?-1:1);
            if(line==null)return;
            int a=reverse?831:441,b=reverse?406:862;
            box(reverse?623:644,160,4,136,0xafb1b1);
            text("下一站  "+cn(line.stop(1)),a,200,360,46,WHITE);
            text("Next station  "+en(line.stop(1)),a,264,360,25,WHITE);
            text(cn(line.destination())+"方向",b,200,386,51,WHITE);
            text("To  "+en(line.destination()),b,264,386,28,WHITE);
        }
    }
    private void fascia(Route line,boolean next) {
        box(0,0,640,540,0xf7f7f6);
        if(line==null)return;
        String dest=next?line.stop(1):line.destination();
        if(!next){box(32,195,149,149,line.rgb);text(cn(line.name),106,268,132,77,WHITE);}
        text((next?"下一站  ":"")+cn(dest)+(next?"":"方向"),next?320:401,236,next?590:405,64,NAVY);
        text((next?"Next station  ":"To  ")+en(dest),next?320:401,317,next?584:405,33,NAVY);
    }
    // Anchor shared stops by station identity (BrtNetwork), never by a coincident label alone.
    private static final class Branch {
        final Route route;
        final int[] joints;
        final double[] column;
        final int lane;
        Branch(Route main,Route route,int lane) {
            this.route=route;this.lane=lane;
            joints=new int[route.stops.size()];column=new double[joints.length];
            java.util.Arrays.fill(joints,-1);
            if(lane==0) { for(int i=0;i<joints.length;i++)joints[i]=i;return; }
            for(var t:route.changes)if(t.index()>=0 && t.index()<joints.length)joints[t.index()]=main.stops.indexOf(t.name());
            int first=-1,last=-1;
            for(int j:joints)if(j>=0){if(first<0)first=j;last=j;}
            if(first>last) {
                for(int i=0;i<joints.length/2;i++){
                    int k=joints.length-i-1,tmp=joints[k];joints[k]=joints[i];joints[i]=tmp;
                }
                reversed=true;
            }
            // A loop can revisit the trunk. Keep the loop's stations in travel order.
            int previous=-1;
            for(int i=0;i<joints.length;i++)if(joints[i]<=previous)joints[i]=-1;else previous=joints[i];
        }
        boolean reversed;
        String label(int i){return route.stops.get(reversed?joints.length-i-1:i);}
        void space(int[] stops){
            int prev=-1;
            for(int i=0;i<joints.length;i++)if(joints[i]>=0){
                int end=stops[joints[i]];
                if(prev>=0)end=Math.max(end,stops[joints[prev]]+i-prev);
                stops[joints[i]]=end;prev=i;
            }
        }
        void align(int[] stops){
            int prev=-1;
            for(int i=0;i<joints.length;i++)if(joints[i]>=0){
                column[i]=stops[joints[i]];
                for(int k=prev+1;k<i;k++)column[k]=prev<0?column[i]+k-i:column[prev]+(column[i]-column[prev])*(k-prev)/(i-prev);
                prev=i;
            }
            for(int k=prev+1;k<column.length;k++)column[k]=k==0?0:column[k-1]+1;
        }
    }
    private void network(List<Route> lines,boolean reverse,int width,int height) {
        var before=g.getTransform();g.scale(width/1280.,height/360.);
        final int blue=0x273e61;
        box(0,0,1280,360,blue);
        box(0,0,1280,56,0xf7f9fb);
        if(LOGO!=null)g.drawImage(LOGO,18,7,42*LOGO.getWidth()/LOGO.getHeight(),42,null);
        text("厦门地铁 AMTR",152,28,169,25,blue);
        color(0xb81734);g.fillPolygon(new int[]{1065,1116,1280,1280},new int[]{56,0,0,56},4);
        text("BRT",1188,27,122,46,WHITE);
        if(lines.isEmpty() || lines.get(0).stops.isEmpty()){g.setTransform(before);return;}
        Route main=lines.get(0);int n=lines.size();
        Branch[] branches=new Branch[n];int[] stops=new int[main.stops.size()];
        int[] lanes={0,-1,1};
        for(int k=0;k<n;k++)branches[k]=new Branch(main,lines.get(k),lanes[k]);
        for(int k=0;k<n;k++)for(Branch b:branches)b.space(stops);
        double min=0,max=0;
        for(Branch b:branches){b.align(stops);for(double c:b.column){min=Math.min(c,min);max=Math.max(c,max);}}
        double dx=1156/Math.max(1,max-min),origin=64-min*dx;
        boolean dense=dx<65;
        int centre=n==2?219:dense?193:191,spacing=dense?71:84;
        int[][] xs=new int[n][],ys=new int[n][];
        int[] up=new int[stops.length],down=new int[stops.length];
        for(int k=0;k<n;k++) {
            Branch b=branches[k];int count=b.column.length;
            xs[k]=new int[count];ys[k]=new int[count];
            for(int j=0;j<count;j++){
                int x=(int)Math.round(origin+b.column[j]*dx),joint=b.joints[j];
                xs[k][j]=reverse?1280-x:x;
                boolean bundled=joint>=0;
                int offset=b.lane*(bundled?11:spacing);
                ys[k][j]=centre+offset;
                if(joint>=0 && bundled){up[joint]=Math.min(up[joint],offset);down[joint]=Math.max(down[joint],offset);}
            }
        }
        for(int k=0;k<n;k++){
            Branch b=branches[k];int[] x=xs[k],y=ys[k];
            for(int pass=0;pass<2;pass++){
                g.setStroke(new BasicStroke(pass==0?9:7,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                color(pass==0?0x9aadc6:b.route.rgb);
                for(int j=1;j<x.length;j++){
                    int span=x[j]-x[j-1],rise=y[j]-y[j-1];
                    int run=(int)Math.copySign(Math.min(Math.abs(span)*.55,Math.abs(rise)),span);
                    int bend=x[j-1]+(span-run)/2;
                    g.drawPolyline(new int[]{x[j-1],bend,bend+run,x[j]},new int[]{y[j-1],y[j-1],y[j],y[j]},4);
                }
            }
        }
        for(int k=n-1;k>=0;k--){
            Branch b=branches[k];
            for(int j=0;j<b.column.length;j++){
                int x=xs[k][j],y=ys[k][j];
                if(k>0 && Math.abs(y-centre)<32)continue;
                int top=y+(k==0?up[j]:0),bottom=y+(k==0?down[j]:0);
                boolean here=k==0&&j==main.current;
                int radius=(int)Math.max(2,Math.min(here?8:5,dx*.29));
                color(blue);g.fillRoundRect(x-radius-2,top-radius-2,2*radius+4,bottom-top+2*radius+4,14,14);
                color(WHITE);g.fillRoundRect(x-radius,top-radius,2*radius,bottom-top+2*radius,10,10);
                if(here){color(RED);g.fillOval(x-radius+2,y-radius+2,2*radius-4,2*radius-4);}
                String s=b.label(j);
                int dir=k==0?(n==2 || top<centre?1:-1):Integer.signum(b.lane);
                int cy=dir<0?top-35:bottom+21;
                if(cy<69)cy=bottom+19;
                int w=(int)Math.max(6,dx*.91),size=19;
                if(dense && !cn(s).isEmpty() && cn(s).codePoints().anyMatch(cp->Character.isIdeographic(cp))){
                    int[] glyphs=cn(s).codePoints().toArray();
                    int cols=Math.min(2,(glyphs.length+5)/6),rows=(glyphs.length+cols-1)/cols;
                    int room=k==0?(dir>0 && n<3?97:50):dir>0?46:54;
                    int step=Math.max(6,Math.min(14,Math.min(w/cols,room/rows)));
                    int start=dir<0?top-10-rows*step:bottom+10;
                    for(int t=0;t<glyphs.length;t++){
                        int cx=x+(2*(t/rows)-cols+1)*(step+4)/2;
                        text(Character.toString(glyphs[t]),cx,start+step*(t%rows)+step/2,step,step,WHITE);
                    }
                }else{
                    text(cn(s),x,cy,w,size,WHITE);
                    text(en(s),x,cy+16,w,12,0xd3e1f0);
                }
            }
        }
        int legend=Math.min(215,940/n);
        for(int k=0;k<n;k++){
            int left=1250-(n-k)*legend;
            box(left,334,51,6,branches[k].route.rgb);text(cn(branches[k].route.name),left+121,336,127,18,WHITE);
        }
        color(WHITE);g.fillOval(25,329,14,14);color(RED);g.fillOval(28,332,8,8);
        text("本站",69,336,51,16,WHITE);
        color(WHITE);g.fillRoundRect(119,324,10,24,10,10);text("换乘站",171,336,72,16,WHITE);
        g.setTransform(before);
    }
    private void map(List<Route> routes,boolean reverse,boolean paper,int width,int height) {
        int fg=paper?NAVY:WHITE;
        box(0,0,width,height,paper?0xf7f7f6:0x16436b);
        int gap=height/Math.max(1,routes.size());
        for(int k=0;k<routes.size();k++) {
            Route line=routes.get(k);
            int maxLinks=0;int[] links=new int[line.stops.size()];
            for(var link:line.changes) if(link.index()>=0 && link.index()<links.length)maxLinks=Math.max(maxLinks,++links[link.index()]);
            int badgeHeight=Math.min(25,(gap/2-10)/Math.max(1,maxLinks));
            int reserve=Math.max(gap/5,19+badgeHeight*maxLinks);
            int y=gap*(k+1)-reserve, badge=Math.min(93,gap-12);
            box(14,y-badge*2/3,badge,badge,line.rgb); text(cn(line.name),14+badge/2,y-badge/6,badge-5,badge/2,WHITE);
            int count=line.stops.size();double dx=(width-190.)/Math.max(1,count-1);
            box(131,y-6,width-190,12,line.rgb);
            for(int n=0;n<count;n++) {
                int index=reverse?count-1-n:n,x=131+(int)Math.round(n*dx);
                boolean here=line.current==index;int r=here?13:8;
                color(here?RED:line.rgb);g.fillOval(x-r-3,y-r-3,2*r+6,2*r+6);
                color(here?0xffe044:WHITE);g.fillOval(x-r,y-r,r*2,r*2);
                int cy=y+17, bw=Math.max(6,(int)Math.min(94,dx*.94));
                for(var link:line.changes) if(link.index()==index) {
                    box(x-bw/2,cy,bw,badgeHeight-1,link.rgb());
                    int rgb=link.rgb(),lum=299*(rgb>>16)+587*(rgb>>8&255)+114*(rgb&255);
                    text(cn(link.name()),x,cy+badgeHeight/2,bw-3,Math.max(1,badgeHeight-3),lum>168000?NAVY:WHITE);
                    cy+=badgeHeight;
                }
                String name=cn(line.stops.get(index));
                int size=Math.max(1,(int)Math.min(Math.min(dx*.92,34),(gap-reserve-26)/Math.max(1,name.length())));
                for(int i=0;i<name.length();i++)text(name.substring(i,i+1),x,y-24-(name.length()-i)*size+size/2,size,size,here?(paper?RED:0xffde59):fg);
            }
        }
    }
    static BufferedImage paint(String kind,List<Route> routes,boolean reverse,int width,int height) {
        var img=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        var art=new BrtSigns(img);Route first=routes.isEmpty()?null:routes.get(0);
        switch(kind) {
            case "map" -> art.network(routes,reverse,width,height);
            case "station","direction" -> art.guide(kind,first,reverse);
            case "destination","next" -> art.fascia(first,kind.equals("next"));
            default -> art.map(routes,reverse,kind.equals("paper"),width,height);
        }
        art.g.dispose();return img;
    }
}
