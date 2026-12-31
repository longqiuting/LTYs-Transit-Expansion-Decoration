package dev.js.mtrheadlight.xiamen;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;

/** Camera-independent lettering. The bundled brush face is distributed with its SIL OFL 1.1 notice. */
final class StationArtwork {
    private static final int INK=0x191e22,PAST=0x77818a,WHITE=0xffffff,HERE=0xb7282a;
    private static final Font HEI=BrtSigns.HEI;
    private static final Font LATIN=new Font("Arial",Font.PLAIN,36);
    private static class Lettering {
        static final Font BRUSH=load();
        private static Font load(){
            try(var in=StationArtwork.class.getResourceAsStream("/assets/mtrlte/font/mashanzheng_regular.ttf")){
                if(in!=null)return Font.createFont(Font.TRUETYPE_FONT,in);
            }catch(java.io.IOException|FontFormatException ignored){}
            return HEI;
        }
    }
    private static String cn(String s){int k=s.indexOf('|');return (k<0?s:s.substring(0,k)).trim();}
    private static String en(String s){int k=s.indexOf('|');return k<0?"":cn(s.substring(k+1));}
    private static Graphics2D graphics(BufferedImage img){
        var g=img.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);return g;
    }
    private static void ink(Graphics2D g,int rgb){g.setColor(new Color(rgb));}
    private static void fit(Graphics2D g,String s,Font font,double x,double y,double w,double h,int rgb,boolean center){
        if(s.isBlank())return;
        var text=new java.text.AttributedString(s);
        text.addAttribute(java.awt.font.TextAttribute.FONT,font.deriveFont(100f));
        for(int i=0;i<s.length();){
            int cp=s.codePointAt(i),next=i+Character.charCount(cp);
            if(!font.canDisplay(cp))text.addAttribute(java.awt.font.TextAttribute.FONT,
                    (HEI.canDisplay(cp)?HEI:new Font(Font.SANS_SERIF,Font.PLAIN,100)).deriveFont(100f),i,next);
            i=next;
        }
        var outline=new java.awt.font.TextLayout(text.getIterator(),g.getFontRenderContext()).getOutline(null);
        var b=outline.getBounds2D();
        double scale=Math.min(w/Math.max(1,b.getWidth()),h/Math.max(1,b.getHeight()));
        var tr=g.getTransform();g.translate(x+(center?(w-b.getWidth()*scale)*.5:0),y+(h-b.getHeight()*scale)*.5);
        g.scale(scale,scale);g.translate(-b.getX(),-b.getY());ink(g,rgb);g.fill(outline);
        if(font!=HEI && font.getPSName().equals("MaShanZheng-Regular")){
            var old=g.getStroke();g.setStroke(new BasicStroke(2.4f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(outline);g.setStroke(old);
        }
        g.setTransform(tr);
    }
    static BufferedImage name(String station,int cols,int rows){return name(station,cols,rows,0x101319,0);}
    static BufferedImage name(String station,int cols,int rows,int rgb,int mode){
        int size=Math.max(1,Math.min(512,1536/Math.max(cols,rows))),w=cols*size,h=rows*size;
        var img=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);var g=graphics(img);
        String main=cn(station),latin=en(station);if(main.isBlank()){main="车站";if(latin.isBlank())latin="Station";}
        if(mode==1)latin="";
        if(mode==2){
            if(latin.isBlank() && main.codePoints().allMatch(c->c<128))latin=main;
            if(cols==1 && rows>1){g.rotate(Math.PI/2);fit(g,latin,LATIN,h*.05,-w*.89,h*.90,w*.78,rgb,true);}
            else fit(g,latin,LATIN,w*.05,h*.11,w*.90,h*.78,rgb,true);
            g.dispose();return img;
        }
        int n=main.codePointCount(0,main.length());
        // Only a single column reads top-to-bottom. A taller rectangle still reads across.
        if(cols==1 && rows>1){
            double ch=Math.min(h*.92/n,w*(latin.isBlank()?.94:.69));
            double caption=latin.isBlank()?0:ch*.27;
            double left=(w-ch-caption*1.38)*.5,top=(h-ch*n)*.5;
            for(int i=0,j=0;i<main.length();j++){
                int cp=main.codePointAt(i);i+=Character.charCount(cp);
                fit(g,Character.toString(cp),Lettering.BRUSH,left+caption*1.38,top+j*ch,ch,ch*.94,rgb,true);
            }
            if(!latin.isBlank()){
                // Rotating clockwise puts the tops of the Latin glyphs toward the Chinese column.
                g.rotate(Math.PI/2);
                fit(g,latin,LATIN,top,-left-caption,ch*n,caption,rgb,true);
            }
        }else{
            double span=latin.isBlank()?1:1.53;
            double ch=Math.min(h*.89/span,w*.87/n),top=(h-ch*span)*.5;
            fit(g,main,Lettering.BRUSH,w*.04,top,w*.92,ch,rgb,true);
            fit(g,latin,LATIN,w*.08,top+ch*1.15,w*.84,ch*.32,rgb,true);
        }
        g.dispose();return img;
    }
    static BufferedImage transfer(String route,int rgb,int direction){
        var image=new BufferedImage(512,512,BufferedImage.TYPE_INT_ARGB);var g=graphics(image);
        var path=new Path2D.Double();
        path.moveTo(229,26);path.quadTo(256,4,283,26);path.lineTo(477,177);
        path.curveTo(498,194,491,217,461,217);path.lineTo(407,217);
        path.lineTo(407,461);path.quadTo(407,493,375,493);path.lineTo(137,493);
        path.quadTo(105,493,105,461);path.lineTo(105,217);path.lineTo(51,217);
        path.curveTo(21,217,14,194,35,177);path.closePath();
        g.translate(256,256);g.rotate(direction*Math.PI/4);if((direction&1)!=0)g.scale(.86,.86);g.translate(-256,-256);
        int fg=((rgb>>16)*3+((rgb>>8)&255)*6+(rgb&255))>2020?INK:WHITE;
        ink(g,fg);g.setStroke(new BasicStroke(22,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(path);
        ink(g,rgb);g.fill(path);ink(g,fg);g.setStroke(new BasicStroke(3));g.drawRoundRect(127,284,258,126,21,21);
        fit(g,"换乘",HEI,120,102,272,86,fg,true);fit(g,"Transfer",LATIN.deriveFont(Font.BOLD),133,203,246,48,fg,true);
        String main=cn(route),sub=en(route);
        if(main.matches("[0-9]+号线") && sub.isBlank())sub="Line "+main.substring(0,main.length()-2);
        fit(g,main,HEI,138,298,236,sub.isBlank()?98:54,fg,true);fit(g,sub,LATIN,138,362,236,34,fg,true);
        g.dispose();return image;
    }
    private static void badge(Graphics2D g,String line,int rgb,double x,double y,double w,double h){
        ink(g,rgb);g.fill(new RoundRectangle2D.Double(x,y,w,h,h*.18,h*.18));
        int text=(((rgb>>16)&255)*3+((rgb>>8)&255)*6+(rgb&255))>1750?INK:WHITE;
        String label=cn(line),sub=en(line);
        if(sub.isBlank() && label.matches("[0-9]+号线"))sub="Line "+label.substring(0,label.length()-2);
        if(h>=30 && (label.equals("1号线") || label.equals("1") || label.equalsIgnoreCase("Line 1"))){
            ink(g,text);g.setStroke(new BasicStroke(.9f));
            for(int s:new int[]{-1,1}){
                var roof=new Path2D.Double();roof.moveTo(x+23,y+7);roof.quadTo(x+23+s*3,y+21,x+23+s*19,y+23);
                g.draw(roof);g.draw(new Line2D.Double(x+23+s*14,y+23,x+23+s*14,y+29));
                g.draw(new Line2D.Double(x+23+s*5,y+23,x+23+s*5,y+29));
            }
            for(int i=0;i<3;i++)g.draw(new Line2D.Double(x+6,y+23+i*3,x+40,y+23+i*3));
            x+=41;w-=41;label="1号线";sub="Line 1";
        }
        if(label.equalsIgnoreCase("BRT") && h>5){
            ink(g,text);g.setStroke(new BasicStroke((float)(h*.045)));
            g.draw(new RoundRectangle2D.Double(x+w*.22,y+h*.13,w*.56,h*.35,h*.09,h*.09));
            g.draw(new Line2D.Double(x+w*.23,y+h*.34,x+w*.77,y+h*.34));
            fit(g,"BRT",LATIN.deriveFont(Font.BOLD),x+w*.09,y+h*.59,w*.82,h*.3,text,true);return;
        }
        boolean dual=!sub.isBlank();
        fit(g,label,HEI,x+w*.06,y+h*.13,w*.88,h*(dual?.4:.74),text,true);
        if(dual)fit(g,sub,LATIN,x+w*.06,y+h*.63,w*.88,h*.24,text,true);
    }
    private static void node(Graphics2D g,double x,double y,double radius,int color,Integer other){
        if(other==null){
            var circle=new Ellipse2D.Double(x-radius,y-radius,2*radius,2*radius);
            ink(g,0xfbfaf8);g.fill(circle);ink(g,color);
            g.setStroke(new BasicStroke((float)(radius*.34)));g.draw(circle);return;
        }
        // Rotate the fascia symbol so the transfer colour meets the badge on the left.
        // Draw at a fixed local size to preserve the tips on small legend symbols.
        var ring=(Graphics2D)g.create();
        try{
            ring.translate(x,y);ring.rotate(Math.PI/2);
            ring.scale(radius*1.29/50,radius*1.29/50);
            XiamenStripPainter.drawSwapRing(ring,0,0,color,other,100);
        }finally{ring.dispose();}
    }
    private static void header(Graphics2D g,String end,boolean empty,int rgb){
        ink(g,INK);g.fillRect(0,0,432,146);ink(g,rgb);g.fillRect(0,146,432,6);
        fit(g,cn(end)+(empty?"":"方向"),HEI,19,46,220,43,WHITE,true);
        fit(g,(!empty&&!en(end).isBlank()?"To ":"")+en(end),LATIN.deriveFont(Font.BOLD),22,98,215,17,WHITE,true);
        ink(g,WHITE);g.setStroke(new BasicStroke(3));g.drawRect(251,46,65,65);
        Path2D car=new Path2D.Double();
        car.moveTo(263,94);car.lineTo(264,65);car.curveTo(264,51,303,51,303,65);
        car.lineTo(304,94);car.quadTo(304,97,301,97);car.lineTo(266,97);car.quadTo(263,97,263,94);
        g.draw(car);g.drawLine(264,84,303,84);
        for(int i=0;i<2;i++){
            var tx=g.getTransform();if(i==1){g.translate(567,0);g.scale(-1,1);}
            g.fillPolygon(new int[]{269,281,281,268},new int[]{65,63,80,80},4);
            g.fillOval(269,87,6,6);g.drawLine(273,97,268,104);g.setTransform(tx);
        }
        g.fillPolygon(new int[]{330,390,360,376,411,376,360,390,330},new int[]{72,72,43,43,78,113,113,84,84},9);
    }
    private static void legend(Graphics2D g,int rgb){
        ink(g,WHITE);g.fillRoundRect(347,944,66,82,10,10);ink(g,rgb);g.setStroke(new BasicStroke(1));g.drawRoundRect(350,947,60,76,9,9);
        fit(g,"图例",HEI,356,953,40,7,INK,false);
        for(int i=0;i<3;i++){
            int y=974+i*18;node(g,362,y,4.4,i==1?PAST:rgb,i==2?Integer.valueOf(rgb):null);
            fit(g,List.of("途经站点","已过站点","换乘站").get(i),HEI,371,y-4,34,8,INK,false);
        }
    }
    static BufferedImage map(FuzhouService.Line line){
        int count=line.stops().size();var img=new BufferedImage(850,2048,BufferedImage.TYPE_INT_ARGB);var g=graphics(img);g.scale(850./432,2048./1040);
        ink(g,0xfafcfc);g.fillRoundRect(0,0,432,1040,30,30);
        g.setClip(new RoundRectangle2D.Double(12,12,408,1016,21,21));
        ink(g,0xe3ecf2);g.fillRect(0,0,432,1040);int rgb=count==0?PAST:line.rgb()&0xffffff;
        header(g,count==0?"线路图|Route Map":line.stops().get(count-1),count==0,rgb);
        if(count==0){
            fit(g,"请用刷子选择线路和车站",HEI,28,532,376,27,INK,true);
            fit(g,"Use the brush to select a route and station",LATIN,32,574,368,15,PAST,true);
            g.dispose();return img;
        }
        var transfers=new LinkedHashMap<Integer,LinkedHashMap<Integer,String>>();
        for(var link:line.changes())transfers.computeIfAbsent(link.index(),i->new LinkedHashMap<>()).putIfAbsent(link.rgb(),link.name());
        boolean busy=transfers.containsKey(count-1) || line.current()==count-1;
        badge(g,line.name(),rgb,busy?22:64,166,86,38);
        double step=826./Math.max(1,count-1),x=212,base=count==1?581:1005;
        double radius=Math.min(7.3,step*.21),h=Math.min(29,step*.83);
        for(int i=0;i<count-1;i++){
            ink(g,i<line.current()?PAST:rgb);
            double top=base-(i+1)*step;
            if(i==count-2){
                // Reserve the outer rim of both station markers, including transfer rings.
                // End the shaft at the triangle's base so it cannot flatten the tip.
                double rim=radius*1.29, space=step-2*rim;
                double size=Math.min(9,space*.69);
                // Meet the outer edge with a subpixel overlap to avoid a pale seam.
                double outer=transfers.containsKey(count-1)?rim:radius*1.17;
                double tip=top+outer-Math.min(.42,radius*.18);
                top=tip+size;
                var head=new Path2D.Double();
                head.moveTo(x,tip);head.lineTo(x-size,top);head.lineTo(x+size,top);head.closePath();
                g.fill(head);
                top-=Math.min(.5,size*.1);
            }
            g.fill(new Rectangle2D.Double(x-radius*.49,top,radius*.98,base-i*step-top+.25));
        }
        for(int i=0;i<count;i++){
            double y=base-step*i;boolean past=i<line.current(),here=i==line.current();int color=past?PAST:rgb,text=here?HERE:past?0x626c75:INK;
            String station=line.stops().get(i);double width=y>930?108:178;
            fit(g,cn(station),HEI,233,y-h*.46,width,h*.51,text,false);
            fit(g,en(station),LATIN,233,y+h*.12,width,h*.31,text,false);
            var changes=transfers.get(i);Integer change=null;
            if(changes!=null){
                double w=Math.max(1.1,Math.min(32,(y<222?70.:146.)/changes.size())),bh=h*.58;int k=0;
                for(var entry:changes.entrySet()){
                    boolean brt=entry.getValue().toUpperCase(java.util.Locale.ROOT).contains("BRT");
                    int shade=past?PAST:entry.getKey();if(!brt && change==null)change=shade;
                    if(brt && (changes.size()==1 || (step>32 && changes.size()==2 && !here && i>0))){
                        boolean alone=changes.size()==1;
                        badge(g,"BRT",shade,alone?x-radius-bh-5:x-25-w,y+(alone?-bh*.5:bh*.55),bh,bh);
                    }else if(k*w<156)badge(g,entry.getValue(),shade,x-25-(++k)*w,y-bh*.5,w-1,bh);
                }
                if(change!=null){ink(g,change);g.setStroke(new BasicStroke((float)(radius*.65),BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(new Line2D.Double(x-20,y,x-radius,y));}
            }
            if(changes!=null && change==null)change=past?PAST:changes.keySet().iterator().next();
            node(g,x,y,radius,here && change!=null?XiamenStripPainter.CURRENT_FILL:color,change);
            if(here){
                double dy=y>974?-29:29,cy=y+dy;double cx=149;
                ink(g,HERE);var arrow=new Path2D.Double();arrow.moveTo(cx+12,cy-12);arrow.lineTo(x-8,y+dy*.25);arrow.lineTo(cx+12,cy+12);arrow.closePath();g.fill(arrow);
                g.fill(new Ellipse2D.Double(cx-28,cy-16,56,32));
                fit(g,"您在此",HEI,cx-21,cy-9,42,11,WHITE,true);fit(g,"You are here",LATIN,cx-21,cy+4,42,5.5,WHITE,true);
            }
        }
        legend(g,rgb);g.dispose();return img;
    }
}
