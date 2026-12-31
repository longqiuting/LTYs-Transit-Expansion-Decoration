package dev.js.mtrheadlight.xiamen.machine;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.ColorTargetSelectScreen;
import mtr.client.ClientData;
import mtr.data.RailwayData;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import java.util.*;

/** Right click to read, brush to configure. The terminal consults only loaded client data. */
final class ConcourseScreen extends Screen {
    private final BlockPos pos;
    private final int mode;
    private final String[] draft;
    private final ExitData initial;
    private final String imageKey;
    private static final int[][] PAGES={{0,1,2,3,4},{7,8,9,10},{11,12,13,14},{5,6}};
    private static final String[] TABS={"routes","station","nearby","help"};
    private int page,left,top,span;
    private boolean invalid;
    private final List<String> rows=new ArrayList<>();
    private int scroll;
    private long selectedLine;
    private void setColor(int rgb){
        draft[4]=String.format(Locale.ROOT,"%06X",rgb&0xffffff);
        invalid=false;
    }
    private int lineColor(){return draft[4].isEmpty()?0x525969:Integer.parseInt(draft[4].replace("#",""),16);}

    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(ConcourseNet.ID,(client,handler,buf,sender)->{
            int mode=buf.readUnsignedByte();
            BlockPos pos=buf.readBlockPos();
            ExitData data=mode==ConcourseNet.TERMINAL?null:ExitData.receive(buf);
            client.execute(()->client.setScreen(new ConcourseScreen(pos,mode,data)));
        });
    }
    private ConcourseScreen(BlockPos pos,int mode,ExitData data){
        super(Text.translatable(mode>=ConcourseNet.DIRECTORY?"block.mtrlte.xiamen_"+new String[]{"directory","change","notice"}[mode-ConcourseNet.DIRECTORY]:mode==ConcourseNet.TERMINAL?"block.mtrlte.xiamen_passenger_terminal":"block.mtrlte.xiamen_exit_information"));
        this.pos=pos;
        this.mode=mode;
        initial=data;
        draft=data==null?null:data.fields().toArray(String[]::new);
        imageKey=data==null?null:ConcourseEntity.keyFor(data);
    }
    private static Text tr(String key,Object... args){return Text.translatable("screen.mtrlte.exit_info."+key,args);}
    private void button(int x,int y,int w,Text label,Runnable action){
        addDrawableChild(LtedButton.of(label,b->action.run()).dimensions(x,y,w,20).build());
    }
    private void select(int value){page=value;scroll=0;clearChildren();init();}
    @Override protected void init(){
        span=Math.min(width-30,410);left=(width-span)/2;top=(height-194)/2;
        if(mode==ConcourseNet.VIEW){
            return;
        }
        int w=(span-9)/4;
        for(int n=0;n<(board()?0:4);n++){
            int tab=n;
            var label=tr(mode==ConcourseNet.EDIT?"page"+n:TABS[n]);
            var item=LtedButton.of(label,b->select(tab)).dimensions(left+n*(w+3),top+16,w,20).build();
            item.active=n!=page;
            addDrawableChild(item);
        }
        if(mode==ConcourseNet.TERMINAL){
            query();
            button(left,top+174,w,Text.literal("▲"),()->scroll=Math.max(scroll-7,0));
            button(left+w+3,top+174,w,Text.literal("▼"),()->{if(scroll+7<rows.size())scroll+=7;});
            return;
        }
        int y=top+(board()?22:43);
        for(int i:fields()){
            if(i==4){
                int split=left+span-80;
                button(left+86,y-1,span-170,Text.translatable("screen.mtrlte.color_line_select"),()->
                        client.setScreen(new ColorTargetSelectScreen(this,false,selectedLine,(id,rgb)->{
                            selectedLine=id;
                            setColor(rgb);
                        })));
                button(split,y-1,80,Text.literal(draft[4].isEmpty()?"选择颜色":"#"+draft[4].replace("#","")),()->
                        client.setScreen(new ColorPickerScreen(this,label(4).getString(),lineColor(),rgb->{
                            selectedLine=0L;
                            setColor(rgb);
                        })));
                y+=22;
                continue;
            }
            var field=new LtedField(textRenderer,left+86,y,span-87,17,label(i));
            field.setMaxLength(ExitData.limit(i));field.setText(draft[i]);
            field.setChangedListener(s->{draft[i]=s;invalid=false;});
            addDrawableChild(field);
            y+=22;
        }
        button(left+(span-116)/2,top+174,116,Text.translatable("gui.cancel"),this::discard);
    }
    private void discard(){super.close();}
    @Override public void close(){
        if(mode==ConcourseNet.EDIT || board()){
            try {
                var data=new ExitData(Arrays.stream(draft).map(String::strip).toList());
                if(!data.equals(initial))ClientPlayNetworking.send(ConcourseNet.ID,ConcourseNet.packet(pos,data));
            } catch(IllegalArgumentException bad){invalid=true;return;}
        }
        super.close();
    }
    private boolean board(){return mode>=ConcourseNet.DIRECTORY;}
    private int[] fields(){return mode==ConcourseNet.NOTICE?new int[]{0,1,7,8,9,10}:PAGES[page];}
    private Text label(int i){
        if(mode==ConcourseNet.NOTICE)return i>=7?tr("body",i-6):tr(i==0?"headline":"subheading");
        if(board() && i<3)return tr(new String[]{"arrow","headline","destinations"}[i]);
        return i<7?tr(ExitData.KEYS[i]):tr("place",i-6);}
    private void query(){
        rows.clear();
        if(client.world==null)return;
        var station=RailwayData.getStation(ClientData.STATIONS,ClientData.DATA_CACHE,pos);
        if(page==3)rows.add(tr("helpText").getString());
        else if(page==2){
            // Inspect the block entity maps once per click. Never load adjacent chunks.
            List<ConcourseEntity> signs=new ArrayList<>();
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                BlockPos p=pos.add(x*16,0,z*16);
                if(!client.world.isChunkLoaded(p))continue;
                for(var entity:client.world.getWorldChunk(p).getBlockEntities().values())
                    if(entity instanceof ConcourseEntity sign && sign.getCachedState().isOf(XiamenMachines.exitInfo)
                            && pos.isWithinDistance(sign.getPos(),32))signs.add(sign);
            }
            signs.sort(Comparator.comparingDouble(s->pos.getSquaredDistance(s.getPos())));
            for(var sign:signs){
                ExitData d=sign.data();if(d.empty())continue;
                if(!d.at(0).isBlank() || !d.at(1).isBlank() || !d.at(2).isBlank())rows.add(tr("heading",d.at(0),d.at(1),d.at(2)).getString());
                for(int i=7;i<15;i++)if(!d.at(i).isBlank())rows.add("  "+d.at(i).replace("|","  "));
                if(!d.at(5).isBlank())rows.add("  "+d.at(5));
                if(!d.at(6).isBlank())rows.add("  "+d.at(6));
            }
        } else if(station!=null){
            rows.add(station.name.replace("|","  "));
            if(page==0){
                var routes=ClientData.DATA_CACHE.stationIdToRoutes.get(station.id);
                if(routes!=null)for(var route:routes.values())rows.add(route.name.replace("|","  "));
            } else {
                var platforms=ClientData.DATA_CACHE.requestStationIdToPlatforms(station.id);
                if(platforms!=null)for(var platform:platforms.values())rows.add(tr("platform",platform.name).getString());
            }
        }
        if(rows.isEmpty())rows.add(tr(page==2?"noSigns":"noStation").getString());
        var lines=new ArrayList<>(rows);rows.clear();
        for(String line:lines){
            while(textRenderer.getWidth(line)>span-16){
                String visible=textRenderer.trimToWidth(line,span-16);
                if(visible.isEmpty())break;
                rows.add(visible);line=line.substring(visible.length());
            }
            rows.add(line);
        }
        if(scroll>=rows.size())scroll=0;
    }
    @Override public void render(DrawContext ctx,int mx,int my,float delta){
        LtedUi.overlay(ctx,width,height);
        if(mode==ConcourseNet.VIEW){
            int w=Math.min(width-8,(height-32)/2);
            var face=ConcourseRenderer.face(initial,imageKey);
            if(face!=null)ctx.drawTexture(face,(width-w)/2,4,0f,0f,w,w*2,w,w*2);
        } else {
            LtedUi.panel(ctx,left-8,top-8,span+16,210);
            ctx.drawCenteredTextWithShadow(textRenderer,title,width/2,top+1,0xffffff);
            if(mode==ConcourseNet.EDIT || board()){
                int y=top+(board()?26:47);
                for(int i:fields()){ctx.drawTextWithShadow(textRenderer,label(i),left,y,0xddeaff);y+=22;}
                ctx.drawCenteredTextWithShadow(textRenderer,tr(invalid?"invalid":mode==ConcourseNet.NOTICE?"board_hint":board()?"arrow_hint":"hint"+page),width/2,top+157,invalid?0xff9977:0xbfd9ec);
            }else{
                for(int n=0;n<7 && scroll+n<rows.size();n++)ctx.drawTextWithShadow(textRenderer,rows.get(scroll+n),left+7,top+45+n*16,0xf2f5ff);
                ctx.drawCenteredTextWithShadow(textRenderer,(1+scroll/7)+" / "+((rows.size()+6)/7),width/2,top+158,0xbfd9ec);
            }
        }
        super.render(ctx,mx,my,delta);
        if((mode==ConcourseNet.EDIT || board() && mode!=ConcourseNet.NOTICE) && page==0){
            int y=top+(board()?111:132);
            ctx.fill(left+66,y,left+82,y+16,0xffeeeeee);
            ctx.fill(left+67,y+1,left+81,y+15,0xff000000|lineColor());
        }
    }
}

