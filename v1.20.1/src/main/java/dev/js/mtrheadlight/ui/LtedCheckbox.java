package dev.js.mtrheadlight.ui;

import mtr.screen.WidgetBetterCheckbox;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Keep the MTR selection callbacks, with the same palette as the other LTED lists. */
public final class LtedCheckbox extends WidgetBetterCheckbox {
    public LtedCheckbox(int x,int y,int width,int height,Text label,OnClick action){
        super(x,y,width,height,label,action);
    }
    @Override public void renderButton(DrawContext c,int mx,int my,float delta){
        int x=getX(), y=getY(), w=getWidth(), h=getHeight(), top=y+(h-12)/2;
        c.fill(x,y,x+w,y+h,isSelected()?LtedUi.CONTROL:LtedUi.ARGB_BACKGROUND);
        c.drawBorder(x+3,top,12,12,active?0xffbddbea:LtedUi.ARGB_GRAY);
        if(isChecked())c.fill(x+5,top+2,x+13,top+10,0xff74d4ff);
        // WidgetBetterCheckbox.render draws the translated label after this method.
    }
}
