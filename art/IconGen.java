import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/**
 * Generates Android launcher icon assets from a single square-tile source image.
 *
 * The source is an already-finished rounded-square icon tile sitting on a flat page background.
 * An adaptive icon needs those two things separated, so we:
 *   1. locate the tile,
 *   2. mask off the artwork by brightness and model what is left — the tile's own backdrop —
 *      as a smooth low-resolution field, inpainting under the mask,
 *   3. alpha-key the artwork against that model.
 *
 * The emitted adaptive BACKGROUND layer is that same modelled field, so any imperfection in the
 * keying composites back over a matching colour and disappears.
 */
public final class IconGen {

    static final int[] DENSITY_NUM = {1, 3, 2, 3, 4};
    static final int[] DENSITY_DEN = {1, 2, 1, 1, 1};
    static final String[] DENSITY_DIR = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};

    static final int ADAPTIVE_DP = 108;
    static final int LEGACY_DP = 48;
    /** Artwork is fitted inside this many of the 108 adaptive units; the safe zone is 66. */
    static final double SAFE_SPAN = 66.0;
    /** Brightness above which a tile pixel is assumed to be artwork rather than backdrop. */
    static final double ART_VALUE = 0.60;
    /** Resolution of the smooth backdrop model. The real backdrop is a slow radial glow. */
    static final int MODEL_GRID = 12;

    public static void main(String[] args) throws Exception {
        File src = new File(args[0]);
        File resDir = new File(args[1]);
        boolean debug = System.getenv("ICONGEN_DEBUG") != null;

        BufferedImage img = toArgb(ImageIO.read(src));
        System.out.println("source: " + img.getWidth() + "x" + img.getHeight());

        Rectangle tileBox = findTile(img);
        System.out.println("tile:   " + tileBox);
        BufferedImage tile = img.getSubimage(tileBox.x, tileBox.y, tileBox.width, tileBox.height);

        boolean[] rough = roughArtMask(tile);
        BufferedImage model = backdropModel(tile, rough);
        if (debug) write(model, new File("debug_model.png"));

        BufferedImage keyed = keyArtwork(tile, model);
        if (debug) write(keyed, new File("debug_keyed.png"));

        Rectangle art = findArtBounds(tile, model, debug);
        System.out.println("art:    " + art + "  (of tile " + tile.getWidth() + "px)");
        BufferedImage artImg = keyed.getSubimage(art.x, art.y, art.width, art.height);
        // No monochrome layer: this artwork is a filled 3D object, so its silhouette is a blob.
        // Launchers fall back to the full-colour icon, which reads far better than a bad one.

        // Trim the rounded fringe, where the page background bleeds into the tile.
        int fringe = (int) (tile.getWidth() * 0.04);
        BufferedImage backdrop = model.getSubimage(fringe, fringe,
                tile.getWidth() - 2 * fringe, tile.getHeight() - 2 * fringe);

        for (int d = 0; d < DENSITY_DIR.length; d++) {
            int adaptive = px(ADAPTIVE_DP, d);
            int legacy = px(LEGACY_DP, d);
            File dir = new File(resDir, "mipmap-" + DENSITY_DIR[d]);

            write(resample(backdrop, adaptive, adaptive), new File(dir, "ic_launcher_background.png"));
            write(fitOnCanvas(artImg, adaptive), new File(dir, "ic_launcher_foreground.png"));
            write(legacyIcon(tile, legacy, false), new File(dir, "ic_launcher.png"));
            write(legacyIcon(tile, legacy, true), new File(dir, "ic_launcher_round.png"));
        }
        write(legacyIcon(tile, 512, false), new File(resDir.getParentFile(), "ic_launcher-playstore.png"));
        System.out.println("done");
    }

    static int px(int dp, int d) {
        return (int) Math.round(dp * (double) DENSITY_NUM[d] / DENSITY_DEN[d]);
    }

    // ---------------------------------------------------------------- tile detection

    /**
     * The page background is whatever sits in the extreme corners; the tile is everything else.
     * Counting per row and per column rather than taking a raw bounding box rejects the JPEG
     * noise and faint vignetting a plain per-pixel box would latch onto.
     */
    static Rectangle findTile(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int bg = img.getRGB(2, 2);
        int[] rowHits = new int[h], colHits = new int[w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (dist(img.getRGB(x, y), bg) > 20) {
                    rowHits[y]++;
                    colHits[x]++;
                }
            }
        }
        int minY = firstAbove(rowHits, w / 100), maxY = lastAbove(rowHits, w / 100);
        int minX = firstAbove(colHits, h / 100), maxX = lastAbove(colHits, h / 100);
        if (maxX < 0 || maxY < 0) return new Rectangle(0, 0, w, h);

        int cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
        int side = Math.max(maxX - minX + 1, maxY - minY + 1);
        int x0 = Math.max(0, cx - side / 2), y0 = Math.max(0, cy - side / 2);
        side = Math.min(side, Math.min(w - x0, h - y0));
        return new Rectangle(x0, y0, side, side);
    }

    static int firstAbove(int[] counts, int min) {
        for (int i = 0; i < counts.length; i++) if (counts[i] > min) return i;
        return -1;
    }

    static int lastAbove(int[] counts, int min) {
        for (int i = counts.length - 1; i >= 0; i--) if (counts[i] > min) return i;
        return -1;
    }

    // ---------------------------------------------------------------- backdrop model

    /**
     * A first guess at where the artwork is, from brightness alone. The backdrop is a dark navy
     * (value well under 0.5) while every element of the artwork is bright. Dilated afterwards so
     * the soft glows around the artwork do not bleed into the model.
     */
    static boolean[] roughArtMask(BufferedImage tile) {
        int w = tile.getWidth(), h = tile.getHeight();
        boolean[] mask = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = tile.getRGB(x, y);
                int max = Math.max((c >> 16) & 0xFF, Math.max((c >> 8) & 0xFF, c & 0xFF));
                mask[y * w + x] = max / 255.0 > ART_VALUE;
            }
        }
        return dilate(mask, w, h, (int) (w * 0.04));
    }

    /** Square dilation via two separable passes. */
    static boolean[] dilate(boolean[] mask, int w, int h, int r) {
        boolean[] tmp = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean on = false;
                for (int k = -r; k <= r && !on; k++) {
                    int xx = x + k;
                    if (xx >= 0 && xx < w && mask[y * w + xx]) on = true;
                }
                tmp[y * w + x] = on;
            }
        }
        boolean[] out = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean on = false;
                for (int k = -r; k <= r && !on; k++) {
                    int yy = y + k;
                    if (yy >= 0 && yy < h && tmp[yy * w + x]) on = true;
                }
                out[y * w + x] = on;
            }
        }
        return out;
    }

    /**
     * Bin the unmasked pixels into a coarse grid, take a low per-channel percentile in each cell,
     * fill cells that had too few samples from their neighbours, then interpolate back to full
     * size. Inpainting at this resolution cannot reintroduce any artwork detail.
     *
     * A percentile rather than a mean matters: the artwork throws wide, dim glows that sit below
     * the brightness cutoff and would otherwise pull whole cells toward the glow colour, printing
     * a ghost of the artwork into the backdrop. A low percentile ignores them.
     */
    static BufferedImage backdropModel(BufferedImage tile, boolean[] artMask) {
        int w = tile.getWidth(), h = tile.getHeight();
        int g = MODEL_GRID;
        int[][] hist = new int[g * g * 3][256];
        double[] n = new double[g * g];
        // The rounded fringe is page background, not backdrop, so keep it out of the statistics.
        int fringe = (int) (w * 0.05);

        for (int y = fringe; y < h - fringe; y++) {
            int cy = Math.min(g - 1, y * g / h);
            for (int x = fringe; x < w - fringe; x++) {
                if (artMask[y * w + x]) continue;
                int c = tile.getRGB(x, y);
                int i = cy * g + Math.min(g - 1, x * g / w);
                hist[i * 3][(c >> 16) & 0xFF]++;
                hist[i * 3 + 1][(c >> 8) & 0xFF]++;
                hist[i * 3 + 2][c & 0xFF]++;
                n[i]++;
            }
        }
        double[] r = new double[g * g], gr = new double[g * g], b = new double[g * g];
        for (int i = 0; i < g * g; i++) {
            if (n[i] <= 0) continue;
            r[i] = percentile(hist[i * 3], n[i], 0.35);
            gr[i] = percentile(hist[i * 3 + 1], n[i], 0.35);
            b[i] = percentile(hist[i * 3 + 2], n[i], 0.35);
        }
        fillEmptyCells(r, gr, b, n, g, (double) w * h / (g * g));

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            // Cell centres sit at (i + 0.5) / g, so map pixel position into that frame.
            double v = (y + 0.5) / h * g - 0.5;
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w * g - 0.5;
                out.setRGB(x, y, 0xFF000000
                        | (clamp((int) Math.round(sample(r, g, u, v)), 0, 255) << 16)
                        | (clamp((int) Math.round(sample(gr, g, u, v)), 0, 255) << 8)
                        | clamp((int) Math.round(sample(b, g, u, v)), 0, 255));
            }
        }
        return out;
    }

    static double percentile(int[] histogram, double total, double p) {
        double want = total * p;
        double seen = 0;
        for (int v = 0; v < 256; v++) {
            seen += histogram[v];
            if (seen >= want) return v;
        }
        return 255;
    }

    /** Flood any cell with too few backdrop pixels to trust from its neighbours. */
    static void fillEmptyCells(double[] r, double[] g2, double[] b, double[] n, int g, double cellArea) {
        boolean[] known = new boolean[g * g];
        for (int i = 0; i < g * g; i++) {
            // A cell needs a decent sample count to be trusted, not just a few stray pixels.
            known[i] = n[i] > cellArea * 0.10;
            if (!known[i]) r[i] = g2[i] = b[i] = 0;
        }
        for (int pass = 0; pass < g * 2; pass++) {
            boolean[] next = known.clone();
            for (int y = 0; y < g; y++) {
                for (int x = 0; x < g; x++) {
                    int i = y * g + x;
                    if (known[i]) continue;
                    double sr = 0, sg = 0, sb = 0, c = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            int xx = x + dx, yy = y + dy;
                            if (xx < 0 || yy < 0 || xx >= g || yy >= g) continue;
                            int j = yy * g + xx;
                            if (!known[j]) continue;
                            sr += r[j];
                            sg += g2[j];
                            sb += b[j];
                            c++;
                        }
                    }
                    if (c > 0) {
                        r[i] = sr / c;
                        g2[i] = sg / c;
                        b[i] = sb / c;
                        next[i] = true;
                    }
                }
            }
            known = next;
        }
    }

    /** Bilinear read of a grid in cell-centre coordinates, clamped at the edges. */
    static double sample(double[] grid, int g, double u, double v) {
        int x0 = (int) Math.floor(u), y0 = (int) Math.floor(v);
        double fx = u - x0, fy = v - y0;
        double c00 = cell(grid, g, x0, y0), c10 = cell(grid, g, x0 + 1, y0);
        double c01 = cell(grid, g, x0, y0 + 1), c11 = cell(grid, g, x0 + 1, y0 + 1);
        return (c00 * (1 - fx) + c10 * fx) * (1 - fy) + (c01 * (1 - fx) + c11 * fx) * fy;
    }

    static double cell(double[] grid, int g, int x, int y) {
        return grid[clamp(y, 0, g - 1) * g + clamp(x, 0, g - 1)];
    }

    // ---------------------------------------------------------------- keying

    static BufferedImage keyArtwork(BufferedImage tile, BufferedImage model) {
        int w = tile.getWidth(), h = tile.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        // The floor sits above the residual error of the backdrop model, so a slightly imperfect
        // fit stays fully transparent instead of lifting a faint rectangle of backdrop into the
        // foreground layer.
        double lo = 24, hi = 56;
        double cx = (w - 1) / 2.0, cy = (h - 1) / 2.0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double fade = fringeFade(x, y, cx, cy, w);
                if (fade <= 0) continue;
                int c = tile.getRGB(x, y);
                double a = (dist(c, model.getRGB(x, y)) - lo) / (hi - lo);
                a = a < 0 ? 0 : (a > 1 ? 1 : a);
                a = a * a * (3 - 2 * a) * fade; // smoothstep: keeps soft glows soft
                if (a <= 0) return0(out, x, y);
                else out.setRGB(x, y, (((int) Math.round(a * 255)) << 24) | (c & 0xFFFFFF));
            }
        }
        return out;
    }

    static void return0(BufferedImage out, int x, int y) {
        out.setRGB(x, y, 0);
    }

    /**
     * Fades out towards the tile's rounded fringe, where the page background bleeds in. A hard
     * cut here would print a visible straight edge into the foreground layer.
     */
    static double fringeFade(int x, int y, double cx, double cy, int w) {
        double d = Math.max(Math.abs(x - cx), Math.abs(y - cy)) / (w / 2.0);
        if (d <= 0.84) return 1;
        if (d >= 0.92) return 0;
        double t = 1 - (d - 0.84) / 0.08;
        return t * t * (3 - 2 * t);
    }

    /**
     * Bounds come from a hard distance threshold rather than the soft alpha, so that residual
     * model error around the tile edge cannot drag the box out to the full tile.
     */
    static Rectangle findArtBounds(BufferedImage tile, BufferedImage model, boolean debug) {
        int w = tile.getWidth(), h = tile.getHeight();
        int[] rowHits = new int[h], colHits = new int[w];
        double cx = (w - 1) / 2.0, cy = (h - 1) / 2.0, limit = w * 0.43;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (Math.abs(x - cx) > limit || Math.abs(y - cy) > limit) continue;
                if (dist(tile.getRGB(x, y), model.getRGB(x, y)) > 55) {
                    rowHits[y]++;
                    colHits[x]++;
                }
            }
        }
        if (debug) {
            for (int x = 0; x < w; x += w / 32) System.out.printf("  x=%4d (%.2f) n=%4d%n", x, x / (double) w, colHits[x]);
            for (int y = 0; y < h; y += h / 32) System.out.printf("  y=%4d (%.2f) n=%4d%n", y, y / (double) h, rowHits[y]);
        }
        // A real edge of the artwork covers a meaningful run of the scanline, not a few pixels.
        int minY = firstAbove(rowHits, w / 64), maxY = lastAbove(rowHits, w / 64);
        int minX = firstAbove(colHits, h / 64), maxX = lastAbove(colHits, h / 64);
        if (maxX < 0 || maxY < 0) return new Rectangle(0, 0, w, h);

        int pad = (int) (Math.max(maxX - minX, maxY - minY) * 0.04);
        minX = Math.max(0, minX - pad);
        minY = Math.max(0, minY - pad);
        maxX = Math.min(w - 1, maxX + pad);
        maxY = Math.min(h - 1, maxY + pad);
        return new Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }


    // ---------------------------------------------------------------- canvases

    /** Centre the artwork on a transparent adaptive canvas, fitted to the safe span. */
    static BufferedImage fitOnCanvas(BufferedImage art, int canvas) {
        double target = SAFE_SPAN * canvas / ADAPTIVE_DP;
        double scale = target / Math.max(art.getWidth(), art.getHeight());
        int w = Math.max(1, (int) Math.round(art.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(art.getHeight() * scale));
        BufferedImage out = new BufferedImage(canvas, canvas, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(resample(art, w, h), (canvas - w) / 2, (canvas - h) / 2, null);
        g.dispose();
        return out;
    }

    static BufferedImage legacyIcon(BufferedImage tile, int size, boolean round) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setClip(round
                ? new Ellipse2D.Double(0, 0, size, size)
                : new RoundRectangle2D.Double(0, 0, size, size, size * 0.45, size * 0.45));
        g.drawImage(resample(tile, size, size), 0, 0, null);
        g.dispose();
        return out;
    }

    // ---------------------------------------------------------------- helpers

    /** Progressive halving keeps big downscales sharp and free of aliasing. */
    static BufferedImage resample(BufferedImage src, int w, int h) {
        BufferedImage cur = src;
        int cw = src.getWidth(), ch = src.getHeight();
        while (cw / 2 > w && ch / 2 > h) {
            cw = Math.max(w, cw / 2);
            ch = Math.max(h, ch / 2);
            cur = draw(cur, cw, ch);
        }
        return (cw == w && ch == h) ? cur : draw(cur, w, h);
    }

    static BufferedImage draw(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    static BufferedImage toArgb(BufferedImage in) {
        if (in.getType() == BufferedImage.TYPE_INT_ARGB) return in;
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(in, 0, 0, null);
        g.dispose();
        return out;
    }

    static double dist(int a, int b) {
        int dr = ((a >> 16) & 0xFF) - ((b >> 16) & 0xFF);
        int dg = ((a >> 8) & 0xFF) - ((b >> 8) & 0xFF);
        int db = (a & 0xFF) - (b & 0xFF);
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static void write(BufferedImage img, File f) throws IOException {
        File out = f.getCanonicalFile();
        File parent = out.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("mkdir " + parent);
        if (!ImageIO.write(img, "png", out)) throw new IOException("no png writer");
        System.out.println("  wrote " + out.getPath() + "  " + img.getWidth() + "px");
    }
}
