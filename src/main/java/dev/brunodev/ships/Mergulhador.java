package dev.brunodev.ships;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A diver whose hose was cut long ago. He wants air, and people are full of it: he walks to the nearest one, slowly, over every floor of the ship, and nothing stops him;
 * neither silence nor light nor blows, and a shut door only for a while. But whoever takes the loose end of his hose leads him, and at the air valve in the engine room,
 * as long as there is electricity, he gets what he came for and goes back into the sea. In ship space, on the server; clients get a {@link Status}.
 */
public final class Mergulhador {
    /** What the crosshair names when it is on the end of his hose. */
    public static final BlockPos HOSE = new BlockPos(0, -119, 0);
    /** The part of the ship that gives air. */
    public static final String VALVE = "air";
    public static final int GONE = 0, CLIMBS = 1, WALKS = 2, HOLDS = 3, DAZED = 4, BREATHES = 5, LEAVES = 6, SINKS = 7;
    /** Where the hose is screwed on, and the floor before it. */
    public static final Vec3 SOCKET = new Vec3(1.2, ShipModel.LOWER + 1.12, -10.42);
    private static final Vec3 BEFORE = new Vec3(1.2, ShipModel.LOWER, -10.8);
    /** Blocks per tick: with air left, and without. Slower than anybody who walks. */
    private static final double SLOW = 0.05, FAST = 0.095;
    private static final double REACH = 1.15, HAND = 3.6;
    /** Blocks of hose: all of it, and what he drags behind him. */
    public static final double LENGTH = 14, LOOSE = 4;
    /** Ticks: up over the rail; until his air is gone; until somebody's is; at a shut door; on his feet again after he lost somebody; over the rail again; and without anybody he could get to. */
    private static final int CLIMB = 70, LASTS = 3600, SUCKS = 130, DOOR = 140, DAZE = 90, SINK = 26, WAITS = 2400;
    private static final int BLOWS = 3;
    /** Air per tick at the valve, in percent. */
    private static final float FILLS = 0.25f;
    private static final Floor[] FLOORS = {Floor.LOWER_TALL, Floor.MIDDLE_TALL, Floor.ABOARD, Floor.CABINS, Floor.BRIDGE};
    private static final double[] HEIGHTS = {ShipModel.LOWER, ShipModel.TWEEN, ShipModel.DECK, ShipModel.CABINS, ShipModel.BRIDGE};
    /** From each floor to the next, from below upwards. */
    private static final List<List<List<Vec3>>> STAIRS = List.of(List.of(way(ShipModel.TO_HOLD), way(ShipModel.TO_ENGINE_FLOOR)), List.of(way(ShipModel.TO_FACTORY), way(ShipModel.TO_ENGINES)), List.of(way(ShipModel.TO_CABINS)),
        // These are in a room too narrow for the squares of a Floor
        List.of(List.of(new Vec3(0.25, ShipModel.CABINS, -18.5), new Vec3(1.5, ShipModel.CABINS, -18.5), Coisa.foot(ShipModel.TO_BRIDGE), Coisa.head(ShipModel.TO_BRIDGE), new Vec3(1.25, ShipModel.BRIDGE, -14.1))));

    private static List<Vec3> way(ShipModel.Stairs s) {
        return List.of(Coisa.foot(s), Coisa.head(s));
    }

