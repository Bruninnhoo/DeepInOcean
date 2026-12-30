package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Drums and crates that the net brings up, the more often and the better the farther out. They land loose on the open deck and go wherever it leans, over whoever is
 * in the way, until somebody holds one still and ties it down; in a heavy sea the lashings give. The port buys them. What goes through the opening of the net is lost.
 * Lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Carga {
    /** What the crosshair names when there is one under it. */
    public static final BlockPos IT = new BlockPos(0, -116, 0);
    public static final int COUNT = 4;
    /** What the port pays for a drum and for a crate from close by; three times that for the farthest. */
    private static final int[] PRICES = {15, 25};
    /** Fish in the net that make a haul, and how often there is one of these among them: close to the port, and how much more far out. */
    private static final int HAUL = 8;
    private static final float RARE = 0.05f, OFTEN = 0.75f;
    /** Where the net lets go of them: in front of the pen. */
    private static final Vec3[] LANDS = {new Vec3(-2.6, ShipModel.DECK, 6.4), new Vec3(-0.9, ShipModel.DECK, 6.8), new Vec3(0.8, ShipModel.DECK, 7.2)};
    /** Good places to lash them. The drums come first. */
    private static final Vec3[] HOMES = {new Vec3(5.05, ShipModel.DECK, 9.05), new Vec3(-5, ShipModel.DECK, 14.4), new Vec3(4.8, ShipModel.DECK, 8), new Vec3(-4.25, ShipModel.DECK, 15.5)};
    private static final double[] HALF = {0.4, 0.4, 0.6, 0.55};
    /** Radius of a drum. */
    public static final double ROUND = 0.36;
    /** How steep the deck must be, as a sine, before a drum rolls and a crate slides; how much of the rest pulls; what is left of the speed after a tick. */
    private static final double[] GRIP = {0.035, 0.07}, DRAG = {0.985, 0.965};
    private static final double PULL = 0.1, FASTEST = 0.5;
    /** Faster than this it knocks people down; slower one can lean against it. Up to this speed one can get a rope around it. */
    private static final double HURTS = 0.13, CATCH = 0.2;
    /** Degrees of slope that strain the lashings, one in so many ticks that one of them gives then, and ticks that a new one holds for sure. */
    private static final double STRAIN = 9;
    private static final int SELDOM = 250, HOLDS = 4800;

    /** One of them. at: the middle of its underside. spin: how far a drum has rolled, in degrees. lash: 1 when it is tied down, less while somebody is at it. */
    public record Piece(int id, Vec3 at, float yaw, float spin, float lash, boolean fast) {
        public boolean isDrum() {
            return id < 2;
        }

        public boolean isLashed() {
            return lash >= 1;
        }

        /** Edge of a crate. */
        public float size() {
            return (float) HALF[id] * 2;
        }

        AABB box() {
            return Carga.box(id, at, isLashed());
        }
    }

    public record Status(List<Piece> pieces) {
        public static final Status NONE = new Status(List.of());

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(pieces.size());
            for (Piece p : pieces) {
                buf.writeByte(p.id);
                Slick.writeVec(buf, p.at);
                buf.writeFloat(p.yaw);
                buf.writeFloat(p.spin);
                buf.writeFloat(p.lash);
                buf.writeBoolean(p.fast);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int n = buf.readByte();
            List<Piece> pieces = new ArrayList<>(n);
            for (int i = 0; i < n; i++) pieces.add(new Piece(buf.readByte(), Slick.readVec(buf), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean()));
            return new Status(pieces);
        }

        /** The first one that a look meets; null when it meets none, or something else before. */
        public @Nullable Piece aim(Vec3 eye, Vec3 end) {
            Piece best = null;
            double near = 100;
            for (Piece p : pieces) {
                Vec3 hit = p.box().clip(eye, end).orElse(null);
                if (hit == null || hit.distanceTo(eye) >= near || ShipShape.get().clear(eye, hit) < 0.97) continue;
                near = hit.distanceTo(eye);
                best = p;
            }
            return best;
        }

        /** As drawn, on the way from an older one to this. */
        public Status since(Status old, float partial) {
            return new Status(pieces.stream().map(p -> {
                for (Piece o : old.pieces) if (o.id == p.id) return new Piece(p.id, o.at.lerp(p.at, partial), Mth.rotLerp(partial, o.yaw, p.yaw), Mth.rotLerp(partial, o.spin, p.spin), p.lash, p.fast);
                return p;
            }).toList());
        }

        /** One can stand on them and against them, but not stop them when they are fast. */
        void colliders(AABB reach, List<VoxelShape> found) {
            for (Piece p : pieces) if (!p.fast && p.box().intersects(reach)) found.add(Shapes.create(p.box()));
        }
    }

    private static final class Load {
        private final int id;
        private Vec3 at, speed = Vec3.ZERO;
        private float yaw, spin, lash = 1;
        /** Ticks: until the lashing may give again; since somebody last held it; until it may be heard again; since it went overboard. */
        private int safe, idle, quiet, sinks, price;
        private boolean lost = true;

        private Load(int id) {
            this.id = id;
            at = HOMES[id];
        }

        private boolean isLashed() {
            return lash >= 1;
        }
    }

    private final Load[] loads = new Load[COUNT];
    private Status status;
    /** For tests: the lashings hold. */
    public boolean calm;

    Carga() {
        renew();
    }

    public Status status() {
        return status;
    }

    public void renew() {
        for (int i = 0; i < COUNT; i++) loads[i] = new Load(i);
        show();
    }

    /** For tests and the command: all of them, lashed down. */
    public void stock() {
        renew();
        for (Load l : loads) {
            l.lost = false;
            l.price = price(l.id, 0);
        }
        show();
    }

    private static int price(int id, float far) {
        return Math.round(PRICES[id < 2 ? 0 : 1] * (1 + 2 * far) / 5) * 5;
    }

    // ---- out of the net and to the port ----

    /** The net was emptied, so many fish. */
    void land(ServerLevel level, ShipEntity ship, int n) {
        if (!calm && n >= HAUL && level.getRandom().nextFloat() < RARE + OFTEN * ship.far()) bring(level, ship, ship.far());
    }

    /** One more on the deck, loose. @return whether there was room for it */
    public boolean bring(ServerLevel level, ShipEntity ship, float far) {
        List<Load> free = Arrays.stream(loads).filter(l -> l.lost).toList();
        if (free.isEmpty()) return false;
        int id = free.get(level.getRandom().nextInt(free.size())).id;
        for (Vec3 at : LANDS) {
            AABB box = box(id, at, false).inflate(0.1, 0, 0.1);
            if (Arrays.stream(loads).anyMatch(o -> !o.lost && box(o.id, o.at, o.isLashed()).intersects(box))) continue;
            Load l = loads[id] = new Load(id);
            l.lost = false;
            l.at = at;
            l.lash = 0;
            l.idle = 100;
            l.price = price(id, far);
            sound(level, ship, at, id < 2 ? SoundEvents.ANVIL_LAND : SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1);
            show();
            return true;
        }
        return false;
    }

    private void sell(ServerLevel level, ShipEntity ship, ServerPlayer player, Load l) {
        l.lost = true;
        ship.contract().setMoney(ship.contract().money() + l.price);
        level.playSound(null, player, SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        Catch.tell(player, (l.id < 2 ? "Tambor vendido: +$" : "Caixote vendido: +$") + l.price);
        show();
    }

    public int aboard() {
        return (int) Arrays.stream(loads).filter(l -> !l.lost && l.sinks == 0).count();
    }

    public int loose() {
        return (int) Arrays.stream(loads).filter(l -> !l.lost && !l.isLashed()).count();
    }

    private void show() {
        status = new Status(Arrays.stream(loads).filter(l -> !l.lost).map(l -> new Piece(l.id, l.at, l.yaw, l.spin, l.lash, !l.isLashed() && (l.sinks > 0 || l.speed.length() > HURTS))).toList());
    }

    private static AABB box(int id, Vec3 at, boolean lashed) {
        double r = HALF[id], high = id >= 2 ? 2 * r : lashed ? 0.95 : 2 * ROUND;
        return new AABB(at.x - r, at.y, at.z - r, at.x + r, at.y + high, at.z + r);
    }

    /** For those who walk by themselves: does one of them stand there, as long as nothing happens? */
    static boolean isHome(AABB body) {
        for (int i = 0; i < COUNT; i++) if (box(i, HOMES[i], true).intersects(body)) return true;
        return false;
    }

    private static String name(int id) {
        return id < 2 ? "TAMBOR" : "CAIXOTE";
    }

    private static void sound(ServerLevel level, ShipEntity ship, Vec3 at, SoundEvent sound, float volume) {
        FishingNet.sound(level, ship, BlockPos.containing(at), sound, volume);
    }

    // ---- the lashings ----

    /** @param which one of them, or -1 for all */
    public void loosen(ServerLevel level, ShipEntity ship, int which) {
        for (Load l : loads) {
            if (l.lost || !l.isLashed() || which >= 0 && which != l.id) continue;
            l.lash = 0;
            l.idle = 100;
            sound(level, ship, l.at, SoundEvents.LEAD_BREAK, 2);
        }
        show();
    }

    private @Nullable Load aimed(ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null) return null;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0);
        Piece p = status.aim(eye, eye.add(ship.pose().unrotate(player.getViewVector(1)).scale(Catch.REACH)));
        return p == null ? null : loads[p.id];
    }

    /** At the pier a click sells it. Else, the button held on one: it keeps still, and after two seconds or so it is tied down, wherever it is. More hands are quicker. */
    void hold(ServerLevel level, ShipEntity ship, ServerPlayer player, boolean first) {
        Load l = aimed(ship, player);
        if (l == null || l.sinks > 0) return;
        if (first && ship.contract().isDocked() && !player.isShiftKeyDown()) {
            sell(level, ship, player, l);
            return;
        }
        if (l.isLashed()) {
            if (!first || !player.isShiftKeyDown()) return;
            l.lash = 0;
            l.idle = 100;
            sound(level, ship, l.at, SoundEvents.LEAD_UNTIED, 1);
            show();
            return;
        }
        if (l.speed.length() > CATCH) {
            return;
        }
        l.speed = l.speed.scale(0.3);
        l.idle = 0;
        l.lash += 0.1f;
        if (l.lash < 0.999f) {
            if (Math.round(l.lash * 10) % 3 == 1) sound(level, ship, l.at, SoundEvents.LEAD_TIED, 0.7f);
        } else {
            l.lash = 1;
            l.speed = Vec3.ZERO;
            l.spin = l.yaw = 0;
            l.safe = HOLDS;
            sound(level, ship, l.at, SoundEvents.LEAD_TIED, 1.5f);
            Catch.tell(player, name(l.id) + " amarrado!");
        }
        show();
    }

    /** A push with the shoulder. @return whether that blow was for one of them */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Load l = aimed(ship, player);
        if (l == null || l.isLashed() || l.sinks > 0) return false;
        Vec3 way = ship.pose().unrotate(player.getViewVector(1)).multiply(1, 0, 1);
        if (way.length() > 0.01) l.speed = l.speed.add(way.normalize().scale(l.id < 2 ? 0.11 : 0.08));
        sound(level, ship, l.at, l.id < 2 ? SoundEvents.COPPER_GOLEM_STEP : SoundEvents.ARMOR_STAND_HIT, 1);
        return true;
    }

    /** For tests. */
    public void shove(int which, Vec3 speed) {
        loads[which].speed = loads[which].speed.add(speed);
    }

    /** For tests. */
    public void put(int which, Vec3 at) {
        loads[which].at = at;
        show();
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        boolean strains = !calm && ship.trouble().isOn() && ship.crew() > 0 && !ship.isMoored() && ship.tilt(1).slope() > STRAIN;
        for (Load l : loads) {
            if (l.lost) continue;
            if (l.safe > 0) l.safe--;
            if (l.quiet > 0) l.quiet--;
            if (l.isLashed()) {
                // Never more than they can run after
                if (strains && l.safe == 0 && loose() <= ship.crew() && level.getRandom().nextInt(SELDOM) == 0) loosen(level, ship, l.id);
            } else if (l.sinks > 0) sink(level, ship, l);
            else {
                if (l.idle++ > 8) l.lash = Math.max(0, l.lash - 0.02f);
                slide(level, ship, l);
            }
        }
        bump(level, ship);
        show();
    }

    private void slide(ServerLevel level, ShipEntity ship, Load l) {
        int kind = l.id < 2 ? 0 : 1;
        Vec3 down = ship.tilt(1).down().multiply(1, 0, 1);
        double steep = down.length();
        if (steep > GRIP[kind]) l.speed = l.speed.add(down.scale((steep - GRIP[kind]) / steep * PULL));
        l.speed = l.speed.scale(DRAG[kind]);
        double fast = l.speed.length();
        if (fast > FASTEST) l.speed = l.speed.scale(FASTEST / fast);
        if (fast < 0.004) {
            l.speed = Vec3.ZERO;
            return;
        }
        Vec3 from = l.at;
        double x = l.speed.x, z = l.speed.z, hit = 0;
        if (isFree(l, from.add(x, 0, 0))) l.at = l.at.add(x, 0, 0);
        else {
            hit = Math.abs(x);
            x *= -0.35;
        }
        if (isFree(l, l.at.add(0, 0, z))) l.at = l.at.add(0, 0, z);
        else {
            hit = Math.max(hit, Math.abs(z));
            z *= -0.35;
        }
        l.speed = new Vec3(x, 0, z);
        if (hit > 0.05) thud(level, ship, l, hit);
        turn(l, l.at.subtract(from));
        if (Math.abs(l.at.x) > ShipModel.halfWidth(l.at.z, ShipModel.DECK) + 0.1) {
            l.sinks = 1;
            Haunting.tellAll(level, ship, "O " + name(l.id) + " CAIU NO MAR!");
            return;
        }
        run(level, ship, l);
        if (l.id < 2 && fast > 0.05 && ship.tickCount % 12 == 0) sound(level, ship, l.at, SoundEvents.IRON_GOLEM_STEP, (float) Math.min(1.5, fast * 5));
    }

    /** A drum rolls ahead, whichever way around; a crate twists a little. */
    private static void turn(Load l, Vec3 moved) {
        double far = moved.length();
        if (far < 1e-4) return;
        if (l.id >= 2) {
            l.yaw = (float) Math.clamp(l.yaw + moved.x * 9, -11, 11);
            return;
        }
        float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(moved.x, moved.z)) - l.yaw);
        int ahead = Math.abs(off) <= 90 ? 1 : -1;
        if (ahead < 0) off = Mth.wrapDegrees(off + 180);
        l.yaw = Mth.wrapDegrees(l.yaw + Math.clamp(off, -14, 14));
        l.spin = Mth.wrapDegrees(l.spin + ahead * (float) Math.toDegrees(far / ROUND));
    }

    private static boolean isFree(Load l, Vec3 to) {
        // Not into the house nor under the forecastle, nor down any stairs
        if (to.z < -9.2 || to.z > 19.2) return false;
        ShipShape shape = ShipShape.get();
        if (Math.abs(to.x) < ShipModel.halfWidth(to.z, ShipModel.DECK) - 0.3 && shape.clear(to.add(0, 0.3, 0), to.add(0, -0.3, 0)) >= 1) return false;
        return !shape.overlaps(box(l.id, to, false).setMinY(to.y + 0.06)) || shape.overlaps(box(l.id, l.at, false).setMinY(to.y + 0.06));
    }

    private static void thud(ServerLevel level, ShipEntity ship, Load l, double hit) {
        if (l.quiet > 0) return;
        l.quiet = 8;
        sound(level, ship, l.at, l.id < 2 ? SoundEvents.ANVIL_LAND : SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, (float) Math.min(1.5, hit * 4));
    }

    /** Over whoever is in the way. Slow, it is stopped by them instead. */
    private void run(ServerLevel level, ShipEntity ship, Load l) {
        double fast = l.speed.length();
        AABB box = box(l.id, l.at, false);
        if (fast > HURTS) ship.caranguejos().runOver(level, ship, box, l.speed);
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || ship.isDown(id) || ship.isCaught(id)) continue;
            if (!DeckCollision.localBox(player, ship.riders().get(id).local).intersects(box)) continue;
            if (fast <= HURTS) {
                l.speed = l.speed.scale(0.5);
                continue;
            }
            ship.fall(level, player, l.speed, -1, 0.25 + fast, 0);
            player.hurtServer(level, level.damageSources().generic(), (float) (1 + fast * 8));
            sound(level, ship, l.at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.5f);
            Haunting.tellAll(level, ship, player.getName().getString().toUpperCase(java.util.Locale.ROOT) + " FOI ATROPELADO POR UM " + name(l.id) + "!");
            l.speed = l.speed.scale(0.6);
        }
    }

    /** Against each other: the one that comes passes most of its speed on. A lashed one is a wall. */
    private void bump(ServerLevel level, ShipEntity ship) {
        for (int i = 0; i < COUNT; i++) for (int k = i + 1; k < COUNT; k++) {
            Load a = loads[i], b = loads[k];
            if (a.lost || b.lost || a.sinks > 0 || b.sinks > 0 || a.isLashed() && b.isLashed()) continue;
            double x = HALF[i] + HALF[k] - Math.abs(b.at.x - a.at.x), z = HALF[i] + HALF[k] - Math.abs(b.at.z - a.at.z);
            if (x <= 0 || z <= 0) continue;
            Vec3 n = x < z ? new Vec3(Math.signum(b.at.x - a.at.x + 1e-9), 0, 0) : new Vec3(0, 0, Math.signum(b.at.z - a.at.z + 1e-9));
            double deep = Math.min(x, z), meet = a.speed.subtract(b.speed).dot(n);
            double wa = a.isLashed() ? 0 : b.isLashed() ? 1 : 0.5, wb = 1 - wa;
            Vec3 toA = a.at.add(n.scale(-deep * wa)), toB = b.at.add(n.scale(deep * wb));
            if (wa > 0 && isFree(a, toA)) a.at = toA;
            if (wb > 0 && isFree(b, toB)) b.at = toB;
            if (meet <= 0) continue;
            a.speed = a.speed.add(n.scale(-meet * 1.4 * wa));
            b.speed = b.speed.add(n.scale(meet * 1.4 * wb));
            if (meet > 0.05) thud(level, ship, a.isLashed() ? b : a, meet);
        }
    }

    private static void sink(ServerLevel level, ShipEntity ship, Load l) {
        l.sinks++;
        l.at = l.at.add(Math.signum(l.at.x) * Math.max(0.06, Math.abs(l.speed.x) * 0.7), -0.03 * l.sinks, 0);
        l.spin = Mth.wrapDegrees(l.spin + 12);
        if (l.at.y > ShipModel.DRAFT - 0.5) return;
        l.lost = true;
        sound(level, ship, l.at, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f);
    }

    void save(ValueOutput out) {
        for (Load l : loads) {
            ValueOutput mine = out.child("carga" + l.id);
            mine.putBoolean("lost", l.lost || l.sinks > 0);
            mine.putBoolean("loose", !l.isLashed());
            mine.putDouble("x", l.at.x);
            mine.putDouble("z", l.at.z);
            mine.putFloat("yaw", l.yaw);
            mine.putInt("price", l.price);
        }
    }

    void load(ValueInput in) {
        for (int i = 0; i < COUNT; i++) {
            Load l = loads[i] = new Load(i);
            ValueInput mine = in.childOrEmpty("carga" + i);
            l.lost = mine.getBooleanOr("lost", true);
            l.lash = mine.getBooleanOr("loose", false) ? 0 : 1;
            l.at = new Vec3(mine.getDoubleOr("x", l.at.x), l.at.y, mine.getDoubleOr("z", l.at.z));
            l.yaw = mine.getFloatOr("yaw", 0);
            l.price = mine.getIntOr("price", price(i, 0));
        }
        show();
    }
}
