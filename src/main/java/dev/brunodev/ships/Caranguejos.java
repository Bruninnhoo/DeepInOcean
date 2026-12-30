package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Crabs that climb up the hull of a ship that hardly moves, take a fish from the pen or whatever else lies on the deck, and run back into the sea with it, sideways.
 * With empty claws they stand up to people, and who comes too close is pinched and lets go of what they hold: the next crab has it. One gets rid of them with a kick.
 * They live in ship space, on the server; clients get a {@link Status}.
 */
public final class Caranguejos {
    /** What the crosshair names when there is one under it. */
    public static final BlockPos IT = new BlockPos(0, -115, 0);
    /** Up the hull; over the rail; after something; claws up; off with it; over the rail again; kicked; on its back. */
    public static final int CLIMBS = 0, ENTERS = 1, SEEKS = 2, THREATENS = 3, RUNS = 4, LEAVES = 5, FLIES = 6, LIES = 7;
    public static final int MOST = 5;
    /** Ticks between two visits, and one in so many ticks after that one comes. */
    private static final int REST = 9000, SELDOM = 2400;
    /** The ship goes slower than this, and at least so many fish lie on deck. */
    private static final double SLOW = 0.2;
    private static final int BAIT = 4;
    private static final double SEEK = 0.085, RUN = 0.12, RAIL = 1.15;
    /** Ticks over the rail, on its back, before a pinch, and before the same one pinches again; how long it looks for something at the most. */
    private static final int HOP = 18, DAZED = 60, AIMS = 12, CALMS = 90, GIVES_UP = 500;
    private static final double SIZE = 0.3;

    /** One of them. at: its feet. */
    public record Seen(int id, Vec3 at, float yaw, int mood, ItemStack held) {
        public boolean isHit(Vec3 a, Vec3 b) {
            return Caranguejos.hit(at, a, b) != null;
        }
    }

    public record Status(List<Seen> crabs) {
        public static final Status NONE = new Status(List.of());

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(crabs.size());
            for (Seen c : crabs) {
                buf.writeVarInt(c.id);
                Slick.writeVec(buf, c.at);
                buf.writeFloat(c.yaw);
                buf.writeByte(c.mood);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.held);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int n = buf.readByte();
            if (n == 0) return NONE;
            List<Seen> crabs = new ArrayList<>(n);
            for (int i = 0; i < n; i++) crabs.add(new Seen(buf.readVarInt(), Slick.readVec(buf), buf.readFloat(), buf.readByte(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
            return new Status(crabs);
        }

        public boolean isHit(Vec3 a, Vec3 b) {
            return crabs.stream().anyMatch(c -> c.isHit(a, b));
        }

        /** As drawn, on the way from an older one to this. */
        public Status since(Status old, float partial) {
            return crabs.isEmpty() ? this : new Status(crabs.stream().map(c -> {
                for (Seen o : old.crabs) if (o.id == c.id) return new Seen(c.id, o.at.lerp(c.at, partial), Mth.rotLerp(partial, o.yaw, c.yaw), c.mood, c.held);
                return c;
            }).toList());
        }
    }

    private static final class Crab {
        private final int id;
        private int mood, since, wait, calm;
        private Vec3 at, from = Vec3.ZERO, to = Vec3.ZERO, speed = Vec3.ZERO;
        private @Nullable Vec3 step;
        private float yaw;
        private ItemStack held = ItemStack.EMPTY;

        private Crab(int id, Vec3 at) {
            this.id = id;
            this.at = at;
        }

        private void be(int mood) {
            this.mood = mood;
            since = 0;
            step = null;
        }
    }

    private final List<Crab> crabs = new ArrayList<>();
    /** What they had in their claws when the game was closed. */
    private final List<ItemStack> kept = new ArrayList<>();
    private int next, rest, time, stolen;
    /** For tests: they do not come by themselves. */
    public boolean calm;

    public Status status() {
        return crabs.isEmpty() ? Status.NONE : new Status(crabs.stream().map(c -> new Seen(c.id, c.at, c.yaw, c.mood, c.held)).toList());
    }

    public boolean isHere() {
        return !crabs.isEmpty();
    }

    private static @Nullable Vec3 hit(Vec3 at, Vec3 a, Vec3 b) {
        Vec3 hit = new AABB(at, at.add(0, 0.45, 0)).inflate(0.42, 0.08, 0.42).clip(a, b).orElse(null);
        return hit != null && ShipShape.get().clear(a, hit) > 0.97 ? hit : null;
    }

    private static void sound(ServerLevel level, ShipEntity ship, Vec3 at, SoundEvent sound, float volume) {
        FishingNet.sound(level, ship, BlockPos.containing(at), sound, volume);
    }

    private static void all(ServerLevel level, ShipEntity ship, Component text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) player.sendOverlayMessage(text);
    }

