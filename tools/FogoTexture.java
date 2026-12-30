import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Fire, see FogoBody: tips up. Run: java tools/FogoTexture.java src/main/resources/assets/ships/textures/entity/fogo.png */
public class FogoTexture {
    static double hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
    }

    static double noise(double x, double y, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        double u = x - i, v = y - j;
        return (hash(i, j, seed) * (1 - u) + hash(i + 1, j, seed) * u) * (1 - v) + (hash(i, j + 1, seed) * (1 - u) + hash(i + 1, j + 1, seed) * u) * v;
    }

    public static void main(String[] args) throws Exception {
        // Flat bands with ragged borders, from the tip down
        int[] outer = {0x6B1408, 0x9E2409, 0xCF4210, 0xEE6D18, 0xF99B2C, 0xE2661A}, heart = {0xF6A034, 0xFCC450, 0xFFE38A, 0xFFF4C4};
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int c;
            if (x < 32) c = outer[(int) Math.clamp(y / 64.0 * 6 + (noise(x / 3.0, y / 9.0, 1) - 0.5) * 1.7, 0, 5)];
            else if (y < 32) c = heart[(int) Math.clamp(y / 32.0 * 4 + (noise(x / 3.0, y / 6.0, 2) - 0.5) * 1.3, 0, 3)];
            else {
                double far = Math.hypot(x - 47.5, y - 47.5) / 16, n = noise(x / 3.0, y / 3.0, 3);
                c = n > 0.78 && far < 0.6 ? 0xB8380E : n > 0.5 ? 0x1A1412 : 0x0D0A0A;   // embers in the soot
            }
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0]));
    }
}
