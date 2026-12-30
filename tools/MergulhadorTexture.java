import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The diver, see MergulhadorBody. Run: java tools/MergulhadorTexture.java src/main/resources/assets/ships/textures/entity/mergulhador.png */
public class MergulhadorTexture {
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
            if (y < 64 && x < 64) {   // canvas: grey, green at the seams, patched
                c = mix(0x4A4A3C, 0x86826A, noise(x / 8.0, y / 9.0, 1));
                if (noise(x / 5.0, y / 8.0, 2) > 0.62) c = mix(c, 0x2E3A2A, 0.7);
                if (x % 21 == 3) c = mix(c, 0x1D1C15, 0.75);
                if (x % 21 == 5 && y % 4 < 2) c = 0xA09A7C;
                if (x > 34 && x < 50 && y > 16 && y < 30) c = mix(0x5E4B36, 0x7A6548, noise(x / 3.0, y / 3.0, 3));
                if (y > 50) c = mix(c, 0x20261A, (y - 50) / 18.0);
                if (Math.abs(noise(x / 9.0, y / 3.0, 4) - 0.5) < 0.03) c = mix(c, 0x26251B, 0.6);
            } else if (y < 64) {   // copper, brown where hands were, green everywhere else
                c = mix(0x5A3A22, 0x9A6A3A, noise(x / 9.0, y / 7.0, 5));
                double green = noise(x / 7.0, y / 6.0, 6);
                if (green > 0.5) c = mix(c, 0x4C7A68, Math.min(0.85, (green - 0.5) * 4));
                if (noise(x / 3.0, y / 3.0, 7) > 0.8) c = mix(c, 0x7FA694, 0.6);
                if (Math.abs(noise(x / 6.0, y / 2.5, 8) - 0.5) < 0.025) c = mix(c, 0x20140C, 0.6);
                if (y == 39 || y == 52) c = mix(c, 0x1A100A, 0.7);
                if ((y == 45 || y == 58) && x % 6 == 1) c = 0xB98F58;   // rivets
                if (hash(x / 2, y / 2, 9) > 0.975) c = 0x9A9582;   // barnacles
            } else if (x < 32) {   // lead
                c = mix(0x2C2E30, 0x54575A, noise(x / 6.0, y / 5.0, 10));
                if (x < 3 || x > 28 || y < 67 || y > 124) c = mix(c, 0x17181A, 0.6);
                if (hash(x / 2, y / 2, 11) > 0.96) c = 0x8E8A7A;
                if (noise(x / 5.0, y / 7.0, 12) > 0.68) c = mix(c, 0x4A3A28, 0.7);
            } else if (x < 64) {   // leather and dark glass; weed at the bottom
                c = y < 98 ? mix(0x0C100F, 0x222420, noise(x / 4.0, y / 4.0, 13)) : mix(0x1B2A1A, 0x3D5230, noise(x / 2.0, y / 6.0, 14));
                if (y < 98 && Math.abs((x - 32) - (y - 74)) < 3) c = mix(c, 0x4B5A55, 0.6);   // a glint
            } else if (x < 96) {   // skin that never dried
                c = mix(0x8B9084, 0xC0C2AE, noise(x / 3.0, y / 7.0, 15));
                if (Math.abs(noise(x / 2.5, y / 6.0, 16) - 0.5) < 0.04) c = mix(c, 0x5E6F72, 0.6);
                if (y > 112) c = mix(c, 0x3A2A28, (y - 112) / 18.0);
                if (y < 76) c = mix(c, 0x7A3A36, (76 - y) / 14.0);
            } else {   // green water, and the face in it: no eyes, a mouth wide open against the glass
                double u = (x - 95.5 - 16) / 16, v = (y - 96) / 32.0;
                c = mix(0x16302A, 0x2F5A4A, noise(x / 5.0, y / 7.0, 17) * (1 - v * 0.5));
                double head = Math.hypot(u / 0.72, (v + 0.02) / 0.82);
                if (head < 1) {
                    c = mix(0xB9C6AE, 0x5E7A68, Math.pow(head, 2.5) * 0.9 + 0.25 * noise(x / 3.0, y / 5.0, 18));
                    double eye = Math.hypot((Math.abs(u) - 0.31) / 0.19, (v + 0.24) / 0.17), mouth = Math.hypot(u / 0.25, (v - 0.33) / 0.27);
                    if (eye < 1.35) c = mix(0x0A1512, c, Math.clamp((eye - 0.8) * 1.6, 0, 1));
                    if (mouth < 1.25) c = mix(0x120A0A, c, Math.clamp((mouth - 0.85) * 2.4, 0, 1));
                    if (mouth < 0.95 && v < 0.17 && x % 3 != 0) c = 0xA9AE92;   // teeth
                    if (Math.abs(u) < 0.05 && v > -0.08 && v < 0.02) c = 0x3A4A40;
                    if (v < -0.5 && noise(x / 1.5, y / 9.0, 19) > 0.5) c = 0x1A211B;   // hair, floating
                }
            }
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
