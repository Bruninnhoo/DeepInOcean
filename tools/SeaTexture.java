import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;

/** Paints the water, its foam and the splashes. Args: assets folder (src/main/resources/assets). */
final class SeaTexture {
    /** Pixels along the side of the water and foam pictures: 8 blocks. */
    private static final int N = 128;

    public static void main(String[] args) throws Exception {
        File ships = new File(args[0], "ships/textures"), game = new File(args[0], "minecraft/textures/particle");
        save(new File(ships, "block/sea.png"), N, SeaTexture::water);
        double[] foam = foam();
        save(new File(ships, "block/sea_foam.png"), N, (x, y) -> gray((int) Math.round(foam[y * N + x] * 255)));
        for (int i = 0; i < 4; i++) drops(new File(ships, "particle/spray_" + i + ".png"), 16, i, 3 + i * 2, 1.7);
        for (int i = 0; i < 8; i++) ring(new File(ships, "particle/foam_" + i + ".png"), i / 7.0);
        // The game's own splashes: a few pixels of deep blue, which nobody sees on a rough sea
        for (int i = 0; i < 4; i++) drops(new File(game, "splash_" + i + ".png"), 8, 40 + i, 1 + i % 2, 0.9);
    }

    private static void save(File file, int size, IntBinaryOperator color) throws Exception {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) image.setRGB(x, y, color.applyAsInt(x, y));
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
    }

    private static int gray(int v) {
        v = Math.clamp(v, 0, 255);
        return 0xFF000000 | v << 16 | v << 8 | v;
    }

    private static double hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0;
    }

    /** Soft noise that repeats after the whole picture. */
    private static double noise(double x, double y, int cells, int seed) {
        x = x / N * cells;
        y = y / N * cells;
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        int x0 = Math.floorMod(ix, cells), y0 = Math.floorMod(iy, cells), x1 = (x0 + 1) % cells, y1 = (y0 + 1) % cells;
        return (hash(x0, y0, seed) * (1 - fx) + hash(x1, y0, seed) * fx) * (1 - fy) + (hash(x0, y1, seed) * (1 - fx) + hash(x1, y1, seed) * fx) * fy;
    }

    /** Ripples: thin light lines and darker hollows in a few tones, around the brightness of the game's water. */
    private static int water(int x, int y) {
        double wx = x + 9 * (noise(x, y, 8, 1) - 0.5), wy = y + 9 * (noise(x, y, 8, 2) - 0.5);
        double lines = 1 - Math.abs(noise(wx, wy * 1, 14, 3) * 2 - 1), fine = 1 - Math.abs(noise(wx, wy, 28, 4) * 2 - 1);
        double v = 0.55 * lines * lines + 0.25 * fine * fine + 0.35 * noise(x, y, 6, 5);
        return gray(142 + (int) (Math.clamp(v, 0, 0.99) * 8) * 11);
    }

    /**
     * When each pixel turns to foam: with foam over 30 % of the water, everything above 0.7 is white. Every value is there equally often.
     * The highest ones are the walls between bubbles, so little foam is a lace and much foam has holes in it.
     */
    private static double[] foam() {
        double[] v = new double[N * N];
        for (int i = 0; i < v.length; i++) {
            int x = i % N, y = i / N;
            double wx = x + 7 * (noise(x, y, 16, 11) - 0.5), wy = y + 7 * (noise(x, y, 16, 12) - 0.5);
            v[i] = 0.5 * wall(wx, wy, 9, 13) + 0.28 * wall(wx, wy, 20, 14) + 0.45 * noise(x, y, 7, 15) + 0.1 * hash(x, y, 16);
        }
        Integer[] order = new Integer[v.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> v[i]));
        double[] rank = new double[v.length];
        for (int i = 0; i < order.length; i++) rank[order[i]] = i / (v.length - 1.0);
        return rank;
    }

    /** 1 between two bubbles, 0 well inside one. */
    private static double wall(double x, double y, int cells, int seed) {
        double size = (double) N / cells, first = 1e9, second = 1e9;
        int cx = (int) Math.floor(x / size), cy = (int) Math.floor(y / size);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            int kx = Math.floorMod(cx + i, cells), ky = Math.floorMod(cy + j, cells);
            double d = Math.hypot((cx + i + hash(kx, ky, seed)) * size - x, (cy + j + hash(kx, ky, seed + 50)) * size - y) / size;
            if (d < first) {
                second = first;
                first = d;
            } else if (d < second) second = d;
        }
        return Math.max(0, 1 - (second - first) * 2.2);
    }

    /** Drops of different sizes, lit from above. */
    private static void drops(File file, int size, int seed, int count, double largest) throws Exception {
        Random random = new Random(seed * 7919L + 5);
        double[][] drops = new double[count][];
        for (int i = 0; i < count; i++) {
            double r = i == 0 ? largest : 0.5 + random.nextDouble() * (largest - 0.5) * 0.7, room = size / 2.0 - r - 0.5, a = random.nextDouble() * 7, d = i == 0 ? 0 : room * (0.35 + 0.65 * random.nextDouble());
            drops[i] = new double[] {size / 2.0 + Math.cos(a) * d, size / 2.0 + Math.sin(a) * d, r};
        }
        save(file, size, (x, y) -> {
            for (double[] d : drops) {
                double dx = x + 0.5 - d[0], dy = y + 0.5 - d[1];
                if (Math.hypot(dx, dy) > d[2] + 0.15) continue;
                return dy > d[2] * 0.35 ? 0xFF9FC4D6 : dx + dy < -d[2] * 0.3 || d[2] < 0.9 ? 0xFFF7FCFF : 0xFFD3E8F1;
            }
            return 0;
        });
    }

    /** What a splash leaves on the water: a patch that opens to a ring and falls apart. */
    private static void ring(File file, double t) throws Exception {
        double outer = 5 + 10 * Math.sqrt(t), inner = Math.max(0, outer - 6 + 2 * t - (1 - t) * 6), left = 0.95 - 0.85 * t * t;
        double[] foam = foam();
        save(file, 32, (x, y) -> {
            double dx = x - 15.5, dy = y - 15.5, r = Math.hypot(dx, dy) + 2.4 * (noise(x * 4, y * 4, 20, 21) - 0.5);
            if (r > outer) return 0;
            double inside = r < inner ? 0.35 * (1 - t) : 1, f = foam[(y + 40) * N + x + 20];
            double m = left * inside - (1 - f);
            return m <= 0 ? 0 : m < 0.14 ? 0xFFB9D9E6 : 0xFFF4FBFF;
        });
    }
}
