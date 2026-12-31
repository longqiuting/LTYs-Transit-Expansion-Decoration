import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Rectified end placard and tank label, plus clean artwork for the cutout and the wire mesh. */
class ServiceArt extends ConcourseArt {
    static Font font;
    static Graphics2D g;
    static void text(String s,int x,int y,int pt){
        g.setFont(font.deriveFont((float)pt));g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);
    }
    static void patch(int x,int y,int w,int h,double... corners){
        rectify(x,y,w,h,corners);
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)atlas.setRGB(i,j,atlas.getRGB(i,j)|0xff000000);
    }
    public static void main(String[] a)throws Exception{
        source=Path.of(a[0]);out=Path.of(a[1]);font=Font.createFont(Font.TRUETYPE_FONT,out.resolve("../../font/lted_heiti.ttf").toFile());
        atlas=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_ARGB);g=atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        for(int j=0;j<128;j++)for(int i=0;i<256;i++){
            int c=(int)(176+18*Math.cos(i*.031)+3*Math.sin(127*j));atlas.setRGB(i,j,0xff000000|c<<16|(c+5)<<8|c+10);
        }
        int[] colors={0xf2f3f2,0xe02e21,0x151820,0x41474f,0x215885,0xe4ee41,0x31865c,0x579b74,0xc9d5e1,0x252a31,0x737881,0x9b1027};
        for(int i=0;i<colors.length;i++){g.setColor(new Color(colors[i]));g.fillRect(256+64*i,0,64,128);}
        for(int i=0;i<2;i++){
            int x=256*i;g.setColor(new Color(i==0?0x489661:0xeaa02f));g.fillRect(x,128,256,256);g.setColor(Color.WHITE);
            text(i==0?"交运":"提取",x+166,258,66);text(i==0?"Freight Check in":"Freight Claim",x+166,303,21);
            g.setStroke(new BasicStroke(5));g.drawRect(x+28,196,50,114);g.drawLine(x+69,201,x+69,306);
            g.fillRect(x+39,235,17,24);g.drawLine(x+12,273,x+54,273);int tip=x+(i==0?54:12),tail=tip+(i==0?-12:12);
            g.drawLine(tip,273,tail,263);g.drawLine(tip,273,tail,283);
        }
        open(141246);patch(512,128,512,240,265,777,605,789,593,926,286,916);
        // Original, flat artwork. Leave the cylinder curvature entirely to the mesh.
        g.translate(512,384);g.setColor(new Color(0xfffdf1));g.fillRect(0,0,256,224);
        g.setColor(new Color(0xfbc744));g.fillRect(0,0,256,78);
        g.setColor(new Color(0x113b31));text("推车式",128,25,20);text("水基型灭火器",128,64,33);
        g.fillRect(0,78,256,27);g.setColor(Color.WHITE);text("WATER  EXTINGUISHER",128,98,16);
        g.setColor(new Color(0xe1402b));g.fillOval(56,115,65,65);
        g.setColor(Color.WHITE);g.fillPolygon(new int[]{86,75,73,87,86,100,106,104,95,86},new int[]{172,164,149,132,122,138,150,163,171,172},10);
        g.setColor(new Color(0x226850));g.fillOval(135,115,65,65);
        g.setColor(Color.WHITE);g.fillOval(155,142,25,26);g.fillPolygon(new int[]{155,167,180},new int[]{152,124,152},3);
        g.setColor(new Color(0x15583d));g.fillRect(0,189,256,35);g.setColor(Color.WHITE);text("消 防 设 施",128,215,21);g.translate(-512,-384);
        g.setStroke(new BasicStroke(3));g.setColor(new Color(0xb8c3ce));
        for(int i=0;i<=32;i++)g.drawLine(i*16,384,i*16,640);
        for(int i=0;i<=16;i++)g.drawLine(0,384+i*16,510,384+i*16);
        g.setColor(new Color(0xf9fafa));g.fillOval(815,742,160,160);g.setStroke(new BasicStroke(11));g.setColor(new Color(0x168048));g.drawArc(828,755,134,134,40,100);g.setColor(new Color(0xda2020));g.drawLine(895,822,902,769);
        g.dispose();ImageIO.write(atlas,"png",out.resolve("xm_service.png").toFile());
        var pal=new BufferedImage(32,32,1);g=pal.createGraphics();g.setColor(new Color(0x41474f));g.fillRect(0,0,32,32);g.dispose();
        ImageIO.write(pal,"png",out.resolve("xm_hanging.png").toFile());
        var arrow=new BufferedImage(512,512,2);g=arrow.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        var path=new Path2D.Double();
        path.moveTo(229,26);path.quadTo(256,4,283,26);path.lineTo(477,177);
        path.curveTo(498,194,491,217,461,217);path.lineTo(407,217);
        path.lineTo(407,461);path.quadTo(407,493,375,493);path.lineTo(137,493);
        path.quadTo(105,493,105,461);path.lineTo(105,217);path.lineTo(51,217);
        path.curveTo(21,217,14,194,35,177);path.closePath();
        g.setColor(Color.WHITE);g.setStroke(new BasicStroke(22,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.draw(path);
        g.setColor(new Color(0xe37539));g.fill(path);
        g.setColor(Color.WHITE);g.setStroke(new BasicStroke(3));g.drawRoundRect(127,284,258,126,21,21);
        text("换乘",256,184,87);text("Transfer",256,238,50);text("1",188,389,116);text("号线",302,344,53);text("Line 1",302,388,36);
        g.dispose();ImageIO.write(arrow,"png",out.resolve("xm_transfer.png").toFile());
        var blade=new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB);g=blade.createGraphics();
        g.setPaint(new GradientPaint(0,0,new Color(0xcc3540),0,128,new Color(0x912124)));g.fillRect(0,0,128,128);
        g.dispose();ImageIO.write(blade,"png",out.resolve("xm_wing.png").toFile());
    }
}
