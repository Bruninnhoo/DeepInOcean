import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.brunodev.ships.AnchovaBody;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.world.SeaMap;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Draws the old port as the test open_sea generated it, and a chart of the sea, without the game.
 * Args: port_dump.txt, folder of our assets (assets/ships), the game's jar, folder for the images, optionally the names of some.
 */
final class PortPreview {
    private static final int X0 = -140, Y0 = 50, Z0 = -76, NX = 169, NY = 73, NZ = 153, W = 1280, H = 720;
    private static final short[] GRID = new short[NX * NY * NZ];
    /** One box of a block's model. faces: down, up, north, south, west, east; uv: u0 v0 u1 v1 in pixels; turn: around the middle of the block, in radians. */
    private record Box(double[] from, double[] to, BufferedImage[] faces, double[][] uv, boolean[] green, double turn) {}

    private static String[] names;
    private static List<List<Box>> shapes;
    private static final Map<String, BufferedImage> TEXTURES = new HashMap<>();
    private static File ours;
    private static ZipFile jar;
    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
    private static final double[] SUN = {0.55, 0.68, 0.48};

    public static void main(String[] args) throws Exception {
        if (args.length > 3) {
            ours = new File(args[1]);
            jar = new ZipFile(args[2]);
            port(args);
            if (args.length == 4) ice(args);
        }
        if (args.length < 5) chart(new File(args[args.length - 1], "mapa_mar.png"));
    }

