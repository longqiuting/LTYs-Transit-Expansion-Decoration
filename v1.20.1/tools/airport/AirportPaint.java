import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Run with the assets/mtrlte directory as argument. Pixel rectangles match gate.cjs. */
class AirportPaint {
    static final BufferedImage img = new BufferedImage(1024,1024,2);
    static final Graphics2D g=img.createGraphics();
    static void ink(int c){g.setColor(new Color(c));}
    static void box(int x,int y,int w,int h,int radius,int c){ink(c);g.fillRoundRect(x,y,w,h,radius,radius);}
    static void text(String t,int x,int y,int size,int c){ink(c);g.setFont(new Font("Microsoft YaHei",1,size));g.drawString(t,x-g.getFontMetrics().stringWidth(t)/2,y);}
    static void grad(int x,int y,int w,int h,int a,int b){g.setPaint(new GradientPaint(x,y,new Color(a),x+w,y+h,new Color(b)));g.fillRect(x,y,w,h);}
    public static void main(String[] args)throws Exception{
        g.scale(4,4);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        // Service panel, screws, infrared receivers and recessed handle.
        grad(0,0,104,144,0xfffefa,0xcdd8e0);box(15,20,94,116,4,0x929fa8);grad(16,21,89,114,0xf6f8f8,0xd7e5f1);
        box(14,11,91,3,3,0x0a1422);box(26,125,77,3,3,0x172131);box(6,43,8,15,2,0xadbac4);box(7,44,6,13,1,0x101720);
        for(int x:new int[]{24,87})for(int y:new int[]{26,117}){ink(0xaab8bf);g.fillOval(x-2,y-2,4,4);ink(0x445667);g.fillOval(x-1,y-1,2,2);}
        grad(108,0,27,144,0xfffef8,0xd4dce3);grad(137,0,10,16,0x101821,0x202b36);grad(148,0,12,16,0xfdfdfd,0xe6ebe9);
        grad(137,19,23,65,0x8c9ba9,0xeaf4fb);grad(137,86,23,56,0x88defb,0xe5faff);
        // Portrait terminal and document presentation pictogram.
        grad(162,0,92,180,0x080b15,0x101629);grad(169,46,78,115,0x061533,0x0b4482);
        text("身份信息核验",208,56,9,0xedfcff);text("ID VERIFICATION",208,64,5,0x8acaff);
        for(int i=0;i<3;i++){ink(0x2063a0);g.drawOval(176+i*4,68+i*4,64-i*8,64-i*8);}
        box(197,75,23,39,5,0x71ddff);box(199,77,19,22,3,0x123963);ink(0x4fb6fd);g.fillOval(205,80,7,7);g.fillRoundRect(202,88,13,8,4,4);
        g.rotate(-.45,203,113);box(187,104,31,19,3,0xf0fafc);box(190,107,9,12,2,0x69bbf3);box(201,109,14,2,1,0x3a6994);box(201,114,11,2,1,0x3a6994);g.rotate(.45,203,113);
        text("请出示有效证件",208,143,9,0xffffff);text("Please present your ID",208,153,6,0xb5e3ff);
        for(int i=0;i<3;i++){
            int x=i*48,c=new int[]{0xffa53c,0x21ff98,0xff3036}[i];box(x,147,46,9,8,0x111621);box(x+1,148,44,7,7,c);
            box(x,160,46,46,5,0x0a101c);ink(i==2?c:0x37ff9a);g.setStroke(new BasicStroke(5,1,1));
            if(i==2){g.drawLine(x+10,170,x+36,196);g.drawLine(x+36,170,x+10,196);}else{g.drawLine(x+23,198,x+23,168);g.drawLine(x+9,182,x+23,168);g.drawLine(x+37,182,x+23,168);}
        }
        g.setComposite(AlphaComposite.Clear);g.fillRect(146,146,51,51);g.setComposite(AlphaComposite.SrcOver);
        ink(0x0a2a66);g.fillOval(147,147,48,48);text("Z-01",171,176,17,0xffffff);
        box(200,185,50,48,6,0x121827);ink(0x44566e);g.fillOval(205,189,40,40);ink(0x070e1c);g.fillOval(210,194,30,30);ink(0x4494cf);g.fillOval(217,199,10,9);
        box(0,210,68,44,3,0x101622);box(5,215,58,34,4,0x95a6bc);box(7,217,54,30,3,0x1c2b3e);text("证件感应区",34,236,9,0xf8ffff);
        ink(0xffda59);g.fillOval(79,208,47,47);ink(0x182f55);for(int x:new int[]{95,110}){g.fillOval(x-5,221,10,17);g.fillOval(x-4,238,8,6);for(int i=-2;i<=2;i++)g.fillOval(x+2*i-1,217+Math.abs(i),2,3);}
        grad(135,210,56,43,0x00aacf,0x5ee9fa);box(199,235,56,20,6,0x0c1626);box(203,242,48,6,3,0xffae37);
        g.dispose();
        BufferedImage out=new BufferedImage(256,256,2);var paint=out.createGraphics();paint.drawImage(img.getScaledInstance(256,256,Image.SCALE_AREA_AVERAGING),0,0,null);paint.dispose();
        ImageIO.write(out,"png",new File(args[0],"textures/block/xiangan_gate.png"));
        // Paired gold strokes on the glass. The portions over moving panes travel with them.
        BufferedImage foil=new BufferedImage(1024,512,2);
        Graphics2D pen=foil.createGraphics();pen.scale(4,4);
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setPaint(new GradientPaint(0,10,new Color(0xc28b36),55,83,new Color(0xf2d491),true));
        Path2D wing=new Path2D.Double();
        wing.moveTo(4,27);wing.curveTo(62,66,119,75,184,46);wing.lineTo(157,39);wing.lineTo(205,36);
        wing.curveTo(230,24,243,20,252,22);wing.quadTo(238,32,222,51);wing.lineTo(235,48);
        wing.quadTo(209,81,176,99);wing.lineTo(196,66);wing.curveTo(122,94,55,78,4,27);wing.closePath();
        wing.moveTo(14,49);wing.quadTo(81,92,145,82);wing.quadTo(78,110,14,49);wing.closePath();
        wing.moveTo(49,84);wing.quadTo(87,102,125,97);wing.quadTo(86,112,49,84);wing.closePath();
        pen.fill(wing);pen.dispose();
        var stamp=new BufferedImage(256,128,2);var q=stamp.createGraphics();
        q.drawImage(foil.getScaledInstance(256,128,Image.SCALE_AREA_AVERAGING),0,0,null);q.dispose();
        ImageIO.write(stamp,"png",new File(args[0],"textures/block/xiangan_gold.png"));
    }
}
