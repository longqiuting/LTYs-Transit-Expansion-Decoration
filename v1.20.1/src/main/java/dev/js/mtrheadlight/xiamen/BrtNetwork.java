package dev.js.mtrheadlight.xiamen;

import java.util.*;
import mtr.client.ClientData;
import mtr.data.Station;
import dev.js.mtrheadlight.xiamen.pids.FuzhouSigns.Transfer;

/** A station-id join, limited to direct interchanges of the displayed service. */
final class BrtNetwork {
    private record Cache(long until, List<BrtSigns.Route> routes, String key) {}
    record Page(List<BrtSigns.Route> routes,String key) {}
    private static final Map<String,Cache> cache=new HashMap<>();
    static void clear(){cache.clear();}
    static Page at(long platform,FuzhouService.Line line,long now,int services) {
        String key=platform+"/"+line.key();
        Cache entry=cache.get(key);
        if(entry==null || now>=entry.until || now+80<entry.until){
            var routes=collect(platform,line);
            entry=new Cache(now+80,routes,Integer.toHexString(routes.hashCode()));
            if(cache.size()>=128)cache.clear();
            cache.put(key,entry);
        }
        int n=entry.routes.size();
        // Reserve one lane on each side of the trunk so a junction never crosses an unrelated service.
        if(n<=3)return new Page(entry.routes,entry.key);
        int page=Math.floorMod(now/160L/services,n/2),start=1+2*page;
        var rows=new ArrayList<BrtSigns.Route>();rows.add(entry.routes.get(0));
        rows.addAll(entry.routes.subList(start,Math.min(start+2,n)));
        return new Page(rows,entry.key+"_"+page);
    }
    private static List<BrtSigns.Route> collect(long platform,FuzhouService.Line line){
        var base=new BrtSigns.Route(line.name(),line.rgb(),line.stops(),line.current(),line.changes());
        var stationIndex=new HashMap<Long,Integer>();
        var data=ClientData.DATA_CACHE;
        var names=new HashMap<String,Integer>();
        for(int i=0;i<line.stops().size();i++)names.putIfAbsent(line.stops().get(i),i);
        for(var route:ClientData.ROUTES){
            if(route.isHidden || (route.color&0xffffff)!=line.rgb() || route.platformIds.stream().noneMatch(p->p.platformId==platform))continue;
            for(var part:route.platformIds){
                Station station=data.platformIdToStation.get(part.platformId);
                if(station==null || !names.containsKey(station.name))continue;
                int k=names.get(station.name);
                stationIndex.put(station.id,k);
                for(var link:data.getConnectingStationsIncludingThisOne(station))stationIndex.putIfAbsent(link.id,k);
            }
        }
        var rows=new ArrayList<BrtSigns.Route>();rows.add(base);
        var seen=new HashSet<List<?>>();
        for(var route:ClientData.ROUTES){
            if(route.isHidden || route.name==null || route.name.isBlank())continue;
            int rgb=route.color&0xffffff;
            if(rgb==line.rgb() && route.name.equals(line.name()))continue;
            var stops=new ArrayList<String>();var links=new ArrayList<Transfer>();
            for(var part:route.platformIds){
                Station station=data.platformIdToStation.get(part.platformId);
                if(station==null || station.name==null)continue;
                Integer joint=stationIndex.get(station.id);
                if(joint==null && stationIndex.isEmpty() && line.changes().stream().anyMatch(c->c.rgb()==rgb && c.name().equals(route.name) && line.stops().get(c.index()).equals(station.name)))joint=names.get(station.name);
                if(joint!=null)links.add(new Transfer(stops.size(),line.rgb(),line.stops().get(joint)));
                stops.add(station.name);
            }
            if(links.isEmpty() || stops.size()<2)continue;
            var reversed=new ArrayList<>(stops);Collections.reverse(reversed);
            if(rgb==line.rgb() && (stops.equals(line.stops()) || reversed.equals(line.stops())))continue;
            if(!seen.add(List.of(route.name,rgb,stops)))continue;
            seen.add(List.of(route.name,rgb,reversed));
            rows.add(new BrtSigns.Route(route.name,rgb,List.copyOf(stops),-1,List.copyOf(links)));
        }
        rows.subList(1,rows.size()).sort(Comparator.comparing(BrtSigns.Route::name).thenComparingInt(BrtSigns.Route::rgb).thenComparing(r->r.stops().toString()));
        return List.copyOf(rows);
    }
}