    private static Component about(String before, ItemStack what, String after) {
        return Component.literal(before).append(what.getHoverName()).append(after);
    }

    // ---- coming aboard ----

    /** So many of them, one after the other, up one side of the ship. */
    public void come(ServerLevel level, ShipEntity ship, int n) {
        RandomSource random = level.getRandom();
        int side = random.nextBoolean() ? 1 : -1;
        stolen = 0;
        for (int i = 0; i < n && crabs.size() < MOST; i++) {
            double z = -7 + random.nextDouble() * 22;
            Crab crab = new Crab(next++, new Vec3(side * hull(z), ShipModel.DRAFT - 1, z));
            crab.wait = i * 25;
            crab.yaw = -90 * side;
            crab.be(CLIMBS);
            crabs.add(crab);
        }
    }

    void renew() {
        crabs.clear();
        kept.clear();
    }

    private static double hull(double z) {
        return ShipModel.halfWidth(z, ShipModel.DECK) + 0.12;
    }

    private static boolean isOnDeck(Vec3 l) {
        return Math.abs(l.y - ShipModel.DECK) < 1 && Floor.DECK.has(l) && !ShipModel.indoors(l.x, l.y + 0.5, l.z);
    }

    private static boolean isAtRail(Vec3 l) {
        return Math.abs(l.x) > ShipModel.halfWidth(l.z, ShipModel.DECK) - 1.15;
    }

    /** How high the fish lie there, over the deck. */
    private static double heap(ShipEntity ship, Vec3 l) {
        int i = Cooler.under(l);
        return i < 0 ? 0 : 0.4 * ship.cooler().status().box(i) / Cooler.ROOM;
    }

    // ---- what they are after ----

    private static boolean hasFish(ShipEntity ship, Vec3 l) {
        int i = Cooler.under(l);
        return i >= 0 && ship.cooler().status().box(i) > 0;
    }

    /** Something that lies about, or somebody who does, with something in their hand. */
    private static boolean isLoot(ServerLevel level, ShipEntity ship, int id) {
        Rider rider = ship.riders().get(id);
        if (rider == null || !isOnDeck(rider.local)) return false;
        Entity e = level.getEntity(id);
        return e instanceof ItemEntity item && item.isAlive() || e instanceof ServerPlayer p && ship.isDown(id) && !p.getMainHandItem().isEmpty();
    }

    private static List<Integer> loot(ServerLevel level, ShipEntity ship) {
        return ship.riders().keySet().stream().filter(id -> isLoot(level, ship, id)).toList();
    }

    /** @return whether there was something within reach */
    private boolean take(ServerLevel level, ShipEntity ship, Crab crab) {
        for (int id : loot(level, ship)) {
            if (ship.riders().get(id).local.subtract(crab.at).horizontalDistance() > 0.85) continue;
            Entity e = level.getEntity(id);
            if (e instanceof ItemEntity item) {
                ItemStack left = item.getItem().copy();
                crab.held = left.split(1);
                if (left.isEmpty()) item.discard();
                else item.setItem(left);
            } else crab.held = ((ServerPlayer) e).getMainHandItem().split(1);
            break;
        }
        if (crab.held.isEmpty() && hasFish(ship, crab.at) && ship.cooler().steal(level.getRandom())) crab.held = Catch.fish(level.getRandom(), false, ship.worth());
        if (crab.held.isEmpty()) return false;
        crab.be(RUNS);
        sound(level, ship, crab.at, SoundEvents.SLIME_ATTACK, 0.7f);
        all(level, ship, about("Um caranguejo pegou: ", crab.held, "!"));
        return true;
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        if (rest > 0) rest--;
        for (ItemStack stack : kept) Catch.spawn(level, ship, stack, new Vec3(0, ShipModel.DECK + 0.4, 9), Vec3.ZERO, 10);
        kept.clear();
        if (crabs.isEmpty()) {
            if (!calm && rest == 0 && ship.trouble().isOn() && ship.crew() > 0 && !ship.isMoored() && Math.abs(ship.speed()) < SLOW && !ship.haunting().isActive()
                && level.getRandom().nextFloat() < ship.omen() / SELDOM && ship.cooler().status().onDeck() + loot(level, ship).size() >= BAIT) come(level, ship, Math.min(MOST, 2 + ship.crew()));
            return;
        }
        for (Crab crab : List.copyOf(crabs)) move(level, ship, crab);
        if (!crabs.isEmpty()) return;
        rest = REST;
        if (stolen > 0) all(level, ship, Component.literal("Os caranguejos foram embora. Levaram: " + stolen));
    }

