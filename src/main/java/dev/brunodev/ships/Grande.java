package dev.brunodev.ships;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Something bigger than the ship. It comes closer by itself. Then a huge shadow passes under the ship, and nobody
 * says a word about it: whoever sees it can stop the engine and put out the lights in time. It circles the ship, listens and looks, and what it notices it rams,
 * so that the ship breaks and people go overboard: it swims away, turns, and only when it charges it comes out of the water. Whoever is in the water it swallows. With everything off and quiet it loses interest.
 * It swims in ship space, on the server; clients get a {@link Status}.
 */
public final class Grande {
    public static final int GONE = 0, NEARS = 1, PASSES = 2, LISTENS = 3, HUNTS = 4, GULPS = 5, STALKS = 6, CHARGES = 7, SINKS = 8;
    public static final ResourceKey<DamageType> SWALLOWED = ResourceKey.create(Registries.DAMAGE_TYPE, ShipsMod.id("swallowed"));
    /** How far away it begins, how near its shadow can be seen, and blocks per tick: on its way, below the ship, around it, after somebody. */
    private static final double FAR = 225, SEEN = 120, COMES = 0.3, PASS = 0.6, SWIMS = 0.45, CHASE = 0.65, LEAVE = 0.85;
    /** Its rounds: along the ship at this distance, and turning this far beyond the middle. */
    private static final double SIDE = 20, TURNS = 78;
    /** Height of its middle over the resting water: when it charges, and as a shadow. */
    private static final double HIGH = 0.6, DEEP = -11;
    /** How far its middle is from the ship: when it turns around to charge, when it comes up, and when its jaws are over the rail. */
    private static final double RUN = 108, RISES = 80, HITS = 41;
    /** Ticks until it is gone from sight after that. */
    public static final int SINKING = 60;
    /** Per tick, of 100. */
    private static final float ENGINES = 0.2f, WINCH = 0.15f, LIGHTS = 0.15f, FLASHLIGHT = 0.05f, FORGETS = 0.3f;
    /** What it needs before it hears anything, so that there is time to understand. */
    private static final float DEAF = -20;
    private static final int QUIET = 500, RAMS = 3;
    /** Ticks: around somebody in the water before it comes up, at most until it does, the bite after it opened its mouth, and all of that; until it leaves after the last blow. */
    private static final int CIRCLES = 220, COMES_UP = 400, LEAVES = 300;
    public static final int BITE = 24, GULP = 60;
    /** How far its mouth reaches, towards the ship and along it, and from how far away it goes after somebody. */
    private static final double MOUTH = 7.5, JAWS = 9, HUNGRY = 90;

    /** @param at its middle, in ship space, once it can be seen @param yaw where it heads, in ship space @param anger 0 to 100: how much it has noticed
     *  @param quiet 0 to 100: how nearly it is gone @param prey whom it is after, or -1 @param act ticks since it opened its mouth, since it charges or since it hit the ship */
    public record Status(int state, @Nullable Vec3 at, float yaw, int anger, int quiet, int prey, int act) {
        public static final Status NONE = new Status(GONE, null, 0, 0, 0, -1, 0);

        /** How much of a shadow it throws, 0 to 1. Upright, with its mouth open, it is no longer that shape. */
        public float shade() {
            return at == null || state == GULPS ? 0 : state == PASSES ? (float) Math.clamp((SEEN - at.horizontalDistance()) / 25, 0, 1) : 1;
        }

        /** Is it more than a shadow now? */
        public boolean isSeen() {
            return state == GULPS || at != null && (state == CHARGES || state == SINKS) && at.y > ShipShape.DRAFT - 8.5;
        }

        /** How wide its mouth is open, 0 to 1. */
        public float gape(float partial) {
            double t = act + partial;
            return (float) switch (state) {
                case GULPS -> Math.min(1, t / 12) * Math.clamp((BITE + 5 - t) / 5, 0, 1);
                case CHARGES -> Math.clamp((RISES - 4 - at.horizontalDistance()) / 25, 0, 1);
                case SINKS -> Math.clamp(1 - t / 9, 0, 1);
                default -> 0;
            };
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(state);
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeByte(anger);
            buf.writeByte(quiet);
            buf.writeVarInt(prey + 1);
            buf.writeShort(act);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int state = buf.readByte();
            return state < PASSES ? new Status(state, null, 0, 0, 0, -1, 0) : new Status(state, Slick.readVec(buf), buf.readFloat(), buf.readByte(), buf.readByte(), buf.readVarInt() - 1, buf.readShort());
        }
    }

