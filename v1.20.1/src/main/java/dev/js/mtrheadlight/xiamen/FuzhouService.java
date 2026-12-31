package dev.js.mtrheadlight.xiamen;

import mtr.client.ClientData;
import dev.js.mtrheadlight.xiamen.pids.FuzhouSigns.Transfer;
import mtr.data.RailwayData;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;

/** Render-thread snapshots shared by the moving doors, return glass and both signs. */
public final class FuzhouService {
    private FuzhouService() {}
    public record Line(String name, int rgb, List<String> stops, int current, String variant,
                       String platform, List<Transfer> changes, String key, int transferPages) {
        Line(String name,int rgb,List<String> stops,int current,String variant,String platform,List<Transfer> changes) {
            this(name,rgb,stops,current,variant,platform,changes,
                    Integer.toHexString(Objects.hash(name,rgb,stops,current,platform,changes)),pages(stops.size(),changes));
        }
        private static int pages(int size,List<Transfer> changes) {
            if(changes.size()<=10)return 1;
            int[] count=new int[size];int max=1;
            for(var t:changes)max=Math.max(max,++count[t.index()]);
            return (max+9)/10;
        }
        List<Transfer> transfers(int page) {
            if(transferPages<=1)return changes;
            int[] counts=new int[stops.size()];
            for(var t:changes)counts[t.index()]++;
            int[] n=new int[stops.size()];
            List<Transfer> result=new ArrayList<>();
            for(var t:changes) {
                int i=t.index();
                if(n[i]++/10==page%((counts[i]+9)/10))result.add(t);
            }
            return result;
        }
        // The default green is only a glass/graphics fallback, never a platform fascia colour.
        // read() filters out route records without station details. Black is a valid RGB value.
        int fasciaColor() { return stops.isEmpty() ? -1 : rgb & 0xffffff; }
        public String stop(int offset) {
            int index = current + offset;
            return index >= 0 && index < stops.size() ? stops.get(index) : "";
        }
    }
    private static final Line EMPTY = new Line("",0x079450,List.of(),0,"_fz/79450","",List.of());
    private record Location(long expires, long id) {}
    private record Service(long expires, List<Line> lines) {}
    private static final Map<Long,Location> POSITIONS = new HashMap<>();
    private static final Map<Long,Service> SERVICES = new HashMap<>();
    private static final LinkedHashMap<Identifier, NativeImageBackedTexture> IMAGES =
            new LinkedHashMap<>(64,.75f,true);
    private static java.lang.ref.WeakReference<World> owner = new java.lang.ref.WeakReference<>(null);

    public static void clear() {
        dev.js.mtrheadlight.xiamen.pids.FuzhouDisplay.clear();
        BrtNetwork.clear();PanelRouteScreen.clear();
        POSITIONS.clear();
        SERVICES.clear();
        var manager = MinecraftClient.getInstance().getTextureManager();
        IMAGES.keySet().forEach(manager::destroyTexture);
        IMAGES.clear();
    }

    static Line fixed(World world,BlockPos pos,PanelSelection choice){
        ensureWorld(world);
        if(choice.route()!=0){
            var line=PanelRouteScreen.resolve(choice.route(),choice.platform(),world.getTime());
            return line==null?EMPTY:line;
        }
        var lines=linesForPlatform(platformAt(world,pos),world.getTime());
        return lines.isEmpty()?EMPTY:lines.get(0);
    }
    public static Line at(World world, BlockPos pos) {
        return forPlatform(platformAt(world,pos),world.getTime(),null);
    }

    static void ensureWorld(World world) {
        if (owner.get() != world) {
            clear();
            owner = new java.lang.ref.WeakReference<>(world);
        }
    }
    static long platformAt(World world, BlockPos pos) {
        ensureWorld(world);
        long now = world.getTime();
        long key = pos.asLong();
        Location p = POSITIONS.get(key);
        if (p == null || now >= p.expires) {
            if (POSITIONS.size() >= 4096) POSITIONS.clear();
            long id = RailwayData.getClosePlatformId(ClientData.PLATFORMS, ClientData.DATA_CACHE, pos);
            p = new Location(now + (id == 0 ? 20 : 80) + (key & 7), id);
            POSITIONS.put(key,p);
        }
        return p.id;
    }

    public static Line forPlatform(long id,long now,String preferred) {
        var lines=linesForPlatform(id,now);
        if (lines.isEmpty()) return EMPTY;
        if (preferred != null) for (Line line : lines) if (line.name.equals(preferred)) return line;
        return lines.get(Math.floorMod(now/160L,lines.size()));
    }