    private void move(ServerLevel level, ShipEntity ship, Crab crab) {
        if (crab.wait > 0) {
            crab.wait--;
            return;
        }
        crab.since++;
        if (crab.calm > 0) crab.calm--;
        if (crab.mood < FLIES && crab.mood != THREATENS && (time + crab.id * 3) % 9 == 0) sound(level, ship, crab.at, SoundEvents.SPIDER_STEP, crab.mood == CLIMBS ? 1 : 0.5f);
        switch (crab.mood) {
            case CLIMBS -> {
                crab.at = crab.at.add(0, 0.065, 0);
                if (crab.at.y >= ShipModel.DECK + RAIL) hop(crab, ENTERS, Floor.DECK.snap(new Vec3(crab.at.x * 0.85, ShipModel.DECK, crab.at.z)));
            }
            case ENTERS -> {
                if (hopped(crab)) crab.be(SEEKS);
            }
            case SEEKS -> seek(level, ship, crab);
            case THREATENS -> threaten(level, ship, crab);
            case RUNS -> {
                List<Vec3> people = people(level, ship);
                Predicate<Vec3> far = l -> isAtRail(l) && people.stream().allMatch(p -> p.distanceTo(l) > 2.5);
                // Cornered, any way out will do
                if (!walk(ship, crab, crab.since % 40 < 30 ? far : Caranguejos::isAtRail, RUN) && crab.since < 1200) return;
                if (isAtRail(crab.at)) hop(crab, LEAVES, new Vec3(Math.signum(crab.at.x) * (hull(crab.at.z) + 0.3), ShipModel.DECK + 0.6, crab.at.z));
                else crab.step = null;
            }
            case LEAVES -> {
                if (crab.since <= HOP) hopped(crab);
                else crab.at = crab.at.add(0, -0.35, 0);
                if (crab.at.y < ShipModel.DRAFT) lose(level, ship, crab);
            }
            case FLIES -> fly(level, ship, crab);
            default -> {
                if (crab.since < DAZED) return;
                // Not where it could walk: that one is done for
                if (Math.abs(crab.at.y - ShipModel.DECK) > 1.3) crabs.remove(crab);
                else crab.be(SEEKS);
            }
        }
    }

    private static List<Vec3> people(ServerLevel level, ShipEntity ship) {
        return ship.riders().entrySet().stream().filter(e -> level.getEntity(e.getKey()) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() && !ship.isDown(e.getKey())).map(e -> e.getValue().local).toList();
    }

