import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.Locale;
import javax.imageio.*;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;

/** Build the default assets and the optional resource pack without writing into src/. */
public final class PrepareTextures {
    private static final int CAP = 256;
    private static final String HD = "resourcepacks/lted_hd";

    public static void main(String[] args) throws IOException {
        ImageIO.setUseCache(false);
        Path src = Path.of(args[0]), out = Path.of(args[1]);
        Path pack = out.resolve(HD);
        Files.createDirectories(pack);
        png(src.resolve("icon.png"), out.resolve("icon.png"), null);
        Files.copy(out.resolve("icon.png"), pack.resolve("pack.png"));
        int reduced = 0, total = 0;
        try (var paths = Files.walk(src.resolve("assets"))) {
            for (Path file : paths.filter(Files::isRegularFile).sorted().toList()) {
                String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                if (!name.endsWith(".png") && !name.endsWith(".gif")) continue;
                Path rel = src.relativize(file);
                Path dest = out.resolve(rel);
                Files.createDirectories(dest.getParent());
                total++;
                boolean changed = name.endsWith(".gif") ? gif(file, dest) : png(file, dest, pack.resolve(rel));
                if (changed) {
                    Path original = pack.resolve(rel);
                    Files.createDirectories(original.getParent());
                    if (!Files.exists(original)) Files.copy(file, original);
                    Path meta = Path.of(file + ".mcmeta");
                    if (Files.exists(meta)) Files.copy(meta, Path.of(original + ".mcmeta"));
                    reduced++;
                }
            }
        }
        // Prepare door prints and material finishes together before decorating the lower panels.
        DoorPrints.build(src, out, pack, Path.of(args[2]));
        FloorPrints.build(src, out, pack);
        GatePrints.build(src, out, pack);
        CityDevices.build(src, out, pack);
        PlatformFinishes.devices(out, pack);
        // World meshes bind the original PNGs directly, including resource-pack overrides.
        // Give baked item models, particles and legacy models their own small sprites.
        Path textures = out.resolve("assets/mtrlte/textures");
        Path previews = Files.createDirectories(textures.resolve("lted_preview"));
        for (String id : new String[]{
                "amtr_ticket", "amtr_ticket_closed", "ticket_machine_mtr", "ticket_machine_mtr_off",
                "fuzhou_ticket_machine", "ticket_machine_shenzhen", "ticket_barrier", "xiamen_l46_barrier",
                "fuzhou_barrier", "fuzhou_glass_barrier", "shenzhen_barrier"
        }) {
            Files.copy(textures.resolve("block/" + id + ".png"), previews.resolve(id + ".png"));
        }
        System.out.printf("LTED: %d images, %d reduced to <= %d and included in HD pack%n",
                total, reduced, CAP);
    }

    private static boolean png(Path src, Path dest, Path hd) throws IOException {
        BufferedImage img = ImageIO.read(src.toFile());
        if (img == null) throw new IOException("Invalid PNG: " + src);
        // Key the original before resizing so grey antialiasing cannot bleed into the glass.
        boolean keyed = keyPsdBand(src, img);
        BufferedImage result = scale(img);
        if (keyed) {
            hardenPrint(result);
            if (img != result) {
                Files.createDirectories(hd.getParent());
                hardenPrint(img);
                ImageIO.write(img, "png", hd.toFile());
            }
            ImageIO.write(result, "png", dest.toFile());
            return img != result;
        }
        if (img == result) {
            Files.copy(src, dest);
            return false;
        }
        // A vertical animated strip must retain its frame grid and duration.
        Path meta = Path.of(src + ".mcmeta");
        if (Files.exists(meta) && Files.readString(meta).contains("\"animation\"")
                && (long) result.getWidth() * img.getHeight() != (long) result.getHeight() * img.getWidth()) {
            throw new IOException("Animation frame grid would change: " + src);
        }
        if (!ImageIO.write(result, "png", dest.toFile())) throw new IOException("PNG write failed: " + dest);
        return true;
    }

