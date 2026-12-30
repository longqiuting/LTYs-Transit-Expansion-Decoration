import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/** Periodic mineral grain and satin steel. Run from v1.20.1 with java tools/station/Finishes.java. */
public class Finishes {
    static final Path DIR = Path.of("src/main/resources/assets/mtrlte/textures/block");
    static final Random random = new Random(44801);
    static int channel(double c) {return Math.max(0, Math.min(255, (int)Math.round(c)));}
    static int color(double r, double g, double b) {return channel(r)<<16 | channel(g)<<8 | channel(b);}
    static double wave(double t) { return Math.sin(2*Math.PI*t); }
    static void save(BufferedImage img,String key) throws Exception {
        ImageIO.write(img,"png",DIR.resolve(key+".png").toFile());
    }
    public static void main(String[] args)throws Exception {
        var stone = new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB);
        var edge = new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
        var steel = new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<128;y++) {
            double line = 3.4*random.nextGaussian();
            for(int x=0;x<128;x++) {
                double u=x/128., v=y/128.;
                double drift=.08*wave(2*u-v)+.025*wave(3*u+4*v)+.006*wave(7*u-8*v);
                double seam=Math.abs(wave(u+v+drift));
                double vein=Math.exp(-seam*seam*120);
                double grain=random.nextGaussian()*3.5;
                double a=184+2*wave(2*u+v+drift)+1.4*wave(u-3*v)+grain-6*vein;
                if(random.nextDouble()<.032) a-=random.nextDouble()*17;
                if(x==0 || y==0) a-=16;
                else if(x==1 || y==1) a+=3;
                stone.setRGB(x,y,color(a+2,a+1,a-2));
                double s=161+line+random.nextGaussian()*2.2+4*wave(u*5+v*12)+14*wave(v*.82-.14);
                steel.setRGB(x,y,color(s-6,s,s+4));
                // The original platform's stone occupies exactly one quarter of the sheet.
                edge.setRGB(x,y,stone.getRGB(x,y));
                int rib = y%8<4 ? 30 : 7, cross = x%8<3 ? 24 : 10;
                edge.setRGB(x+128,y,color(rib,rib+1,rib+2));
                edge.setRGB(x,y+128,color(rib,rib+1,rib+2));
                edge.setRGB(x+128,y+128,color(cross,cross+1,cross+2));
            }
        }
        var details = new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB);
        for (int y=0; y<128; y++) for (int x=0; x<128; x++) {
            int c = steel.getRGB(x,y);
            if (y<32) c = (x+y/2)%32<10 ? 0x242729 : 0xf4c640;
            else if (y<64) c = x%6<2 ? 0x40474b : x%6==2 ? 0xb8bebd : 0x777f80;
            else {
                int dx=x%64-32,dy=y-96,r2=dx*dx+dy*dy;
                if (r2<780) c=r2>660?0x53575b:0x162127;
                if(x<64 && Math.abs(dx)<17 && Math.abs(dy)<5)c=0xff3c33;
                if(x>=64 && Math.abs(dx)<17 && Math.abs(dy+11-Math.abs(dx))<6)c=0x46f288;
            }
            details.setRGB(x,y,c);
        }
        save(details,"escalator_details");
        save(stone,"floor_hangzhou_floor");save(edge,"floor_hangzhou");save(steel,"escalator_steel");
    }
}
