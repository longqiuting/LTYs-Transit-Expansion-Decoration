import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Bake the two faces of the MTR moving leaf into the normal and optional HD packs. */
final class DoorPrints {
    private static final String ROOT = "assets/mtrlte/textures/";
    private static final int[] LINES = {1, 2, 3, 4, 6, 9};
    private final Font font;
    private final java.util.Map<String,BufferedImage> photos = new java.util.HashMap<>();
    private final BufferedImage leftStaff, rightStaff;

    private DoorPrints(Path src, Path artwork) throws IOException {
        for(String name:new String[]{"xm_left","xm_right","xm_lean","mascot_left","mascot_right","sz_left","sz_right"})
            photos.put(name,ImageIO.read(artwork.resolve("photos/"+name+".png").toFile()));
        leftStaff = ImageIO.read(artwork.resolve("station_left.png").toFile());
        rightStaff = ImageIO.read(artwork.resolve("station_right.png").toFile());
        try {
            font = Font.createFont(Font.TRUETYPE_FONT, src.resolve("assets/mtrlte/font/lted_heiti.ttf").toFile());
        } catch (FontFormatException e) {
            throw new IOException(e);
        }
        if (font.canDisplayUpTo("厦门地铁幸福相伴此门不开请往前候车灯闪铃响勿上下车此门暂停使用请往相邻车门请往邻门上车走两边下车走中间人少处排队乘车讲文明小心间隙当心夹手禁止倚靠请勿抢上") >= 0)
            throw new IOException("Missing PSD sign glyphs");
    }

    static void build(Path src, Path out, Path pack, Path artwork) throws IOException {
        DoorPrints painter = new DoorPrints(src, artwork);
        for (Path root : new Path[] { out, pack }) {
            Path base = root.resolve(ROOT + "block"), locked = root.resolve(ROOT + "entity/psd");
            Files.createDirectories(locked);
            for (int line : LINES) {
                String suffix = line == 1 ? "" : "_l" + line;
                for (String side : new String[] { "left", "right" }) {
                    String normal = "psd_door_top_" + side + "_1" + suffix;
                    String end = "psd_door_end_top_" + side;
                    for (int part = 0; part <= 2; part++) {
                        String name = part == 0 ? normal : end + "_" + part + "_1" + suffix;
                        Path file = base.resolve(name + ".png");
                        BufferedImage image = ImageIO.read(file.toFile());
                        boolean left = side.equals("left");
                        if (line != 2) {
                            painter.print(image, line, left, part, false);
                            ImageIO.write(image, "png", file.toFile());
                        }
                        painter.print(image, line, left, part, true);
                        ImageIO.write(image, "png", locked.resolve(name + "_locked.png").toFile());
                    }
                }
            }
            painter.warnings(src,root,root.equals(pack));
        }
        PlatformFinishes.build(out, pack);
        painter.glassWarnings(out,pack);
        painter.lowerPrints(out,pack);
        System.out.println("LTED: generated moving door skins");
    }

    // Each cuboid unwraps to two windows. The second window faces the platform.
    // End doors are two independently animated half-width cuboids, with separate jambs.
    private static int lineColor(int line) {
        return switch (line) {
            case 1 -> 0xf08525;
            case 2 -> 0xccd357;
            case 3 -> 0x2ec6d6;
            case 4 -> 0xff0000;
            case 6 -> 0x801aff;
            case 9 -> 0x0325a7;
            default -> throw new IllegalArgumentException();
        };
    }

