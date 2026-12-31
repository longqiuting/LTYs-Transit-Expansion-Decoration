import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Platform-facing artwork. One block = 256 design units, the doors meet at x=512. */
final class FloorPrints {
    private static final Color YELLOW = new Color(0xffbf1f), INK = new Color(0x201b16);
    private static final Color WHITE = new Color(0xfafaf4);
    private final Font font;

    private FloorPrints(Path src) throws IOException {
        try {
            font = Font.createFont(Font.TRUETYPE_FONT, src.resolve("assets/mtrlte/font/lted_heiti.ttf").toFile())
                    .deriveFont(64f);
        } catch (FontFormatException e) {
            throw new IOException(e);
        }
        if (font.canDisplayUpTo("请勿靠近站台门先下后上排队候车请在此排队Wait in Line Here") >= 0)
            throw new IOException("Missing platform marking glyphs");
    }

    static void build(Path src, Path out, Path pack) throws IOException {
        FloorPrints painter = new FloorPrints(src);
        for (int scale : new int[]{1, 2}) {
            Path root = (scale == 1 ? out : pack).resolve("assets/mtrlte/textures/block");
            for (String type : new String[]{"psd","psd_classic","door","fz","fz_apg"}) {
                Path dir = root.resolve(type.startsWith("fz") ? "fz_floor" : type.equals("door") ? "sz_floor" : "xm_floor");
                Files.createDirectories(dir);
                // Paint the whole span first. Cutting afterwards keeps lettering and arrows aligned.
                int width = 256 * scale;
                BufferedImage sheet = new BufferedImage(4 * width, width, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = sheet.createGraphics();
                try {
                    g.scale(scale, scale * .5);
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                    switch (type) {
                        case "psd_classic" -> painter.classic(g);
                        case "psd" -> painter.fullHeight(g);
                        case "door" -> shenzhen(g);
                        case "fz" -> painter.fuzhou(g);
                        case "fz_apg" -> fuzhouApg(g);
                        default -> throw new IllegalArgumentException(type);
                    }
                } finally {
                    g.dispose();
                }
                for (int i = 0; i <= 4; i++) {
                    // Side 0 repeats the plain edge under fixed glass.
                    BufferedImage tile = sheet.getSubimage(Math.max(0, i - 1) * width, 0,
                            i == 0 ? 16 * scale : width, width);
                    ImageIO.write(tile, "png", dir.resolve(type + "_" + i + ".png").toFile());
                }
            }
        }
    }

    private static void fuzhouApg(Graphics2D g) {
        g.setColor(new Color(0xf5d548));
        g.fillRect(0,151,1024,22);
        for (int sign : new int[]{-1,1}) {
            arrow(g,512+sign*49,91,180,new Color(0xfff1ac),false);
            arrow(g,512+sign*180,91,-sign*43,new Color(0x343535),false);
        }
    }

    private void fuzhou(Graphics2D g) {
        g.setColor(new Color(0xffd342));
        g.fillRect(0,142,1024,32);
        for (int sign : new int[]{-1,1}) {
            int x = 512 + sign*292;
            arrow(g,512+sign*75,95,180,new Color(0xffed9a),false);
            arrow(g,512+sign*245,95,-sign*40,INK,false);
            g.setColor(new Color(0x239e66));
            g.fillRect(sign<0? x-167 : x-20,174,187,44);
            g.fillRect(x-20,211,40,301);
            g.setColor(Color.WHITE);
            text(g,"候 车 区",x+sign*74,196,112,28);
            String caption = "请排队候车先下后上";
            for (int i=0; i<caption.length(); i++)
                text(g,caption.substring(i,i+1),x,238+30*i+(i>=5?10:0),24,24);
        }
    }

    // Shenzhen: two clear exit lanes, diagonal boarding arrows and individual shoe markers.
    private static void shenzhen(Graphics2D g) {
        g.setColor(new Color(0x222329));
        g.fillRect(0, 50, 1024, 92);
        g.setColor(new Color(0xffbf18));
        g.fillRect(0, 142, 1024, 18);
        for (int sign : new int[]{-1, 1}) {
            boardingArrow(g, 512 + sign * 220, -sign * 39, false);
            boardingArrow(g, 512 + sign * 71, 180, true);
            shoeMarker(g, 512 + sign * 402, 208, -sign * 23);
            shoeMarker(g, 512 + sign * 442, 392, -sign * 18);
        }
    }

    private static void boardingArrow(Graphics2D parent, int x, int angle, boolean exit) {
        Graphics2D g = (Graphics2D)parent.create();
        try {
            g.translate(x, 96);
            g.rotate(Math.toRadians(angle));
            Polygon arrow = new Polygon(new int[]{0,25,25,7,7,-7,-7,-25,-25},
                    new int[]{-32,-10,5,-11,30,30,-11,5,-10},9);
            g.setColor(exit ? new Color(0x8dde59) : new Color(0xc5c6c7));
            g.fill(arrow);
            g.setColor(exit ? new Color(0xd9f4c7) : new Color(0xf0efe8));
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(arrow);
        } finally {
            g.dispose();
        }
    }

    private static void shoeMarker(Graphics2D parent, int x, int y, int angle) {
        Graphics2D g = (Graphics2D)parent.create();
        try {
            g.translate(x,y);
            g.rotate(Math.toRadians(angle));
            g.setColor(new Color(0x373a40));
            g.fillOval(-39, -39, 78, 78);
            g.setColor(new Color(0xffc747));
            g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            // Separate soles and heels. Mirror only the shoes inside the disc.
            Path2D shoe = new Path2D.Double();
            shoe.moveTo(4, 5);
            shoe.curveTo(5, -2, 1, -9, 3, -18);
            shoe.curveTo(5, -30, 18, -28, 19, -16);
            shoe.curveTo(20, -8, 16, 0, 16, 5);
            shoe.closePath();
            shoe.moveTo(4, 10);
            shoe.lineTo(16, 10);
            shoe.lineTo(16, 19);
            shoe.curveTo(16, 27, 4, 27, 4, 19);
            shoe.closePath();
            g.draw(shoe);
            g.scale(-1,1);
            g.draw(shoe);
        } finally {
            g.dispose();
        }
    }

    // Original two-row Xiamen marking. Used by lines 4, 6 and 9.
    private void classic(Graphics2D g) {
        g.setColor(new Color(0x151517));
        g.fillRect(0, 50, 1024, 86);
        g.setColor(YELLOW);
        g.fillRect(0, 136, 1024, 30);
        g.fillRect(260, 166, 20, 330);
        g.fillRect(744, 166, 20, 330);
        g.setColor(INK);
        String warning = "请勿靠近站台门";
        for (int i=0;i<warning.length();i++)text(g,warning.substring(i,i+1),512+(i-3)*42,151,21,21);
        for (int i=0;i<4;i++) {
            text(g,"先下后上".substring(i,i+1),270,210+i*78,16,18);
            text(g,"排队候车".substring(i,i+1),754,210+i*78,16,18);
        }
        arrow(g,236,99,45,WHITE,true);
        arrow(g,512,96,180,new Color(0xb4d76d),true);
        arrow(g,788,99,-45,WHITE,true);
    }

    private void fullHeight(Graphics2D g) {
        // Guanren: uninterrupted yellow edge, two white arrows on each side and a green exit.
        g.setColor(YELLOW);
        g.fillRect(0,87,1024,15);
        g.setColor(new Color(0x343637));
        g.fillRect(60,102,904,124);
        for(int x:new int[]{146,290}) {
            arrow(g,x,164,45,WHITE,false);
            arrow(g,1024-x,164,-45,WHITE,false);
        }
        arrow(g,512,164,180,new Color(0x187450),false);
        for(int start:new int[]{70,670}) {
            g.setColor(YELLOW);
            // The queue bends toward the opening before meeting the black arrow strip.
            int bend=start<512?64:-64;
            for(int i=0;i<3;i++) {
                int x=start+i*137;
                g.fillPolygon(new int[]{x+bend,x+bend+10,x+10,x+10,x,x},
                        new int[]{226,226,322,446,446,322},6);
            }
            g.fillRect(start,446,284,54);
            g.setColor(WHITE);
            text(g,"请在此排队",start+142,463,149,23);
            text(g,"Wait in Line Here",start+142,486,179,15);
        }
    }

    private static void arrow(Graphics2D parent, int x, int y, int angle, Color color, boolean mosaic) {
        Graphics2D g = (Graphics2D)parent.create();
        try {
            g.translate(x,y);
            g.rotate(Math.toRadians(angle));
            if (!mosaic) g.scale(1.15,1.15);
            Polygon shape = new Polygon(new int[]{0,30,30,10,10,-10,-10,-30,-30},
                    new int[]{-33,-12,10,-4,31,31,-4,10,-12},9);
            g.setColor(color);
            g.fill(shape);
            if (mosaic) {
                g.clip(shape);
                g.setColor(new Color(0,0,0,52));
                g.setStroke(new BasicStroke(.95f));
                for (int k = -72; k <= 72; k+=12) {
                    g.drawLine(k-40,-40,k+40,40);
                    g.drawLine(k+40,-40,k-40,40);
                }
            }
        } finally {
            g.dispose();
        }
    }

    private void text(Graphics2D g, String str, int x, int y, int w, int h) {
        Shape outline = font.createGlyphVector(g.getFontRenderContext(), str).getOutline();
        Rectangle2D b = outline.getBounds2D();
        AffineTransform t = AffineTransform.getTranslateInstance(x,y);
        t.scale(w/b.getWidth(),h/b.getHeight());
        t.translate(-b.getCenterX(),-b.getCenterY());
        g.fill(t.createTransformedShape(outline));
    }
}
