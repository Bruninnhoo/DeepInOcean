import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The shell of the crabs, see CaranguejoBody. Run: java tools/CaranguejoTexture.java src/main/resources/assets/ships/textures/entity/caranguejo.png */
public class CaranguejoTexture {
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

    static int shell(int x, int y) {
        int c = mix(0x2E1D1B, 0x6B4030, noise(x / 9.0, y / 9.0, 1) * 0.7 + noise(x / 3.0, y / 3.0, 2) * 0.4);
        if (hash(x, y, 3) > 0.92) c = mix(c, 0x14100F, 0.5);
        return noise(x / 5.0, y / 5.0, 4) > 0.8 ? mix(c, 0x7F7A68, 0.55) : c;
    }

    /** Somebody who screams, or did. u: -1 to 1 across; v: 0 the forehead, 1 the chin. */
    static int face(int c, double u, double v) {
        double k = Math.abs(u), socket = Math.hypot((k - 0.27) / 0.16, (v - 0.4 - 0.12 * (0.27 - k)) / 0.085), mouth = Math.hypot(u / 0.2, (v - 0.77) / 0.1);
        // The cheeks stand out, pale
        c = mix(c, 0x9A7A62, 0.75 * Math.clamp(1.15 - Math.hypot(u / 0.62, (v - 0.52) / 0.5), 0, 0.6) / 0.6);
        c = mix(c, 0x3A201C, Math.clamp(1.5 - socket, 0, 1) * 1.4);
        c = mix(c, 0x080506, Math.clamp(1.05 - socket, 0, 1) * 6);
        c = mix(c, 0x3A201C, Math.clamp(1.45 - mouth, 0, 1) * 1.5);
        c = mix(c, 0x0A0506, Math.clamp(1 - mouth, 0, 1) * 6);
        // Furrows from the nose past the mouth, and across the forehead
        if (Math.abs(k - 0.15 - (v - 0.5) * 0.75) < 0.022 && v > 0.52 && v < 0.82) c = mix(c, 0x1E1210, 0.8);
        if (Math.abs(v - 0.2 - 0.05 * Math.cos(u * 5)) < 0.014 && k < 0.36 || Math.abs(v - 0.27 - 0.05 * Math.cos(u * 5)) < 0.014 && k < 0.3) c = mix(c, 0x241513, 0.7);
        return c;
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int i = x % 64, j = y % 64, c;
            if (y < 64) c = x < 64 ? face(shell(x, y), (i - 31.5) / 32, j / 63.0) : shell(x, y);
            else if (x < 64) {
                c = mix(0x6E6450, 0x97896C, noise(i / 7.0, j / 7.0, 7));
                if (j % 9 == 0) c = mix(c, 0x2C2419, 0.7);
                if (j > 54) c = 0x0B0A0C;   // the eyes
            } else {
                // Along a limb, black at the end
                double t = j / 63.0;
                c = mix(shell(x, y), 0x8A5A40, 0.35 * (1 - t));
                c = mix(c, 0x151113, (t - 0.72) * 5);
                if (hash(i / 2, j / 2, 9) > 0.93 && t < 0.7) c = mix(c, 0x8D8468, 0.6);
            }
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
