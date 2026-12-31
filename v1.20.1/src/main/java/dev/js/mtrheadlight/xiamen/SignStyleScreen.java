package dev.js.mtrheadlight.xiamen;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ui.LtedUi;
import mtr.client.ClientData;
import mtr.data.Route;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.*;
import net.minecraft.text.Text;

final class SignStyleScreen extends Screen {
    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(SignStyle.CHANNEL,(client,handler,buf,sender)->{
            boolean floor=buf.readBoolean(),placed=buf.readBoolean();var style=SignStyle.receive(buf);
            client.execute(()->client.setScreen(new SignStyleScreen(floor,placed,style)));
        });
    }
    private final boolean floor,placed;
    private int mode,option,rgb;
    private long route;
    private static final String[] LANGUAGE={"中英双语","仅中文","仅英文"};
    private static final String[] MODE={"车站颜色","线路颜色","自定义颜色"};
    private SignStyleScreen(boolean floor,boolean placed,SignStyle style){
        super(Text.literal(floor?"换乘指示地贴":"书法站名"));this.floor=floor;this.placed=placed;
        mode=style.mode();option=style.option();rgb=style.rgb();route=style.route();
    }
    private void button(String label,int x,int y,int w,Runnable action){
        addDrawableChild(LtedButton.of(Text.literal(textRenderer.trimToWidth(label,w-8)),b->action.run()).dimensions(x,y,w,20).build());
    }
    private String routeName(){
        if(route==0)return "自动识别";
        for(Route r:ClientData.ROUTES)if(r.id==route && r.name!=null)return r.name.replace('|',' ');
        return "未找到线路";
    }
    private void choices(String[] values,int x,int y,int selected,java.util.function.IntConsumer pick){
        for(int i=0;i<3;i++){
            int j=i;
            button((selected==i?"▶ ":"")+values[i],x+i*88,y,84,()->{pick.accept(j);clearAndInit();});
        }
    }
    @Override protected void init(){
        int x=width/2-130,y=height/2-53;
        choices(MODE,x,y,mode,n->mode=n);
        button("选择颜色",x,y+24,172,()->client.setScreen(new dev.js.mtrheadlight.ColorPickerScreen(this,"自定义颜色",rgb,c->{rgb=c;mode=2;})));
        if(floor){
            button(routeName(),x,y+65,172,()->client.setScreen(new dev.js.mtrheadlight.ColorTargetSelectScreen(this,false,route,(id,color)->route=id)));
            button("自动识别",x+176,y+65,84,()->{route=0;clearAndInit();});
        }else{
            choices(LANGUAGE,x,y+65,option,n->option=n);
            if(placed)button("选择线路和车站",x,y+89,260,()->submit(true));
        }
    }
    private void submit(boolean stations){
        var buf=PacketByteBufs.create();new SignStyle(mode,rgb,option,route).send(buf);
        if(stations)buf.writeBoolean(true);
        ClientPlayNetworking.send(SignStyle.CHANNEL,buf);super.close();
    }
    @Override public void close(){submit(false);}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        int x=width/2-130,y=height/2-53;
        LtedUi.overlay(c,width,height);LtedUi.panel(c,x-10,y-44,280,165);
        c.drawCenteredTextWithShadow(textRenderer,title,width/2,y-34,0xffffff);
        c.drawTextWithShadow(textRenderer,"颜色来源",x,y-13,LtedUi.ARGB_LIGHT_GRAY);
        c.fill(x+176,y+24,x+260,y+44,0xff000000|rgb);
        c.drawBorder(x+176,y+24,84,20,0xff89a8ba);
        c.drawTextWithShadow(textRenderer,floor?"换乘线路":"显示语言",x,y+52,LtedUi.ARGB_LIGHT_GRAY);
        if(floor || !placed)c.drawCenteredTextWithShadow(textRenderer,floor?"放置时箭头朝向视线方向":"放置后可用刷子选择车站",width/2,y+96,LtedUi.ARGB_LIGHT_GRAY);
        super.render(c,mx,my,delta);
    }
}
