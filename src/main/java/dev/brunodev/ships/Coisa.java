package dev.brunodev.ships;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Something that gets into the lowest rooms, through a leak or the open hatch. It has no eyes: it hears. Those who run, slam doors or hammer bring it near, along the
 * ceiling, and the pipes it knocks on go quiet when it is there. It breaks the lamps of the room, takes somebody by the leg and drags them off, until a friend pulls
 * them back. A flashlight only holds it off, enough of it drives it out. It grows on the fish of the tank, and comes up when nobody goes down.
 * It lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Coisa {
    /** The block that stands for whoever it drags, for those who pull them back. */
    public static final BlockPos PULL = new BlockPos(0, -121, 0);
    public static final int STILL = 0, WALKS = 1, HUNTS = 2, HOLDS = 3, EATS = 4, RECOILS = 5, LUNGES = 6;
    /** Blocks per tick. */
    private static final double CREEP = 0.1, STALK = 0.13, CHASE = 0.21, FLEE = 0.34, DRAG = 0.065, CLIMB = 0.09;
    private static final double REACH = 1.35, LAMP = 13, HELP = 3.5;
    /** From how far it hears somebody who runs, walks, stands, or creeps, and nobody who keeps low and still; and how near one has to be for it to be quiet. */
    private static final double RUNS = 15, STEPS = 7.5, BREATH = 2.6, HUSH = 1.6, NEAR = 8;
    /** Ticks: in the light until it has had enough, and every time that it is caught in it and every blow count for so many; gnawing at the cables, and until it does that again; hidden after an attack; at a shut door. */
    private static final int ENOUGH = 260, FLASH = 30, BLOW = 45, GNAWS = 160, RESTS = 2400, HIDES = 100, BANGS = 60;
    /** Ticks: until it leaves a place where it heard something; until it breaks the lamps over it; alone down there until it comes up. */
    private static final int WAITS = 90, SMASHES = 24, BORED = 2400;
    private static final float SMALL = 0.85f, GROWN = 1.5f;
    private static final Vec3 CABLES = new Vec3(-2.6, ShipModel.LOWER, -11.4), TANK = new Vec3(0, ShipModel.LOWER, 6.6), BELOW_HATCH = new Vec3(0, ShipModel.LOWER, -2.6);
    private static final SoundEvent GLASS = SoundEvents.GLASS.breakSound().orElseThrow().value(), SLIPS = SoundEvents.WOOL.stepSound().orElseThrow().value();
    private static final Floor[] FLOORS = {Floor.LOWER, Floor.MIDDLE, Floor.ABOARD};
    private static final double[] HEIGHTS = {ShipModel.LOWER, ShipModel.TWEEN, ShipModel.DECK};
    /** From each floor to the next: two stairs. */
    private static final ShipModel.Stairs[][] STAIRS = {{ShipModel.TO_HOLD, ShipModel.TO_ENGINE_FLOOR}, {ShipModel.TO_FACTORY, ShipModel.TO_ENGINES}};
    /** From a floor to the ceiling over it. */
    private static final double ROOM = 2.2;

    /**
     * @param at where it holds on, on the floor or up on the ceiling; null when it is not there @param up 0: it stands, 1: it hangs from the ceiling @param act one of the constants
     * @param victim whom it drags, or -1 @param grip how nearly they are free, in percent @param held where they are
     */
    public record Status(@Nullable Vec3 at, float yaw, float up, int act, float size, int victim, int grip, Vec3 held) {
        public static final Status NONE = new Status(null, 0, 0, STILL, 1, -1, 0, Vec3.ZERO);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(at == null ? -1 : act);
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeFloat(up);
            buf.writeFloat(size);
            buf.writeBoolean(victim != -1);
            if (victim == -1) return;
            buf.writeVarInt(victim);
            buf.writeByte(grip);
            Slick.writeVec(buf, held);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int act = buf.readByte();
            if (act < 0) return NONE;
            Vec3 at = Slick.readVec(buf);
            float yaw = buf.readFloat(), up = buf.readFloat(), size = buf.readFloat();
            return buf.readBoolean() ? new Status(at, yaw, up, act, size, buf.readVarInt(), buf.readByte(), Slick.readVec(buf)) : new Status(at, yaw, up, act, size, -1, 0, Vec3.ZERO);
        }

        /** The middle of its body: higher when it has got up. */
        public Vec3 middle() {
            return at.add(0, half() * (1 - 2 * up), 0);
        }

        double half() {
            return act == LUNGES && up < 0.5 ? Math.min(1.05, 0.9 * size) : 0.5 * size;
        }
    }

    /** @param at on the floor, even while it hangs over that place @param climb where the stairs that it is on lead to */
    private @Nullable Vec3 at, step, refuge, heard, climb, roam;
    /** highest: the last floor that it dares to go to */
    private int floor, heardFloor, climbTo, highest;
    private float yaw, up, size = SMALL, grown, grip;
    private int time, light, lit = -100, gnawed, rest, hides, banged, act, waits, smashing, alone, knock, victim = -1, struggled;
    private boolean leaving, hangs, rises, hunts;
    private Vec3 held = Vec3.ZERO;
    /** Where everybody was a moment ago, and when each of them last pulled at whoever it drags. */
    private final Map<Integer, Vec3> steps = new HashMap<>();
    private final Map<Integer, Integer> pulls = new HashMap<>();

    public Status status() {
        return at == null ? Status.NONE : new Status(at.add(0, climb == null ? ROOM * up : 0, 0), yaw, up, act, size, victim, (int) Math.min(100, grip), victim == -1 ? Vec3.ZERO : held);
    }

    /** For tests: how much of the light it can bear it has had, 0 to 1. */
    public float dazzled() {
        return Math.min(1, light / (ENOUGH * size));
    }

    public float size() {
        return size;
    }

    /** For tests: as if nobody had been down there for a long time. */
    public void bore() {
        alone = BORED + 1;
    }

    /** For tests: how nearly whoever it has is free. */
    public float grip() {
        return grip;
    }

    boolean isHere() {
        return at != null;
    }

    public boolean holds(int id) {
        return at != null && victim == id;
    }

    void renew() {
        at = null;
        victim = -1;
    }

    /** Back at the pier: the next one is a small one again. */
    void starve() {
        grown = 0;
    }

    void come(ServerLevel level, ShipEntity ship, float danger) {
        if (Doors.isHatchOpen(ship.doors().bits())) place(BELOW_HATCH);
        else {
            int open = ship.leaks().status().open();
            if (open == 0) {
                // It makes its own way in
                ship.leaks().burstAny(level, ship);
                open = ship.leaks().status().open();
            }
            place(den(Integer.numberOfTrailingZeros(open)));
        }
        size = Math.max(size, SMALL + 0.35f * danger);
        Haunting.sound(level, ship, at, ShipSounds.SCRATCH.get(), 2);
    }

    /** For tests, too. */
    public void place(Vec3 at) {
        this.at = at;
        floor = Math.max(0, floorOf(at));
        step = refuge = heard = climb = roam = null;
        light = gnawed = banged = waits = smashing = alone = 0;
        up = grip = 0;
        victim = -1;
        size = SMALL + grown;
        rest = 1200;
        hides = 40;
        knock = 40;
        leaving = rises = false;
        steps.clear();
    }

    /** On the floor before that leak. */
    private static Vec3 den(int leak) {
        Vec3 p = Leaks.at(leak).add(Leaks.out(leak).scale(0.7));
        return Floor.LOWER.snap(new Vec3(p.x, ShipModel.LOWER, p.z));
    }

    private static int floorOf(Vec3 l) {
        for (int i = 0; i < FLOORS.length; i++) if (FLOORS[i].has(l) && Math.abs(l.y - HEIGHTS[i]) < 1.2) return i;
        return -1;
    }

    // ---- what it hears ----

    /** Something loud happened there: a door slammed, somebody hammers. */
    void hears(Vec3 l, double loud) {
        if (at == null || victim != -1 || leaving) return;
        int f = floorOf(l);
        if (f < 0 || f > highest || far(l, f) > loud) return;
        heard = l;
        heardFloor = f;
        waits = 0;
    }

    /** Through a deck it hears half as well. */
    private double far(Vec3 l, int f) {
        return l.distanceTo(at) * (f == floor ? 1 : 1.7);
    }

    /** @return the nearest of those that it can hear right now */
    private @Nullable ServerPlayer listen(ServerLevel level, ShipEntity ship) {
        ServerPlayer best = null;
        double least = Double.MAX_VALUE;
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            Vec3 l = e.getValue().local, was = steps.put(e.getKey(), l);
            int f = floorOf(l);
            if (f < 0 || f > highest || ship.isDown(e.getKey()) || ship.isCaught(e.getKey()) || !(level.getEntity(e.getKey()) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()) continue;
            boolean moves = was != null && was.distanceTo(l) > 0.02;
            double loud = p.isShiftKeyDown() ? moves ? HUSH : 0 : !moves ? BREATH : p.isSprinting() ? RUNS : STEPS, d = far(l, f);
            // Once it is after somebody, it does not lose them so easily
            if (hunts && !p.isShiftKeyDown()) loud = Math.max(loud, 5);
            // Whoever has lost their mind it hears from farther away
            if (ship.haunting().sanity().isLost(p)) loud *= 1.4;
            if (d > loud || d >= least) continue;
            least = d;
            best = p;
        }
        steps.keySet().retainAll(ship.riders().keySet());
        return best;
    }

    // ---- its life aboard ----

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        time++;
        if (at == null) return;
        hunts = act == HUNTS || act == LUNGES;
        act = STILL;
        if (!night) leaving = true;
        if (victim != -1) {
            drag(level, ship);
            return;
        }
        if (ship.crew() == 0) return;
        boolean dark = !ship.machinery().powered() || ship.haunting().isDark();
        List<ServerPlayer> below = Haunting.victims(level, ship, Floor.LOWER, at);
        alone = below.isEmpty() ? alone + 1 : Math.max(0, alone - 4);
        // The deck is too bright for it, as long as the lamps burn
        highest = alone > BORED || size > 1.3f ? dark ? 2 : 1 : floor;
        if (rest > 0) rest--;
        if (hides > 0) hides--;
        if (light > 0 && time - lit > 100 && time % 4 == 0) light--;
        hang();
        if (climb != null) {
            climb();
            return;
        }
        knock(level, ship);
        ServerPlayer lamp = Haunting.lighter(level, ship, status().middle(), LAMP);
        if (lamp != null) {
            if (time - lit > 20) {
                // Caught in the light anew
                Haunting.sound(level, ship, at, ShipSounds.HISS.get(), 1.2f);
                light += FLASH;
            }
            lit = time;
            light++;
            hides = Math.max(hides, 30);
            if (refuge == null || refuge.distanceTo(at) < 1) refuge = refuge(ship.pose().toLocal(lamp.position()));
        }
        if (light >= ENOUGH * size) leaving = true;
        if (leaving) {
            leave(level, ship);
            return;
        }
        if (hides > 0) {
            // Out of the light, and it waits until that looks elsewhere
            if (refuge != null && refuge.distanceTo(at) > 0.6) walk(level, ship, refuge, FLEE);
            act = RECOILS;
            return;
        }
        refuge = null;
        ServerPlayer prey = listen(level, ship);
        if (prey != null) {
            heard = ship.riders().get(prey.getId()).local;
            heardFloor = floorOf(heard);
            waits = 0;
        }
        if (heard != null) {
            hunt(level, ship, prey);
            return;
        }
        if (rest == 0 && !dark && floor == 0) {
            if (at.distanceTo(CABLES) > 0.9) walk(level, ship, CABLES, CREEP);
            else gnaw(level, ship);
            return;
        }
        if (highest > 0 && alone > BORED) {
            rise(level, ship);
            return;
        }
        if (floor > 0) {
            go(level, ship, TANK, 0, CREEP);
            return;
        }
        if (ship.cargo() > 0) eat(level, ship);
        else wander(level, ship, 0);
    }

    /** Along the ceiling whenever there is one, unless it has work on the floor. */
    private void hang() {
        boolean free = floor < 2 && climb == null && !leaving && act != EATS && smashing == 0;
        for (ShipModel.Stairs[] pair : STAIRS) for (ShipModel.Stairs s : pair) free &= Math.abs(s.yTop() - at.y - 2.5) > 0.1 || at.x < s.x0() - 0.5 || at.x > s.x1() + 0.5 || at.z < s.z0() - 0.5 || at.z > s.z1() + 0.5;
        // It has to come down for the doors, and for the hatch over the second floor
        free &= Math.abs(at.z - ShipModel.ENGINE_BULKHEAD) > 0.9 && Math.abs(at.z - ShipModel.FISH_BULKHEAD) > 0.9;
        free &= floor != 1 || Math.abs(at.x) > ShipModel.HATCH_X + 0.6 || at.z < ShipModel.HATCH_FROM - 0.6 || at.z > ShipModel.HATCH_TO + 0.6;
        float to = free && hangs ? 1 : 0;
        up += Math.clamp(to - up, -0.14f, 0.07f);
        hangs = true;
    }

    /** The pipes tell where it is, as long as it is far away. */
    private void knock(ServerLevel level, ShipEntity ship) {
        if (--knock > 0) return;
        knock = 60 + level.getRandom().nextInt(80);
        boolean near = ship.riders().entrySet().stream().anyMatch(e -> level.getEntity(e.getKey()) instanceof ServerPlayer && e.getValue().local.distanceTo(at) < NEAR);
        if (!near) Haunting.sound(level, ship, at.add(0, 1.8, 0), ShipSounds.KNOCK.get(), 2.2f);
    }

    /** To where it heard something, over the ceiling and without a sound; and when it is somebody, at them. */
    private void hunt(ServerLevel level, ShipEntity ship, @Nullable ServerPlayer prey) {
        act = HUNTS;
        if (Haunting.isLamplit(ship, at)) {
            smash(level, ship);
            return;
        }
        smashing = 0;
        Vec3 way = heard.subtract(at).multiply(1, 0, 1);
        boolean open = heardFloor == floor && ShipShape.get().clear(at.add(0, 0.6, 0), heard.add(0, 0.6, 0)) >= 1;
        if (prey != null && open && way.length() < REACH * size) {
            grab(level, ship, prey);
            return;
        }
        if (prey == null && (heardFloor == floor && way.length() < 0.9 || waits > 0)) {
            // Here it was. It listens, right over them if they keep low
            if (++waits > WAITS) heard = null;
            return;
        }
        boolean close = prey != null && open && way.length() < 5;
        if (close) {
            hangs = way.length() > 3;
            if (time % 30 == 0) Haunting.sound(level, ship, at, ShipSounds.CLICKS.get(), 1.4f);
        }
        if (!go(level, ship, heard, heardFloor, close ? CHASE : STALK)) heard = null;
        act = close ? LUNGES : HUNTS;
    }

    /** First the light has to go. */
    private void smash(ServerLevel level, ShipEntity ship) {
        if (smashing++ == 0) Haunting.sound(level, ship, at, ShipSounds.HISS.get(), 1);
        if (smashing % 8 == 0) Machinery.particles(level, ship, at.add(0, 2, 0), true);
        if (smashing < SMASHES) return;
        smashing = 0;
        ship.haunting().smash(Lamps.room(at.x, at.y + 1, at.z));
        for (int i = 0; i < 3; i++) Haunting.sound(level, ship, at.add(0, 2, i * 2 - 2), GLASS, 1.5f);
    }

    private void gnaw(ServerLevel level, ShipEntity ship) {
        yaw = 180;
        act = EATS;
        hangs = false;
        if (time % 25 == 0) Haunting.sound(level, ship, at, ShipSounds.SCRATCH.get(), 1.5f);
        if (time % 12 == 0) Machinery.particles(level, ship, at.add(0, 0.8, -0.5), true);
        if (++gnawed < GNAWS) return;
        gnawed = 0;
        rest = RESTS;
        ship.machinery().breakDown(level, ship, Machinery.ELECTRICITY);
    }

    private void eat(ServerLevel level, ShipEntity ship) {
        if (at.distanceTo(TANK) > 0.9) {
            walk(level, ship, TANK, CREEP);
            return;
        }
        act = EATS;
        hangs = false;
        yaw = 90;
        if (time % 50 != 0) return;
        ship.stow(-1);
        if (size < GROWN) {
            grown += 0.012f;
            size = Math.min(GROWN, size + 0.012f);
        }
        Haunting.sound(level, ship, at, SoundEvents.GENERIC_EAT.value(), 1.5f);
    }

    /** Nobody comes down to it. */
    private void rise(ServerLevel level, ShipEntity ship) {
        if (!rises) {
            rises = true;
            Haunting.sound(level, ship, at, ShipSounds.CLICKS.get(), 2);
        }
        wander(level, ship, highest);
    }

    private void wander(ServerLevel level, ShipEntity ship, int to) {
        if (floor != to) {
            // Up the stairs, wherever they end
            if (!go(level, ship, FLOORS[to].snap(new Vec3(0, HEIGHTS[to], 2)), to, CREEP)) alone = 0;
            return;
        }
        if (roam == null || floorOf(roam) != floor || at.distanceTo(roam) < 0.9) {
            if (roam != null && level.getRandom().nextInt(60) != 0) return;
            List<Vec3> all = FLOORS[floor].reachable(at);
            if (all.isEmpty()) return;
            roam = all.get(level.getRandom().nextInt(all.size()));
        }
        if (!walk(level, ship, roam, CREEP)) roam = null;
    }

    // ---- whom it has ----

    private void grab(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        victim = player.getId();
        held = ship.riders().get(victim).local;
        grip = 0;
        heard = null;
        refuge = null;
        pulls.clear();
        if (Flashlight.isLit(player)) Flashlight.toggle(player);
        player.hurtServer(level, level.damageSources().generic(), 3);
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 2);
        Haunting.tellAll(level, ship, "A COISA PEGOU " + player.getName().getString().toUpperCase(Locale.ROOT) + " PELA PERNA!");
    }

    /** Off into the dark with them, as far from the others as it gets; and there it eats. */
    private void drag(ServerLevel level, ShipEntity ship) {
        Rider rider = ship.riders().get(victim);
        if (rider == null || !(level.getEntity(victim) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            // It had its meal
            if (rider != null) {
                grown += 0.15f;
                size = Math.min(GROWN, size + 0.15f);
            }
            victim = -1;
            hides = HIDES;
            return;
        }
        act = HOLDS;
        up = Math.max(0, up - 0.14f);
        grip = Math.max(0, grip - 0.2f);
        if (Haunting.lighter(level, ship, at.add(0, 0.6, 0), LAMP) != null) grip += 1.4f;
        if (grip >= 100 || leaving) {
            free(level, ship, player);
            return;
        }
        if (refuge == null) refuge = refuge(held);
        boolean there = at.distanceTo(refuge) < 0.7 || !walk(level, ship, refuge, DRAG);
        act = HOLDS;
        double a = Math.toRadians(yaw);
        Vec3 behind = at.add(-Math.sin(a) * 0.95 * size, 0.1, -Math.cos(a) * 0.95 * size);
        // Never through a wall
        if (ShipShape.get().clear(at.add(0, 0.5, 0), behind.add(0, 0.5, 0)) < 1) behind = at.add(0, 0.1, 0);
        held = held.lerp(behind, 0.3);
        rider.local = held;
        if (time % 14 == 0) Haunting.sound(level, ship, held, SLIPS, 1);
        if (time % (there ? 25 : 50) != 0) return;
        player.hurtServer(level, level.damageSources().generic(), there ? 3 : 1);
        Haunting.sound(level, ship, at, there ? SoundEvents.GENERIC_EAT.value() : ShipSounds.CLICKS.get(), 1.4f);
    }

    /** Whoever it has kicks: alone aboard that is the only way out, and it is easier then. */
    public void struggle(ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId()) || time - struggled < 3) return;
        struggled = time;
        grip += ship.crew() > 1 ? 3 : 8;
    }

    /** A friend has them by the arms. */
    public void pull(ServerLevel level, ShipEntity ship, ServerPlayer friend) {
        Rider rider = ship.riders().get(friend.getId());
        if (at == null || victim == -1 || victim == friend.getId() || rider == null || ship.isDown(friend.getId()) || rider.local.distanceTo(held) > HELP || time - pulls.getOrDefault(friend.getId(), -100) < 4) return;
        pulls.put(friend.getId(), time);
        grip += 8;
        if (time % 3 == 0) Haunting.sound(level, ship, held, SLIPS, 1.2f);
    }

    private void free(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(victim);
        victim = -1;
        rider.local = FLOORS[floor].snap(held).add(0, 0.05, 0);
        Haunting.tellAll(level, ship, player.getName().getString() + " SE SOLTOU!");
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1.4f);
        light += BLOW;
        refuge = refuge(rider.local);
        hides = HIDES;
    }

    // ---- where it goes ----

    /** As far as it gets from there. */
    private Vec3 refuge(Vec3 from) {
        return FLOORS[floor].reachable(at).stream().max(Comparator.comparingDouble(p -> p.distanceTo(from) - 0.3 * p.distanceTo(at))).orElse(at);
    }

    private void leave(ServerLevel level, ShipEntity ship) {
        if (floor > 0) {
            if (go(level, ship, TANK, 0, FLEE)) return;
        } else {
            Vec3 out = den(0);
            for (int i = 1; i < ShipModel.LEAKS.size(); i++) if (den(i).distanceTo(at) < out.distanceTo(at)) out = den(i);
            if (at.distanceTo(out) > 0.9 && walk(level, ship, out, FLEE)) return;
        }
        Haunting.sound(level, ship, at, ShipSounds.HISS.get(), 2);
        Haunting.sound(level, ship, at, SoundEvents.PLAYER_SPLASH, 1);
        at = null;
    }

    /** To a place on any floor, by the stairs. @return whether there is a way */
    private boolean go(ServerLevel level, ShipEntity ship, Vec3 goal, int to, double speed) {
        if (to == floor) return walk(level, ship, goal, speed);
        boolean rising = to > floor;
        Vec3 best = null, end = null;
        for (ShipModel.Stairs s : STAIRS[rising ? floor : floor - 1]) {
            Vec3 foot = foot(s), head = head(s), from = rising ? foot : head;
            if (best != null && best.distanceTo(at) <= from.distanceTo(at)) continue;
            best = from;
            end = rising ? head : foot;
        }
        if (best.subtract(at).horizontalDistance() > 0.8) return walk(level, ship, best, speed);
        climb = end;
        climbTo = floor + (rising ? 1 : -1);
        return true;
    }

    /** Where one stands before the first step, and past the last one. */
    static Vec3 foot(ShipModel.Stairs s) {
        return new Vec3((s.x0() + s.x1()) / 2, s.yTop() - s.drop(), s.zEnd() + s.dir() * 0.6);
    }

    static Vec3 head(ShipModel.Stairs s) {
        return new Vec3((s.x0() + s.x1()) / 2, s.yTop(), s.zTop() - s.dir() * 0.45);
    }

    private void climb() {
        act = WALKS;
        up = Math.max(0, up - 0.14f);
        Vec3 way = climb.subtract(at);
        turn(way);
        if (way.length() > CLIMB) {
            at = at.add(way.normalize().scale(CLIMB));
            return;
        }
        floor = climbTo;
        at = FLOORS[floor].snap(climb);
        climb = step = roam = null;
    }

    private void turn(Vec3 way) {
        if (way.horizontalDistance() > 0.01) yaw += Math.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(way.x, way.z)) - yaw), -30, 30);
    }

    /** @return whether there is a way */
    private boolean walk(ServerLevel level, ShipEntity ship, Vec3 goal, double speed) {
        Floor here = FLOORS[floor];
        if (step == null || time % 8 == 0 || at.distanceTo(step) < 0.02) step = here.next(at, Floor.near(List.of(goal)));
        if (step == null) return false;
        Vec3 way = step.subtract(at);
        if (way.length() > speed) way = way.normalize().scale(speed);
        turn(way);
        int door = Doors.shutAt(ship.doors().bits(), here.body(at.add(way)));
        if (door >= 0) {
            // A shut door holds it up, but not for long
            if (banged++ % 15 == 0) Haunting.sound(level, ship, at, SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 1.2f);
            if (banged < BANGS) return true;
            banged = 0;
            ship.doors().set(level, ship, door, true);
            return true;
        }
        at = at.add(way);
        act = WALKS;
        if (time % 9 == 0 && up < 0.5) Haunting.sound(level, ship, at, SoundEvents.SPIDER_STEP, 0.45f);
        return true;
    }

    // ---- getting rid of it ----

    /** Does this way through the ship, from a to b, meet it? */
    public static boolean isHit(Status it, Vec3 a, Vec3 b) {
        if (it.at() == null) return false;
        Vec3 m = it.middle();
        double w = 0.55 * it.size();
        Vec3 hit = new AABB(m, m).inflate(w, it.half(), w).clip(a, b).orElse(null);
        return hit != null && ShipShape.get().clear(a, hit) > 0.97;
    }

    /** @return whether that blow was for it */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || at == null || player.getId() == victim) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0);
        if (!isHit(status(), eye, eye.add(ship.pose().unrotate(player.getViewVector(1)).scale(Catch.REACH)))) return false;
        Haunting.sound(level, ship, at, SoundEvents.PLAYER_ATTACK_STRONG, 1);
        Haunting.sound(level, ship, at, ShipSounds.HISS.get(), 1.5f);
        if (victim != -1) {
            grip += 30;
            return true;
        }
        light += BLOW;
        refuge = refuge(rider.local);
        hides = HIDES;
        return true;
    }

    float grown() {
        return grown;
    }

    void grown(float grown) {
        this.grown = grown;
    }
}