    private int state, time, still, rams, rammed, leg, hunt, act, prey = -1;
    private double far;
    private float from, anger, yaw;
    private boolean below;
    private Vec3 at = Vec3.ZERO, goal = Vec3.ZERO;

    public Status status() {
        return state < PASSES ? new Status(state, null, 0, 0, 0, -1, 0)
            : new Status(state, at, yaw, (int) Math.clamp(anger, 0, 100), Math.min(100, still * 100 / QUIET), prey, state >= GULPS ? Math.min(act, 1000) : 0);
    }

    boolean isHere() {
        return state != GONE;
    }

    void renew() {
        state = GONE;
        prey = -1;
    }

    void come(ServerLevel level) {
        state = NEARS;
        prey = -1;
        far = FAR;
        from = level.getRandom().nextFloat() * 360;
    }

    /** For tests, too: its shadow comes from there, in ship space, and goes on below the ship to the other side. */
    public void pass(Vec3 at) {
        state = PASSES;
        prey = -1;
        below = false;
        this.at = new Vec3(at.x, ShipShape.DRAFT + DEEP, at.z);
        goal = new Vec3(-at.x, 0, -at.z).normalize().scale(75);
        yaw = towards(goal.subtract(at));
    }

    /** For tests, too: it is there, and from now on it listens. */
    public void arrive(ServerLevel level, ShipEntity ship) {
        if (state != PASSES) at = new Vec3(SIDE, ShipShape.DRAFT + DEEP, -TURNS);
        state = LISTENS;
        prey = -1;
        anger = DEAF;
        still = rams = 0;
        nearestLeg();
        Haunting.sound(level, ship, new Vec3(0, 3, 0), ShipSounds.CALL.get(), 4);
    }

    /** For tests: it has had enough of the noise. */
    public void enrage() {
        anger = 100;
    }