    private static @Nullable ServerPlayer nearest(ServerLevel level, ShipEntity ship, Vec3 at, double far) {
        ServerPlayer best = null;
        for (var e : ship.riders().entrySet()) {
            double d = e.getValue().local.distanceTo(at);
            if (d >= far || !(level.getEntity(e.getKey()) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || ship.isDown(e.getKey()) || ship.isCaught(e.getKey())) continue;
            far = d;
            best = p;
        }
        return best;
    }

    private void seek(ServerLevel level, ShipEntity ship, Crab crab) {
        if (crab.calm == 0 && nearest(level, ship, crab.at, 1.9) != null) {
            crab.be(THREATENS);
            sound(level, ship, crab.at, SoundEvents.SHEARS_SNIP.value(), 0.8f);
            return;
        }
        if (take(level, ship, crab)) return;
        List<Vec3> goals = loot(level, ship).stream().map(id -> ship.riders().get(id).local).toList();
        boolean fish = ship.cooler().status().onDeck() > 0;
        // Nothing to be had here
        if (goals.isEmpty() && !fish && crab.since > 100 || crab.since > GIVES_UP) {
            crab.be(RUNS);
            return;
        }
        walk(ship, crab, Floor.near(goals).or(l -> hasFish(ship, l)), SEEK);
    }

    /** It turns to whoever it is, claws up, and pinches when they come closer. */
    private void threaten(ServerLevel level, ShipEntity ship, Crab crab) {
        ServerPlayer near = nearest(level, ship, crab.at, 2.4);
        if (near == null || crab.since > 70) {
            crab.calm = near == null ? 0 : CALMS;
            crab.be(SEEKS);
            return;
        }
        Vec3 l = ship.riders().get(near.getId()).local, way = l.subtract(crab.at).multiply(1, 0, 1);
        crab.yaw += Math.clamp(Mth.wrapDegrees(towards(way) - crab.yaw), -20, 20);
        if (crab.since % 14 == 0) sound(level, ship, crab.at, SoundEvents.SHEARS_SNIP.value(), 0.7f);
        if (crab.since < AIMS || way.length() > 1.25 || Math.abs(l.y - crab.at.y) > 0.8) return;
        crab.calm = CALMS;
        crab.be(SEEKS);
        sound(level, ship, crab.at, SoundEvents.SHEARS_SNIP.value(), 1.5f);
        // It hurts, but nobody dies of it
        if (near.getHealth() > 3) near.hurtServer(level, level.damageSources().generic(), 1);
        ItemStack lost = near.getMainHandItem().copyAndClear();
        if (lost.isEmpty()) {
            Catch.tell(near, "BELISCÃO!");
            return;
        }
        Vec3 off = way.length() < 0.05 ? new Vec3(0, 0, 1) : way.normalize();
        Catch.spawn(level, ship, lost, l.add(0, 0.9, 0), off.scale(-0.08).add(0, 0.15, 0), 30);
        near.sendOverlayMessage(about("BELISCÃO! Você largou: ", lost, "!"));
    }

    private static float towards(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(way.x, way.z));
    }

    /** @return whether it is there, or there is no way */
    private static boolean walk(ShipEntity ship, Crab crab, Predicate<Vec3> goal, double speed) {
        if (crab.step == null || crab.since % 10 == 0 || crab.at.subtract(crab.step).horizontalDistance() < 0.02) {
            if (goal.test(crab.at)) return true;
            crab.step = Floor.DECK.stride(crab.at, goal);
        }
        if (crab.step == null) return true;
        Vec3 way = crab.step.subtract(crab.at).multiply(1, 0, 1);
        if (way.length() > speed) way = way.normalize().scale(speed);
        // Sideways, whichever side is nearer
        if (way.length() > 0.01) {
            float left = Mth.wrapDegrees(towards(way) + 90 - crab.yaw), right = Mth.wrapDegrees(towards(way) - 90 - crab.yaw);
            crab.yaw += Math.clamp(Math.abs(left) < Math.abs(right) ? left : right, -15, 15);
        }
        Vec3 to = crab.at.add(way);
        crab.at = new Vec3(to.x, ShipModel.DECK + heap(ship, to), to.z);
        return false;
    }

    // ---- over the rail ----

    private static void hop(Crab crab, int mood, Vec3 to) {
        crab.from = crab.at;
        crab.to = to;
        crab.be(mood);
    }

    private static boolean hopped(Crab crab) {
        double t = Math.min(1, crab.since / (double) HOP), top = ShipModel.DECK + RAIL + 0.1;
        Vec3 p = crab.from.lerp(crab.to, t);
        crab.at = new Vec3(p.x, p.y + Math.max(0, top - Math.max(crab.from.y, crab.to.y)) * Math.sin(Math.PI * t), p.z);
        return t >= 1;
    }

    /** Back in the sea with what it took. Fish are eaten, everything else floats: whoever dares can go and get it. */
    private void lose(ServerLevel level, ShipEntity ship, Crab crab) {
        crabs.remove(crab);
        sound(level, ship, crab.at, SoundEvents.PLAYER_SPLASH, 0.8f);
        if (crab.held.isEmpty()) return;
        stolen++;
        if (crab.held.is(ItemTags.FISHES)) {
            all(level, ship, about("O caranguejo fugiu para o mar com: ", crab.held, "..."));
            return;
        }
        Vec3 w = ship.pose().toWorld(crab.at.add(Math.signum(crab.at.x) * 0.8, 0.2, 0));
        level.addFreshEntity(new ItemEntity(level, w.x, w.y, w.z, crab.held, 0, 0, 0));
        all(level, ship, about("O caranguejo largou no mar: ", crab.held, "!"));
    }

    // ---- kicked ----

