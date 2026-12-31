import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.util.Random;

/** Run with the Dec 31 photo directory and assets/mtrlte/textures/block as arguments. */
class ConcourseArt {
    static BufferedImage atlas, photo;
    static Path source, out;
    static void open(int id) throws Exception {
        photo=ImageIO.read(source.resolve("IMG_20261231_"+id+".jpg").toFile());
    }
    // Homography from the unit square to corners marked on a 900x1200 contact print.
    static void rectify(int x,int y,int w,int h,double... p) {
        double ax=p[2]-p[4],ay=p[3]-p[5],bx=p[6]-p[4],by=p[7]-p[5];
        double cx=p[0]-p[2]+p[4]-p[6],cy=p[1]-p[3]+p[5]-p[7];
        double det=ax*by-bx*ay,g=(cx*by-cy*bx)/det,k=(ax*cy-ay*cx)/det;
        for(int j=0;j<h;j++)for(int i=0;i<w;i++) {
            int r=0,b=0,green=0;
            for(int n=0;n<4;n++) {
                double u=(i+.25+(n%2)*.5)/w,v=(j+.25+(n/2)*.5)/h,d=1+g*u+k*v;
                double sx=(p[0]*(1-u-v)+p[2]*(g+1)*u+p[6]*(k+1)*v)/d;
                double sy=(p[1]*(1-u-v)+p[3]*(g+1)*u+p[7]*(k+1)*v)/d;
                int c=photo.getRGB((int)(sx*photo.getWidth()/900),(int)(sy*photo.getHeight()/1200));
                r+=c>>16&255;green+=c>>8&255;b+=c&255;
            }
            atlas.setRGB(x+i,y+j,r/4<<16|green/4<<8|b/4);
        }
    }
    static void save(String id)throws Exception {
        for(int y=0;y<atlas.getHeight();y++)for(int x=0;x<atlas.getWidth();x++)
            atlas.setRGB(x,y,(atlas.getRGB(x,y)&0xf8f8f8)|0x040404);
        ImageIO.write(atlas,"png",out.resolve(id+".png").toFile());}
    static void stock() {
        atlas=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_RGB);
        var g=atlas.createGraphics();g.setColor(new Color(0x11151d));g.fillRect(0,0,1024,1024);
        g.setColor(new Color(0x484d53));g.fillRect(256,0,64,128);
        g.setColor(new Color(0x5a2156));g.fillRect(320,0,64,128);
        g.setColor(new Color(0xe4cf49));g.fillRect(384,0,64,128);g.dispose();
        Random rng=new Random(42);
        for(int j=0;j<128;j++) {
            int stroke=rng.nextInt(10)-5;
            for(int i=0;i<256;i++) {
                int m=(int)(171+16*Math.sin(i*.028)+8*Math.cos(i*.046+j*.008)+stroke+rng.nextInt(5));
                atlas.setRGB(i,j,m<<16|m+1<<8|m+3);
            }
        }
    }
    public static void main(String[] args)throws Exception {
        source=Path.of(args[0]);out=Path.of(args[1]);
        atlas=new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
        for(int j=0;j<256;j++)for(int i=0;i<256;i++) {
            int c=j>=192?0x35332d:j>=128?0xffc528:0xedac0e;
            if(j<128 && (i<3 || i>252 || (j>49 && j<78)))c=0xc4870c;
            if(j<128 && (Math.hypot(i-27,j-64)<7 || Math.hypot(i-229,j-64)<7))c=0x584526;
            atlas.setRGB(i,j,c);
        }
        save("brt_bumper");
        stock();open(140715);
        rectify(0,132,1024,216,176,132,829,113,804,254,195,270);
        // Keep the bridge, remove the old lettering under the live status text.
        for(int j=132;j<348;j++)for(int i=232;i<798;i++) {
            double t=(i-232)/566.;int c=0;
            for(int s=0;s<24;s+=8){int a=atlas.getRGB(232-(int)(t*210),j)>>s&255,b=atlas.getRGB(798+(int)((1-t)*215),j)>>s&255;
                c|=(int)((1-t)*a+t*b)<<s;}
            atlas.setRGB(i,j,c);
        }
        rectify(0,352,648,368,315,426,662,422,662,617,318,620);
        rectify(656,352,172,368,218,422,307,422,307,619,224,619);
        rectify(0,728,360,135,250,689,434,687,436,754,257,754);
        rectify(368,728,190,174,448,679,542,679,538,770,451,770);
        rectify(564,728,100,142,545,686,594,686,589,755,543,755);
        rectify(670,728,210,155,607,679,715,685,707,739,599,756);
        rectify(0,910,556,114,295,776,547,776,559,835,272,836);
        rectify(562,910,352,114,373,862,623,862,615,942,379,943);
        save("brt_recessed");
        stock();open(140551);
        rectify(0,132,446,792,390,274,712,275,700,831,401,842);
        rectify(452,132,570,130,170,136,742,139,740,266,174,265);
        rectify(452,269,166,490,242,382,377,380,379,741,250,741);
        rectify(0,930,416,92,263,888,652,872,699,1000,248,1025);
        open(140417);
        rectify(624,268,398,628,257,109,579,109,603,694,280,706);
        rectify(424,930,595,92,180,28,650,29,650,105,181,102);
        rectify(502,0,490,128,211,750,674,737,678,854,214,868);
        rectify(456,868,154,54,209,911,684,893,715,915,249,936);
        save("brt_concourse");
    }
}
