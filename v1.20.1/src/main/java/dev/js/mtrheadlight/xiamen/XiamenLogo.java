package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.pids.PsdLcdPainter;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import javax.imageio.ImageIO;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

/** The same resource as the Xiamen logo block and entrance signs. Never stretch a pack's artwork. */
public final class XiamenLogo {
    private static final String PATH="textures/block/xiamen_logo.png";
    private static volatile BufferedImage mark;
    private XiamenLogo() {}

    private static BufferedImage read(ResourceManager manager,String path){
        try(var in=manager==null?XiamenLogo.class.getResourceAsStream("/assets/mtrlte/"+path)
                :manager.open(new Identifier("mtrlte",path))){
            return in==null?null:ImageIO.read(in);
        }catch(IOException | RuntimeException ex){return null;}
    }
    public static void reload(ResourceManager manager){
        var img=read(manager,PATH);
        if(img==null && manager!=null)img=read(null,PATH);
        if(img==null){mark=new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);return;}
        var box=PsdLcdPainter.inkBox(img);
        mark=img.getSubimage(box[0],box[1],box[2]-box[0],box[3]-box[1]);
    }
    public static BufferedImage image(){
        if(mark==null)reload(null); // Standalone previews do not have a Minecraft resource manager.
        return mark;
    }
    public static void draw(Graphics2D g,int x,int y,int width,int height){
        var img=image();
        double scale=Math.min(width/(double)img.getWidth(),height/(double)img.getHeight());
        int w=Math.max(1,(int)Math.round(img.getWidth()*scale)),h=Math.max(1,(int)Math.round(img.getHeight()*scale));
        var layer=(Graphics2D)g.create();
        layer.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        layer.drawImage(img,x+(width-w)/2,y+(height-h)/2,w,h,null);
        layer.dispose();
    }
    /** Preserve the lettering and UV layout of the bilingual plaque, replacing only the M above it. */
    public static Identifier plaque(){
        return FuzhouService.sign("xm/amtr",()->{
            var manager=net.minecraft.client.MinecraftClient.getInstance().getResourceManager();
            var text=read(manager,"textures/block/amtr.png");
            var result=new BufferedImage(400,400,BufferedImage.TYPE_INT_ARGB);
            var g=result.createGraphics();
            if(text!=null)g.drawImage(text,0,200,400,400,0,text.getHeight()/2,text.getWidth(),text.getHeight(),null);
            draw(g,128,80,144,116);g.dispose();return result;
        });
    }
}
