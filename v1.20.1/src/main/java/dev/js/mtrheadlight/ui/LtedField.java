package dev.js.mtrheadlight.ui;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;

/** Keep vanilla text editing, IME and focus handling. */
public final class LtedField extends TextFieldWidget {
    public LtedField(TextRenderer font,int x,int y,int w,int h,Text label){super(font,x,y,w,h,label);}
    @Override public void renderButton(DrawContext c,int mx,int my,float delta){
        super.renderButton(c,mx,my,delta);
        if(isVisible())c.drawBorder(getX()-1,getY()-1,getWidth()+2,getHeight()+2,isFocused()?LtedUi.FOCUS:LtedUi.ARGB_GRAY);
    }
}