    private static float towards(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(way.x, way.z));
    }

    /** Where it is in the world, even while it is still far; null when it is not there. For tests. */
    public @Nullable Vec3 blip(ShipEntity ship) {
        if (state == GONE) return null;
        double a = Math.toRadians(from);
        return state == NEARS ? ship.position().add(Math.cos(a) * far, 0, Math.sin(a) * far) : ship.pose().toWorld(at);
    }

    /** What there is to notice about the ship, per tick. */
    private float noise(ServerLevel level, ShipEntity ship) {
        float noise = ship.throttle() != 0 && ship.machinery().power() > 0 ? ENGINES : 0;
        if (ship.net().direction != 0) noise += WINCH;
        if (ship.machinery().powered() && !ship.haunting().isDark()) noise += LIGHTS;
        for (int id : ship.riders().keySet()) {
            Vec3 l = ship.riders().get(id).local;
            if (level.getEntity(id) instanceof ServerPlayer player && Flashlight.isLit(player) && !ShipModel.indoors(l.x, l.y + 1, l.z) && !ShipShape.isInside(l)) noise += FLASHLIGHT;
        }
        return noise;
    }

    // ---- how it swims ----

    /** The corner of its rounds that number leads to. */
    private static Vec3 corner(int leg) {
        return new Vec3((leg & 3) == 0 || (leg & 3) == 3 ? SIDE : -SIDE, 0, (leg & 3) < 2 ? TURNS : -TURNS);
    }

    private void nearestLeg() {
        leg = 0;
        for (int i = 1; i < 4; i++) if (corner(i).subtract(at).horizontalDistance() < corner(leg).subtract(at).horizontalDistance()) leg = i;
    }

    private void swim(Vec3 to, double speed, double height, float turns) {
        swim(to, speed, height, turns, 0.06);
    }

    private void swim(Vec3 to, double speed, double height, float turns, double rise) {
        yaw = Mth.wrapDegrees(yaw + Math.clamp(Mth.wrapDegrees(towards(to.subtract(at)) - yaw), -turns, turns));
        double a = Math.toRadians(yaw);
        at = new Vec3(at.x + Math.sin(a) * speed, at.y + Math.clamp(ShipShape.DRAFT + height - at.y, -rise, rise), at.z + Math.cos(a) * speed);
    }

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        if (state == GONE) return;
        time++;
        if (!night) {
            renew();
            return;
        }
        List<Integer> lost = ship.lifebuoy().status().lost();
        if (ship.crew() == 0 && lost.isEmpty() && state < GULPS) return;
        switch (state) {
            case NEARS -> {
                far -= COMES;
                if (time % 260 == 0) Haunting.sound(level, ship, new Vec3(0, 3, 0), ShipSounds.CALL.get(), (float) (1.2 - far / FAR));
                if (far < SEEN) pass(ship.pose().toLocal(blip(ship)));
            }
            case PASSES -> {
                swim(goal, PASS, DEEP, 0.5f);
                if (!below && at.horizontalDistance() < 24) {
                    // Only a creak: whoever looked at the water knows more
                    below = true;
                    ship.sway(0.3f);
                    Haunting.sound(level, ship, new Vec3(0, 2, 0), ShipSounds.GROAN.get(), 2);
                }
                if (at.subtract(goal).horizontalDistance() < 6) arrive(level, ship);
            }
            case LISTENS -> listen(level, ship, lost);
            case HUNTS -> hunt(level, ship, lost);
            case GULPS -> gulp(level, ship, lost);
            default -> charge(level, ship);
        }
    }

    private void listen(ServerLevel level, ShipEntity ship, List<Integer> lost) {
        if (corner(leg).subtract(at).horizontalDistance() < 16) leg++;
        // Never more than a shadow
        swim(corner(leg), SWIMS, DEEP, 1.8f);
        Vec3 near = new Vec3(Math.signum(at.x) * 5, 3, Math.clamp(at.z, -25, 25));
        if (time % 240 == 0) Haunting.sound(level, ship, near, ShipSounds.CALL.get(), 2);
        if (time % 90 == 0) Haunting.sound(level, ship, near, ShipSounds.GROAN.get(), 1.5f);
        prey = lost.stream().filter(id -> swimmer(level, ship, id) != null).min(Comparator.comparingDouble(id -> swimmer(level, ship, id).distanceToSqr(at))).orElse(-1);
        if (prey != -1) {
            state = HUNTS;
            hunt = 0;
            String name = level.getEntity(prey).getName().getString().toUpperCase(Locale.ROOT);
            Haunting.sound(level, ship, near, ShipSounds.CALL.get(), 3);
            return;
        }
        if (rams >= RAMS) {
            if (time - rammed > LEAVES) leave(level, ship);
            return;
        }
        float noise = noise(level, ship);
        still = noise > 0 ? Math.max(0, still - 5) : still + 1;
        anger = noise > 0 ? anger + noise : Math.max(Math.min(anger, 0), anger - FORGETS);
        if (anger >= 100) {
            // Away from the ship first. From now on there is no way back
            anger = 0;
            state = STALKS;
            act = 0;
            goal = new Vec3(Math.copySign(RUN, at.x), 0, level.getRandom().nextInt(17) - 8);
        } else if (still >= QUIET) leave(level, ship);
    }

    /** It swims away, turns around, comes at the ship from the side, out of the water in the end, and sinks again. */
    private void charge(ServerLevel level, ShipEntity ship) {
        act++;
        double side = Math.signum(goal.x);
        switch (state) {
            case STALKS -> {
                swim(goal, LEAVE, DEEP, 3);
                if (at.subtract(goal).horizontalDistance() > 10) return;
                state = CHARGES;
                act = 0;
                Haunting.sound(level, ship, new Vec3(side * 8, 5, goal.z), ShipSounds.CALL.get(), 5);
                Haunting.sound(level, ship, new Vec3(0, 11, -14), SoundEvents.BELL_BLOCK, 3);
            }
            case CHARGES -> {
                boolean up = Math.abs(at.x) < RISES;
                swim(new Vec3(0, 0, goal.z), Math.min(1.25, 0.6 + act * 0.012), up ? HIGH : DEEP, 5, 0.45);
                if (up && act % 2 == 0) foam(level, ship, 40, new Vec3(at.x - side * 24, ShipShape.DRAFT, at.z), 5);
                if (up && act % 14 == 0) Haunting.sound(level, ship, new Vec3(at.x - side * 24, ShipShape.DRAFT, at.z), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 4);
                if (Math.abs(at.x) > HITS && act < 300) return;
                state = SINKS;
                act = 0;
                rammed = time;
                ship.ram(level, (int) side, rams++);
                foam(level, ship, 300, new Vec3(side * 7, ShipShape.DRAFT + 1, at.z), 7);
                Haunting.sound(level, ship, new Vec3(side * 5, 7, at.z), ShipSounds.SHRIEK.get(), 4);
            }
            default -> {
                // Holds on for a moment, then slides back into the sea
                if (act > 10) at = at.add(side * 0.25, -0.26, 0);
                if (act < SINKING) return;
                state = LISTENS;
                nearestLeg();
            }
        }
    }

    private static void foam(ServerLevel level, ShipEntity ship, int much, Vec3 at, double wide) {
        Vec3 w = ship.pose().toWorld(at);
        level.sendParticles(ParticleTypes.SPLASH, w.x, w.y + 0.5, w.z, much, wide / 2, 0.8, wide / 2, 0.4);
        level.sendParticles(ParticleTypes.CLOUD, w.x, w.y + 0.3, w.z, much / 8, wide / 2, 0.4, wide / 2, 0.05);
    }

    private void leave(ServerLevel level, ShipEntity ship) {
        renew();
        Haunting.sound(level, ship, new Vec3(0, 3, 0), ShipSounds.CALL.get(), 0.7f);
    }

    // ---- whoever is in the water ----

    /** Where that one swims, in ship space; null when it cannot get them. Somebody on a lifebuoy is safe only once they are out of the water. */
    private static @Nullable Vec3 swimmer(ServerLevel level, ShipEntity ship, int id) {
        if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || player.getAbilities().invulnerable || !player.isInWater()) return null;
        Vec3 l = ship.pose().toLocal(player.position());
        return l.horizontalDistance() < HUNGRY ? l : null;
    }

    private void hunt(ServerLevel level, ShipEntity ship, List<Integer> lost) {
        Vec3 l = lost.contains(prey) ? swimmer(level, ship, prey) : null;
        if (l == null) {
            back();
            return;
        }
        hunt++;
        double a = hunt * 0.035;
        // Around them, closer and closer, and then from below
        double r = hunt < CIRCLES ? 24 - 10.0 * hunt / CIRCLES : 0;
        swim(l.add(r * Math.cos(a), 0, r * Math.sin(a)), CHASE, DEEP + 3, 3);
        if (time % 100 == 0) Haunting.sound(level, ship, l, ShipSounds.CALL.get(), 2);
        if (hunt < CIRCLES || at.subtract(l).horizontalDistance() > 7 && hunt < COMES_UP) return;
        state = GULPS;
        act = 0;
        at = beside(new Vec3(l.x, ShipShape.DRAFT + DEEP, l.z));
        Haunting.sound(level, ship, l, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3);
        foam(level, ship, 150, new Vec3(at.x, ShipShape.DRAFT, at.z), 9);
    }

    /** Its mouth is wide: next to the hull there is only so much room, though enough to reach whoever clings to it. */
    private static Vec3 beside(Vec3 p) {
        double room = p.z < ShipModel.STERN || p.z > ShipModel.BOW ? 0 : ShipModel.halfWidth(p.z, ShipShape.DRAFT) + 6.5;
        return Math.abs(p.x) < room ? new Vec3(Math.copySign(room, p.x), p.y, p.z) : p;
    }

    private void gulp(ServerLevel level, ShipEntity ship, List<Integer> lost) {
        act++;
        Vec3 l = lost.contains(prey) ? swimmer(level, ship, prey) : null;
        if (act < BITE && l != null) at = beside(at.add(l.subtract(at).multiply(0.08, 0, 0.08)));
        if (act == BITE) {
            Haunting.sound(level, ship, at.add(0, -DEEP, 0), ShipSounds.WAVE_HIT.get(), 3);
            if (l != null && Math.abs(l.x - at.x) < MOUTH && Math.abs(l.z - at.z) < JAWS) swallow(level, ship, (ServerPlayer) level.getEntity(prey));
        }
        if (act >= GULP) back();
    }

    private void swallow(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Haunting.sound(level, ship, at.add(0, -DEEP, 0), SoundEvents.GENERIC_EAT.value(), 4);
        Haunting.tellAll(level, ship, player.getName().getString().toUpperCase(Locale.ROOT) + " FOI ENGOLIDO!");
        player.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SWALLOWED)), Float.MAX_VALUE);
    }

    private void back() {
        state = LISTENS;
        prey = -1;
        rammed = Math.max(rammed, time - LEAVES + 100);
        nearestLeg();
    }
}
