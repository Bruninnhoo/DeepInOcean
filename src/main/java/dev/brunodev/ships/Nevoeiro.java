package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Fog, and rocks that come up with it and are gone when it goes. The ship's own lights blind whoever is at the helm; only from the bow does one see the rocks in time,
 * and somebody has to stand there and shout which way they are. The rocks are no blocks: they belong to the fog, and only the ship runs into them. It lives on the server,
 * clients get a {@link Status}.
 */
public final class Nevoeiro {
    /** What a click names that warns the helm. */
    public static final BlockPos SHOUT = new BlockPos(0, -114, 0);
    public static final int AHEAD = 1, LEFT = 2, RIGHT = 3, BEHIND = 4;
    /** Ticks it stays over a ship that lies still; at full speed one is out of it in a quarter of that. */
    private static final int LASTS = 6000;
    /** Ticks until it is thick, and until it is gone; between two of them; and of sailing, on average, until one comes. */
    private static final int COMES = 300, GOES = 240, REST = 12000, SELDOM = 5000;
    /** One rock at most in every square of this size; seen from the ship they are there from here to there. */
    private static final double CELL = 54, NEAR = 58, FAR = 105;
    /** None of them this close to a quay, and no fog that begins this close. */
    private static final double HARBOR = 200, OFFING = 280;
    /** With less way on than this the ship only leans against a rock. */
    static final double SCRAPE = 0.05;
    private static final int HEARD = 60, BREATH = 20;

    /** x, z: in the world. seed: all the rest, see PedraBody. */
    public record Rock(double x, double z, int seed) {}

    /** thick: 0 to 1. water: height of the calm sea. call: which way somebody just shouted, 0 when nobody did, and who. */
    public record Status(float thick, double water, int call, int who, List<Rock> rocks) {
        public static final Status CLEAR = new Status(0, 0, 0, -1, List.of());

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeFloat(thick);
            if (thick <= 0) return;
            buf.writeDouble(water);
            buf.writeByte(call);
            buf.writeInt(who);
            buf.writeVarInt(rocks.size());
            for (Rock r : rocks) {
                buf.writeDouble(r.x);
                buf.writeDouble(r.z);
                buf.writeInt(r.seed);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            float thick = buf.readFloat();
            if (thick <= 0) return CLEAR;
            double water = buf.readDouble();
            int call = buf.readByte(), who = buf.readInt();
            List<Rock> rocks = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) rocks.add(new Rock(buf.readDouble(), buf.readDouble(), buf.readInt()));
            return new Status(thick, water, call, who, rocks);
        }

