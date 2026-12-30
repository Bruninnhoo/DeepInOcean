import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The eye in the sea, see OlhoBody. Run: java tools/OlhoTexture.java src/main/resources/assets/ships/textures/entity/olho.png */
public class OlhoTexture {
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
        return noise(x, y, seed) * 0.55 + noise(x * 2, y * 2, seed + 1) * 0.3 + noise(x * 4, y * 4, seed + 2) * 0.15;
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

    /** How near a line that wanders is, 1 on it. */
    static double vein(double x, double y, int seed) {
        return Math.max(0, 1 - Math.abs(noise(x, y, seed) - 0.5) * 22);
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
            int c;
            if (x < 128 && y < 128) {
                // Straight from ahead: how far from the middle, in radians, and which way
                double dx = (x - 63.5) / 63.5, dy = (y - 63.5) / 63.5, t = Math.hypot(dx, dy) * 1.75 / 0.98, a = Math.atan2(dy, dx);
                // A slit, torn at its edges, as that of the huge one
                double px = dx * 1.75 / 0.98, py = dy * 1.75 / 0.98, pupil = Math.pow(Math.abs(px) / (0.075 + 0.03 * noise(py * 14 + 30, 2, 7)), 2) + Math.pow(Math.abs(py) / 0.47, 4);
                double rays = noise(a * 14 + 60, t * 5, 3) * 0.6 + noise(a * 31 + 130, t * 9, 4) * 0.4;
                if (t < 0.58) {
                    c = mix(0xC98A2A, 0x5E2E10, t / 0.58 + (rays - 0.5) * 0.7);
                    c = mix(c, 0xE0B45A, Math.clamp(1.7 - pupil * 0.8, 0, 1) * 0.6);
                    c = shade(c, 0.5 + 0.85 * rays);
                    c = mix(c, 0x1C0D06, Math.clamp((t - 0.5) / 0.08, 0, 1) * 0.9);
                    c = mix(c, 0x020103, Math.clamp((1.12 - pupil) * 5, 0, 1));
                } else {
                    c = mix(0x5E5546, 0x2B2622, cloud(x / 16.0, y / 16.0, 9));
                    // Veins that run in from the rim
                    double red = Math.max(vein(a * 5 + 40, t * 2.2 + 3, 21), vein(a * 9 + 70, t * 3 + 9, 22) * 0.8);
                    c = mix(c, 0x6A1712, red * Math.clamp((t - 0.62) * 1.7, 0, 1));
                    c = mix(c, 0x2E100E, Math.clamp((t - 0.95) / 0.7, 0, 1) * 0.75);
                    c = mix(c, 0x2A130C, Math.clamp((0.68 - t) / 0.1, 0, 1) * 0.8);
                }
            } else if (x >= 128) {
                double u = (x - 128) / 127.0, t = y / 255.0;
                c = mix(0x10181B, 0x34433F, cloud(x / 14.0, y / 10.0, 5) * 1.4 - 0.2);
                c = mix(c, 0x241F2A, Math.max(0, cloud(x / 20.0, y / 20.0, 11) - 0.45) * 2);
                // Folds along the edge, deep ones
                double fold = Math.sin(y * 0.52 + 3 * hash(x / 9, 0, 13));
                c = shade(c, 0.78 + 0.3 * fold);
                c = mix(c, 0x141B1B, vein(x / 11.0, y / 8.0, 17) * 0.7);
                c = mix(c, 0x3E1C1C, Math.clamp(1 - Math.abs(t - 0.2) / 0.16, 0, 1) * 0.55);
                // Barnacles
                double b = noise(x / 3.2, y / 3.2, 23);
                if (b > 0.8 && t > 0.3) c = mix(c, 0x6F6C5C, (b - 0.8) * 4);
                c = shade(c, 0.9 + 0.2 * hash(x, y, 5));
            } else if (x < 64) {
                double t = (y - 128) / 127.0;
                c = mix(mix(0x2A2B27, 0x4C493D, noise(x / 8.0, y / 9.0, 31)), 0xB0A585, t * 1.2);
                c = shade(c, 0.85 + 0.25 * hash(x / 3, y / 14, 8));
            } else c = shade(mix(0x5A201C, 0x1E0A0B, (y - 128) / 127.0), 0.75 + 0.5 * cloud(x / 7.0, y / 7.0, 41));
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
