package dev.js.mtrheadlight.xiamen.pids;

import java.awt.*;
import java.awt.image.BufferedImage;


public final class ShenzhenDoorSigns {
    private ShenzhenDoorSigns() {}
    public static BufferedImage lcd(FuzhouSigns brush,int mode) {
        var b=new BufferedImage(512,112,BufferedImage.TYPE_INT_ARGB);
        var g=brush.start(b,512,112);
        g.setColor(new Color(0x777b7f));g.fillRect(0,0,512,112);
        g.setColor(new Color(0xc5c6c9));g.fillRect(3,3,506,106);
        g.setColor(new Color(0x9397a0));g.fillRect(13,12,486,89);
        g.setPaint(new GradientPaint(0,14,new Color(0xe6edff),0,99,new Color(0xfbffff)));
        g.fillRect(15,14,482,85);
        var ink=new Color(0x29545a);
        if(mode==1){
            g.setColor(ink);g.setStroke(new BasicStroke(4));
            g.drawOval(37,31,50,50);
            g.fillOval(58,39,8,8);g.fillRoundRect(59,51,6,21,3,3);
        }
        String message=switch(mode) {
            case 1 -> "小心间隙 谨防踏空";
            case 2 -> "关门中 请勿抢上抢下";
            default -> "请在门两侧排队候车";
        };
        brush.text(g,message,mode==1?292:256,56,mode==1?361:432,43,ink);
        g.dispose();
        return b;
    }
}
