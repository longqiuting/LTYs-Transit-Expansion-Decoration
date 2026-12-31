package dev.js.mtrheadlight.xiamen;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import dev.js.mtrheadlight.xiamen.pids.FuzhouSigns.Transfer;
import java.util.*;
import mtr.client.ClientData;
import mtr.data.Route;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Bind a board to a directed MTR service and a particular stop, even away from a platform. */
final class PanelRouteScreen extends Screen {
    private record Selection(long route,long platform) {}
    private record Cached(long expires,FuzhouService.Line line) {}
    private static final Map<Selection,Cached> cache=new HashMap<>();
    static void clear(){cache.clear();}
    static FuzhouService.Line resolve(long id,long platform,long time){
        var key=new Selection(id,platform);
        var entry=cache.get(key);
        if(entry!=null && entry.expires>time && entry.expires<=time+40)return entry.line;
        FuzhouService.Line line=null;
        for(var r:ClientData.ROUTES)if(r.id==id && !r.isHidden && r.name!=null){
            var stops=new ArrayList<String>();var changes=new ArrayList<Transfer>();int current=-1;
            for(var stop:r.platformIds){
                var station=ClientData.DATA_CACHE.platformIdToStation.get(stop.platformId);
                if(station==null || station.name==null)continue;
                if(stop.platformId==platform && current<0)current=stops.size();
                stops.add(station.name);
            }
            if(current<0)break;
            for(var candidate:FuzhouService.linesForPlatform(platform,time)){
                if(candidate.rgb()!=(r.color&0xffffff) || !candidate.name().equals(r.name))continue;
                if(candidate.current()==current && candidate.stops().equals(stops)){line=candidate;break;}
                if(!changes.isEmpty())continue;
                for(var t:candidate.changes()){
                    int index=stops.indexOf(candidate.stops().get(t.index()));
                    if(index>=0)changes.add(new Transfer(index,t.rgb(),t.name()));
                }
            }
            if(line==null)line=new FuzhouService.Line(r.name,r.color&0xffffff,List.copyOf(stops),current,"","",List.copyOf(changes));
            break;
        }
        if(cache.size()>=256)cache.clear();
        cache.put(key,new Cached(time+40,line));return line;
    }
    private final int mode;
    private final BlockPos pos;
    private final List<Route> routes=new ArrayList<>();
    private final List<Long> stops=new ArrayList<>();
    private final List<String> labels=new ArrayList<>();
    private int page,transfer,routePage;
    private final int initialTransfer;
    private Route selected;
    private final long initialRoute,initialStop;
    PanelRouteScreen(BlockPos pos,long route,long platform,int transfer,int mode){
        super(Text.literal("选择线路和车站"));this.mode=mode;this.pos=pos;this.transfer=mode==0?Math.min(1,transfer):transfer;initialTransfer=this.transfer;initialRoute=route;initialStop=platform;
        for(var r:ClientData.ROUTES)if(!r.isHidden && r.name!=null && !r.name.isBlank() && !r.platformIds.isEmpty())routes.add(r);
        routes.sort(Comparator.comparing((Route r)->r.name).thenComparingLong(r->r.id));
    }
    private static String stopName(long id){var s=ClientData.DATA_CACHE.platformIdToStation.get(id);return s==null || s.name==null?"":s.name.split("\\|",2)[0];}
    private void save(long id,long platform){
        var buf=PacketByteBufs.create();buf.writeBlockPos(pos);buf.writeLong(id);buf.writeLong(platform);buf.writeInt(id==0?0:transfer);
        ClientPlayNetworking.send(BrtFitting.ROUTE_SAVE,buf);super.close();
    }
    private void button(String label,int x,int y,int w,Runnable click){
        addDrawableChild(LtedButton.of(Text.literal(textRenderer.trimToWidth(label,w-8)),b->click.run()).dimensions(x,y,w,19).build());
    }
    @Override protected void init(){
        int w=Math.min(342,width-12),left=(width-w)/2,rows=Math.max(1,(height-92)/21);
        labels.clear();stops.clear();
        if(selected==null)for(var r:routes){
            var parts=r.platformIds;
            labels.add((initialRoute==r.id?"✓ ":"")+r.name.split("\\|",2)[0]+"   "+stopName(parts.get(0).platformId)+" → "+stopName(parts.get(parts.size()-1).platformId));
        }else for(var p:selected.platformIds){
            var name=stopName(p.platformId);if(name.isEmpty())continue;
            stops.add(p.platformId);labels.add((p.platformId==initialStop && selected.id==initialRoute?"✓ ":"")+stops.size()+"   "+name);
        }
        int pages=Math.max(1,(labels.size()+rows-1)/rows);page=Math.min(page,pages-1);
        for(int i=0;i<rows && i+page*rows<labels.size();i++){
            int k=page*rows+i;
            button(labels.get(k),left,28+i*21,w,()->{
                if(selected!=null){save(selected.id,stops.get(k));return;}
                selected=routes.get(k);routePage=page;page=0;if(mode!=0 && selected.id!=initialRoute)transfer=0;clearAndInit();
            });
        }
        int y=height-55;
        button("◀",left,y,40,()->{page=(page+pages-1)%pages;clearAndInit();});
        button("▶",left+w-40,y,40,()->{page=(page+1)%pages;clearAndInit();});
        String option=mode==0?(transfer==0?"线路图":"方向指示"):mode==3?"":"换乘页 "+(transfer+1);
        button((page+1)+" / "+pages+"   "+option,left+43,y,w-86,()->{
            if(mode==3)return;
            transfer=mode==0?1-transfer:Math.max(0,Math.min(65535,transfer+(hasShiftDown()?-1:1)));
            clearAndInit();
        });
        button(selected==null?"按附近站台显示":"返回线路",left,y+23,w/2-2,()->{
            if(selected==null)save(0,0);else {if(mode!=0 && selected.id!=initialRoute)transfer=initialTransfer;selected=null;page=routePage;clearAndInit();}
        });
        button("取消",left+w/2+2,y+23,w/2-2,super::close);
    }
    @Override public void close(){
        if(initialRoute!=0 && mode!=3 && transfer!=initialTransfer && (selected==null || selected.id==initialRoute)){
            save(initialRoute,initialStop);
        }else super.close();
    }
    @Override public void render(DrawContext ctx,int mx,int my,float delta){
        LtedUi.overlay(ctx,width,height);
        int span=Math.min(width-4,352);LtedUi.panel(ctx,(width-span)/2,3,span,height-6);
        ctx.drawCenteredTextWithShadow(textRenderer,selected==null?title:Text.literal("选择本站 · "+selected.name),width/2,10,0xffffff);
        if(labels.isEmpty())ctx.drawCenteredTextWithShadow(textRenderer,"暂未读取到可用线路或车站",width/2,42,0xdddddd);
        super.render(ctx,mx,my,delta);
    }
}