        public boolean isThick() {
            return thick > 0.5f;
        }
    }

    /** The bow leans out over the water, and the rocks are higher than the deck. */
    private static final List<Vec3> OVERHANG = overhang();

    private static List<Vec3> overhang() {
        List<Vec3> points = new ArrayList<>();
        for (double z = 12; z <= ShipModel.BOW; z++) for (int side = -1; side <= 1; side += 2) points.add(new Vec3(side * ShipModel.halfWidth(z, ShipModel.deckAt(z)), ShipModel.deckAt(z), z));
        return points;
    }

    private final Map<Long, Rock> rocks = new LinkedHashMap<>();
    private float thick;
    /** What is left of it, and until the next. */
    private float life;
    private int rest, field, call, who = -1, called;
    private double water;
    /** For tests: it does not come by itself. */
    public boolean calm;

    public Status status() {
        return thick <= 0 ? Status.CLEAR : new Status(thick, water, called > 0 ? call : 0, who, List.copyOf(rocks.values()));
    }

    public boolean isThick() {
        return thick > 0.5f;
    }

    /** Is there any, or on its way? */
    public boolean isHere() {
        return thick > 0 || life > 0;
    }

    public void begin(ServerLevel level, ShipEntity ship) {
        if (life > 0) return;
        if (thick <= 0) field = level.getRandom().nextInt();
        life = LASTS;
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer) Haunting.sound(level, ship, ship.riders().get(id).local, ShipSounds.GROAN.get(), 0.8f);
    }

    public void end() {
        life = 0;
    }

    /** For tests: a rock there, whatever the fog would do. */
    public void raise(double x, double z, int seed) {
        rocks.put(Long.MIN_VALUE + rocks.size(), new Rock(x, z, seed));
        thick = 1;
        life = LASTS;
    }

    void tick(ServerLevel level, ShipEntity ship) {
        if (rest > 0) rest--;
        if (called > 0) called--;
        if (!isHere()) {
            if (!calm && rest == 0 && ship.trouble().isOn() && ship.crew() > 0 && Math.abs(ship.speed()) > 0.1 && !ship.haunting().isActive() && fromQuay(ship, ship.getX(), ship.getZ()) > OFFING && level.getRandom().nextFloat() < ship.omen() / SELDOM) begin(level, ship);
            return;
        }
        if (life > 0) {
            // It is a bank: whoever moves gets out of it sooner. Nobody aboard, nothing happens
            life = ship.isMoored() ? 0 : Math.max(0, life - (ship.crew() == 0 ? 0 : 1 + 3 * (float) Math.min(1, Math.abs(ship.speed()) / 0.35)));
            if (life == 0) {
                rest = REST;
            }
        }
        thick = Math.clamp(thick + (life > 0 ? 1f / COMES : -1f / GOES), 0, 1);
        if (thick == 0) {
            rocks.clear();
            water = 0;
            return;
        }
        if (water == 0) water = ship.getY() + ShipShape.DRAFT;
        if (ship.tickCount(10)) rise(level, ship);
    }

    private static double fromQuay(ShipEntity ship, double x, double z) {
        if (ship.contract().quay() == null) return Double.MAX_VALUE;
        Vec3 at = ship.contract().quay().middle();
        return Math.hypot(at.x - x, at.z - z);
    }

    private static double part(int h) {
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFFFF) / (double) 0x1000000;
    }

    /** New ones come up ahead, out of sight, and those far behind are forgotten. */
    private void rise(ServerLevel level, ShipEntity ship) {
        double x = ship.getX(), z = ship.getZ();
        rocks.values().removeIf(r -> Math.hypot(r.x - x, r.z - z) > FAR + 25);
        if (life <= 0) return;
        for (int cx = (int) Math.floor((x - FAR) / CELL); cx <= (x + FAR) / CELL; cx++) for (int cz = (int) Math.floor((z - FAR) / CELL); cz <= (z + FAR) / CELL; cz++) {
            int h = field + cx * 374761393 + cz * 668265263;
            long key = (long) cx << 32 | cz & 0xFFFFFFFFL;
            if (rocks.containsKey(key) || part(h) > 0.8) continue;
            double rx = (cx + 0.28 + 0.44 * part(h + 1)) * CELL, rz = (cz + 0.28 + 0.44 * part(h + 2)) * CELL, far = Math.hypot(rx - x, rz - z);
            if (far < NEAR || far > FAR || fromQuay(ship, rx, rz) < HARBOR) continue;
            BlockPos at = BlockPos.containing(rx, water - 0.7, rz);
            if (level.hasChunkAt(at) && level.getFluidState(at).is(FluidTags.WATER)) rocks.put(key, new Rock(rx, rz, h));
        }
    }

    // ---- running into them ----

    /** How far the hull would be inside a rock there; 0: not at all. */
    private double depth(ShipPose at) {
        double most = 0;
        for (Rock r : rocks.values()) {
            if (Math.hypot(r.x - at.x(), r.z - at.z()) > ShipShape.RADIUS + 9) continue;
            most = Math.max(most, Math.max(depth(at, r, ShipShape.get().outline(), 1.08), depth(at, r, OVERHANG, 0.8)));
        }
        return most;
    }

    private static double depth(ShipPose at, Rock r, List<Vec3> hull, double wide) {
        double most = 0;
        for (Vec3 point : hull) {
            Vec3 w = at.toWorld(point);
            double dx = w.x - r.x, dz = w.z - r.z, d = Math.hypot(dx, dz);
            if (d < 9) most = Math.max(most, PedraBody.edge(r.seed, Math.atan2(dz, dx)) * wide - d);
        }
        return most;
    }

    /** Is a rock in the way from here to there? One that is stuck may always get out. */
    boolean blocks(ShipPose from, ShipPose to) {
        if (!isThick() || rocks.isEmpty()) return false;
        double d = depth(to);
        return d > 0 && d >= depth(from);
    }

    // ---- the lookout ----

    /** Up on the fore deck, in the open: from here one sees through it. */
    public static boolean isLookout(Vec3 l) {
        return l.z > ShipModel.FORE - 0.5 && l.y > ShipModel.FORE_DECK - 0.6;
    }

    /** Which way that is, for whoever stands at the helm. way: in ship space */
    public static int side(Vec3 way) {
        double a = Math.toDegrees(Math.atan2(way.x, way.z));
        return Math.abs(a) < 10 ? AHEAD : Math.abs(a) > 115 ? BEHIND : a > 0 ? LEFT : RIGHT;
    }

    void shout(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || !isThick() || !isLookout(rider.local) || called > HEARD - BREATH) return;
        call = side(ship.pose().unrotate(player.getViewVector(1)));
        who = player.getId();
        called = HEARD;
        // One can tell them apart without looking
        level.playSound(null, player, ShipSounds.WHISTLE.get(), SoundSource.PLAYERS, 3, call == LEFT ? 0.8f : call == RIGHT ? 1.25f : 1);
    }

    void save(ValueOutput out) {
        out.putFloat("fog", thick);
        out.putFloat("fogLeft", life);
        out.putInt("fogRest", rest);
        out.putInt("fogField", field);
    }

    void load(ValueInput in) {
        thick = in.getFloatOr("fog", 0);
        life = in.getFloatOr("fogLeft", 0);
        rest = in.getIntOr("fogRest", 0);
        field = in.getIntOr("fogField", 0);
    }
}
