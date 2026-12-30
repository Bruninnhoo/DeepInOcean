import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The wrong fish, see IntrusoBody, and what one sees with the octopus on the face. Run: java tools/IntrusoTexture.java src/main/resources/assets/ships/textures */
public class IntrusoTexture {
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

    static double cloud(double x, double y, int seed) {
        return noise(x, y, seed) * 0.55 + noise(x * 2, y * 2, seed + 1) * 0.3 + noise(x * 4, y * 4, seed + 2) * 0.15;
    }

    static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
        int c = 0;
        for (int s = 0; s <= 16; s += 8) c |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return c;
    }

    static int shade(int c, double f) {
        int o = 0;
        for (int s = 0; s <= 16; s += 8) o |= (int) Math.clamp((c >> s & 255) * f, 0, 255) << s;
        return o;
    }

    /** Skin of the octopus: reddish brown, with paler warts and dark nets between them. */
    static int skin(double x, double y) {
        int c = mix(0x5C3B3A, 0x33232A, cloud(x / 13, y / 13, 41) * 1.5 - 0.3);
        double net = 1;
        for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
            int u = (int) Math.floor(x / 7) + i, v = (int) Math.floor(y / 7) + j;
            net = Math.min(net, Math.hypot(x / 7 - u - hash(u, v, 5), y / 7 - v - hash(u, v, 6)));
        }
        c = mix(c, 0x86695A, 1.1 - net * 3.4);
        return shade(mix(c, 0x1B1016, (net - 0.55) * 1.8), 0.85 + 0.3 * noise(x, y, 8));
    }

    /** A sucker: a pale ring with a dark middle. r: 1 at its edge. */
    static int sucker(int c, double r) {
        if (r > 1.12) return c;
        c = mix(c, 0x4A2E30, 1);
        if (r < 1) c = mix(0xA08C7C, 0x7A5E56, Math.abs(r - 0.76) * 4);
        return r < 0.45 ? mix(0x40161C, 0x7E4440, r * 1.8) : c;
    }

    public static void main(String[] args) throws Exception {
        BufferedImage img = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) {
            int c;
            if (x < 128 && y < 128) {
                double v = y / 115.0;   // from the back to the belly
                if (y >= 116) c = x < 64 ? 0xAFA283 : x < 104 ? 0x7A5B48 : 0x2A0E12;   // spikes, lips, throat
                else {
                    c = mix(0x5B5230, 0x7F7146, cloud(x / 18.0, y / 18.0, 1));
                    double spots = cloud(x / 9.0, y / 9.0, 14);
                    c = mix(c, 0x231F16, Math.clamp((spots - 0.53) * 12, 0, 1) * Math.clamp((0.62 - v) * 6, 0, 1));
                    c = mix(c, 0xA39A7E, Math.clamp((v + 0.1 * cloud(x / 10.0, y / 10.0, 4) - 0.6) * 7, 0, 1));
                }
                c = shade(c, 0.88 + 0.22 * noise(x / 1.5, y / 1.5, 3));
            } else if (y < 64) {
                double u = (x - 128) / 128.0, a = y / 64.0, low = 1 - Math.abs(a - 0.5) * 2;   // the belly is in the middle
                c = mix(0x20292A, 0x39443A, cloud(x / 12.0, y / 9.0, 20));
                c = mix(c, 0x161C1E, Math.clamp((cloud(x / 7.0, y / 7.0, 22) - 0.52) * 9, 0, 1) * 0.8);
                c = mix(c, 0x7D7051, Math.clamp((low + 0.12 * noise(x / 6.0, y / 6.0, 24) - 0.72) * 8, 0, 1));
                // A row of pale dots along each side
                double d = Math.hypot((x % 9) - 4.5, (Math.abs(a - 0.5) - 0.22) * 64);
                c = mix(c, 0x7FB8AE, Math.clamp(2.2 - d, 0, 1) * (u > 0.12 ? 0.9 : 0));
                c = shade(c, 0.85 + 0.3 * noise(x / 1.3, y / 1.3, 25));
            } else if (y < 96) {
                double ray = Math.abs(Math.sin((y - 64) * 0.62));
                c = shade(mix(0x66573A, 0x2E2A20, (x - 128) / 128.0), 0.7 + 0.45 * ray);
            } else if (y < 128) c = mix(0xF4FFFF, 0x7FD8FF, Math.abs(y - 111.5) / 16);
            else if (x < 128) c = skin(x, y);
            else if (x < 192) {
                // Under an arm: two rows, smaller towards the tip
                double w = (x - 128) / 64.0, t = (y - 128) / 128.0;
                c = mix(0x8A6A60, 0x5E4040, cloud(x / 10.0, y / 10.0, 30));
                for (int s = 0; s < 2; s++) c = sucker(c, Math.hypot((w - 0.27 - s * 0.46) * 5.2, ((t * 9 + s * 0.5) % 1 - 0.5) * 2.5));
            } else {
                double dx = (x - 223.5) / 32, dy = (y % 64 - 31.5) / 32, r = Math.hypot(dx, dy), t = r * 1.7;
                if (y < 192) {
                    c = t < 0.42 ? 0x07070A : t < 0.78 ? mix(0xB08A34, 0x5E3A16, (t - 0.42) * 3) : t < 0.86 ? 0x3A2510 : 0x8B8270;
                    if (Math.hypot(dx + 0.12, dy + 0.13) < 0.05) c = 0xC8C4B4;
                } else {
                    // A bar for a pupil
                    c = t < 0.85 ? mix(0xA88C46, 0x5C4220, noise(Math.atan2(dy, dx) * 9 + 40, t * 4, 33)) : mix(0x6E2A26, 0x44161C, t - 0.85);
                    if (Math.pow(Math.abs(dx) / 0.36, 4) + Math.pow(Math.abs(dy) / 0.1, 2) < 1) c = 0x08050A;
                    if (Math.hypot(dx + 0.17, dy + 0.2) < 0.06) c = 0xB8AE98;
                }
            }
            img.setRGB(x, y, 0xFF000000 | c);
        }
        ImageIO.write(img, "png", new File(args[0], "entity/intruso.png"));

        // From below: arms from the middle outwards, full of suckers, and hardly anything between them
        int w = 640, h = 360;
        BufferedImage face = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double dx = (x - w * 0.5) / h, dy = (y - h * 0.54) / h, r = Math.hypot(dx, dy), a = Math.atan2(dy, dx) + 0.55 * Math.sin(r * 3.4) * r;
            double turn = a / (2 * Math.PI) * 8 + 8.3, arm = turn - Math.floor(turn) - 0.5;
            // Across an arm, 1 at its edge; near the mouth they grow together
            double wide = Math.clamp(0.50 - 0.24 * Math.max(0, r - 0.22), 0.2, 0.5), across = Math.abs(arm) / wide;
            int c, alpha = 255;
            if (across < 1 || r < 0.24) {
                c = mix(0xB5776A, 0x7C3E3E, cloud(x / 26.0, y / 26.0, 50) * 1.2 - 0.1);
                c = shade(c, 1.05 - 0.6 * Math.pow(Math.min(1, across), 4) * Math.clamp((r - 0.12) * 6, 0, 1));
                double along = Math.log(Math.max(0.05, r) / 0.13) * 5.2, size = Math.max(0.05, r) * 2 * Math.PI / 8;
                if (r > 0.15) for (int s = -1; s <= 1; s += 2) {
                    double q = along + (s > 0 ? 0.5 : 0) + Math.floor(turn) * 0.37;
                    q = (q - Math.floor(q) - 0.5) * Math.max(0.05, r) / 5.2;
                    c = sucker(c, Math.hypot(q, (arm - s * wide * 0.42) * size) / (size * wide * 0.3));
                }
                // Its beak
                if (r < 0.075) c = mix(0x120A0C, 0x3A1E1C, r * 13);
                if (r < 0.05) c = Math.abs(dy + 0.35 * Math.abs(dx) - 0.008) < 0.005 ? 0x000000 : mix(0x2B211C, 0x6A5340, noise(x / 3.0, y / 9.0, 60));
            } else {
                // A little light between two arms
                double gap = Math.clamp((across - 1) * 5, 0, 1);
                c = 0x140609;
                alpha = (int) (255 - 95 * gap);
            }
            c = shade(c, 0.62 * (1 - 0.35 * r) * (0.9 + 0.2 * noise(x / 2.0, y / 2.0, 61)));
            face.setRGB(x, y, alpha << 24 | c);
        }
        ImageIO.write(face, "png", new File(args[0], "gui/polvo.png"));
    }
}
