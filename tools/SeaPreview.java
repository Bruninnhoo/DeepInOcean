import dev.brunodev.ships.SheetBody;
import dev.brunodev.ships.ShipModel;
import dev.brunodev.ships.Waves;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;

/**
 * Pictures of the sea made by the very shaders that the game uses, on the graphics card but without the game or a window.
 * Args: assets folder, assets folder of Minecraft, folder for the images, and names of the pictures wanted: all without any.
 * Before that it asks the graphics card for the height of the ship's wake, and compares it with Waves.
 */
final class SeaPreview {
    private static final int W = 1600, H = 900, S = 2, REACH = 150, ATLAS = 512;
    private static String ours, game;

    // terrain.vsh with vertices from a plain grid instead of the game's own buffers
    private static final String SEA = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        #include <minecraft:fog.glsl>
        #include <minecraft:globals.glsl>
        #include <minecraft:terrainglobals.glsl>
        #include <ships:waves.glsl>
        layout(location = 0) in vec3 At;
        uniform mat4 Proj;
        uniform vec3 Eye;
        uniform vec3 Light;
        layout(location = 0) out float sphericalVertexDistance;
        layout(location = 1) out float cylindricalVertexDistance;
        layout(location = 2) out vec4 vertexColor;
        layout(location = 3) out vec2 texCoord0;
        layout(location = 4) out float chunkVisibility;
        layout(location = 5) out vec4 shipsAt;
        layout(location = 6) out vec2 shipsRel;
        layout(location = 7) out vec3 shipsLight;
        layout(location = 9) out vec3 shipsPos;
        void main() {
            vec3 pos = At - Eye;
            vec2 tile = At.xz + 512.0;
            ShipsWater water = ships_water(tile, pos, 1.0);
            pos += water.move;
            gl_Position = Proj * vec4(pos, 1.0);
            sphericalVertexDistance = fog_spherical_distance(pos);
            cylindricalVertexDistance = fog_cylindrical_distance(pos);
            vertexColor = ships_shade(vec4(vec3(0.247, 0.463, 0.894) * Light, 1.0), pos, water);
            texCoord0 = vec2(0);
            chunkVisibility = 1.0;
            shipsAt = vec4(tile, 1.0, water.foam);
            shipsPos = pos;
            shipsRel = pos.xz - ShipsHull.xy;
            shipsLight = Light * mix(1.0, ships_sun(water), 0.6);
        }""";
    private static final String SHIP = """
        #version 330
        layout(location = 0) in vec3 At;
        layout(location = 1) in vec3 Uv;
        uniform mat4 Proj;
        uniform vec3 Eye;
        uniform mat4 Tilt;
        out vec3 uv;
        void main() { gl_Position = Proj * vec4((Tilt * vec4(At, 1.0)).xyz - Eye, 1.0); uv = Uv; }""";
    private static final String PAINT = """
        #version 330
        in vec3 uv;
        uniform sampler2D Tex;
        uniform vec3 Light;
        out vec4 color;
        void main() { color = texture(Tex, uv.xy); if (color.a < 0.5) discard; color.rgb *= uv.z * Light; }""";

    public static void main(String[] args) throws Exception {
        ours = args[0];
        game = args[1];
        if (!GLFW.glfwInit()) throw new IllegalStateException("no graphics");
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long hidden = GLFW.glfwCreateWindow(16, 16, "", 0, 0);
        GLFW.glfwMakeContextCurrent(hidden);
        GL.createCapabilities();
        GL33C.glBindVertexArray(GL33C.glGenVertexArrays());

        int fbo = GL33C.glGenFramebuffers(), color = GL33C.glGenRenderbuffers(), depth = GL33C.glGenRenderbuffers();
        GL33C.glBindFramebuffer(GL33C.GL_FRAMEBUFFER, fbo);
        GL33C.glBindRenderbuffer(GL33C.GL_RENDERBUFFER, color);
        GL33C.glRenderbufferStorage(GL33C.GL_RENDERBUFFER, GL33C.GL_RGBA8, W * S, H * S);
        GL33C.glFramebufferRenderbuffer(GL33C.GL_FRAMEBUFFER, GL33C.GL_COLOR_ATTACHMENT0, GL33C.GL_RENDERBUFFER, color);
        GL33C.glBindRenderbuffer(GL33C.GL_RENDERBUFFER, depth);
        GL33C.glRenderbufferStorage(GL33C.GL_RENDERBUFFER, GL33C.GL_DEPTH_COMPONENT24, W * S, H * S);
        GL33C.glFramebufferRenderbuffer(GL33C.GL_FRAMEBUFFER, GL33C.GL_DEPTH_ATTACHMENT, GL33C.GL_RENDERBUFFER, depth);
        GL33C.glViewport(0, 0, W * S, H * S);
        GL33C.glEnable(GL33C.GL_DEPTH_TEST);

        int sea = program(flat(SEA), flat(read("minecraft", "core/terrain.fsh"))), ship = program(SHIP, PAINT);
        int atlas = atlas(), paint = texture(ImageIO.read(new File(ours, "ships/textures/entity/ship.png")), false);
        compareWake();
        int hull = GL33C.glGenBuffers(), water = GL33C.glGenBuffers();
        int curtain = GL33C.glGenBuffers(), wet = texture(ImageIO.read(new File(ours, "ships/textures/entity/lamina.png")), false);
        FloatBuffer ship3d = ship(), grid = grid();
        int hullSize = upload(hull, ship3d) / 6, waterSize = upload(water, grid) / 3;

        // name, eye, target, field of view, sea, speed, bend, age of the big wave, light, tide (0, or -90: from ahead)
        Object[][] shots = {
            {"mar_calmo", new float[] {-40, 12, 40}, new float[] {0, 4, 0}, 60f, 0.1f, 0f, 0f, 99f, 1f},
            {"mar_rastro", new float[] {-34, 24, -62}, new float[] {0, 2, -12}, 65f, 0.3f, 0.35f, 0.006f, 99f, 1f},
            {"mar_rastro_calmo", new float[] {-40, 26, -75}, new float[] {0, 2, -15}, 70f, 0.1f, 0.35f, 0f, 99f, 1f},
            {"mar_rastro_bravo", new float[] {-44, 18, 44}, new float[] {-4, 3, 4}, 65f, 1f, 0.35f, 0f, 99f, 1f},
            {"mar_rastro_devagar", new float[] {-40, 26, -75}, new float[] {0, 2, -15}, 70f, 0.1f, 0.117f, 0f, 99f, 1f},
            {"mar_rastro_curva", new float[] {-20, 90, -60}, new float[] {-19, 0, -40}, 75f, 0.2f, 0.35f, 0.015f, 99f, 1f},
            {"batida_media", new float[] {-26, 10, 48}, new float[] {0, 5, 20}, 65f, 0.6f, 0.35f, 0f, 199f, 1f, -90f, new float[4], new float[] {0.4f, 9}},
            {"batida_forte1", new float[] {-26, 10, 48}, new float[] {0, 6, 20}, 65f, 1f, 0.35f, 0f, 199f, 1f, -90f, new float[4], new float[] {0.95f, 6}},
            {"batida_forte2", new float[] {-26, 10, 48}, new float[] {0, 6, 20}, 65f, 1f, 0.35f, 0f, 199f, 1f, -90f, new float[4], new float[] {0.95f, 17}},
            {"batida_forte3", new float[] {-26, 10, 48}, new float[] {0, 6, 20}, 65f, 1f, 0.35f, 0f, 199f, 1f, -90f, new float[4], new float[] {0.95f, 32}},
            {"batida_ponte", new float[] {2.5f, 9.6f, 14}, new float[] {5, 8, 26}, 100f, 1f, 0.35f, 0f, 199f, 1f, -90f, new float[4], new float[] {0.95f, 17}},
            {"batida_lado", new float[] {-40, 12, 30}, new float[] {-2, 5, 0}, 65f, 0.8f, 0.1f, 0f, 199f, 1f, 0f, new float[4], new float[] {0.7f, 14, -1}},
            {"mar_proa", new float[] {-22, 11, 46}, new float[] {0, 4, 18}, 65f, 0.4f, 0.35f, 0f, 99f, 1f},
            {"mar_bravo", new float[] {-46, 13, 46}, new float[] {-1, 5, 2}, 60f, 1f, 0.2f, 0f, 99f, 1f},
            {"mar_convés", new float[] {4.5f, 7.7f, 8}, new float[] {16, 3, 14}, 75f, 0.7f, 0.25f, 0f, 99f, 1f},
            {"ondao", new float[] {-34, 12, 40}, new float[] {8, 5, 4}, 70f, 0.4f, 0.2f, 0f, -14f, 1f},
            {"mar_noite", new float[] {-40, 12, 40}, new float[] {0, 4, 0}, 60f, 0.8f, 0.3f, 0f, 99f, 0.25f},
            {"mare_proa", new float[] {-62, 13, 14}, new float[] {0, 5, 4}, 65f, 0.9f, 0.2f, 0f, 199f, 1f, -90f},
            {"mare_canto", new float[] {-46, 22, 46}, new float[] {-1, 5, 2}, 65f, 0.7f, 0.2f, 0f, 199f, 1f, -22f},
            {"ondao_proa", new float[] {-58, 12, 34}, new float[] {0, 6, 12}, 70f, 0.8f, 0.2f, 0f, 6f, 1f, -90f},
            {"ondao_proa2", new float[] {-58, 12, 24}, new float[] {0, 6, 2}, 70f, 0.8f, 0.2f, 0f, 52f, 1f, -90f},
            {"sombra_dia", new float[] {-52, 46, 58}, new float[] {4, 0, 6}, 75f, 0.2f, 0f, 0f, 99f, 1f, 0f, new float[] {14, 14, 65, 1}},
            {"sombra_conves", new float[] {4.6f, 7.7f, 6}, new float[] {22, 1, 14}, 85f, 0.3f, 0f, 0f, 99f, 1f, 0f, new float[] {26, 12, 20, 1}},
            {"sombra_cima", new float[] {30, 90, 0}, new float[] {24, 0, 1}, 75f, 0.3f, 0f, 0f, 99f, 1f, 0f, new float[] {24, 4, 20, 1}},
            {"sombra_baixo", new float[] {5.3f, 7.8f, 1}, new float[] {24, 0, -10}, 85f, 0.3f, 0f, 0f, 99f, 1f, 0f, new float[] {24, 4, 20, 1}},
            {"sombra_ponte", new float[] {5.4f, 12.6f, -8}, new float[] {26, 0, 4}, 90f, 0.3f, 0f, 0f, 99f, 1f, 0f, new float[] {24, 4, 20, 1}},
            {"sombra_lado", new float[] {70, 14, 60}, new float[] {24, 0, 0}, 75f, 0.3f, 0f, 0f, 99f, 1f, 0f, new float[] {24, 4, 20, 1}},
            {"sombra_noite", new float[] {-52, 46, 58}, new float[] {4, 0, 6}, 75f, 0.2f, 0f, 0f, 99f, 0.18f, 0f, new float[] {14, 14, 65, 1}},
            {"sombra_conves_noite", new float[] {4.6f, 7.7f, 6}, new float[] {22, 1, 14}, 85f, 0.3f, 0f, 0f, 99f, 0.18f, 0f, new float[] {26, 12, 20, 1}}};
        for (Object[] s : shots) {
            if (args.length > 3 && !java.util.Arrays.asList(args).subList(3, args.length).contains(s[0])) continue;
            float[] eye = (float[]) s[1], to = (float[]) s[2];
            float rough = (float) s[4], light = (float) s[8];
            double time = 4321;
            float up = 0, tide = s.length > 9 ? (float) s[9] : 0, age = (float) s[7];
            double fz = tide == 0 ? 0 : 1, reach = tide == 0 ? 6 : 31, crest = Waves.crest(age, reach), high = age > Waves.gone(reach) || tide == 0 && age > 70 ? 0 : Waves.swellHeight(age, rough, reach);
            for (int i = -2; i <= 2; i++) for (int j = -1; j <= 1; j++) up += (float) Waves.height(512 + j * 4, 512 + i * 12, time, rough, tide) / 15;
            // As Tilt does
            double[] at = new double[3];
            for (int i = 0; i < 3; i++) at[i] = fz * Waves.swell(i * 20 - 20, 0, 100, crest, high);
            up += (float) (at[0] + at[1] + at[2]) / 6;
            double roll = 0, pitch = 0;
            for (int i = -1; i <= 1; i++) {
                roll += Waves.height(517, 512 + i * 16, time, rough, tide) - Waves.height(507, 512 + i * 16, time, rough, tide);
            }
            for (int z = -24; z <= 24; z += 8) pitch -= z * Waves.height(512, 512 + z, time, rough, tide);
            Matrix4f tilt = new Matrix4f().translate(0, up + 3.5f, 0).rotateZ((float) Math.atan(roll / 30)).rotateX((float) (Math.atan(pitch / 1792) + 1.5 * Math.atan((at[0] - at[2]) / 40))).translate(0, -3.5f, 0);
            // The game looks along the camera, everything seen from it
            Matrix4f view = new Matrix4f().perspective((float) Math.toRadians((float) s[3] * 0.62f), (float) W / H, 0.1f, 600)
                .lookAt(0, 0, 0, to[0] - eye[0], to[1] - eye[1], to[2] - eye[2], 0, 1, 0);
            FloatBuffer matrix = view.get(BufferUtils.createFloatBuffer(16));
            float[] sky = {0.61f * light, 0.76f * light, 0.9f * light};
            GL33C.glClearColor(sky[0], sky[1], sky[2], 1);
            GL33C.glClear(GL33C.GL_COLOR_BUFFER_BIT | GL33C.GL_DEPTH_BUFFER_BIT);

            GL33C.glDisable(GL33C.GL_BLEND);
            GL33C.glUseProgram(ship);
            GL33C.glUniformMatrix4fv(GL33C.glGetUniformLocation(ship, "Proj"), false, matrix);
            GL33C.glUniform3f(GL33C.glGetUniformLocation(ship, "Eye"), eye[0], eye[1], eye[2]);
            GL33C.glUniformMatrix4fv(GL33C.glGetUniformLocation(ship, "Tilt"), false, tilt.get(BufferUtils.createFloatBuffer(16)));
            GL33C.glUniform3f(GL33C.glGetUniformLocation(ship, "Light"), light, light, light);
            GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, paint);
            GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, hull);
            GL33C.glEnableVertexAttribArray(0);
            GL33C.glEnableVertexAttribArray(1);
            GL33C.glVertexAttribPointer(0, 3, GL33C.GL_FLOAT, false, 24, 0);
            GL33C.glVertexAttribPointer(1, 3, GL33C.GL_FLOAT, false, 24, 12);
            GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, hullSize);
            FloatBuffer thrown = thrown(s, rough);
            if (thrown.limit() > 0) {
                int size = upload(curtain, thrown) / 6;
                GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, wet);
                GL33C.glVertexAttribPointer(0, 3, GL33C.GL_FLOAT, false, 24, 0);
                GL33C.glVertexAttribPointer(1, 3, GL33C.GL_FLOAT, false, 24, 12);
                GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, size);
            }

            GL33C.glEnable(GL33C.GL_BLEND);
            GL33C.glBlendFunc(GL33C.GL_SRC_ALPHA, GL33C.GL_ONE_MINUS_SRC_ALPHA);
            GL33C.glUseProgram(sea);
            ByteBuffer globals = BufferUtils.createByteBuffer(336);
            globals.putInt(0).putInt(0).putInt(0).putFloat(0).putFloat(0).putFloat(0).putFloat(0).putFloat(0).putFloat(W).putFloat(H).putInt(0).putInt(0);
            globals.putFloat((float) (time / Waves.DAY)).putFloat(rough).putFloat((float) s[5]).putFloat((float) s[6]);
            globals.putFloat(-eye[0]).putFloat(-eye[2]).putFloat(0).putFloat(1);
            globals.putFloat((float) crest).putFloat(tide == 0 ? 1 : 0).putFloat(tide == 0 ? 0 : 1).putFloat((float) high);
            globals.putFloat(0).putFloat(0).putFloat(128).putFloat(0).putFloat(4).putFloat((float) Waves.eighths(tide)).putFloat(0).putFloat(0);
            // No lamps; the shadow below, if there is one: where, and where it heads
            for (int i = 0; i < 8; i++) globals.putFloat(0);
            float[] under = s.length > 10 ? (float[]) s[10] : new float[4];
            globals.putFloat(under[0] - eye[0]).putFloat(under[1] - eye[2]).putFloat((float) Math.toRadians(under[2])).putFloat(under[3]);
            globals.putFloat((float) ShipModel.DRAFT - 11 - eye[1]).putFloat(1).putFloat(0).putFloat(0);
            while (globals.position() < 320) globals.putFloat(0);
            block(sea, "Globals", 0, globals.flip());
            ByteBuffer fog = BufferUtils.createByteBuffer(64);
            fog.putFloat(sky[0]).putFloat(sky[1]).putFloat(sky[2]).putFloat(1).putFloat(0).putFloat(700).putFloat(120).putFloat(150).putFloat(200).putFloat(200).putFloat(0).putFloat(0);
            block(sea, "Fog", 1, fog.flip());
            ByteBuffer terrain = BufferUtils.createByteBuffer(80);
            view.get(0, terrain);
            terrain.putInt(64, ATLAS).putInt(68, ATLAS);
            block(sea, "TerrainUniform", 2, terrain);
            GL33C.glUniformMatrix4fv(GL33C.glGetUniformLocation(sea, "Proj"), false, matrix);
            GL33C.glUniform3f(GL33C.glGetUniformLocation(sea, "Eye"), eye[0], eye[1], eye[2]);
            GL33C.glUniform3f(GL33C.glGetUniformLocation(sea, "Light"), light, light, light);
            GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, atlas);
            GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, water);
            GL33C.glDisableVertexAttribArray(1);
            GL33C.glVertexAttribPointer(0, 3, GL33C.GL_FLOAT, false, 12, 0);
            GL33C.glDrawArrays(GL33C.GL_TRIANGLES, 0, waterSize);
            save(new File(args[2], ((String) s[0]).replace("é", "e") + ".png"));
        }
        if (GL33C.glGetError() != 0) System.out.println("graphics error");
        GLFW.glfwTerminate();
    }

    /** ships_lift, worked out by the graphics card at many spots, against Waves.wake. */
    private static void compareWake() throws Exception {
        String source = flat("""
            #version 330
            #include <minecraft:fog.glsl>
            #include <minecraft:globals.glsl>
            #include <ships:waves.glsl>
            layout(location = 0) in vec2 Spot;
            out float lift;
            void main() { lift = ships_lift(Spot); gl_Position = vec4(0); }""");
        int p = GL33C.glCreateProgram(), v = GL33C.glCreateShader(GL33C.GL_VERTEX_SHADER);
        GL33C.glShaderSource(v, source);
        GL33C.glCompileShader(v);
        if (GL33C.glGetShaderi(v, GL33C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL33C.glGetShaderInfoLog(v));
        GL33C.glAttachShader(p, v);
        GL33C.glTransformFeedbackVaryings(p, "lift", GL33C.GL_INTERLEAVED_ATTRIBS);
        GL33C.glLinkProgram(p);
        if (GL33C.glGetProgrami(p, GL33C.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL33C.glGetProgramInfoLog(p));
        GL33C.glUseProgram(p);
        FloatBuffer spots = BufferUtils.createFloatBuffer(121 * 191 * 2);
        for (int x = -60; x <= 60; x++) for (int z = -145; z <= 45; z++) spots.put(x + 0.3f).put(z + 0.4f);
        int in = GL33C.glGenBuffers(), out = GL33C.glGenBuffers(), count = upload(in, spots.flip()) / 2;
        GL33C.glEnableVertexAttribArray(0);
        GL33C.glVertexAttribPointer(0, 2, GL33C.GL_FLOAT, false, 8, 0);
        GL33C.glBindBuffer(GL33C.GL_TRANSFORM_FEEDBACK_BUFFER, out);
        GL33C.glBufferData(GL33C.GL_TRANSFORM_FEEDBACK_BUFFER, count * 4L, GL33C.GL_STATIC_READ);
        GL33C.glBindBufferBase(GL33C.GL_TRANSFORM_FEEDBACK_BUFFER, 0, out);
        GL33C.glEnable(GL33C.GL_RASTERIZER_DISCARD);
        double worst = 0, highest = 0;
        for (float[] c : new float[][] {{0.35f, 0, 0}, {0.35f, 0.02f, 1}, {0.12f, -0.01f, 0.4f}, {-0.1f, 0, 1}}) {   // speed, bend, sea
            ByteBuffer globals = BufferUtils.createByteBuffer(320);
            globals.putFloat(48, 0).putFloat(52, c[2]).putFloat(56, c[0]).putFloat(60, c[1]);
            block(p, "Globals", 0, globals);
            GL33C.glBeginTransformFeedback(GL33C.GL_POINTS);
            GL33C.glDrawArrays(GL33C.GL_POINTS, 0, count);
            GL33C.glEndTransformFeedback();
            FloatBuffer got = BufferUtils.createFloatBuffer(count);
            GL33C.glGetBufferSubData(GL33C.GL_TRANSFORM_FEEDBACK_BUFFER, 0, got);
            for (int i = 0; i < count; i++) {
                double wanted = Waves.wake(spots.get(i * 2), spots.get(i * 2 + 1), c[0], c[1], c[2]);
                worst = Math.max(worst, Math.abs(got.get(i) - wanted));
                highest = Math.max(highest, wanted);
            }
        }
        GL33C.glDisable(GL33C.GL_RASTERIZER_DISCARD);
        System.out.println("wake: shader and Waves differ by up to " + worst + " blocks, highest " + highest);
        if (worst > 0.001) throw new IllegalStateException("the shader draws another wake");
    }

    private static String read(String space, String path) throws Exception {
        Path mine = Path.of(ours, space, "shaders", path);
        return Files.readString(Files.exists(mine) ? mine : Path.of(game, space, "shaders", path));
    }

    private static String flat(String source) throws Exception {
        StringBuilder all = new StringBuilder();
        for (String line : source.split("\\R")) {
            var m = Pattern.compile("\\s*#include <(\\w+):(.+)>").matcher(line);
            all.append(m.matches() ? flat(read(m.group(1), "include/" + m.group(2))) : line).append('\n');
        }
        return all.toString();
    }

    private static int program(String vertex, String fragment) {
        int p = GL33C.glCreateProgram();
        for (int i = 0; i < 2; i++) {
            int s = GL33C.glCreateShader(i == 0 ? GL33C.GL_VERTEX_SHADER : GL33C.GL_FRAGMENT_SHADER);
            GL33C.glShaderSource(s, (i == 0 ? vertex : fragment).replaceFirst("#version 330", i == 0 || !fragment.contains("ships_") ? "#version 330" : "#version 330\n#define MULTIDRAW_TERRAIN"));
            GL33C.glCompileShader(s);
            if (GL33C.glGetShaderi(s, GL33C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL33C.glGetShaderInfoLog(s));
            GL33C.glAttachShader(p, s);
        }
        GL33C.glLinkProgram(p);
        if (GL33C.glGetProgrami(p, GL33C.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL33C.glGetProgramInfoLog(p));
        return p;
    }

    private static void block(int program, String name, int spot, ByteBuffer data) {
        int index = GL33C.glGetUniformBlockIndex(program, name);
        if (index == -1) return;
        int size = GL33C.glGetActiveUniformBlocki(program, index, GL33C.GL_UNIFORM_BLOCK_DATA_SIZE), b = GL33C.glGenBuffers();
        GL33C.glBindBuffer(GL33C.GL_UNIFORM_BUFFER, b);
        GL33C.glBufferData(GL33C.GL_UNIFORM_BUFFER, Math.max(size, 256), GL33C.GL_STATIC_DRAW);
        GL33C.glBufferSubData(GL33C.GL_UNIFORM_BUFFER, 0, data);
        GL33C.glUniformBlockBinding(program, index, spot);
        GL33C.glBindBufferBase(GL33C.GL_UNIFORM_BUFFER, spot, b);
    }

    private static int upload(int buffer, FloatBuffer data) {
        GL33C.glBindBuffer(GL33C.GL_ARRAY_BUFFER, buffer);
        GL33C.glBufferData(GL33C.GL_ARRAY_BUFFER, data, GL33C.GL_STATIC_DRAW);
        return data.limit();
    }

    /** One square per block, as the game has it, with a hole where the ship is dry inside. */
    private static FloatBuffer grid() {
        FloatBuffer b = BufferUtils.createFloatBuffer(REACH * REACH * 4 * 18);
        int[][] corners = {{0, 0}, {0, 1}, {1, 1}, {0, 0}, {1, 1}, {1, 0}};
        for (int x = -REACH; x < REACH; x++) for (int z = -REACH; z < REACH; z++) {
            if (ShipModel.inside(x + 0.5, ShipModel.DRAFT, z + 0.5)) continue;
            for (int[] c : corners) b.put(x + c[0]).put((float) ShipModel.DRAFT).put(z + c[1]);
        }
        return b.flip();
    }

    /** The water along the hull, as Slam has it drawn, on a sea that is level with the ship. */
    private static FloatBuffer thrown(Object[] s, float rough) {
        double go = (float) s[5] / 0.35, crest = go * go * (0.9 + 0.7 * rough);
        float[] hit = s.length > 11 ? (float[]) s[11] : new float[2];
        var sheets = new java.util.ArrayList<SheetBody.Sheet>();
        for (int side = -1; side <= 1; side += 2) {
            if (crest > 0.08) sheets.add(new SheetBody.Sheet(side, 28.5, 15, crest, 0.05 + 0.05 * go, (float) s[5] * 0.6, 0, 0, ShipModel.DRAFT - 0.2, 7));
            double h = hit[0];
            if (h == 0) continue;
            if (hit.length < 3) sheets.add(new SheetBody.Sheet(side, 28.8, 20 - 6 * h, 1.8 + 7.7 * h, 0.06 + 0.06 * h, (float) s[5] * 0.6, hit[1], 9 + 8 * h, ShipModel.DRAFT - 0.3, 3));
            else if (hit[2] == side) for (double z : new double[] {-8, 2}) sheets.add(new SheetBody.Sheet(side, z + 4 + 2 * h, z - 4 - 2 * h, 1.5 + 5.5 * h, 0.06 + 0.06 * h, (float) s[5] * 0.6, hit[1] + (z < 0 ? 6 : 0), 9 + 8 * h, ShipModel.DRAFT - 0.3, (int) z + 20));
        }
        var quads = new java.util.ArrayList<ShipModel.Quad>();
        for (SheetBody.Sheet sheet : sheets) quads.addAll(SheetBody.pose(sheet, 40).quads);
        return flat(quads);
    }

    private static FloatBuffer ship() {
        ShipModel m = new ShipModel();
        var quads = new java.util.ArrayList<ShipModel.Quad>();
        for (ShipModel.Mesh mesh : new ShipModel.Mesh[] {m.hull, m.house, m.below}) quads.addAll(mesh.quads);
        return flat(quads);
    }

    private static FloatBuffer flat(java.util.List<ShipModel.Quad> quads) {
        FloatBuffer b = BufferUtils.createFloatBuffer(quads.size() * 36);
        for (ShipModel.Quad q : quads) {
            ShipModel.P[] p = {q.a(), q.b(), q.c(), q.d()};
            float light = (float) (0.75 + 0.25 * q.normal().y() + 0.1 * q.normal().z());
            for (int i : new int[] {0, 1, 2, 0, 2, 3}) b.put((float) p[i].x()).put((float) p[i].y()).put((float) p[i].z()).put(q.uv()[i * 2]).put(q.uv()[i * 2 + 1]).put(light);
        }
        return b.flip();
    }

    private static int atlas() throws Exception {
        BufferedImage all = new BufferedImage(ATLAS, ATLAS, BufferedImage.TYPE_INT_ARGB);
        var g = all.createGraphics();
        g.drawImage(ImageIO.read(new File(ours, "ships/textures/block/sea.png")), 0, 0, null);
        g.drawImage(ImageIO.read(new File(ours, "ships/textures/block/sea_foam.png")), 128, 0, null);
        return texture(all, true);
    }

    private static int texture(BufferedImage image, boolean copies) {
        int w = image.getWidth(), h = image.getHeight(), t = GL33C.glGenTextures();
        ByteBuffer b = BufferUtils.createByteBuffer(w * h * 4);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = image.getRGB(x, y);
            b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
        }
        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, t);
        GL33C.glTexImage2D(GL33C.GL_TEXTURE_2D, 0, GL33C.GL_RGBA8, w, h, 0, GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, b.flip());
        GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MAG_FILTER, GL33C.GL_NEAREST);
        GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MIN_FILTER, copies ? GL33C.GL_NEAREST_MIPMAP_LINEAR : GL33C.GL_NEAREST);
        if (copies) GL33C.glGenerateMipmap(GL33C.GL_TEXTURE_2D);
        return t;
    }

    private static void save(File file) throws Exception {
        ByteBuffer b = BufferUtils.createByteBuffer(W * S * H * S * 4);
        GL33C.glReadPixels(0, 0, W * S, H * S, GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, b);
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int[] sum = new int[3];
            for (int i = 0; i < S; i++) for (int j = 0; j < S; j++) for (int k = 0; k < 3; k++) sum[k] += b.get((((H - 1 - y) * S + i) * W * S + x * S + j) * 4 + k) & 255;
            image.setRGB(x, y, sum[0] / (S * S) << 16 | sum[1] / (S * S) << 8 | sum[2] / (S * S));
        }
        ImageIO.write(image, "png", file);
    }
}
