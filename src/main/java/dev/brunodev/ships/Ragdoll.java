package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Limp body of someone who lost their footing, in ship space: nine points held together by links, each bumping into the ship on its own.
 * Only for show: the player's own box slides over the deck as usual, and the body is dragged along by it.
 * Plain Java, like {@link ShipModel}, so that it can be tested and drawn without the game.
 */
public final class Ragdoll {
    /** Blocks per pixel of the player model. */
    public static final double PX = 0.9375 / 16;
    /** Points; left and right are the body's own. */
    public static final int HEAD = 0, SHOULDER_L = 1, SHOULDER_R = 2, HIP_L = 3, HIP_R = 4, HAND_L = 5, HAND_R = 6, FOOT_L = 7, FOOT_R = 8, POINTS = 9;
    /** Parts of the player model, in the order of {@link #parts}. */
    public static final int PART_HEAD = 0, PART_BODY = 1, PART_ARM_L = 2, PART_ARM_R = 3, PART_LEG_L = 4, PART_LEG_R = 5, PARTS = 6;

    /** Standing: pixels to the left, and down from the neck as in the player model. */
    private static final double[][] REST = {{0, -4}, {5, 2}, {-5, 2}, {1.9, 12}, {-1.9, 12}, {5, 11}, {-5, 11}, {1.9, 22}, {-1.9, 22}};
    private static final double[] RADIUS = {0.22, 0.13, 0.13, 0.13, 0.13, 0.1, 0.1, 0.11, 0.11};
    /** Heavier in the middle: how easily each point is moved. */
    private static final double[] EASE = {0.7, 0.5, 0.5, 0.5, 0.5, 1, 1, 1, 1};
    private static final int STEPS = 3, ROUNDS = 8;
    private static final double GRAVITY = 0.08;

    /** Keeps two points at a distance, or only from getting closer than that. */
    private record Link(int a, int b, double length, boolean atLeast) {}

    private static final List<Link> LINKS = new ArrayList<>();

    static {
        int[][] fixed = {{SHOULDER_L, SHOULDER_R}, {HIP_L, HIP_R}, {SHOULDER_L, HIP_L}, {SHOULDER_R, HIP_R}, {SHOULDER_L, HIP_R}, {SHOULDER_R, HIP_L},
            {HEAD, SHOULDER_L}, {HEAD, SHOULDER_R}, {HAND_L, SHOULDER_L}, {HAND_R, SHOULDER_R}, {FOOT_L, HIP_L}, {FOOT_R, HIP_R}};
        for (int[] l : fixed) LINKS.add(new Link(l[0], l[1], Math.hypot(REST[l[0]][0] - REST[l[1]][0], REST[l[0]][1] - REST[l[1]][1]) * PX, false));
        // Joints only bend so far, and limbs don't go through the body
        double[][] apart = {{HEAD, HIP_L, 13}, {HEAD, HIP_R, 13}, {FOOT_L, SHOULDER_L, 9}, {FOOT_R, SHOULDER_R, 9}, {FOOT_L, FOOT_R, 3.6}, {HAND_L, HAND_R, 4},
            {HAND_L, SHOULDER_R, 6}, {HAND_R, SHOULDER_L, 6}, {HAND_L, HIP_R, 4.5}, {HAND_R, HIP_L, 4.5}, {HAND_L, HIP_L, 3}, {HAND_R, HIP_R, 3}, {HAND_L, HEAD, 6}, {HAND_R, HEAD, 6}};
        for (double[] l : apart) LINKS.add(new Link((int) l[0], (int) l[1], l[2] * PX, true));
    }

    /** A part of the model: its pivot in ship space, and its turn. In its own space +X is the body's left, +Y down, +Z back, as in the player model. */
    public record Part(Vector3f pivot, Quaternionf turn) {}

    private final double[][] at = new double[POINTS][3], old = new double[POINTS][3], speed = new double[POINTS][3];
    /** Feet of the player's box. */
    private final double[] anchor = new double[3];

    /**
     * @param feet where the player stands
     * @param yaw where they look, in degrees, relative to the ship
     * @param move their speed per tick
     */
    public Ragdoll(List<ShipModel.Solid> solids, double[] feet, float yaw, double[] move, long seed) {
        stand(solids, feet, yaw);
        Random random = new Random(seed);
        for (int i = 0; i < POINTS; i++) {
            // The head goes first, arms and legs flail
            double height = (24 - REST[i][1]) / 24, wild = i >= HAND_L ? 0.16 : 0.03;
            for (int k = 0; k < 3; k++) speed[i][k] = move[k] * (k == 1 ? 1 : 0.4 + height * 0.8) + (random.nextDouble() * 2 - 1) * wild;
        }
    }

