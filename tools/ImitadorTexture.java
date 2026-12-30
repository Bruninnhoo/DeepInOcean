import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** What is behind the door that is none, see ImitadorBody. Run: java tools/ImitadorTexture.java src/main/resources/assets/ships/textures/entity/imitador.png */
public class ImitadorTexture {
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

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int c;
            // Veins run where two noises meet
            double vein = Math.abs(noise(x / 11.0, y / 11.0, 5) - 0.5);
            if (y < 64 && x < 64) {
                c = mix(0x4A1B1C, 0x8A4038, noise(x / 8.0, y / 5.0, 1) * 0.8 + noise(x / 2.5, y / 2.5, 2) * 0.3);
                if (vein < 0.035) c = mix(c, 0x2A1024, 0.8);
                if (hash(x, y, 3) > 0.95) c = mix(c, 0xC08A78, 0.6);   // wet
            } else if (y < 64) {
                double t = y / 63.0;
                c = mix(mix(0x5A2020, 0x33100F, noise(x / 6.0, y / 4.0, 1)), 0x050203, t * 1.25);
            } else if (x < 32) {
                double t = (y - 64) / 63.0;
                c = mix(0x6B5232, 0xC9BC98, t * 1.3 - 0.1 + 0.3 * noise(x / 3.0, y / 6.0, 8));
                if (t < 0.12) c = 0x4A1B1C;
            } else {
                c = mix(0x5C2430, 0x9A5058, noise(x / 5.0, y / 5.0, 6));
                if ((x + y) % 7 == 0 && hash(x / 2, y / 2, 4) > 0.4) c = mix(c, 0xB98A84, 0.5);
                if (vein < 0.03) c = mix(c, 0x3A1426, 0.7);
            }
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
