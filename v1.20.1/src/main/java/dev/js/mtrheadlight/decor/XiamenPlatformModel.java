package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.xiamen.XiamenLine;
import dev.js.mtrheadlight.xiamen.XiamenPsdBlocks;
import dev.js.mtrheadlight.xiamen.XiamenPlatformDoorType;
import mtr.block.BlockPlatform;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

import java.util.function.Supplier;

/** Stationary floor decals, selected once during chunk meshing. No world data is changed. */
final class XiamenPlatformModel extends ForwardingBakedModel {
    private enum Marking {
        XIAMEN_PSD("xm_floor/psd", 226),
        XIAMEN_CLASSIC("xm_floor/psd_classic", 166),
        SHENZHEN("sz_floor/door", 256),
        FUZHOU("fz_floor/fz", 240),
        FUZHOU_APG("fz_floor/fz_apg", 192);

        final String prefix;
        final float shortDepth;

        Marking(String prefix, int shortDepth) {
            this.prefix = prefix;
            this.shortDepth = shortDepth / 256f;
        }
    }

    private final Sprite[][] prints;

    static void register() {
        ModelLoadingPlugin.register(loader -> {
            // Keep the sprite references local to this atlas generation.
            var decals = new Decals();
            loader.modifyModelAfterBake().register(ModelModifier.WRAP_PHASE, decals::wrap);
        });
    }

    private static final class Decals {
        private final EscalatorBake.Cache escalators=new EscalatorBake.Cache();
        private Sprite[][] sprites;

        BakedModel wrap(BakedModel model, ModelModifier.AfterBake.Context context) {
            if (model != null && context.id() instanceof ModelIdentifier rail && rail.getNamespace().equals("mtrlte")
                    && rail.getVariant().contains("slab_mount=true"))return RailBake.lower(model);
            if (model != null && context.id() instanceof ModelIdentifier part && part.getNamespace().equals("mtrlte")
                    && part.getPath().contains("_escalator_") && !part.getVariant().equals("inventory"))
                return escalators.bake(model, part.getPath(), part.getVariant());
            if (model == null || !(context.id() instanceof ModelIdentifier id)
                    || "inventory".equals(id.getVariant()) || !id.getPath().contains("platform")
                    || !(id.getNamespace().equals("mtr") || id.getNamespace().equals("mtrlte"))
                    || !(Registries.BLOCK.get(new Identifier(id.getNamespace(), id.getPath())) instanceof BlockPlatform))
                return model;
            if (sprites == null) {
                Marking[] styles = Marking.values();
                Sprite[][] loaded = new Sprite[styles.length][5];
                for (Marking style : styles) {
                    for (int side = 0; side < 5; side++) {
                        Identifier texture = new Identifier("mtrlte", "block/" + style.prefix + "_" + side);
                        loaded[style.ordinal()][side] = context.textureGetter().apply(
                                new SpriteIdentifier(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE, texture));
                    }
                }
                sprites = loaded;
            }
            return new XiamenPlatformModel(model, sprites);
        }
    }

