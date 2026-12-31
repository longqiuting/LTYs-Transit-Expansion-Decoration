package dev.js.mtrheadlight.forge.platform;

import dev.js.mtrheadlight.decor.RailHeight;

import dev.js.mtrheadlight.xiamen.XiamenLine;
import dev.js.mtrheadlight.xiamen.XiamenPlatformDoorType;
import dev.js.mtrheadlight.xiamen.XiamenPsdBlocks;
import mtr.block.BlockPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Select a floor decal at chunk rebuild time. Each model reload creates a fresh sprite cache. */
public final class PlatformDecals extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> HIDE_ARROWS = new ModelProperty<>();
    private static final ModelProperty<BakedQuad> PRINT = new ModelProperty<>();
    private record Key(String prefix, int side, Direction facing, int depth, boolean low) {}
    private final ConcurrentHashMap<Key, BakedQuad> cache;

    private PlatformDecals(BakedModel base, ConcurrentHashMap<Key, BakedQuad> cache) {
        super(base);
        this.cache = cache;
    }

    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var cache = new ConcurrentHashMap<Key, BakedQuad>();
        var escalators = new dev.js.mtrheadlight.decor.EscalatorBake.Cache();
        event.getModels().replaceAll((key, model) -> {
            if (key instanceof ModelResourceLocation rail && rail.getNamespace().equals("mtrlte")
                    && rail.getVariant().contains("slab_mount=true"))return dev.js.mtrheadlight.decor.RailBake.lower(model);
            if (key instanceof ModelResourceLocation part && part.getNamespace().equals("mtrlte")
                    && part.getPath().contains("_escalator_") && !part.getVariant().equals("inventory"))
                return escalators.bake(model, part.getPath(), part.getVariant());
            if (key instanceof ModelResourceLocation id && !id.getVariant().equals("inventory")
                    && id.getPath().contains("platform") && (id.getNamespace().equals("mtr") || id.getNamespace().equals("mtrlte"))
                    && BuiltInRegistries.BLOCK.get(new ResourceLocation(id.getNamespace(), id.getPath())) instanceof BlockPlatform)
                return new PlatformDecals(model, cache);
            return model;
        });
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData input) {
        var base = super.getModelData(world, pos, state, input);
        if (!state.hasProperty(BlockPlatform.SIDE) || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return base;
        boolean low=RailHeight.bottom(state);
        int side = state.getValue(BlockPlatform.SIDE);
        if (side < 0 || side > 4) return base;
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockPos above = pos.above();
        Block block = world.getBlockState(switch (side) {
            case 1 -> above.relative(facing.getClockWise());
            case 4 -> above.relative(facing.getCounterClockWise());
            default -> above;
        }).getBlock();
        if (XiamenPlatformDoorType.brtDoor(block)) return side == 0 ? base : base.derive().with(HIDE_ARROWS, true).build();
        if (!(block instanceof XiamenPsdBlocks.LineAware family)) return base;
        boolean full = XiamenPlatformDoorType.isFullHeightFamily(block);
        if (!full && !XiamenPlatformDoorType.isLowEscape(block) && !(block instanceof XiamenPsdBlocks.ApgDoor || block instanceof XiamenPsdBlocks.ApgGlass
                || block instanceof XiamenPsdBlocks.ApgEnd)) return base;
        boolean sz = family.line() == XiamenLine.SZ;
        boolean fz = family.line() == XiamenLine.FZ;
        boolean classic=family.line()!=null && family.line().classicQueue();
        String prefix = sz ? "sz_floor/door" : fz ? (full ? "fz_floor/fz" : "fz_floor/fz_apg") : classic ? "xm_floor/psd_classic" : "xm_floor/psd";
        int depth = sz ? 256 : fz ? (full ? 240 : 192) : classic ? 166 : 226;
        if (side != 0 && (!fz || full) && (!sz || side == 1 || side == 4)) {
            BlockPos next = pos.relative(facing.getOpposite());
            if (clear(world, low, next) && (sz || fz || classic || clear(world, low, next.relative(
                    (side & 1) == 1 ? facing.getClockWise() : facing.getCounterClockWise())))) depth = 512;
        }
        Key key = new Key(prefix, side, facing, depth, low);
        return base.derive().with(PRINT, cache.computeIfAbsent(key, PlatformDecals::bake)).build();
    }

    private static boolean clear(BlockAndTintGetter world, boolean low, BlockPos pos) {
        return (low?RailHeight.bottom(world.getBlockState(pos)):world.getBlockState(pos).isFaceSturdy(world, pos, Direction.UP)) && world.getBlockState(pos.above()).isAir();
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction face, RandomSource random, ModelData data, RenderType layer) {
        var original = super.getQuads(state, face, random, data, layer);
        BakedQuad decal = data.get(PRINT);
        if (decal == null && !Boolean.TRUE.equals(data.get(HIDE_ARROWS))) return original;
        var result = new ArrayList<BakedQuad>(original.size() + 1);
        for (var quad : original) {
            int[] v = quad.getVertices();
            float y = Float.intBitsToFloat(v[1]) * 16 + (state!=null && RailHeight.bottom(state)?8:0);
            if ((Math.abs(y-16.1f)<.001f || decal != null && (Math.abs(y-16.05859f)<.001f || Math.abs(y-16.05f)<.001f))
                    && v[1]==v[9] && v[1]==v[17] && v[1]==v[25]) continue;
            result.add(quad);
        }
        if (face == null && decal != null) result.add(decal);
        return result;
    }

    private static BakedQuad bake(Key key) {
        var sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(new ResourceLocation("mtrlte", "block/" + key.prefix + "_" + key.side));
        int[] data = new int[32];
        for (int i = 0; i < 4; i++) {
            float u = i < 2 ? 0 : 1;
            float v = (i == 1 || i == 2) ? key.depth / 256f : 0;
            float x = switch (key.facing) { case EAST -> 1-v; case SOUTH -> 1-u; case WEST -> v; default -> u; };
            float z = switch (key.facing) { case EAST -> u; case SOUTH -> 1-v; case WEST -> 1-u; default -> v; };
            int k = i*8;
            data[k] = Float.floatToRawIntBits(x);
            data[k+1] = Float.floatToRawIntBits((key.low?.5f:1)+.1f/16);
            data[k+2] = Float.floatToRawIntBits(z);
            data[k+3] = -1;
            data[k+4] = Float.floatToRawIntBits(sprite.getU(u*16));
            data[k+5] = Float.floatToRawIntBits(sprite.getV(v*8));
            data[k+7] = 127 << 8;
        }
        return new BakedQuad(data, -1, Direction.UP, sprite, true);
    }
}
