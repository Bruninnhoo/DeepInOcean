package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Heavy doors, that have to be undone and pushed for as long as it takes, and the hatch in the deck through which the fish go down to the factory. Whoever does not look goes the same way.
 * All of it fits in one number: a bit for every door that is shut, and one for the hatch when it is open.
 */
public final class Doors {
    public static final String HATCH = "hatch";
    private static final int COUNT = ShipModel.DOORS.size(), HATCH_OPEN = 1 << 30;
    /** Far enough for a hand at the end of an arm, wherever the client says it is. */
    private static final double REACH = 6;
    /** Water that comes down the open hatch, per tick, while a big wave goes over the deck. */
    private static final float POURS = 0.0022f;
    private static final AABB[] SHUT = new AABB[COUNT], OPEN = new AABB[COUNT];
    private static final VoxelShape[] SHAPES = new VoxelShape[COUNT * 2];
    private static final AABB SHAFT = new AABB(-ShipModel.HATCH_X, ShipModel.TWEEN + 0.85, ShipModel.HATCH_FROM, ShipModel.HATCH_X, ShipModel.HATCH_TOP + 0.3, ShipModel.HATCH_TO);

    static {
        for (int i = 0; i < COUNT; i++) {
            SHUT[i] = leaf(i, 0);
            OPEN[i] = leaf(i, 1);
            SHAPES[i] = Shapes.create(SHUT[i]);
            SHAPES[COUNT + i] = Shapes.create(OPEN[i]);
        }
    }

    /** Ticks for one person to undo the wheel or lever, and then to push the leaf all the way: watertight ones, and those of the rooms. */
    private static final int WHEEL = 24, LEVER = 9, STEEL = 48, ROOM = 28;
    /** From here on people get through, and the leaf falls to this side when nobody holds it any more. */
    private static final float HALF = 0.5f;

    /** A door on its way: far, how far it is open, and undone, how far its wheel is turned, both to 100. */
    public record Move(int door, int far, int undone) {
        static void write(RegistryFriendlyByteBuf buf, List<Move> moves) {
            buf.writeByte(moves.size());
            for (Move m : moves) {
                buf.writeByte(m.door);
                buf.writeByte(m.far);
                buf.writeByte(m.undone);
            }
        }

        static List<Move> read(RegistryFriendlyByteBuf buf) {
            List<Move> moves = new ArrayList<>();
            for (int n = buf.readByte(); n > 0; n--) moves.add(new Move(buf.readByte(), buf.readByte(), buf.readByte()));
            return moves;
        }
    }

    private int bits;
    private final float[] far = new float[COUNT], undone = new float[COUNT], speed = new float[COUNT];
    /** What those who hold it want: 1 open, -1 shut, 0 nobody does. */
    private final int[] goal = new int[COUNT];

    Doors() {
        settle();
    }

    /** Every door at rest, where the bits say. */
    private void settle() {
        for (int i = 0; i < COUNT; i++) {
            far[i] = undone[i] = isShut(bits, i) ? 0 : 1;
            speed[i] = goal[i] = 0;
        }
    }

