import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The skin of the shark, for SharkBody.java. Run: java tools/SharkTexture.java src/main/resources/assets/ships/textures/entity/shark.png */
public class SharkTexture {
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

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(256, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 256; x++) {
            int c;
            if (y < 64) {
                // From the tail to the snout, from the back to the belly
                double t = y / 63.0, big = cloud(x / 26.0, y / 14.0, 1), belly = Math.clamp((t + (big - 0.5) * 0.16 - 0.56) / 0.07, 0, 1);
                c = mix(mix(0x3B4852, 0x66757F, t * 1.6), 0xD5D8D2, belly);
                c = shade(c, 0.84 + 0.3 * big + 0.08 * (hash(x, y, 5) - 0.5));
                // Gills
                for (int i = 0; i < 5; i++) {
                    double g = 166 + i * 4.4 - 3 * Math.sin((y - 22) / 20.0 * Math.PI);
                    if (y > 22 && y < 42 && Math.abs(x - g) < 0.9) c = 0x20262A;
                }
                // Old wounds
                if (Math.abs(y - 14 - (x - 90) * 0.25) < 0.8 && x > 90 && x < 118 || Math.abs(y - 26 + (x - 196) * 0.5) < 0.8 && x > 196 && x < 214 || Math.abs(y - 19 - (x - 92) * 0.25) < 0.8 && x > 92 && x < 112) c = mix(c, 0xB9A9A2, 0.7);
            } else if (x < 128) {
                double t = (y - 64) / 63.0;
                c = shade(mix(mix(0x3A464F, 0x5C6A73, cloud(x / 16.0, y / 16.0, 9)), 0x262E34, Math.max(0, x / 127.0 - 0.7) * 2), 0.95 + 0.1 * (hash(x, y, 6) - 0.5) - 0.15 * t);
            } else if (x < 192) c = shade(mix(0xB4625C, 0x2A0A0C, (y - 64) / 50.0), 0.8 + 0.4 * cloud(x / 8.0, y / 8.0, 12));
            else if (x < 224 && y < 96) {
                double r = Math.hypot(x - 207.5, y - 79.5) / 16;
                c = Math.hypot(x - 203, y - 74) < 2.5 ? 0xE8EEF0 : r < 0.8 ? 0x07080A : 0x2B3338;
            } else c = shade(0xECE8DA, 0.8 + 0.25 * noise(x / 4.0, y / 6.0, 20));
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
