package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** What the ship is made of as far as physics cares: boxes from {@link ShipModel}, looked up by column. */
public final class ShipShape {
    /** Height of the waterline above the keel. */
    public static final double DRAFT = ShipModel.DRAFT;
    /** Height of the work deck. */
    public static final double DECK = ShipModel.DECK;
    /** From the origin to the tip of the bow, the farthest point. */
    public static final double HALF_LENGTH = ShipModel.BOW;
    public static final double HALF_WIDTH = ShipModel.WIDTH;
    /** Radius of a circle around the whole ship. */
    public static final double RADIUS = 35;
    /** The most used things to right click; the others go by the name they have in ShipModel. */
    public static final BlockPos HELM = new BlockPos(0, 11, -14), THROTTLE = new BlockPos(-1, 11, -14), WINCH = new BlockPos(2, 6, 3), CRATE = new BlockPos(2, 1, 6);

    private static @Nullable ShipShape instance;

    private record Part(AABB box, VoxelShape shape, @Nullable BlockPos use) {}

    private final ShipModel model = new ShipModel();
    private @Nullable Lamps lamps;
    private final Map<BlockPos, String> names = new HashMap<>();
    private final List<Part> parts = new ArrayList<>();
    private final Map<Long, List<Part>> columns = new HashMap<>();
    /** Points of the hull below and just above the waterline that can hit land. */
    private final List<Vec3> outline = new ArrayList<>();

    public static ShipShape get() {
        if (instance == null) instance = new ShipShape();
        return instance;
    }

    private ShipShape() {
        for (ShipModel.Solid s : model.solids) {
            AABB box = new AABB(s.x0(), s.y0(), s.z0(), s.x1(), s.y1(), s.z1());
            BlockPos use = s.part() == null ? null : switch (s.part()) {
                case "helm" -> HELM;
                case "throttle" -> THROTTLE;
                case "winch" -> WINCH;
                case "crate" -> CRATE;
                default -> BlockPos.containing(box.getCenter());
            };
            if (use != null) names.put(use, s.part());
            Part part = new Part(box, Shapes.create(box), use);
            parts.add(part);
            for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) columns.computeIfAbsent(column(x, z), k -> new ArrayList<>()).add(part);
            }
        }
        for (double y : new double[] {0.4, 2, 4}) {
            for (double z = ShipModel.STERN; z <= ShipModel.BOW; z++) {
                double w = ShipModel.halfWidth(z, y);
                if (w <= 0) continue;
                outline.add(new Vec3(w, y, z));
                outline.add(new Vec3(-w, y, z));
            }
            for (double x = -4; x <= 4; x++) outline.add(new Vec3(x, y, ShipModel.STERN + 2));
        }
        for (double z = ShipModel.STERN + 2; z < 25; z += 2) outline.add(new Vec3(0, 0.5, z));
    }

    private static long column(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    public @Nullable String partName(BlockPos part) {
        return names.get(part);
    }

    public BlockPos part(String name) {
        for (Map.Entry<BlockPos, String> e : names.entrySet()) if (e.getValue().equals(name)) return e.getKey();
        throw new IllegalArgumentException(name);
    }

    public ShipModel model() {
        return model;
    }

    /** Client: where the light of the ship's lamps gets to. */
    public Lamps lamps() {
        if (lamps == null) lamps = new Lamps(model);
        return lamps;
    }

    public List<Vec3> outline() {
        return outline;
    }

    public boolean isLadder(Vec3 l) {
        double x = Math.abs(l.x);
        return x > HALF_WIDTH - 0.3 && x < HALF_WIDTH + 0.8 && Math.abs(l.z - ShipModel.LADDER_Z) < 0.6 && l.y > -0.2 && l.y < DECK + 0.3;
    }

    /** Dry space below the deck. */
    public static boolean isInside(Vec3 l) {
        return ShipModel.inside(l.x, l.y, l.z);
    }

    /** Height of the highest thing over this point of the ship, which keeps the rain out below; NaN when there is no ship there. */
    public double roof(double x, double z) {
        double top = Double.NaN;
        for (Part part : columns.getOrDefault(column(Mth.floor(x), Mth.floor(z)), List.of())) {
            AABB b = part.box;
            if (x >= b.minX && x <= b.maxX && z >= b.minZ && z <= b.maxZ && !(b.maxY <= top)) top = b.maxY;
        }
        return top;
    }

    private List<Part> near(AABB box) {
        List<Part> found = new ArrayList<>();
        AABB reach = box.inflate(1e-4);
        for (int x = Mth.floor(reach.minX); x <= Mth.floor(reach.maxX); x++) {
            for (int z = Mth.floor(reach.minZ); z <= Mth.floor(reach.maxZ); z++) {
                for (Part part : columns.getOrDefault(column(x, z), List.of())) {
                    if (part.box.intersects(reach) && !found.contains(part)) found.add(part);
                }
            }
        }
        return found;
    }

    /** Collision shapes, in ship space, that touch the box. */
    public List<VoxelShape> colliders(AABB box, int doors) {
        List<VoxelShape> shapes = new ArrayList<>();
        for (Part part : near(box)) if (!isGone(part, doors)) shapes.add(part.shape);
        Doors.colliders(doors, box, shapes);
        return shapes;
    }

    /** The cover of the hatch is only there while it is closed. */
    private boolean isGone(Part part, int doors) {
        return part.use != null && Doors.isHatchOpen(doors) && Doors.HATCH.equals(names.get(part.use));
    }

    /** Does this box overlap something solid, whatever the hatch is like at the moment? */
    public boolean overlaps(AABB box, int doors) {
        AABB inner = box.deflate(1e-5);
        for (Part part : near(box)) if (part.box.intersects(inner) && !isGone(part, doors)) return true;
        return false;
    }

    public boolean overlaps(AABB box) {
        AABB inner = box.deflate(1e-5);
        for (Part part : near(box)) if (part.box.intersects(inner)) return true;
        return false;
    }

    /** The same, but for the parts of this name. */
    public boolean overlapsBut(AABB box, String name) {
        AABB inner = box.deflate(1e-5);
        for (Part part : near(box)) if (part.box.intersects(inner) && (part.use == null || !name.equals(names.get(part.use)))) return true;
        return false;
    }

    /** How far one gets from one ship-space point towards another before something solid: 1 is all the way. */
    public double clear(Vec3 from, Vec3 to) {
        double length = from.distanceTo(to), best = length;
        for (Part part : parts) {
            Vec3 hit = part.box.contains(from) ? null : part.box.clip(from, to).orElse(null);
            if (hit != null) best = Math.min(best, hit.distanceTo(from));
        }
        return length < 1e-6 ? 1 : best / length;
    }

    /** The part to use, when it is the first thing a ship-space ray touches. */
    public @Nullable BlockPos partAt(Vec3 from, Vec3 to) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (Part part : parts) {
            Vec3 hit = part.box.clip(from, to).orElse(null);
            if (hit == null) continue;
            double d = hit.distanceToSqr(from);
            if (d < bestDist) {
                bestDist = d;
                best = part.use;
            }
        }
        return best;
    }
}
