package dev.brunodev.ships;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Somebody who drowned long ago comes over the rail and works on the deck with the others, in the likeness of one of them and always with his back to people.
 * He picks whoever is alone, moves while nobody looks and stands still when somebody does; followed too often, he drops the act. Those who stay near the rail he pulls over it from outside.
 * A flashlight in his face shows what he is, and enough of it drives him off, to come back somewhere else; a few blows send him back for good.
 * He lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Afogado {
    /** What a click means for whoever he holds. */
    public static final BlockPos STRUGGLE = new BlockPos(0, -112, 0);
    public static final int WORKS = 0, WALKS = 1, SHOWN = 2, HUNTS = 3, HOLDS = 4, LEAPS = 5, WAVES = 6, SNEAKS = 7, HANGS = 8, BLINDED = 9, FLEES = 10;
    private static final SoundEvent STEP = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.wet_grass.step"));
    private static final double WALK = 0.17, SNEAK = 0.2, RUN = 0.2, FLEE = 0.26, HAUL = 0.05, SLIDE = 0.06, REACH = 1.5;
    /** Ticks: next to somebody alone until he turns around, and next to one with company; exposed, after somebody, over the rail with somebody, the same from outside, and over it by himself. */
    private static final int PATIENCE = 15, WARY = 40, STUNNED = 60, HUNT = 500, HOIST = 30, PULL = 80, LEAP = 16;
    /** Ticks: on board before he goes right up to somebody; stared at before he walks off; in the light before he has had enough; without a sight of whom he is after; at a shut door. */
    private static final int BOLD = 500, STARED = 80, GLARE = 45, LOST = 220, DOOR = 100;
    /** Blows that end it; and how often he comes back in the same night after he was driven off or lost them. */
    private static final int BLOWS = 3, RETURNS = 2;
    /** Aft of here is the house, and along here he can hang outside the rail. */
    private static final double HOUSE = -9.5, HANG_AFT = -8, HANG_FORE = 14;
    private static final Floor FLOOR = Floor.ABOARD;

    /** Does he pass for one of the crew in this state? */
    public static boolean isHidden(int state) {
        return state == WORKS || state == WALKS || state == WAVES || state == SNEAKS;
    }

    /** @param mimic whose likeness he has @param victim whom he holds, at that place; -1 when nobody @param grip how far they have freed themselves, 0 to 100 */
    public record Status(@Nullable Vec3 at, float yaw, int state, int mimic, int victim, int grip, Vec3 held) {
        public static final Status NONE = new Status(null, 0, WORKS, -1, -1, 0, Vec3.ZERO);

        /** Does he still pass for one of the crew? */
        public boolean isHidden() {
            return Afogado.isHidden(state);
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(at != null);
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeByte(state);
            buf.writeVarInt(mimic);
            buf.writeVarInt(victim);
            if (victim == -1) return;
            buf.writeByte(grip);
            Slick.writeVec(buf, held);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            if (!buf.readBoolean()) return NONE;
            Vec3 at = Slick.readVec(buf);
            float yaw = buf.readFloat();
            int state = buf.readByte(), mimic = buf.readVarInt(), victim = buf.readVarInt();
            return new Status(at, yaw, state, mimic, victim, victim == -1 ? 0 : buf.readByte(), victim == -1 ? Vec3.ZERO : Slick.readVec(buf));
        }
    }

    private boolean coming;
    private @Nullable Vec3 at, step, spot, from;
    private float yaw, grip;
    private int state, mimic = -1, victim = -1;
    /** Ticks in this state; how many places he has worked at; next to somebody; blows; and until he may take somebody again. */
    private int since, spots, close, blows, again, time;
    private int struggled;
    /** Whom he is after; how long he has been on board, unseen and stared at; how often he walked off from that; in the light; without a sight of them; at a door; until he comes back, and how often he has. */
    private int prey = -1, aboard, unseen, stared, dodges, glare, lost, turned, wait, rounds;
    /** Where he saw them last, and how they move. */
    private @Nullable Vec3 seen;
    private Vec3 drift = Vec3.ZERO;
    /** He holds somebody from outside the rail. */
    private boolean outside;
    private Vec3 held = Vec3.ZERO;

    public Status status() {
        return at == null ? Status.NONE : new Status(at, yaw, state == HUNTS && glare > 0 ? BLINDED : state, mimic, victim, (int) grip, victim == -1 ? Vec3.ZERO : held);
    }

    boolean isHere() {
        return coming || at != null;
    }

    boolean holds(int id) {
        return victim == id && id != -1;
    }

    void come() {
        coming = true;
        wait = rounds = blows = 0;
    }

    void renew(ShipEntity ship) {
        coming = false;
        at = null;
        victim = -1;
    }

    /** For tests: on deck, as if he had just come. */
    public void place(Vec3 at, int mimic) {
        rounds = blows = 0;
        appear(at, mimic);
    }

    /** For tests: outside the rail nearest to that. */
    public void lurk(Vec3 at, int mimic) {
        place(at, mimic);
        this.at = outside(at.x < 0 ? -1 : 1, at.z);
        be(HANGS);
    }

    private void appear(Vec3 at, int mimic) {
        this.at = at;
        this.mimic = mimic;
        coming = outside = false;
        victim = prey = -1;
        spots = close = again = aboard = unseen = stared = dodges = glare = lost = turned = 0;
        spot = seen = null;
        be(WORKS);
        yaw = at.x < 0 ? -90 : 90;
    }

    /** Hands on the rail, eyes just over it. */
    private static Vec3 outside(double side, double z) {
        z = Math.clamp(z, HANG_AFT, HANG_FORE);
        return new Vec3(side * (ShipModel.halfWidth(z, ShipModel.DECK) + 0.38), ShipModel.DECK - 0.4, z);
    }

    private void be(int state) {
        this.state = state;
        since = 0;
        step = null;
    }

    private Vec3 ahead() {
        double a = Math.toRadians(yaw);
        return new Vec3(Math.sin(a), 0, Math.cos(a));
    }

    private static float towards(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(way.x, way.z));
    }

    private static boolean isAtRail(Vec3 p) {
        return p.z > HOUSE && Math.abs(p.x) > ShipModel.halfWidth(p.z, ShipModel.DECK) - 1.4;
    }

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        time++;
        if (at == null) {
            if (!night) coming = false;
            if (wait > 0) wait--;
            if (coming && wait == 0 && time % 20 == 0) climb(level, ship);
            return;
        }
        since++;
        aboard++;
        if (again > 0) again--;
        if (state == LEAPS) {
            leap(level, ship);
            return;
        }
        if (state == FLEES) {
            if (since > 300 || walk(level, ship, Afogado::isAtRail, FLEE)) leap();
            return;
        }
        if (!night || ship.crew() == 0 && victim == -1) {
            leave();
            return;
        }
        if (state == HOLDS) {
            hold(level, ship);
            return;
        }
        List<ServerPlayer> near = Haunting.victims(level, ship, FLOOR, at);
        ServerPlayer lamp = Haunting.lighter(level, ship, at.add(0, 1.6, 0), 12);
        if (state == HANGS) {
            hang(level, ship, near, lamp != null);
            return;
        }
        // Light from ahead or from the side: from behind there is nothing to see
        if (isHidden(state) && lamp != null && ship.pose().unrotate(lamp.getViewVector(1)).dot(ahead()) < -0.25) {
            show(level, ship);
            return;
        }
        Vec3 l = near.isEmpty() ? null : local(ship, near.getFirst());
        boolean within = l != null && l.subtract(at).horizontalDistance() < REACH && ShipShape.get().clear(at.add(0, 1.2, 0), l.add(0, 1.2, 0)) >= 1 && isThrough(ship, l);
        close = within ? close + 1 : 0;
        if (within && again == 0 && state != SHOWN && close >= (state == HUNTS ? 1 : isAlone(ship, near, near.getFirst()) ? PATIENCE : WARY)) {
            grab(level, ship, near.getFirst());
            return;
        }
        if (time % 20 == 0 || near.stream().noneMatch(p -> p.getId() == prey)) choose(ship, near);
        switch (state) {
            case SHOWN -> {
                if (since < STUNNED) return;
                be(HUNTS);
                seen = null;
                lost = glare = 0;
            }
            case HUNTS -> hunt(level, ship, near, lamp != null);
            default -> pretend(level, ship, near, l);
        }
    }

    private static Vec3 local(ShipEntity ship, ServerPlayer player) {
        return ship.riders().get(player.getId()).local;
    }

    /** No shut door between them? */
    private boolean isThrough(ShipEntity ship, Vec3 l) {
        for (double t = 0; t <= 1; t += 0.25) if (Doors.shutAt(ship.doors().bits(), new net.minecraft.world.phys.AABB(at.lerp(l, t).add(0, 1, 0), at.lerp(l, t).add(0, 1.1, 0)).inflate(0.2, 0, 0.2)) >= 0) return false;
        return true;
    }

    private static boolean isAlone(ShipEntity ship, List<ServerPlayer> near, ServerPlayer player) {
        Vec3 l = local(ship, player);
        return near.stream().noneMatch(p -> p != player && local(ship, p).distanceTo(l) < 6);
    }

    /** How much somebody has him before their eyes: the cosine, or -1 when something is in the way. */
    private double stare(ShipEntity ship, ServerPlayer player) {
        Vec3 eye = ship.pose().toLocal(player.getEyePosition()), way = at.add(0, 1.3, 0).subtract(eye);
        return ShipShape.get().clear(eye, at.add(0, 1.3, 0)) < 0.97 ? -1 : way.normalize().dot(ship.pose().unrotate(player.getViewVector(1)));
    }

    /** Somebody alone, who looks elsewhere and has no light, even if others are nearer. He does not change his mind for little. */
    private void choose(ShipEntity ship, List<ServerPlayer> near) {
        ServerPlayer best = null;
        double least = Double.MAX_VALUE;
        for (ServerPlayer p : near) {
            double cost = local(ship, p).distanceTo(at) + (isAlone(ship, near, p) ? 0 : 16) + (Flashlight.isLit(p) ? 4 : 0) + (stare(ship, p) > 0.5 ? 4 : 0) - (p.getId() == prey ? 4 : 0);
            if (cost >= least) continue;
            least = cost;
            best = p;
        }
        int id = best == null ? -1 : best.getId();
        if (id != prey && id != -1) {
            lost = 0;
            seen = null;
            drift = Vec3.ZERO;
        }
        prey = id;
    }

    private static @Nullable ServerPlayer find(List<ServerPlayer> near, int id) {
        return near.stream().filter(p -> p.getId() == id).findFirst().orElse(null);
    }

    // ---- one of the crew ----

    /** Somebody else's likeness, best of all of one who is not on this deck: two of the same would tell. */
    private int likeness(ServerLevel level, ShipEntity ship) {
        List<ServerPlayer> here = Haunting.victims(level, ship, FLOOR, at == null ? Vec3.ZERO : at);
        List<Integer> crew = ship.riders().keySet().stream().filter(id -> level.getEntity(id) instanceof ServerPlayer).toList();
        List<Integer> away = crew.stream().filter(id -> find(here, id) == null).toList(), others = crew.stream().filter(id -> id != prey).toList();
        List<Integer> from = !away.isEmpty() ? away : !others.isEmpty() ? others : crew;
        return from.isEmpty() ? -1 : from.get(level.getRandom().nextInt(from.size()));
    }

    /** Over the rail, somewhere in the dark where nobody looks; or only up to it, when somebody could be pulled over. */
    private void climb(ServerLevel level, ShipEntity ship) {
        List<ServerPlayer> crew = Haunting.victims(level, ship, FLOOR, Vec3.ZERO);
        List<Vec3> places = FLOOR.reachable(new Vec3(4, ShipModel.DECK, 5)).stream().filter(Afogado::isAtRail)
            .filter(p -> crew.stream().allMatch(c -> local(ship, c).distanceTo(p) > 5) && !Haunting.isSeen(level, ship, p.add(0, 1.2, 0))).toList();
        int as = likeness(level, ship);
        if (places.isEmpty() || as == -1) return;
        Vec3 p = places.get(level.getRandom().nextInt(places.size()));
        boolean lurks = level.getRandom().nextInt(3) == 0 && p.z > HANG_AFT && p.z < HANG_FORE && crew.stream().anyMatch(c -> local(ship, c).z > HOUSE);
        appear(p, as);
        if (lurks) {
            at = outside(p.x < 0 ? -1 : 1, p.z);
            be(HANGS);
        } else ship.slick().spill(at, 1.4, Slick.WATER);
        Haunting.sound(level, ship, at, SoundEvents.PLAYER_SPLASH, 0.8f);
        Haunting.sound(level, ship, at, ShipSounds.GURGLE.get(), 0.8f);
    }

    /** Closer while nobody looks, and busy as soon as somebody does. Whoever stares makes him walk off, but not for ever. */
    private void pretend(ServerLevel level, ShipEntity ship, List<ServerPlayer> near, @Nullable Vec3 l) {
        unseen = Haunting.isSeen(level, ship, at.add(0, 1.2, 0)) ? 0 : unseen + 1;
        ServerPlayer watcher = near.stream().filter(p -> local(ship, p).distanceTo(at) < 9 && stare(ship, p) > 0.93).findFirst().orElse(null);
        stared = watcher != null ? stared + 1 : Math.max(0, stared - 1);
        if (stared > STARED && state != WALKS) {
            stared = 0;
            if (++dodges > 2 && watcher != null && again == 0) {
                // They know
                prey = watcher.getId();
                show(level, ship);
                return;
            }
            Vec3 w = watcher == null ? at : local(ship, watcher);
            if (go(level, FLOOR.reachable(at).stream().filter(p -> p.z > HOUSE && p.distanceTo(w) > 8 && p.distanceTo(w) < 16).toList(), WALKS)) return;
        }
        // The one he looks like is about to meet himself
        if (unseen > 20 && time % 20 == 0 && near.stream().anyMatch(p -> p.getId() == mimic && p.getId() != prey)) mimic = likeness(level, ship);
        ServerPlayer target = find(near, prey);
        switch (state) {
            case WALKS, SNEAKS -> {
                if (state == SNEAKS && unseen == 0) {
                    be(WORKS);
                    return;
                }
                if (spot == null || since > 500 || walk(level, ship, p -> p.subtract(spot).horizontalDistance() < 0.4, state == SNEAKS ? SNEAK : WALK)) be(WORKS);
                if (time % (state == SNEAKS ? 11 : 8) == 0) Haunting.sound(level, ship, at, STEP, state == SNEAKS ? 0.35f : 0.5f);
            }
            default -> {
                // His back to whoever has a light on him, or else to the nearest
                Vec3 eyes = watcher != null ? local(ship, watcher) : l;
                if (eyes != null && eyes.distanceTo(at) < 12) yaw += Math.clamp(Mth.wrapDegrees(towards(at.subtract(eyes)) - yaw), -1.5f, 1.5f);
                if (state == WAVES) {
                    if (since > 70) be(WORKS);
                    return;
                }
                if (target != null && since == 120 && unseen == 0 && aboard > 200 && local(ship, target).distanceTo(at) > 6 && level.getRandom().nextInt(3) == 0) {
                    // Come here. Without turning around
                    be(WAVES);
                    return;
                }
                Vec3 t = target == null ? null : local(ship, target);
                // Somebody within his reach, whoever it is, is worth waiting for
                if (close > 0 || t != null && t.subtract(at).horizontalDistance() < REACH - 0.2) return;
                boolean beside = t != null && t.distanceTo(at) < 5;
                if (unseen > 10 && since > (beside ? 25 : 60)) approach(level, ship, target, t, SNEAKS);
                else if (since > 280 + spots * 20 % 100) approach(level, ship, target, t, WALKS);
            }
        }
    }

    /** Every time closer; in the end right behind them, where they do not look. */
    private void approach(ServerLevel level, ShipEntity ship, @Nullable ServerPlayer target, @Nullable Vec3 t, int how) {
        spots++;
        List<Vec3> places = FLOOR.reachable(at);
        if (target == null) {
            // They are all inside: beside the door they have to come out of
            Vec3 door = new Vec3(0, ShipModel.DECK, HOUSE);
            if (!go(level, places.stream().filter(p -> p.z > HOUSE && p.distanceTo(door) > 1.6 && p.distanceTo(door) < 4).toList(), how)) since = 0;
            return;
        }
        Vec3 look = ship.pose().unrotate(target.getViewVector(1)).multiply(1, 0, 1);
        double far = aboard > BOLD && spots > 1 ? 0 : Math.max(2.5, 7 - 2 * spots);
        List<Vec3> fit = far == 0 ? places.stream().filter(p -> p.distanceTo(t) < 1.3 && p.subtract(t).dot(look) <= 0).toList() : List.of();
        if (far == 0 && fit.isEmpty()) fit = places.stream().filter(p -> p.distanceTo(t) < 1.3).toList();
        if (fit.isEmpty()) fit = places.stream().filter(p -> p.distanceTo(t) >= far && p.distanceTo(t) <= far + 3).toList();
        if (!go(level, fit, how)) since = 0;
    }

    /** @return whether there is such a place */
    private boolean go(ServerLevel level, List<Vec3> places, int how) {
        if (places.isEmpty()) return false;
        spot = places.get(level.getRandom().nextInt(places.size()));
        be(how);
        return true;
    }

    // ---- outside the rail ----

    /** Along the hull towards whoever is near the rail. Light makes him let go; when nobody comes, he climbs. */
    private void hang(ServerLevel level, ShipEntity ship, List<ServerPlayer> near, boolean lit) {
        double side = at.x < 0 ? -1 : 1;
        yaw = (float) (-90 * side);
        glare = lit ? glare + 1 : 0;
        if (glare > 8) {
            Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1);
            hide(level, ship);
            return;
        }
        ServerPlayer player = near.stream().filter(p -> local(ship, p).x * side > 0 && isAtRail(local(ship, p))).findFirst().orElse(null);
        if (player == null) {
            close = 0;
            if (since > 500 && !Haunting.isSeen(level, ship, at.add(0, 1.7, 0))) {
                Vec3 up = FLOOR.snap(new Vec3(at.x - side * 0.9, ShipModel.DECK, at.z));
                appear(up, mimic);
                ship.slick().spill(at, 1.4, Slick.WATER);
                Haunting.sound(level, ship, at, STEP, 0.8f);
            }
            return;
        }
        Vec3 l = local(ship, player);
        at = outside(side, at.z + Math.clamp(l.z - at.z, -SLIDE, SLIDE));
        close = l.subtract(at).horizontalDistance() < REACH + 0.2 ? close + 1 : 0;
        // The only warning there is
        if (close == 1) Haunting.sound(level, ship, at, ShipSounds.GURGLE.get(), 0.9f);
        if (close >= WARY && again == 0) grab(level, ship, player);
    }

    // ---- after somebody ----

    /** Where they are going, not where they are; and where they were last when they are out of sight. */
    private void hunt(ServerLevel level, ShipEntity ship, List<ServerPlayer> near, boolean lit) {
        glare = lit ? glare + 1 : Math.max(0, glare - 1);
        if (glare > GLARE) {
            Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1.2f);
            hide(level, ship);
            return;
        }
        ServerPlayer target = find(near, prey);
        Vec3 l = target == null ? null : local(ship, target);
        if (l != null && (l.distanceTo(at) < 4 || ShipShape.get().clear(at.add(0, 1.6, 0), l.add(0, 1.2, 0)) >= 1) && isThrough(ship, l)) {
            Vec3 way = seen == null || lost > 0 ? Vec3.ZERO : l.subtract(seen).multiply(1, 0, 1);
            if (way.length() < 0.5) drift = drift.scale(0.8).add(way.scale(0.2));
            seen = l;
            lost = 0;
        } else if (seen == null) seen = l;
        else if (++lost > LOST) seen = null;
        // He hears where they went, through walls and doors, but not who keeps low
        else if (l != null && lost % 25 == 0 && l.distanceTo(at) < 14 && !target.isCrouching()) seen = l;
        if (since > HUNT || seen == null) {
            hide(level, ship);
            return;
        }
        Vec3 goal = seen;
        double far = goal.distanceTo(at);
        if (lost == 0 && far > 3) {
            Vec3 ahead = seen.add(drift.scale(Math.min(20, far / RUN)));
            if (ShipShape.get().clear(seen.add(0, 1, 0), ahead.add(0, 1, 0)) >= 1) goal = FLOOR.snap(ahead);
        }
        Vec3 to = goal;
        walk(level, ship, p -> p.subtract(to).horizontalDistance() < 0.8, lit ? RUN / 3 : RUN);
        if (time % 6 == 0) ship.slick().spill(at, 0.6, Slick.WATER);
        if (time % 5 == 0) Haunting.sound(level, ship, at, STEP, 0.8f);
    }

    /** @return whether he is there */
    private boolean walk(ServerLevel level, ShipEntity ship, java.util.function.Predicate<Vec3> goal, double speed) {
        if (goal.test(at)) return true;
        if (step == null || time % 5 == 0 || at.distanceTo(step) < 0.02) step = FLOOR.stride(at, goal);
        if (step == null) return true;
        Vec3 way = step.subtract(at);
        if (way.length() > speed) way = way.normalize().scale(speed);
        if (way.horizontalDistance() > 0.01) yaw += Math.clamp(Mth.wrapDegrees(towards(way) - yaw), -25, 25);
        int door = Doors.shutAt(ship.doors().bits(), FLOOR.body(at.add(way)));
        if (door >= 0) {
            // As heavy for him as for anybody, and one hears him at it
            if (turned % 25 == 0) Haunting.sound(level, ship, at, isHidden(state) ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 1);
            if (++turned < DOOR) return false;
            ship.doors().set(level, ship, door, true);
        }
        turned = 0;
        at = at.add(way);
        return goal.test(at);
    }

    private void show(ServerLevel level, ShipEntity ship) {
        be(SHOWN);
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1.6f);
    }

    // ---- somebody in his arms ----

    private void grab(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        outside = state == HANGS;
        be(HOLDS);
        victim = player.getId();
        grip = 0;
        from = null;
        ship.releaseHelm(victim);
        Vec3 l = ship.riders().get(victim).local;
        if (l.subtract(at).horizontalDistance() > 0.05) yaw = towards(l.subtract(at));
        held = l;
        if (outside) from = l;
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1.6f);
        String name = player.getName().getString().toUpperCase(Locale.ROOT);
        Haunting.tellAll(level, ship, "O AFOGADO PEGOU " + name + "!");
    }

    private void hold(ServerLevel level, ShipEntity ship) {
        Rider rider = ship.riders().get(victim);
        if (rider == null || !(level.getEntity(victim) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            victim = -1;
            leave();
            return;
        }
        grip = Math.max(0, grip - 0.2f);
        if (grip >= 100) {
            free(level, ship);
            return;
        }
        double side = at.x < 0 ? -1 : 1;
        int hoist = outside ? PULL : HOIST;
        if (from == null && !walk(level, ship, Afogado::isAtRail, HAUL)) {
            held = at.add(ahead().scale(0.6)).add(0, 0.25, 0);
            since = 0;
            if (time % 12 == 0) Haunting.sound(level, ship, at, STEP, 0.8f);
        } else {
            if (from == null) {
                from = held;
                since = 0;
            }
            // Up, and out over the rail
            yaw = (float) (outside ? -side * 90 : side * 90);
            double t = Math.min(1, since / (double) hoist), out = ShipModel.halfWidth(at.z, ShipModel.DECK) + 0.7;
            Vec3 over = new Vec3(side * out, ShipModel.DECK + 1.5, at.z);
            held = from.lerp(new Vec3(outside ? side * (out - 1) : at.x + side * 0.3, over.y, at.z), Math.min(1, t * 2)).lerp(over, Math.max(0, t * 2 - 1));
        }
        rider.local = held;
        if (from == null || since < hoist) return;
        victim = -1;
        ship.hurl(level, player, new Vec3(side, 0, 0));
        leave();
    }

    /** Whoever he holds kicks and hits: alone aboard that is the only way out, and it is easier then. */
    public void struggle(ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId()) || time - struggled < 3) return;
        struggled = time;
        grip += ship.crew() > 1 ? 6 : 9;
    }

    private void free(ServerLevel level, ShipEntity ship) {
        ServerPlayer player = level.getEntity(victim) instanceof ServerPlayer p ? p : null;
        Rider rider = ship.riders().get(victim);
        victim = -1;
        again = 60;
        // Back on their feet, on this side of the rail
        if (rider != null) rider.local = (outside ? FLOOR.snap(new Vec3(at.x < 0 ? at.x + 1 : at.x - 1, ShipModel.DECK, at.z)) : at).add(0, 0.05, 0);
        if (player != null) Haunting.tellAll(level, ship, player.getName().getString() + " SE SOLTOU!");
        if (outside) {
            hide(level, ship);
            return;
        }
        be(SHOWN);
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1);
    }

    // ---- getting rid of him ----

    /** @return whether that blow was for him */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || at == null || state == LEAPS || state == FLEES || holds(player.getId())) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1));
        if (!Carranca.isHit(at, eye, eye.add(look.scale(Catch.REACH)))) return false;
        Haunting.sound(level, ship, at, SoundEvents.PLAYER_ATTACK_STRONG, 1);
        Haunting.sound(level, ship, at, ShipSounds.GURGLE.get(), 1);
        blows++;
        if (state == HOLDS) free(level, ship);
        else if (state == HANGS) hide(level, ship);
        else if (isHidden(state)) show(level, ship);
        if (blows >= BLOWS) {
            Haunting.tellAll(level, ship, "O AFOGADO VOLTOU PARA O MAR!");
            leave();
            return true;
        }
        if (state == LEAPS) return true;
        prey = player.getId();
        Vec3 way = look.multiply(1, 0, 1);
        if (way.length() < 0.01) return true;
        way = way.normalize().scale(0.1);
        for (int i = 0; i < 8; i++) if (!ShipShape.get().overlapsBut(FLOOR.body(at.add(way)), Cooler.PEN)) at = at.add(way);
        step = null;
        return true;
    }

    /** For good, or until the next night. */
    private void leave() {
        victim = -1;
        coming = false;
        // From inside the house he has to get out first
        if (at.z < HOUSE) be(FLEES);
        else leap();
    }

    /** Over the rail, to come back somewhere else as somebody else. */
    private void hide(ServerLevel level, ShipEntity ship) {
        leave();
        if (rounds >= RETURNS) return;
        rounds++;
        coming = true;
        wait = 400 + level.getRandom().nextInt(500);
    }

    private void leap() {
        from = at;
        be(LEAPS);
    }

    private void leap(ServerLevel level, ShipEntity ship) {
        double side = from.x < 0 ? -1 : 1, t = since / (double) LEAP;
        Vec3 to = new Vec3(side * (ShipModel.halfWidth(from.z, ShipModel.DECK) + 1.5), ShipShape.DRAFT - 1, from.z);
        yaw = (float) (side * 90);
        at = from.lerp(to, t).add(0, 9 * t * (1 - t), 0);
        if (since < LEAP) return;
        Vec3 w = ship.pose().toWorld(to);
        level.playSound(null, w.x, w.y + 1, w.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, net.minecraft.sounds.SoundSource.NEUTRAL, 1.5f, 0.8f);
        at = null;
    }
}
