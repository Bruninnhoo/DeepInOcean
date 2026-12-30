import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The rocks of the fog, see PedraBody. It repeats sideways. Run: java tools/PedraTexture.java src/main/resources/assets/ships/textures/entity/pedra.png */
public class PedraTexture {
    static final int W = 128, H = 256;

    static double hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Noise with so many cells across the picture, which meets itself at the sides. */
    static double noise(double x, double y, int cells, double tall, int seed) {
        double s = x * cells / W, t = y * tall / H;
        int i = (int) Math.floor(s), j = (int) Math.floor(t);
        double u = s - i, v = t - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        int a = Math.floorMod(i, cells), b = Math.floorMod(i + 1, cells);
        return (hash(a, j, seed) * (1 - u) + hash(b, j, seed) * u) * (1 - v) + (hash(a, j + 1, seed) * (1 - u) + hash(b, j + 1, seed) * u) * v;
    }

    static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
        int c = 0;
        for (int s = 0; s <= 16; s += 8) c |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return c;
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double big = noise(x, y, 5, 9, 1), mid = noise(x, y, 14, 30, 2), fine = noise(x, y, 48, 96, 3);
            // Layers, broken off in steps; no soft shades
            // It splits along slanting lines, some of them long, and steps back where it did
            double lies = y + 0.42 * x * (hash(0, y / 64, 14) > 0.5 ? 1 : -1) + 5 * mid;
            int layer = Math.floorDiv((int) lies, 13);
            int c = mix(0x24272A, 0x5B5D59, Math.floor((big * 0.5 + hash(layer, 1, 15) * 0.25 + fine * 0.4) * 7) / 7);
            int under = Math.floorMod((int) lies, 13);
            boolean split = noise(x, y, 6, 14, 5) > 0.56;
            if (under == 0 && split) c = mix(c, 0x0E0F11, 0.8);
            if (under == 1 && split) c = mix(c, 0x7C7D75, 0.35);
            if (hash(x, y, 6) > 0.94) c = mix(c, 0x15171A, 0.45);
            double wet = (y / (double) H - 0.6 + 0.12 * (noise(x, y, 8, 12, 8) - 0.5)) * 9;
            c = mix(c, 0x15191A, wet * 0.8);
            if (wet > 0.3) c = mix(c, 0x26381F, (noise(x, y, 18, 10, 9) - 0.45) * 3);
            // Barnacles, in patches
            double patch = noise(x, y, 9, 20, 11) - 0.5 - Math.abs(wet - 1) * 0.12;
            if (patch > 0 && hash(x / 2, y / 2, 10) > 0.93 - patch) c = mix(c, hash(x, y, 12) > 0.4 ? 0x7A776B : 0x4A483F, 0.75);
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
