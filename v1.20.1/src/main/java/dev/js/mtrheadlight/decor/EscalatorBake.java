package dev.js.mtrheadlight.decor;

import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BasicBakedModel;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Applied once per block model on resource reload. Never modify shared MTR vertices. */
public final class EscalatorBake {
    private EscalatorBake() {}

    /** Shared by equivalent model variants for one resource reload only. */
    public static final class Cache {
        private record Key(BakedModel base, String path, String facing, int bridge, String end) {}
        private final java.util.concurrent.ConcurrentMap<Key,BakedModel> meshes=new java.util.concurrent.ConcurrentHashMap<>();
        public BakedModel bake(BakedModel base,String path,String variant) {
            if(!variant.startsWith("bridge=") || variant.startsWith("bridge=0,"))return apply(base,path,variant);
            int offset=variant.indexOf("facing=")+7;
            var key=new Key(base,path,variant.substring(offset,variant.indexOf(',',offset)),
                    Integer.parseInt(variant.substring(7,variant.indexOf(','))),
                    path.endsWith("_side") && variant.contains("orientation=landing_")?
                            (variant.contains("landing_top")?"top":"bottom"):"");
            return meshes.computeIfAbsent(key,k->apply(base,path,variant));
        }
    }

    public static BakedModel apply(BakedModel base, String path, String variant) {
        float shift=path.startsWith("lowered_")?-.5f:0;
        boolean halfHeight = shift!=0 || path.startsWith("raised_");
        boolean panel = path.endsWith("metal_escalator_side");
        if (!halfHeight && !panel) return base;
        int bridge=0;
        String orientation = "", facing = "";
        for (String key : variant.split(",")) {
            if (key.startsWith("bridge=")) bridge=Integer.parseInt(key.substring(7));
            if (key.startsWith("orientation=")) orientation = key.substring(12);
            if (key.startsWith("facing=")) facing = key.substring(7);
        }
        boolean slope = orientation.equals("slope") || orientation.equals("transition_top");
        boolean landing = orientation.startsWith("landing_");
        if (!halfHeight && orientation.equals("flat")) return base;
        Random random = Random.create(0);
        List<BakedQuad> quads = new ArrayList<>(base.getQuads(null, null, random));
        var faces = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) {
            // After shifting, faces previously on the top or bottom boundary are inside the cell.
            quads.addAll(base.getQuads(null, side, random));
            faces.put(side, List.of());
        }
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad original = quads.get(i);
            int[] data = original.getVertexData().clone();
            for (int index = 0; index < data.length; index += data.length / 4) {
                float y = Float.intBitsToFloat(data[index+1]);
                if (bridge!=0) {
                    float x=Float.intBitsToFloat(data[index]),z=Float.intBitsToFloat(data[index+2]);
                    double t=switch(facing){case "east"->x;case "west"->1-x;case "south"->z;default->1-z;};
                    if(panel && landing && y*16>=2.799f && (orientation.equals("landing_top")?t>.5:t<.5)) {
                        float arc=Math.min(1,Math.abs(y*16-9.4f)/6.6f);
                        double scale=(1.45+4.55*Math.sqrt(1-arc*arc))/6;
                        t=.5+(t-.5)*scale;
                        int axis=index+(facing.equals("east")||facing.equals("west")?0:2);
                        data[axis]=Float.floatToRawIntBits((float)(facing.equals("east")||facing.equals("south")?t:1-t));
                    }
                    y+=StationEscalator.lift(bridge,t)+shift;
                    if(path.endsWith("_step")) {
                        float bottom=(float)Math.min(0,1+shift+StationEscalator.lift(bridge,t)-1./16);
                        y=Float.intBitsToFloat(data[index+1])==0?bottom:Math.max(y,bottom);
                    }
                    // Follow the belt underside across the complete ramp, including the midpoint.
                    if(panel && Float.intBitsToFloat(data[index+1])<0)y-=.07f;
                } else if (halfHeight && !panel) {
                    y = path.endsWith("_step") && y==0 && !slope?0:y+shift;
                    // Keep the landing casing out of a solid supporting block.
                    if (!slope && path.endsWith("_step")) y = Math.max(0, y);
                } else {
                    float x = Float.intBitsToFloat(data[index]);
                    float z = Float.intBitsToFloat(data[index+2]);
                    float rise = switch (facing) {
                        case "east" -> x - .5f;
                        case "west" -> .5f - x;
                        case "south" -> z - .5f;
                        default -> .5f - z;
                    };
                    if (orientation.equals("flat")) rise = 0;
                    if (orientation.equals("transition_bottom")) rise = Math.max(0, rise);
                    if (orientation.equals("transition_top")) rise = Math.min(0, rise);
                    if (landing) {
                        // Model the return as a semicircle on the outer end of both landing panels.
                        float t = Math.min(1, Math.abs(y*16-9.4f)/6.6f);
                        boolean top = orientation.equals("landing_top");
                        if (y*16 >= 2.799f && (top ? rise > 0 : rise < 0)) {
                            int axis = index + (facing.equals("east") || facing.equals("west") ? 0 : 2);
                            float coord = Float.intBitsToFloat(data[axis]);
                            float scale = (1.45f+4.55f*(float)Math.sqrt(1-t*t))/6f;
                            data[axis] = Float.floatToRawIntBits(.5f+(coord-.5f)*scale);
                        }
                    } else {
                        if(y<-.0001f)y=rise-1.0f;
                        else y+=rise;
                    }
                    if (halfHeight) y+=shift;
                }
                data[index+1] = Float.floatToRawIntBits(y);
            }
            quads.set(i, new BakedQuad(data, original.getColorIndex(), original.getFace(), original.getSprite(), original.hasShade()));
        }
        return new BasicBakedModel(List.copyOf(quads), faces, base.useAmbientOcclusion(), base.hasDepth(),
                base.isSideLit(), base.getParticleSprite(), base.getTransformation(), base.getOverrides());
    }
}

