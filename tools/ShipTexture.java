import dev.brunodev.ships.ShipModel.Mat;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Paints the ship's texture: 16x16 tiles of 32 pixels, one per variant of each ShipModel.Mat. Everything here is old and badly kept. */
final class ShipTexture {
    private static final int RUST = 0x754930, DARK_RUST = 0x4A3022, LIGHT_RUST = 0x94663F, PRIMER = 0x6B655A, GRIME = 0x2B2A22, INK = 0x24262A;
    private final BufferedImage img = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
    private Random rnd = new Random(7);
    private int tile;

    static BufferedImage paint() {
        ShipTexture t = new ShipTexture();
        for (Mat m : Mat.values()) for (int v = 0; v < m.variants; v++) {
            t.tile = m.slot() + v;
            t.rnd = new Random(m.name().hashCode() * 31L + v);
            t.draw(m, v);
        }
        return t.img;
    }

    // ---- brushes ----

    private void set(int x, int y, int rgb) {
        if (x < 0 || y < 0 || x > 31 || y > 31) return;
        img.setRGB(tile % 16 * 32 + x, tile / 16 * 32 + y, 0xFF000000 | rgb);
    }

    private int get(int x, int y) {
        return img.getRGB(tile % 16 * 32 + (x & 31), tile / 16 * 32 + (y & 31));
    }

    private void clear(int x, int y) {
        img.setRGB(tile % 16 * 32 + x, tile / 16 * 32 + y, 0);
    }

    private void blend(int x, int y, int rgb, double t) {
        if (x < 0 || y < 0 || x > 31 || y > 31 || get(x, y) >>> 24 == 0) return;
        set(x, y, mix(get(x, y) & 0xFFFFFF, rgb, Math.clamp(t, 0, 1)));
    }

    private static int shade(int rgb, double f) {
        int r = (int) Math.clamp((rgb >> 16 & 255) * f, 0, 255), g = (int) Math.clamp((rgb >> 8 & 255) * f, 0, 255), b = (int) Math.clamp((rgb & 255) * f, 0, 255);
        return r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, double t) {
        int o = 0;
        for (int s = 0; s <= 16; s += 8) o |= (int) ((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s;
        return o;
    }

    /** Soft blobs from 0 to 1 that join up at the edges of the tile. */
    private double[][] noise(int cells) {
        double[][] p = new double[cells][cells], out = new double[32][32];
        for (double[] row : p) for (int i = 0; i < cells; i++) row[i] = rnd.nextDouble();
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double fx = x * cells / 32.0, fy = y * cells / 32.0;
            int x0 = (int) fx, y0 = (int) fy, x1 = (x0 + 1) % cells, y1 = (y0 + 1) % cells;
            fx -= x0; fy -= y0;
            fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
            out[y][x] = (p[y0][x0] * (1 - fx) + p[y0][x1] * fx) * (1 - fy) + (p[y1][x0] * (1 - fx) + p[y1][x1] * fx) * fy;
        }
        return out;
    }

    /** Noise stretched along the tile, for the grain of wood. */
    private double[][] grain(int across, int along) {
        double[][] p = new double[along][across], out = new double[32][32];
        for (double[] row : p) for (int i = 0; i < across; i++) row[i] = rnd.nextDouble();
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double fy = y * along / 32.0;
            int cx = x * across / 32, y0 = (int) fy;
            fy -= y0;
            fy = fy * fy * (3 - 2 * fy);
            out[y][x] = p[y0][cx] * (1 - fy) + p[(y0 + 1) % along][cx] * fy;
        }
        return out;
    }

    /** Sawn wood in boards of a given width: grain in a few clear tones, knots, splits, nails at the ends. */
    private void sawn(int rgb, int width, boolean joints) {
        double[][] a = grain(16, 3), b = grain(32, 5);
        double[] tones = {0.7, 0.84, 0.95, 1.05, 1.17};
        for (int p = 0; p * width < 32; p++) {
            double tone = joints ? 0.88 + rnd.nextDouble() * 0.24 : 1;
            int hue = mix(rgb, rnd.nextBoolean() ? 0x8A7A5C : 0x5A3820, rnd.nextDouble() * 0.3), joint = 5 + rnd.nextInt(22);
            for (int y = 0; y < 32; y++) for (int k = 0; k < width && p * width + k < 32; k++) {
                int x = p * width + k;
                double f = tones[(int) Math.clamp((a[y][x] * 0.5 + b[y][x] * 0.5 - 0.14) * 6.6, 0, 4)] * tone;
                if (joints && k == 0) f = 0.42;
                if (joints && k == 1) f *= 1.12;
                if (joints && y == joint) f = 0.45;
                set(x, y, shade(hue, f));
            }
            if (joints) for (int k : new int[] {2, width - 2}) for (int d : new int[] {-2, 2}) set(p * width + k, joint + d, 0x2C2723);
        }
        for (int i = 0; i < (joints ? 3 : 5); i++) {   // knots, with the grain bending around them
            int x = 3 + rnd.nextInt(26), y = 3 + rnd.nextInt(26);
            if (joints && x % width < 2) x += 2;
            set(x, y, shade(rgb, 0.45));
            set(x, y + 1, shade(rgb, 0.55));
            for (int[] d : new int[][] {{-1, 0}, {-1, 1}, {1, 0}, {1, 1}, {0, -1}, {0, 2}}) set(x + d[0], y + d[1], shade(rgb, 0.76));
        }
        for (int i = 0; i < 4; i++) {   // splits
            int x = 2 + rnd.nextInt(28), y = rnd.nextInt(24);
            for (int k = 0; k < 4 + rnd.nextInt(6); k++) blend(x, y + k, 0x20150D, 0.65);
        }
    }

