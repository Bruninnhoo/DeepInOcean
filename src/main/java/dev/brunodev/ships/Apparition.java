package dev.brunodev.ships;

import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Where something that is not there could stand aboard, for the client that makes it up. All in ship space. */
public final class Apparition {
    private Apparition() {}

    /**
     * A place on the same floor, in plain sight from the eye.
     * @param look which way the eye looks @param least how near the middle of the view it may be, as a cosine, seen from above @param most and how near at most
     * @return null when there is none
     */
    public static @Nullable Vec3 spot(Vec3 feet, Vec3 eye, Vec3 look, double near, double far, double least, double most, RandomSource random) {
        for (Floor floor : new Floor[] {Floor.LOWER, Floor.MIDDLE, Floor.ABOARD}) {
            if (!floor.has(feet)) continue;
            List<Vec3> all = floor.reachable(feet);
            Vec3 ahead = look.multiply(1, 0, 1).normalize();
            for (int i = 0; i < 60 && !all.isEmpty(); i++) {
                Vec3 p = all.get(random.nextInt(all.size())), way = p.subtract(feet).multiply(1, 0, 1);
                double d = way.length(), c = d < 0.1 ? 1 : way.dot(ahead) / d;
                if (d < near || d > far || c < least || c > most) continue;
                ShipShape shape = ShipShape.get();
                if (shape.clear(p.add(0, 0.2, 0), p.add(0, 1.8, 0)) >= 1 && shape.clear(eye, p.add(0, 1.2, 0)) >= 1 && shape.clear(eye, p.add(0, 0.4, 0)) >= 1) return p;
            }
            return null;
        }
        return null;
    }

    /** Is the way over the floor free, for something that walks upright? */
    public static boolean isFree(Vec3 from, Vec3 to) {
        return ShipShape.get().clear(from.add(0, 0.7, 0), to.add(0, 0.7, 0)) >= 1;
    }

    /** A pipe below that is whole, near enough to see it burst; -1 when there is none. */
    public static int pipe(ShipEntity ship, Vec3 eye) {
        Leaks.Status pipes = ship.pipes();
        for (int i = 0; i < ShipModel.LEAKS.size(); i++) {
            Vec3 at = Leaks.at(i).add(Leaks.out(i).scale(0.3));
            double d = at.distanceTo(eye);
            if (!pipes.isOpen(i) && (pipes.patched() >> i & 1) == 0 && pipes.fitted() != i && d > 5 && d < 18 && ShipShape.get().clear(eye, at) >= 1) return i;
        }
        return -1;
    }

    public static Vec3 pipe(int i) {
        return Leaks.at(i).add(Leaks.out(i).scale(0.3));
    }

    /** The same pipes with that one open, too. */
    public static Leaks.Status burst(Leaks.Status pipes, int i) {
        return i < 0 ? pipes : new Leaks.Status(pipes.level(), pipes.open() | 1 << i, pipes.patched(), pipes.fitted(), pipes.work(), pipes.plate());
    }
}
