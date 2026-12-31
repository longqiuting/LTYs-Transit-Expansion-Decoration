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
        private record Key(BakedModel base, String path, String facing, int bridge, String section, boolean left) {}
        private final java.util.concurrent.ConcurrentMap<Key,BakedModel> meshes=new java.util.concurrent.ConcurrentHashMap<>();
        public BakedModel bake(BakedModel base,String path,String variant) {
            if(!variant.startsWith("bridge=") || variant.startsWith("bridge=0,"))return apply(base,path,variant);
            int offset=variant.indexOf("facing=")+7;
            var key=new Key(base,path,variant.substring(offset,variant.indexOf(',',offset)),
                    Integer.parseInt(variant.substring(7,variant.indexOf(','))),
                    variant.substring(variant.indexOf("orientation="),variant.indexOf(",side=")),variant.contains("side=left"));
            return meshes.computeIfAbsent(key,k->apply(base,path,variant));
        }
    }

    public static BakedModel apply(BakedModel base, String path, String variant) {
        float shift=path.startsWith("lowered_")?-.5f:0;
        boolean halfHeight = shift!=0 || path.startsWith("raised_");
        boolean panel = path.endsWith("metal_escalator_side");
        boolean step = path.endsWith("_step");
        int bridge=0;
        String orientation = "", facing = "";
        for (String key : variant.split(",")) {
            if (key.startsWith("bridge=")) bridge=Integer.parseInt(key.substring(7));
            if (key.startsWith("orientation=")) orientation = key.substring(12);
            if (key.startsWith("facing=")) facing = key.substring(7);
        }
        boolean landing = orientation.startsWith("landing_");
        boolean fromSlope = orientation.equals("slope") || orientation.equals("transition_top");
        boolean toSlope = orientation.equals("slope") || orientation.equals("transition_bottom");
        boolean casing = step && (bridge!=0 || fromSlope || toSlope);
        if (!halfHeight && !casing && (!panel || orientation.equals("flat"))) return base;
        Random random = Random.create(0);
        List<BakedQuad> quads = new ArrayList<>(base.getQuads(null, null, random));
        var faces = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) {
            // After shifting, faces previously on the top or bottom boundary are inside the cell.
            quads.addAll(base.getQuads(null, side, random));
            faces.put(side, List.of());
        }
        var skin=base.getParticleSprite();
        var output=new ArrayList<BakedQuad>(quads.size()+8);
        boolean xAxis=facing.equals("east") || facing.equals("west");
        boolean positive=facing.equals("east") || facing.equals("south");
        for (BakedQuad original : quads) {
            // Keep the moving tread sprites (including SmoothLift's markers). Only
            // replace the static MTR sheet metal, never the shared source mesh.
            if (casing && skin!=null && original.getSprite()==skin) continue;
            int[] data = original.getVertexData().clone();
            if(!step && !panel && orientation.equals("transition_top") && bridge==0 && deepSkirt(data)) continue;
            for (int index = 0; index < data.length; index += data.length / 4) {
                float y = Float.intBitsToFloat(data[index+1]);
                int axis=index+(xAxis?0:2);
                float coord=Float.intBitsToFloat(data[axis]);
                float t=positive?coord:1-coord;
                if (panel && landing && y*16>=2.799f && (orientation.equals("landing_top")?t>.5f:t<.5f)) {
                    float arc=Math.min(1,Math.abs(y*16-9.4f)/6.6f);
                    float scale=(1.45f+4.55f*(float)Math.sqrt(1-arc*arc))/6;
                    t=.5f+(t-.5f)*scale;
                    data[axis]=Float.floatToRawIntBits(positive?t:1-t);
                }
                if(bridge!=0) {
                    y+=StationEscalator.lift(bridge,t);
                    if(step && fromSlope)y-=1-t;
                    if(!step)y+=(fromSlope?-.5f*(1-t):0)+(toSlope?.5f*t:0);
                } else if(panel && !landing) {
                    // The small negative offset on the panel is a seam allowance,
                    // not a request to extend the skirt by an entire block.
                    if(fromSlope)y+=Math.min(0,t-.5f);
                    if(toSlope)y+=Math.max(0,t-.5f);
                }
                if(step && !casing && Math.abs(y)<1e-5f)y=0; // 90-degree model rotations leave small rounding errors.
                else y+=shift;
                data[index+1] = Float.floatToRawIntBits(y);
            }
            output.add(new BakedQuad(data,original.getColorIndex(),original.getFace(),original.getSprite(),original.hasShade()));
        }
        if(casing && skin!=null) {
            new EscalatorCasing(output,skin,Direction.byName(facing),variant.contains("side=left"),
                    shift,bridge,fromSlope,toSlope).build(orientation);
        }
        return new BasicBakedModel(List.copyOf(output), faces, base.useAmbientOcclusion(), base.hasDepth(),
                base.isSideLit(), base.getParticleSprite(), base.getTransformation(), base.getOverrides());
    }

    // The original glass top transition includes a vertical patch down to -16.
    // The new continuous casing already closes this space.
    private static boolean deepSkirt(int[] data) {
        boolean cap=true;
        for(int i=1;i<data.length;i+=data.length/4) {
            float y=Float.intBitsToFloat(data[i]);
            if(y<=-.999f)return true;
            if(Math.abs(y)>1e-5f)cap=false;
        }
        return cap;
    }
}
