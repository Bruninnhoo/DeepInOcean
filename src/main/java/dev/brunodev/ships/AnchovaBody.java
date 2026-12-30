package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What Seu Anchova is: a fish on two boots, bent by the years, in a jersey and an apron, with a lamp of his own over his forehead. Looks along +z, feet at 0,
 * 2.5 high with the lamp.
 *
 * <p>His shape is cut in Blender, by tools/blender/anchova.py, and read from assets/ships/models/entity/anchova.obj; his skin is painted by
 * tools/AnchovaTexture. Here is only how he moves: every bone of the file by name, and where it turns. Plain Java.
 */
public final class AnchovaBody {
    /**
     * How he stands at a moment. wave, joy, talk: 0 to 1, how much of each; blink: 1 is eyes shut; yaw, pitch: of the head, in radians, to his left and down;
     * time in ticks.
     */
    public record Look(double time, double wave, double joy, double talk, double blink, double yaw, double pitch) {}

    /** Where the bones of the file hang, the same measures as in tools/blender/anchova.py. */
    private static final P NECK = new P(0, 1.3, 0), SKULL = new P(0, 1.76, 0.1), HINGE = new P(0, 1.74, -0.08);
    private static final double UPPER_ARM = 0.42, FOREARM = 0.4;
    /** Shoulder, elbow and hand as the model holds them: the arm hangs straight down. */
    private static final P[] REST = {new P(0.5, 1.12, 0.03), new P(0.5, 1.12 - UPPER_ARM, 0.03), new P(0.5, 1.12 - UPPER_ARM - FOREARM, 0.03)};

    private final ObjModel model = ObjModel.of("anchova");
    /** The middle of each eye and the way its lid comes down, left and right. */
    private final P[] eye = new P[2], lidAxis = new P[2];

    public AnchovaBody() {
        for (int i = 0; i < 2; i++) {
            int s = i * 2 - 1;
            eye[i] = skull(s * 0.88, 0.52).add(new P(-s * 0.055, 0.015, -0.02));
            P ahead = new P(s * 0.52, 0.25, 0.82).unit();
            lidAxis[i] = new P(0, 1, 0).cross(ahead).unit();
        }
    }

    // ---- the few places of his head that the moving needs to know ----

    private static final double WIDE = 0.4, HIGH = 0.33, LOW = 0.3, FRONT = 0.88, BACK = 0.44;

    private static double boxy(double s) {
        return Math.signum(s) * Math.pow(Math.abs(s), 0.72);
    }

    /** The same head as in anchova.py: here only to find the eyes. */
    private static P skull(double a, double t) {
        double c = Math.pow(Math.max(0, Math.cos(t)), 0.8), z = Math.cos(a), ahead = Math.max(0, z), narrow = 1 - 0.38 * ahead * ahead;
        double tall = t > 0 ? HIGH * (1 - 0.5 * ahead * ahead) : LOW * (1 - 0.22 * ahead), y = boxy(Math.sin(t)) * tall - 0.1 * ahead * ahead * ahead;
        double hollow = 1 - 0.17 * Math.exp(-(Math.pow((Math.abs(a) - 0.86) / 0.34, 2) + Math.pow((t - 0.5) / 0.4, 2)))
            + 0.1 * Math.exp(-(Math.pow((Math.abs(a) - 0.9) / 0.4, 2) + Math.pow((t - 1.0) / 0.26, 2)))
            + 0.05 * Math.exp(-(Math.pow((Math.abs(a) - 2.25) / 0.2, 2) + Math.pow(t / 1.1, 2)));
        return SKULL.add(new P(WIDE * c * boxy(Math.sin(a)) * narrow * hollow, y * hollow, boxy(z) * c * (z > 0 ? FRONT : BACK * hollow)));
    }

    // ---- how he moves ----

    /** Around x, then z, then y. */
    private static P turn(P p, P around, double x, double y, double z) {
        P d = p.sub(around);
        double c = Math.cos(x), s = Math.sin(x);
        d = new P(d.x(), d.y() * c - d.z() * s, d.y() * s + d.z() * c);
        c = Math.cos(z);
        s = Math.sin(z);
        d = new P(d.x() * c - d.y() * s, d.x() * s + d.y() * c, d.z());
        c = Math.cos(y);
        s = Math.sin(y);
        return around.add(new P(d.x() * c + d.z() * s, d.y(), d.z() * c - d.x() * s));
    }

    /** Around any line through there. */
    private static P spin(P p, P around, P axis, double angle) {
        P d = p.sub(around), k = axis.unit();
        double c = Math.cos(angle), s = Math.sin(angle), dot = k.x() * d.x() + k.y() * d.y() + k.z() * d.z();
        return around.add(d.mul(c).add(k.cross(d).mul(s)).add(k.mul(dot * (1 - c))));
    }

    private static double dot(P a, P b) {
        return a.x() * b.x() + a.y() * b.y() + a.z() * b.z();
    }

    /** Where something is that hangs from there along this way; flat: what way its thin side looks. */
    private record Joint(P from, P along, P flat) {
        P of(P p) {
            P y = along.mul(-1).unit(), z = flat.sub(y.mul(dot(flat, y))).unit(), x = y.cross(z);
            return from.add(x.mul(p.x())).add(y.mul(p.y())).add(z.mul(p.z()));
        }
    }

