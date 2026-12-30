import dev.brunodev.ships.AnchovaBody;
import dev.brunodev.ships.ShipModel;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Draws Seu Anchova without the game: at rest, from the side, waving, happy, asleep on his feet and talking. Args: his texture, the picture. */
final class AnchovaPreview {
    private static final int W = 480, H = 560;

    public static void main(String[] args) throws Exception {
        BufferedImage tex = ImageIO.read(new File(args[0])), out = new BufferedImage(W * 3, H * 2, BufferedImage.TYPE_INT_RGB);
        AnchovaBody body = new AnchovaBody();
        Object[][] shots = {{new AnchovaBody.Look(10, 0, 0, 0, 0, 0, 0), 0.0, 1.6}, {new AnchovaBody.Look(30, 0, 0, 0, 0, 0, 0), 70.0, 1.6}, {new AnchovaBody.Look(33, 1, 0, 0.3, 0, 0.2, 0), 25.0, 1.9},
            {new AnchovaBody.Look(3, 0, 1, 0, 0, 0, -0.1), -20.0, 1.5}, {new AnchovaBody.Look(20, 0, 0, 0, 1, 0.3, 0.15), 150.0, 2.2}, {new AnchovaBody.Look(2, 0, 0, 1, 0, 0, 0), 12.0, 1.45}};
        for (int i = 0; i < shots.length; i++) {
            BufferedImage img = draw(body.pose((AnchovaBody.Look) shots[i][0]), tex, (double) shots[i][1], (double) shots[i][2], i == 5 ? 2.0 : 4.6);
            out.getGraphics().drawImage(img, i % 3 * W, i / 3 * H, null);
        }
        ImageIO.write(out, "png", new File(args[1]));
        System.out.println(body.pose((AnchovaBody.Look) shots[0][0]).quads.size() + " faces");
    }

    private static BufferedImage draw(ShipModel.Mesh mesh, BufferedImage tex, double yaw, double eye, double far) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) img.setRGB(x, y, 0x59636B - y / 14 * 0x010101);
        double[] depth = new double[W * H];
        Arrays.fill(depth, 1e9);
        double a = Math.toRadians(yaw), aim = far < 3 ? 1.75 : 1.3, pitch = Math.atan2(eye - aim, far), f = H * 0.8 * (far < 3 ? 1 : 1.35);
        for (ShipModel.Quad q : mesh.quads) {
            ShipModel.P[] p = {q.a(), q.b(), q.c(), q.d()};
            double[][] s = new double[4][];
            for (int i = 0; i < 4; i++) {
                double x = p[i].x() * Math.cos(a) - p[i].z() * Math.sin(a), z = p[i].x() * Math.sin(a) + p[i].z() * Math.cos(a), y = p[i].y() - aim;
                double d = Math.hypot(far, eye - aim) - (z * Math.cos(pitch) + y * Math.sin(pitch)), up = y * Math.cos(pitch) - z * Math.sin(pitch);
                s[i] = new double[] {W / 2.0 + x * f / d, H / 2.0 - up * f / d, d, q.uv()[i * 2], q.uv()[i * 2 + 1]};
            }
            double light = q.glows() ? 1.15 : 0.62 + 0.38 * Math.max(0, q.normal().y() * 0.75 + (q.normal().z() * Math.cos(a) + q.normal().x() * Math.sin(a)) * 0.5 + q.normal().x() * 0.2);
            fill(img, depth, tex, light, s[0], s[1], s[2]);
            fill(img, depth, tex, light, s[0], s[2], s[3]);
        }
        return img;
    }

    static void fill(BufferedImage img, double[] depth, BufferedImage tex, double light, double[] a, double[] b, double[] c) {
        double area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
        if (area >= 0) return;   // the game does not draw what looks away either
        for (int y = (int) Math.max(0, Math.min(a[1], Math.min(b[1], c[1]))); y <= Math.min(img.getHeight() - 1, Math.max(a[1], Math.max(b[1], c[1]))); y++) {
            for (int x = (int) Math.max(0, Math.min(a[0], Math.min(b[0], c[0]))); x <= Math.min(img.getWidth() - 1, Math.max(a[0], Math.max(b[0], c[0]))); x++) {
                double v = ((x + 0.5 - a[0]) * (c[1] - a[1]) - (y + 0.5 - a[1]) * (c[0] - a[0])) / area, w = ((b[0] - a[0]) * (y + 0.5 - a[1]) - (b[1] - a[1]) * (x + 0.5 - a[0])) / area, u = 1 - v - w;
                if (u < -1e-9 || v < -1e-9 || w < -1e-9) continue;
                double k = 1 / (u / a[2] + v / b[2] + w / c[2]);
                if (k >= depth[y * img.getWidth() + x]) continue;
                depth[y * img.getWidth() + x] = k;
                double tu = k * (u * a[3] / a[2] + v * b[3] / b[2] + w * c[3] / c[2]), tv = k * (u * a[4] / a[2] + v * b[4] / b[2] + w * c[4] / c[2]);
                int t = tex.getRGB((int) Math.clamp(tu * tex.getWidth(), 0, tex.getWidth() - 1), (int) Math.clamp(tv * tex.getHeight(), 0, tex.getHeight() - 1)), o = 0;
                for (int s = 0; s <= 16; s += 8) o |= (int) Math.min(255, (t >> s & 255) * light) << s;
                img.setRGB(x, y, o);
            }
        }
    }
}
