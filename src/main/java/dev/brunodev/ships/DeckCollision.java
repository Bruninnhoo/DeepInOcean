package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Collision of entities with ships, solved in ship space, where the blocks are still aligned to the axes. */
public final class DeckCollision {
    /** The door of the toilet. The others, and the hatch, are up to Doors. */
    private static final VoxelShape DOOR = Shapes.create(Toilet.door(false));

    private DeckCollision() {}

    /** Entity box in ship space. It turns with the ship, which nobody notices: entity boxes are square. */
    public static AABB localBox(Entity entity, Vec3 local) {
        double r = entity.getBbWidth() / 2;
        return new AABB(local.x - r, local.y, local.z - r, local.x + r, local.y + entity.getBbHeight(), local.z + r);
    }

    /** Limits a world-space movement by every ship nearby. */
    public static Vec3 collide(Entity entity, Vec3 move) {
        for (ShipEntity ship : Ships.in(entity.level())) {
            if (ship.isNear(entity.position())) move = collide(ship, entity, move);
        }
        return move;
    }

    private static Vec3 collide(ShipEntity ship, Entity entity, Vec3 move) {
        ShipPose pose = ship.pose();
        AABB box = localBox(entity, pose.toLocal(entity.position()));
        Vec3 want = pose.unrotate(move);
        double step = entity.maxUpStep();
        List<VoxelShape> shapes = ShipShape.get().colliders(box.expandTowards(want).expandTowards(0, step, 0).expandTowards(0, -1e-5, 0), ship.doorBits());
        if (ship.isDoorShut()) shapes.add(DOOR);
        ship.freight().colliders(box.expandTowards(want).expandTowards(0, step, 0).expandTowards(0, -1e-5, 0), shapes);
        if (shapes.isEmpty()) return move;
        Vec3 got = slide(box, want, shapes);
        boolean blocked = got.x != want.x || got.z != want.z;
        boolean landed = got.y != want.y && want.y < 0;
        if (!blocked && got.y == want.y) return move;
        if (blocked && step > 0 && (landed || entity.onGround())) {
            AABB ground = landed ? box.move(0, got.y, 0) : box;
            double up = Shapes.collide(Direction.Axis.Y, ground, shapes, step);
            Vec3 across = slide(ground.move(0, up, 0), new Vec3(want.x, 0, want.z), shapes);
            if (across.horizontalDistanceSqr() > got.horizontalDistanceSqr() + 1e-9) {
                double down = Shapes.collide(Direction.Axis.Y, ground.move(across.x, up, across.z), shapes, -up);
                got = new Vec3(across.x, (landed ? got.y : 0) + up + down, across.z);
                blocked = got.x != want.x || got.z != want.z;
            }
        }
        // Keep the exact input where nothing was hit: Entity.move compares the numbers to detect collisions
        Vec3 world = blocked ? pose.rotate(got) : move;
        return new Vec3(world.x, got.y == want.y ? move.y : got.y, world.z);
    }

    private static Vec3 slide(AABB box, Vec3 move, List<VoxelShape> shapes) {
        double x = move.x, y = move.y, z = move.z;
        if (y != 0) {
            y = Shapes.collide(Direction.Axis.Y, box, shapes, y);
            box = box.move(0, y, 0);
        }
        boolean zFirst = Math.abs(x) < Math.abs(z);
        if (zFirst && z != 0) {
            z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
            box = box.move(0, 0, z);
        }
        if (x != 0) {
            x = Shapes.collide(Direction.Axis.X, box, shapes, x);
            box = box.move(x, 0, 0);
        }
        if (!zFirst && z != 0) z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
        return new Vec3(x, y, z);
    }

    /** Is there deck right under these feet? */
    public static boolean supported(ShipEntity ship, Entity entity, Vec3 local, double depth) {
        AABB box = localBox(entity, local);
        List<VoxelShape> shapes = ShipShape.get().colliders(box.expandTowards(0, -depth, 0), ship.doorBits());
        ship.freight().colliders(box.expandTowards(0, -depth, 0), shapes);
        return Shapes.collide(Direction.Axis.Y, box, shapes, -depth) > -depth + 1e-9;
    }

    /** Moves someone the hull ran into to the nearest free spot; returns the same point when there is no overlap. */
    public static Vec3 pushOut(ShipEntity ship, Entity entity, Vec3 local) {
        ShipShape shape = ShipShape.get();
        if (!shape.overlaps(localBox(entity, local), ship.doorBits())) return local;
        boolean inside = ShipShape.isInside(local);
        for (double d = 0.05; d < ShipShape.HALF_WIDTH + 1; d += 0.05) {
            Vec3[] options = {local.add(0, d, 0), local.add(Math.copySign(d, local.x), 0, 0), local.add(0, 0, Math.copySign(d, local.z)),
                local.add(-Math.copySign(d, local.x), 0, 0), local.add(0, 0, -Math.copySign(d, local.z)), local.add(0, -d, 0)};
            // Up and down only for small steps: otherwise the hull would scoop swimmers onto the deck
            for (int i = d <= 0.6 ? 0 : 1; i < (d <= 0.6 ? 6 : 5); i++) {
                if (!inside && ShipShape.isInside(options[i])) continue;   // a swimmer must not end up in the hold
                if (!shape.overlaps(localBox(entity, options[i]), ship.doorBits())) return options[i];
            }
        }
        return local;
    }
}
