import com.jaypetez.byrdman.art.BackdropArt;
import com.jaypetez.byrdman.art.ByrdmanSprites;
import com.jaypetez.byrdman.art.StageLooks;
import com.jaypetez.byrdman.art.TileArt;
import com.jaypetez.byrdman.core.TimeOfDay;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Makes Byrdman's two Play listing graphics (#141) from the game's own art. Not part of the app
 * build: `render.sh` beside it compiles :core and :engine for the JVM and runs this with those classes.
 *
 * - icon-512.png: the launcher icon (the adaptive icon in res/) at 512 x 512, full square.
 * - feature-1024x500.png: Byrdman and his name over the game's own backdrops, 24-bit, no alpha.
 * - with a fifth argument, the iOS app icon (#103): the same icon drawn at 1024 x 1024, 24-bit, no
 *   alpha (App Store Connect rejects an icon with an alpha channel), as AppIcon-1024.png in that folder.
 *
 * Usage: java -cp <engine jvm classes>;<core jvm classes>;<kotlin-stdlib> StoreGraphics.java <res dir> <kenney tiles.png> <out dir> <Roboto-Bold.ttf> [<AppIcon.appiconset dir>]
 *    or: java -cp ... StoreGraphics.java --check-font <Roboto-Bold.ttf>   (checks the file and its hash, draws nothing)
 */
public class StoreGraphics {
    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--check-font")) {
            verifiedTitleFont(new File(args[1]));
            System.out.println("title font: Roboto Bold v2.138");
            return;
        }
        if (args.length != 4 && args.length != 5) throw new IllegalArgumentException("usage: <res dir> <kenney tiles.png> <out dir> <Roboto-Bold.ttf> [<AppIcon.appiconset dir>]");
        // The font first: a missing or wrong font fails before anything is written.
        Font font = titleFont(new File(args[3]));
        File res = new File(args[0]);
        BufferedImage tiles = javax.imageio.ImageIO.read(new File(args[1]));
        File out = new File(args[2]);
        out.mkdirs();
        write(icon(res, 512, BufferedImage.TYPE_INT_ARGB), new File(out, "icon-512.png"));
        write(feature(tiles, font), new File(out, "feature-1024x500.png"));
        if (args.length == 5) write(icon(res, 1024, BufferedImage.TYPE_INT_RGB), new File(args[4], "AppIcon-1024.png"));
    }

    static void write(BufferedImage img, File f) throws Exception {
        if (!javax.imageio.ImageIO.write(img, "png", f)) throw new IllegalStateException("no PNG writer");
        System.out.println(f + ": " + img.getWidth() + "x" + img.getHeight() + ", " + f.length() + " bytes");
    }

    // ------------------------------------------------------------------ the icon

    /** The foreground's paths exactly as res/drawable/ic_launcher_foreground.xml has them: drawn below by hand. */
    static final List<String> FOREGROUND_PATHS = List.of(
        "M14,12h18a6,6 0,0 1,6 6v14a6,6 0,0 1,-6 6h-18a6,6 0,0 1,-6 -6v-14a6,6 0,0 1,6 -6z",
        "M4,26h30v5h-30z",
        "M28,19m-4,0a4,4 0,1 1,8 0a4,4 0,1 1,-8 0",
        "M29.5,19m-2,0a2,2 0,1 1,4 0a2,2 0,1 1,-4 0",
        "M37,20l8,3l-8,3z"
    );

    /**
     * The adaptive icon at `size` px (512 for Play, 1024 for iOS): its sky background and Byrdman's face. A launcher shows the middle
     * 72 of the 108 dp canvas (the rest is room for its parallax), so that is what fills the square,
     * as a phone shows it. Play rounds the corners itself (a 30% radius); the face sits in the 66 dp
     * safe circle, well clear of them; iOS masks its own corners too. `type` is TYPE_INT_ARGB for
     * Play's 32-bit icon and TYPE_INT_RGB for iOS's, which must have no alpha channel. Fails if the XML no longer matches what is drawn here.
     */
    static BufferedImage icon(File res, int size, int type) throws Exception {
        String xml = Files.readString(new File(res, "drawable/ic_launcher_foreground.xml").toPath());
        String adaptive = Files.readString(new File(res, "mipmap-anydpi-v26/ic_launcher.xml").toPath());
        String colors = Files.readString(new File(res, "values/colors.xml").toPath());
        for (String p : FOREGROUND_PATHS) require(xml.contains("android:pathData=\"" + p + "\""), "foreground path changed: " + p);
        for (String c : List.of("#FAD23C", "#DC3232", "#FFFFFF", "#000000", "#F07828")) require(xml.contains(c), "colour changed: " + c);
        require(xml.contains("android:scaleX=\"1.25\"") && xml.contains("android:translateX=\"23.4\"") && xml.contains("android:translateY=\"22.75\""), "group transform changed");
        require(adaptive.contains("@color/byrdman_sky"), "background changed");
        require(colors.contains("<color name=\"byrdman_sky\">#78C4EC</color>"), "byrdman_sky changed");

        BufferedImage img = new BufferedImage(size, size, type);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setColor(new Color(0x78C4EC));
        g.fillRect(0, 0, size, size);
        double k = size / 72.0;
        g.scale(k, k);
        g.translate(-18, -18);
        g.translate(23.4, 22.75);
        g.scale(1.25, 1.25);
        g.setColor(new Color(0xFAD23C));
        g.fill(new RoundRectangle2D.Double(8, 12, 30, 26, 12, 12));
        g.setColor(new Color(0xDC3232));
        g.fill(new Rectangle2D.Double(4, 26, 30, 5));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(24, 15, 8, 8));
        g.setColor(Color.BLACK);
        g.fill(new Ellipse2D.Double(27.5, 17, 4, 4));
        Path2D beak = new Path2D.Double();
        beak.moveTo(37, 20);
        beak.lineTo(45, 23);
        beak.lineTo(37, 26);
        beak.closePath();
        g.setColor(new Color(0xF07828));
        g.fill(beak);
        g.dispose();
        return img;
    }

    static void require(boolean ok, String why) {
        if (!ok) throw new IllegalStateException("res/ changed, update StoreGraphics.icon: " + why);
    }

    // ------------------------------------------------------------------ the feature graphic

    /** Art pixels per screen pixel: the game's own art, doubled, nearest-neighbour. */
    static final int PX = 2;
    static final int W = 1024 / PX;
    static final int H = 500 / PX;
    static final BackdropArt ART = BackdropArt.INSTANCE;
    /** Art rows cut off the top of the game's 270-row screen (sky), so 250 rows fit 500 px. */
    static final int CUT = ART.getART_H() - H;

    /**
     * Snowy Peaks on the left, Buttercup Meadows in the middle and Whispering Woods on the right, at
     * noon, run into each other with an ordered dither, so the strip reads as a journey through the
     * worlds. Only free content: each backdrop is a free stage's own (1-1 Meadow Path, 2-1 Forest
     * Edge, and 3-1 Frosty Foothills, Snowy Peaks' free first stage). The listing's main image
     * shouldn't sell what costs money (#141 review; Play's rule on misleading promotional images);
     * StoreGraphicsTest checks every backdrop named here against FullFlightRules. Byrdman jumps in
     * the middle under his name. The far edges carry only scenery, since Play crops them in some places.
     */
    static BufferedImage feature(BufferedImage tiles, Font font) {
        TimeOfDay noon = TimeOfDay.NOON;
        int[] snow = scene("pine_ridge", TileArt.INSTANCE.getSNOW(), tiles, noon, 120);
        int[] meadow = scene("rolling_hills", TileArt.INSTANCE.getMEADOW(), tiles, noon, 0);
        int[] forest = scene("forest_edge", TileArt.INSTANCE.getFOREST(), tiles, noon, 260);
        int[] art = new int[W * H];
        int[][] bayer = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double d = (bayer[y & 3][x & 3] + 0.5) / 16.0;
            int[] src;
            if (x < W / 2) src = ramp(x, 100, 170) > d ? meadow : snow;
            else src = ramp(x, W - 170, W - 100) > d ? forest : meadow;
            art[y * W + x] = src[y * W + x];
        }
        // Coins in an arc along Byrdman's jump, as the game draws them (Kenney tile 151).
        int[] coin = tile(tiles, 151);
        int groundTop = ART.getPIT_TOP() - CUT;
        for (int i = 0; i < 5; i++) {
            double t = (i - 2) / 2.0;
            int cx = W / 2 - 80 + i * 40;
            int cy = groundTop - 46 - (int) Math.round(28 * (1 - t * t));
            if (i == 2) continue; // Byrdman is there
            blit(art, coin, 18, 18, cx - 9, cy - 9);
        }
        // Byrdman mid-jump, from the game's own frame.
        List<String> jump = ByrdmanSprites.INSTANCE.trim(ByrdmanSprites.INSTANCE.getJUMP());
        Map<Character, Integer> pal = ByrdmanSprites.INSTANCE.getPALETTE();
        BufferedImage out = new BufferedImage(1024, 500, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 500; y++) for (int x = 0; x < 1024; x++) out.setRGB(x, y, art[(y / PX) * W + x / PX]);
        java.awt.Graphics2D g = out.createGraphics();
        // The bird bigger than the scenery (8 screen px to its pixel, 4 times the scenery's), so he reads at thumbnail size.
        int bs = 8;
        int bw = jump.get(0).length() * bs;
        int bh = jump.size() * bs;
        int bx = 512 - bw / 2;
        int by = 2 * (groundTop - 30) - bh;
        for (int r = 0; r < jump.size(); r++) for (int c = 0; c < jump.get(r).length(); c++) {
            char ch = jump.get(r).charAt(c);
            if (ch == '.') continue;
            g.setColor(new Color(pal.get(ch), true));
            g.fillRect(bx + c * bs, by + r * bs, bs, bs);
        }
        title(g, font, "Byrdman", 512, by - 26);
        g.dispose();
        return out;
    }

    /** 0 left of [a], 1 right of [b], linear between. */
    static double ramp(int x, int a, int b) {
        return Math.max(0, Math.min(1, (x - a) / (double) (b - a)));
    }

    /**
     * The game's screen for backdrop [name] at [time], [W] x [H] art pixels (the top [CUT] rows of
     * sky dropped): the sky gradient and sun, the parallax layers as `BackdropRenderer` draws them
     * (camera [cam] art pixels along), the far haze, the pit colour, then a flat run of [theme]'s
     * ground two tiles deep with its decorations, as `GameRenderer` tiles it.
     */
    static int[] scene(String name, TileArt.Theme theme, BufferedImage tiles, TimeOfDay time, int cam) {
        int fullH = ART.getART_H();
        BufferedImage img = new BufferedImage(W, fullH, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        StageLooks.Sky sky = StageLooks.INSTANCE.sky(time);
        g.setColor(new Color(sky.getBottom()));
        g.fillRect(0, 0, W, fullH);
        float layerTop = fullH * 0.3f;
        g.setPaint(new java.awt.GradientPaint(0, 0, new Color(sky.getTop()), 0, layerTop + 1, new Color(sky.getBottom())));
        g.fillRect(0, 0, W, (int) layerTop + 1);
        // The sun with its soft glow, where the game puts it on a 16:9 screen ([Body.fx] of its width).
        StageLooks.Body b = sky.getBody();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double cx = W * 0.5 + (b.getFx() - 0.5) * fullH * 16 / 9.0 * 0.62;
        double cy = b.getFy() * fullH;
        double r = b.getRadius() * fullH;
        int[] alphas = {50, 90, 255};
        double[] radii = {1.7, 1.3, 1.0};
        for (int i = 0; i < 3; i++) {
            Color c = new Color(b.getColor());
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), alphas[i]));
            double rr = r * radii[i];
            g.fill(new Ellipse2D.Double(cx - rr, cy - rr, rr * 2, rr * 2));
        }
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        BackdropArt.BackdropSet set = ART.of(name);
        List<BackdropArt.Baked> baked = ART.bake(set, time);
        BackdropArt.Haze haze = set.getHaze();
        Color horizon = new Color(sky.getBottom());
        for (BackdropArt.Baked l : baked) {
            BufferedImage strip = new BufferedImage(l.getWidth(), l.getHeight(), BufferedImage.TYPE_INT_ARGB);
            strip.setRGB(0, 0, l.getWidth(), l.getHeight(), l.getPixels(), 0, l.getWidth());
            int off = ART.offset(cam, l.getParallax(), BackdropArt.STRIP_W, false);
            for (int x = -off; x < W; x += l.getWidth()) g.drawImage(strip, x, l.getTop(), null);
            if (l.getFillRows() > 0) {
                g.setColor(new Color(l.getFill(), true));
                g.fillRect(0, l.getTop() + l.getHeight(), W, l.getFillRows());
            }
            if (l.getHazeAfter()) {
                Color clear = new Color(horizon.getRed(), horizon.getGreen(), horizon.getBlue(), 0);
                Color thick = new Color(horizon.getRed(), horizon.getGreen(), horizon.getBlue(), haze.getAlpha());
                g.setPaint(new java.awt.LinearGradientPaint(0, haze.getTop(), 0, haze.getBottom(),
                    new float[]{0f, 0.6f, 1f}, new Color[]{clear, thick, clear}));
                g.fillRect(0, haze.getTop(), W, haze.getBottom() - haze.getTop());
            }
        }
        int pitTop = ART.getPIT_TOP();
        g.setColor(new Color(ART.pit(set, time)));
        g.fillRect(0, pitTop, W, fullH - pitTop);
        // The ground: the surface row, then the fill below it, and a decoration on about one column in five.
        int t = 18;
        int cols = (W + t - 1) / t;
        for (int col = 0; col < cols; col++) {
            int x = col * t;
            g.drawImage(sub(tiles, theme.getTopMiddle()), x, pitTop, null);
            int[] fill = theme.getFill();
            g.drawImage(sub(tiles, fill[Math.floorMod(col * 7 + 3, fill.length)]), x, pitTop + t, null);
            int d = TileArt.INSTANCE.decor(theme, col + cam / t);
            if (d >= 0 && Math.abs(x + t / 2 - W / 2) > 40) g.drawImage(sub(tiles, d), x, pitTop - t, null);
        }
        g.dispose();
        int[] px = new int[W * H];
        img.getRGB(0, CUT, W, H, px, 0, W);
        return px;
    }

    static BufferedImage sub(BufferedImage tiles, int index) {
        return tiles.getSubimage((index % TileArt.TILE_COLUMNS) * 18, (index / TileArt.TILE_COLUMNS) * 18, 18, 18);
    }

    static int[] tile(BufferedImage tiles, int index) {
        int[] px = new int[18 * 18];
        sub(tiles, index).getRGB(0, 0, 18, 18, px, 0, 18);
        return px;
    }

    static void blit(int[] art, int[] src, int w, int h, int x0, int y0) {
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int p = src[y * w + x];
            int tx = x0 + x, ty = y0 + y;
            if ((p >>> 24) < 128 || tx < 0 || ty < 0 || tx >= W || ty >= H) continue;
            art[ty * W + tx] = p;
        }
    }

    /**
     * The name as the title screen letters it: heavy white, with a thick dark outline. Centred on
     * [cx], its baseline at [baseline].
     */
    static void title(java.awt.Graphics2D g, Font font, String text, int cx, int baseline) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        FontRenderContext frc = g.getFontRenderContext();
        TextLayout layout = new TextLayout(text, font.deriveFont(Font.PLAIN, 120f), frc);
        Rectangle2D bounds = layout.getBounds();
        Shape shape = layout.getOutline(AffineTransform.getTranslateInstance(cx - bounds.getCenterX(), baseline));
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0x1C1422));
        g.setStroke(new BasicStroke(16f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setColor(Color.WHITE);
        g.fill(shape);
    }

    /**
     * The SHA-256 of `fonts/Roboto-Bold.ttf`: Roboto Bold v2.138 from googlefonts/roboto's
     * roboto-unhinted.zip (Apache License 2.0, `fonts/LICENSE-Roboto.txt`). The same family as
     * the game's default system font (Roboto on stock Android, where the game draws its title with
     * synthetic bold, not this cut).
     */
    static final String ROBOTO_BOLD_SHA256 = "2ca2b3bfc2c2d43fa8f2b7227982d735fd537ecf113a4c56cc2d292bcc3106c8";

    /**
     * The committed title font file, checked without AWT: it must exist and hash to
     * {@link #ROBOTO_BOLD_SHA256}, which pins that exact Roboto Bold (StoreGraphicsTest reads its
     * name table). Fails if the file is missing or is anything else; no installed font is tried.
     */
    static File verifiedTitleFont(File file) throws Exception {
        if (!file.isFile()) throw new IllegalStateException("Roboto Bold not found at " + file + ": the title font is committed beside render.sh; no system font is used instead");
        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file.toPath())));
        if (!sha.equals(ROBOTO_BOLD_SHA256)) throw new IllegalStateException(file + " is not Roboto Bold v2.138 (sha256 " + sha + ")");
        return file;
    }

    /**
     * The title's font, from the committed file only: never an installed font, so the graphic is
     * the same on every machine and no system font's licence comes into it. AWT loads it only here,
     * when drawing, after {@link #verifiedTitleFont} has checked the file.
     */
    static Font titleFont(File file) throws Exception {
        return Font.createFont(Font.TRUETYPE_FONT, verifiedTitleFont(file));
    }
}
