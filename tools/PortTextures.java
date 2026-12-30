import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;

/** Paints the old port's blocks. Argument: folder of the textures. */
final class PortTextures {
    private static Random random;
    private static File folder;

    private static int rgb(double r, double g, double b) {
        return 0xFF000000 | c(r) << 16 | c(g) << 8 | c(b);
    }

    private static int c(double v) {
        return (int) Math.clamp(v, 0, 255);
    }

    /** The same color, lighter or darker, with a bit of grain. */
    private static int shade(int color, double by, double grain) {
        double n = by + (random.nextDouble() - 0.5) * grain;
        return rgb((color >> 16 & 255) * n, (color >> 8 & 255) * n, (color & 255) * n);
    }

    private static int mix(int a, int b, double t) {
        return rgb((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t, (a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t, (a & 255) * (1 - t) + (b & 255) * t);
    }

    private static void block(String name, IntBinaryOperator color) throws Exception {
        random = new Random(name.hashCode());
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) img.setRGB(x, y, color.applyAsInt(x, y));
        ImageIO.write(img, "png", new File(folder, "block/" + name + ".png"));
    }

    /** Soft patches that go on over the edge. */
    private static double patch(int x, int y, int seed) {
        double a = Math.PI / 8;
        return 0.5 + 0.25 * Math.sin(x * a + seed) * Math.cos(y * a + seed * 1.7) + 0.25 * Math.sin((x + y) * a * 2 + seed * 2.3) * Math.cos((x - y) * a + seed);
    }

    private static final int WOOD = 0xFF8A8172, RUST = 0xFF85503A, DARK = 0xFF56352A, CONCRETE = 0xFF97958C, MOSS = 0xFF566B3A, IRON = 0xFF6E7376;

    public static void main(String[] args) throws Exception {
        folder = new File(args[0]);
        double[] tone = {0.92, 1.05, 0.85, 1.0};
        block("old_planks", (x, y) -> {
            int row = y / 4, end = new int[] {5, 12, 2, 9}[row];
            if (y % 4 == 3) return shade(WOOD, 0.5, 0.1);
            if (x == end) return shade(WOOD, 0.55, 0.1);
            if (row % 2 == 0 && y % 4 == 1 && x == (end + 1) % 16) return shade(DARK, 0.9, 0.2);
            double grain = 1 + 0.07 * Math.sin(x * 0.8 + row * 9) - (y % 4 == 2 ? 0.08 : 0) + (y % 4 == 0 ? 0.08 : 0);
            int color = shade(WOOD, tone[row] * grain, 0.1);
            return row == 2 && x > 9 && x < 14 && y % 4 < 2 ? mix(color, MOSS, 0.35) : color;
        });
        int[] crack = {3, 3, 4, 5, 5, 6, 6, 5, 6, 7, 8, 8, 9, 9, 10, 10};
        IntBinaryOperator concrete = (x, y) -> {
            if (x == crack[y] || y == 6 && x > 6 && x < 12 || y == 7 && x > 11) return shade(CONCRETE, 0.74, 0.1);
            if (x == crack[y] + 1) return shade(CONCRETE, 1.12, 0.06);
            return shade(CONCRETE, 0.9 + 0.2 * patch(x, y, 2), 0.13);
        };
        block("cracked_concrete", concrete);
        block("mossy_concrete", (x, y) -> {
            int color = concrete.applyAsInt(x, y);
            double m = patch(x, y, 5) + (random.nextDouble() - 0.5) * 0.3;
            return m > 0.52 ? mix(color, shade(MOSS, 1, 0.3), 0.75) : color;
        });
        block("corrugated_rust", (x, y) -> {
            double wave = 0.92 + 0.22 * Math.cos(x * Math.PI / 2);
            double rust = patch(x, y, 9) + (y > 11 ? 0.15 : 0) + (random.nextDouble() - 0.5) * 0.2;
            return shade(mix(0xFF7F8C8C, RUST, Math.clamp((rust - 0.25) * 2.2, 0, 1)), wave, 0.1);
        });
        block("rusty_beam", (x, y) -> {
            boolean edge = x < 3 || x > 12;
            if (edge && y % 8 == 3 && (x == 1 || x == 14)) return shade(DARK, 0.7, 0.1);
            double by = x == 0 || x == 15 ? 0.7 : x == 3 || x == 12 ? 0.6 : edge ? 1.1 : 0.85;
            return shade(patch(x, y, 3) > 0.62 ? IRON : mix(RUST, DARK, patch(x, y, 6) * 0.7), by, 0.14);
        });
        block("rusty_beam_top", (x, y) -> shade(mix(RUST, DARK, 0.4), x < 1 || y < 1 || x > 14 || y > 14 ? 0.65 : x > 5 && x < 10 || y < 3 || y > 12 ? 1.05 : 0.5, 0.14));
        block("rusty_iron", (x, y) -> shade(mix(RUST, DARK, 0.25 + 0.7 * patch(x, y, 6)), 0.92, 0.16));
        block("rubber", (x, y) -> shade(0xFF26272A, x % 4 == y / 2 % 4 ? 1.7 : 1.1, 0.25));
        block("fish_crate", (x, y) -> {
            if (y % 5 == 4) return shade(0xFF2C241C, 1, 0.2);
            if (x < 2 || x > 13) return shade(WOOD, x == 1 || x == 14 ? 0.65 : 0.85, 0.1);
            return shade(0xFFA08A66, y % 5 == 0 ? 1.08 : 0.94, 0.12);
        });
        block("ice_fish", (x, y) -> {
            // Fish on ice: a body, a tail and an eye, three times
            for (int[] f : new int[][] {{2, 3}, {6, 8}, {1, 12}}) {
                int dx = x - f[0], dy = y - f[1];
                if (dx == 1 && dy == 0) return 0xFF101820;
                if (dx >= 0 && dx < 7 && Math.abs(dy) <= (dx == 0 || dx == 6 ? 0 : 1)) return shade(dy < 0 ? 0xFF4F7288 : 0xFFA9BAC0, 1, 0.12);
                if (dx >= 7 && dx < 9 && Math.abs(dy) <= dx - 6) return shade(0xFF486678, 1, 0.12);
            }
            return shade(0xFFC9DDE6, 0.98, 0.16);
        });
        block("net_pile", (x, y) -> {
            if ((x * 5 + y * 3) % 37 == 0) return shade(0xFFD0702C, 1, 0.1);
            boolean cord = (x + y) % 4 == 0 || Math.floorMod(x - y, 4) == 0;
            return shade(0xFF3F6B5C, cord ? 1.25 : 0.55, 0.25);
        });
        block("lamp_glass", (x, y) -> shade(x == 0 || x == 15 || y == 0 || y == 15 || x == 8 ? 0xFFB98B3A : 0xFFFFE39A, 1.05 - Math.hypot(x - 7.5, y - 7.5) * 0.02, 0.05));
        // The scale: green enamel worn off at the edges, a plate of bare steel with treads, and a dial with its marks and a hand at zero
        block("scale_body", (x, y) -> {
            boolean edge = x == 0 || x == 15 || y == 0 || y == 15;
            if ((x == 2 || x == 13) && (y == 2 || y == 14)) return shade(0xFFA9A48F, 0.9, 0.06);
            double worn = patch(x, y, 23) + (random.nextDouble() - 0.5) * 0.3 + (edge ? 0.2 : 0);
            return worn > 0.92 ? shade(RUST, 0.85, 0.16) : shade(0xFF3F6257, edge ? 1.18 : 0.95, 0.07);
        });
        block("scale_plate", (x, y) -> {
            if (x < 2 || x > 13 || y < 2 || y > 10) return shade(IRON, x == 1 || y == 1 ? 1.25 : 0.72, 0.06);
            boolean tread = (x + y) % 4 == 0 && x / 2 % 2 == 0 || Math.floorMod(x - y, 4) == 0 && x / 2 % 2 == 1;
            double worn = patch(x, y, 37) + (random.nextDouble() - 0.5) * 0.2;
            return shade(worn > 0.9 ? mix(IRON, RUST, 0.6) : 0xFF8B9192, tread ? 1.2 : 0.9, 0.05);
        });
        String[] dial = {
            "gggggggggggggggg",
            "gbbbbbbbbbbbbbbg",
            "gbwwwwwwwwwwwwbg",
            "gbwwwwkwwkwwwwbg",
            "gbwwkwwwwwwkwwbg",
            "gbwwwwwwwwwwwwbg",
            "gbwkwwwwwwwwrwbg",
            "gbwwrwwwwwwwwwbg",
            "gbwwwrwwwwwwwrbg",
            "gbkwwwrwwwwwwrbg",
            "gbwwwwwkkwwwwwbg",
            "gbwwwwwkkwwwwwbg",
            "gbbbbbbbbbbbbbbg",
            "gggggggggggggggg",
            "gggggggggggggggg",
            "gggggggggggggggg"};
        block("scale_dial", (x, y) -> switch (dial[y].charAt(x)) {
            case 'g' -> shade(0xFF3F6257, x == 0 || y == 0 ? 1.18 : 0.8, 0.06);
            case 'b' -> shade(0xFFB08A3E, x == 1 || y == 1 ? 1.12 : 0.8, 0.06);
            case 'k' -> 0xFF2A2A28;
            case 'r' -> 0xFFB02A20;
            default -> shade(0xFFE2DCC6, 1 - 0.12 * patch(x, y, 13), 0.04);
        });
        // More of the same, so that a wall or a floor does not repeat itself
        block("cracked_concrete_2", (x, y) -> shade(CONCRETE, 0.92 + 0.16 * patch(x, y, 11), 0.12));
        block("cracked_concrete_3", (x, y) -> Math.hypot(x - 10, y - 5) < 2.4 + patch(x, y, 4) ? shade(CONCRETE, 0.84, 0.12) : shade(CONCRETE, 0.93 + 0.14 * patch(x, y, 21), 0.12));
        for (int n = 2; n < 4; n++) {
            int k = n;
            block("old_planks_" + n, (x, y) -> {
                int row = y / 4, end = (k * 7 + row * (5 + k)) % 16;
                if (y % 4 == 3 || x == end) return shade(WOOD, 0.52, 0.1);
                if (row == k && x > 4 && x < 8 && y % 4 == 1) return shade(WOOD, 0.62, 0.1);
                return shade(WOOD, tone[(row + k) % 4] * (1 + 0.07 * Math.sin(x * 0.7 + row * 5 + k)), 0.1);
            });
            block("corrugated_rust_" + n, (x, y) -> {
                double wave = 0.92 + 0.22 * Math.cos(x * Math.PI / 2), rust = patch(x, y, 9 + k * 13) * (k == 2 ? 0.6 : 1.15) + (random.nextDouble() - 0.5) * 0.2;
                return shade(mix(0xFF7F8C8C, RUST, Math.clamp((rust - 0.25) * 2.2, 0, 1)), wave, 0.1);
            });
        }
        // Painted once, a long time ago
        String[] boards = {"white_boards", "blue_boards", "red_boards"};
        int[] paint = {0xFFD9D6C8, 0xFF4F8593, 0xFF9C4438};
        for (int n = 0; n < 3; n++) {
            int k = n;
            block(boards[n], (x, y) -> {
                int row = y / 4;
                double worn = patch(x, y, 31 + k * 7) + (random.nextDouble() - 0.5) * 0.35 + (y % 4 == 2 ? 0.08 : 0);
                int c = worn > 0.98 ? shade(WOOD, 0.95, 0.14) : shade(paint[k], tone[row] * 0.04 + 0.95 + (y % 4 == 0 ? 0.07 : 0), 0.06);
                return y % 4 == 3 ? mix(c, 0xFF1E1A16, 0.45) : x == (row * 7 + 3) % 16 ? mix(c, 0xFF1E1A16, 0.2) : c;
            });
        }
        for (int n = 0; n < 2; n++) {
            int k = n;
            block(n == 0 ? "white_paint" : "red_paint", (x, y) -> {
                double gone = patch(x, y, 17 + k * 9) + (random.nextDouble() - 0.5) * 0.25;
                return gone > 0.97 ? shade(CONCRETE, 0.85, 0.1) : shade(k == 0 ? 0xFFE4E1D6 : 0xFFA93A2E, 0.94 + 0.08 * patch(x, y, 3), 0.05);
            });
            block(n == 0 ? "red_roof" : "blue_roof", (x, y) -> {
                double wave = 0.9 + 0.2 * Math.cos(x * Math.PI / 2), rust = patch(x, y, 41 + k * 5) + (random.nextDouble() - 0.5) * 0.3;
                return shade(rust > 0.95 ? RUST : k == 0 ? 0xFF9E3F31 : 0xFF3E6678, wave, 0.07);
            });
        }
        String[] boxes = {"container_red", "container_blue", "container_green"};
        int[] steel = {0xFFA8402F, 0xFF2F5F86, 0xFF4C7350};
        for (int n = 0; n < 3; n++) {
            int k = n;
            block(boxes[n], (x, y) -> {
                double rib = new double[] {1.1, 1, 0.78, 0.92}[x % 4], rust = patch(x, y, 51 + k * 3) + (random.nextDouble() - 0.5) * 0.3;
                return shade(rust > 0.9 || y > 13 && rust > 0.62 ? RUST : steel[k], rib, 0.06);
            });
        }
        block("awning", (x, y) -> shade(x / 4 % 2 == 0 ? 0xFFE8E1CE : 0xFFB9463A, 0.97 - (y > 13 ? 0.12 : 0), 0.05));
        block("lit_window", (x, y) -> {
            if (x < 2 || x > 13 || y < 2 || y > 13) return shade(0xFFD9D6C8, x == 1 || x == 14 || y == 1 || y == 14 ? 0.7 : 0.95, 0.06);
            if (x == 7 || x == 8 || y == 7) return shade(0xFFD9D6C8, 0.85, 0.06);
            // Curtains, and somebody's lamp behind them
            double d = Math.hypot(x - 7.5, y - 9);
            return y < 6 && (x < 5 || x > 10) ? shade(0xFFC47A4A, 1, 0.08) : shade(mix(0xFFFFE7A0, 0xFFE0A048, d / 9), 1, 0.05);
        });
        block("piling", (x, y) -> shade(mix(0xFF6B5A46, 0xFF4A4238, patch(x, y, 61)), x % 5 == 2 ? 0.75 : 1, 0.14));
        block("piling_top", (x, y) -> shade(0xFF8D7A5E, 0.85 + 0.15 * Math.cos(Math.hypot(x - 7.5, y - 7.5) * 2.4), 0.1));
        block("rope", (x, y) -> shade(0xFFB89A66, (x + y) % 4 == 0 ? 0.68 : (x + y) % 4 == 2 ? 1.08 : 0.95, 0.08));
        block("dried_fish", (x, y) -> shade((x + y * 3) % 7 == 0 ? 0xFF8C7A62 : 0xFFB9A98C, 0.95, 0.16));
        block("trap_net", (x, y) -> x % 3 == 0 || y % 3 == 0 ? shade(0xFF4E7F74, 0.95, 0.2) : 0);
        block("crab", (x, y) -> shade(0xFFC0533A, 0.9 + 0.2 * patch(x, y, 71), 0.15));
        block("float_red", (x, y) -> shade(0xFFD0503A, 1, 0.1));
        block("float_yellow", (x, y) -> shade(0xFFE3B23C, 1, 0.1));
        block("float_white", (x, y) -> shade(0xFFE8E4D8, 1, 0.08));
    }
}
