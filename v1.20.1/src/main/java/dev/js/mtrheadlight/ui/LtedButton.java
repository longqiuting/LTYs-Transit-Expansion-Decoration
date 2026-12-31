package dev.js.mtrheadlight.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Rectangular controls shared by the dashboard, brush editors and selection lists. */
public final class LtedButton extends ButtonWidget {
    private LtedButton(int x,int y,int w,int h,Text text,PressAction action){
        super(x,y,w,h,text,action,DEFAULT_NARRATION_SUPPLIER);
    }
    public static Spec of(Text label,PressAction action){return new Spec(label,action);}
    public record Spec(Text label,PressAction action){
        public Sized dimensions(int x,int y,int w,int h){return new Sized(x,y,w,h,label,action);}
    }
    public record Sized(int x,int y,int w,int h,Text label,PressAction action){
        public ButtonWidget build(){return new LtedButton(x,y,w,h,label,action);}
    }
    @Override public void renderButton(DrawContext c,int mx,int my,float delta){
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        boolean hover=active && isSelected();
        String text=getMessage().getString();
        boolean chosen=text.startsWith("▶ ") || text.startsWith("✓ ");
        c.fill(x,y,x+w,y+h,!active?0xff294353:hover?0xff247da4:chosen?0xff104766:LtedUi.CONTROL);
        c.drawBorder(x,y,w,h,hover?0xffd4f3ff:0xff062439);
        if(chosen)c.fill(x+1,y+1,x+4,y+h-1,0xff74d4ff);
        drawMessage(c,MinecraftClient.getInstance().textRenderer,active?0xffffffff:0xffb6cad6);
    }
}