    /** Shoulder, elbow and hand, so that the hand gets there. */
    private static Joint[] reach(int s, P to, P points, P palm) {
        P from = new P(s * REST[0].x(), REST[0].y(), REST[0].z()), d = to.sub(from);
        double l = Math.min(d.length(), UPPER_ARM + FOREARM - 0.01), a = (UPPER_ARM * UPPER_ARM - FOREARM * FOREARM + l * l) / (2 * l), h = Math.sqrt(Math.max(0, UPPER_ARM * UPPER_ARM - a * a));
        P way = d.unit(), out = new P(s, -0.75, -0.2);
        out = out.sub(way.mul(dot(out, way))).unit();
        P elbow = from.add(way.mul(a)).add(out.mul(h)), hand = from.add(way.mul(l));
        P flat = new P(0, 0.3, 1);
        return new Joint[] {new Joint(from, elbow.sub(from), flat), new Joint(elbow, hand.sub(elbow), flat), new Joint(hand, points, palm)};
    }

    public ShipModel.Mesh pose(Look look) {
        double t = look.time, breath = Math.sin(t * 0.09), hop = look.joy * Math.abs(Math.sin(t * 0.42)) * 0.16;
        double open = Math.max(look.talk * (0.35 + 0.35 * Math.sin(t * 0.9)), Math.max(0.55 * look.joy, 0.22 * look.wave));
        double shut = Math.max(look.blink, 0.45 * look.joy);
        P up = new P(0, hop, 0);
        Joint[][] arms = new Joint[2][];
        for (int i = 0; i < 2; i++) {
            int s = i * 2 - 1;
            // At rest his hands lie on the counter; one of them drums
            double lift = i == 0 ? Math.max(look.wave, look.joy) : look.joy, swing = Math.sin(t * 0.5 + i) * 0.16;
            P rest = new P(s * 0.36, 1.075 + 0.006 * breath, 0.64), high = new P(s * (1.02 + swing), 1.68 + 0.05 * look.joy, 0.2);
            arms[i] = reach(s, rest.to(high, lift).add(new P(0, 0, 0.25 * lift * (1 - lift))), new P(-s * 0.25, -0.12, 1).to(new P(s * (0.15 + swing * 2.2), 1, 0.05), lift), new P(0, 1, 0.1).to(new P(0, 0, -1), lift));
        }
        return model.pose(v -> moved(v, look, arms, breath, open, shut).add(v.bone().equals("boot") ? up.mul(0.8) : up));
    }

    private P moved(ObjModel.Vert v, Look look, Joint[][] arms, double breath, double open, double shut) {
        double t = look.time;
        P p = v.at();
        String bone = v.bone();
        switch (bone) {
            case "boot" -> {
                return p;
            }
            case "body" -> {
                double swell = 1 + 0.018 * breath * Math.sin(Math.clamp((p.y() - 0.2) / 1.25, 0, 1) * Math.PI);
                return new P(p.x() * swell, p.y(), p.z() * swell);
            }
            case "tail" -> {
                return p.add(new P(Math.sin(t * 0.07 + p.z() * 2) * 0.3 * Math.max(0, -0.35 - p.z()) * (1 + 2 * look.joy), 0, 0));
            }
            case "head" -> {}
            case "jaw" -> p = turn(p, HINGE, 0.55 * open, 0, 0);
            case "lid_l", "lid_r" -> {
                int i = bone.endsWith("l") ? 1 : 0;
                // Up over the brow when he is looking; forward and down over the eye when he shuts it
                p = spin(p, eye[i], lidAxis[i], -0.3 + 1.7 * shut);
            }
            case "lure" -> {
                double k = Math.clamp((p.y() - SKULL.y() - 0.3) / 0.5, 0, 1) + Math.max(0, p.z() - SKULL.z() - 0.6);
                p = p.add(new P(0.07 * k * Math.sin(t * 0.06) + 0.05 * k * look.joy * Math.sin(t * 0.8), 0.02 * k * Math.sin(t * 0.11), 0.03 * k * Math.sin(t * 0.083)));
            }
            case "ear_l", "ear_r" -> {
                int s = bone.endsWith("l") ? 1 : -1;
                p = turn(p, skull(s * 1.76, -0.02), 0, s * (0.14 * Math.sin(t * 0.09) + 0.3 * look.joy * Math.sin(t * 0.9) - 0.1), 0);
            }
            default -> {
                // The arms: upper, fore and hand, each of them hanging from its own joint
                int i = bone.endsWith("_l") ? 1 : 0, s = i * 2 - 1;
                int part = bone.startsWith("upper") ? 0 : bone.startsWith("fore") ? 1 : 2;
                P rest = new P(s * REST[part].x(), REST[part].y(), REST[part].z());
                return arms[i][part].of(p.sub(rest));
            }
        }
        return turn(p, NECK, look.pitch + 0.02 * breath, look.yaw, 0.05 * Math.sin(t * 0.031) + 0.12 * look.wave * Math.sin(t * 0.25));
    }
}
