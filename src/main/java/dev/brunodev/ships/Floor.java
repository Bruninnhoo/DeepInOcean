package dev.brunodev.ships;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A floor of the ship in squares of half a block, for what walks on it by itself: where it can stand, and the shortest way. */
final class Floor {
    private static final double CELL = 0.5;
    /** The open deck between the house and the forecastle, for something as tall as a man; and the two floors below, for something low. */
    static final Floor DECK = new Floor(ShipModel.DECK, -10, 19.5, 1.8, 0.6), LOWER = new Floor(ShipModel.LOWER, -23.5, 19.5, 1, 0.4), MIDDLE = new Floor(ShipModel.TWEEN, -23.5, 19.5, 1, 0.4),
        /** The same deck with the rooms of the house on it. */
        ABOARD = new Floor(ShipModel.DECK, -23.5, 19.5, 1.8, 0.6),
        /** The floors below for a man, and those of the house above the deck. */
        LOWER_TALL = new Floor(ShipModel.LOWER, -23.5, 19.5, 1.8, 0.4), MIDDLE_TALL = new Floor(ShipModel.TWEEN, -23.5, 19.5, 1.8, 0.4), CABINS = new Floor(ShipModel.CABINS, -23.5, -8.5, 1.8, 0.4), BRIDGE = new Floor(ShipModel.BRIDGE, -23.5, -8.5, 1.8, 0.4);
    private static final double WEST = -6;
    private static final int WIDE = 24;

    private final double y, aft, fore, tall, edge;
    private final int length;
    private boolean @Nullable [] open;

    private Floor(double y, double aft, double fore, double tall, double edge) {
        this.y = y;
        this.aft = aft;
        this.fore = fore;
        this.tall = tall;
        this.edge = edge;
        this.length = (int) Math.round((fore - aft) / CELL);
    }

    private Vec3 cell(int i) {
        return new Vec3(WEST + (i % WIDE + 0.5) * CELL, y, aft + (i / WIDE + 0.5) * CELL);
    }

    AABB body(Vec3 p) {
        return new AABB(p.x - 0.3, p.y + 0.05, p.z - 0.3, p.x + 0.3, p.y + tall, p.z + 0.3);
    }

    /** Is somebody with their feet here on this floor? */
    boolean has(Vec3 l) {
        return Math.abs(l.y - y) < 1.3 && l.z > aft - 0.5 && l.z < fore + 0.5;
    }

    private boolean[] open() {
        if (open != null) return open;
        boolean[] free = new boolean[WIDE * length];
        ShipShape shape = ShipShape.get();
        for (int i = 0; i < free.length; i++) {
            Vec3 p = cell(i);
            free[i] = Math.abs(p.x) < ShipModel.halfWidth(p.z, y) - edge && !shape.overlapsBut(body(p), Cooler.PEN) && !Carga.isHome(body(p)) && shape.clear(p.add(0, 0.5, 0), p.add(0, -0.3, 0)) < 1;
        }
        open = free;
        // Only what hangs together: nothing gets out of the gaps behind the machines
        List<Integer> most = List.of();
        boolean[] done = new boolean[free.length];
        for (int i = 0; i < free.length; i++) {
            if (!free[i] || done[i]) continue;
            List<Integer> part = spread(i, new int[free.length]);
            for (int k : part) done[k] = true;
            if (part.size() > most.size()) most = part;
        }
        boolean[] whole = new boolean[free.length];
        for (int k : most) whole[k] = true;
        return open = whole;
    }

    /** The one that somebody here stands on. */
    static Floor of(Vec3 l) {
        return l.y < ShipModel.TWEEN - 0.4 ? LOWER_TALL : l.y < ShipModel.DECK - 0.4 ? MIDDLE_TALL : l.y < ShipModel.CABINS - 0.4 || l.z > -11 ? ABOARD : l.y < ShipModel.BRIDGE - 0.4 ? CABINS : BRIDGE;
    }

    double height() {
        return y;
    }

    /** The nearest place where one can stand, or the same when there is none near. */
    Vec3 snap(Vec3 at) {
        int i = nearest(at);
        return i == -1 ? at : cell(i);
    }

    private int nearest(Vec3 at) {
        boolean[] free = open();
        int from = -1;
        double best = 9;
        for (int i = 0; i < free.length; i++) {
            double d = cell(i).distanceToSqr(at);
            if (!free[i] || d >= best) continue;
            best = d;
            from = i;
        }
        return from;
    }

    /** From where every square is reached first, -1 where one does not get to; in the order in which they are reached. */
    private List<Integer> spread(int from, int[] back) {
        Arrays.fill(back, -1);
        back[from] = from;
        List<Integer> reached = new ArrayList<>(List.of(from));
        ArrayDeque<Integer> queue = new ArrayDeque<>(reached);
        while (!queue.isEmpty()) {
            int i = queue.poll();
            for (int d : new int[] {1, -1, WIDE, -WIDE}) {
                int n = i + d;
                if (n < 0 || n >= back.length || Math.abs(d) == 1 && n / WIDE != i / WIDE || !open()[n] || back[n] != -1) continue;
                back[n] = i;
                queue.add(n);
                reached.add(n);
            }
        }
        return reached;
    }

    /** Every place one can walk to from here, the nearest first. */
    List<Vec3> reachable(Vec3 at) {
        int from = nearest(at);
        return from == -1 ? List.of() : spread(from, new int[open().length]).stream().map(this::cell).toList();
    }

    /** The next square on the shortest way to any place like that; null when there is none. */
    @Nullable Vec3 next(Vec3 at, Predicate<Vec3> goal) {
        int from = nearest(at);
        if (from == -1) return null;
        int[] back = new int[open().length];
        for (int i : spread(from, back)) {
            if (!goal.test(cell(i))) continue;
            while (back[i] != from) i = back[i];
            return cell(i);
        }
        return null;
    }

    /** The farthest place on the shortest way there that one gets to in a straight line; null when there is no way. */
    @Nullable Vec3 stride(Vec3 at, Predicate<Vec3> goal) {
        int from = nearest(at);
        if (from == -1) return null;
        int[] back = new int[open().length];
        for (int i : spread(from, back)) {
            if (!goal.test(cell(i))) continue;
            while (back[i] != from && i != from && !isStraight(at, cell(i))) i = back[i];
            return cell(i);
        }
        return null;
    }

    private boolean isStraight(Vec3 a, Vec3 b) {
        int n = (int) Math.ceil(a.distanceTo(b) / 0.2);
        for (int k = 0; k <= n; k++) {
            Vec3 p = a.lerp(b, n == 0 ? 0 : k / (double) n);
            for (int c = 0; c < 4; c++) if (!isOpen(p.x + (c % 2 == 0 ? 0.2 : -0.2), p.z + (c < 2 ? 0.2 : -0.2))) return false;
        }
        return true;
    }

    private boolean isOpen(double x, double z) {
        int i = (int) Math.floor((x - WEST) / CELL), k = (int) Math.floor((z - aft) / CELL);
        return i >= 0 && i < WIDE && k >= 0 && k < length && open()[k * WIDE + i];
    }

    static Predicate<Vec3> near(List<Vec3> goals) {
        return p -> goals.stream().anyMatch(g -> g.subtract(p).horizontalDistance() < 0.8);
    }
}