    private static void port(String[] args) throws Exception {
        List<String> lines = Files.readAllLines(Path.of(args[0]));
        int gap = lines.indexOf("");
        load(lines.subList(0, gap));
        for (String line : lines.subList(gap + 1, lines.size())) {
            String[] p = line.split(" ");
            int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), z = Integer.parseInt(p[2]);
            GRID[index(x - X0, y - Y0, z - Z0)] = (short) (Integer.parseInt(p[3]) + 1);
        }
        Object[][] shots = {{"porto_mar", 34.0, 84.0, -46.0, -30.0, 67.0, 4.0, 72.0}, {"porto_cais", -9.0, 67.0, 9.0, -17.0, 67.5, -24.0, 85.0}, {"porto_loja", -8.0, 66.9, -14.2, -20.0, 66.6, -15.4, 80.0},
            {"porto_cima", -14.0, 122.0, 66.0, -52.0, 62.0, 2.0, 80.0}, {"porto_farol", -26.0, 74.0, 34.0, -84.0, 86.0, 0.0, 75.0}, {"porto_pier", 14.0, 72.0, 68.0, -20.0, 65.0, 38.0, 75.0}, {"porto_balanca", -8.5, 67.3, -0.5, -13.0, 65.8, -4.0, 80.0}, {"porto_balanca_perto", -10.0, 66.9, -0.6, -11.6, 65.4, -1.6, 60.0}, {"porto_armadilhas", -7.6, 67.0, 12.0, -10.8, 65.6, 15.2, 75.0}, {"porto_cabeco", -11.8, 67.2, 9.6, -9.4, 65.4, 6.6, 75.0}, {"porto_rede", -8.4, 67.0, -13.8, -11.5, 65.6, -18.0, 75.0},
            {"porto_norte", 12.0, 74.0, -64.0, -22.0, 67.0, -26.0, 75.0}};
        for (Object[] s : shots) if (args.length < 5 || List.of(args).subList(4, args.length).contains(s[0]))
            ImageIO.write(draw((double) s[1], (double) s[2], (double) s[3], (double) s[4], (double) s[5], (double) s[6], (double) s[7], true), "png", new File(args[3], s[0] + ".png"));
    }

    /** One of the bigger icebergs, and a rock. */
    private static void ice(String[] args) throws Exception {
        load(List.of("Block{minecraft:packed_ice}", "Block{minecraft:snow_block}", "Block{minecraft:stone}", "Block{minecraft:water}"));
        SeaMap sea = new SeaMap(2026);
        for (boolean rock : new boolean[] {false, true}) {
            SeaMap.Obstacle o = sea.obstacles(-1500, -1500, 1500, 1500).stream().filter(b -> b.rock() == rock).max(java.util.Comparator.comparingDouble(SeaMap.Obstacle::r)).orElseThrow();
            java.util.Arrays.fill(GRID, (short) 0);
            for (int x = 0; x < NX; x++) for (int z = 0; z < NZ; z++) {
                double px = o.x() + x - NX / 2.0, pz = o.z() + z - NZ / 2.0, t = o.top(px, pz);
                for (int y = 0; y < SeaMap.WATER + 1 - Y0; y++) GRID[index(x, y, z)] = 4;
                for (int y = 0; o.depth(px, pz) > 0 && y <= SeaMap.WATER - Y0 + (int) Math.floor(t); y++) GRID[index(x, y, z)] = (short) (rock ? 3 : y == SeaMap.WATER - Y0 + (int) Math.floor(t) && t > 2 ? 2 : 1);
            }
            ImageIO.write(draw(X0 + NX / 2.0 + 45, 72, Z0 + NZ / 2.0 + 25, X0 + NX / 2.0, 69, Z0 + NZ / 2.0, 70, false), "png", new File(args[3], rock ? "rochedo.png" : "iceberg.png"));
        }
    }

    // ---- models, the way the game reads them ----

    private static byte[] read(String kind, String id, String end) throws Exception {
        String space = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft", path = id.substring(id.indexOf(':') + 1);
        if (space.equals("ships")) return Files.readAllBytes(new File(ours, kind + "/" + path + end).toPath());
        var entry = jar.getEntry("assets/minecraft/" + kind + "/" + path + end);
        if (entry == null) throw new IllegalStateException("no " + kind + " " + id);
        return jar.getInputStream(entry).readAllBytes();
    }

    private static JsonObject json(String kind, String id) throws Exception {
        return JsonParser.parseString(new String(read(kind, id, ".json"), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static void load(List<String> states) throws Exception {
        names = states.toArray(String[]::new);
        shapes = new java.util.ArrayList<>();
        for (String state : names) {
            String id = state.replaceAll("Block\\{(.*?)\\}.*", "$1");
            List<Box> boxes = new java.util.ArrayList<>();
            shapes.add(boxes);
            if (id.endsWith(":water")) continue;
            if (id.endsWith("_sign")) {
                BufferedImage planks = texture("minecraft:block/spruce_planks");
                boxes.add(turned(new Box(new double[] {0, 4.5, 14}, new double[] {16, 12.5, 16}, new BufferedImage[] {planks, planks, planks, planks, planks, planks}, new double[6][], new boolean[6], 0), facing(state)));
                continue;
            }
            Map<String, String> values = new HashMap<>();
            if (state.contains("[")) for (String v : state.substring(state.indexOf('[') + 1, state.lastIndexOf(']')).split(",")) values.put(v.split("=")[0], v.split("=")[1]);
            JsonObject json = json("blockstates", id);
            if (json.has("variants")) for (var e : json.getAsJsonObject("variants").entrySet()) {
                boolean fits = true;
                for (String v : e.getKey().split(",")) if (!v.isEmpty()) fits &= v.split("=")[1].equals(values.get(v.split("=")[0]));
                if (fits) model(boxes, e.getValue());
            } else for (JsonElement part : json.getAsJsonArray("multipart")) {
                JsonObject p = part.getAsJsonObject();
                boolean fits = true;
                if (p.has("when")) for (var e : p.getAsJsonObject("when").entrySet()) fits &= !e.getValue().isJsonPrimitive() || List.of(e.getValue().getAsString().split("\\|")).contains(values.get(e.getKey()));
                if (fits) model(boxes, p.get("apply"));
            }
        }
    }

    private static int facing(String state) {
        return state.contains("facing=east") ? 1 : state.contains("facing=south") ? 2 : state.contains("facing=west") ? 3 : 0;
    }

    private static void model(List<Box> out, JsonElement variant) throws Exception {
        JsonObject v = (variant.isJsonArray() ? variant.getAsJsonArray().get(0) : variant).getAsJsonObject();
        Map<String, String> textures = new HashMap<>();
        com.google.gson.JsonArray elements = null;
        String id = v.get("model").getAsString();
        while (id != null) {
            JsonObject m = json("models", id);
            if (m.has("textures")) for (var t : m.getAsJsonObject("textures").entrySet()) textures.putIfAbsent(t.getKey(), t.getValue().isJsonObject() ? t.getValue().getAsJsonObject().get("sprite").getAsString() : t.getValue().getAsString());
            if (elements == null && m.has("elements")) elements = m.getAsJsonArray("elements");
            id = m.has("parent") ? m.get("parent").getAsString() : null;
            if (id != null && id.contains("builtin")) id = null;
        }
        for (JsonElement e : elements == null ? new com.google.gson.JsonArray() : elements) {
            JsonObject o = e.getAsJsonObject();
            double[] from = numbers(o.get("from")), to = numbers(o.get("to"));
            Box box = new Box(from, to, new BufferedImage[6], new double[6][], new boolean[6], o.has("rotation") ? Math.toRadians(o.getAsJsonObject("rotation").get("angle").getAsDouble()) : 0);
            for (int i = 0; i < 6; i++) {
                JsonObject face = o.getAsJsonObject("faces").getAsJsonObject(SIDES[i]);
                if (face == null) continue;
                String t = face.get("texture").getAsString();
                while (t.startsWith("#")) t = textures.get(t.substring(1));
                box.faces[i] = texture(t);
                if (face.has("uv")) box.uv[i] = numbers(face.get("uv"));
                box.green[i] = face.has("tintindex");
            }
            out.add(turned(box, v.has("y") ? v.get("y").getAsInt() / 90 : 0));
        }
    }

    private static Box turned(Box b, int quarters) {
        for (int i = 0; i < quarters; i++) {
            double[] f = b.from, t = b.to;
            BufferedImage[] c = b.faces;
            double[][] uv = b.uv;
            boolean[] g = b.green;
            b = new Box(new double[] {16 - t[2], f[1], f[0]}, new double[] {16 - f[2], t[1], t[0]}, new BufferedImage[] {c[0], c[1], c[4], c[5], c[3], c[2]}, new double[][] {uv[0], uv[1], uv[4], uv[5], uv[3], uv[2]}, new boolean[] {g[0], g[1], g[4], g[5], g[3], g[2]}, b.turn);
        }
        return b;
    }

    private static double[] numbers(JsonElement e) {
        double[] n = new double[e.getAsJsonArray().size()];
        for (int i = 0; i < n.length; i++) n[i] = e.getAsJsonArray().get(i).getAsDouble();
        return n;
    }

    private static BufferedImage texture(String id) throws Exception {
        if (TEXTURES.containsKey(id)) return TEXTURES.get(id);
        BufferedImage raw = ImageIO.read(new java.io.ByteArrayInputStream(read("textures", id, ".png"))), img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        img.getGraphics().drawImage(raw, 0, 0, null);
        TEXTURES.put(id, img);
        return img;
    }

    private static int index(int x, int y, int z) {
        return (x * NY + y) * NZ + z;
    }

    private static BufferedImage draw(double ex, double ey, double ez, double tx, double ty, double tz, double fov, boolean keeper) throws Exception {
        double dx = tx - ex, dy = ty - ey, dz = tz - ez, l = Math.sqrt(dx * dx + dy * dy + dz * dz), h = Math.hypot(dx, dz), f = W / 2.0 / Math.tan(Math.toRadians(fov) / 2);
        double[] fw = {dx / l, dy / l, dz / l}, right = {-dz / h, 0, dx / h}, up = {-fw[1] * dx / h, h / l, -fw[1] * dz / h};
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        double[] depth = new double[W * H];
        IntStream.range(0, H).parallel().forEach(py -> {
            for (int px = 0; px < W; px++) {
                double[] d = new double[3];
                for (int i = 0; i < 3; i++) d[i] = fw[i] * f + right[i] * (px + 0.5 - W / 2.0) - up[i] * (py + 0.5 - H / 2.0);
                double n = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
                for (int i = 0; i < 3; i++) d[i] /= n;
                double[] e = {ex - X0, ey - Y0, ez - Z0}, far = {1e9};
                int color = ray(e, d, far, false);
                depth[py * W + px] = far[0] * f / n;
                img.setRGB(px, py, color);
            }
        });
        if (keeper) keeper(img, depth, new double[] {ex, ey, ez}, fw, right, up, f);
        return img;
    }

    /** Seu Anchova behind his counter. */
    private static void keeper(BufferedImage img, double[] depth, double[] eye, double[] fw, double[] right, double[] up, double f) throws Exception {
        BufferedImage skin = ImageIO.read(new File(ours, "textures/entity/anchova.png"));
        for (ShipModel.Quad q : new AnchovaBody().pose(new AnchovaBody.Look(34, 1, 0, 0.4, 0, 0.1, 0)).quads) {
            double[][] s = new double[4][];
            ShipModel.P[] p = {q.a(), q.b(), q.c(), q.d()};
            for (int i = 0; i < 4; i++) {
                double[] d = {-15 + 0.5 + p[i].z() - eye[0], SeaMap.WATER + 3 + p[i].y() - eye[1], -15 + 0.5 - p[i].x() - eye[2]};
                double z = d[0] * fw[0] + d[1] * fw[1] + d[2] * fw[2];
                s[i] = new double[] {W / 2.0 + (d[0] * right[0] + d[2] * right[2]) * f / z, H / 2.0 - (d[0] * up[0] + d[1] * up[1] + d[2] * up[2]) * f / z, z, q.uv()[i * 2], q.uv()[i * 2 + 1]};
            }
            if (s[0][2] < 0.2) continue;
            double light = q.glows() ? 1.15 : 0.6 + 0.3 * Math.max(0, q.normal().y() * 0.7 + q.normal().z() * 0.6);
            AnchovaPreview.fill(img, depth, skin, light, s[0], s[1], s[2]);
            AnchovaPreview.fill(img, depth, skin, light, s[0], s[2], s[3]);
        }
    }

    /** What is seen there; far[0]: how far away. shadow: only whether something is in the way of the sun, 0 or 1. */
    private static int ray(double[] e, double[] d, double[] far, boolean shadow) {
        int[] c = {(int) Math.floor(e[0]), (int) Math.floor(e[1]), (int) Math.floor(e[2])}, size = {NX, NY, NZ};
        double[] next = new double[3], step = new double[3];
        for (int i = 0; i < 3; i++) {
            step[i] = Math.abs(1 / d[i]);
            next[i] = (d[i] > 0 ? c[i] + 1 - e[i] : e[i] - c[i]) * step[i];
        }
        while (true) {
            boolean in = true;
            for (int i = 0; i < 3; i++) in &= c[i] >= 0 && c[i] < size[i];
            if (in) {
                int id = GRID[index(c[0], c[1], c[2])];
                if (id > 0) {
                    int color = hit(id - 1, c, e, d, far, shadow);
                    if (color != 0) return color;
                }
            } else for (int i = 0; i < 3; i++) if (c[i] < 0 && d[i] < 0 || c[i] >= size[i] && d[i] > 0) {
                if (shadow) return 0;
                // Outside of what was saved: open sea and sky
                double t = d[1] < 0 ? (SeaMap.WATER + 0.9 - Y0 - e[1]) / d[1] : 1e9;
                return t < 900 && t > 0 ? fog(0xFF2C5468, t) : 0xFFA9BAC6;
            }
            int a = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
            next[a] += step[a];
            c[a] += d[a] > 0 ? 1 : -1;
        }
    }

    private static int hit(int id, int[] c, double[] eye, double[] way, double[] far, boolean shadow) {
        if (names[id].contains("minecraft:water")) {
            double t = way[1] < 0 ? Math.max(0, (c[1] + 0.89 - eye[1]) / way[1]) : 0;
            if (shadow) return 0;
            far[0] = t;
            return fog(0xFF2C5468, t);
        }
        List<Box> boxes = shapes.get(id);
        double best = 1e9;
        int found = 0, face = 0;
        for (Box b : boxes) {
            double near = -1e9, out = 1e9;
            int axis = -1;
            // A box that is turned: turn whoever looks at it instead
            double cos = Math.cos(b.turn), sin = Math.sin(b.turn), ox = eye[0] - c[0] - 0.5, oz = eye[2] - c[2] - 0.5;
            double[] e = b.turn == 0 ? eye : new double[] {c[0] + 0.5 + ox * cos - oz * sin, eye[1], c[2] + 0.5 + ox * sin + oz * cos}, d = b.turn == 0 ? way : new double[] {way[0] * cos - way[2] * sin, way[1], way[0] * sin + way[2] * cos};
            for (int i = 0; i < 3; i++) {
                double t0 = (c[i] + b.from[i] / 16 - e[i]) / d[i], t1 = (c[i] + b.to[i] / 16 - e[i]) / d[i];
                if (t0 > t1) { double t = t0; t0 = t1; t1 = t; }
                if (t0 > near) { near = t0; axis = i; }
                out = Math.min(out, t1);
            }
            if (near > out + 1e-9 || near < 1e-6 || near >= best) continue;
            int side = axis == 1 ? d[1] < 0 ? 1 : 0 : axis == 2 ? d[2] > 0 ? 2 : 3 : d[0] > 0 ? 4 : 5;
            BufferedImage img = b.faces[side];
            if (img == null) continue;
            double x = (e[0] + d[0] * near - c[0]) * 16, y = (e[1] + d[1] * near - c[1]) * 16, z = (e[2] + d[2] * near - c[2]) * 16, u = axis == 0 ? side == 4 ? z : 16 - z : side == 2 ? 16 - x : x, v = axis == 1 ? z : 16 - y;
            if (b.uv[side] != null) {
                double[] r = b.uv[side];
                double fu = axis == 0 ? (z - b.from[2]) / (b.to[2] - b.from[2]) : (x - b.from[0]) / (b.to[0] - b.from[0]), fv = axis == 1 ? (z - b.from[2]) / (b.to[2] - b.from[2]) : (b.to[1] - y) / (b.to[1] - b.from[1]);
                u = r[0] + (r[2] - r[0]) * (side == 2 || side == 5 ? 1 - fu : fu);
                v = r[1] + (r[3] - r[1]) * fv;
            }
            int color = img.getRGB((int) Math.clamp(u, 0, 15), (int) Math.clamp(v, 0, 15));
            if (color >>> 24 < 100) continue;
            best = near;
            face = side;
            found = b.green[side] ? names[id].contains("leaves") ? tint(color, 0.36, 0.55, 0.36) : tint(color, 0.5, 0.68, 0.42) : color;
        }
        if (found == 0) return 0;
        if (shadow) return 1;
        far[0] = best;
        boolean glows = names[id].contains("port_lamp") || names[id].contains("lit_window") || names[id].contains("string_lights");
        double light = glows ? 1.08 : new double[] {0.5, 1, 0.68, 0.82, 0.62, 0.86}[face];
        if (!glows) {
            double[] at = new double[3];
            for (int i = 0; i < 3; i++) at[i] = eye[i] + way[i] * (best - 0.003);
            double facing = new double[] {-SUN[1], SUN[1], -SUN[2], SUN[2], -SUN[0], SUN[0]}[face];
            if (facing <= 0 || ray(at, SUN, new double[1], true) != 0) light *= 0.72;
        }
        return fog(tint(found, light, light, light), best);
    }

    private static int tint(int c, double r, double g, double b) {
        return 0xFF000000 | (int) Math.min(255, (c >> 16 & 255) * r) << 16 | (int) Math.min(255, (c >> 8 & 255) * g) << 8 | (int) Math.min(255, (c & 255) * b);
    }

    private static int fog(int c, double t) {
        double k = 1 - Math.exp(-t / 420);
        int out = 0xFF000000;
        for (int s = 0; s < 24; s += 8) out |= (int) ((c >> s & 255) * (1 - k) + (0xA9BAC6 >> s & 255) * k) << s;
        return out;
    }

    // ---- the chart ----

    private static void chart(File file) throws Exception {
        int reach = 1200, size = 1200;
        double scale = size / 2.0 / reach;
        SeaMap sea = new SeaMap(2026);
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) img.setRGB(x, y, sea.ground((int) ((x - size / 2) / scale), (int) ((y - size / 2) / scale)) > SeaMap.WATER ? 0xFF7C8A5A : 0xFF27495A);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        for (SeaMap.School s : sea.schools(0, 0, 1700, 0)) {
            g.setColor(new Color(0x7040E080, true));
            disc(g, size, scale, s.x(), s.z(), s.r());
            g.setColor(Color.WHITE);
            g.drawString(Math.round(s.kilos()) + " kg", (float) (size / 2 + s.x() * scale - 18), (float) (size / 2 + s.z() * scale + 4));
        }
        for (SeaMap.Obstacle o : sea.obstacles(-reach, -reach, reach, reach)) {
            g.setColor(o.rock() ? new Color(0x4A4A4A) : new Color(0xEAF6FF));
            disc(g, size, scale, o.x(), o.z(), Math.max(4, o.r()));
        }
        g.setColor(new Color(0xFFD040));
        disc(g, size, scale, 0, 0, 14);
        g.setColor(new Color(0x60FFFFFF, true));
        for (int r = 250; r <= 1000; r += 250) {
            int p = (int) (r * scale);
            g.drawOval(size / 2 - p, size / 2 - p, 2 * p, 2 * p);
            g.drawString(r + " m", size / 2 + 4, size / 2 - p - 4);
        }
        ImageIO.write(img, "png", file);
        // How far the first fish are, for many seas
        double worst = 0, sum = 0;
        int most = 0, crowded = 0, n = 400;
        Map<Integer, Integer> count = new HashMap<>();
        for (int seed = 0; seed < n; seed++) {
            SeaMap m = new SeaMap(seed * 7919L);
            double best = m.schools(0, 0, 3000, seed * 1000L).stream().mapToDouble(s -> Math.hypot(s.x(), s.z()) - s.r()).min().orElse(1e9);
            worst = Math.max(worst, best);
            sum += best;
            int near = m.schools(0, 0, 520, seed * 1000L).size();
            count.merge(near, 1, Integer::sum);
            for (SeaMap.Obstacle o : m.obstacles(-160, -160, 160, 160)) if (Math.hypot(o.x(), o.z()) - o.r() * 1.3 < 130) crowded++;
        }
        System.out.printf("nearest school: %.0f m on average, %.0f at worst; on the port's sonar (count: seas) %s; obstacles in the harbor %d%n", sum / n, worst, count, crowded);
    }

    private static void disc(Graphics2D g, int size, double scale, double x, double z, double r) {
        g.fill(new java.awt.geom.Ellipse2D.Double(size / 2.0 + (x - r) * scale, size / 2.0 + (z - r) * scale, 2 * r * scale, 2 * r * scale));
    }
}
