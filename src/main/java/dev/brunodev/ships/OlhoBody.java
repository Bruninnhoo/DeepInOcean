package dev.brunodev.ships;

import dev.brunodev.ships.ShipModel.P;

/**
 * What {@link Olho} looks like: an eye in a hide of plates, with thorns of bone for lashes and a few more eyes in the folds. It is of the same kind as
 * {@link Leviathan}: hard edges, nothing round about it but the eyeball. That has a radius of 1, and looks along +z.
 *
 * <p>Cut in Blender, by tools/blender/olho.py, and read from assets/ships/models/entity/olho.obj; its skin is painted by tools/OlhoTexture. Here is only how it
 * moves: the two lids turn about the middle of the ball, and the ball turns to look. Plain Java.
 */
public final class OlhoBody {
    /** How far the lids are cut open in the file, over the eye and under it; from there they only close. */
    private static final double OPEN_UP = 0.42, OPEN_LOW = 0.56;

    private final ObjModel model = ObjModel.of("olho");

    /** Around x, through the middle of the ball. */
    private static P tip(P p, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return new P(p.x(), p.y() * c - p.z() * s, p.y() * s + p.z() * c);
    }

    /** A lid moves at its rim and hardly at all at the back of the head, where the two meet. */
    private static P close(P p, double angle) {
        return tip(p, angle * Math.clamp((p.z() + 0.6) / 1.4, 0, 1));
    }

    /** @param open 0 to 1: its lids @param pitch where it looks, up, in radians */
    public ShipModel.Mesh pose(double open, double pitch, double time) {
        // Never quite still, as eyes are
        double x = 0.02 * Math.sin(Math.floor(time / 9) * 2.7), y = pitch + 0.015 * Math.sin(Math.floor(time / 13) * 1.9);
        double shut = 1 - Math.clamp(open, 0, 1);
        return model.pose(v -> switch (v.bone()) {
            case "lid_up" -> close(v.at(), shut * OPEN_UP);
            case "lid_low" -> close(v.at(), -shut * OPEN_LOW);
            default -> {
                P p = tip(v.at(), -y);
                double c = Math.cos(x), s = Math.sin(x);
                yield new P(p.x() * c + p.z() * s, p.y(), p.z() * c - p.x() * s);
            }
        });
    }
}
