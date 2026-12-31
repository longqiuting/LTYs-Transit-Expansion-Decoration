package dev.js.mtrheadlight.decor;

import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BasicBakedModel;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/** Translate each baked rail once, without mutating the shared full-height model. */
public final class RailBake {
    private RailBake() {}
    public static BakedModel lower(BakedModel base) {
        Random random = Random.create(0);
        List<BakedQuad> quads = new ArrayList<>(base.getQuads(null, null, random));
        var faces = new EnumMap<Direction, List<BakedQuad>>(Direction.class);
        for (Direction side : Direction.values()) {
            // After shifting, faces previously on the top or bottom boundary are inside the cell.
            quads.addAll(base.getQuads(null, side, random));
            faces.put(side, List.of());
        }
        if(quads.isEmpty())return base;
        var output=new ArrayList<BakedQuad>(quads.size());
        for(var original:quads){
            var data=original.getVertexData().clone();
            for(int i=1;i<data.length;i+=data.length/4)data[i]=Float.floatToRawIntBits(Float.intBitsToFloat(data[i])-.5f);
            output.add(new BakedQuad(data,original.getColorIndex(),original.getFace(),original.getSprite(),original.hasShade()));
        }
        return new BasicBakedModel(List.copyOf(output), faces, base.useAmbientOcclusion(), base.hasDepth(),
                base.isSideLit(), base.getParticleSprite(), base.getTransformation(), base.getOverrides());
    }

}
