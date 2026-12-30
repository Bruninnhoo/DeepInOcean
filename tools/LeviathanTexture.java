import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** The skin of the huge thing below the ship, for Leviathan.java. Run: java tools/LeviathanTexture.java src/main/resources/assets/ships/textures/entity/leviathan.png */
public class LeviathanTexture {
    static final int W = 1024, H = 512;
    static final BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    static final Random rnd = new Random(12);

    static double hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
    }

    static double noise(double x, double y, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        double u = x - i, v = y - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return (hash(i, j, seed) * (1 - u) + hash(i + 1, j, seed) * u) * (1 - v) + (hash(i, j + 1, seed) * (1 - u) + hash(i + 1, j + 1, seed) * u) * v;
    }

    static double cloud(double x, double y, int seed) {
        double s = 0, a = 0.5;
        for (int o = 0; o < 5; o++, a /= 2, x *= 2, y *= 2) s += a * noise(x, y, seed + o);
        return s;
    }

    static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
        int c = 0;
        for (int s = 0; s <= 16; s += 8) c |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return c;
    }

    static int shade(int c, double f) {
        int o = 0;
        for (int s = 0; s <= 16; s += 8) o |= (int) Math.clamp((c >> s & 255) * f, 0, 255) << s;
        return o;
    }

    static void set(int x, int y, int c) {
        if (x >= 0 && x < W && y >= 0 && y < H) img.setRGB(x, y, 0xFF000000 | c);
    }

    static int get(int x, int y) {
        return img.getRGB(Math.clamp(x, 0, W - 1), Math.clamp(y, 0, H - 1)) & 0xFFFFFF;
    }

    static double smooth(double a, double b, double x) {
        double t = Math.clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** x: from the tail to the snout; y: from the back to the belly. */
    static void skin() {
        for (int y = 0; y < 256; y++) for (int x = 0; x < W; x++) {
            double t = y / 255.0, big = cloud(x / 90.0, y / 60.0, 1), fine = cloud(x / 14.0, y / 12.0, 9);
            // Dark above, pale below, with a ragged border, so that nothing sees it from anywhere
            double belly = smooth(0.56, 0.86, t + (big - 0.5) * 0.5);
            int c = mix(mix(0x10181B, 0x2B3A3B, smooth(0.05, 0.6, t + (fine - 0.5) * 0.5)), 0x8B8A78, belly * 0.8);
            c = mix(c, 0x3E5047, 0.5 * smooth(0.55, 0.72, cloud(x / 40.0 + 7, y / 30.0, 21)) * (1 - belly));
            // Stripes down its sides
            double stripe = Math.sin(x / 15.0 + 5 * cloud(x / 60.0, y / 40.0, 33));
            c = shade(c, 1 - 0.3 * smooth(0.45, 0.9, stripe) * smooth(0.1, 0.3, t) * (1 - smooth(0.55, 0.75, t)));
            // Wrinkles, along on the belly like a whale's, across everywhere else
            double fold = belly > 0.5 ? Math.sin(y / 2.1 + 1.5 * noise(x / 40.0, y / 9.0, 4)) : Math.sin(x / 3.4 + 7 * noise(x / 26.0, y / 22.0, 5));
            c = shade(c, 0.86 + 0.34 * fine + 0.09 * fold + 0.1 * (hash(x, y, 3) - 0.5));
            set(x, y, c);
        }
        // Gills
        for (int i = 0; i < 6; i++) for (int y = 84; y < 168; y++) {
            double t = (y - 84) / 84.0;
            int x = (int) (512 + 18 + i * 17 - 16 * Math.sin(Math.PI * t)), w = (int) Math.round(4.5 * Math.sin(Math.PI * t));
            for (int k = -w; k <= w; k++) set(x + k, y, k > w - 2 ? 0x5C6A62 : mix(0x050607, 0x4A1512, Math.abs(k) < w / 2 ? 0.55 : 0.1));
        }
        // The lips are worn pale
        for (int x = 660; x < W; x++) for (int y = 112; y < 144; y++) if (hash(x, y, 8) > 0.25) set(x, y, mix(get(x, y), 0x7A7466, 0.55 * (1 - Math.abs(y - 128) / 16.0)));
        // Old wounds
        for (int i = 0; i < 46; i++) {
            double x = rnd.nextInt(W), y = 10 + rnd.nextInt(200), a = rnd.nextGaussian() * 0.6 + (rnd.nextBoolean() ? 0 : 1.3), l = 20 + rnd.nextInt(70);
            int lines = rnd.nextInt(3) == 0 ? 4 : 1;
            for (int n = 0; n < lines; n++) for (double s = 0; s < l; s += 0.5) {
                double w = 1.3 * Math.sin(Math.PI * s / l), px = x + Math.cos(a) * s - Math.sin(a) * n * 7, py = y + Math.sin(a) * s + Math.cos(a) * n * 7 + 3 * Math.sin(s / 14);
                if (py >= 250) continue;
                for (int k = 0; k <= w; k++) set((int) px, (int) py + k, mix(get((int) px, (int) py + k), 0x8D978C, 0.6));
                set((int) px, (int) (py + w + 1), shade(get((int) px, (int) (py + w + 1)), 0.6));
            }
        }
        // Round scars of suckers as big as plates
        for (int i = 0; i < 70; i++) {
            int x = rnd.nextInt(W), y = 20 + rnd.nextInt(190), r = 3 + rnd.nextInt(5);
            for (int dy = -r; dy <= r; dy++) for (int dx = -r; dx <= r; dx++) {
                double d = Math.hypot(dx, dy);
                if (Math.abs(d - r + 1) < 0.8 && y + dy < 250) set(x + dx, y + dy, mix(get(x + dx, y + dy), 0x97A095, 0.5));
                else if (d < r - 1) set(x + dx, y + dy, shade(get(x + dx, y + dy), 0.8));
            }
        }
    }

    /** Down: from the front of the mouth to the depth of the throat. */
    static void mouth() {
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
            double t = y / 255.0, c = cloud(x / 24.0, y / 24.0, 51), ridge = Math.sin(y / 3.6 + 2.5 * Math.sin(x / 40.0) + 3 * c), vein = Math.abs(cloud(x / 30.0, y / 30.0, 61) - 0.5);
            int col = mix(mix(0x8A4A44, 0x5A1A1C, smooth(0, 0.3, t)), 0x0A0406, smooth(0.4, 0.95, t));
            col = shade(col, 0.75 + 0.45 * c + 0.12 * ridge);
            if (vein < 0.018) col = mix(col, 0x2C0812, 0.6);
            set(x, 256 + y, col);
        }
    }

    /** Down: from the leading edge, or the back, to where it is torn. */
    static void fin() {
        for (int x = 0; x < 512; x++) {
            double tear = 0.96 - 0.38 * Math.pow(cloud(x / 26.0, 3, 71), 1.6) - (noise(x / 9.0, 1, 72) > 0.72 ? 0.16 : 0) - 0.05 * hash(x, 0, 73);
            for (int y = 0; y < 256; y++) {
                double t = y / 255.0, ray = Math.abs((x / 21.0 + 0.4 * t) % 1 - 0.5) * 2, c = cloud(x / 20.0, y / 34.0, 74);
                double hole = cloud(x / 17.0, y / 22.0, 75);
                if (t > tear || hole > 0.7 && t > 0.4) continue;
                int col = mix(0x1A2628, 0x3E4B47, smooth(0.2, 0.9, t + (c - 0.5) * 0.6));
                col = mix(col, 0x5B3A38, 0.35 * smooth(0.5, 1, t));
                col = shade(col, (ray > 0.86 ? 1.45 : 0.8 + 0.35 * c) * (t > tear - 0.03 ? 0.6 : 1));
                set(256 + x, 256 + y, col);
            }
        }
    }

    static void small() {
        // Eye: pale rim, yellow with threads, and a slit
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            double dx = x - 63.5, dy = y - 63.5, r = Math.hypot(dx, dy) / 58, a = Math.atan2(dy, dx);
            double slit = Math.abs(dx) / (10 * Math.sqrt(Math.max(0.001, 1 - Math.pow(dy / 46, 2))));
            double threads = noise(a * 9 + 40, r * 3, 81) * 0.7 + noise(a * 23 + 80, r * 5, 82) * 0.3;
            int c = mix(0xF3E27C, 0xB0641A, smooth(0.25, 0.85, r + (threads - 0.5) * 0.6));
            c = shade(c, 0.75 + 0.5 * threads);
            if (Math.abs(dy) < 46 && slit < 1) c = 0x050403;
            else if (Math.abs(dy) < 48 && slit < 1.35) c = shade(c, 0.45);
            if (r > 0.86) c = mix(c, 0x1A0E08, smooth(0.86, 0.97, r));
            if (Math.hypot(dx + 17, dy + 20) < 6) c = 0xFFFBE6;
            set(768 + x, 256 + y, c);
        }
        for (int y = 0; y < 128; y++) for (int x = 0; x < 64; x++) {
            double t = y / 127.0, c = cloud(x / 9.0, y / 22.0, 91);
            set(896 + x, 256 + y, shade(mix(mix(0x5E4B33, 0xB9AE8C, smooth(0.05, 0.45, t)), 0xE4E0CC, smooth(0.5, 1, t)), 0.8 + 0.4 * c - (Math.sin(x / 4.0) > 0.8 ? 0.12 : 0)));
        }
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            double r = Math.hypot(x - 31.5, y - 31.5) / 32;
            if (r < 1) set(960 + x, 256 + y, mix(mix(0xD8FFF4, 0x37D6C2, smooth(0, 0.55, r)), 0x0B3A3C, smooth(0.55, 1, r)));
            double c = cloud(x / 10.0, y / 10.0, 95);
            set(960 + x, 320 + y, y < 12 ? 0x1C1A18 : shade(mix(0xA8A390, 0x5E6458, y / 64.0), 0.65 + 0.6 * c - (x % 11 < 2 ? 0.25 : 0)));
        }
    }

    public static void main(String[] args) throws Exception {
        skin();
        mouth();
        fin();
        small();
        ImageIO.write(img, "png", new File(args[0]));
    }
}
