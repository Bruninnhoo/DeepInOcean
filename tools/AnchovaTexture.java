import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The skin and the clothes of Seu Anchova, for AnchovaBody.java. Run: java tools/AnchovaTexture.java src/main/resources/assets/ships/textures/entity/anchova.png */
public class AnchovaTexture {
    static final int W = 512, H = 512;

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

    static final int BACK = 0x24393F, SIDE = 0x4C6663, BELLY = 0x9C9276, NAVY = 0x1E2530, CREAM = 0x8F8874, OIL = 0x85642A;

    /** Every picture is painted in squares as big as the pixels of a block, about 20 to a block: so many across and down. */
    static final int ROUND = 64, SHIRT_ROWS = 26, FACE_ROWS = 24, EYE = 8, SWATCH_W = 5, SWATCH_H = 12;

    /** A bit lighter or darker, every pixel for itself; every other row has the edge of a scale. */
    static double scales(int x, int y) {
        return ((x + y % 2 * 2) % 4 == 0 ? 0.86 : 1) * (0.95 + 0.1 * hash(x, y, 77));
    }

    static final String[] FISH = {"..xxxx..x", ".xoxxxxx.", "..xxxx..x"};

    static int shirt(int x, int y) {
        // a: around him, 0 is in front; high: over the ground
        double a = Math.abs((x + 0.5) / ROUND - 0.5) * 2 * Math.PI, high = 1.45 - (y + 0.5) / SHIRT_ROWS * 1.25;
        int c = shade(y % 3 == 0 ? CREAM : NAVY, 0.94 + 0.12 * hash(x, y, 3));
        double edge = high > 0.98 ? 0.62 + (1.14 - high) * 1.2 : 1.35;
        boolean apron = a < edge && high < 1.14, strap = high >= 1.14 && Math.abs(a - 0.6 - (high - 1.14) * 0.6) < 0.07 || high > 0.9 && high < 0.95;
        if (apron || strap) {
            c = shade(OIL, 0.92 + 0.13 * hash(x, y, 5));
            if (apron && (a > edge - 0.1 || high > 1.09)) c = shade(OIL, 0.7);
            // Stains of a life with fish
            else if (noise(x / 2.5, y / 2.5, 8) > 0.74) c = shade(OIL, 0.62);
        }
        // A pocket, and a fish sewn on it
        int px = x - 27, py = y - 15;
        if (px >= 0 && px < 11 && py >= 0 && py < 5) {
            char b = px > 0 && px < 10 && py > 0 && py < 4 ? FISH[py - 1].charAt(px - 1) : '#';
            c = b == 'x' ? 0xA89F85 : b == 'o' ? 0x3A2C18 : shade(OIL, b == '#' ? 0.6 : 0.84);
        }
        return c;
    }

    static int face(int x, int y) {
        double a = ((x + 0.5) / ROUND - 0.5) * 2 * Math.PI, t = (0.5 - (y + 0.5) / FACE_ROWS) * Math.PI, k = Math.abs(a), ragged = (hash(x, y, 11) - 0.5) * 0.16;
        // Three colors with a ragged edge between them, not one that fades into the next
        double high = t + ragged - 0.08 * Math.cos(k);
        int c = high > 0.5 ? BACK : high > 0.3 ? mix(SIDE, BACK, 0.55) : high > 0.02 ? SIDE : high > -0.1 ? mix(BELLY, SIDE, 0.5) : BELLY;
        c = shade(c, scales(x, y));
        // Freckles
        if (t > 0.2 && hash(x / 2, y, 21) > 0.9) c = mix(c, 0x142227, 0.45);
        // An old scar
        if (Math.abs(t - 0.05 - 0.5 * (a - 0.9)) < 0.07 && a > 0.95 && a < 1.4) c = mix(c, 0xA79A84, 0.5);
        // Gills
        for (int i = 0; i < 2; i++) if (Math.abs(k - 2.0 - i * 0.2) < 0.05 && t < 0.3 && t > -0.5) c = shade(c, 0.6);
        return c;
    }

    /** Dark rim, amber, a pupil and one light in it. The lid hides the two rows on top. */
    static final String[] LOOK = {
        "oooooooo",
        "oaaaaaao",
        "oaappaao",
        "oappwpao",
        "oappppao",
        "oaappaao",
        "obbbbbbo",
        "oooooooo"};

    static int iris(int x, int y) {
        return switch (LOOK[y].charAt(x)) {
            case 'a' -> shade(0xC7963C, 0.96 + 0.08 * hash(x, y, 41));
            case 'b' -> 0x94642A;
            case 'p' -> 0x12161A;
            case 'w' -> 0xD9D2BC;
            default -> 0x1B2A2E;
        };
    }

    static int swatch(int i, int x, int y) {
        double g = 0.94 + 0.12 * hash(x, y, 30 + i), v = (y + 0.5) / SWATCH_H;
        return switch (i) {
            case 0 -> shade(v < 0.35 ? BACK : mix(BACK, SIDE, 0.6), scales(x, y));
            case 1 -> shade(y % 4 == 1 ? CREAM : NAVY, g);
            case 2 -> shade(0x8F8B7E, g * (x % 2 == 0 ? 0.92 : 1));
            case 3 -> shade(0x4E3F3C, g);
            case 4 -> shade(mix(0x5E2828, 0x1E0B0D, v * 1.6), g);
            case 5 -> shade(mix(0x8E8260, 0xC2B790, v), g);
            case 6 -> shade(OIL, y == 6 || y == SWATCH_H - 1 ? 0.65 : g);
            case 7 -> v < 0.12 ? shade(0x7E7458, g) : shade(0x26332A, g);
            case 8 -> y == 0 || y == SWATCH_H - 1 ? 0xD8A850 : 0xF2E6A8;
            default -> shade(mix(0x5E4334, 0x8A6E48, v), g * (x % 2 == 0 ? 0.84 : 1));
        };
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double u = (x + 0.5) / W, v = (y + 0.5) / H, s = (u - 0.2) / 0.08, low = (v - 0.8) / 0.2;
            int c = v < 0.4 ? shirt((int) (u * ROUND), (int) (v / 0.4 * SHIRT_ROWS)) : v < 0.8 ? face((int) (u * ROUND), (int) ((v - 0.4) / 0.4 * FACE_ROWS))
                : u < 0.2 ? iris((int) (u / 0.2 * EYE), (int) (low * EYE)) : swatch(Math.min(9, (int) s), (int) (s % 1 * SWATCH_W), (int) (low * SWATCH_H));
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