    private XiamenPlatformModel(BakedModel model, Sprite[][] prints) {
        this.wrapped = model;
        this.prints = prints;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockRenderView world, BlockState state, BlockPos pos,
                               Supplier<Random> random, RenderContext context) {
        boolean low=RailHeight.bottom(state);
        int side = state.get(BlockPlatform.SIDE);
        Direction facing = state.get(Properties.HORIZONTAL_FACING);
        BlockPos above = pos.up();
        // 1 and 4 are the outside queue strips. They can also be over bare platform.
        Block owner = world.getBlockState(switch (side) {
            case 1 -> above.offset(facing.rotateYClockwise());
            case 4 -> above.offset(facing.rotateYCounterclockwise());
            default -> above;
        }).getBlock();
        // Older chunks can still have a nonzero queue side. Keep the platform edge stripe.
        if (side != 0 && XiamenPlatformDoorType.brtDoor(owner)) {
            context.pushTransform(quad -> Math.abs(quad.y(0)*16-(low?8.1f:16.1f)) > .001f || keepSurface(quad,low));
            try {
                super.emitBlockQuads(world, state, pos, random, context);
            } finally {
                context.popTransform();
            }
            return;
        }
        Marking marking = style(owner);
        if (marking == null) {
            super.emitBlockQuads(world, state, pos, random, context);
            return;
        }

        context.pushTransform(quad->keepSurface(quad,low));
        try {
            super.emitBlockQuads(world, state, pos, random, context);
        } finally {
            context.popTransform();
        }

        // Shenzhen's first footprint fits on the platform. Only the two outside
        // strips extend onto the next tile, and only if it can support a second print.
        float depth = marking.shortDepth;
        if (side != 0 && marking != Marking.FUZHOU_APG && (marking != Marking.SHENZHEN || side == 1 || side == 4)) {
            BlockPos next = pos.offset(facing.getOpposite());
            // The two halves of a Xiamen queue box share a bilingual caption.
            if (clearFloor(world, low, next) && (marking != Marking.XIAMEN_PSD || clearFloor(world, low, next.offset(
                    (side & 1) == 1 ? facing.rotateYClockwise() : facing.rotateYCounterclockwise()))))
                depth = 2;
        }
        emit(context.getEmitter(), prints[marking.ordinal()][side], facing, depth, low);
    }

    private static boolean clearFloor(BlockRenderView world, boolean low, BlockPos pos) {
        return (low?RailHeight.bottom(world.getBlockState(pos)):world.getBlockState(pos).isSideSolidFullSquare(world, pos, Direction.UP))
                && world.getBlockState(pos.up()).isAir();
    }

    private static Marking style(Block block) {
        if (XiamenPlatformDoorType.brtDoor(block) || !(block instanceof XiamenPsdBlocks.LineAware family)) return null;
        boolean full = XiamenPlatformDoorType.isFullHeightFamily(block);
        if (!full && !XiamenPlatformDoorType.isLowEscape(block) && !(block instanceof XiamenPsdBlocks.ApgDoor || block instanceof XiamenPsdBlocks.ApgGlass
                || block instanceof XiamenPsdBlocks.ApgEnd)) return null;
        if (family.line() == XiamenLine.FZ) return full ? Marking.FUZHOU : Marking.FUZHOU_APG;
        if (family.line() == XiamenLine.SZ) return Marking.SHENZHEN;
        return family.line()!=null && family.line().classicQueue()?Marking.XIAMEN_CLASSIC:Marking.XIAMEN_PSD;
    }

    // MTR and marble platform arrow planes are at 16.1. Marble and MTR also
    // have a separate yellow line at 16.05859 and 16.05. Keep the RCC tile at 16.025.
    private static boolean keepSurface(MutableQuadView quad,boolean low) {
        float y = quad.y(0) * 16 + (low?8:0);
        if (Math.abs(y - 16.1f) > .001f && Math.abs(y - 16.05859f) > .001f
                && Math.abs(y - 16.05f) > .001f) return true;
        for (int i = 1; i < 4; i++) if (Math.abs(quad.y(i) - quad.y(0)) > .00001f) return true;
        return false;
    }

    // Each texture covers one block across the platform and two blocks in depth.
    // Rotate the geometry, never mirror the artwork or reverse its lettering.
    private static void emit(QuadEmitter q, Sprite sprite, Direction facing, float depth, boolean low) {
        for (int i = 0; i < 4; i++) {
            float u = i < 2 ? 0 : 1;
            float v = i == 1 || i == 2 ? depth : 0;
            float x = switch (facing) {
                case EAST -> 1 - v;
                case SOUTH -> 1 - u;
                case WEST -> v;
                default -> u;
            };
            float z = switch (facing) {
                case EAST -> u;
                case SOUTH -> 1 - v;
                case WEST -> 1 - u;
                default -> v;
            };
            q.pos(i, x, (low?.5f:1) + .1f / 16, z).uv(i, u, v * .5f);
        }
        q.nominalFace(Direction.UP).color(-1, -1, -1, -1)
                .spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED).emit();
    }
}
