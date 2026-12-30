package dev.js.mtrheadlight.client;

import net.minecraft.util.Identifier;
import java.util.List;
import java.util.ArrayList;
import java.util.zip.ZipFile;
import java.io.DataInputStream;

/** Run against the named client compile classpath plus compiled LTED classes. */
public final class CheckBlockAtlas {
    private static void expect(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        var list = new ArrayList<BlockAtlasBudget.Entry>();
        for (int i = 0; i < 5; i++) {
            list.add(new BlockAtlasBudget.Entry(new Identifier("test", "large" + i), 8192, 8192, true));
        }
        var animation = new BlockAtlasBudget.Entry(new Identifier("test:frames"), 512, 256, false);
        list.add(animation);
        expect(animation.scaled(128) == animation, "protected frame");
        expect(BlockAtlasBudget.chooseCap(list, 4, 32768) == 0, "fits already");
        expect(BlockAtlasBudget.chooseCap(list, 4, 16384) == 4096, "16K layout");
        expect(BlockAtlasBudget.chooseCap(list, 4, 8192) == 2048, "8K layout");
        var thin = new BlockAtlasBudget.Entry(new Identifier("test:thin"), 8192, 1, true);
        expect(thin.scaled(512).getHeight() == 1, "thin texture");
        var tall = new BlockAtlasBudget.Entry(new Identifier("test:tall"), 500, 2000, true);
        expect(tall.scaled(1024).getWidth() == 256, "aspect ratio");
        for (String path : args) try (ZipFile jar = new ZipFile(path)) {
            var previews = jar.stream().filter(e -> e.getName().startsWith("assets/mtrlte/textures/lted_preview/")
                    && e.getName().endsWith(".png")).toList();
            expect(!previews.isEmpty(), "no previews");
            for (var preview : previews) {
                String original = preview.getName().replace("/lted_preview/", "/block/");
                expect(jar.getEntry(original) != null, original);
                expect(jar.getEntry("resourcepacks/lted_hd/" + original) != null, "missing HD " + original);
                try (var in = new DataInputStream(jar.getInputStream(preview))) {
                    in.skipNBytes(16);
                    expect(Math.max(in.readInt(), in.readInt()) <= 256, original);
                }
            }
            System.out.println(path + " - " + previews.size() + " previews + HD files OK");
        }
    }
}
