package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The wrong fish: something that comes up with the others and hides among them in the pen. A puffer that blows itself up and shoves everybody away, an
 * eel that gives a shock to whoever is wet, or an octopus that sits on somebody's face. It goes where the fish go, and in the tank the cargo rots until
 * somebody puts their arm in and takes it out. One gets rid of it over the side: kicked, or by hand, which has to be quick.
 * It lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Intruso {
    /** What a click on it names, and one by whoever pulls at the octopus. */
    public static final BlockPos IT = new BlockPos(0, -109, 0), PULL = new BlockPos(0, -113, 0);
    public static final int PUFFER = 0, EEL = 1, OCTOPUS = 2;
    /** Where it is: nowhere, among the fish on the deck, loose, in somebody's hands, on somebody's face, on the conveyor, in the tank. */
    public static final int GONE = 0, PEN = 1, LOOSE = 2, HELD = 3, FACE = 4, BELT = 5, TANK = 6;
    /** One in so many nets with enough in it to hide in. */
    private static final float OFTEN = 0.35f;
    private static final int ENOUGH = 8;
    /** How long it lets itself be carried, each kind. */
    private static final int[] PATIENCE = {110, 170, 90};
    /** Ticks full of air, dazed after a kick, on a face at the most, and between two fish that rot. */
    private static final int FULL = 130, DAZED = 45, CLINGS = 900, ROTS = 100;
    private static final double SHOVES = 3.2, SHOCKS = 4.5;

    /** at: its belly; null when nobody can see it. swell: how full of air the puffer is, or how close the eel to its next shock, 0 to 1. who: in whose hands, or on whose face. work: how far they are with pulling it off, in percent. */
    public record Status(int kind, int place, @Nullable Vec3 at, float yaw, float swell, int who, int work) {
        public static final Status NONE = new Status(0, GONE, null, 0, 0, -1, 0);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(place | kind << 3 | (at != null ? 32 : 0));
            if (place == GONE) return;
            if (at != null) Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
            buf.writeFloat(swell);
            buf.writeVarInt(who + 1);
            buf.writeByte(work);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int bits = buf.readByte(), place = bits & 7;
            if (place == GONE) return NONE;
            return new Status(bits >> 3 & 3, place, (bits & 32) != 0 ? Slick.readVec(buf) : null, buf.readFloat(), buf.readFloat(), buf.readVarInt() - 1, buf.readByte());
        }

        /** Half its width. */
        public double size() {
            return kind == PUFFER ? 0.24 + 0.4 * swell : 0.24;
        }

        public boolean isHeldBy(int id) {
            return place == HELD && who == id;
        }

        /** Whoever has it before their eyes sees nothing else. */
        public boolean blinds(int id) {
            return place == FACE && who == id;
        }

        /** Does this way through the ship, from a to b, meet it? */
        public boolean isHit(Vec3 a, Vec3 b) {
            if (at == null || place != LOOSE && place != PEN) return false;
            Vec3 hit = box(at, size()).inflate(0.12).clip(a, b).orElse(null);
            return hit != null && ShipShape.get().clear(a, hit) > 0.97;
        }
    }

    private int kind, place = GONE, pile, who = -1, rest, waits, time, searched, kicked;
    private Vec3 at = Vec3.ZERO, speed = Vec3.ZERO;
    private float yaw, swell, work;
    private boolean lying;
    /** For tests: it does not come by itself. */
    public boolean calm;

    public Status status() {
        if (place == GONE) return Status.NONE;
        return new Status(kind, place, place == TANK ? null : at, yaw, swell, who, (int) Math.clamp(work, 0, 100));
    }

    private static AABB box(Vec3 at, double r) {
        return new AABB(at.x - r, at.y, at.z - r, at.x + r, at.y + Math.max(0.3, r * 1.8), at.z + r);
    }

    private static void all(ServerLevel level, ShipEntity ship, String text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, text);
    }

    private void sound(ServerLevel level, ShipEntity ship, SoundEvent sound, float volume) {
        FishingNet.sound(level, ship, BlockPos.containing(at), sound, volume);
    }

    // ---- with the fish ----

    /** The net was emptied into the pen, so many fish. */
    void land(ServerLevel level, ShipEntity ship, int n) {
        if (calm || ship.fish().calm || place != GONE || n < ENOUGH || !ship.trouble().isOn() || level.getRandom().nextFloat() >= OFTEN * ship.omen()) return;
        hide(level, ship, level.getRandom().nextInt(3));
    }

    /** Among the fish on the deck; without any, it lies there for all to see. */
    public void hide(ServerLevel level, ShipEntity ship, int kind) {
        this.kind = kind;
        who = -1;
        swell = work = 0;
        speed = Vec3.ZERO;
        rest = 20;
        waits = 500 + level.getRandom().nextInt(500);
        place = PEN;
        pile = 0;
        for (int i = 1; i < Cooler.PILES; i++) if (ship.cooler().status().box(i) > ship.cooler().status().box(pile)) pile = i;
        settle(ship);
    }

    /** For commands and tests. */
    public void place(int kind, Vec3 at) {
        this.kind = kind;
        this.at = at;
        place = LOOSE;
        speed = Vec3.ZERO;
        who = -1;
        swell = work = 0;
        rest = 20;
    }

    void renew() {
        place = GONE;
        who = -1;
    }

    /** It lies on top of the heap, and shows a little. */
    private void settle(ShipEntity ship) {
        ShipModel.P p = ShipModel.boxAt(pile);
        at = new Vec3(p.x() + 0.5 * Math.sin(kind * 2 + pile) + 0.04 * Math.sin(time * 0.4), ShipModel.DECK + 0.05 + 0.4 * ship.cooler().status().box(pile) / Cooler.ROOM, p.z() + 0.5 * Math.cos(kind * 2 + pile));
    }

    /** Somebody pushes n of the fish that are in that third of the pen on to the next, or down the hatch. */
    void pushed(ServerLevel level, ShipEntity ship, ServerPlayer player, int from, int n, int of) {
        if (place != PEN || pile != from) return;
        RandomSource random = level.getRandom();
        if (random.nextInt(18) == 0) {
            Catch.tell(player, "ISSO NÃO É PEIXE!");
            leap(level, ship, ship.riders().get(player.getId()).local);
        } else if (random.nextInt(of) < n) {
            if (from + 1 == Cooler.HEAD) ride(level, ship);
            else {
                pile++;
                settle(ship);
            }
        }
    }

    /** Down the hatch: from now on the conveyor carries it. */
    private void ride(ServerLevel level, ShipEntity ship) {
        place = BELT;
        who = -1;
        swell = 0;
        speed = Vec3.ZERO;
        ShipModel.P p = ShipModel.boxAt(Cooler.HEAD);
        at = new Vec3(p.x(), p.y() + 0.14, p.z() + 0.4);
        sound(level, ship, SoundEvents.SLIME_ATTACK, 0.8f);
    }

    /** Out of the fish and up, towards there. */
    private void leap(ServerLevel level, ShipEntity ship, Vec3 to) {
        Vec3 way = to.subtract(at).multiply(1, 0, 1);
        speed = (way.length() < 0.1 ? Vec3.ZERO : way.normalize().scale(0.1)).add(0, 0.34, 0);
        at = at.add(0, 0.25, 0);
        place = LOOSE;
        rest = 12;
        work = 0;
        who = -1;
        sound(level, ship, SoundEvents.PLAYER_SPLASH, 1);
    }

    /** Somebody puts their arm into the open tank. @return whether they felt anything but fish */
    boolean search(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (place != TANK) return false;
        FishingNet.sound(level, ship, ShipShape.CRATE, SoundEvents.SLIME_SQUISH, 1);
        if (++searched < 3) {
            return true;
        }
        at = new Vec3(1.2, ShipModel.LOWER + 1.3, 6.6);
        leap(level, ship, ship.riders().get(player.getId()).local);
        return true;
    }

    /** Somebody reaches for what is on the conveyor. */
    boolean snatch(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (place != BELT) return false;
        hold(level, ship, player);
        return true;
    }

    // ---- in the hands ----

    public boolean holds(int id) {
        return place == HELD && who == id;
    }

    /** A click on it. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider != null && (place == LOOSE || place == PEN) && rider.local.distanceTo(at) < Catch.REACH + 1) hold(level, ship, player);
    }

    private void hold(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (kind == PUFFER && swell > 0.4f) {
            return;
        }
        place = HELD;
        who = player.getId();
        rest = PATIENCE[kind];
        speed = Vec3.ZERO;
        sound(level, ship, SoundEvents.SLIME_SQUISH, 1);
        if (kind == EEL && isWet(ship, player)) shock(level, ship);
    }

    /** Whatever they click on: it flies there. */
    void toss(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (!holds(player.getId())) return;
        drop(level, ship, ship.pose().unrotate(player.getViewVector(1)).scale(0.46).add(0, 0.14, 0));
        rest = DAZED;
        kicked = time;
        sound(level, ship, SoundEvents.SNOWBALL_THROW, 1);
    }

    private void drop(ServerLevel level, ShipEntity ship, Vec3 way) {
        Rider rider = ship.riders().get(who);
        // Over the head of whoever had it, where there is room
        if (rider != null) at = rider.local.add(0, 1.25, 0);
        place = LOOSE;
        who = -1;
        work = 0;
        lying = false;
        speed = way;
    }

    // ---- blows ----

    /** @return whether that blow was for it */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null) return false;
        if (holds(player.getId())) {
            toss(level, ship, player);
            return true;
        }
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1));
        if (!status().isHit(eye, eye.add(look.scale(Catch.REACH)))) return false;
        if (place == PEN) {
            leap(level, ship, rider.local);
            return true;
        }
        if (time - kicked < 6) return true;
        kicked = time;
        // Full of air it is a ball
        Vec3 way = look.multiply(1, 0, 1);
        way = (way.length() < 0.01 ? new Vec3(0, 0, 1) : way.normalize()).scale(0.34 + 0.16 * swell);
        speed = way.add(0, 0.3 + 0.16 * swell, 0);
        lying = false;
        rest = DAZED;
        sound(level, ship, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1);
        if (kind == EEL && isWet(ship, player)) shock(level, ship);
        return true;
    }

    /** At the octopus on somebody's face, again and again while the button is down. Others get a much better hold of it. */
    public void pull(ShipEntity ship, ServerPlayer player) {
        if (place != FACE || ship.isDown(player.getId())) return;
        Rider mine = ship.riders().get(player.getId());
        if (mine == null || mine.local.add(0, 1.3, 0).distanceTo(at) > 3.5) return;
        ServerLevel level = (ServerLevel) ship.level();
        work += player.getId() == who ? 3 : 12;
        if (time % 3 == 0) sound(level, ship, SoundEvents.HONEY_BLOCK_SLIDE, 0.8f);
        if (work < 100) return;
        Vec3 way = player.getId() == who ? ship.pose().unrotate(player.getViewVector(1)) : mine.local.subtract(ship.riders().get(who).local);
        drop(level, ship, way.multiply(1, 0, 1).normalize().scale(0.16).add(0, 0.24, 0));
        rest = DAZED * 2;
        sound(level, ship, SoundEvents.SLIME_ATTACK, 1.5f);
    }

    // ---- what each of them does ----

    static boolean isWet(ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null) return false;
        Vec3 l = rider.local;
        return player.isInWaterOrRain() || ship.cooler().isDeep(l) || l.y < ShipModel.LOWER + 0.6 && ship.leaks().level() > 0.05f || ship.slick().spots().stream().anyMatch(s -> s.kind() == Slick.WATER && s.isUnder(l));
    }

    private boolean isNear(Vec3 l, double far) {
        return Math.abs(l.y - at.y) < 2.2 && l.subtract(at).horizontalDistance() < far && ShipShape.get().clear(at.add(0, 0.3, 0), l.add(0, 0.9, 0)) >= 1;
    }

    /** Full of air at one go: everybody around it goes flying. */
    private void burst(ServerLevel level, ShipEntity ship) {
        swell = 1;
        waits = FULL;
        sound(level, ship, SoundEvents.PUFFER_FISH_BLOW_UP, 2);
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !ship.riders().containsKey(id) || ship.isDown(id) || ship.isCaught(id)) continue;
            Vec3 l = ship.riders().get(id).local, way = l.subtract(at).multiply(1, 0, 1);
            if (!isNear(l, SHOVES)) continue;
            double d = way.length();
            if (d < 0.05) way = ship.pose().unrotate(player.getViewVector(1)).multiply(-1, 0, -1);
            if (way.length() < 0.01) way = new Vec3(0, 0, 1);
            Catch.tell(player, "O BAIACU INCHOU!");
            if (d < 1.7) ship.topple(level, player, way);
            else {
                player.setDeltaMovement(ship.pose().rotate(way.normalize().scale(0.7)).add(0, 0.25, 0));
                player.syncVelocity = true;
            }
        }
    }

    /** Everybody around who is wet. */
    private void shock(ServerLevel level, ShipEntity ship) {
        swell = 0;
        waits = 90 + level.getRandom().nextInt(60);
        sound(level, ship, ShipSounds.ZAP.get(), 1.5f);
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || !isWet(ship, player) || id != who && !isNear(ship.riders().get(id).local, SHOCKS)) continue;
            // It hurts, but nobody dies of it
            if (player.getHealth() > 3) player.hurtServer(level, level.damageSources().generic(), 2);
            Vec3 way = ship.riders().get(id).local.subtract(at).multiply(1, 0, 1);
            ship.knock(level, player, way.length() < 0.05 ? new Vec3(0, 0, 1) : way);
            Catch.tell(player, "CHOQUE!");
        }
    }

    private void cling(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        place = FACE;
        who = player.getId();
        work = 0;
        waits = CLINGS;
        sound(level, ship, SoundEvents.SLIME_ATTACK, 1.5f);
        for (int id : ship.riders().keySet()) if (id != who && level.getEntity(id) instanceof ServerPlayer mate) Catch.tell(mate, "O POLVO GRUDOU NA CARA DE " + player.getName().getString().toUpperCase(java.util.Locale.ROOT) + "!");
    }

    private @Nullable ServerPlayer nearest(ServerLevel level, ShipEntity ship, double far) {
        ServerPlayer best = null;
        for (int id : ship.riders().keySet()) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || ship.isDown(id) || ship.isCaught(id)) continue;
            Vec3 l = ship.riders().get(id).local;
            if (isNear(l, far) && (best == null || l.distanceTo(at) < ship.riders().get(best.getId()).local.distanceTo(at))) best = player;
        }
        return best;
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        if (place == GONE) return;
        if (rest > 0) rest--;
        if (waits > 0) waits--;
        switch (place) {
            case PEN -> hidden(level, ship);
            case LOOSE -> loose(level, ship);
            case HELD, FACE -> carried(level, ship);
            case BELT -> {
                if (!ship.machinery().powered()) return;
                at = at.add(0, 0, 0.05);
                if (at.z < ShipModel.BELT_END) return;
                place = TANK;
                searched = 0;
                waits = 200;
            }
            default -> spoil(level, ship);
        }
    }

    private void hidden(ServerLevel level, ShipEntity ship) {
        settle(ship);
        ServerPlayer near = nearest(level, ship, 5);
        boolean waded = near != null && Cooler.under(ship.riders().get(near.getId()).local) == pile;
        if (time % 60 == 0) sound(level, ship, SoundEvents.COD_FLOP, 0.6f);
        if (ship.cooler().status().box(pile) == 0 || near != null && waits == 0 || waded && rest == 0 && level.getRandom().nextInt(100) == 0) leap(level, ship, near == null ? at : ship.riders().get(near.getId()).local);
    }

    private void loose(ServerLevel level, ShipEntity ship) {
        fly(level, ship);
        if (place != LOOSE) return;
        RandomSource random = level.getRandom();
        ServerPlayer near = nearest(level, ship, 9);
        Vec3 way = near == null ? Vec3.ZERO : ship.riders().get(near.getId()).local.subtract(at).multiply(1, 0, 1);
        double d = way.length();
        if (d > 0.01) way = way.normalize();
        switch (kind) {
            case PUFFER -> {
                if (swell >= 1 && waits > 0) {
                    // People can walk it along the deck
                    if (near != null && d < status().size() + 0.35) speed = speed.add(way.scale(-0.07));
                    return;
                }
                boolean scared = near != null && d < 2.6 && rest == 0;
                swell = Math.clamp(swell + (scared ? 0.018f : -0.02f), 0, 1);
                if (scared && time % 8 == 0) sound(level, ship, SoundEvents.PUFFER_FISH_BLOW_OUT, 0.5f + swell);
                if (scared && swell >= 1) burst(level, ship);
                else if (!scared && lying && rest == 0 && random.nextInt(50) == 0) hop(random.nextDouble() * 2 * Math.PI, 0.07, 0.2);
            }
            case EEL -> {
                if (lying && rest == 0) {
                    if (time % 45 == 0) yaw = d > 0.01 && random.nextInt(3) > 0 ? (float) Math.toDegrees(Math.atan2(way.x, way.z)) : random.nextInt(360);
                    double a = Math.toRadians(yaw + 25 * Math.sin(time * 0.3));
                    speed = speed.add(Math.sin(a) * 0.022, 0, Math.cos(a) * 0.022);
                }
                // It brings its own puddle
                if (lying && time % 40 == 0) ship.slick().spill(at, 0.9, Slick.WATER);
                charge(level, ship, near != null);
            }
            default -> {
                if (rest > 0 || near == null) return;
                Vec3 head = ship.riders().get(near.getId()).local.add(0, 1.4, 0);
                if (d < 0.8 && Math.abs(at.y - head.y) < 0.9) cling(level, ship, near);
                else if (lying && time % 22 == 0) {
                    yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
                    double far = d < 3 ? d / 13 : 0.13;
                    speed = way.scale(far).add(0, d < 3 ? 0.36 : 0.2, 0);
                    sound(level, ship, SoundEvents.SLIME_SQUISH, 1);
                }
            }
        }
    }

    /** Shortly before the shock one can see and hear it coming. */
    private void charge(ServerLevel level, ShipEntity ship, boolean near) {
        if (waits > 25 || !near && swell == 0) return;
        swell = Math.min(1, swell + 0.04f);
        if (swell >= 1) shock(level, ship);
    }

    private void hop(double a, double far, double up) {
        yaw = (float) Math.toDegrees(a);
        speed = new Vec3(Math.sin(a) * far, up, Math.cos(a) * far);
    }

    private void carried(ServerLevel level, ShipEntity ship) {
        Rider rider = ship.riders().get(who);
        if (rider == null || !(level.getEntity(who) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || ship.isDown(who) && place == HELD) {
            // Whoever goes overboard with it has done their duty
            if (rider == null && level.getEntity(who) instanceof ServerPlayer p && p.isInWater()) sea(level, ship);
            else drop(level, ship, new Vec3(0, 0.2, 0));
            return;
        }
        at = rider.local.add(0, place == FACE ? 1.45 : 1.05, 0);
        if (place == FACE) {
            work = Math.max(0, work - 0.25f);
            if (waits > 0) return;
            drop(level, ship, new Vec3(0, 0.2, 0));
            rest = 200;
            return;
        }
        if (kind == PUFFER) swell = Math.min(0.4f, swell + 0.4f / PATIENCE[PUFFER]);
        if (kind == EEL) charge(level, ship, true);
        if (rest > 0 || place != HELD) return;
        if (kind == OCTOPUS) {
            cling(level, ship, player);
            return;
        }
        drop(level, ship, new Vec3(0, 0.22, 0));
        if (kind == PUFFER) burst(level, ship);
        else Catch.tell(player, "A enguia escorregou da sua mão!");
    }

    /** It flies, falls, slides and bumps into things; full of air it bounces. */
    private void fly(ServerLevel level, ShipEntity ship) {
        ShipShape shape = ShipShape.get();
        double r = status().size();
        if (lying) speed = speed.add(ship.tilt(1).slide().scale(kind == PUFFER ? 0.3 + 0.5 * swell : 0.25));
        speed = new Vec3(speed.x, Math.max(-0.6, speed.y - 0.04 + 0.014 * swell), speed.z);
        double x = free(shape, at, new Vec3(speed.x, 0, 0), r) ? speed.x : 0, z = free(shape, at.add(x, 0, 0), new Vec3(0, 0, speed.z), r) ? speed.z : 0;
        // On its way up it goes on pushing: a rail does not send it back, a wall does
        double back = speed.y > 0.03 && time - kicked < 20 ? -1 : 0.3 + 0.4 * swell;
        at = at.add(x, 0, z);
        Vec3 from = at.add(0, 0.15, 0), to = at.add(0, speed.y, 0);
        double down = speed.y > 0 ? shape.clear(at.add(0, 0.3, 0), to.add(0, 0.35, 0)) < 1 ? -1 : 1 : shape.clear(from, to);
        double up = speed.y;
        if (down < 0) up = 0;   // a ceiling
        lying = speed.y <= 0 && down < 1;
        if (lying) {
            at = from.lerp(to, down);
            up = kind == PUFFER && swell > 0.5 && speed.y < -0.14 ? -0.55 * speed.y : 0;
        } else at = at.add(0, up, 0);
        double slows = lying ? kind == PUFFER ? 0.6 + 0.32 * swell : 0.6 : 0.99;
        // Not under the fish in the pen, but on them
        int heap = Cooler.under(at);
        double top = heap < 0 ? 0 : ShipModel.DECK + 0.4 * ship.cooler().status().box(heap) / Cooler.ROOM;
        if (speed.y <= 0 && at.y > ShipModel.DECK - 0.3 && at.y < top) {
            at = new Vec3(at.x, top, at.z);
            lying = true;
            up = 0;
        }
        speed = new Vec3((x == speed.x ? speed.x : -speed.x * back) * slows, up, (z == speed.z ? speed.z : -speed.z * back) * slows);
        if (!lying) yaw += 7;
        if (Doors.isHatchOpen(ship.doors().bits()) && Doors.isInShaft(at)) ride(level, ship);
        else if (at.y < ShipModel.DRAFT - 0.2 && !ShipShape.isInside(at)) sea(level, ship);
    }

    static boolean free(ShipShape shape, Vec3 at, Vec3 way, double r) {
        Vec3 to = at.add(way), up = new Vec3(0, 0.1, 0);
        return shape.clear(at.add(0, 0.15, 0), to.add(0, 0.15, 0)) >= 1 && (!shape.overlaps(box(to.add(up), r)) || shape.overlaps(box(at.add(up), r)));
    }

    private void sea(ServerLevel level, ShipEntity ship) {
        sound(level, ship, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1);
        place = GONE;
        who = -1;
        all(level, ship, kind == PUFFER ? "O baiacu voltou para o mar!" : kind == EEL ? "A enguia voltou para o mar!" : "O polvo voltou para o mar!");
    }

    private void spoil(ServerLevel level, ShipEntity ship) {
        if (ship.crew() == 0 || ship.cargo() == 0 || ship.contract().isDocked()) return;
        if (time % ROTS == 0) ship.stow(-1 - level.getRandom().nextInt(2));
        if (waits > 0) return;
        waits = 400;
        FishingNet.sound(level, ship, ShipShape.CRATE, SoundEvents.SLIME_SQUISH, 1.5f);
    }

    void save(ValueOutput out) {
        out.putInt("intruso", place == HELD || place == FACE ? LOOSE : place);
        out.putInt("intrusoKind", kind);
        out.putInt("intrusoPile", pile);
        out.putDouble("intrusoX", at.x);
        out.putDouble("intrusoY", at.y);
        out.putDouble("intrusoZ", at.z);
    }

    void load(ValueInput in) {
        place = Math.clamp(in.getIntOr("intruso", GONE), GONE, TANK);
        kind = Math.clamp(in.getIntOr("intrusoKind", 0), 0, 2);
        pile = Math.clamp(in.getIntOr("intrusoPile", 0), 0, Cooler.PILES - 1);
        at = new Vec3(in.getDoubleOr("intrusoX", 0), in.getDoubleOr("intrusoY", ShipModel.DECK), in.getDoubleOr("intrusoZ", 0));
        who = -1;
        waits = 400;
    }
}