    static List<Line> linesForPlatform(long id,long now) {
        if(id==0) return List.of();
        Service service = SERVICES.get(id);
        if (service == null || now >= service.expires) {
            if (SERVICES.size() >= 256) SERVICES.clear();
            service = new Service(now+20,read(id));
            SERVICES.put(id,service);
        }
        return service.lines;
    }

    private static List<Line> read(long id) {
        var details = ClientData.DATA_CACHE.requestPlatformIdToRoutes(id);
        if (details == null || details.isEmpty()) return List.of();
        var platform=ClientData.DATA_CACHE.platformIdMap.get(id);
        String number=platform==null?"":Objects.toString(platform.name,"").trim();
        List<Line> lines = new ArrayList<>();
        for (var d : details) {
            if (d == null || d.stationDetails == null || d.stationDetails.isEmpty()) continue;
            // These records are already scoped to the exact platform, including branches
            // with identical display names. Avoid a scan of ClientData.ROUTES for each door.
            int rgb = d.routeColor & 0xffffff;
            List<String> stops = new ArrayList<>();
            List<Transfer> changes=new ArrayList<>();
            for (var station : d.stationDetails) {
                stops.add(station == null || station.stationName == null ? "" : station.stationName);
                if(station==null || station.interchangeRoutes==null)continue;
                for(var link:station.interchangeRoutes){
                    if(link==null || link.name==null || link.name.isBlank() || (link.color&0xffffff)==rgb && link.name.equals(d.routeName))continue;
                    var change=new Transfer(stops.size()-1,link.color&0xffffff,link.name);
                    if(!changes.contains(change))changes.add(change);
                }
            }
            int index = Math.max(0,Math.min(stops.size()-1,d.currentStationIndex));
            lines.add(new Line(Objects.toString(d.routeName,""),rgb,List.copyOf(stops),index,
                    "_fz/"+Integer.toHexString(rgb),number,List.copyOf(changes)));
        }
        lines.sort(Comparator.comparingInt(Line::rgb).thenComparing(Line::name));
        return lines;
    }

    static String variant(World world,BlockPos pos) { return at(world,pos).variant; }

    public static Identifier sign(String key, Supplier<java.awt.image.BufferedImage> paint) {
        return texture(key, () -> {
            var img = paint.get();
            if(img==null)return null;
            int w=img.getWidth(), h=img.getHeight();
            NativeImage tex=new NativeImage(w,h,false);
            for(int y=0;y<h;y++) for(int x=0;x<w;x++) {
                int pixel=img.getRGB(x,y);
                tex.setColor(x,y,(pixel & 0xff00ff00) | ((pixel & 255)<<16) | ((pixel>>>16)&255));
            }
            return tex;
        });
    }

    static Identifier texture(String path,Supplier<NativeImage> pixels) {
        var id = new Identifier("mtrlte","dynamic/fuzhou/"+path);
        var manager = MinecraftClient.getInstance().getTextureManager();
        var hit = IMAGES.get(id);
        if (hit != null && manager.getTexture(id) == hit) return id;
        if (IMAGES.size() >= 128) {
            Identifier oldest = IMAGES.keySet().iterator().next();
            IMAGES.remove(oldest);
            manager.destroyTexture(oldest);
        }
        var bitmap=pixels.get();
        if(bitmap==null)return null;
        var texture = new NativeImageBackedTexture(bitmap);
        manager.registerTexture(id,texture);
        IMAGES.put(id,texture);
        return id;
    }

    static String door(String formatted,String variant) {
        boolean locked = variant.endsWith("_locked");
        String filename = formatted.substring(formatted.lastIndexOf('/')+1)
                .replace(".png",locked ? "_fz_locked.png" : "_fz.png");
        String color = variant.substring(4, locked ? variant.length()-"_locked".length() : variant.length());
        return texture("door/"+color+"/"+filename, () -> {
            var asset = new Identifier("mtrlte","textures/entity/psd/"+filename);
            try (var in = MinecraftClient.getInstance().getResourceManager().open(asset)) {
                NativeImage image = NativeImage.read(in);
                int rgb = Integer.parseInt(color,16);
                int abgr = ((rgb & 255)<<16) | (rgb & 0xff00) | (rgb>>16);
                for (int y=0;y<image.getHeight();y++) for (int x=0;x<image.getWidth();x++) {
                    int p = image.getColor(x,y);
                    if ((p & 0xffffff) == 0xff00ff) image.setColor(x,y,(p & 0xff000000) | abgr);
                }
                return image;
            } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        }).toString();
    }
}
