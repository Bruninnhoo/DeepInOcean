import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The skin of the thing in the hold, for CoisaBody.java. Run: java tools/CoisaTexture.java src/main/resources/assets/ships/textures/entity/coisa.png */
public class CoisaTexture {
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
        BufferedImage img = new BufferedImage(256, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 256; x++) {
            int c;
            if (y < 64 && x < 192) {
                // From the pelvis to the neck, from the back to the belly
                double big = cloud(x / 18.0, y / 12.0, 1);
                c = mix(0x8E9489, 0xC9C4B2, big * 1.3 - 0.1);
                c = mix(c, 0x55606A, Math.max(0, cloud(x / 24.0, y / 16.0, 31) - 0.5) * 2.2);
                c = mix(c, 0x4B3D52, vein(x / 15.0, y / 11.0, 7) * 0.5);
                c = mix(c, 0x7A3530, Math.max(0, cloud(x / 9.0, y / 9.0, 14) - 0.68) * 2.6);
                if (x > 78 && x < 156 && y > 10 && y < 58) c = shade(c, 0.8 + 0.24 * Math.sin((x + (y - 34) * 0.12) * 0.75));
                // Raw along the edge where it opens
                if (x > 56 && x < 178) c = mix(c, 0x7B2723, Math.clamp((y - 54) / 9.0, 0, 1) * 0.9);
                c = shade(c, 0.9 + 0.16 * hash(x, y, 5));
            } else if (y < 64) {
                // A face all around, looking out of the middle
                double u = (x - 223.5) / 64 * 2 * Math.PI, w = y / 63.0;
                c = mix(0x9A9D92, 0xD2CCBB, cloud(x / 10.0, y / 9.0, 3) * 1.3 - 0.1);
                c = mix(c, 0x4B3D52, vein(x / 9.0, y / 8.0, 17) * 0.5);
                double e = Math.hypot((Math.abs(u) - 0.47) / 0.3, (w - 0.41) / 0.085);
                c = mix(c, 0x4A3438, Math.clamp(1.9 - e, 0, 1) * 0.75);
                c = mix(c, 0x050405, Math.clamp((1.15 - e) * 3, 0, 1));
                // What ran out of them
                if (w > 0.42 && w < 0.72 && Math.abs(Math.abs(u) - 0.47 + 0.05 * Math.sin(y * 0.6)) < 0.09) c = mix(c, 0x1A1214, 0.6 * (0.72 - w) / 0.3);
                if (Math.abs(Math.abs(u) - 0.07) < 0.05 && Math.abs(w - 0.545) < 0.02) c = 0x140C0D;
                c = mix(c, 0x6B2A28, Math.clamp(1 - Math.abs(w - 0.72) / 0.05, 0, 1) * (Math.abs(u) < 1 ? 0.8 : 0));
                // Shorn or fallen out
                if (Math.abs(u) > 0.9 && w < 0.38 + 0.3 * noise(x / 3.0, y / 5.0, 41)) c = mix(c, 0x1B1A1B, 0.55 + 0.35 * hash(x, y / 3, 8));
                c = shade(c, 0.92 + 0.14 * hash(x, y, 5));
            } else if (x < 128) {
                double t = (y - 64) / 63.0;
                c = mix(0xB9B6A5, 0x47444A, Math.max(0, t - 0.72) * 3.2);
                c = mix(c, 0x58626B, Math.max(0, cloud(x / 26.0, y / 12.0, 33) - 0.5) * 2);
                c = mix(c, 0x4B3D52, vein(x / 20.0, y / 16.0, 9) * 0.5);
                c = mix(c, 0x7A3530, Math.max(0, cloud(x / 12.0, y / 7.0, 15) - 0.7) * 2.6);
                c = shade(c, (0.8 + 0.32 * cloud(x / 12.0, y / 8.0, 11)) * (Math.abs(t - 0.45) < 0.035 ? 1.12 : 1) * (0.92 + 0.14 * hash(x, y, 6)));
            } else if (x < 192) c = shade(mix(0x8C2A27, 0x0C0304, (y - 64) / 52.0), 0.7 + 0.6 * cloud(x / 6.0, y / 6.0, 12));
            else if (x < 208) c = shade(mix(0x6E6A58, 0x1E1B1A, (y - 64) / 50.0), 0.85 + 0.3 * noise(x / 3.0, y / 6.0, 21));
            else if (x < 224) c = shade(0x16171A, 0.6 + 0.9 * noise(x / 1.4, y / 14.0, 22));
            else c = shade(mix(0x8A6A48, 0xD9CFAE, (y - 64) / 26.0), 0.78 + 0.28 * noise(x / 4.0, y / 6.0, 20));
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
