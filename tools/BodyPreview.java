import dev.brunodev.ships.ObjModel;
import dev.brunodev.ships.ShipModel;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/**
 * Draws any creature cut in Blender, as it lies in its file, without the game: from the front, the side, behind and above.
 * Args: the name of the model, its texture, the picture to write.
 */
final class BodyPreview {
    private static final int W = 420, H = 480;
    private static final double[][] SHOTS = {{0, 0.1}, {70, 0.1}, {160, 0.1}, {30, 0.6}};

    public static void main(String[] args) throws Exception {
        shots(args[0], ObjModel.of(args[0]).pose(v -> v.at()), ImageIO.read(new File(args[1])), new File(args[2]));
    }

    /** The same four shots of any mesh at all, for whoever is working on one. */
    static void shots(String name, ShipModel.Mesh mesh, BufferedImage tex, File out0) throws Exception {
        double[] box = {1e9, 1e9, 1e9, -1e9, -1e9, -1e9};
        for (ShipModel.Quad q : mesh.quads) for (ShipModel.P p : new ShipModel.P[] {q.a(), q.b(), q.c(), q.d()}) {
            double[] at = {p.x(), p.y(), p.z()};
            for (int i = 0; i < 3; i++) {
                box[i] = Math.min(box[i], at[i]);
                box[i + 3] = Math.max(box[i + 3], at[i]);
            }
        }
        double size = Math.max(box[3] - box[0], Math.max(box[4] - box[1], box[5] - box[2]));
        double[] mid = {(box[0] + box[3]) / 2, (box[1] + box[4]) / 2, (box[2] + box[5]) / 2};
        BufferedImage out = new BufferedImage(W * SHOTS.length, H, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < SHOTS.length; i++) out.getGraphics().drawImage(draw(mesh, tex, SHOTS[i][0], SHOTS[i][1], size, mid), i * W, 0, null);
        ImageIO.write(out, "png", out0);
        System.out.println(name + ": " + mesh.quads.size() + " faces, " + Math.round(size * 100) / 100.0 + " blocks");
    }

    private static BufferedImage draw(ShipModel.Mesh mesh, BufferedImage tex, double yaw, double high, double size, double[] mid) {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) img.setRGB(x, y, 0x59636B - y / 14 * 0x010101);
        double[] depth = new double[W * H];
        Arrays.fill(depth, 1e9);
        double a = Math.toRadians(yaw), far = size * 2.2, eye = size * high, pitch = Math.atan2(eye, far), f = H * 0.78;
        for (ShipModel.Quad q : mesh.quads) {
            ShipModel.P[] p = {q.a(), q.b(), q.c(), q.d()};
            double[][] s = new double[4][];
            for (int i = 0; i < 4; i++) {
                double px = p[i].x() - mid[0], py = p[i].y() - mid[1], pz = p[i].z() - mid[2];
                double x = px * Math.cos(a) - pz * Math.sin(a), z = px * Math.sin(a) + pz * Math.cos(a);
                double d = Math.hypot(far, eye) - (z * Math.cos(pitch) + py * Math.sin(pitch)), up = py * Math.cos(pitch) - z * Math.sin(pitch);
                s[i] = new double[] {W / 2.0 + x * f / d, H / 2.0 - up * f / d, d, q.uv()[i * 2], q.uv()[i * 2 + 1]};
            }
            double light = q.glows() ? 1.15 : 0.62 + 0.38 * Math.max(0, q.normal().y() * 0.75 + (q.normal().z() * Math.cos(a) + q.normal().x() * Math.sin(a)) * 0.5 + q.normal().x() * 0.2);
            fill(img, depth, tex, light, s[0], s[1], s[2]);
            fill(img, depth, tex, light, s[0], s[2], s[3]);
        }
        return img;
    }

    private static void fill(BufferedImage img, double[] depth, BufferedImage tex, double light, double[] a, double[] b, double[] c) {
        double area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
        if (area >= 0) return;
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