    // Cutout shaders may discard only near-zero alpha. Keep fine holes open after downsampling.
    private static void hardenPrint(BufferedImage image) {
        int h = image.getHeight();
        int rows = h >= 256 ? 34 : Math.round(34f * h / 288);
        for (int y = h - rows; y < h; y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = argb >>> 24;
                if (alpha > 0 && alpha < 255)
                    image.setRGB(x, y, alpha < (h < 256 ? 153 : 128) ? 0 : argb | 0xff000000);
            }
        }
    }

    // Only the bottom 34 rows of these upper panels contain the silk-screen print.
    // The black mullions and light grey aluminium rails are separate from the #666 ink.
    private static boolean keyPsdBand(Path src, BufferedImage image) throws IOException {
        String name = src.getFileName().toString();
        if (!name.matches("psd_(glass(_diagonal)?|door(_end)?)_top(_back|_(left|right)(_[12])?)?_1(_l[23469])?[.]png"))
            return false;
        int w = image.getWidth(), h = image.getHeight();
        if (h != 256 && h != 288) throw new IOException("Unexpected PSD print layout: " + src);
        int dye = name.contains("_l9.") ? 0x0325a7 : name.contains("_l4.") ? 0xff0000 : name.contains("_l6.") ? 0x801aff
                : name.contains("_l3.") ? 0x2ec6d6 : name.contains("_l2.") ? 0xccd357 : 0xf08525;
        boolean changed = name.contains("_l9."); // The tower is already a transparent cutout in the source.
        int dr = (dye >> 16) - 102, dg = ((dye >> 8) & 255) - 102, db = (dye & 255) - 102;
        int norm = dr * dr + dg * dg + db * db;
        for (int y = h - 34; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = image.getRGB(x, y);
                if ((c >>> 24) == 0 || (c & 0xffffff) == dye) continue;
                // Bicubic source edges can overshoot below #666. Clamp those to fully clear.
                // Recover the dye coverage of pixels blended with #666, rejecting frame colours.
                int r = ((c >> 16) & 255) - 102, g = ((c >> 8) & 255) - 102, b = (c & 255) - 102;
                double t = (double)(r * dr + g * dg + b * db) / norm;
                if (t < -0.25 || t >= 1 || Math.abs(r - dr * t) > 6
                        || Math.abs(g - dg * t) > 6 || Math.abs(b - db * t) > 6) continue;
                int alpha = (int)Math.round((c >>> 24) * Math.max(0, t));
                image.setRGB(x, y, alpha == 0 ? 0 : (alpha << 24) | dye);
                changed = true;
            }
        }
        return changed;
    }

    // Repeated halving averages fine lines and preserves transparent model edges.
    private static BufferedImage scale(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        if (Math.max(w, h) <= CAP) return image;
        double ratio = (double) CAP / Math.max(w, h);
        int tw = Math.max(1, (int) Math.round(w * ratio));
        int th = Math.max(1, (int) Math.round(h * ratio));
        int type = image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB_PRE : BufferedImage.TYPE_INT_RGB;
        while (w != tw || h != th) {
            w = Math.max(tw, w / 2);
            h = Math.max(th, h / 2);
            BufferedImage next = new BufferedImage(w, h, type);
            Graphics2D g = next.createGraphics();
            try {
                g.setComposite(AlphaComposite.Src);
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(image, 0, 0, w, h, null);
            } finally { g.dispose(); }
            image = next;
        }
        return image;
    }

    private static IIOMetadataNode tree(IIOMetadata meta) {
        return (IIOMetadataNode) meta.getAsTree(meta.getNativeMetadataFormatName());
    }

    private static IIOMetadataNode child(IIOMetadataNode root, String name) {
        return (IIOMetadataNode) root.getElementsByTagName(name).item(0);
    }

    private static int value(IIOMetadataNode node, String attr) {
        return Integer.parseInt(node.getAttribute(attr));
    }

    // The PIDS advertisement uses transparent delta frames over an opaque first frame.
    // Compose at the original size before resampling to avoid seams around patches.
    private static boolean gif(Path src, Path dest) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var input = ImageIO.createImageInputStream(src.toFile())) {
            reader.setInput(input);
            var screen = child(tree(reader.getStreamMetadata()), "LogicalScreenDescriptor");
            int w = value(screen, "logicalScreenWidth"), h = value(screen, "logicalScreenHeight");
            if (Math.max(w, h) <= CAP) {
                Files.copy(src, dest);
                return false;
            }
            BufferedImage canvas = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            try (var output = ImageIO.createImageOutputStream(dest.toFile())) {
                writer.setOutput(output);
                writer.prepareWriteSequence(null);
                int count = reader.getNumImages(true);
                for (int i = 0; i < count; i++) {
                    var meta = tree(reader.getImageMetadata(i));
                    var rect = child(meta, "ImageDescriptor");
                    var control = child(meta, "GraphicControlExtension");
                    String disposal = control.getAttribute("disposalMethod");
                    if ((!disposal.equals("none") && !disposal.equals("doNotDispose"))
                            || (i == 0 && (reader.getWidth(i) != w || reader.getHeight(i) != h
                            || "TRUE".equals(control.getAttribute("transparentColorFlag"))))) {
                        throw new IOException("Expected an opaque base and cumulative GIF frames: " + src);
                    }
                    Graphics2D g = canvas.createGraphics();
                    try {
                        g.drawImage(reader.read(i), value(rect, "imageLeftPosition"),
                                value(rect, "imageTopPosition"), null);
                    } finally { g.dispose(); }
                    BufferedImage frame = scale(canvas);
                    var frameMeta = writer.getDefaultImageMetadata(new ImageTypeSpecifier(frame), null);
                    var root = tree(frameMeta);
                    var timing = child(root, "GraphicControlExtension");
                    timing.setAttribute("delayTime", control.getAttribute("delayTime"));
                    timing.setAttribute("disposalMethod", "doNotDispose");
                    if (i == 0) {
                        var loop = child(meta, "ApplicationExtensions");
                        if (loop != null) root.appendChild(loop);
                    }
                    frameMeta.setFromTree(frameMeta.getNativeMetadataFormatName(), root);
                    writer.writeToSequence(new IIOImage(frame, null, frameMeta), null);
                }
                writer.endWriteSequence();
                System.out.printf("LTED: %s, %d frames%n", src.getFileName(), count);
            }
            return true;
        } finally {
            reader.dispose();
            writer.dispose();
        }
    }
}