    private void base(int rgb, double patch, double grain) {
        double[][] a = noise(5), b = noise(11);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(rgb, 1 + (a[y][x] - 0.5) * patch * 1.6 + (b[y][x] - 0.5) * patch * 0.8 + (rnd.nextDouble() - 0.5) * grain));
    }

    private void line(int x0, int y0, int x1, int y1, double f) {
        for (int y = Math.max(0, y0); y <= Math.min(31, y1); y++) for (int x = Math.max(0, x0); x <= Math.min(31, x1); x++) set(x, y, shade(get(x, y), f));
    }

    private void rect(int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) set(x, y, shade(rgb, 0.95 + rnd.nextDouble() * 0.1));
    }

    /** Raised edge around a rectangle: light above and to the left, dark below and to the right. */
    private void bevel(int x0, int y0, int x1, int y1) {
        line(x0, y0, x1, y0, 1.2);
        line(x0, y0, x0, y1, 1.12);
        line(x0, y1, x1, y1, 0.68);
        line(x1, y0, x1, y1, 0.75);
    }

    private void seams() {
        line(0, 0, 31, 0, 1.12);
        line(0, 31, 31, 31, 0.68);
        line(31, 0, 31, 31, 0.74);
        line(0, 1, 0, 30, 1.05);
    }

    private void rivets(int step) {
        for (int i = 3; i < 31; i += step) for (int[] p : new int[][] {{i, 2}, {i, 28}, {2, i}, {28, i}}) {
            set(p[0], p[1], shade(get(p[0], p[1]), 1.22));
            set(p[0] + 1, p[1] + 1, shade(get(p[0] + 1, p[1] + 1), 0.7));
        }
    }

    /** Paint that has come off in flakes, down to what is below, with a dark edge. */
    private void peel(double amount, int bare) {
        int under = mix(bare, PRIMER, 0.45);   // more old primer than rust: she is old, not a wreck
        double[][] a = noise(4), b = noise(9), c = noise(16);
        boolean[][] off = new boolean[32][32];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) off[y][x] = a[y][x] * 0.5 + b[y][x] * 0.35 + c[y][x] * 0.15 > 0.79 - amount * 0.24;
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            if (off[y][x]) set(x, y, shade(mix(under, c[y][x] > 0.5 ? DARK_RUST : LIGHT_RUST, 0.35 * b[y][x]), 0.8 + c[y][x] * 0.35 + (off[y + 31 & 31][x] ? 0 : -0.22)));
            else if (off[y + 31 & 31][x]) set(x, y, shade(get(x, y), 1.14));
        }
    }

    /** Rust that runs down from a point: wide and dark above, thin and faint below. */
    private void streaks(int n, int length) {
        for (int i = 0; i < (n + 1) / 2; i++) run(2 + rnd.nextInt(28), rnd.nextInt(14), 1 + rnd.nextInt(2), 4 + rnd.nextInt(length * 2 / 3), RUST);
    }

    private void run(int x, int y, int w, int len, int rgb) {
        for (int dy = 0; dy < len; dy++) {
            double t = (rgb == RUST || rgb == DARK_RUST ? 0.42 : 0.85) * (1 - dy / (double) len);
            int half = dy < len / 3 ? w : Math.max(1, w - 1);
            for (int dx = 0; dx < half; dx++) blend(x + dx, y + dy, rnd.nextInt(4) == 0 ? shade(rgb, 0.7) : rgb, t * (dx == half / 2 ? 1 : 0.7));
        }
        blend(x, y, shade(rgb, 0.6), rgb == RUST || rgb == DARK_RUST ? 0.6 : 0.9);
    }

    /** Rot that starts at both ends of a length of pipe, at the joints. */
    private void ends(int rgb, int reach) {
        double[][] a = noise(10);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double d = Math.min(y, 31 - y) - a[y][x] * reach * 1.6;
            if (d < 1) blend(x, y, a[y][31 - x] > 0.6 ? shade(rgb, 0.65) : rgb, d < -2 ? 0.9 : 0.6);
        }
    }

    private void stain(int rgb, double strength) {
        double[][] a = noise(3), b = noise(8);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) blend(x, y, rgb, Math.max(0, a[y][x] * 0.7 + b[y][x] * 0.3 - 0.42) * strength * 2 * Math.min(1, Math.min(Math.min(x, 31 - x), Math.min(y, 31 - y)) / 5.0));   // fades out before the next tile
    }

    /** Dirt that gathers towards the bottom. */
    private void grime(int from, double strength) {
        double[][] a = noise(9);
        for (int y = from; y < 32; y++) for (int x = 0; x < 32; x++) blend(x, y, GRIME, (y - from) / (double) (32 - from) * strength * (0.5 + a[y][x]));
    }

    private void scratches(int n, double f) {
        for (int i = 0; i < n; i++) {
            int x = rnd.nextInt(28), y = rnd.nextInt(28), dx = rnd.nextInt(3) - 1, len = 3 + rnd.nextInt(7);
            for (int k = 0; k < len; k++) if (x + dx * k / 2 >= 0 && x + dx * k / 2 < 32 && y + k < 32) set(x + dx * k / 2, y + k, shade(get(x + dx * k / 2, y + k), f));
        }
    }

    private void crack(int x, int y, int steps, int rgb) {
        int dir = rnd.nextBoolean() ? 1 : -1;
        for (int i = 0; i < steps; i++) {
            set(x, y, rgb);
            if (rnd.nextInt(3) > 0) x += dir;
            if (rnd.nextInt(3) > 0) y++;
            if (rnd.nextInt(6) == 0) dir = -dir;
        }
    }

    /** A plate welded over a hole, never in quite the right color. */
    private void patch(int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0 - 1; y <= y1 + 1; y++) for (int x = x0 - 1; x <= x1 + 1; x++) set(x, y, shade((x + y) % 3 == 0 ? 0x6B6156 : 0x3E352D, 0.9 + rnd.nextDouble() * 0.3));
        double[][] a = noise(8);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) set(x, y, shade(rgb, 0.85 + a[y][x] * 0.3));
        for (int[] p : new int[][] {{x0 + 1, y0 + 1}, {x1 - 1, y0 + 1}, {x0 + 1, y1 - 1}, {x1 - 1, y1 - 1}}) set(p[0], p[1], shade(rgb, 0.55));
        run(x0 + 2 + rnd.nextInt(Math.max(1, x1 - x0 - 3)), y1, 2, 8, RUST);
    }

    private interface Pixel {
        /** Color, or -1 for a hole. */
        int at(double r, double angle);
    }

    private void round(Pixel p) {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int c = p.at(Math.hypot(x - 15.5, y - 15.5), Math.atan2(y - 15.5, x - 15.5));
            if (c < 0) clear(x, y);
            else set(x, y, shade(c, 0.92 + rnd.nextDouble() * 0.14));
        }
    }

    /** Boards along the tile, each with its own tone, joint and nails. */
    private void planks(int rgb, int width, double contrast, boolean nails) {
        double[][] a = noise(7);
        for (int p = 0; p * width < 32; p++) {
            double tone = 1 + (rnd.nextDouble() - 0.5) * contrast;
            int joint = 2 + rnd.nextInt(28), knot = rnd.nextInt(60), grain = 1 + rnd.nextInt(Math.max(1, width - 2));
            for (int y = 0; y < 32; y++) for (int k = 0; k < width && p * width + k < 32; k++) {
                double f = tone * (0.88 + a[y][p * width + k] * 0.24) * (1 + (rnd.nextDouble() - 0.5) * 0.07) * (k == 0 ? 0.5 : k == 1 ? 1.07 : 1) * (y == joint ? 0.5 : 1) * (k == grain && y % 11 > 2 ? 0.88 : 1);
                if (k > 0 && Math.abs(y - knot) < 2 && k <= 2) f *= 0.72;
                set(p * width + k, y, shade(rgb, f));
            }
            if (nails) for (int d : new int[] {-2, 2}) set(p * width + width / 2, joint + d, 0x3A2A20);
        }
    }

    private static final String GLYPHS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!";
    private static final int[] FONT = {
        0b010101111101101, 0b110101110101110, 0b011100100100011, 0b110101101101110, 0b111100110100111, 0b111100110100100, 0b011100101101011, 0b101101111101101, 0b111010010010111, 0b001001001101010, 0b101101110101101, 0b100100100100111, 0b101111111101101,
        0b110101101101101, 0b111101101101111, 0b110101110100100, 0b010101101110011, 0b110101110101101, 0b011100010001110, 0b111010010010010, 0b101101101101111, 0b101101101101010, 0b101101111111101, 0b101101010101101, 0b101101010010010, 0b111001010100111,
        0b111101101101111, 0b010110010010111, 0b111001111100111, 0b111001111001111, 0b101101111001001, 0b111100111001111, 0b111100111101111, 0b111001001010010, 0b111101111101111, 0b111101111001111, 0b010010010000010};

    private void text(String s, int x, int y, int rgb, int size) {
        for (int i = 0; i < s.length(); i++) {
            int g = GLYPHS.indexOf(s.charAt(i));
            if (g < 0) continue;
            for (int r = 0; r < 5; r++) for (int c = 0; c < 3; c++) if ((FONT[g] >> 14 - r * 3 - c & 1) != 0) {
                for (int a = 0; a < size; a++) for (int b = 0; b < size; b++) set(x + (i * 4 + c) * size + a, y + r * size + b, rgb);
            }
        }
    }

    // ---- tiles ----

    /** Steel under paint: how bad it is grows with the variant. */
    private void painted(int rgb, int v, int under) {
        base(rgb, 0.16, 0.05);
        if (v % 2 == 1) stain(shade(rgb, 0.6), 0.5);
        peel(0.12 + v % 3 * 0.17, under);
        seams();
        rivets(v % 2 == 0 ? 6 : 9);
        streaks(2 + v, 16);
    }

    private void draw(Mat m, int v) {
        switch (m) {
            case RED -> { painted(0x74302A, v, 0x5E3420); stain(0x4A5240, 0.5); }
            case WEED -> {
                painted(0x6B3029, v, 0x5E3420);
                double[][] a = noise(8);
                for (int x = 0; x < 32; x++) for (int y = 8; y < 32; y++) {
                    double t = 1 - (y - 11) / (6 + a[3][x] * 16);
                    if (t > 0) blend(x, y, rnd.nextInt(3) == 0 ? 0x6E7F3A : 0x3C5230, 0.35 + t * 0.6);
                }
                for (int i = 0; i < 14; i++) { int x = rnd.nextInt(32), y = 16 + rnd.nextInt(16); set(x, y, 0xB9B49C); set(x + 1, y, 0x807B69); }   // barnacles
            }
            case STRIPE -> { base(0xB3AC95, 0.2, 0.08); peel(0.3, 0x6B3F2A); stain(0x4A5B34, 0.9); streaks(4, 12); }
            case BLUE -> {
                painted(new int[] {0x2F5560, 0x335C66, 0x2B4F5C, 0x34585F, 0x30545C, 0x2C505A}[v], v, RUST);
                if (v == 2) patch(6, 9, 20, 20, 0x51605F);
                if (v == 4) patch(13, 5, 26, 14, 0x59605C);
                if (v == 5) { run(9, 1, 4, 30, RUST); run(21, 1, 3, 24, DARK_RUST); }
                grime(24, 0.35);
            }
            case BULWARK -> { painted(0x8F9385, v, RUST); line(15, 0, 16, 31, 0.7); line(17, 0, 17, 31, 1.15); streaks(3, 14); grime(16, 0.6); }
            case CAP -> { base(0xB5B1A0, 0.14, 0.06); peel(0.2 + v * 0.12, RUST); }
            case PLANK -> {
                planks(new int[] {0x6F5B45, 0x6A5844, 0x75604A, 0x65523F, 0x6D5A46}[v], 4, 0.34, true);
                stain(v == 3 ? 0x2A2620 : 0x4D5240, v == 3 ? 1.3 : 0.7);
                if (v == 1) { rect(9, 6, 11, 21, 0xA58355); line(9, 6, 11, 6, 0.5); line(9, 21, 11, 21, 0.5); }   // one new board
                if (v == 4) { for (int y = 10; y < 19; y++) for (int x = 17; x < 20; x++) if (y > 11 + rnd.nextInt(2) && y < 17) set(x, y, 0x1C1713); }   // and one rotten
                scratches(5, 0.75);
            }
            case STEEL -> {
                base(0x4C5A4E, 0.16, 0.08);
                for (int y = 2; y < 31; y += 5) for (int x = 2 + y / 5 % 2 * 3; x < 31; x += 6) { boolean up = (x + y) % 2 == 0; set(x, y, 0x74826F); set(x + 1, y + (up ? 1 : -1), 0x74826F); set(x + 1, y + (up ? 2 : 0), 0x333E35); }
                peel(0.18 + v % 3 * 0.14, 0x6E4528);
                stain(v % 2 == 0 ? 0x23221C : 0x57422F, 0.7);
                seams();
            }
            case HOUSE -> {
                painted(new int[] {0xBDB79F, 0xB9B49E, 0xC0B99F, 0xB4B09C, 0xBBB49A, 0xB7B19A}[v], v, RUST);
                if (v == 5) patch(10, 12, 23, 22, 0x8E8F84);
                if (v == 4) { run(6, 1, 3, 28, RUST); run(18, 1, 2, 22, RUST); }
                grime(20, 0.45);
            }
            case ROOF -> { painted(0x8C4028, v, 0x4B2A1B); stain(0x3A332A, 0.6); }
            case GLASS -> glass(v);
            case BOARDS -> {
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) clear(x, y);
                int[] at = v == 0 ? new int[] {0, 11, 22} : new int[] {2, 13, 23};
                for (int b = 0; b < 3; b++) for (int y = 0; y < 9; y++) for (int x = 0; x < 32; x++) set(x, at[b] + y + (x * (b - 1) + 32) / 26 - 1, shade(new int[] {0x8A6B45, 0x75593A, 0x927350}[b], (y == 0 ? 1.15 : y == 8 ? 0.6 : 0.95) * (0.93 + rnd.nextDouble() * 0.14)));
                for (int b = 0; b < 3; b++) for (int x : new int[] {2, 28}) set(x, at[b] + 4, 0x2D2621);
            }
            case DOOR -> door(v);
            case TIRE -> round((r, a) -> r > 15.6 || r < 6.5 ? -1 : r > 13.5 ? (Math.floorMod((int) Math.floor(a * 6), 2) == 0 ? 0x1C1D1F : 0x37352F) : r > 9 ? 0x2B2A28 : 0x45413A);
            case ROPE -> { for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(0xA48B5F, new double[] {0.5, 0.76, 0.96, 1.1, 1.18, 1.08, 0.92, 0.7}[(x + y) % 8] * ((x * 3 + y) % 5 == 0 ? 0.92 : 1) * (0.94 + rnd.nextDouble() * 0.12))); stain(0x5B5138, 0.45); }
            case NET -> net();
            case METAL -> { base(0x4C4C4A, 0.2, 0.12); peel(0.1 + v * 0.14, 0x5E3A22); scratches(4, 1.25); }
            case RUST -> { base(0x57504A, 0.26, 0.12); stain(0x33291F, 0.9); stain(0x84542F, 0.55); for (int i = 0; i < 12; i++) set(rnd.nextInt(32), rnd.nextInt(32), 0x35200F); if (v > 0) seams(); }
            case YELLOW -> { base(0xB98F2F, 0.16, 0.06); peel(0.22 + v * 0.14, RUST); streaks(3, 12); grime(18, 0.4); }
            case HAZARD -> { for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade((x + y) / 4 % 2 == 0 ? 0xBF9430 : 0x2B2A28, 0.9 + rnd.nextDouble() * 0.16)); peel(0.24 + v * 0.14, RUST); }
            case RING -> round((r, a) -> r > 15.6 || r < 8 ? -1 : Math.floorMod((int) Math.floor(a / Math.PI * 4 + 0.5), 2) == 0 ? 0xB85B31 : 0xBDB7A2);
            case BIN, CRATE_RED -> {
                base(m == Mat.BIN ? 0x3B6484 : 0xA8502F, 0.16, 0.05);
                line(0, 0, 31, 2, 1.18);
                line(0, 3, 31, 3, 0.65);
                for (int x = 4; x < 32; x += 6) { line(x, 5, x, 29, 0.72); line(x + 1, 5, x + 1, 29, 1.1); }
                rect(12, 7, 19, 9, 0x23282B);   // handle
                stain(0x6B6A55, 0.8);
                scratches(6 + v * 3, 1.25);
                if (v == 1) crack(8, 10, 16, 0x1E2A33);
                grime(20, 0.6);
            }
            case WOOD -> crate(v);
            case TIMBER -> { sawn(new int[] {0x86683F, 0x7A5C39, 0x8E7048}[v], 8, true); stain(0x35291C, 0.5); }
            case BEAM -> { sawn(new int[] {0x7E5E38, 0x6F5231, 0x876640, 0x75583A}[v], 32, false); scratches(3, 1.2); stain(0x33261A, 0.45); }
            case MATTRESS -> { base(0xA79D84, 0.1, 0.05); for (int k = 2; k < 32; k += 4) line(k, 0, k, 31, 0.74); stain(v == 0 ? 0x7E6432 : 0x5E4A2A, 1.3); line(0, 0, 31, 0, 1.15); line(0, 1, 31, 1, 0.75); }
            case SHEET -> { base(0xB3AC98, 0.12, 0.04); for (int k = 3; k < 32; k += 7) { line(k, 0, k, 31, 0.86); line(k + 1, 0, k + 1, 31, 1.08); } stain(0x7D7050, 0.6); }
            case CORNICE -> { base(0x6A4C2F, 0.14, 0.06); line(0, 0, 31, 0, 0.6); line(0, 1, 31, 1, 1.2); line(0, 2, 31, 3, 0.78); stain(0x2C2118, 0.6); if (v == 1) for (int x = 18; x < 25; x++) set(x, 2, 0x2C2118); }
            case NOTES -> notes();
            case LAGGING -> { base(0x9C937C, 0.14, 0.08); for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) if ((y * 2 + x) % 16 < 2) set(x, y, shade(get(x, y), (y * 2 + x) % 16 == 0 ? 0.62 : 1.1)); for (int y : new int[] {7, 23}) { line(0, y, 31, y + 1, 0.5); line(0, y - 1, 31, y - 1, 1.15); } stain(0x4A3520, 1); streaks(2, 10); }
            case SEAT -> seats();
            case FISH -> fish();
            case LAMP -> { base(0xF1D88E, 0.08, 0.03); rect(3, 6, 28, 25, 0xFFEFBE); for (int i = 0; i < 5; i++) set(5 + rnd.nextInt(22), 20 + rnd.nextInt(5), 0x8A7440); }
            case DEAD_LAMP -> { base(0x6E6A5B, 0.1, 0.05); rect(3, 6, 28, 25, 0x55534B); crack(9, 7, 18, 0x23221F); crack(20, 6, 14, 0x23221F); rect(14, 12, 20, 18, 0x1E1D1B); }
            case PORTHOLE -> { round((r, a) -> r > 15.4 ? -1 : r > 11 ? (Math.floorMod((int) Math.floor(a * 4 / Math.PI), 2) == 0 && r > 12.5 && r < 14 ? 0x4E4326 : 0x7F6C3D) : r > 10 ? 0x332C1C : a < -1.9 && a > -2.8 && r > 5 && r < 8 ? 0x8FA5A1 : 0x2C474C); for (int y = 20; y < 27; y++) run(15, y, 2, 6, 0x3F6A55); }
            case PANEL -> cabinWall(v);
            case CEILING -> { base(0xA79E82, 0.12, 0.04); for (int k = 0; k < 32; k += 16) { line(k, 0, k, 31, 0.62); line(k + 1, 0, k + 1, 31, 1.08); } line(0, 0, 31, 0, 0.7); stain(0x6B5530, 0.6 + v * 0.6); if (v == 2) round2(17, 14, 9, 0x5C4726); grime(29, 0.2); }
            case CEILING_STEEL -> { base(0x5F665C, 0.14, 0.06); line(0, 0, 31, 4, 0.55); line(0, 5, 31, 5, 0.38); line(0, 0, 31, 0, 0.9); for (int x = 4; x < 32; x += 8) { set(x, 2, 0x79806F); } peel(0.18 + v * 0.13, RUST); stain(0x23221C, 0.6); }
            case BLANKET -> {
                int wool = v == 0 ? 0x596A4A : 0x6B4438, band = v == 0 ? 0xA79A72 : 0x9A8560;
                double[][] a = noise(6);
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(x >= 3 && x <= 5 || x == 7 ? band : wool, ((x + y) % 2 == 0 ? 1.06 : 0.93) * (0.84 + a[y][x] * 0.32)));   // woven, with stripes at the foot
                for (int i = 0; i < 4; i++) { int x = 9 + rnd.nextInt(20), y = rnd.nextInt(16), l = 6 + rnd.nextInt(9); for (int k = 0; k < l; k++) { blend(x + k / 4, y + k, 0x15120E, 0.32); blend(x + k / 4 + 1, y + k, 0xD8CDB0, 0.14); } }   // creases
                rect(20, 5, 24, 9, shade(band, 0.8));   // a patch, sewn on
                for (int k = 19; k <= 25; k += 2) { set(k, 4, 0x2A2018); set(k, 10, 0x2A2018); }
                stain(0x2A241C, 0.8);
            }
            case PILLOW -> { base(0xB4AB90, 0.12, 0.04); bevel(0, 0, 31, 31); line(2, 1, 2, 30, 0.88); line(29, 1, 29, 30, 0.88); stain(0x86703F, 0.8); }
            case CONSOLE -> { base(0x4F5851, 0.12, 0.05); peel(0.16 + v * 0.12, 0x787468); seams(); bevel(4, 6, 27, 27); for (int y = 11; y < 24; y += 3) line(8, y, 23, y, 0.55); streaks(2, 10); grime(20, 0.6); }
            case DIALS -> dials(v);
            case FUNNEL -> { base(0x9A4A2B, 0.16, 0.06); rect(0, 11, 31, 17, 0xB5AD96); peel(0.24 + v * 0.12, RUST); for (int y = 0; y < 14; y++) for (int x = 0; x < 32; x++) blend(x, y, 0x1C1A18, (1 - y / 14.0) * 0.9); streaks(4, 16); }
            case BLACK -> { base(0x2A2A29, 0.26, 0.14); stain(0x4B3A2C, 0.6); }
            case BUOY -> { base(0xB25A32, 0.14, 0.08); line(0, 14, 31, 16, 0.7); stain(0x5E5B42, 0.8); }
            case HELM -> { planks(0x5A3B24, 8, 0.16, false); stain(0x8A6B45, 0.5); scratches(6, 1.3); }
            case BULKHEAD -> bulkhead(v);
            case PAINT -> { base(new int[] {0x7F8778, 0x7A8375, 0x848A79}[v], 0.12, 0.05); peel(0.12 + v * 0.1, RUST); seams(); streaks(2, 10); grime(22, 0.6); }
            case ENGINE -> {
                base(0x3F5E4A, 0.18, 0.07); peel(0.12 + v % 2 * 0.14, 0x55483A); seams(); rivets(9);
                for (int i = 0; i < 3 + v; i++) run(rnd.nextInt(30), rnd.nextInt(10), 1 + rnd.nextInt(3), 14 + rnd.nextInt(16), 0x15130F);   // oil
                if (v == 1) { rect(9, 10, 22, 21, 0x35503F); bevel(9, 10, 22, 21); }
                if (v == 3) { rect(6, 12, 24, 16, 0x9A9A92); rect(8, 13, 22, 13, 0xB8B8AF); }   // tape
                grime(16, 0.8);
            }
            case COPPER -> { base(0x94592F, 0.2, 0.08); stain(0x4A2A16, 0.7); ends(v == 0 ? 0x4F8C76 : 0x3B2417, 6); scratches(4, 1.25); for (int i = 0; i < 2 + v * 2; i++) run(rnd.nextInt(30), 3 + rnd.nextInt(14), 2, 9, 0x4F8C76); }
            case PIPE -> {
                base(0x6F7B72, 0.16, 0.06);
                peel(0.1 + v * 0.12, RUST);
                ends(RUST, 2);
                rect(0, 14, 31, 17, v == 0 ? 0x3C6E8C : 0xA88430);   // what runs inside: blue water, yellow who knows
                line(0, 14, 31, 14, 1.2);
                line(0, 17, 31, 17, 0.65);
                for (int i = 0; i < 4; i++) blend(rnd.nextInt(32), 14 + rnd.nextInt(4), RUST, 0.6);
                streaks(2, 12);
            }
            case TAPE -> { base(0x94948B, 0.08, 0.05); for (int y = 0; y < 32; y += 5) { line(0, y, 31, y, 0.62); line(0, y + 1, 31, y + 1, 1.15); } stain(0x3A3730, 0.6); }
            case GAUGES -> gauges(v);
            case SWITCHES -> switches(v);
            case FILTER -> { base(0x3D6A80, 0.12, 0.05); line(0, 2, 31, 3, 0.6); line(0, 28, 31, 29, 0.6); rect(0, 12, 31, 18, 0xA9AA9A); peel(0.18 + v * 0.14, RUST); streaks(3, 16); grime(22, 0.6); }
            case GRATING -> {
                base(0x5B5548, 0.2, 0.12);
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) if (x % 4 != 0 && y % 4 != 0) set(x, y, shade(0x181A1A, 0.8 + rnd.nextDouble() * 0.4));
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) if ((x % 4 == 0 || y % 4 == 0) && rnd.nextInt(v == 0 ? 16 : 9) == 0) blend(x, y, RUST, 0.6);
                line(0, 0, 31, 0, 1.35); line(0, 0, 0, 31, 1.35);
            }
            case ICE -> { base(0xA9BFC4, 0.16, 0.08); for (int i = 0; i < 46; i++) set(rnd.nextInt(32), rnd.nextInt(32), 0xDCE8EA); stain(v == 0 ? 0x73857F : v == 1 ? 0x7A4438 : 0x5E6A62, 0.8); if (v == 2) crack(6, 4, 26, 0x7A949B); }
            case COLD -> { base(0x9FA6A0, 0.1, 0.05); line(0, 0, 31, 0, 0.65); line(0, 31, 31, 31, 0.6); line(31, 0, 31, 31, 0.65); line(15, 0, 15, 31, 0.8); stain(0x4C5240, 0.5 + v * 0.45); for (int x = 0; x < 32; x++) for (int y = 0; y < 3 + rnd.nextInt(6); y++) blend(x, y, 0xD6E4E6, 0.7); if (v > 0) streaks(v, 18); grime(20, 0.7); }
            case BELT -> { base(0x2D2E2D, 0.14, 0.1); for (int y = 3; y < 32; y += 8) line(0, y, 31, y + 1, 1.45); stain(0x5C3A33, 0.8); scratches(4, 1.4); }
            case TILES -> tiles(v);
            case HIGH_VOLTAGE -> { rect(0, 0, 31, 31, INK); rect(2, 2, 29, 29, 0xC79B2E); int[][] bolt = {{17, 5}, {16, 7}, {14, 9}, {13, 11}, {12, 13}, {13, 15}, {16, 16}, {15, 18}, {13, 20}, {12, 22}, {11, 24}}; for (int[] b : bolt) rect(b[0], b[1], b[0] + 4, b[1] + 1, INK); peel(0.16, RUST); streaks(3, 10); }
            case BATTERY -> { base(0x2E3032, 0.12, 0.06); rect(0, 0, 31, 6, 0x4C6142); rect(4, 1, 8, 4, 0x9C3A2C); rect(23, 1, 27, 4, 0x35506E); rect(5, 14, 26, 23, 0xAFA990); text("12V", 10, 16, INK, 1); for (int x : new int[] {4, 6, 24, 26}) run(x, 5, 2, v == 0 ? 8 : 20, 0x9FB8A8); }
            case WATER_SIGN -> { rect(0, 0, 31, 31, 0xA9ABA0); rect(2, 2, 29, 29, 0x35607F); for (int k = 0; k < 14; k++) { int h = k < 8 ? k / 2 : k < 11 ? 5 : 16 - k; rect(15 - h, 7 + k, 16 + h, 7 + k, 0xC4CAC4); } peel(0.18, RUST); streaks(3, 10); }
            case FIRE -> { painted(0x7E2C25, v, 0x4B2A1B); line(0, 12, 31, 13, 1.3); line(0, 14, 31, 14, 0.6); grime(20, 0.6); }
            case NUMBERS -> numbers();
            case RED_LAMP -> { base(0xF0301E, 0.05, 0.03); rect(8, 8, 23, 23, 0xFF7A5C); }
            case GREEN_LAMP -> { base(0x35C04A, 0.05, 0.03); rect(8, 8, 23, 23, 0x8CF08C); }
            case LOCKER -> locker(v);
            case FRIDGE -> { base(0xB3AE98, 0.08, 0.04); bevel(0, 0, 12, 10); bevel(0, 11, 12, 31); rect(10, 3, 10, 8, 0x55544C); rect(10, 14, 10, 22, 0x55544C); rect(3, 15, 7, 19, 0xC9BE7A); line(4, 17, 6, 17, 0.6); streaks(5, 12); peel(0.12, RUST); grime(22, 0.8); }
            case STOVE -> { base(0x55544E, 0.12, 0.06); rect(2, 2, 29, 7, 0x33332F); for (int x = 5; x < 29; x += 6) { rect(x, 3, x + 2, 5, 0x8D8A7E); set(x + 1, 3, 0xA8412F); } rect(5, 12, 26, 26, 0x201D1A); bevel(4, 11, 27, 27); rect(7, 10, 24, 10, 0x8D8A7E); for (int i = 0; i < 6; i++) run(rnd.nextInt(30), 6 + rnd.nextInt(6), 1, 14, 0x1A120B); stain(0x5A3B1C, 0.7); }
            case STOVE_TOP -> { base(0x33322F, 0.14, 0.08); for (int[] c : new int[][] {{8, 8}, {23, 8}, {8, 23}, {23, 23}}) for (int y = -5; y <= 5; y++) for (int x = -5; x <= 5; x++) { int d = x * x + y * y; if (d < 27 && d > 12 || d < 4) set(c[0] + x, c[1] + y, 0x5B5852); } stain(0x6A4520, 0.9); }
            case COUNTER -> { planks(0x76664A, 32, 0.1, false); for (int x : new int[] {0, 16}) { bevel(x + 1, 2, x + 14, 29); rect(x + (x == 0 ? 11 : 3), 13, x + (x == 0 ? 12 : 4), 17, 0x3D3B35); } if (v == 1) { rect(17, 4, 30, 29, 0x1B1815); rect(19, 20, 25, 28, 0x5B6A66); } stain(0x3A2D1C, 0.7); grime(22, 0.7); }
            case MAP -> chart();
            case PUDDLE, OIL -> puddle(m == Mat.OIL, v);
            case SLIME -> { puddle(false, v); splat(0x6E7F52, 0xA9B88A, 0x4E5C3A); }
            case VOMIT -> { puddle(false, v); splat(0x9A8C3C, 0xC9B75C, 0x8A5A2C); }
            case STEW -> { base(0xB8672A, 0.2, 0.08); for (int i = 0; i < 9; i++) { int x = 4 + rnd.nextInt(22), y = 4 + rnd.nextInt(22); rect(x, y, x + 4, y + 3, i % 3 == 0 ? 0xE2DAC2 : i % 3 == 1 ? 0xD98A3A : 0x5F7A35); } }
            case BURNT -> { base(0x1D1713, 0.4, 0.15); for (int i = 0; i < 26; i++) set(rnd.nextInt(32), rnd.nextInt(32), 0x5A2A14); }
            case PORCELAIN -> { base(0xC9C8BC, 0.08, 0.03); stain(0x8A7A48, 0.5); streaks(2, 9); grime(25, 0.4); }
            case WC -> { rect(0, 0, 31, 31, 0xA9ABA0); rect(2, 2, 29, 29, 0x35607F); for (int k = 0; k < 12; k++) for (int x : new int[] {5 + k / 6, 13 - k / 6}) rect(x, 10 + k, x + 1, 10 + k, 0xD5DAD4); rect(9, 14, 10, 19, 0xD5DAD4); rect(7, 20, 8, 21, 0xD5DAD4); rect(11, 20, 12, 21, 0xD5DAD4); rect(18, 10, 25, 11, 0xD5DAD4); rect(18, 10, 19, 21, 0xD5DAD4); rect(18, 20, 25, 21, 0xD5DAD4); peel(0.12, RUST); streaks(3, 10); }
            case FEATHER -> { base(0xE6E6DF, 0.07, 0.03); for (int y = 3; y < 32; y += 6) for (int x = y % 4; x < 32; x += 5) line(x, y, x + 2, y, 0.88); }
            case HIDE -> { base(0x1B2222, 0.45, 0.12); stain(0x2F3A2E, 0.8); for (int i = 0; i < 26; i++) { int x = rnd.nextInt(32), y = rnd.nextInt(32); set(x, y, 0x3C4A46); blend(x + 1, y, 0x55655F, 0.5); } if (v == 1) scratches(4, 1.7); if (v == 2) for (int k = 0; k < 3; k++) { int x = 5 + rnd.nextInt(20), y = 5 + rnd.nextInt(20); rect(x, y, x + 3, y + 3, 0x6A6A58); rect(x + 1, y + 1, x + 2, y + 2, 0x24241C); } }
            case WING -> { base(0x858E96, 0.08, 0.04); for (int x = 2; x < 32; x += 5) line(x, 0, x, 31, 0.82); rect(0, 27, 31, 31, 0x23262B); }
            case MANE -> { base(0x17130F, 0.4, 0.2); for (int x = 0; x < 32; x += 3) line(x, 0, x, 31, 1.5); }
            case CARRANCA -> {
                base(0x7A4B2C, 0.25, 0.08);
                scratches(4, 1.2);
                for (int s = 0; s < 2; s++) {
                    int x = s == 0 ? 4 : 20;
                    rect(x - 1, 7, x + 8, 13, 0x1A120D);
                    rect(x, 8, x + 7, 12, 0xD9D0B4);
                    rect(x + 2, 8, x + 5, 12, 0xA8301E);
                    rect(x + 3, 9, x + 4, 11, 0x0D0A08);
                    rect(s == 0 ? 1 : 26, 15, s == 0 ? 5 : 30, 18, 0x9C3A26);
                }
                rect(3, 20, 28, 30, 0x9A2A1C);
                rect(5, 22, 26, 28, 0x120A08);
                for (int x = 5; x < 26; x += 3) { rect(x, 22, x + 1, 24, 0xDDD3B2); rect(x + 1, 27, x + 2, 28, 0xCFC4A0); }
                grime(20, 0.4);
            }
            case PATCH -> { base(new int[] {0x66574A, 0x5C6361, 0x7A6B4F}[v], 0.24, 0.1); for (int i = 0; i < 32; i++) for (int[] p : new int[][] {{i, 0}, {i, 31}, {0, i}, {31, i}, {i, 1}, {i, 30}, {1, i}, {30, i}}) set(p[0], p[1], shade((i / 2) % 2 == 0 ? 0x7C7266 : 0x3B332B, 0.9 + rnd.nextDouble() * 0.3)); rivets(8); streaks(4, 16); }
            case NAME -> name(v);
            case ACCIDENTS -> { rect(0, 0, 31, 31, 0x3E5A44); rect(1, 1, 30, 30, 0xB4AF98); text("ESTAMOS", 2, 2, INK, 1); text("HA", 0, 11, INK, 1); text("0", 9, 8, 0x9C2F22, 2); text("DIAS", 17, 11, INK, 1); text("SEM", 10, 19, INK, 1); text("ACIDENTE", 0, 25, INK, 1); streaks(2, 8); }
            case WARNING -> { rect(0, 0, 31, 31, 0x8E2F25); rect(1, 1, 30, 30, 0xB4AF98); if (v == 0) { text("NAO", 10, 5, 0x8E2F25, 1); text("MEXER!", 5, 13, 0x8E2F25, 1); text("SERIO", 7, 21, INK, 1); } else { text("SE PARAR", 0, 5, 0x8E2F25, 1); text("DAR UM", 4, 13, INK, 1); text("CHUTE!", 4, 21, INK, 1); } stain(0x5E4B26, 0.6); }
            case RAFT -> { base(0xA9A38E, 0.12, 0.05); line(0, 8, 31, 9, 0.6); line(0, 22, 31, 23, 0.6); line(15, 0, 16, 31, 0.8); stain(0x4C5038, 0.8); streaks(3, 10); }
            case FLOOD -> {
                // The same water a moment later: glints and scum drift, the tile still fits its neighbors
                rnd = new Random(99);
                double[][] murk = noise(4), one = noise(5), two = noise(6);
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                    int c = shade(mix(0x2F5552, 0x4A4A34, Math.round(murk[y][x] * 5) / 5.0), 0.85 + 0.3 * Math.round(murk[x][y] * 4) / 4.0);
                    double ridge = 1 - Math.abs(one[y][x + v * 8 & 31] + two[y + v * 8 & 31][x] - 1) * 7;
                    if (ridge > 0.55) c = mix(c, 0x9DB8AC, ridge > 0.85 ? 0.75 : 0.35);
                    set(x, y, c);
                }
            }
            case JET -> { for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) { double k = rnd.nextDouble(); set(x, y, k > 0.6 ? 0xE6F0EE : k > 0.3 ? 0xB4CDD0 : 0x7FA3AB); } for (int k = 0; k < 230; k++) { int x = rnd.nextInt(32), y = rnd.nextInt(32); for (int j = 0; j < 3; j++) clear(x, y + j & 31); } }
            case BRASS -> { base(0xA07C38, 0.2, 0.08); stain(0x4C5038, 0.7); scratches(6, 1.35); }
            case LENS -> base(0xFFE2A0, 0.05, 0.03);
            case OILSKIN -> { base(0xC29A24, 0.12, 0.04); for (int x : new int[] {5, 12, 13, 21, 27}) line(x, 0, x, 31, 0.78); line(16, 0, 16, 31, 0.6); for (int y = 3; y < 32; y += 7) set(17, y, 0x3A3222); stain(0x4C4322, 0.8); grime(16, 0.4); }
            case RADAR -> round((r, a) -> {
                if (r > 14.6) return 0x15181A;
                double behind = Math.floorMod((int) Math.toDegrees(-0.9 - a), 360);   // how long ago the sweep was here
                double glow = 0.12 + Math.max(0, 1 - behind / 110) * 0.55;
                boolean ring = Math.abs(r - 5) < 0.5 || Math.abs(r - 9.7) < 0.5 || r > 13.8;
                double x = r * Math.cos(a), y = r * Math.sin(a);
                boolean ice = Math.hypot(x - 6, y + 5) < 1.9 || Math.hypot(x + 3, y + 9) < 1.4 || Math.hypot(x - 9, y - 4) < 1;
                return mix(0x04140C, ice ? 0xB8FFC4 : 0x36D070, Math.min(1, glow + (ring ? 0.2 : 0) + (ice ? 0.4 : 0) + (r < 0.8 ? 0.5 : 0)));
            });
            case SONAR -> {
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                    double floor = 24 + Math.sin(x * 0.35) * 2 + Math.sin(x * 0.9 + 1) * 1.2;
                    int c = x < 1 || y < 1 || x > 30 || y > 30 ? 0x15181A : y > floor + 3 ? 0x6A2A12 : y > floor ? 0xE08A2A : y < 3 ? 0x2F7F8A : y % 8 == 0 ? 0x0F3A48 : 0x06202C;
                    set(x, y, c);
                }
                for (int[] fish : new int[][] {{7, 11}, {13, 15}, {15, 14}, {18, 16}, {24, 9}}) for (int k = -2; k <= 2; k++) set(fish[0] + k, fish[1] + k * k / 3, k == 0 ? 0xFFE070 : 0x5FD0A0);
            }
            case CARD -> {
                round((r, a) -> {
                    if (r > 15.6) return -1;
                    double turn = Math.floorMod((int) Math.round(Math.toDegrees(a)) + 11, 45);
                    return r > 12.5 && turn > 6 && turn < 16 ? 0x26241E : r > 11.4 && r < 12.4 ? 0x5A5038 : 0xCDC3A0;
                });
                for (int k = 0; k < 10; k++) for (int x = -k / 3; x <= k / 3; x++) { set(15 + x, 5 + k, 0xA32A1C); set(16 + x, 26 - k, 0x26241E); set(5 + k, 15 + x, 0x6E6448); set(26 - k, 16 + x, 0x6E6448); }
                for (int y = 0; y < 5; y++) { set(10, 5 + y, 0x8C2418); set(13, 5 + y, 0x8C2418); }
                set(11, 7, 0x8C2418); set(12, 8, 0x8C2418);
            }
            case CLOCK -> {
                round((r, a) -> r > 15.6 ? -1 : r > 11.5 && r < 14 && Math.floorMod((int) Math.round(Math.toDegrees(a)) + 5, 30) < 11 ? 0x2A2822 : 0xC9C0A0);
                for (int k = 0; k < 7; k++) { set(15 - k, 15 - k / 2, 0x1E1C18); set(15 - k, 16 - k / 2, 0x1E1C18); }
                for (int k = 0; k < 10; k++) set(16 + k / 3, 15 - k, 0x1E1C18);
                stain(0x7A6A3A, 0.7);
            }
            case METER -> {
                double needle = new double[] {-2.2, -0.7, -1.5}[v];
                round((r, a) -> {
                    if (r > 15.6) return -1;
                    double x = r * Math.cos(a), y = r * Math.sin(a), along = x * Math.cos(needle) + y * Math.sin(needle), off = Math.abs(-x * Math.sin(needle) + y * Math.cos(needle));
                    if (along > -3 && along < 11 && off < 1) return 0xD8552A;
                    if (r < 2.4) return 0x8A7440;
                    boolean scale = a < 0.6 || a > 2.5;
                    if (scale && r > 11 && r < 14 && Math.floorMod((int) Math.round(Math.toDegrees(a)) + 5, 30) < 9) return 0xD6D0B8;
                    if (scale && r > 9.4 && r < 10.6 && a > -0.6 && a < 0.6) return 0xB03A24;
                    return v == 1 ? 0x24302E : 0x1C1D1C;
                });
            }
            case RADIO -> {
                base(0x2C2F2F, 0.12, 0.05);
                bevel(0, 0, 31, 31);
                for (int y = 6; y < 26; y += 3) line(3, y, 12, y, 0.4);
                rect(15, 5, 28, 13, 0x1A0E06);
                for (int[] d : new int[][] {{18, 6, 18, 12}, {21, 6, 21, 12}, {21, 6, 24, 6}, {21, 9, 24, 9}, {21, 12, 24, 12}, {24, 9, 24, 12}}) rect(d[0], d[1], d[2], d[3], 0xFF8A2A);   // 16
                for (int[] k : new int[][] {{17, 21}, {26, 21}}) for (int y = -3; y <= 3; y++) for (int x = -3; x <= 3; x++) if (x * x + y * y < 11) set(k[0] + x, k[1] + y, x == 0 && y < 0 ? 0xD6D0B8 : 0x565A58);
                rect(21, 27, 23, 28, 0xB03A24);
            }
            case CHART -> {
                double[][] a = noise(4), b = noise(9);
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                    double land = a[y][x] * 0.7 + b[y][x] * 0.3 + (x < 9 ? (9 - x) * 0.05 : 0);
                    set(x, y, shade(land > 0.72 ? 0xB79E5E : land > 0.66 ? 0x6E6242 : land > 0.56 ? 0x9FB8B0 : 0xC9C5A8, 0.95 + rnd.nextDouble() * 0.1));
                }
                for (int k = 0; k < 32; k += 8) { line(k, 0, k, 31, 0.86); line(0, k, 31, k, 0.86); }
                for (int k = 0; k < 22; k++) if (k % 4 != 3) set(8 + k, 25 - k * 2 / 3 - (k > 12 ? 2 : 0), 0xA32A1C);   // the course
                for (int k = -1; k <= 1; k++) { set(29 + k, 9 + k, 0xA32A1C); set(29 + k, 9 - k, 0xA32A1C); }
                for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) { double r = Math.hypot(x - 3.5, y - 3.5); if (r > 2.6 && r < 3.8) blend(20 + x, 20 + y, 0x3A2414, 0.45); }   // where a mug stood
                line(0, 0, 31, 0, 0.7); line(0, 31, 31, 31, 0.7); line(0, 0, 0, 31, 0.7); line(31, 0, 31, 31, 0.7);
            }
            case TUNA -> {
                // Head to the left, back on top
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(y < 11 ? mix(0x1E2F4A, 0x33557A, y / 11.0) : y < 14 ? 0x7D97A6 : mix(0xB9C3C4, 0xE2E2D8, (y - 14) / 18.0), 0.93 + rnd.nextDouble() * 0.14));
                line(8, 9, 8, 25, 0.6);
                line(9, 10, 9, 24, 1.15);
                rect(3, 12, 5, 14, 0xE8E2C0);
                rect(4, 12, 5, 14, 0x0E1114);
                line(0, 19, 4, 19, 0.4);
                for (int x = 14; x < 30; x += 4) line(x, 3, x + 1, 9, 0.8);
            }
            case WATER -> { base(0x3E5650, 0.2, 0.05); line(4, 8, 12, 8, 1.4); line(16, 19, 26, 19, 1.4); }
        }
    }

    private void round2(int cx, int cy, int r, int rgb) {
        double[][] a = noise(6);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double d = Math.hypot(x - cx, y - cy) - r + (a[y][x] - 0.5) * 5;
            if (d < 0) blend(x, y, rgb, d > -1.6 ? 0.75 : 0.32);
        }
    }

    /** Mostly holes, with a few streaks: no blending needed. Dirt in the corners; from the second on, cracks. */
    private void glass(int v) {
        double[][] dirt = noise(7);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            clear(x, y);
            int d = Math.floorMod(x + y, 32), corner = Math.min(x, 31 - x) + Math.min(y, 31 - y);
            if ((d == 6 || d == 9) && x % 16 > 3 && x % 16 < 10) set(x, y, 0xA9BDB9);
            else if (corner < 2 + dirt[y][x] * 6 || y > 31 - dirt[y][x] * 5) set(x, y, shade(0x6A6650, 0.85 + rnd.nextDouble() * 0.3));
        }
        if (v < 3) return;
        int cx = 6 + v * 3, cy = 13;
        for (int i = 0; i < 7; i++) {
            double a = i * 0.9 + rnd.nextDouble() * 0.5, bend = rnd.nextDouble() * 0.06 - 0.03;
            int len = 7 + rnd.nextInt(14);
            for (int r = 0; r < len; r++) set((int) Math.round(cx + Math.cos(a + bend * r) * r), (int) Math.round(cy + Math.sin(a + bend * r) * r), 0xD5DFDB);
        }
        for (int i = 0; i < 7; i++) set((int) Math.round(cx + Math.cos(i * 0.9) * 4), (int) Math.round(cy + Math.sin(i * 0.9) * 4), 0xD5DFDB);
    }

    private void net() {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            boolean a = (x + y) % 8 == 0, b = Math.floorMod(x - y, 8) == 0;
            if (a || b) set(x, y, shade(a && b ? 0x2E4F41 : 0x52796A, 0.85 + rnd.nextDouble() * 0.3));
            else clear(x, y);
        }
    }

    private void door(int v) {
        base(v == 0 ? 0x4A666B : 0x66736B, 0.12, 0.05);
        peel(0.2, RUST);
        // 16 pixels wide: a block
        bevel(0, 0, 15, 31);
        line(2, 2, 13, 2, 0.6); line(2, 29, 13, 29, 0.6); line(2, 2, 2, 29, 0.6); line(13, 2, 13, 29, 0.6);
        rect(4, 4, 11, 12, 0x6E6040);
        rect(5, 5, 10, 11, 0x2C474C);
        for (int i = 0; i < 3; i++) set(6 + i, 8 - i, 0x5F7F82);   // a bit of light on the glass
        rect(11, 16, 12, 18, 0x8D8262);
        for (int y : new int[] {5, 24}) rect(0, y, 1, y + 3, 0x4B3A2C);
        streaks(5, 14);
        grime(20, 0.7);
    }

    private void crate(int v) {
        sawn(new int[] {0x86673F, 0x7A5C38, 0x8C6D47}[v], 6, true);
        stain(0x3F3122, 0.6);
        int frame = shade(0x6B4C2B, 0.9 + v * 0.08);
        for (int i = 0; i < 32; i++) for (int k = 0; k < 4; k++) {
            double f = k == 3 ? 0.55 : 1.05 - k * 0.08 + (rnd.nextDouble() - 0.5) * 0.1;
            set(i, k, shade(frame, f));
            set(i, 31 - k, shade(frame, f));
            if (i > 3 && i < 28) { set(k, i, shade(frame, f)); set(31 - k, i, shade(frame, f)); }
        }
        for (int[] p : new int[][] {{1, 1}, {30, 1}, {1, 30}, {30, 30}}) set(p[0], p[1], 0x2A211A);
        if (v == 1) { rect(7, 6, 10, 13, 0x17120E); line(7, 6, 10, 6, 0.4); }   // a board is missing
        grime(22, 0.5);
    }

    private void fish() {
        base(0x4E5A5C, 0.24, 0.1);
        int[] back = {0x7E8B8E, 0x8F7354, 0x8E4F45, 0x6C7D83, 0x8D9A9C};
        for (int i = 0; i < 30; i++) {
            int x = rnd.nextInt(28) - 2, y = rnd.nextInt(30), c = back[rnd.nextInt(back.length)], s = rnd.nextBoolean() ? 1 : -1;
            for (int k = 0; k < 8; k++) {
                int h = k == 0 || k == 6 ? 0 : k == 7 ? 1 : k < 5 ? 1 : 0, px = s > 0 ? x + k : x + 7 - k;
                for (int d = -h; d <= h; d++) set(px, y + d, shade(c, d < 0 ? 0.8 : d > 0 ? 1.4 : 1.08));
            }
            set(s > 0 ? x + 1 : x + 6, y, 0x15181A);
        }
        stain(0x5C2A22, 0.5);
    }

    /** Inside the house: once cream above and green below, now smoke and damp. */
    private void cabinWall(int v) {
        base(0xA89D7C, 0.1, 0.04);
        for (int x = 0; x < 32; x += 8) { line(x, 0, x, 18, 0.8); line(x + 1, 0, x + 1, 18, 1.06); }
        stain(0x6E5A33, 0.6 + v % 3 * 0.35);
        double[][] a = noise(8);
        for (int y = 19; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(0x475446, (0.88 + a[y][x] * 0.24) * (x % 8 == 0 ? 0.72 : x % 8 == 1 ? 1.1 : 1)));
        rect(0, 18, 31, 19, 0x5B4229);
        line(0, 20, 31, 20, 0.55);
        rect(0, 29, 31, 31, 0x3A2C1E);
        if (v == 1 || v == 3) peel(0.1, 0x6B5536);
        if (v == 2) { run(7, 0, 4, 18, 0x5A4423); run(21, 0, 3, 14, 0x5A4423); }
        if (v == 2 || v == 4) {   // mold, creeping up from the rail and out of a corner
            double[][] m = noise(7), n = noise(16);
            for (int y = 0; y < 18; y++) for (int x = 0; x < 32; x++) {
                double t = m[y][x] * 0.75 + n[y][x] * 0.25 + (v == 2 ? y - 17 : -y) * 0.035;
                if (t > 0.52) blend(x, y, 0x353A28, Math.min(0.6, (t - 0.52) * 5));
            }
        }
        for (int i = 0; i < 7; i++) { int x = rnd.nextInt(31), y = 18 + rnd.nextInt(2); set(x, y, 0x8C6B45); }   // knocks on the rail
        grime(24, 0.6);
    }

    private void bulkhead(int v) {
        base(new int[] {0x8A9280, 0x868E7E, 0x8E9482, 0x828A7A, 0x8A917F, 0x858B7A}[v], 0.12, 0.05);
        double[][] a = noise(8);
        for (int y = 20; y < 32; y++) for (int x = 0; x < 32; x++) set(x, y, shade(0x4B5247, 0.85 + a[y][x] * 0.3));
        rect(0, 19, 31, 19, 0x33362F);
        peel(0.14 + v % 3 * 0.16, RUST);
        seams();
        rivets(v % 2 == 0 ? 6 : 9);
        streaks(2 + v % 3, 18);
        if (v == 4) patch(8, 6, 21, 15, 0x6B5A48);
        if (v == 2) { run(13, 3, 3, 28, 0x3A6350); run(16, 5, 2, 26, 0x2B3B34); }   // a leak
        if (v == 1) { line(9, 0, 12, 31, 0.72); line(9, 0, 9, 31, 1.4); }   // bent frame
        if (v == 5) for (int k = 0; k < 5; k++) for (int n = 0; n < 2; n++) line(5 + k * 2 + n * 13, 8, 5 + k * 2 + n * 13, 13, k == 4 ? 1 : 0.45);   // days, counted
        grime(23, 0.7);
    }

    private void tiles(int v) {
        base(0xA7ADA3, 0.08, 0.04);
        Random r = new Random(v * 77L + 5);
        for (int ty = 0; ty < 4; ty++) for (int tx = 0; tx < 4; tx++) {
            double tone = 0.9 + r.nextDouble() * 0.18;
            int kind = r.nextInt(12);
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                int px = tx * 8 + x, py = ty * 8 + y;
                if (x == 0 || y == 0) set(px, py, shade(0x4F5148, 0.85 + rnd.nextDouble() * 0.3));
                else if (kind == 0) set(px, py, shade(0x6B665A, 0.8 + rnd.nextDouble() * 0.35));   // gone, bare cement
                else set(px, py, shade(get(px, py), tone * (x == 1 || y == 1 ? 1.08 : x == 7 || y == 7 ? 0.9 : 1)));
            }
            if (kind == 1 || kind == 2) crack(tx * 8 + 2, ty * 8 + 1, 7, 0x5E6058);
        }
        stain(v % 2 == 0 ? 0x5E5A40 : 0x6B4030, 0.6 + v % 3 * 0.3);
        if (v == 3) streaks(3, 20);
    }

    /** 1 to 10, black on white, in cells of 8 pixels. */
    private void numbers() {
        rect(0, 0, 31, 31, 0xB9B49E);
        for (int n = 1; n <= 10; n++) {
            int cx = (n - 1) % 4 * 8, cy = (n - 1) / 4 * 8;
            String s = String.valueOf(n);
            text(s, cx + (s.length() == 1 ? 3 : 1), cy + 1, INK, 1);
            blend(cx + rnd.nextInt(8), cy + 6, RUST, 0.8);
            blend(cx, cy + 7, RUST, 0.7);
        }
    }

    private void gauges(int v) {
        base(0x565C58, 0.12, 0.05);
        peel(0.12, RUST);
        // 20 pixels high: one row of big ones, and small ones under it
        bevel(0, 0, 31, 19);
        for (int gy = 0; gy < 1; gy++) for (int gx = 0; gx < 3; gx++) {
            int cx = 5 + gx * 10, cy = 7;
            boolean dead = (gx + gy * 3 + v * 2) % 5 == 3;
            for (int y = -4; y <= 4; y++) for (int x = -4; x <= 4; x++) {
                int d = x * x + y * y;
                if (d < 19) set(cx + x, cy + y, d > 11 ? 0x24292D : dead ? 0x3B3A33 : 0xBDB795);
            }
            for (int k = -2; k < 1; k++) set(cx + 3, cy + k, 0xA8412F);   // red zone
            if (dead) crack(cx - 2, cy - 3, 6, 0x8D938C);
            else for (int k = 0; k < 3; k++) set(cx + k, cy - (k * ((gx + v) % 2)) + (gy == 0 ? 0 : -k / 2), 0x8E2A1E);   // and the needles near it
        }
        for (int i = 0; i < 6; i++) rect(4 + i * 4, 15, 5 + i * 4, 16, (i + v) % 3 == 0 ? 0xD0402E : (i + v) % 3 == 1 ? 0x35342E : 0xC79B32);
        streaks(2, 10);
        grime(24, 0.5);
    }

    /** Front of an electrical cabinet: meter, breakers, big lever, warning. */
    private void switches(int v) {
        base(0x868D84, 0.1, 0.04);
        peel(0.12 + v % 2 * 0.12, RUST);
        // 21 pixels wide
        bevel(0, 0, 20, 31);
        line(11, 1, 11, 30, 0.55);
        rect(1, 3, 10, 8, 0x17231C);
        for (int i = 0; i < 8; i++) set(2 + i, 5 + (i * (v + 1)) % 3, v == 2 ? 0x3A4A3E : 0x4FBF68);
        if (v == 3) {   // door gone: fuses and loose wires
            rect(1, 11, 10, 28, 0x1D1C1A);
            int[] wires = {0xA8412F, 0xB98F2F, 0x4F7FA0, 0x8D938C};
            for (int w = 0; w < 4; w++) for (int y = 11; y < 29; y++) set(2 + w * 2 + (int) Math.round(Math.sin(y * 0.5 + w) * 1.2), y, wires[w]);
        } else for (int y = 0; y < 4; y++) for (int x = 0; x < 3; x++) {
            rect(1 + x * 3, 12 + y * 4, 2 + x * 3, 14 + y * 4, 0x2B2F33);
            set(1 + x * 3, 12 + y * 4 + (x * 7 + y * 5 + v) % 3, (x * 3 + y + v) % 5 == 0 ? 0xD0402E : 0xB9B49E);
        }
        rect(13, 4, 18, 11, 0xC79B2E);
        for (int k = 0; k < 6; k++) set(16 - k / 2 + (k > 2 ? 1 : 0), 5 + k, INK);
        rect(13, 15, 18, 27, 0x2B2F31);
        rect(15, v % 2 == 0 ? 16 : 20, 16, v % 2 == 0 ? 21 : 25, 0x9C3527);
        if (v == 1) for (int i = 0; i < 26; i++) { double a = rnd.nextDouble() * 6.3, r = rnd.nextDouble() * 7; blend((int) (15 + Math.cos(a) * r), (int) (18 + Math.sin(a) * r), 0x120F0D, 0.75); }   // burnt
        streaks(2 + v, 12);
        grime(24, 0.6);
    }

    private void dials(int v) {
        base(0x383C3B, 0.14, 0.06);
        stain(0x5C5136, 0.4);
        for (int i = 0; i < 4; i++) {
            int cx = 5 + i * 7, cy = 4;
            for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) if (x * x + y * y < 7) set(cx + x, cy + y, i == v + 1 ? 0x2A2A26 : 0xB4AE92);
            set(cx, cy, 0x22262A);
            set(cx + 1, cy - (i + v) % 2, 0xA8412F);
        }
        rect(3, 9, 14, 17, 0x14261B);
        for (int i = 0; i < 12; i++) set(3 + i, 13 + (int) Math.round(Math.sin(i * (v + 1)) * 3), 0x4FBF68);
        if (v == 1) crack(5, 9, 8, 0x8FA79A);
        int[] lights = {0xD0402E, 0xC79B32, 0x3F8F50, 0x2B2C28};
        for (int i = 0; i < 9; i++) rect(18 + i % 3 * 4, 9 + i / 3 * 3, 19 + i % 3 * 4, 10 + i / 3 * 3, lights[(i * 3 + i / 3 + v) % 4]);
    }

    private void locker(int v) {
        base(new int[] {0x5C6B62, 0x66706A, 0x556560, 0x6B6A5C}[v], 0.12, 0.05);
        // 13 pixels wide
        bevel(0, 1, 12, 30);
        for (int y = 5; y < 11; y += 2) { line(3, y, 9, y, 0.45); line(3, y + 1, 9, y + 1, 1.12); }
        rect(10, 15, 10, 18, 0x2B2B28);
        peel(0.14 + v % 2 * 0.14, RUST);
        if (v == 1) { round2(5, 21, 4, 0x2E332F); crack(3, 18, 7, 0x2E332F); }   // kicked
        if (v == 2) { rect(8, 2, 11, 29, 0x141412); rect(9, 9, 10, 22, 0x8E6A2E); }   // ajar
        if (v == 3) { rect(1, 13, 9, 19, 0xB4AF98); text("ZE", 2, 14, INK, 1); }
        streaks(3, 12);
        grime(22, 0.7);
    }

    private void chart() {
        base(0xA99B70, 0.12, 0.05);
        double[][] a = noise(4);
        for (int y = 2; y < 30; y++) for (int x = 2; x < 30; x++) set(x, y, shade(a[y][x] > 0.6 ? 0x8F8650 : Math.abs(a[y][x] - 0.6) < 0.05 ? 0x5B4A2E : 0x7F9A93, 0.94 + rnd.nextDouble() * 0.1));
        for (int k = 8; k < 30; k += 7) { line(k, 2, k, 29, 0.85); line(2, k, 29, k, 0.85); }
        for (int i = 0; i < 20; i += 2) set(6 + i, 24 - i + i * i / 30, 0x9C2F22);
        for (int k = -2; k <= 2; k++) { set(25 + k, 7 + k, 0x9C2F22); set(25 + k, 7 - k, 0x9C2F22); }
        for (int i = 0; i < 40; i++) { double t = i * 0.157; blend((int) Math.round(11 + Math.cos(t) * 5), (int) Math.round(11 + Math.sin(t) * 5), 0x4B3218, 0.7); }   // coffee
        stain(0x5E4322, 0.5);
    }

    /** Four papers of 16 pixels each: rules, calendar, photo, drawing. */
    private void notes() {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) clear(x, y);
        rect(3, 2, 12, 14, 0xC4BC9C);
        text("NAO", 3, 3, 0x9C2F22, 1);
        for (int y = 9; y < 14; y += 2) rect(4, y, y == 13 ? 8 : 11, y, 0x55503F);
        rect(18, 1, 29, 14, 0xBDB79E);
        rect(18, 1, 29, 3, 0x8E2F25);
        for (int y = 5; y < 14; y += 2) for (int x = 19; x < 29; x += 2) set(x, y, y < 11 ? 0x9C2F22 : 0x55503F);
        rect(2, 19, 13, 28, 0xC9C3AC);
        rect(3, 20, 12, 26, 0x6F8F98);
        rect(3, 24, 12, 26, 0x2F5560);
        rect(5, 23, 10, 23, 0x8A4A2B);
        rect(7, 21, 7, 22, 0xB5B1A0);
        rect(19, 18, 28, 29, 0xB9AF8C);
        for (int i = 0; i < 6; i++) { set(21 + i, 22 - (i % 3), INK); set(21 + i, 25 + i % 2, INK); }
        for (int[] pin : new int[][] {{7, 2}, {23, 1}, {7, 19}, {23, 18}}) set(pin[0], pin[1], 0xC79B2E);
        stain(0x6B4A22, 0.7);
    }

    private void puddle(boolean oil, int v) {
        double[][] a = noise(5);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double d = Math.hypot(x - 15.5, (y - 15.5) * (1.1 + v * 0.25)) / 15 + (a[y][x] - 0.5) * 0.75;
            if (d > 0.8) clear(x, y);
            else if (oil) set(x, y, shade(d > 0.68 ? 0x2B241B : 0x14120F, 0.9 + rnd.nextDouble() * 0.2));
            else set(x, y, shade(d > 0.68 ? 0x4A5148 : 0x34463F, 0.95 + rnd.nextDouble() * 0.1));
        }
        for (int i = 0; i < 9; i++) { int x = 9 + i, y = 13 - i / 3; if (get(x, y) >>> 24 != 0) set(x, y, oil ? 0x4B4570 : 0x8DA39A); if (oil && get(x + 2, y + 4) >>> 24 != 0) set(x + 2, y + 4, 0x3F5F56); }
    }

    /** Turns the puddle that was just painted into something thicker. */
    private void splat(int rgb, int light, int lumps) {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) if (get(x, y) >>> 24 != 0) set(x, y, shade(rnd.nextInt(9) == 0 ? light : rgb, 0.88 + rnd.nextDouble() * 0.24));
        for (int i = 0; i < 16; i++) {
            int x = 5 + rnd.nextInt(21), y = 5 + rnd.nextInt(21);
            for (int k = 0; k < 4; k++) blend(x + k % 2, y + k / 2, i % 3 == 0 ? light : lumps, 0.8);
        }
    }

    /** The name, nine letters over three tiles, on nothing: it is painted straight on the hull. */
    private void name(int v) {
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) clear(x, y);
        String s = "BOA SORTE";
        for (int i = v * 3; i < v * 3 + 3; i++) {
            int g = GLYPHS.indexOf(s.charAt(i));
            if (g < 0) continue;
            for (int y = 0; y < 15; y++) for (int x = 0; x < 9; x++) if ((FONT[g] >> 14 - y / 3 * 3 - x / 3 & 1) != 0 && rnd.nextInt(30) > 0) set((i - v * 3) * 11 + x, 8 + y, shade(0xC2BCA4, 0.85 + rnd.nextDouble() * 0.2));
        }
        for (int i = 0; i < 4; i++) { int x = rnd.nextInt(31); for (int y = 22; y < 23; y++) if (get(x, y) >>> 24 != 0) for (int k = 0; k < 6 && y + k < 31; k++) set(x, y + k, mix(RUST, 0x3A3B36, k / 8.0)); }
    }

    /** Four vinyl covers, 16 pixels each: worn, torn open, taped up, burnt and stained. */
    private void seats() {
        base(0x74302C, 0.18, 0.05);
        stain(0x2B1A18, 0.5);
        for (int k = 0; k < 4; k++) {
            int x0 = k % 2 * 16, y0 = k / 2 * 16;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int edge = Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
                double middle = Math.max(0, 1 - Math.hypot(x - 7.5, y - 8) / 7);
                double f = edge == 0 ? 0.72 : edge == 1 ? (y < 8 ? 1.3 : 1.08) : edge == 2 ? 0.74 : 0.94 + middle * 0.3;   // piping, stitched seam, worn pale where people sit
                set(x0 + x, y0 + y, shade(get(x0 + x, y0 + y), f));
            }
            for (int x : new int[] {5, 10}) for (int y : new int[] {5, 10}) { set(x0 + x, y0 + y, 0x35161A); set(x0 + x, y0 + y - 1, shade(get(x0 + x, y0 + y - 1), 1.2)); }   // buttons
        }
        // Torn: foam coming out
        for (int i = 0; i < 8; i++) {
            int x = 20 + i, y = 11 - i / 2, h = i == 0 || i == 7 ? 1 : i < 3 ? 2 : 3;
            for (int q = 0; q < h; q++) set(x, y + q, shade(0xC0A568, 0.8 + rnd.nextDouble() * 0.35));
            set(x, y - 1, 0x3A1816);
            set(x, y + h, 0x4A1F1C);
        }
        // Taped crosswise
        for (int i = 3; i < 13; i++) for (int q = 0; q < 2; q++) { set(i, 16 + i + q - 1, shade(0x8E8E86, 0.85 + rnd.nextDouble() * 0.25)); if (i > 4 && i < 11) set(15 - i, 16 + i + q, shade(0x9B9B93, 0.85 + rnd.nextDouble() * 0.25)); }
        // Cigarette burns and a coffee ring
        for (int[] at : new int[][] {{20, 27}, {27, 20}, {22, 21}}) { set(at[0], at[1], 0x120C0B); set(at[0] + 1, at[1], 0x4A2A1E); }
        for (int y = 0; y < 7; y++) for (int x = 0; x < 7; x++) { double r = Math.hypot(x - 3, y - 3); if (r > 2.2 && r < 3.3) blend(22 + x, 22 + y, 0x1E100C, 0.5); }
    }
}
