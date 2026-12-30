package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A body cut in Blender and read from an .obj file, so that what a creature looks like is a model and not a sum of formulas. The files are in
 * assets/ships/models/entity, and tools/blender makes them; the .blend next to each one is what to open to change it.
 *
 * <p>What the file says, besides the shape: every object or group is a bone, whose name the creature's own class knows and moves ({@link #pose}); a face of the
 * material "glow" shines by itself, and one of a material whose name starts with "sheet" is seen from both sides. Three or four corners to a face. Plain Java:
 * the tools in tools/ read the same files without the game.
 */
public final class ObjModel {
    /** A corner: where it is at rest, where it is in the picture, and what bone carries it. */
    public record Vert(P at, float u, float v, String bone) {}

    public record Face(Vert[] corners, boolean glows, boolean sheet) {}

    private static final String FOLDER = "assets/ships/models/entity/";

    private final List<Face> faces = new ArrayList<>();

    /** The model of that name, from the mod's own files. */
    public static ObjModel of(String name) {
        try (InputStream in = open(name + ".obj")) {
            return new ObjModel(in);
        } catch (IOException e) {
            throw new UncheckedIOException("No model " + name, e);
        }
    }

    private static InputStream open(String file) throws IOException {
        InputStream in = ObjModel.class.getClassLoader().getResourceAsStream(FOLDER + file);
        if (in != null) return in;
        // Before a build, the tools read what Blender has just written
        Path path = Path.of("src/main/resources", FOLDER, file);
        return Files.newInputStream(path);
    }

    private ObjModel(InputStream in) throws IOException {
        List<P> points = new ArrayList<>();
        List<float[]> spots = new ArrayList<>();
        String bone = "body";
        boolean glows = false, sheet = false, named = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                line = line.strip();
                if (line.isEmpty() || line.charAt(0) == '#') continue;
                int space = line.indexOf(' ');
                if (space < 0) continue;
                String what = line.substring(0, space), rest = line.substring(space + 1).strip();
                switch (what) {
                    case "v" -> {
                        String[] n = rest.split("\\s+");
                        points.add(new P(Double.parseDouble(n[0]), Double.parseDouble(n[1]), Double.parseDouble(n[2])));
                    }
                    // The picture hangs the other way up from the one Blender shows
                    case "vt" -> {
                        String[] n = rest.split("\\s+");
                        spots.add(new float[] {Float.parseFloat(n[0]), 1 - Float.parseFloat(n[1])});
                    }
                    // An object is a bone; a group is one too, as long as the file has no objects: Blender writes a group for every material
                    case "o" -> {
                        bone = rest;
                        named = true;
                    }
                    case "g" -> {
                        if (!named) bone = rest;
                    }
                    case "usemtl" -> {
                        glows = rest.equals("glow");
                        sheet = rest.startsWith("sheet");
                    }
                    case "f" -> {
                        String[] corners = rest.split("\\s+");
                        if (corners.length < 3) break;
                        Vert[] v = new Vert[4];
                        for (int i = 0; i < 4; i++) v[i] = corner(corners[Math.min(i, corners.length - 1)], points, spots, bone);
                        faces.add(new Face(v, glows, sheet));
                        // More than four corners: the rest of the fan
                        for (int i = 4; i < corners.length; i++) {
                            Vert[] more = {v[0], corner(corners[i - 1], points, spots, bone), corner(corners[i], points, spots, bone), null};
                            more[3] = more[2];
                            faces.add(new Face(more, glows, sheet));
                        }
                    }
                    default -> {}
                }
            }
        }
        if (faces.isEmpty()) throw new IOException("Model with nothing in it");
    }

    private static Vert corner(String word, List<P> points, List<float[]> spots, String bone) {
        String[] part = word.split("/");
        int p = index(part[0], points.size());
        float[] uv = part.length > 1 && !part[1].isEmpty() ? spots.get(index(part[1], spots.size())) : new float[] {0, 0};
        return new Vert(points.get(p), uv[0], uv[1], bone);
    }

    private static int index(String word, int size) {
        int i = Integer.parseInt(word);
        return i > 0 ? i - 1 : size + i;
    }

    public List<Face> faces() {
        return faces;
    }

    /** What the body is made of, with every corner where that call puts it. Faces turned inside out by the move are turned back. */
    public ShipModel.Mesh pose(Function<Vert, P> move) {
        ShipModel.Mesh mesh = new ShipModel.Mesh();
        for (Face f : faces) {
            P[] p = new P[4];
            float[] uv = new float[8];
            for (int k = 0; k < 4; k++) {
                p[k] = move.apply(f.corners[k]);
                uv[k * 2] = f.corners[k].u;
                uv[k * 2 + 1] = f.corners[k].v;
            }
            P n = p[2].sub(p[0]).cross(p[3].sub(p[1]));
            double l = n.length();
            if (l < 1e-9) continue;
            mesh.quads.add(new ShipModel.Quad(p[0], p[1], p[2], p[3], uv, n.mul(1 / l), f.glows));
            if (f.sheet) mesh.quads.add(new ShipModel.Quad(p[3], p[2], p[1], p[0], new float[] {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]}, n.mul(-1 / l), f.glows));
        }
        return mesh;
    }
}