    private void print(BufferedImage image, int line, boolean left, int part, boolean locked) {
        int rgb = lineColor(line);
        int[] windows = windows(part,left);
        int width = part == 0 ? 224 : part == 1 ? 96 : 104;
        double sx = image.getWidth() / (part == 0 ? 576d : 320d), sy = image.getHeight()/288d;
        for (int face = 0; face < 2; face++) {
            boolean front = face == 1;
            boolean first = front == left ? part == 2 : part == 1;
            Graphics2D g = image.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g.scale(sx, sy);
                g.translate(windows[face], 0);
                g.clipRect(0, 0, width, 288);
                if (locked) {
                    // Remove both original yellow labels and the opening-direction disc.
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(0, 50, width, 203);
                    g.setComposite(AlphaComposite.SrcOver);
                    notice(g, rgb, left, front, width, part != 0, first);
                } else {
                    String slogan = left == front ? "厦门地铁" : "幸福相伴";
                    if (part != 0) slogan = first ? slogan.substring(0,2) : slogan.substring(2);
                    // Retain the two outside motifs and cut the lettering through the ink.
                    int keep = part == 0 ? 51 : 48;
                    int start = part == 0 || first ? keep : 0;
                    int stop = part == 0 || !first ? width - keep : width;
                    g.setColor(new Color(rgb));
                    g.fillRect(start, 254, stop-start, 34);
                    g.setComposite(AlphaComposite.Clear);
                    int count = slogan.length();
                    double step = (stop-start)/(double)count;
                    for (int i=0; i<count; i++)
                        label(g, slogan.substring(i,i+1), start+step*(i+.5), 271,
                                Math.min(23, step-2), 22, sx < .6 ? .28 : 0);
                    // Binary cutout at the target resolution, including the small default pack.
                    for (int y=(int)Math.round(254*sy); y<image.getHeight(); y++)
                        for (int x=(int)Math.round((windows[face]+start)*sx);
                             x<Math.round((windows[face]+stop)*sx); x++)
                            image.setRGB(x,y,(image.getRGB(x,y)>>>24)<158 ? 0 : 0xff000000|rgb);
                }
            } finally { g.dispose(); }
        }
    }

    private void label(Graphics2D g, String text, double cx, double cy, double w, double h, double bold) {
        label(g,text,cx,cy,w,h,bold,false);
    }

    private void label(Graphics2D g, String text, double cx, double cy, double w, double h, double bold, boolean preserveAspect) {
        Shape shape = font.deriveFont(64f).createGlyphVector(g.getFontRenderContext(), text).getOutline();
        Rectangle2D b = shape.getBounds2D();
        AffineTransform t = AffineTransform.getTranslateInstance(cx, cy);
        double sx=w/b.getWidth(), sy=h/b.getHeight();
        if (preserveAspect) sx=sy=Math.min(sx,sy);
        t.scale(sx,sy);
        t.translate(-b.getCenterX(), -b.getCenterY());
        Shape ink = t.createTransformedShape(shape);
        g.fill(ink);
        if (bold > 0) {
            g.setStroke(new BasicStroke((float)bold, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(ink);
        }
    }

    private void notice(Graphics2D g, int rgb, boolean left, boolean front, int w, boolean split, boolean first) {
        int margin = split ? 2 : 14;
        g.setColor(Color.WHITE);
        g.fillRoundRect(margin, 69, w-2*margin, 62, 8, 8);
        g.setColor(new Color(rgb));
        g.fillRoundRect(margin+3, 72, w-2*margin-6, 56, 5, 5);
        // Light line colours need dark lettering on a luminous background.
        Color ink = rgb == 0xccd357 || rgb == 0x2ec6d6 || rgb == 0xf08525
                ? new Color(0x142337) : Color.WHITE;
        g.setColor(ink);
        boolean arrow = !left && (!split || front == first);
        boolean person = !split || !first;
        double x0 = margin+7, x1 = w-margin-7;
        if (person) x1 -= split ? 23 : 36;
        if (arrow) {
            double a = split ? 14 : 28;
            Graphics2D p = (Graphics2D)g.create();
            p.translate(front ? x0 : x1, 97);
            p.scale((front ? a : -a)/32, a/32);
            p.fillPolygon(new int[]{0,14,21,11,32,32,11,21,14},
                          new int[]{0,-14,-14,-3,-3,3,3,14,14},9);
            p.dispose();
            if (front) x0 += a+2; else x1 -= a+2;
        }
        String cn = left ? "此门不开" : "请往前候车";
        String en = left ? "Not in Service" : "Please Move Forward to Board";
        if (split) {
            int cut = left || front ? 2 : 3;
            cn = first ? cn.substring(0, cut) : cn.substring(cut);
            en = left ? (first ? "Not in" : "Service")
                    : (first ? "Please Move" : "Forward to Board");
        }
        double mid = (x0+x1)*.5;
        label(g, cn, mid, 94, Math.min(x1-x0,cn.length()*25),split ? 19 : 23, .45);
        double enEnd = w-margin-7-(person ? (split ? 19 : 24) : 0);
        double enStart = margin+7;
        if (arrow && !split) {
            if (front) enStart += 28; else enEnd -= 28;
        }
        label(g, en, (enStart+enEnd)/2, 115, Math.min(enEnd-enStart, en.length()*5.1), split ? 7 : 8, .1);
        if (person) {
            // Photo cutouts are independent of the line colour. Keep their aspect ratios.
            BufferedImage staff = left ? leftStaff : rightStaff;
            int height = split ? 64 : 84;
            int width = Math.round((float)height * staff.getWidth() / staff.getHeight());
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(staff, w - margin - width - 2, 99 - height / 2, width, height, null);
        }
    }
    private void warnings(Path src, Path root, boolean hd) throws IOException {
        Path base = root.resolve(ROOT+"block"), entity = root.resolve(ROOT+"entity/psd");
        for (String suffix : new String[]{"","_l2","_l3","_l4","_l6","_l9","_sz","_fz"}) {
            boolean fz = suffix.equals("_fz"), sz = suffix.equals("_sz");
            for (boolean left : new boolean[]{true,false}) for (int part=0;part<=2;part++) {
                String side = left ? "left" : "right";
                String stem = part==0 ? "psd_door_top_"+side+"_1" : "psd_door_end_top_"+side+"_"+part+"_1";
                String name = stem+suffix+".png";
                Path file = (fz ? entity : base).resolve(name);
                int design = part==0 ? 576 : 320;
                BufferedImage b;
                if (fz || sz) {
                    BufferedImage original = ImageIO.read(src.resolve(ROOT+"block/"+stem+"_sz.png").toFile());
                    int w = hd ? design : 256, h = hd ? 288 : (int)Math.round(288d*w/design);
                    b = new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = b.createGraphics();
                    g.drawImage(original,0,0,w,h,null);
                    g.dispose();
                } else b = ImageIO.read(file.toFile());
                if(hd) {
                    BufferedImage enlarged=new BufferedImage(design*2,576,BufferedImage.TYPE_INT_ARGB);
                    Graphics2D copy=enlarged.createGraphics();
                    copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                    copy.drawImage(b,0,0,design*2,576,null);
                    copy.dispose();
                    b=enlarged;
                }
                int[] windows = windows(part,left);
                int width = part==0 ? 224 : part==1 ? 96 : 104;
                for(int pass=0;pass<(fz||sz?2:1);pass++) {
                    boolean locked=pass==1;
                    for(int i=0;i<2;i++) {
                        boolean first = (i==1)==left ? part==2 : part==1;
                        Graphics2D g = canvas(b,design,288);
                        g.translate(windows[i],0);
                        g.clipRect(0,0,width,288);
                        g.setComposite(AlphaComposite.Clear);
                        g.fillRect(0,48,width,fz||sz?240:206);
                        g.setComposite(AlphaComposite.SrcOver);
                        if(part!=0) {
                            g.scale(width/112d,1);
                            if(!first) g.translate(-112,0);
                        }
                        if (locked) cityNotice(g,left,fz,part!=0);
                        else if(fz) fuzhouWarning(g,left,part!=0);
                        else warning(g,left,sz);
                        if (fz) fuzhouBand(g,locked);
                        g.dispose();
                    }
                    Path dest=locked?entity.resolve(stem+suffix+"_locked.png"):file;
                    ImageIO.write(b,"png",dest.toFile());
                }
            }
        }
        BufferedImage logo=ImageIO.read(src.resolve(ROOT+"block/fuzhou_logo.png").toFile());
        Path items=root.resolve(ROOT+"item");
        Files.createDirectories(items);
        // Keep the D / G / E and PSD LCD glyphs and the pixel grid of the original items.
        if(!hd) {
            for(String type:new String[]{"door","glass","end","lcd"}) {
                String icon=switch(type) {
                    case "end" -> "psd_glass_end_1";
                    case "lcd" -> "psd_lcd_xiamen";
                    default -> "psd_"+type+"_1";
                };
                BufferedImage item=ImageIO.read(src.resolve(ROOT+"item/"+icon+".png").toFile());
                for(int y=0;y<item.getHeight();y++) for(int x=0;x<item.getWidth();x++){
                    int pixel=item.getRGB(x,y);
                    if(pixel==0xffe27326) item.setRGB(x,y,(y&1)==1?0xff009656:0);
                    if(pixel==0xff0000e6) item.setRGB(x,y,0xff008452);
                }
                ImageIO.write(item,"png",items.resolve("psd_"+type+"_fuzhou.png").toFile());
                if(type.equals("lcd")) {
                    for(int y=0;y<item.getHeight();y++) for(int x=0;x<item.getWidth();x++) {
                        int rgb=item.getRGB(x,y);
                        if((rgb>>>24)!=0 && (rgb&0xffffff)!=0xffffff) item.setRGB(x,y,0xff138c92);
                    }
                    var ink=canvas(item,64,64);
                    ink.setColor(Color.WHITE);ink.fillRoundRect(43,20,18,23,4,4);
                    ink.setColor(new Color(0x138c92));label(ink,"F1",52,32,16,12,.45,true);ink.dispose();
                    ImageIO.write(item,"png",items.resolve("psd_lcd_binhai.png").toFile());
                }
            }
            for (String part:new String[]{"door","glass","end"}) {
                String name=part.equals("end")?"apg_glass_end":"apg_"+part;
                var icon=ImageIO.read(src.resolve(ROOT+"item/"+name+".png").toFile());
                Graphics2D pen=canvas(icon,64,64);
                pen.setColor(new Color(0x007a60));
                pen.setComposite(AlphaComposite.SrcAtop);
                pen.fillRect(0,46,64,5);
                pen.dispose();
                ImageIO.write(icon,"png",items.resolve("apg_"+part+"_fuzhou.png").toFile());
            }
            for (String style : new String[]{"xiamen","xiamen_l2","xiamen_l3","xiamen_l4","xiamen_l6","xiamen_l9","shenzhen","fuzhou"}) {
                for (boolean low : new boolean[]{false,true}) {
                    String type=low?"apg":"psd";
                    String prefix=style.startsWith("xiamen_l")?"amtr_"+style.substring(8)+"_":"";
                    String iconName=switch(style) {
                        case "shenzhen" -> "sz_"+type+"_glass_shenzhen";
                        case "fuzhou" -> type+"_glass_fuzhou";
                        default -> prefix+(low?"apg_glass":"psd_glass_1");
                    };
                    Path source=style.equals("fuzhou")?items:src.resolve(ROOT+"item");
                    var wall=ImageIO.read(source.resolve(iconName+".png").toFile());
                    Graphics2D icon=wall.createGraphics();
                    icon.translate(0,low?6:0);
                    icon.setColor(Color.BLACK);
                    icon.fillRect(25,20,16,18);
                    icon.setColor(Color.WHITE);
                    int[] wGlyph={17,17,17,21,21,21,10};
                    for(int y=0;y<7;y++) for(int x=0;x<5;x++)
                        if((wGlyph[y] & (16>>x))!=0) icon.fillRect(28+2*x,22+2*y,2,2);
                    icon.dispose();
                    ImageIO.write(wall,"png",items.resolve(type+"_end_wall_"+style+".png").toFile());
                    for(String kind:new String[]{"left","right","corner"}) {
                        boolean corner=kind.equals("corner"), left=kind.equals("left");
                        String name=type+(corner?"_corner_"+style:"_end_gate_"+style+"_"+kind);
                        Graphics2D g=wall.createGraphics();
                        g.translate(0,low?6:0);
                        g.setColor(Color.BLACK);
                        g.fillRect(25,20,16,18);
                        g.setColor(Color.WHITE);
                        int[] badge=corner?new int[]{16,16,16,16,16,16,31}:
                                left?new int[]{4,8,16,31,16,8,4}:new int[]{4,2,1,31,1,2,4};
                        for(int y=0;y<7;y++) for(int x=0;x<5;x++)
                            if((badge[y] & (16>>x))!=0) g.fillRect(28+2*x,22+2*y,2,2);
                        if(corner) {
                            g.fillRect(32,30,2,4);
                            g.fillRect(30,30,4,2);
                        }
                        g.dispose();
                        ImageIO.write(wall,"png",items.resolve(name+".png").toFile());
                        if (!corner) {
                            var escape=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
                            Graphics2D badgePen=escape.createGraphics();
                            badgePen.drawImage(wall,0,0,null);
                            badgePen.translate(0,low?6:0);
                            badgePen.setColor(new Color(0x007445));
                            badgePen.fillRect(24,19,18,20);
                            badgePen.setColor(Color.WHITE);
                            for(int y=0;y<7;y++) for(int x=0;x<5;x++)
                                if((badge[y] & (16>>x))!=0) badgePen.fillRect(28+2*x,22+2*y,2,2);
                            badgePen.setColor(new Color(0x22292c));
                            badgePen.fillRect(16,42,32,2);
                            String suffix=style+"_"+kind+".png";
                            ImageIO.write(escape,"png",items.resolve(type+"_escape_"+suffix).toFile());
                            badgePen.setColor(new Color(0x004b36));
                            badgePen.fillRect(41,19,13,20);
                            badgePen.setColor(Color.WHITE);
                            for(int row:new int[]{22,28,34}) badgePen.fillRect(43,row,8,2);
                            badgePen.fillRect(50,23,2,12);
                            badgePen.dispose();
                            ImageIO.write(escape,"png",items.resolve(type+"_escape_wide_"+suffix).toFile());
                        }
                    }
                }
            }
            var lcd=ImageIO.read(src.resolve(ROOT+"item/sz_psd_door_shenzhen.png").toFile());
            Graphics2D g=lcd.createGraphics();
            g.setColor(new Color(0x333333));g.fillRect(14,4,36,12);
            g.setColor(new Color(0xdef7ff));g.fillRect(16,6,32,8);
            g.setColor(new Color(0x00564e));
            // Five-pixel lettering stays legible with nearest-neighbour item scaling.
            int[][] glyphs={{16,16,16,16,16,16,31},{15,16,16,16,16,16,15},{30,17,17,17,17,17,30}};
            for(int n=0;n<glyphs.length;n++) for(int y=0;y<7;y++) for(int x=0;x<5;x++)
                if((glyphs[n][y] & (16 >> x))!=0) g.fillRect(22+n*7+x,6+y,1,1);
            g.dispose();
            ImageIO.write(lcd,"png",items.resolve("psd_door_shenzhen_lcd.png").toFile());
        }
        // A single small sheet for the whole platform, including the lime footer.
        int digit=hd?64:24;
        var digits=new BufferedImage(10*digit,2*digit,BufferedImage.TYPE_INT_ARGB);
        Graphics2D plate=canvas(digits,560,112);
        plate.setColor(new Color(0x168954));plate.fillRect(0,0,560,78);
        plate.setColor(new Color(0xc6df63));plate.fillRect(0,78,560,34);
        plate.setColor(Color.WHITE);
        for(int d=0;d<10;d++)label(plate,String.valueOf(d),28+56*d,40,43,52,.6,true);
        plate.dispose();
        ImageIO.write(digits,"png",entity.resolve("fz_apg_digits.png").toFile());
        var szLogo=ImageIO.read(src.resolve(ROOT+"block/shenzhen_logo.png").toFile());
        for (String id : new String[]{"band","ends","heads","up_tail","down_head","stripe","logo","apg_band","apg_logo","sz"}) {
            int width=hd?768:256, height=width/4;
            BufferedImage b=new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
            Graphics2D g=canvas(b,768,192);
            g.setColor(Color.WHITE);
            switch(id) {
                case "band" -> {
                    for(int k=0;k<5;k++){
                        g.fillRect(0,65+14*k,132,7);
                        g.fillRect(636,65+14*k,132,7);
                    }
                    label(g,"绿色地铁",246,96,183,55,2);
                    label(g,"幸福穿梭",522,96,183,55,2);
                }
                case "apg_band" -> {
                    for(int k=0;k<5;k++) {
                        g.fillRect(0,65+14*k,103,7);
                        g.fillRect(665,65+14*k,103,7);
                    }
                    label(g,"绿色地铁",298,96,218,54,2,true);
                    label(g,"幸福穿梭",538,96,218,54,2,true);
                }
                case "apg_logo" -> g.drawImage(logo,110,57,61,78,null);
                case "stripe" -> { for(int k=0;k<5;k++) g.fillRect(0,65+14*k,768,7); }
                case "logo" -> g.drawImage(logo,359,58,50,76,null);
                case "sz" -> {
                    g.drawImage(szLogo,30,22,140,148,null);
                    g.setColor(new Color(0x166e46));
                    label(g,"深圳地铁",461,65,470,82,2);
                    label(g,"Shenzhen Metro",461,144,475,48,1);
                }
                default -> {
                    g.setColor(new Color(0x202629));
                    String caption=switch(id) {
                        case "heads" -> "上行头端";
                        case "ends" -> "下行尾端";
                        case "up_tail" -> "上行尾端";
                        case "down_head" -> "下行头端";
                        default -> throw new IllegalArgumentException(id);
                    };
                    label(g,caption,469,96,420,104,2,true);
                    symbol(g,130,96,118,2);
                }
            }
            g.dispose();
            ImageIO.write(b,"png",entity.resolve("corner_"+id+".png").toFile());
        }
    }

    static int[] windows(int part,boolean left) {
        return switch(part){
            case 0 -> left ? new int[]{56,328} : new int[]{40,344};
            case 1 -> left ? new int[]{56,200} : new int[]{40,216};
            default -> left ? new int[]{48,200} : new int[]{40,208};
        };
    }

    private static Graphics2D canvas(BufferedImage b,int w,int h){
        Graphics2D g=b.createGraphics();
        g.scale(b.getWidth()/(double)w,b.getHeight()/(double)h);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        return g;
    }

    private void warning(Graphics2D g,boolean left,boolean sz){
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        String id=(sz?"sz_":"xm_")+(left?"left":"right");
        if(sz) g.drawImage(photos.get(id),0,155,224,43,null);
        else g.drawImage(photos.get(id),6,83,212,53,null);
        if(sz){
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(3));
            g.drawOval(81,201,62,62);
            for(int d:new int[]{-1,1})
                g.fillPolygon(new int[]{112+d*4,112+d*23,112+d*4},new int[]{211,232,253},3);
        }
    }

    private static void fuzhouBand(Graphics2D g,boolean locked) {
        // The mask is recoloured on upload. Black jambs and warning icons stay neutral.
        g.setColor(Color.MAGENTA);
        if(locked) {
            for(int k=0;k<5;k++) g.fillRect(0,229+6*k,224,3);
            return;
        }
        for(int k=0;k<5;k++){
            // 16 px = one model unit, including the top UV rim at y=32.
            // y=242 gives 18.875/32 from floor, shared with CornerRenderer.
            int y=229+6*k;
            g.fillRect(0,y,35,3);g.fillRect(61,y,102,3);g.fillRect(189,y,35,3);
        }
        for(int d:new int[]{-1,1}){
            g.setStroke(new BasicStroke(6));
            g.drawPolyline(new int[]{112+d*56,112+d*68,112+d*56},new int[]{227,242,257},3);
        }
        g.setColor(new Color(0x242729));g.fillOval(87,217,50,50);
        g.setColor(Color.WHITE);g.setStroke(new BasicStroke(2));g.drawOval(87,217,50,50);
        for(int d:new int[]{-1,1}) g.fillPolygon(new int[]{112+d*4,112+d*20,112+d*4},new int[]{224,242,260},3);
    }

    private void fuzhouWarning(Graphics2D g, boolean left, boolean split) {
        g.setColor(Color.WHITE);
        g.fillRoundRect(0,174,224,41,3,3);
        for (int i=0;i<4;i++) {
            int x=split?15+i*27:17+i*32;
            if(!left) x=224-x;
            symbol(g,x,191,split?22:25,i==2?4:i);
            g.setColor(Color.BLACK);
            label(g,new String[]{"小心间隙","当心夹手","禁止倚靠","请勿抢上"}[i],x,209,split?23:26,5,.1);
        }
        int cx=left?(split?168:175):(split?56:49);
        g.setColor(new Color(0x171b1d));
        label(g,left?"灯闪铃响":"勿上下车",cx,190,87,21,.6,true);
        label(g,left?"When the alarm sounds":"Do not board or alight",cx,207,87,7,.15);
    }

    // The notice stays inside each moving leaf. The middle of a split leaf falls
    // between the two text groups, away from the no-entry symbol.
    private void cityNotice(Graphics2D g, boolean left, boolean fz, boolean split) {
        g.setColor(Color.WHITE);
        g.fillRoundRect(5,103,214,94,8,8);
        if (fz) {
            g.setColor(new Color(0x155055));
            g.fillRoundRect(8,106,208,88,6,6);
            g.setColor(Color.WHITE);
            g.fillRoundRect(11,109,202,82,4,4);
            g.setColor(Color.MAGENTA);
            for(int k=0;k<3;k++) g.fillRect(17,175+k*5,190,3);
            g.setColor(new Color(0x172e36));
            label(g,left?"此门不开":"请往邻门",112,133,124,31,.9,true);
            if (split) {
                label(g,left?"Door out":"Please use",69,161,72,11,.18,true);
                label(g,left?"of service":"the next door",155,161,79,11,.18,true);
            } else label(g,left?"Door out of service":"Please use the next door",112,161,157,11,.18);
            for (int d:new int[]{-1,1}) {
                g.setColor(new Color(0xb52029));
                g.setStroke(new BasicStroke(5,BasicStroke.CAP_SQUARE,BasicStroke.JOIN_MITER));
                for (int x:new int[]{75,85}) g.drawPolyline(new int[]{112+d*x,112+d*(x+6),112+d*x},new int[]{124,134,144},3);
            }
        } else {
            g.setColor(new Color(0x00684e));
            g.fillRoundRect(8,106,208,88,6,6);
            g.setColor(new Color(0xffcf21));
            g.fillRect(12,177,200,13);
            g.setColor(new Color(0x20272b));
            for(int x=12;x<=192;x+=20)g.fillPolygon(new int[]{x,x+9,x+19,x+10},new int[]{190,190,177,177},4);
            int icon=left?41:183, cx=left?141:83;
            g.setColor(Color.WHITE);g.fillOval(icon-26,116,52,52);
            g.setColor(new Color(0xe12532));g.fillOval(icon-23,119,46,46);
            g.setColor(Color.WHITE);g.fillRect(icon-16,138,32,8);
            if(split) {
                label(g,left?"此门":"请往相邻",left?86:59,132,left?40:88,22,.65,true);
                label(g,left?"暂停使用":"车门",left?165:138,132,left?88:40,22,.65,true);
                label(g,left?"Out of":"Use the next",left?86:59,160,left?39:83,11,.2,true);
                label(g,left?"service":"door",left?165:138,160,left?69:38,11,.2,true);
            } else {
                label(g,left?"此门暂停使用":"请往相邻车门",cx,132,132,23,.7,true);
                label(g,left?"Out of service":"Use the next door",cx,160,118,12,.2,true);
            }
        }
    }

    private void apgPrints(Path detail,Path entity,boolean hd,boolean left,String side) throws IOException {
        String stem="apg_door_top_"+side;
        int[] windows=left?new int[]{40,304}:new int[]{32,312};
        for(int line:new int[]{1,2,3,4,6,9,0}) {
            boolean sz=line==0;
            String suffix=sz?"_sz":line==1?"":"_l"+line;
            BufferedImage upper=copyAt(detail,stem+(sz?"_sz":""),hd?1088:256,hd?288:68);
            for(int face=0;face<2;face++) {
                Graphics2D g=canvas(upper,544,144);
                g.translate(windows[face],0);
                g.clipRect(0,40,216,104);
                g.setComposite(AlphaComposite.Clear);
                g.fillRect(0,40,216,104);
                g.setComposite(AlphaComposite.SrcOver);
                g.scale(216d/224,1);
                if(sz) {
                    g.translate(0,-59);
                    cityNotice(g,left,false,false);
                } else {
                    g.translate(0,-14);
                    notice(g,lineColor(line),left,face==1,224,false,false);
                }
                g.dispose();
            }
            ImageIO.write(upper,"png",entity.resolve(stem+suffix+"_locked.png").toFile());
        }
        fuzhouApg(entity,hd,left,side);
    }

    // One coordinate system for both MTR cuboids. Each model unit gets exactly
    // 7 or 32 texels so the five stripes and opening disc meet at the UV seam.
    private void fuzhouApg(Path entity,boolean hd,boolean left,String side) throws IOException {
        int unit=hd?32:7;
        var steel=PlatformFinishes.apgSteel(16*unit);
        for(boolean locked:new boolean[]{false,true}) for(boolean upper:new boolean[]{true,false}) {
            int h=upper?9:27;
            var skin=new BufferedImage(34*unit,h*unit,BufferedImage.TYPE_INT_ARGB);
            Graphics2D base=canvas(skin,544,h*16);
            base.setColor(new Color(0x202326));base.fillRect(0,0,544,h*16);
            if(upper) {
                base.setColor(new Color(0xd1cfc8));base.fillRect(0,0,544,16);
            } else {
                // The lower model includes a protruding plinth and a sloped return.
                base.setColor(new Color(0xaaa49c));base.fillRect(0,272,544,160);
            }
            for(int origin:new int[]{16,288}) {
                if(!upper) {
                    // Both extra UV islands sample their physical section of the
                    // same sheet. Keep the rubber stile all the way to the sill.
                    base.setColor(new Color(0x202326));base.fillRect(origin,288,256,144);
                    int w=steel.getWidth(),joint=w*57/153;
                    base.drawImage(steel,origin+3,288,origin+253,384,0,joint,w,w,null);
                    base.drawImage(steel,origin+3,384,origin+253,432,0,w*34/153,w,joint,null);
                }
                Graphics2D g=(Graphics2D)base.create();
                g.translate(origin,upper?16:-112);
                g.clipRect(0,upper?0:128,256,upper?128:256);
                g.setComposite(AlphaComposite.Clear);g.fillRect(7,23,242,191);
                g.setComposite(AlphaComposite.SrcOver);
                g.drawImage(steel,3,231,250,153,null);
                g.setColor(new Color(0xe3dfda));g.fillRect(0,0,256,3);
                g.setColor(new Color(0x42474a));g.fillRect(6,23,2,191);g.fillRect(248,23,2,191);
                g.setColor(new Color(0xd4d5ce));g.fillOval((origin==288)==left?240:10,158,6,6);
                if(upper) apgWarning(g,left);
                apgBand(g,locked);
                if(locked) {
                    g.translate(16,-27);
                    cityNotice(g,left,true,false);
                }
                g.dispose();
            }
            base.dispose();
            String name="apg_door_"+(upper?"top_":"bottom_")+side+"_fz"+(locked?"_locked":"");
            ImageIO.write(skin,"png",entity.resolve(name+".png").toFile());
        }
    }

    private static void apgBand(Graphics2D g,boolean locked) {
        // The upload code keys on exact magenta. Avoid blending it into the disc.
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setColor(Color.MAGENTA);
        for(int y=107;y<=131;y+=6) {
            if(locked) g.fillRect(12,y,232,3);
            else for(int start:new int[]{12,65,156,207}) g.fillRect(start,y,37,3);
        }
        if(!locked) {
            for(int d:new int[]{-1,1}) {
                g.setStroke(new BasicStroke(7,BasicStroke.CAP_BUTT,BasicStroke.JOIN_MITER));
                g.drawPolyline(new int[]{128+d*68,128+d*76,128+d*68},new int[]{107,120,133},3);
            }
            g.setColor(new Color(0x272f32));g.fillOval(97,89,62,62);
            g.setColor(new Color(0xf1f4ef));g.setStroke(new BasicStroke(3));g.drawOval(97,89,62,62);
            for(int d:new int[]{-1,1}) g.fillPolygon(new int[]{128+d*4,128+d*23,128+d*4},new int[]{101,120,139},3);
        }
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
    }

    private void apgWarning(Graphics2D g,boolean left) {
        g.setColor(new Color(0xfafaf9));g.fillRoundRect(16,27,224,37,3,3);
        String[] captions={"小心间隙","当心夹手","禁止倚靠","请勿抢上"};
        for(int i=0;i<4;i++) {
            int x=34+i*31;
            if(!left)x=256-x;
            symbol(g,x,40,21,i==2?4:i);
            if(i>=2) {
                g.setColor(new Color(0xc42638));g.fillRect(x-13,52,26,10);
                g.setColor(Color.WHITE);
            } else g.setColor(Color.BLACK);
            label(g,captions[i],x,57,24,6,.1);
        }
        int cx=left?191:65;
        g.setColor(new Color(0x202327));
        label(g,left?"灯闪铃响":"勿上下车",cx,42,84,19,.65,true);
        label(g,left?"When the alarm sounds":"Do not board or alight",cx,56,83,5.5,.1);
    }

    // Separate the decals from the glass UVs so the renderer can place them by connected span.
    private void glassWarnings(Path out,Path pack) throws IOException {
        for(Path root:new Path[]{out,pack}) for(String city:new String[]{"xm","sz"}) {
            String name=city+"_lean";
            int n=root.equals(pack)?192:128;
            var image=new BufferedImage(n,n*3/2,BufferedImage.TYPE_INT_ARGB);
            var g=canvas(image,128,192);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            // Both cities use the same pictogram. Only the Shenzhen caption is different.
            g.drawImage(photos.get("xm_lean"),0,0,128,192,null);
            if(city.equals("sz")) {
                g.setColor(new Color(0xc6242d));g.fillRect(12,127,104,50);
                g.setColor(Color.WHITE);
                label(g,"禁止倚靠",64,143,81,17,.35,true);
                label(g,"No Leaning",64,163,73,10,.1,true);
            }
            g.dispose();
            ImageIO.write(image,"png",root.resolve(ROOT+"entity/psd/corner_"+name+".png").toFile());
        }
    }

    private static void openingDisc(Graphics2D g,int y) {
        g.setColor(new Color(0xf6fcff));
        g.setStroke(new BasicStroke(2.9f));
        g.draw(new Ellipse2D.Double(83,y-29,58,58));
        for(int sign:new int[]{-1,1})
            g.fillPolygon(new int[]{112+sign*5,112+sign*24,112+sign*5},new int[]{y-19,y,y+19},3);
    }

    // APG has its UV seam above the warning on the original model. Put the new
    // warning on the upper window and the double arrow immediately below it.
    private void apgWindow(Path detail,Path target,boolean hd,boolean left,String side) throws IOException {
        String stem="apg_door_top_"+side;
        var upper=copyAt(detail,stem,hd?1088:256,hd?288:68);
        for(int x:left?new int[]{40,304}:new int[]{32,312}) {
            Graphics2D g=canvas(upper,544,144);
            g.setComposite(AlphaComposite.Clear);g.fillRect(x,42,216,102);
            g.setComposite(AlphaComposite.SrcOver);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(photos.get(left?"xm_left":"xm_right"),x+6,67,204,51,null);
            g.dispose();
        }
        ImageIO.write(upper,"png",target.resolve(stem+".png").toFile());
    }

    private void lowerPrints(Path out,Path pack) throws IOException {
        Path detail=pack.resolve(ROOT+"block");
        for (Path root:new Path[]{out,pack}) {
            boolean hd=root.equals(pack);
            Path entity=root.resolve(ROOT+"entity/psd");
            for (boolean left:new boolean[]{true,false}) {
                String side=left?"left":"right";
                apgPrints(detail,entity,hd,left,side);
                Path block=root.resolve(ROOT+"block");
                apgWindow(detail,block,hd,left,side);
                for (int part=0;part<=3;part++) {
                    boolean low=part==3;
                    String stem=low?"apg_door_bottom_"+side:part==0?"psd_door_bottom_"+side+"_1":
                            "psd_door_end_bottom_"+side+"_"+part+"_1";
                    int dw=low?544:part==0?576:320,dh=low?432:288;
                    int w=hd?dw*2:256,h=(int)Math.round(dh*(double)w/dw);
                    BufferedImage base=copyAt(detail,stem,w,h);
                    int[] panes=low?(left?new int[]{40,304}:new int[]{32,312}):windows(part,left);
                    if(low) {
                        Graphics2D clear=canvas(base,dw,dh);
                        clear.setComposite(AlphaComposite.Clear);
                        for(int pane:panes)clear.fillRect(pane-1,16,218,52);
                        clear.dispose();
                        ImageIO.write(base,"png",block.resolve(stem+".png").toFile());
                    }
                    // The plain lower skin stays free of opening arrows for locked doors.
                    for(int i=0;i<2;i++) {
                        Graphics2D arrows=canvas(base,dw,dh);
                        arrows.translate(panes[i],0);
                        if(low)arrows.scale(216d/224,1);
                        if(!low && part!=0) {
                            // Keep one complete disc on the moving meeting stile, never bisect it.
                            if(part==2){arrows.dispose();continue;}
                            arrows.translate(-64,0);
                        }
                        openingDisc(arrows,low?50:65);
                        arrows.dispose();
                    }
                    ImageIO.write(base,"png",entity.resolve(stem+"_active.png").toFile());
                    for(int line:LINES) {
                        BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
                        Graphics2D g=b.createGraphics();
                        g.drawImage(base,0,0,null);g.dispose();
                        g=canvas(b,dw,dh);
                        if(low) {
                            // The steel panel belongs to the second face of the 34 x 27 UV map.
                            g.translate(left?304:320,210);
                        } else {
                            g.translate(windows(part,left)[1],160);
                            if(part!=0) {
                                g.clipRect(0,-160,part==1?96:104,288);
                                g.scale((part==1?96:104)/112d,1);
                                if(left!=(part==2))g.translate(-112,0);
                            }
                        }
                        // Keep the artwork away from the telescopic joint and door stile.
                        mascot(g,left,left?55:169,0,low?88:68);
                        int cx=left?151:73;
                        if(!low && part!=0) cx+=left?9:-9;
                        g.setColor(new Color(lineColor(line)));
                        label(g,left?"上车走两边":"人少处排队",cx,5,83,15,.45,true);
                        label(g,left?"下车走中间":"乘车讲文明",cx,23,83,15,.45,true);
                        g.dispose();
                        String suffix=line==1?"":"_l"+line;
                        ImageIO.write(b,"png",entity.resolve(stem+suffix+"_joined.png").toFile());
                    }
                }
            }
        }
    }

    private void mascot(Graphics2D g,boolean left,int cx,int cy,int h) {
        BufferedImage img=photos.get(left?"mascot_left":"mascot_right");
        int w=Math.round((float)h*img.getWidth()/img.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(img,cx-w/2,cy-h/2,w,h,null);
    }

    private static BufferedImage copyAt(Path dir,String stem,int w,int h) throws IOException {
        BufferedImage original=ImageIO.read(dir.resolve(stem+".png").toFile());
        BufferedImage b=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(original,0,0,w,h,null);
        g.dispose();
        return b;
    }

    private static void symbol(Graphics2D parent,int x,int y,int size,int kind){
        Graphics2D g=(Graphics2D)parent.create();
        g.translate(x,y);g.scale(size/40d,size/40d);
        g.setStroke(new BasicStroke(3,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        if(kind<2){
            Polygon tri=new Polygon(new int[]{0,-19,19},new int[]{-18,16,16},3);
            g.setColor(new Color(0xffcf00));g.fill(tri);g.setColor(Color.BLACK);g.draw(tri);
            if(kind==0){
                g.fillRect(-12,9,10,4);g.fillRect(3,9,9,4);
                g.fillOval(-4,-8,6,6);g.drawLine(-2,-1,-5,6);g.drawLine(-3,1,5,5);
            }else{
                g.fillRect(3,-3,3,15);
                for(int i=0;i<3;i++)g.drawLine(-6,2+i*4,1,1+i*4);
            }
        }else{
            g.setColor(Color.WHITE);g.fillOval(-19,-19,38,38);g.setColor(Color.BLACK);
            if(kind==4) {
                g.fillRect(8,-11,3,22);g.fillOval(0,-13,7,7);
                g.drawLine(3,-5,3,4);g.drawLine(3,4,-6,11);g.drawLine(-5,2,2,-3);
            } else {
                g.fillOval(-2,-13,7,7);g.drawLine(0,-4,-4,4);g.drawLine(-4,4,-9,11);
                g.drawLine(-4,4,4,11);g.drawLine(-4,0,6,0);
                if(kind==3)g.fillRect(8,-11,3,23);
            }
            g.setColor(new Color(0xde202c));g.drawOval(-18,-18,36,36);g.drawLine(-12,-12,12,12);
        }
        g.dispose();
    }
}
