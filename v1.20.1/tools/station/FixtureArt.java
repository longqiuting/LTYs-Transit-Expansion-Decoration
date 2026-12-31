import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Compile together with ConcourseArt. Uses the same camera coordinate system. */
class FixtureArt extends ConcourseArt {
    static void material() {
        stock();var g=atlas.createGraphics();int x=256;
        for(int c:new int[]{0xf4f4f3,0xc42429,0x23262a,0x525456,0x2561a1,0xdca739,0x8b7053,0x9aa8aa,0xdbe1e2,0x303139,0x332716,0x63222a}){
            g.setColor(new Color(c));g.fillRect(x,0,64,128);x+=64;
        }
        g.dispose();Random rng=new Random(34);
        for(int i=0;i<1024;i++)for(int j=0;j<128;j++){
            double f=i<256?1.03+.12*Math.cos(i*.047)+.115*Math.sin(i*.115+j*.005):i/64==10?.98+.17*Math.cos(i*.093)+rng.nextDouble()*.08:1;
            int c=atlas.getRGB(i,j),v=0;
            for(int k=0;k<24;k+=8)v|=Math.min(255,(int)((c>>k&255)*f))<<k;
            atlas.setRGB(i,j,v);
        }
    }
    static void label(int x,int y,int w,int h,String text,int col){
        var g=atlas.createGraphics();g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(col));g.setFont(new Font("Microsoft YaHei",Font.BOLD,Math.min(h-6,w/text.length())));
        var fm=g.getFontMetrics();g.drawString(text,x+(w-fm.stringWidth(text))/2,y+(h+fm.getAscent()-fm.getDescent())/2);g.dispose();
    }
    // Ink masks from the supplied flat artwork. The same contours are printed in three colourways.
    static BufferedImage symbol(BufferedImage sheet, boolean other) {
        if(sheet.getWidth()!=1024 || sheet.getHeight()<850)throw new IllegalArgumentException("Expected the 1024px four-symbol reference");
        int x=106,y=other?596:43,n=255;
        var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<n;j++)for(int i=0;i<n;i++){
            int c=sheet.getRGB(x+i,y+j),v=c>>16&255;
            int alpha=(!other && j>=244)?0:Math.min(255,Math.max(0,(248-v)*255/(other?147:242)));
            img.setRGB(i,j,alpha<<24|0xffffff);
        }
        return img;
    }
    static void metalFace(int x,int y,int w,int h,boolean gold){
        var noise=new Random(71);
        for(int j=0;j<h;j++){
            int v=noise.nextInt(10)-5;
            for(int i=0;i<w;i++){
                double k=i/(double)w;
                int shade=(int)(v+12*Math.cos(k*7)+9*Math.sin(k*14+j*.002));
                atlas.setRGB(x+i,y+j,(gold?0x967454:0xc4c7cc)+shade*0x10101);
            }
        }
    }
    static void sign(Graphics2D g,BufferedImage icon,int x,int y,int size,int rgb){
        var a=new BufferedImage(icon.getWidth(),icon.getHeight(),2);var ag=a.createGraphics();ag.drawImage(icon,0,0,null);
        ag.setComposite(AlphaComposite.SrcIn);ag.setColor(new Color(rgb));ag.fillRect(0,0,a.getWidth(),a.getHeight());ag.dispose();
        g.drawImage(a,x-size/2,y,size,size,null);
    }
    static void binLabels(BufferedImage sheet){
        var icons=new BufferedImage[]{symbol(sheet,false),symbol(sheet,true)};
        var g=atlas.createGraphics();g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        for(int i=0;i<2;i++){
            String cn=i==0?"可回收物":"其他垃圾",en=i==0?"Recyclable":"Other waste";
            // Regenerate the cabinet grain. A flat perspective-corrected image still carries the camera flash.
            int x=i*268,col=i==0?0x102346:0xff684b;
            metalFace(x,128,268,314,i==1);g.setColor(new Color(col));g.setStroke(new BasicStroke(4));g.drawRoundRect(x+58,200,152,152,6,6);
            sign(g,icons[i],x+134,204,94,col);label(x+70,294,128,31,cn,col);label(x+66,322,136,23,en,col);
            x=400+i*192;metalFace(x,450,188,164,false);var before=g.getTransform();g.translate(x+94,455);g.scale(1.25,1);
            sign(g,icons[i],0,0,87,i==0?0x1460a4:0xe6ac37);g.setTransform(before);
            label(x+8,542,172,40,cn,0x161919);label(x+8,579,172,29,en,0x161919);
            x=i*198;int base=i==0?0x195ba1:0xe49747;
            // Keep the photographed example chart; replace the skewed label and edge highlights.
            g.setColor(new Color(base));g.fillRect(x,450,196,263);g.fillRect(x,713,10,287);g.fillRect(x+186,713,10,287);g.fillRect(x,987,196,13);
            sign(g,icons[i],x+98,466,110,0xffffff);label(x+14,573,168,44,cn,0xffffff);
            label(x+10,625,176,24,i==0?"生活垃圾中适宜回收":"除可回收物、厨余垃圾",0xffffff);
            label(x+10,653,176,24,i==0?"和资源利用的废弃物":"有害垃圾以外的其他生活垃圾",0xffffff);
        }
        g.dispose();
    }
    public static void main(String[] args)throws Exception {
        source=Path.of(args[0]);out=Path.of(args[1]);material();open(140900);
        rectify(0,128,512,136,261,640,423,638,424,682,263,683);
        rectify(512,128,512,136,476,636,650,634,651,679,477,681);
        open(144226);
        rectify(0,264,342,752,330,550,582,552,554,1084,360,1077);
        rectify(344,264,368,472,329,142,568,140,554,452,346,451);
        rectify(344,738,420,94,338,458,570,459,565,512,342,510);
        var g=atlas.createGraphics();g.setColor(new Color(0xf4f4f2));g.fillRect(768,264,128,752);g.fillRect(344,840,420,64);
        g.setColor(new Color(0x282e37));g.fillRoundRect(776,784,112,228,72,72);g.fillRect(776,887,112,124);g.dispose();
        int i=0;for(String s:"自动体外除颤器".split(""))label(778,275+71*i++,108,68,s,0x23252b);
        i=0;for(String s:"AED".split(""))label(778,793+72*i++,108,69,s,0xfafafa);
        label(344,840,420,64,"厦门市为民办实事项目",0xbd3034);
        save("xm_hall");
        material();open(145643);
        rectify(536,128,124,314,409,268,490,279,475,487,401,475);
        open(141008);
        rectify(0,450,196,550,29,378,254,409,319,952,128,917);
        rectify(198,450,196,550,537,431,798,446,742,1014,536,988);
        open(140508);
        rectify(402,628,268,382,320,697,465,683,478,828,345,859);
        rectify(686,628,268,382,543,657,697,633,663,796,529,821);
        binLabels(ImageIO.read(Path.of(args[2]).toFile()));ImageIO.write(atlas,"png",out.resolve("xm_bins.png").toFile());
        // Small translucent grain sample, separate from the opaque panels.
        var img=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);Random rng=new Random(758);
        for(int y=0;y<128;y++)for(int x=0;x<128;x++){
            int a=y<56?28:y<112?155+rng.nextInt(27):97+rng.nextInt(13);
            img.setRGB(x,y,a<<24|(y<56?0xc8e6ef:y<112?0xa7b5ba:0xcfe5eb));
        }
        ImageIO.write(img,"png",out.resolve("xm_glazing.png").toFile());
    }
}