    /** Those that are not at rest. */
    public List<Move> moves() {
        List<Move> moves = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) if (far[i] > 0 && far[i] < 1 || far[i] == 0 && undone[i] > 0) moves.add(new Move(i, Math.round(far[i] * 100), Math.round(undone[i] * 100)));
        return moves;
    }

    /** Is that near enough to the door to have a hand on it? */
    public static boolean reaches(Vec3 local, int door) {
        return local.distanceTo(SHUT[door].getCenter()) <= REACH;
    }

    private static AABB leaf(int i, double open) {
        ShipModel.P a = ShipModel.DOORS.get(i).hinge(), b = ShipModel.DOORS.get(i).end(open);
        return new AABB(a.x(), a.y(), a.z(), b.x(), a.y() + 2.03, b.z()).inflate(0.035, 0, 0.035);
    }

    /** What a click on a door names. */
    public static BlockPos at(int i) {
        return new BlockPos(i, -110, 0);
    }

    /** The door that goes by this name, or -1. */
    public static int index(BlockPos block) {
        return block.getY() == -110 && block.getZ() == 0 && block.getX() >= 0 && block.getX() < COUNT ? block.getX() : -1;
    }

    public static boolean isShut(int bits, int door) {
        return (bits >> door & 1) != 0;
    }

    public static boolean isHatchOpen(int bits) {
        return (bits & HATCH_OPEN) != 0;
    }

    public int bits() {
        return bits;
    }

    /** The shut door that something of this size would run into, or -1. */
    static int shutAt(int bits, AABB body) {
        for (int i = 0; i < COUNT; i++) if (isShut(bits, i) && SHUT[i].intersects(body)) return i;
        return -1;
    }

    /** What stands in somebody's way there. */
    static void colliders(int bits, AABB reach, List<VoxelShape> found) {
        for (int i = 0; i < COUNT; i++) {
            boolean shut = isShut(bits, i);
            if ((shut || ShipModel.DOORS.get(i).inTheWay()) && (shut ? SHUT : OPEN)[i].intersects(reach)) found.add(SHAPES[shut ? i : COUNT + i]);
        }
    }

    /** The door that someone looks at, before anything else that could be clicked; null when it is none. */
    public static @Nullable BlockPos aim(int bits, Vec3 eye, Vec3 end) {
        int best = -1;
        Vec3 at = end;
        for (int i = 0; i < COUNT; i++) {
            Vec3 hit = (isShut(bits, i) ? SHUT : OPEN)[i].clip(eye, end).orElse(null);
            if (hit == null || hit.distanceToSqr(eye) >= at.distanceToSqr(eye)) continue;
            best = i;
            at = hit;
        }
        return best == -1 || ShipShape.get().clear(eye, at) < 0.97 || ShipShape.get().partAt(eye, at) != null ? null : at(best);
    }

    /** Somebody puts a hand on it. Whoever comes to help pushes the same way. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player, int door) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || !reaches(rider.local, door)) return;
        if (goal[door] != 0 && ship.machinery().holding(at(door)).stream().anyMatch(id -> id != player.getId())) return;
        goal[door] = isShut(bits, door) ? 1 : -1;
    }

    /** Hands undo the wheel, then the weight has to be brought to move. Let go of halfway, it falls to the side it is nearer to. */
    private void swing(ServerLevel level, ShipEntity ship, int i) {
        boolean steel = ShipModel.DOORS.get(i).steel();
        List<ServerPlayer> hands = new ArrayList<>();
        if (goal[i] != 0) for (int id : ship.machinery().holding(at(i))) {
            Rider rider = ship.riders().get(id);
            if (rider != null && reaches(rider.local, i) && level.getEntity(id) instanceof ServerPlayer player) hands.add(player);
        }
        if (hands.isEmpty()) goal[i] = 0;
        int n = Math.clamp(hands.size(), 1, 2);
        float turn = (float) n / (steel ? WHEEL : LEVER);
        if (far[i] == 0 && goal[i] <= 0) {
            if (undone[i] == 0) return;
            undone[i] = Math.max(0, undone[i] - turn);
            if (undone[i] == 0) {
                goal[i] = 0;
                sound(level, ship, i, steel ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.6f, 0.7f);
            }
            return;
        }
        if (far[i] == 1 && goal[i] >= 0) {
            goal[i] = 0;
            return;
        }
        if (far[i] == 0 && undone[i] < 1) {
            if (undone[i] == 0 || steel && (int) (undone[i] * 3) != (int) ((undone[i] + turn) * 3)) sound(level, ship, i, steel ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.5f, steel ? 0.55f : 0.8f);
            undone[i] = Math.min(1, undone[i] + turn);
            return;
        }
        if (far[i] == 0 || far[i] == 1) sound(level, ship, i, steel ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.WOODEN_DOOR_OPEN, 0.8f, 0.55f);
        int way = goal[i] != 0 ? goal[i] : far[i] < HALF ? -1 : 1;
        speed[i] += (way * n * downhill(ship, i, way) / (steel ? STEEL : ROOM) - speed[i]) * 0.14f;
        float next = Math.clamp(far[i] + speed[i], 0, 1);
        boolean opens = next >= HALF;
        if (opens == isShut(bits, i)) {
            if (isTaken(level, ship, (opens ? OPEN : SHUT)[i].inflate(0.28, 0, 0.28), opens && !ShipModel.DOORS.get(i).inTheWay())) {
                for (ServerPlayer player : hands) Catch.tell(player, "Tem alguém no meio da porta");
                speed[i] = goal[i] = 0;
                return;
            }
            bits = opens ? bits & ~(1 << i) : bits | 1 << i;
        }
        far[i] = next;
        if (next > 0 && next < 1) return;
        speed[i] = 0;
        if (next == 1) goal[i] = 0;
        sound(level, ship, i, steel ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_CLOSE, next == 0 ? 1.2f : 0.6f, 0.6f);
        // It gives those away who were in a hurry
        ship.haunting().cellar().hears(SHUT[i].getCenter(), next == 0 ? 20 : 10);
    }

    /** The way the deck leans helps, or it does not. */
    private float downhill(ShipEntity ship, int i, int way) {
        ShipModel.Door door = ShipModel.DOORS.get(i);
        Tilt tilt = ship.tilt(1);
        double a = Math.toRadians(door.shut() + (door.open() - door.shut()) * far[i]), s = way * Math.signum(door.open() - door.shut());
        return (float) Math.clamp(1 + 3 * s * (-tilt.roll() * Math.cos(a) - tilt.pitch() * Math.sin(a)), 0.5, 1.5);
    }

    private static void sound(ServerLevel level, ShipEntity ship, int door, SoundEvent sound, float volume, float pitch) {
        Vec3 w = ship.pose().toWorld(SHUT[door].getCenter());
        level.playSound(null, w.x, w.y, w.z, sound, SoundSource.BLOCKS, volume, pitch * (0.95f + level.getRandom().nextFloat() * 0.1f));
    }

    /** Would the leaf go right through somebody? */
    private static boolean isTaken(ServerLevel level, ShipEntity ship, AABB way, boolean harmless) {
        return !harmless && ship.riders().entrySet().stream().anyMatch(e -> level.getEntity(e.getKey()) instanceof ServerPlayer && way.contains(e.getValue().local.add(0, 0.1, 0)));
    }

    /** At once: for whatever does not ask how heavy it is. */
    public void set(ServerLevel level, ShipEntity ship, int door, boolean open) {
        bits = open ? bits & ~(1 << door) : bits | 1 << door;
        far[door] = undone[door] = open ? 1 : 0;
        speed[door] = goal[door] = 0;
        boolean steel = ShipModel.DOORS.get(door).steel();
        FishingNet.sound(level, ship, BlockPos.containing(SHUT[door].getCenter()), open ? steel ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.WOODEN_DOOR_OPEN : steel ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_CLOSE, 1);
    }

    // ---- the hatch ----

    /** A click opens it; then what someone carries goes down; at the pier the catch comes up, box by box; and with nothing to do it closes. */
    void clickHatch(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (!isHatchOpen(bits)) {
            setHatch(level, ship, true);
            return;
        }
        if (ship.cooler().drop(level, ship, player)) return;
        if (ship.contract().isDocked() && (Contract.box(player) != null || ship.cargo() > 0)) {
            if (Contract.box(player) == null) ship.contract().unload(level, ship, player);
            return;
        }
        if (isTaken(level, ship, SHAFT, false)) {
            Catch.tell(player, "Tem alguém no alçapão!");
            return;
        }
        setHatch(level, ship, false);
    }

    public void setHatch(ServerLevel level, ShipEntity ship, boolean open) {
        bits = open ? bits | HATCH_OPEN : bits & ~HATCH_OPEN;
        FishingNet.sound(level, ship, ShipShape.get().part(HATCH), open ? SoundEvents.WOODEN_TRAPDOOR_OPEN : SoundEvents.WOODEN_TRAPDOOR_CLOSE, 1.2f);
    }

    /** Over the opening, or already on the way down? */
    static boolean isInShaft(Vec3 l) {
        return SHAFT.contains(l);
    }

    public void tick(ServerLevel level, ShipEntity ship) {
        for (int i = 0; i < COUNT; i++) swing(level, ship, i);
        if (!isHatchOpen(bits)) return;
        // Fish that hop or are thrown into it land on the conveyor, too
        for (Map.Entry<Integer, Rider> e : List.copyOf(ship.riders().entrySet())) {
            if (!isInShaft(e.getValue().local) || e.getValue().local.y > ShipModel.DECK || !(level.getEntity(e.getKey()) instanceof ItemEntity item) || !item.getItem().is(ItemTags.FISHES)) continue;
            int left = item.getItem().getCount() - ship.cooler().catchFalling(level, ship, item.getItem());
            if (left <= 0) item.discard();
            else item.setItem(item.getItem().copyWithCount(left));
        }
        if (ship.isShaken() && !ship.trouble().isPeaceful()) ship.leaks().setLevel(ship.leaks().level() + POURS);
    }

    void save(ValueOutput out) {
        out.putInt("doors", bits);
    }

    void load(ValueInput in) {
        bits = in.getIntOr("doors", 0);
        settle();
    }
}
