package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.xiamen.FuzhouService;
import mtr.client.ClientData;
import mtr.data.RailwayData;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class FuzhouDisplay {
    private FuzhouDisplay() {}
    private static FuzhouSigns painter;
    public static void clear() { painter=null; }

    public static FuzhouSigns painter() {
        if (painter==null) {
            var id=new Identifier("mtrlte","textures/block/fuzhou_logo.png");
            try (var in=MinecraftClient.getInstance().getResourceManager().open(id)) {
                painter=new FuzhouSigns(PsdLcdAssets.get().cjk(),ImageIO.read(in));
            } catch (IOException ex) {
                painter=new FuzhouSigns(PsdLcdAssets.get().cjk(),null);
            }
        }
        return painter;
    }

    public static FuzhouSigns.Route route(FuzhouService.Line line) {
        return new FuzhouSigns.Route(line.name(),line.rgb(),line.stops(),line.current());
    }

    static FuzhouSigns.Board read(PsdLcdBlockEntity entity, World world, int page, PidsXiamenAds.Ad ad) {
        var pos=entity.getPos();
        var schedules=PidsXiamenRenderer.schedulesFor(entity,pos);
        var station=RailwayData.getStation(ClientData.STATIONS,ClientData.DATA_CACHE,pos);
        var rows=new ArrayList<FuzhouSigns.Train>();
        String preferred=null;
        boolean binhai=entity.getCachedState().isOf(PsdLcdObjects.binhai);
        int start=page*3;
        for (int i=start; i<start+3 && i<schedules.size(); i++) {
            var entry=schedules.get(i);
            var service=ClientData.DATA_CACHE.routeIdMap.get(entry.routeId);
            if(service==null) continue;
            if(preferred==null) preferred=service.name;
            String[] destination=PidsXiamenRenderer.destinations(service,entry);
            var arrival=PidsXiamenRenderer.countdown(entry,true);
            String name=service.name==null?"":service.name;
            String type=name.contains("快车")||name.contains("快線")||name.contains("快线")
                    || name.toLowerCase(java.util.Locale.ROOT).contains("express")?"快车":"普通";
            if (binhai && (name.contains("慢车") || name.contains("普通") || name.contains("各站")
                    || name.toLowerCase(java.util.Locale.ROOT).contains("local"))) type="慢车";
            rows.add(new FuzhouSigns.Train(String.join("|",destination),type,arrival.number()+arrival.unit()));
        }
        long platform=entity.getPlatformId(ClientData.PLATFORMS,ClientData.DATA_CACHE);
        var line=platform==0?FuzhouService.at(world,pos):FuzhouService.forPlatform(platform,world.getTime(),preferred);
        int cars=start<schedules.size()?PidsXiamenRenderer.consistFor(entity,station,pos,schedules.get(start)):0;
        String name=line.stop(0);
        if(name.isBlank() && station!=null && station.name!=null) name=station.name;
        String ticker="乘坐地铁请先下后上，注意列车与站台之间的空隙。  绿色地铁，幸福穿梭";
        if (ad!=null && ad.text()!=null && !ad.text().getString().isBlank()) {
            boolean welcome=ad.text().getContent() instanceof net.minecraft.text.TranslatableTextContent t
                    && "ticker.mtrlte.ad_welcome".equals(t.getKey());
            ticker=welcome ? net.minecraft.text.Text.translatable("ticker.mtrlte.ad_welcome_fuzhou").getString()
                    : ad.text().getString();
        }
        var route=route(line);
        String clock=PidsXiamenRenderer.formatTime(world);
        if(binhai) {
            if(route.stops().isEmpty())route=new FuzhouSigns.Route("",0x209c9e,List.of(),0);
            long seconds=PidsXiamenSettings.localTime()?java.time.LocalTime.now().getSecond()
                    :Math.floorMod(world.getTimeOfDay(),24000L)*36L/10L%60;
            clock+=(seconds<10?":0":":")+seconds;
        }
        return new FuzhouSigns.Board(route,name,PidsXiamenRenderer.dateNow(world).toString(),
                clock,List.copyOf(rows),cars,ticker,binhai?line.changes():List.of());
    }
}