    /**
     * @param at his feet @param air what he has left, in percent @param victim whom he holds, at that place, or -1 @param grip how nearly they are free, and breath: what they have left, in percent
     * @param holder who has the end of his hose, or -1 @param plugged is it on the valve? @param hose where it lies, from him to its end; all points on a floor
     */
    public record Status(int state, Vec3 at, float yaw, int air, int victim, int grip, int breath, Vec3 held, int holder, boolean plugged, List<Vec3> hose) {
        public static final Status NONE = new Status(GONE, Vec3.ZERO, 0, 0, -1, 0, 100, Vec3.ZERO, -1, false, List.of());

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(state);
            if (state == GONE) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeByte(air);
            buf.writeInt(victim);
            if (victim != -1) {
                buf.writeByte(grip);
                buf.writeByte(breath);
                Slick.writeVec(buf, held);
            }
            buf.writeInt(holder);
            buf.writeBoolean(plugged);
            buf.writeByte(hose.size());
            for (Vec3 p : hose) Slick.writeVec(buf, p);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int state = buf.readByte();
            if (state == GONE) return NONE;
            Vec3 at = Slick.readVec(buf);
            float yaw = buf.readFloat();
            int air = buf.readByte(), victim = buf.readInt(), grip = victim == -1 ? 0 : buf.readByte(), breath = victim == -1 ? 100 : buf.readByte();
            Vec3 held = victim == -1 ? Vec3.ZERO : Slick.readVec(buf);
            int holder = buf.readInt();
            boolean plugged = buf.readBoolean();
            List<Vec3> hose = new ArrayList<>();
            for (int n = buf.readByte(); n > 0; n--) hose.add(Slick.readVec(buf));
            return new Status(state, at, yaw, air, victim, grip, breath, held, holder, plugged, List.copyOf(hose));
        }

        public boolean isHere() {
            return state != GONE;
        }

        /** Does he have what he wants? */
        public boolean isCalm() {
            return state >= BREATHES;
        }

        /** Where the end of the hose is: on the floor, in a hand, or on the valve. */
        public Vec3 end() {
            return plugged ? SOCKET : hose.isEmpty() ? at : hose.getLast().add(0, holder == -1 ? 0.08 : 0.95, 0);
        }

        /** Where the hose comes out of his helmet. */
        public Vec3 nape() {
            double a = Math.toRadians(yaw);
            return at.add(-Math.sin(a) * 0.3, 1.62, -Math.cos(a) * 0.3);
        }

        /** Blocks of hose between him and its end. */
        public double length() {
            return Mergulhador.length(at, hose);
        }

        /** All of the hose, in short straight pieces: from his helmet down to the floor, and up again to whatever holds its end. */
        public List<Vec3> line() {
            if (hose.isEmpty()) return List.of();
            List<Vec3> all = new ArrayList<>(List.of(at)), line = new ArrayList<>();
            all.addAll(hose);
            Vec3 nape = nape(), end = end();
            int n = all.size() - 1;
            all.set(0, new Vec3(nape.x, at.y, nape.z));
            all.set(n, new Vec3(end.x, all.get(n).y, end.z));
            double high = nape.y - at.y, up = end.y - all.get(n).y;
            for (int i = 0; i < n; i++) {
                Vec3 a = all.get(i), b = all.get(i + 1);
                int parts = i == 0 || i == n - 1 ? 7 : 1;
                for (int k = 0; k < parts; k++) {
                    double t = k / (double) parts;
                    line.add(a.lerp(b, t).add(0, 0.05 + (i == 0 ? Math.pow(1 - t, 3) * (high - 0.05) : 0) + (i == n - 1 ? t * t * t * (up - 0.05) : 0), 0));
                }
            }
            line.add(end);
            return line;
        }

        /** Is the loose end under the crosshair of who looks from there to there? */
        public boolean isHit(Vec3 eye, Vec3 end) {
            if (state == GONE || state >= LEAVES || holder != -1 || plugged || hose.isEmpty()) return false;
            Vec3 p = end(), hit = new AABB(p, p).inflate(0.3, 0.25, 0.3).clip(eye, end).orElse(null);
            return hit != null && ShipShape.get().clear(eye, p.add(0, 0.1, 0)) > 0.95;
        }

