package dev.js.mtrheadlight.xiamen.pids;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

import mtr.client.ClientData;
import mtr.data.ScheduleEntry;
import mtr.data.Station;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import dev.js.mtrheadlight.xiamen.pids.RegionalPidsPainter.Board;
import dev.js.mtrheadlight.xiamen.pids.RegionalPidsPainter.Train;

final class RegionalPids {
    private RegionalPids() {}
    private static BufferedImage szLogo, fzLogo;
    private static int generation;

    static void reload() {
        szLogo = fzLogo = null;
        generation++;
    }

    private static BufferedImage logo(boolean sz) {
        BufferedImage result = sz ? szLogo : fzLogo;
        if (result != null) return result;
        var file = new Identifier("mtrlte", "textures/block/" + (sz ? "shenzhen_new" : "fuzhou") + "_logo.png");
        try (var in = MinecraftClient.getInstance().getResourceManager().open(file)) {
            result = ImageIO.read(in);
        } catch (IOException ignored) {
            return null;
        }
        if (sz) szLogo = result;
        else fzLogo = result;
        return result;
    }

    private static String stationName(String name) {
        if (name.isBlank() || name.endsWith("方向")) return name;
        if (PidsXiamenSettings.hideStationSuffix()) return name.endsWith("站") ? name.substring(0,name.length()-1) : name;
        return name.endsWith("站") ? name : name + "站";
    }

    static Identifier texture(World world, Station station, Set<Long> targets, PidsXiamenBlock.Kind kind,
                              int page, List<ScheduleEntry> entries, String clock, String date, int cars, boolean showAd) {
        // Share both faces and all displays showing the same platform page. Ads are a separate layer.
        boolean sz = kind == PidsXiamenBlock.Kind.SHENZHEN;
        String key = kind.id()+"_"+(station == null ? 0 : station.id)+"_"+targets+"_"+page+(sz && showAd ? "_ad" : "");
        var texture = PsdLcdTextures.acquire(key, RegionalPidsPainter.WIDTH, RegionalPidsPainter.HEIGHT);
        if (texture == null) return kind.screenTexture();
        if (texture.regionalBoard != null && texture.generation == generation && !PsdLcdTextures.mayPaint(key,250)) return texture.id;
        List<Train> trains = new ArrayList<>(kind.rows());
        String routeName = "";
        int color = 0x087348;
        for (int i=0; i<kind.rows(); i++) {
            int index = page * kind.rows() + i;
            if (index < 0 || index >= entries.size()) break;
            var entry = entries.get(index);
            var route = ClientData.DATA_CACHE.routeIdMap.get(entry.routeId);
            if (route == null) continue;
            String line = PidsXiamenRenderer.firstPart(route.name);
            if (i == 0) {
                routeName = line;
                color = route.color & 0xffffff;
            }
            var dest = PidsXiamenRenderer.destinations(route, entry);
            var countdown = PidsXiamenRenderer.countdown(entry);
            boolean express = line.contains("快车") || line.contains("快車")
                    || line.toLowerCase(java.util.Locale.ROOT).contains("express");
            trains.add(new Train(stationName(dest[0]),dest[1],countdown.number(),countdown.unit(),express));
        }
        String name = station == null ? "" : stationName(PidsXiamenRenderer.firstPart(station.name));
        int weather = !sz ? 0 : world.isThundering() ? 2 : world.isRaining() ? 1 : 0;
        Board board = new Board(sz,name,routeName,color,date,clock,weather,
                Math.min(cars,PidsXiamenConsist.MAX_CARS),trains);
        if (texture.generation != generation || !board.equals(texture.regionalBoard)) {
            PsdLcdTextures.upload(texture,RegionalPidsPainter.paint(board,PsdLcdTypeface.cjk(),logo(sz),showAd));
            texture.regionalBoard = board;
            texture.generation = generation;
        }
        return texture.id;
    }
}
