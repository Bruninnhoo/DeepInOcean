import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Water thrown up, see SheetBody: eight pictures, two beside each other, each torn at the top and whole at the bottom, with the pattern running up. Run: java tools/SheetTexture.java src/main/resources/assets/ships/textures/entity/lamina.png */
public class SheetTexture {
    static final int W = 128, H = 64, PERIOD = 64;

    static double hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Repeats after so many cells downwards. */
    static double noise(double x, double y, int cells, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        double u = x - i, v = y - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        int a = Math.floorMod(j, cells), b = Math.floorMod(j + 1, cells);
        return (hash(i, a, seed) * (1 - u) + hash(i + 1, a, seed) * u) * (1 - v) + (hash(i, b, seed) * (1 - u) + hash(i + 1, b, seed) * u) * v;
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(W * 2, H * 4, BufferedImage.TYPE_INT_ARGB);
        for (int f = 0; f < 8; f++) for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double up = y + f * PERIOD / 8.0, v = y / (H - 1.0);   // v: 0 at the torn end
            double n = 0.4 * noise(x / 6.0, up / 8, PERIOD / 8, 1) + 0.35 * noise(x / 2.5, up / 4, PERIOD / 4, 2) + 0.25 * noise(x / 1.1, up / 2, PERIOD / 2, 3);
            n = Math.clamp(0.5 + (n - 0.5) * 1.7, 0, 1);
            double hole = 0.95 * Math.pow(1 - v, 0.9) - 0.03;
            if (n < hole) continue;
            // White where it is about to tear, and in streaks; the color of the sea where it is thick
            double white = (n - 0.5) * 1.3 + 0.75 - 0.6 * v * v + (n < hole + 0.1 ? 0.3 : 0);
            int c = white > 0.55 ? 0xF1F9FF : white > 0.3 ? 0xDCECF9 : white > 0.08 ? 0xB4D2EE : 0x7FABDF;
            img.setRGB(f % 2 * W + x, f / 2 * H + y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
