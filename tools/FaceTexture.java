import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** The face that a friend has for whoever has lost their mind, over their own: no eyes, and a mouth down to the chest. Run: java tools/FaceTexture.java src/main/resources/assets/ships/textures/entity/face.png */
public class FaceTexture {
    private static final int S = 4;
    private static final BufferedImage img = new BufferedImage(64 * S, 64 * S, BufferedImage.TYPE_INT_ARGB);

    static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
        int c = 0;
        for (int s = 0; s <= 16; s += 8) c |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return c;
    }

    /** The front of the head, 8 by 8, there. */
    static void face(int u, int v) {
        Random rnd = new Random(4);
        for (int y = 0; y < 8 * S; y++) for (int x = 0; x < 8 * S; x++) {
            double dx = (x + 0.5) / S - 4, dy = (y + 0.5) / S, f = 0.88 + 0.2 * rnd.nextDouble();
            int c = mix(0xB9B4A4, 0x7E8580, Math.abs(dx) / 5 + dy / 20);
            double eye = Math.hypot((Math.abs(dx) - 1.9) / 1.25, (dy - 2.9) / 1.15), mouth = Math.hypot(dx / (1.5 + 0.1 * dy), (dy - 6.3) / 1.75);
            c = mix(c, 0x3A2529, 1.8 - eye);
            c = mix(c, 0x030203, (1.1 - eye) * 5);
            // It ran down from there
            if (dy > 3.3 && dy < 7 && Math.abs(Math.abs(dx) - 1.9 + 0.2 * Math.sin(dy * 2)) < 0.3) c = mix(c, 0x120A0B, 0.75);
            c = mix(c, 0x5C1E1C, 1.7 - mouth);
            c = mix(c, 0x050203, (1.08 - mouth) * 6);
            if (mouth < 1.05 && (dy < 5.35 || dy > 7.4) && x % 3 != 0) c = 0xC9BC93;
            int o = 0;
            for (int s = 0; s <= 16; s += 8) o |= (int) Math.clamp((c >> s & 255) * f, 0, 255) << s;
            img.setRGB(u * S + x, v * S + y, 0xFF000000 | o);
        }
    }

    public static void main(String[] args) throws Exception {
        face(8, 8);
        face(40, 8);
        ImageIO.write(img, "png", new File(args[0]));
    }
}