    /** @return whether that blow was for one of them */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || crabs.isEmpty()) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1)), end = eye.add(look.scale(Catch.REACH));
        Crab best = null;
        double near = 100;
        for (Crab crab : crabs) {
            Vec3 hit = hit(crab.at, eye, end);
            if (hit == null || hit.distanceTo(eye) >= near) continue;
            near = hit.distanceTo(eye);
            best = crab;
        }
        if (best == null) return false;
        if (best.mood == FLIES && best.since < 6) return true;
        Vec3 way = look.multiply(1, 0, 1);
        best.speed = (way.length() < 0.01 ? new Vec3(0, 0, 1) : way.normalize()).scale(0.36).add(0, 0.33, 0);
        if (!best.held.isEmpty()) {
            all(level, ship, Component.empty().append(player.getDisplayName()).append(" salvou: ").append(best.held.getHoverName()).append("!"));
            // On this side of the rail
            Vec3 back = Math.abs(best.at.x) > ShipModel.halfWidth(best.at.z, ShipModel.DECK) - 0.6 ? Floor.DECK.snap(new Vec3(best.at.x * 0.85, ShipModel.DECK, best.at.z)) : best.at;
            Catch.spawn(level, ship, best.held, back.add(0, 0.4, 0), new Vec3(0, 0.12, 0), 5);
            best.held = ItemStack.EMPTY;
        }
        best.be(FLIES);
        sound(level, ship, best.at, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1);
        return true;
    }

    /** The freight does not brake for them. */
    void runOver(ServerLevel level, ShipEntity ship, AABB box, Vec3 way) {
        for (Crab crab : crabs) {
            if (crab.mood < SEEKS || crab.mood == LEAVES || crab.mood == FLIES || !box.contains(crab.at.add(0, 0.1, 0))) continue;
            if (!crab.held.isEmpty()) Catch.spawn(level, ship, crab.held, crab.at.add(0, 0.4, 0), new Vec3(0, 0.12, 0), 5);
            crab.held = ItemStack.EMPTY;
            crab.speed = way.normalize().scale(0.3).add(0, 0.33, 0);
            crab.be(FLIES);
            sound(level, ship, crab.at, SoundEvents.TURTLE_EGG_CRACK, 1.5f);
        }
    }

    private void fly(ServerLevel level, ShipEntity ship, Crab crab) {
        ShipShape shape = ShipShape.get();
        crab.speed = new Vec3(crab.speed.x, Math.max(-0.6, crab.speed.y - 0.04), crab.speed.z);
        Vec3 s = crab.speed;
        double x = Intruso.free(shape, crab.at, new Vec3(s.x, 0, 0), SIZE) ? s.x : 0, z = Intruso.free(shape, crab.at.add(x, 0, 0), new Vec3(0, 0, s.z), SIZE) ? s.z : 0;
        // On its way up it goes on pushing: a rail does not send it back, a wall does
        double back = s.y > 0.03 ? -1 : 0.3, up = s.y;
        crab.at = crab.at.add(x, 0, z);
        crab.yaw += 24;
        boolean lands = false;
        if (s.y > 0) {
            if (shape.clear(crab.at.add(0, 0.3, 0), crab.at.add(0, s.y + 0.35, 0)) < 1) up = 0;
            crab.at = crab.at.add(0, up, 0);
        } else {
            Vec3 from = crab.at.add(0, 0.15, 0), to = crab.at.add(0, s.y, 0);
            double down = shape.clear(from, to);
            lands = down < 1;
            crab.at = lands ? from.lerp(to, down) : to;
            if (lands) up = 0;
        }
        double slows = lands ? 0.6 : 0.99;
        crab.speed = new Vec3((x == s.x ? s.x : -s.x * back) * slows, up, (z == s.z ? s.z : -s.z * back) * slows);
        if (crab.at.y < ShipModel.DRAFT - 0.2 && !ShipShape.isInside(crab.at)) {
            crabs.remove(crab);
            sound(level, ship, crab.at, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.8f);
        } else if (lands && crab.speed.horizontalDistance() < 0.05) crab.be(LIES);
    }

    void save(ValueOutput out) {
        List<ItemStack> held = crabs.stream().map(c -> c.held).filter(s -> !s.isEmpty()).toList();
        if (!held.isEmpty()) out.store("caranguejos", ItemStack.CODEC.listOf(), held);
        out.putInt("caranguejosRest", crabs.isEmpty() ? rest : REST);
    }

    void load(ValueInput in) {
        crabs.clear();
        kept.clear();
        in.read("caranguejos", ItemStack.CODEC.listOf()).ifPresent(kept::addAll);
        rest = in.getIntOr("caranguejosRest", 0);
    }
}
