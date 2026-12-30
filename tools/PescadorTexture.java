import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The one who fishes from below, see PescadorBody. Run: java tools/PescadorTexture.java src/main/resources/assets/ships/textures/entity/pescador.png */
public class PescadorTexture {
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
            if (y < 64 && x < 64) {   // rotten boards, green with weed
                c = mix(0x33291F, 0x5D4B36, noise(x / 9.0, y / 1.7, 1));
                if (y % 11 == 0) c = 0x17130F;
                if (noise(x / 6.0, y / 6.0, 2) > 0.66) c = mix(c, 0x35452E, 0.75);
                if (hash(x / 2, y / 2, 3) > 0.965) c = 0x9A9582;   // barnacles
            } else if (y < 64) {   // oilskin that was yellow once
                c = mix(0x4E4522, 0x8A7A34, noise(x / 7.0, y / 11.0, 4));
                if (noise(x / 5.0, y / 9.0, 5) > 0.62) c = mix(c, 0x2F3A2A, 0.7);
                if (Math.abs(noise(x / 4.0, y / 13.0, 6) - 0.5) < 0.03) c = mix(c, 0x231F12, 0.7);
                if (y > 52 && hash(x / 2, 0, 7) > 0.5) c = mix(c, 0x1E2418, (y - 52) / 14.0);
            } else if (x < 32) {   // the face: eyes sunk in, a mouth sewn shut
                double u = Math.abs(x - 15.5) / 16, v = (y - 64) / 63.0;
                c = mix(0x8D9488, 0xB4B8A6, noise(x / 4.0, y / 5.0, 8));
                if (Math.hypot((u - 0.42) / 0.3, (v - 0.27) / 0.11) < 1) c = 0x14160F;
                if (v > 0.6 && v < 0.63 && u < 0.5) c = 0x3A1F1C;
                if (v > 0.565 && v < 0.67 && u < 0.5 && x % 4 == 1) c = 0x241A16;
                if (v > 0.33) c = mix(c, 0x4B5548, (u - 0.35) * 0.9);
                if (Math.abs(noise(x / 3.0, y / 7.0, 9) - 0.5) < 0.025) c = mix(c, 0x4A5A5C, 0.6);
            } else if (x < 64) c = mix(0x7C8578, 0xA7AC99, noise(x / 3.0, y / 8.0, 10) - 0.45 * Math.max(0, (y - 108) / 20.0));
            else if (x < 96) c = mix(0x0B0C0A, 0x22241E, noise(x / 3.0, y / 3.0, 11));
            else c = y < 104 ? mix(0xC9E07A, 0xF2FFC0, noise(x / 4.0, y / 4.0, 12)) : 0xDDF0B8;
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
