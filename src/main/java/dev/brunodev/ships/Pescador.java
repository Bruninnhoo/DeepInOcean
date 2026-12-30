package dev.brunodev.ships;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Somebody fishes from below, upside down under the ship like its reflection, and the crew is what he fishes for. Among the fish that escape when the net is opened there is one
 * that never tires, whatever hits it: a thin line runs from it over the side. Whoever picks it up is on the hook, and goes over the side and down to him.
 * Anybody can cut the line, before or after. In ship space, on the server; clients get a {@link Status}.
 */
public final class Pescador {
    /** What the crosshair names when it is on the line. */
    public static final BlockPos LINE = new BlockPos(0, -118, 0);
    public static final int GONE = 0, WAITS = 1, PULLS = 2;
    /** How far below the surface his boat is, and how far from the side. */
    private static final double BELOW = 3.6, ASIDE = 2.7;
    /** Blocks per tick: over the deck, over the edge, and down. */
    private static final double DRAG = 0.035, LIFT = 0.045, SINK = 0.11;
    private static final double HELP = 4.5, THICK = 0.16;
    /** Where nothing stands before the bulwark: to starboard (-1) or port, and where along the ship. */
    private static final double[][] CLEAR = {{-1, 7.2}, {1, 5.2}, {1, 6.8}};
    /** Ticks: until he has another go, how long he waits. */
    private static final int REST = 5000, WAIT = 2400;
    private static final float CHANCE = 0.35f;

    /**
     * @param at where the line ends: the fish, or the feet of whoever is on it @param side which of CLEAR it goes over @param prey entity id of the bait or the victim
     * @param work how far the line is cut, in percent @param grip how nearly they have torn themselves off it, in percent
     */
    public record Status(int state, Vec3 at, int side, int prey, int work, int grip) {
        public static final Status NONE = new Status(GONE, Vec3.ZERO, 0, -1, 0, 0);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(state);
            if (state == GONE) return;
            Slick.writeVec(buf, at);
            buf.writeByte(side);
            buf.writeInt(prey);
            buf.writeByte(work);
            buf.writeByte(grip);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int state = buf.readByte();
            return state == GONE ? NONE : new Status(state, Slick.readVec(buf), buf.readByte(), buf.readInt(), buf.readByte(), buf.readByte());
        }

        public boolean isHere() {
            return state != GONE;
        }

        public int victim() {
            return state == PULLS ? prey : -1;
        }

        /** Where the line goes over the side. */
        public Vec3 edge() {
            return Pescador.edge(side);
        }

        /** The middle of his boat. */
        public Vec3 boat() {
            return edge().multiply(1, 0, 1).add(out() * ASIDE, ShipModel.DRAFT - BELOW, 0);
        }

        /** Which way the sea is, along x. */
        public double out() {
            return CLEAR[side][0];
        }

        /** The end of the line: in the fish, or in a hand. */
        public Vec3 hook() {
            return at.add(0, state == PULLS ? 1.1 : 0.08, 0);
        }

        /** Are they over the side by now? */
        public boolean isOverboard() {
            return state == PULLS && at.x * out() > edge().x * out() - 0.1;
        }

        /** All that can be reached of the line, as points from the hook on. */
        public List<Vec3> line() {
            if (state == GONE) return List.of();
            ShipModel.P tip = PescadorBody.TIP;
            Vec3 rod = boat().add(-out() * tip.x(), -tip.y(), out() * tip.z());
            return isOverboard() && at.y < edge().y - 1.2 ? List.of(hook(), rod) : List.of(hook(), edge(), rod);
        }

        /** Is the line under the crosshair of who looks from there to there? */
        public boolean isHit(Vec3 eye, Vec3 end) {
            List<Vec3> line = line();
            Vec3 look = end.subtract(eye);
            double far = look.length();
            for (int i = 0; i + 1 < line.size(); i++) {
                Vec3 a = line.get(i), b = line.get(i + 1);
                int n = (int) Math.ceil(a.distanceTo(b) / 0.12);
                for (int k = 1; k <= n; k++) {
                    // Not the fish itself: that is another thing to click on
                    Vec3 p = a.lerp(b, k / (double) n);
                    double t = p.subtract(eye).dot(look) / (far * far);
                    if (t < 0 || t > 1 || eye.add(look.scale(t)).distanceTo(p) > THICK || i == 0 && state == WAITS && p.distanceTo(a) < 0.35) continue;
                    if (ShipShape.get().clear(eye, p.add(0, 0.06, 0)) > 0.95) return true;
                }
            }
            return false;
        }

