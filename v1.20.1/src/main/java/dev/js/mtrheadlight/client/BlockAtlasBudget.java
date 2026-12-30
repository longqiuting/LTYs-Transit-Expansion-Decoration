package dev.js.mtrheadlight.client;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.mixin.vanilla.SpriteImageAccess;
import net.minecraft.client.resource.metadata.AnimationResourceMetadata;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.client.texture.TextureStitcher;
import net.minecraft.client.texture.TextureStitcherCannotFitException;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Client reload only. Never resize a file, a standalone texture, or an animation sheet. */
public final class BlockAtlasBudget {
    private static final int TARGET = Integer.getInteger("lted.blockAtlasSize", 16384);
    private static final int[] CAPS = {4096, 3072, 2048, 1536, 1280, 1024, 768, 512, 384, 256, 128, 64};

    private BlockAtlasBudget() {}

    public static List<SpriteContents> fit(List<SpriteContents> sprites, int mip, int hardwareLimit) {
        int limit = Math.min(TARGET > 0 ? TARGET : hardwareLimit, hardwareLimit);
        if (limit <= 0) return sprites;
        List<Entry> entries = new ArrayList<>(sprites.size());
        for (SpriteContents sprite : sprites) {
            NativeImage image = sprite.getClass() == SpriteContents.class && sprite instanceof SpriteImageAccess access
                    ? access.mtrlte$getSpriteImage() : null;
            // A frame can have a much smaller size than its backing PNG. Leave custom loaders alone.
            boolean scalable = image != null && sprite.getWidth() == image.getWidth()
                    && sprite.getHeight() == image.getHeight() && image.getFormat() == NativeImage.Format.RGBA;
            entries.add(new Entry(sprite.getId(), sprite.getWidth(), sprite.getHeight(), scalable));
        }
        int cap = chooseCap(entries, mip, limit);
        if (cap == 0) return sprites;

        // Do not mutate the loader's possibly immutable list. Keep the originals alive until
        // all replacements are ready, so a failed resize can be rolled back safely.
        List<SpriteContents> result = new ArrayList<>(sprites);
        int count = 0;
        try {
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                Entry resized = entry.scaled(cap);
                if (resized == entry) continue;
                SpriteContents old = sprites.get(i);
                NativeImage source = ((SpriteImageAccess) old).mtrlte$getSpriteImage();
                NativeImage dest = new NativeImage(resized.w, resized.h, false);
                try {
                    source.resizeSubRectTo(0, 0, entry.w, entry.h, dest);
                    result.set(i, new SpriteContents(entry.id, new SpriteDimensions(resized.w, resized.h),
                            dest, AnimationResourceMetadata.EMPTY));
                } catch (RuntimeException | Error ex) {
                    dest.close();
                    throw ex;
                }
                count++;
            }
        } catch (RuntimeException | Error ex) {
            closeChanged(result, sprites);
            throw ex;
        }
        closeChanged(sprites, result);
        LteLog.LOGGER.info("Block atlas target {}: resized {} static sprites to longest side <= {} px", limit, count, cap);
        return result;
    }

    private static void closeChanged(List<SpriteContents> obsolete, List<SpriteContents> kept) {
        for (int i = 0; i < obsolete.size(); i++) {
            if (obsolete.get(i) != kept.get(i)) obsolete.get(i).close();
        }
    }

    static int chooseCap(List<Entry> entries, int mip, int limit) {
        if (fits(entries, mip, limit, Integer.MAX_VALUE)) return 0;
        for (int cap : CAPS) {
            if (cap <= limit && fits(entries, mip, limit, cap)) return cap;
        }
        LteLog.LOGGER.warn("No suitable block atlas layout for {} px. Keeping original sprites", limit);
        return 0;
    }

    // Use the installed stitcher (including ModernFix) with the same mip padding as SpriteLoader.
    // A generous probe size avoids producing spurious hardware-limit errors while testing layouts.
    private static boolean fits(List<Entry> entries, int mip, int limit, int cap) {
        long area = 0;
        int mask = (1 << mip) - 1;
        int probe = Math.max(32768, limit);
        TextureStitcher<Entry> stitcher = new TextureStitcher<>(probe, probe, mip);
        for (Entry original : entries) {
            Entry e = original.scaled(cap);
            area += (long) ((e.w + mask) & ~mask) * ((e.h + mask) & ~mask);
            if (e.w > limit || e.h > limit || area > (long) limit * limit) return false;
            stitcher.add(e);
        }
        try {
            stitcher.stitch();
            return stitcher.getWidth() <= limit && stitcher.getHeight() <= limit;
        } catch (TextureStitcherCannotFitException tooLarge) {
            return false;
        }
    }

    record Entry(Identifier id, int w, int h, boolean scalable) implements TextureStitcher.Stitchable {
        @Override public Identifier getId() { return id; }
        @Override public int getWidth() { return w; }
        @Override public int getHeight() { return h; }

        Entry scaled(int cap) {
            int longest = Math.max(w, h);
            if (!scalable || longest <= cap) return this;
            return new Entry(id, Math.max(1, Math.round((float) w * cap / longest)),
                    Math.max(1, Math.round((float) h * cap / longest)), true);
        }
    }
}
