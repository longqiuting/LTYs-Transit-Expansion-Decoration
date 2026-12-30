import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** From project root: java tools/brt/Artwork.java <directory containing the IMG_20260804 photos>. */
class Artwork {
    static Path input;
    static BufferedImage sheet,photo;
    static Graphics2D g;
    static final int WHITE=0xffffff,YELLOW=0xffcd2a,BLACK=0x1d242a;
    static void rect(int x,int y,int w,int h,int rgb){g.setColor(new Color(rgb));g.fillRect(x,y,w,h);}
    static void text(String s,int x,int y,int w,int size,int color){
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,size));var fm=g.getFontMetrics();int width=fm.stringWidth(s);
        var old=g.getTransform();g.translate(x,y);g.scale(Math.min(1,w/(double)width),1);g.setColor(new Color(color));g.drawString(s,-width/2,(fm.getAscent()-fm.getDescent())/2);g.setTransform(old);
    }
    static void start(){
        sheet=new BufferedImage(1024,1024,2);g=sheet.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        var rand=new java.util.Random(68);
        for(int y=0;y<128;y++){
            double grain=rand.nextGaussian()*5;
            for(int x=0;x<256;x++){
                int v=(int)(176+26*Math.cos(.037*x)+9*Math.sin(x*.078)+grain+rand.nextGaussian()*2);
                sheet.setRGB(x,y,new Color(v-6,v,v+4).getRGB());
            }
        }
        int[] colors={0x181e23,0x495460,0xf4f6f6,0xd7eefa,0xebb121,0xf66b10,0x16e078,0xc41636,0x96bdce,0x165888,0x91142f,0xf5f1d8,0x62686e,0xc4cccf,0xcedfe3,0x112854};
        for(int i=0;i<16;i++)rect(i%8*32,128+i/8*64,32,64,colors[i]);
    }
    static BufferedImage resize(BufferedImage pic,int w,int h){
        var out=new BufferedImage(w,h,2);var d=out.createGraphics();d.drawImage(pic.getScaledInstance(w,h,Image.SCALE_AREA_AVERAGING),0,0,null);d.dispose();return out;
    }
    static void save(String name)throws Exception {
        g.dispose();
        var file=Path.of("src/main/resources/assets/mtrlte/textures/block/brt_"+name+".png");
        Files.createDirectories(file.getParent());ImageIO.write(sheet,"png",file.toFile());
    }
    static void load(int n,int x,int y,int w,int h,int tw,int th)throws Exception {
        var src=ImageIO.read(input.resolve("IMG_20260804_"+n+".jpg").toFile());
        photo=resize(src.getSubimage(x,y,w,h),tw,th);
    }
    // Project the four corners of a photographed plane onto a rectangular UV island.
    static void patch(int x,int y,int w,int h,int... p) {
        double a=p[2]-p[4],b=p[6]-p[4],c=p[3]-p[5],d=p[7]-p[5],e=p[0]-p[2]+p[4]-p[6],f=p[1]-p[3]+p[5]-p[7];
        double i=(e*d-b*f)/(a*d-b*c),j=(a*f-c*e)/(a*d-b*c);
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){
            double u=(xx+.5)/w,v=(yy+.5)/h,t=1+i*u+j*v;
            int px=(int)((p[0]*(1-u-v)+p[2]*(1+i)*u+p[6]*(1+j)*v)/t);
            int py=(int)((p[1]*(1-u-v)+p[3]*(1+i)*u+p[7]*(1+j)*v)/t);
            sheet.setRGB(x+xx,y+yy,photo.getRGB(px,py));
        }
    }
    static void warning(int y,boolean left,boolean high){
        boolean gap=left!=high;int h=116;rect(0,y,768,h,0x444449);boolean start=high?left:!left;
        int ax=start?0:656,cx=start?178:590;
        rect(ax,y,112,h,YELLOW);int d=left?-1:1;if(!high)d=-d;
        g.setColor(new Color(BLACK));int k=ax+56;
        g.fillPolygon(new int[]{k-33*d,k-4*d,k+38*d,k-4*d,k-33*d,k+8*d},new int[]{y+17,y+17,y+58,y+99,y+99,y+58},6);
        g.setColor(new Color(YELLOW));g.fillPolygon(new int[]{cx,cx-55,cx+55},new int[]{y+6,y+106,y+106},3);
        g.setColor(Color.BLACK);g.setStroke(new BasicStroke(4));g.drawPolygon(new int[]{cx,cx-48,cx+48},new int[]{y+14,y+101,y+101},3);
        if(gap){rect(cx-35,y+86,22,6,BLACK);rect(cx+10,y+86,24,6,BLACK);g.fillOval(cx-4,y+32,12,12);g.setStroke(new BasicStroke(6));g.drawPolyline(new int[]{cx+17,cx+7,cx-7,cx-20},new int[]{y+68,y+60,y+46,y+70},4);g.drawPolyline(new int[]{cx-19,cx,cx+12},new int[]{y+82,y+63,y+76},3);}
        else {rect(cx-29,y+64,8,28,BLACK);rect(cx+22,y+64,8,28,BLACK);rect(cx-12,y+60,24,24,BLACK);for(int l=0;l<4;l++)rect(cx-12+l*6,y+42+Math.abs(l-1)*4,5,26,BLACK);}
        int center=start?496:272;
        text(gap?"小心站台间隙":"小心夹手",center,y+37,478,61,WHITE);
        text(gap?"Mind the Gap":"Mind Your Hands and Fingers",center,y+89,468,26,YELLOW);
    }
    static void station()throws Exception{
        start();
        g.drawImage(ImageIO.read(new File("tools/psd/photos/mascot_left.png")),268,5,292,354,null);
        g.drawImage(ImageIO.read(new File("tools/psd/photos/mascot_right.png")),586,5,292,354,null);
        for(int i=0;i<4;i++)warning(384+i*128,i%2==0,i>=2);
        // New and full-height doors share the circular opening symbol below the band.
        g.setComposite(AlphaComposite.Clear);g.fillRect(880,0,144,144);g.setComposite(AlphaComposite.SrcOver);
        g.setColor(Color.WHITE);g.setStroke(new BasicStroke(6));g.drawOval(887,7,130,130);
        for(int d:new int[]{-1,1})g.fillPolygon(new int[]{952+d*7,952+d*7,952+d*47},new int[]{50,94,72},3);
        rect(0,896,1024,64,0x172b65);text("厦门地铁  AMTR      快速公交    BRT",512,928,935,43,WHITE);
        rect(0,960,1024,64,0x242f43);text("严禁翻越栏杆     NO CLIMBING      严禁跨越车道     NO CROSSING",512,992,988,38,YELLOW);
        for(int i=0;i<4;i++)text(new String[]{"请先下后上","候车依秩序","站内勿进食","乘车讲文明"}[i],128,272+28*i,246,27,WHITE);
        rect(896,150,128,99,0x1f5094);text("01",960,199,110,80,WHITE);
        rect(768,384,256,512,0xd5d9d7);
        g.setComposite(AlphaComposite.Clear);
        for(int row=0;row<32;row++)for(int col=0;col<16;col++)g.fillOval(768+col*16+2+(row%2)*4,384+row*16+4,8,8);
        if ((sheet.getRGB(8,8)>>>24)!=255 || (sheet.getRGB(774,392)>>>24)!=0)throw new AssertionError("perforation UV");
        save("station");
    }
    static void gates()throws Exception{
        start();
        // The top slopes change at the reader. Rectify each printed plane separately.
        photo=ImageIO.read(input.resolve("IMG_20260804_111745.jpg").toFile());
        rect(270,0,350,720,0x161b24);
        patch(293,14,304,83,613,525,2202,511,2244,891,570,900);
        patch(349,107,192,137,1016,1027,1856,1018,1882,1605,1001,1612);
        patch(303,250,284,85,750,1620,2210,1602,2243,2003,727,2019);
        patch(346,339,198,148,1020,2020,1884,2009,1938,2691,970,2692);
        patch(333,491,224,204,938,2693,1981,2693,1995,3588,928,3588);
        photo=ImageIO.read(input.resolve("IMG_20260804_110919.jpg").toFile());
        rect(642,0,370,860,0x171b21);
        patch(653,10,348,276,1102,90,2158,106,2308,1172,1083,1163);
        patch(650,292,354,91,1075,1199,2324,1209,2385,1504,1066,1497);
        patch(701,389,252,176,1317,1520,2215,1517,2288,2169,1314,2176);
        patch(649,570,356,85,1042,2186,2508,2171,2593,2520,1040,2547);
        patch(665,662,324,190,1053,2563,2538,2538,2601,3366,1041,3384);
        load(110921,0,0,3072,4096,768,1024);
        patch(0,270,252,207,301,458,576,455,546,662,320,662);
        for(int n=0;n<3;n++) {
            int x=16+n*202;rect(x,788,186,182,0x101319);
            for(int a=0;a<15;a++)for(int b=0;b<15;b++){
                boolean lit=switch(n){case 0 -> Math.abs(a+b-14)<=1||a<=2&&b>=6||b>=12&&a<9;case 1 -> Math.abs(a-b)<2||Math.abs(a+b-14)<2;default -> Math.hypot(a-7,b-7)<7;};
                g.setColor(new Color(lit?(n==1?0xff1b18:0x42ff67):0x292c2e));g.fillOval(x+6+a*12,794+b*11,9,9);
            }
        }
        save("gates");
    }
    static void machines()throws Exception{
        start();load(111737,1120,1000,920,2150,460,1075);
        patch(284,0,340,604,175,138,330,138,362,400,201,404);
        patch(645,0,365,672,159,590,394,590,380,1002,156,1006);
        patch(0,270,252,112,190,415,372,410,377,442,192,443);
        patch(0,400,252,190,185,479,281,476,287,545,189,548);
        load(110904,1010,1110,1200,1510,380,480);
        patch(0,616,635,380,32,139,335,148,357,298,37,309);
        rect(644,690,380,121,0x1952a0);text("厦门地铁 APP",834,724,355,46,WHITE);text("乘 BRT     享 9 折",834,778,346,38,WHITE);
        rect(644,828,380,170,0x1a2734);text("购票・充值",834,887,368,57,WHITE);text("Tickets & Top-up",834,952,360,36,WHITE);
        save("machines");
    }
    static void stone()throws Exception {
        sheet=new BufferedImage(256,256,2);g=sheet.createGraphics();
        var rand=new java.util.Random(612);
        for(int y=0;y<256;y++)for(int x=0;x<256;x++){
            int v=(int)(79+rand.nextGaussian()*10+6*Math.sin(x*.045+y*.04));
            sheet.setRGB(x,y,new Color(v-5,v,v+4).getRGB());
        }
        for(int n=0;n<5500;n++){
            int v=rand.nextInt(85)+39;
            rect(rand.nextInt(256),rand.nextInt(256),1+rand.nextInt(4),1+rand.nextInt(3),(v<<16)+(v<<8)+v+3);
        }
        save("stone");
        sheet=new BufferedImage(256,64,2);g=sheet.createGraphics();
        rect(0,0,256,64,0x737777);rect(0,0,256,28,0xadb4b5);
        for(int k:new int[]{3,15}){rect(0,k,256,7,0x414849);rect(0,k+7,256,2,0xdde0de);}
        rect(0,28,256,12,0x33393a);rect(0,40,256,24,0xeab624);
        save("stair_edge");
    }
    public static void main(String[]args)throws Exception { input=Path.of(args[0]); station();gates();machines();stone(); }
}