        public Status since(Status old, float partial) {
            return state == GONE || old.state != state || old.at.distanceToSqr(at) > 4 ? this : new Status(state, old.at.lerp(at, partial), side, prey, work, grip);
        }
    }

    private int state, prey = -1, time, since, rest = REST / 2, touched, struggled, side, leg;
    private float work, grip;
    private Vec3 at = Vec3.ZERO, spot = Vec3.ZERO;
    private final Map<Integer, Integer> cuts = new HashMap<>();

    public Status status() {
        return state == GONE ? Status.NONE : new Status(state, at, side, prey, (int) Math.clamp(work, 0, 100), (int) Math.clamp(grip, 0, 100));
    }

    public boolean isHere() {
        return state != GONE;
    }

    boolean holds(int id) {
        return state == PULLS && prey == id;
    }

    public boolean isBait(int id) {
        return state == WAITS && prey == id;
    }

    private static Vec3 edge(int side) {
        double z = CLEAR[side][1];
        return new Vec3(CLEAR[side][0] * (ShipModel.halfWidth(z, ShipModel.DECK) + 0.14), ShipModel.DECK + 1.04, z);
    }

    private void go(int to) {
        state = to;
        since = 0;
        work = grip = 0;
        cuts.clear();
    }

    /** For tests: lets go of whoever he has. */
    public void release(ServerLevel level, ShipEntity ship) {
        if (state == PULLS) free(level, ship, "");
        else renew();
    }

    private void renew() {
        go(GONE);
        prey = -1;
        rest = REST;
    }

    // ---- the bait ----

    /** The net was opened, and fish jumped out of it onto the deck. */
    void land(ServerLevel level, ShipEntity ship) {
        Haunting night = ship.haunting();
        if (night.calm || !ship.trouble().isOn() || !ship.carranca().isNight(level) || night.isActive() || isHere() || rest > 0 || level.getRandom().nextFloat() > CHANCE * ship.omen()) return;
        cast(level, ship);
    }

    /** Throws his bait aboard. @return whether there was water enough for him, and a place on the deck */
    public boolean cast(ServerLevel level, ShipEntity ship) {
        if (state == PULLS) return false;
        if (state == WAITS && level.getEntity(prey) instanceof ItemEntity old) old.discard();
        renew();
        RandomSource random = level.getRandom();
        for (int i = 0; i < 30; i++) {
            int where = random.nextInt(CLEAR.length);
            Vec3 edge = edge(where);
            double out = CLEAR[where][0];
            Vec3 to = new Vec3(edge.x - out * (1.9 + random.nextDouble() * 1.7), ShipModel.DECK, edge.z + random.nextDouble() * 0.6 - 0.3);
            if (!isFree(new Vec3(out * (Math.abs(edge.x) - 0.9), to.y, edge.z), to)) continue;
            if (!level.getFluidState(BlockPos.containing(ship.pose().toWorld(new Status(WAITS, to, where, -1, 0, 0).boat().add(0, -1.8, 0)))).is(FluidTags.WATER)) continue;
            ItemStack fish = new ItemStack(random.nextInt(3) == 0 ? Items.SALMON : Items.COD);
            fish.set(ShipsMod.LIVELY.get(), true);
            ItemEntity bait = Catch.spawn(level, ship, fish, to.add(0, 0.9, 0), new Vec3(0, 0.1, 0), 20);
            if (bait == null) return false;
            go(WAITS);
            prey = bait.getId();
            spot = at = to;
            side = where;
            return true;
        }
        return false;
    }

    /** Can somebody be dragged from there to here? */
    private static boolean isFree(Vec3 a, Vec3 b) {
        ShipShape shape = ShipShape.get();
        for (double z : new double[] {-0.28, 0, 0.28}) for (double up : new double[] {0.15, 0.8, 1.5}) if (shape.clear(a.add(0, up, z), b.add(0, up, z)) < 1) return false;
        return shape.clear(b.add(0, 0.2, 0), b.add(0, -0.3, 0)) < 1;
    }

    /** It thrashes about like the others do, but never far. */
    void flop(ShipEntity ship, ItemEntity item, RandomSource random) {
        Vec3 l = ship.riders().get(item.getId()).local, back = spot.subtract(l).multiply(1, 0, 1);
        Vec3 way = back.length() > 0.5 ? back.normalize().scale(0.09) : new Vec3(random.nextDouble() * 0.12 - 0.06, 0, random.nextDouble() * 0.12 - 0.06);
        item.setDeltaMovement(ship.pose().rotate(way.add(0, 0.17 + random.nextDouble() * 0.06, 0)));
    }

    /** Somebody bent down for it. */
    public void bite(ServerLevel level, ShipEntity ship, ServerPlayer player, ItemEntity bait) {
        Rider rider = ship.riders().get(player.getId());
        if (!isBait(bait.getId()) || rider == null || ship.isCaught(player.getId()) || ship.isDown(player.getId()) || !player.isAlive() || player.isSpectator()) return;
        bait.discard();
        go(PULLS);
        prey = player.getId();
        leg = 0;
        at = rider.local;
        ship.releaseHelm(prey);
        player.hurtServer(level, level.damageSources().generic(), 2);
        Haunting.sound(level, ship, at, SoundEvents.FISHING_BOBBER_RETRIEVE, 2);
        Haunting.sound(level, ship, at, ShipSounds.SHRIEK.get(), 1.2f);
        Haunting.tellAll(level, ship, "ALGUÉM LÁ EMBAIXO FISGOU " + player.getName().getString().toUpperCase(Locale.ROOT) + "!");
    }

    // ---- hands ----

    /** Somebody works on the line with whatever they have. */
    void cut(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (state == GONE || rider == null || holds(player.getId()) || ship.isCaught(player.getId()) || time - cuts.getOrDefault(player.getId(), -100) < 3) return;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0);
        Status it = status();
        List<Vec3> line = it.line();
        double near = HELP + 1;
        for (int i = 0; i + 1 < line.size(); i++) for (double t = 0; t <= 1; t += 0.05) near = Math.min(near, line.get(i).lerp(line.get(i + 1), t).distanceTo(eye));
        if (near > HELP) return;
        cuts.put(player.getId(), time);
        touched = time;
        work += player.getMainHandItem().is(Items.SHEARS) ? 34 : 11;
        Haunting.sound(level, ship, rider.local, SoundEvents.SHEARS_SNIP.value(), 0.5f);
        if (work < 100) return;
        Haunting.sound(level, ship, it.edge(), SoundEvents.ITEM_BREAK.value(), 1.2f);
        if (state == WAITS) {
            // What is left is a dead fish
            if (level.getEntity(prey) instanceof ItemEntity bait) {
                ItemStack fish = bait.getItem().copy();
                fish.remove(ShipsMod.LIVELY.get());
                bait.setItem(fish);
            }
            renew();
        } else free(level, ship, "CORTARAM A LINHA! ");
    }

    public void struggle(ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId()) || time - struggled < 3) return;
        struggled = time;
        grip += ship.crew() > 1 ? 3 : 5;
    }

    private void free(ServerLevel level, ShipEntity ship, String how) {
        Rider rider = ship.riders().get(prey);
        boolean out = status().isOverboard();
        if (level.getEntity(prey) instanceof ServerPlayer player) {
            Haunting.tellAll(level, ship, how + player.getName().getString() + (out ? " ESTÁ NO MAR!" : " ESTÁ LIVRE!"));
            if (out) ship.unseat(player);
            else if (rider != null) rider.local = new Vec3(at.x, ShipModel.DECK + 0.05, at.z);
        }
        renew();
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship, boolean stays) {
        time++;
        if (state == GONE) {
            if (rest > 0) rest--;
            return;
        }
        since++;
        if (time - touched > 12) work = Math.max(0, work - 1);
        if (state == WAITS) {
            Rider rider = ship.riders().get(prey);
            if (rider == null || !(level.getEntity(prey) instanceof ItemEntity bait) || !bait.isAlive()) {
                renew();
                return;
            }
            at = rider.local;
            if (since % 130 == 90) Haunting.sound(level, ship, status().edge(), SoundEvents.FISHING_BOBBER_RETRIEVE, 0.25f);
            if (since < WAIT && stays) return;
            // Nobody bit: he pulls it in
            ship.riders().remove(prey);
            Vec3 out = status().edge().add(CLEAR[side][0] * 0.6, 0.5, 0);
            ship.fish().overboard(bait, ship.pose().toWorld(out), ship.velocityAt(out).add(ship.pose().rotate(new Vec3(CLEAR[side][0] * 0.12, 0.2, 0))));
            renew();
            return;
        }
        Rider rider = ship.riders().get(prey);
        if (rider == null || !(level.getEntity(prey) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            renew();
            return;
        }
        grip = Math.max(0, grip - 0.2f);
        if (grip >= 100) {
            player.hurtServer(level, level.damageSources().generic(), 2);
            free(level, ship, "ARRANCOU O ANZOL DA MÃO! ");
            return;
        }
        // To the side, up, over it, and down; in jerks, like somebody who reels in
        Vec3 edge = edge(side), deep = new Vec3(edge.x + CLEAR[side][0] * 1.3, ShipModel.DRAFT - BELOW - 2, edge.z), foot = new Vec3(edge.x - CLEAR[side][0] * 0.55, ShipModel.DECK + 0.05, edge.z);
        Vec3 to = leg == 0 ? foot : leg == 1 ? new Vec3(foot.x, edge.y + 0.12, foot.z) : leg == 2 ? new Vec3(edge.x + CLEAR[side][0] * 0.75, edge.y + 0.12, edge.z) : deep;
        double step = leg == 0 ? DRAG * (0.35 + 1.3 * Math.max(0, Math.sin(time * 0.35))) : leg == 3 ? SINK : LIFT;
        Vec3 way = to.subtract(at);
        boolean dry = at.y > ShipModel.DRAFT - 0.6;
        at = way.length() <= step ? to : at.add(way.scale(step / way.length()));
        if (at == to && leg < 3) leg++;
        rider.local = at;
        if (time % 18 == 0) Haunting.sound(level, ship, at, SoundEvents.FISHING_BOBBER_RETRIEVE, 0.9f);
        if (dry && at.y <= ShipModel.DRAFT - 0.6) Haunting.sound(level, ship, at, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1);
        if (at.distanceTo(deep) < 0.01 && time % 20 == 0) player.hurtServer(level, level.damageSources().generic(), player.getHealth() <= 4 ? 40 : 4);
    }
}