    private void stand(List<ShipModel.Solid> solids, double[] feet, float yaw) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        List<ShipModel.Solid> near = near(solids, feet, 3);
        for (int i = 0; i < POINTS; i++) {
            double[] p = {feet[0], feet[1] + Math.max(RADIUS[i] + 0.001, (24 - REST[i][1]) * PX), feet[2]};
            // Out from the middle, so that no hand starts inside a wall
            double[] to = {p[0] + c * REST[i][0] * PX, p[1], p[2] + s * REST[i][0] * PX};
            sweep(near, p, to, RADIUS[i]);
            at[i] = p;
            old[i] = p.clone();
            speed[i] = new double[3];
        }
        System.arraycopy(feet, 0, anchor, 0, 3);
    }

    /**
     * One tick.
     * @param feet where the player's box is now
     * @param down direction of gravity in ship space, a unit vector: the deck is level, but it is drawn tilted
     */
    public void tick(List<ShipModel.Solid> solids, double[] feet, float yaw, double[] down) {
        double[] moved = {feet[0] - anchor[0], feet[1] - anchor[1], feet[2] - anchor[2]};
        double[] middle = middle();
        if (distance(middle, new double[] {feet[0], middle[1], feet[2]}) > 2.5 || Math.abs(middle[1] - feet[1]) > 3 || !Double.isFinite(middle[0] + middle[1] + middle[2])) {
            stand(solids, feet, yaw);   // left behind
            return;
        }
        System.arraycopy(feet, 0, anchor, 0, 3);
        for (int i = 0; i < POINTS; i++) System.arraycopy(at[i], 0, old[i], 0, 3);
        List<ShipModel.Solid> near = near(solids, middle, 4);
        double dt = 1.0 / STEPS;
        boolean air = Math.abs(moved[1]) > 0.02;   // flying: the whole body goes with the box, over the rail too
        double[][] want = new double[POINTS][3];
        for (int step = 0; step < STEPS; step++) {
            middle = middle();
            for (int i = 0; i < POINTS; i++) {
                for (int k = 0; k < 3; k++) {
                    speed[i][k] += down[k] * GRAVITY * dt;
                    // The box drags the body by the belt
                    if (air) {
                        double off = feet[k] + (k == 1 ? 1.1 : 0) - middle[k];
                        speed[i][k] += ((moved[k] - speed[i][k]) * 0.8 + off * 0.6) * dt;
                    } else if (k != 1 && i >= SHOULDER_L && i <= HIP_R) {
                        double off = feet[k] - middle[k];
                        speed[i][k] += ((moved[k] - speed[i][k]) * 0.25 + (Math.abs(off) > 0.25 ? (off - Math.copySign(0.25, off)) * 0.25 : 0)) * dt;
                    }
                    want[i][k] = at[i][k] + speed[i][k] * dt;
                }
            }
            for (int round = 0; round < ROUNDS; round++) for (Link l : LINKS) pull(want, l);
            for (int i = 0; i < POINTS; i++) {
                double[] before = at[i].clone();
                boolean floor = sweep(near, at[i], want[i], RADIUS[i]);
                double keep = floor ? 0.86 : 0.995;
                for (int k = 0; k < 3; k++) speed[i][k] = Math.clamp((at[i][k] - before[k]) / dt * (k == 1 ? 0.99 : keep), -1.5, 1.5);
            }
        }
        // A limb caught behind a corner comes back to its joint
        for (int i = HAND_L; i < POINTS; i++) if (distance(at[i], at[i - 4]) > (i < FOOT_L ? 9 : 10) * PX * 1.7) at[i] = at[i - 4].clone();
        if (distance(at[HEAD], at[SHOULDER_L]) > 8 * PX * 1.8) for (int k = 0; k < 3; k++) at[HEAD][k] = (at[SHOULDER_L][k] + at[SHOULDER_R][k]) / 2;
    }

    private static void pull(double[][] p, Link l) {
        double[] a = p[l.a], b = p[l.b];
        double d = distance(a, b);
        if (l.atLeast && d >= l.length) return;
        if (d < 1e-6) {
            b[0] += 1e-3;
            return;
        }
        double off = (d - l.length) / d / (EASE[l.a] + EASE[l.b]);
        for (int k = 0; k < 3; k++) {
            double v = (b[k] - a[k]) * off;
            a[k] += v * EASE[l.a];
            b[k] -= v * EASE[l.b];
        }
    }

    /** Moves a point towards another, sliding along whatever is in the way. @return did it land on something? */
    private static boolean sweep(List<ShipModel.Solid> solids, double[] p, double[] to, double r) {
        boolean floor = false;
        for (int k : new int[] {1, 0, 2}) {
            double move = to[k] - p[k], free = move;
            for (ShipModel.Solid s : solids) {
                if (k != 0 && !(p[0] + r > s.x0() + 1e-6 && p[0] - r < s.x1() - 1e-6) || k != 1 && !(p[1] + r > s.y0() + 1e-6 && p[1] - r < s.y1() - 1e-6)
                    || k != 2 && !(p[2] + r > s.z0() + 1e-6 && p[2] - r < s.z1() - 1e-6)) continue;
                double low = k == 0 ? s.x0() : k == 1 ? s.y0() : s.z0(), high = k == 0 ? s.x1() : k == 1 ? s.y1() : s.z1();
                if (free > 0 && low >= p[k] + r - 1e-6) free = Math.min(free, Math.max(0, low - p[k] - r));
                else if (free < 0 && high <= p[k] - r + 1e-6) free = Math.max(free, Math.min(0, high - p[k] + r));
            }
            p[k] += free;
            if (k == 1 && move < 0 && free > move) floor = true;
        }
        return floor;
    }

    private static List<ShipModel.Solid> near(List<ShipModel.Solid> solids, double[] p, double r) {
        List<ShipModel.Solid> found = new ArrayList<>();
        for (ShipModel.Solid s : solids) {
            if (s.x0() < p[0] + r && s.x1() > p[0] - r && s.y0() < p[1] + r && s.y1() > p[1] - r && s.z0() < p[2] + r && s.z1() > p[2] - r) found.add(s);
        }
        return found;
    }

    private static double distance(double[] a, double[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Of the torso. */
    private double[] middle() {
        double[] m = new double[3];
        for (int i = SHOULDER_L; i <= HIP_R; i++) for (int k = 0; k < 3; k++) m[k] += at[i][k] / 4;
        return m;
    }

    /** Point between the last tick and this one, in ship space. */
    public Vector3f point(int i, float partial) {
        return new Vector3f((float) (old[i][0] + (at[i][0] - old[i][0]) * partial), (float) (old[i][1] + (at[i][1] - old[i][1]) * partial), (float) (old[i][2] + (at[i][2] - old[i][2]) * partial));
    }

    /** Middle of the torso, for the camera. */
    public Vector3f center(float partial) {
        return point(SHOULDER_L, partial).add(point(SHOULDER_R, partial)).add(point(HIP_L, partial)).add(point(HIP_R, partial)).mul(0.25f);
    }

    /** The most any bone is stretched; 1 is not at all. */
    public double stretch() {
        double most = 1;
        for (Link l : LINKS) if (!l.atLeast) most = Math.max(most, distance(at[l.a], at[l.b]) / l.length);
        return most;
    }

    /** Is any point inside something solid? */
    public boolean stuck(List<ShipModel.Solid> solids) {
        for (int i = 0; i < POINTS; i++) {
            double r = RADIUS[i] - 1e-3;
            for (ShipModel.Solid s : solids) {
                if (at[i][0] + r > s.x0() && at[i][0] - r < s.x1() && at[i][1] + r > s.y0() && at[i][1] - r < s.y1() && at[i][2] + r > s.z0() && at[i][2] - r < s.z1()) return true;
            }
        }
        return false;
    }

    public Part[] parts(float partial) {
        Vector3f sl = point(SHOULDER_L, partial), sr = point(SHOULDER_R, partial), hl = point(HIP_L, partial), hr = point(HIP_R, partial);
        Vector3f shoulders = new Vector3f(sl).add(sr).mul(0.5f), hips = new Vector3f(hl).add(hr).mul(0.5f);
        Vector3f down = new Vector3f(hips).sub(shoulders).normalize();
        Vector3f left = new Vector3f(sl).sub(sr);
        left.sub(new Vector3f(down).mul(left.dot(down))).normalize();
        Vector3f back = new Vector3f(left).cross(down);
        Quaternionf torso = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(left, down, back));
        Vector3f neck = new Vector3f(shoulders).sub(new Vector3f(down).mul((float) (2 * PX)));
        Part[] parts = new Part[PARTS];
        parts[PART_BODY] = new Part(neck, torso);
        parts[PART_HEAD] = new Part(neck, new Quaternionf().rotationTo(new Vector3f(down).negate(), point(HEAD, partial).sub(neck)).mul(torso));
        int[] joints = {SHOULDER_L, SHOULDER_R, HIP_L, HIP_R};
        for (int i = 0; i < 4; i++) {
            Vector3f pivot = torso.transform(new Vector3f((float) (REST[joints[i]][0] * PX), (float) (REST[joints[i]][1] * PX), 0)).add(neck);
            parts[PART_ARM_L + i] = new Part(pivot, new Quaternionf().rotationTo(down, point(HAND_L + i, partial).sub(pivot)).mul(torso));
        }
        return parts;
    }
}
