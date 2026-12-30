import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** The skin of the drowned man, once he shows it. Run: java tools/MonsterTexture.java src/main/resources/assets/ships/textures/entity/afogado.png */
public class MonsterTexture {
    static final BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
    static final Random rnd = new Random(7);

    static int shade(int c, double f) {
        int r = (int) Math.clamp((c >> 16 & 255) * f, 0, 255), g = (int) Math.clamp((c >> 8 & 255) * f, 0, 255), b = (int) Math.clamp((c & 255) * f, 0, 255);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    static void rect(int x0, int y0, int w, int h, int c, double rough) {
        for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) img.setRGB(x, y, shade(c, 1 + (rnd.nextDouble() - 0.5) * rough));
    }

    /** All six sides of a box of the figure, one colour per height: from there down. */
    static void box(int u, int v, int w, int h, int d, int[][] bands) {
        rect(u + d, v, w * 2, d, bands[0][1], 0.2);
        rect(u + d + w, v, w, d, bands[bands.length - 1][1], 0.2);
        for (int[] b : bands) rect(u, v + d + b[0], 2 * (w + d), h - b[0], b[1], 0.28);
    }

    /** Weed that hangs down over what is there. */
    static void weed(int x0, int w, int y0, int longest) {
        for (int x = x0; x < x0 + w; x++) if (rnd.nextInt(3) == 0) for (int y = y0, l = 1 + rnd.nextInt(longest); l > 0; y++, l--) img.setRGB(x, y, shade(0x24361F, 0.8 + rnd.nextDouble() * 0.5));
    }

    public static void main(String[] args) throws Exception {
        int skin = 0x7C9184, shirt = 0x3B4744, trousers = 0x272D30, boots = 0x15181A;
        box(0, 0, 8, 8, 8, new int[][] {{0, 0x1C2620}, {3, skin}});
        box(16, 16, 8, 12, 4, new int[][] {{0, shirt}, {11, trousers}});
        int[][] arm = {{0, shirt}, {7, skin}}, leg = {{0, trousers}, {9, boots}};
        box(40, 16, 4, 12, 4, arm);
        box(32, 48, 4, 12, 4, arm);
        box(0, 16, 4, 12, 4, leg);
        box(16, 48, 4, 12, 4, leg);
        // Hair stuck to the head, all the way down behind
        rect(24, 8, 8, 7, 0x1C2620, 0.3);
        weed(0, 32, 11, 4);
        // The face: hollow eyes, and a mouth that hangs open
        for (int x : new int[] {9, 13}) {
            rect(x, 11, 2, 2, 0x10140F, 0.1);
            rect(x, 13, 2, 1, 0x4C5C52, 0.1);
        }
        rect(11, 13, 2, 1, 0x64786C, 0.1);
        rect(10, 14, 4, 2, 0x0C0E0C, 0.1);
        img.setRGB(10, 14, shade(0xA9AC94, 1));
        img.setRGB(13, 14, shade(0xA9AC94, 1));
        // Torn shirt with ribs, and weed on the shoulders
        rect(21, 23, 3, 5, skin, 0.25);
        rect(21, 24, 3, 1, 0x4C5C52, 0.1);
        rect(21, 26, 3, 1, 0x4C5C52, 0.1);
        weed(16, 24, 20, 7);
        weed(40, 16, 20, 5);
        weed(32, 16, 52, 5);
        ImageIO.write(img, "png", new File(args[0]));
    }
}