        public Status since(Status old, float partial) {
            if (state == GONE || old.state == GONE || old.at.distanceToSqr(at) > 4) return this;
            List<Vec3> lies = new ArrayList<>(hose);
            if (old.hose.size() == hose.size()) for (int i = 0; i < lies.size(); i++) lies.set(i, old.hose.get(i).lerp(hose.get(i), partial));
            return new Status(state, old.at.lerp(at, partial), Mth.rotLerp(partial, old.yaw, yaw), air, victim, grip, breath, held, holder, plugged, lies);
        }
    }

    private int state, floor, climbTo, since, time, turned, victim = -1, prey = -1, holder = -1, blows, struggled, idle;
    private float yaw, air, grip, breath;
    private boolean plugged;
    private Vec3 at = Vec3.ZERO, was = Vec3.ZERO, from = Vec3.ZERO, held = Vec3.ZERO;
    private @Nullable Vec3 step;
    /** What is left of the stairs that he is on. */
    private final Deque<Vec3> climb = new ArrayDeque<>();
    /** Where the hose lies, from him to its end. */
    private final List<Vec3> hose = new ArrayList<>();
    private final Map<Integer, Integer> hits = new HashMap<>();

    public Status status() {
        return state == GONE ? Status.NONE : new Status(state, at, yaw, (int) Math.clamp(air, 0, 100), victim, (int) Math.min(100, grip), (int) Math.clamp(breath, 0, 100), victim == -1 ? Vec3.ZERO : held, holder, plugged, List.copyOf(hose));
    }

    public boolean isHere() {
        return state != GONE;
    }

    public boolean holds(int id) {
        return victim == id && id != -1;
    }

    /** For tests: on which floor he is, from the keel up. */
    public int floor() {
        return floor;
    }

    /** For tests: so much air left. */
    public void air(float air) {
        this.air = air;
    }

    void renew() {
        state = GONE;
        victim = prey = holder = -1;
        plugged = false;
        hose.clear();
        climb.clear();
    }

    private void be(int state) {
        this.state = state;
        since = 0;
        step = null;
        turned = 0;
    }

    // ---- aboard ----

    /** Over the rail, far from everybody: he has time. */
    void come(ServerLevel level, ShipEntity ship) {
        List<ServerPlayer> crew = crew(level, ship);
        List<Vec3> rail = Floor.ABOARD.reachable(new Vec3(4, ShipModel.DECK, 5)).stream().filter(Mergulhador::isAtRail).toList();
        List<Vec3> far = rail.stream().filter(p -> crew.stream().allMatch(c -> local(ship, c).distanceTo(p) > 8)).toList();
        if (far.isEmpty()) far = rail.stream().sorted(Comparator.comparingDouble(p -> -crew.stream().mapToDouble(c -> local(ship, c).distanceTo(p)).min().orElse(0))).limit(6).toList();
        if (far.isEmpty()) return;
        place(far.get(level.getRandom().nextInt(far.size())));
        from = at;
        be(CLIMBS);
        Haunting.sound(level, ship, at, SoundEvents.PLAYER_SPLASH, 1);
        Haunting.sound(level, ship, at, ShipSounds.BREATH.get(), 1.6f);
    }

    /** For tests, too: there he stands, and walks. */
    public void place(Vec3 to) {
        renew();
        floor = Math.max(0, floorOf(to));
        at = was = to;
        air = 100;
        breath = 100;
        grip = blows = idle = 0;
        yaw = to.x < 0 ? 90 : -90;
        hose.add(to);
        be(WALKS);
    }

    private static boolean isAtRail(Vec3 p) {
        return p.z > -8 && p.z < 14 && Math.abs(p.x) > ShipModel.halfWidth(p.z, ShipModel.DECK) - 1.4;
    }

    private static Vec3 local(ShipEntity ship, ServerPlayer player) {
        return ship.riders().get(player.getId()).local;
    }

    /** Everybody aboard with breath in them. */
    private static List<ServerPlayer> crew(ServerLevel level, ShipEntity ship) {
        List<ServerPlayer> crew = new ArrayList<>();
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() && !ship.isCaught(id)) crew.add(p);
        return crew;
    }

    private static int floorOf(Vec3 l) {
        int best = -1;
        for (int i = 0; i < FLOORS.length; i++) if (FLOORS[i].has(l) && (best == -1 || Math.abs(l.y - HEIGHTS[i]) < Math.abs(l.y - HEIGHTS[best]))) best = i;
        return best;
    }

    // ---- his hose ----

    private static boolean isFree(Vec3 a, Vec3 b) {
        return ShipShape.get().clear(a.add(0, 0.45, 0), b.add(0, 0.45, 0)) >= 1;
    }

    static double length(Vec3 from, List<Vec3> hose) {
        double sum = 0;
        for (Vec3 p : hose) {
            sum += p.distanceTo(from);
            from = p;
        }
        return sum;
    }

    /** It follows him around every corner, and whoever carries its end. */
    private void trail(ServerLevel level, ShipEntity ship) {
        if (hose.isEmpty()) hose.add(at);
        if (!isFree(at, hose.getFirst()) && was.distanceTo(hose.getFirst()) > 0.3) hose.addFirst(was);
        while (hose.size() > 1 && isFree(at, hose.get(1))) hose.removeFirst();
        if (was.distanceTo(at) > 0.3) was = at;
        if (holder != -1) {
            Rider rider = ship.riders().get(holder);
            if (rider == null || ship.isDown(holder) || ship.isCaught(holder) || !(level.getEntity(holder) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator()) holder = -1;
            else {
                int n = hose.size();
                Vec3 to = rider.local, last = hose.getLast(), before = n > 1 ? hose.get(n - 2) : at;
                if (!isFree(before, to) && last.distanceTo(before) > 0.3) hose.add(to);
                else hose.set(n - 1, to);
                n = hose.size();
                if (n > 1 && isFree(n > 2 ? hose.get(n - 3) : at, to)) hose.remove(n - 2);
            }
        }
        // Pulled straight: past everything that lies between two places that see each other
        if (time % 5 == 0 && hose.size() > 2) {
            int n = hose.size(), k = n - 1;
            while (k > 0 && !isFree(at, hose.get(k))) k--;
            hose.subList(0, k).clear();
            n = hose.size();
            k = 0;
            while (k < n - 2 && !isFree(hose.get(k), hose.getLast())) k++;
            if (k < n - 2) hose.subList(k + 1, n - 1).clear();
        }
        // Never more corners than can be told
        while (hose.size() > 20) hose.remove(1);
        double length = length(at, hose);
        if (holder != -1 && length > LENGTH) {
            holder = -1;
        }
        if (plugged && length > LENGTH) unplug(level, ship);
        if (holder != -1 || plugged) return;
        // The loose end drags behind
        double over = Math.min(length - LOOSE, 0.3);
        while (over > 0) {
            int n = hose.size();
            Vec3 last = hose.getLast(), before = n > 1 ? hose.get(n - 2) : at;
            double piece = last.distanceTo(before);
            if (piece <= over && n > 1) {
                hose.removeLast();
                over -= piece;
                continue;
            }
            hose.set(n - 1, piece < 0.01 ? before : last.lerp(before, Math.min(1, over / piece)));
            return;
        }
    }

    private void unplug(ServerLevel level, ShipEntity ship) {
        plugged = false;
        Haunting.sound(level, ship, SOCKET, ShipSounds.HISS.get(), 0.7f);
    }

    /** Somebody takes the end of it, or lets go. */
    void take(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (state == GONE || rider == null || ship.isCaught(player.getId())) return;
        if (holder == player.getId()) {
            holder = -1;
            return;
        }
        if (holder != -1 || plugged || state >= LEAVES || hose.isEmpty() || hose.getLast().distanceTo(rider.local) > HAND) return;
        holder = player.getId();
        prey = holder;
        Haunting.sound(level, ship, rider.local, SoundEvents.IRON_TRAPDOOR_OPEN, 0.7f);
        // Air, he thinks, and forgets whom he has
        if (state == HOLDS) free(level, ship, "ELE LARGOU ");
    }

    /** The valve in the engine room. */
    void screw(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (holder != player.getId() || state == GONE) return;
        holder = -1;
        plugged = true;
        hose.set(hose.size() - 1, BEFORE);
        Haunting.sound(level, ship, SOCKET, SoundEvents.IRON_TRAPDOOR_CLOSE, 1);
    }

    /** Does air come through it? */
    private boolean flows(ShipEntity ship) {
        return plugged && ship.machinery().powered();
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship, boolean stays) {
        time++;
        if (state == GONE) return;
        since++;
        if (state == CLIMBS) {
            up(level, ship);
            return;
        }
        if (state == SINKS) {
            sink(level, ship);
            return;
        }
        trail(level, ship);
        if (!stays && state != LEAVES) leave(level, ship);
        if (state == LEAVES) {
            holder = -1;
            // He may stand somewhere where there is no way out
            if (since > 2400) renew();
            else if (floor == 2 && climb.isEmpty() ? walk(level, ship, Mergulhador::isAtRail) : go(level, ship, null, 2)) {
                from = at;
                be(SINKS);
                if (!isAtRail(at)) renew();
            }
            return;
        }
        if (flows(ship) && state != BREATHES) {
            if (state == HOLDS) free(level, ship, "ELE LARGOU ");
            be(BREATHES);
            Haunting.sound(level, ship, at, ShipSounds.BREATH.get(), 1.8f);
        }
        if (time % 78 == 0) Haunting.sound(level, ship, at.add(0, 1.6, 0), ShipSounds.BREATH.get(), state == BREATHES ? 0.8f : 1.3f);
        if (state == BREATHES) {
            breathe(level, ship);
            return;
        }
        air = Math.max(0, air - 100f / LASTS);
        if (state == HOLDS) {
            hold(level, ship);
            return;
        }
        if (state == DAZED) {
            if (since > DAZE) be(WALKS);
            return;
        }
        List<ServerPlayer> crew = crew(level, ship);
        for (ServerPlayer p : crew) if (reaches(ship, local(ship, p))) {
            grab(level, ship, p);
            return;
        }
        if (time % 10 == 0 || crew.stream().noneMatch(p -> p.getId() == prey)) choose(ship, crew);
        if (prey == -1 && climb.isEmpty()) {
            // Nobody he could get to
            if (++idle > WAITS) leave(level, ship);
            return;
        }
        idle = 0;
        Vec3 l = prey == -1 ? at : ship.riders().get(prey).local;
        go(level, ship, l, prey == -1 ? floor : floorOf(l));
    }

    private boolean reaches(ShipEntity ship, Vec3 l) {
        if (l.subtract(at).horizontalDistance() > REACH || Math.abs(l.y - at.y) > 1.1 || ShipShape.get().clear(at.add(0, 1.2, 0), l.add(0, 1.2, 0)) < 1) return false;
        for (double t = 0; t <= 1; t += 0.25) {
            Vec3 p = at.lerp(l, t);
            if (Doors.shutAt(ship.doors().bits(), new AABB(p.x - 0.15, p.y + 1, p.z - 0.15, p.x + 0.15, p.y + 1.1, p.z + 0.15)) >= 0) return false;
        }
        return true;
    }

    /** The end of the hose first of all, wherever it goes; else the nearest, by the way he has to walk. */
    private void choose(ShipEntity ship, List<ServerPlayer> crew) {
        prey = -1;
        double least = Double.MAX_VALUE;
        for (ServerPlayer p : crew) {
            Vec3 l = local(ship, p);
            int f = floorOf(l);
            if (f == -1) continue;
            Vec3 stand = FLOORS[f].snap(l);
            // The nearest place where one can stand: when that is far, there is no way to them
            if (stand == l || stand.subtract(l).horizontalDistance() > 1.8) continue;
            double far = p.getId() == holder ? -1 : l.distanceTo(at) + 7 * Math.abs(f - floor);
            if (far >= least) continue;
            least = far;
            prey = p.getId();
        }
    }

    // ---- where he walks ----

    private double speed() {
        return state == LEAVES ? SLOW * 1.5 : SLOW + (FAST - SLOW) * (1 - air / 100);
    }

    /** To there, over any stairs. @param goal null: only to that floor @return whether he is there */
    private boolean go(ServerLevel level, ShipEntity ship, @Nullable Vec3 goal, int to) {
        if (!climb.isEmpty()) {
            if (pace(level, ship, climb.peek(), new AABB(at.x - 0.3, at.y + 0.3, at.z - 0.3, at.x + 0.3, at.y + 1.8, at.z + 0.3)) && at.distanceTo(climb.peek()) < 0.02) climb.poll();
            if (climb.isEmpty()) floor = climbTo;
            return false;
        }
        if (to == floor || to == -1) return goal != null && walk(level, ship, p -> p.subtract(goal).horizontalDistance() < 0.8);
        boolean rising = to > floor;
        List<Vec3> best = null;
        for (List<Vec3> way : STAIRS.get(rising ? floor : floor - 1)) {
            List<Vec3> mine = rising ? way : way.reversed();
            if (best == null || mine.getFirst().distanceTo(at) + (goal == null ? 0 : mine.getLast().distanceTo(goal)) < best.getFirst().distanceTo(at) + (goal == null ? 0 : best.getLast().distanceTo(goal))) best = mine;
        }
        Vec3 foot = best.getFirst();
        if (!walk(level, ship, p -> p.subtract(foot).horizontalDistance() < 1.3)) return false;
        if (foot.subtract(at).horizontalDistance() > 1.8) return false;   // no way there
        climb.addAll(best);
        climbTo = floor + (rising ? 1 : -1);
        return false;
    }

    /** @return whether he is there, or cannot get any closer */
    private boolean walk(ServerLevel level, ShipEntity ship, Predicate<Vec3> goal) {
        if (goal.test(at)) return true;
        if (step == null || time % 8 == 0 || at.distanceTo(step) < 0.02) step = FLOORS[floor].stride(at, goal);
        if (step == null) return true;
        Vec3 way = step.subtract(at);
        pace(level, ship, step, FLOORS[floor].body(at.add(way.length() < 0.35 ? way : way.normalize().scale(0.35))));
        return goal.test(at);
    }

    /** One step, if there is no shut door in the way. */
    private boolean pace(ServerLevel level, ShipEntity ship, Vec3 to, AABB body) {
        Vec3 way = to.subtract(at);
        if (way.horizontalDistance() > 0.01) yaw += Math.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(way.x, way.z)) - yaw), -6, 6);
        int door = Doors.shutAt(ship.doors().bits(), body);
        if (door >= 0) {
            // Slowly, like all that he does
            if (turned % 35 == 0) Haunting.sound(level, ship, at.add(0, 1, 0), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 1.3f);
            if (++turned < DOOR) return false;
            ship.doors().set(level, ship, door, true);
        }
        turned = 0;
        double speed = speed();
        // Step, and the other foot
        speed *= 0.4 + 1.2 * Math.abs(Math.sin(time * Math.PI / MergulhadorBody.STRIDE));
        at = way.length() <= speed ? to : at.add(way.scale(speed / way.length()));
        if (time % MergulhadorBody.STRIDE == 0) Haunting.sound(level, ship, at, SoundEvents.IRON_GOLEM_STEP, 1.1f);
        return true;
    }

    // ---- somebody's breath ----

    private void grab(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        be(HOLDS);
        victim = player.getId();
        if (holder == victim) holder = -1;
        held = local(ship, player);
        grip = blows = 0;
        breath = 100;
        ship.releaseHelm(victim);
        Haunting.sound(level, ship, at.add(0, 1.6, 0), ShipSounds.BREATH.get(), 2);
        Haunting.tellAll(level, ship, "O MERGULHADOR ESTÁ TIRANDO O AR DE " + player.getName().getString().toUpperCase(Locale.ROOT) + "!");
    }

    private void hold(ServerLevel level, ShipEntity ship) {
        Rider rider = ship.riders().get(victim);
        if (rider == null || !(level.getEntity(victim) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            boolean died = breath <= 0;
            victim = -1;
            if (died) {
                air = 100;
                leave(level, ship);
            } else be(DAZED);
            return;
        }
        grip = Math.max(0, grip - 0.2f);
        if (grip >= 100) {
            free(level, ship, "SE SOLTOU: ");
            return;
        }
        Vec3 way = held.subtract(at);
        if (way.horizontalDistance() > 0.05) yaw += Math.clamp(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(way.x, way.z)) - yaw), -20, 20);
        double a = Math.toRadians(yaw);
        Vec3 before = at.add(Math.sin(a) * 0.72, 0.12, Math.cos(a) * 0.72);
        if (ShipShape.get().clear(at.add(0, 1, 0), before.add(0, 1, 0)) >= 1) held = held.lerp(before, 0.25);
        rider.local = held;
        breath -= 100f / SUCKS;
        air = Math.min(100, air + 0.2f);
        if (since % 45 == 30) Haunting.sound(level, ship, at.add(0, 1.6, 0), ShipSounds.BREATH.get(), 1.8f);
        if (breath <= 0 && since % 12 == 0) player.hurtServer(level, level.damageSources().generic(), 4);
    }

    /** Whoever he holds kicks and hits. */
    public void struggle(ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId()) || time - struggled < 3) return;
        struggled = time;
        grip += ship.crew() > 1 ? 4 : 6;
    }

    private void free(ServerLevel level, ShipEntity ship, String how) {
        Rider rider = ship.riders().get(victim);
        if (rider != null) {
            // Back on their feet
            rider.local = new Vec3(held.x, at.y + 0.05, held.z);
        }
        if (level.getEntity(victim) instanceof ServerPlayer player) Haunting.tellAll(level, ship, how + player.getName().getString().toUpperCase(Locale.ROOT) + "!");
        victim = -1;
        be(DAZED);
    }

    /** @return whether that blow was for him: it does nothing, but to make him let go of somebody */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || state == GONE || state == SINKS || holds(player.getId())) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0);
        if (!Carranca.isHit(at, eye, eye.add(ship.pose().unrotate(player.getViewVector(1)).scale(Catch.REACH)))) return false;
        if (time - hits.getOrDefault(player.getId(), -100) < 6) return true;
        hits.put(player.getId(), time);
        Haunting.sound(level, ship, at.add(0, 1.6, 0), SoundEvents.ANVIL_LAND, 0.45f);
        if (state == HOLDS && ++blows >= BLOWS) free(level, ship, "ELE LARGOU ");
        return true;
    }

    // ---- what he came for ----

    private void breathe(ServerLevel level, ShipEntity ship) {
        if (!flows(ship)) {
            be(WALKS);
            return;
        }
        air += FILLS;
        if (time % 20 == 0) Haunting.sound(level, ship, SOCKET, SoundEvents.FIRE_EXTINGUISH, 0.12f);
        if (air < 100) return;
        leave(level, ship);
    }

    private void leave(ServerLevel level, ShipEntity ship) {
        if (victim != -1) free(level, ship, "ELE LARGOU ");
        if (plugged) unplug(level, ship);
        holder = -1;
        be(LEAVES);
    }

    // ---- over the rail ----

    private static Vec3 outside(Vec3 rail, double y) {
        return new Vec3((rail.x < 0 ? -1 : 1) * (ShipModel.halfWidth(rail.z, ShipModel.DECK) + 0.5), y, rail.z);
    }

    /** Hand over hand up the hull, and heavily onto the deck. */
    private void up(ServerLevel level, ShipEntity ship) {
        double t = since / (double) CLIMB;
        Vec3 low = outside(from, ShipModel.DRAFT - 1.9), high = outside(from, ShipModel.DECK + 1.1);
        at = t < 0.7 ? low.lerp(high, t / 0.7) : high.lerp(from, (t - 0.7) / 0.3).add(0, 0.5 * Math.sin((t - 0.7) / 0.3 * Math.PI), 0);
        yaw = from.x < 0 ? 90 : -90;
        hose.clear();
        hose.add(at);
        if (since % 16 == 0) Haunting.sound(level, ship, at, SoundEvents.IRON_GOLEM_STEP, 0.8f);
        if (since < CLIMB) return;
        at = was = from;
        hose.set(0, at);
        ship.slick().spill(at, 1.4, Slick.WATER);
        Haunting.sound(level, ship, at, SoundEvents.ANVIL_LAND, 0.4f);
        be(WALKS);
    }

    private void sink(ServerLevel level, ShipEntity ship) {
        double t = since / (double) SINK;
        Vec3 out = outside(from, ShipModel.DECK + 1.1);
        yaw = from.x < 0 ? -90 : 90;
        at = t < 0.5 ? from.lerp(out, t * 2) : out.add(0, -(out.y - ShipModel.DRAFT + 2) * Math.pow(t * 2 - 1, 2), 0);
        hose.clear();
        hose.add(at);
        if (since < SINK) return;
        Haunting.sound(level, ship, outside(from, ShipModel.DRAFT), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4f);
        renew();
    }
}
