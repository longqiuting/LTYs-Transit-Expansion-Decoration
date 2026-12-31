package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.xiamen.XiamenLogo;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;

/** Entire sign is drawn in one pass on a cache miss. All copy, including the bus list, is local. */
final class ExitArtwork {
    private static final Font FALLBACK=new Font("SansSerif",Font.PLAIN,12);
    private static final Font HEI=load();
    private static final int WHITE=0xffffff,INK=0x191d24,GREEN=0x437e40;
    private final Graphics2D g;
    private ExitArtwork(Graphics2D g){this.g=g;}
    private static Font load(){
        try(var stream=ExitArtwork.class.getResourceAsStream("/assets/mtrlte/font/lted_heiti.ttf")){
            if(stream!=null)return Font.createFont(Font.TRUETYPE_FONT,stream);
        }catch(IOException|FontFormatException ignored){}
        return FALLBACK;
    }
    private void box(int x,int y,int w,int h,int rgb){g.setColor(new Color(rgb));g.fillRect(x,y,w,h);}
    private void label(String s,int x,int y,int w,int size,int rgb,boolean center){
        if(s.isBlank())return;
        g.setColor(new Color(rgb));
        g.setFont((HEI.canDisplayUpTo(s)<0?HEI:FALLBACK).deriveFont(size>34?Font.BOLD:Font.PLAIN,(float)size));
        var fm=g.getFontMetrics();
        int span=Math.max(1,fm.stringWidth(s));
        var old=g.getTransform();g.translate(x,y);g.scale(Math.min(1,w/(double)span),1);
        g.drawString(s,center?-span/2:0,(fm.getAscent()-fm.getDescent())/2);
        g.setTransform(old);
    }
    static BufferedImage board(ExitData d,boolean notice){
        var image=new BufferedImage(notice?768:448,notice?528:916,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try{
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            var a=new ExitArtwork(g);int navy=0x172145;
            a.box(0,0,768,916,0xfdfdfb);
            if(notice){
                a.box(0,0,768,68,0x33373d);a.box(0,68,768,5,0xee8c39);
                a.label(d.at(0)+"   "+d.at(1),384,34,720,34,WHITE,true);
                for(int i=0;i<4;i++)a.label(d.at(7+i),42,125+91*i,684,42,i==1?0xb22526:INK,false);
                a.logo(266,463,true);
            }else{
                a.logo(15,26,false);
                double angle=switch(d.at(0).strip()){
                    case "←","左","left"->Math.PI;case "↑","上","up"->-Math.PI/2;case "↓","下","down"->Math.PI/2;
                    case "↖","左上"->-Math.PI*.75;case "↗","右上"->-Math.PI*.25;case "↘","右下"->Math.PI*.25;case "↙","左下"->Math.PI*.75;default->0;
                };
                var old=g.getTransform();g.translate(224,248);g.rotate(angle);g.setColor(new Color(navy));
                g.fillPolygon(new int[]{-113,44,-24,19,116,19,-24,44,-113},new int[]{-15,-15,-83,-83,0,83,83,15,15},9);g.setTransform(old);
                boolean change=!d.at(3).isBlank();
                if(change){a.label("换乘",106,433,178,76,navy,true);a.box(205,380,228,112,d.rgb());
                    a.label(d.at(3),265,436,108,94,WHITE,true);a.label("号线",370,416,102,39,WHITE,true);a.label("Line "+d.at(3),370,459,102,27,WHITE,true);}
                a.label(d.at(1),224,change?574:449,404,116,navy,true);
                String text=d.at(2);int y=change?699:575;
                if(text.length()>10 && text.contains("、")){
                    int mid=text.indexOf('、',text.length()/3)+1;
                    a.label(text.substring(0,mid),224,y-16,406,60,navy,true);a.label(text.substring(mid),224,y+54,406,60,navy,true);
                }else a.label(text,224,y,414,61,navy,true);
                for(int j=0;j<2;j++){
                    var path=new java.awt.geom.Path2D.Double();path.moveTo(0,820);path.quadTo(190,j==0?921:900,448,j==0?858:889);path.lineTo(448,916);path.lineTo(0,916);path.closePath();
                    g.setColor(new Color(j==0?0xba2132:navy));g.fill(path);
                }
            }
        }finally{g.dispose();}
        return image;
    }
    private void logo(int x,int y,boolean english){
        XiamenLogo.draw(g,x,y,51,42);
        label(english?"厦门地铁 AMTR":"厦门地铁运营",x+58,y+21,188,30,0x202141,false);
    }
    static BufferedImage paint(ExitData d){
        var image=new BufferedImage(600,1200,BufferedImage.TYPE_INT_ARGB);
        var g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            new ExitArtwork(g).draw(d);
        } finally {g.dispose();}
        return image;
    }
    private void draw(ExitData d){
        int color=d.rgb();
        // Keep light route colours legible without changing the saved swatch.
        int accentText=299*(color>>16)+587*(color>>8&255)+114*(color&255)>157000?INK:WHITE;
        box(0,0,600,1200,0x0c0e14);box(0,0,600,176,0x1c1f25);
        label(d.at(0),74,81,120,108,WHITE,true);
        if(!d.at(0).isBlank()){label("出口",187,62,95,47,WHITE,true);label("Exit",187,117,94,33,WHITE,true);}
        label(d.at(1),254,65,324,44,WHITE,false);label(d.at(2),254,117,324,27,WHITE,false);
        box(40,230,373,925,0xf5f6fc);box(40,230,373,96,0x525969);box(40,324,373,5,color);
        g.setColor(new Color(0xf8d54c));g.fillRoundRect(57,244,62,64,10,10);
        label("i",88,274,50,52,INK,true);label("出口资讯",134,257,213,28,WHITE,false);
        label("Information",134,297,214,23,WHITE,false);
        if(!d.at(0).isBlank())box(57,336,49,50,color);label(d.at(0),81,359,45,33,accentText,true);
        for(int i=0;i<8;i++){
            if(d.at(i+7).isBlank())continue;
            int y=330+52*i;
            String[] parts=d.at(i+7).split("\\|",2);
            label(parts[0].strip(),117,y+14,287,22,INK,false);
            if(parts.length>1)label(parts[1].strip(),117,y+37,287,15,INK,false);
            box(117,y+50,291,1,0x8c939f);
        }
        boolean buses=!d.at(5).isBlank() || !d.at(6).isBlank();
        if(buses){
        box(40,745,373,4,color);
        g.setColor(new Color(GREEN));g.fillRoundRect(56,764,46,46,7,7);
        box(60,776,38,21,WHITE);for(int i=0;i<4;i++)box(62+i*9,778,7,10,GREEN);
        g.setColor(Color.WHITE);for(int x:new int[]{65,86})g.fillOval(x,795,8,8);
        label("公共交通",79,824,64,14,INK,true);label("Bus",79,843,55,13,INK,true);
        label(d.at(5),119,771,286,21,INK,false);
        String[] route=ExitData.buses(d.at(6));
        int x=119,y=796;
        for(String bus:route){
            int w=Math.max(29,Math.min(67,bus.length()*8+5));
            if(x+w>409){x=119;y+=32;}
            box(x,y,w,29,0x589647);label(bus,x+w/2,y+14,w-2,15,WHITE,true);x+=w+2;
        }
        }
        label("欢迎乘坐厦门地铁",66,1101,304,25,INK,false);box(40,1120,373,1,INK);
        if(buses)label("备注：以上公交信息仅供参考，请以公交站点的实际发布为准。",46,1137,357,13,INK,false);
        g.setPaint(new GradientPaint(453,230,new Color(color).darker(),560,1155,new Color(color).brighter()));
        g.fillRect(453,230,107,925);
        g.setColor(new Color(255,255,255,33));
        for(int i=0;i<14;i++){
            int a=471+i*37%69,b=696+i*20;
            for(int j=0;j<4;j++){
                g.fillPolygon(new int[]{a+1,a+3,a+15},new int[]{b+1,b+16,b+10},3);
                g.rotate(Math.PI/2,a,b);
            }
        }
        if(!d.at(3).isBlank()){
        g.setStroke(new BasicStroke(3));g.setColor(new Color(accentText));g.drawRoundRect(466,330,81,260,12,12);
        label(d.at(3),506,405,74,103,accentText,true);label("号线",506,501,75,38,accentText,true);
        label("Line "+d.at(3),506,557,74,23,accentText,true);
        }
        XiamenLogo.draw(g,479,1030,54,43);
        label("厦门地铁",506,1091,82,18,accentText,true);label("AMTR",506,1115,66,16,accentText,true);
    }
}
