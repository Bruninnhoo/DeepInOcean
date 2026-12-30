package dev.brunodev.ships;

import java.util.List;
import java.util.Map;
import dev.brunodev.ships.world.EternalNight;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * An old figurehead that the net sometimes brings up at night. In the dark it walks, but only while nobody looks: up to whoever is on the deck, whom it
 * throws down, or to the tank, to eat. Blows push it, over the side if need be; whoever still has it at the pier can sell it.
 * It lives in ship space, on the server; clients get a {@link Status}.
 */
public final class Carranca {
    /** What a click on it names. */
    public static final BlockPos IT = new BlockPos(0, -105, 0);
    public static final int PRICE = 80;
    /** How much more the net catches at night. */
    public static final float PLENTY = 1.6f;
    private static final SoundEvent SCRAPE = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.wood.step"));
    private static final SoundEvent THUD = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.wood.hit"));
    private static final SoundEvent LAUGH = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.witch.ambient"));
    /** Where the net puts it, and where it stands to eat out of the pen, or down the hatch. */
    private static final Vec3 LANDS = new Vec3(-4.5, ShipModel.DECK, 2.4), PEN = new Vec3(-3.3, ShipModel.DECK, 0.4), HATCH = new Vec3(2.3, ShipModel.DECK, -2.7);
    /** Blocks per tick: a little slower than someone who walks. */
    private static final double SPEED = 0.17, SHOVE = 0.9;
    private static final double REACH = 1.4, SIGHT = 28;
    /** Of the angle between where someone looks and where it is. */
    private static final double CORNER = 0.6;
    /** Ticks after it got somebody, after a blow, and between two fish. */
    private static final int SATED = 70, DAZED = 12, CHEWS = 50;
    /** Line out with which the net is under water, for good. */
    private static final float DEEP = 8;

    /** at: its foot; null when there is none. awake: it is dark. inNet: something in the net moves. */
    public record Status(@Nullable Vec3 at, float yaw, boolean awake, boolean inNet) {
        public static final Status NONE = new Status(null, 0, false, false);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte((at != null ? 1 : 0) | (awake ? 2 : 0) | (inNet ? 4 : 0));
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(yaw);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int bits = buf.readByte();
            boolean there = (bits & 1) != 0;
            return new Status(there ? Slick.readVec(buf) : null, there ? buf.readFloat() : 0, (bits & 2) != 0, (bits & 4) != 0);
        }
    }

    private @Nullable Vec3 at;
    private float yaw;
    private boolean inNet, surfaced, dark;
    private int rest, time;
    private @Nullable Vec3 step;
    /** For tests: it does not come by itself. */
    public boolean calm;
    /** For tests: whatever the sky says. */
    public @Nullable Boolean night;

    public Status status() {
        return at == null && !inNet ? Status.NONE : new Status(at, yaw, dark, inNet);
    }

    /** Is there one aboard, or on its way? */
    boolean isOut() {
        return at != null || inNet;
    }

    boolean isNight(ServerLevel level) {
        return night != null ? night : EternalNight.reigns(level) || level.isDarkOutside();
    }

    /** Something gets into the net. */
    public void bite() {
        if (at != null) return;
        inNet = true;
        surfaced = false;
    }

    public void place(@Nullable Vec3 at) {
        this.at = at;
        step = null;
        inNet = false;
        rest = 40;
    }

    void renew() {
        at = null;
        inNet = false;
    }

    /** The net opens over the deck. */
    void land(ServerLevel level, ShipEntity ship) {
        if (!inNet) return;
        place(LANDS);
        yaw = 90;
        FishingNet.sound(level, ship, BlockPos.containing(LANDS), SoundEvents.ANVIL_LAND, 0.7f);
    }

    private static void tellAll(ServerLevel level, ShipEntity ship, String text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, text);
    }

    void tick(ServerLevel level, ShipEntity ship, FishingNet net) {
        time++;
        dark = isNight(level);
        if (at == null) {
            inNet(level, ship, net);
            return;
        }
        if (rest > 0) rest--;
        if (!dark || rest > 0 || ship.crew() == 0 || isSeen(level, ship)) return;
        walk(level, ship);
    }

    private void inNet(ServerLevel level, ShipEntity ship, FishingNet net) {
        if (!inNet) {
            // More than every other night of fishing
            if (!calm && !ship.trouble().isPeaceful() && dark && ship.crew() > 0 && !ship.haunting().isActive() && net.line > DEEP && net.fish >= 1 && level.getRandom().nextFloat() < ship.omen() / 2400) bite();
            return;
        }
        if (time % 50 == 0) FishingNet.sound(level, ship, BlockPos.containing(FishingNet.position(net.line)), THUD, 1.5f);
        if (net.line <= 0 && !surfaced) {
            surfaced = true;
        } else if (surfaced && net.line > DEEP) {
            inNet = false;
            net.fish = 0;
        }
    }

    // ---- being watched ----

    /** Does anybody on their feet have it before their eyes? */
    private boolean isSeen(ServerLevel level, ShipEntity ship) {
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || ship.isDown(player.getId()) || player.hasEffect(MobEffects.BLINDNESS)) continue;
            Vec3 eye = ship.pose().toLocal(player.getEyePosition()), look = ship.pose().unrotate(player.getViewVector(1));
            for (double h : new double[] {1.6, 0.8}) {
                Vec3 to = at.add(0, h, 0), way = to.subtract(eye);
                double d = way.length();
                if (d > SIGHT || d > 0.5 && way.dot(look) / d < CORNER) continue;
                if (ShipShape.get().clear(eye, to) >= 1) return true;
            }
        }
        return false;
    }

    // ---- walking ----

    private static boolean isVictim(ServerLevel level, ShipEntity ship, int id, Vec3 l) {
        return level.getEntity(id) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() && !ship.isDown(id) && !ship.isCaught(id)
            && Math.abs(l.y - ShipModel.DECK) < 1.3 && Floor.DECK.has(l);
    }

    private void walk(ServerLevel level, ShipEntity ship) {
        List<Vec3> goals = new java.util.ArrayList<>();
        for (Map.Entry<Integer, Rider> e : List.copyOf(ship.riders().entrySet())) {
            Vec3 l = e.getValue().local;
            if (!isVictim(level, ship, e.getKey(), l)) continue;
            Vec3 way = l.subtract(at).multiply(1, 0, 1);
            if (way.length() < REACH && ShipShape.get().clear(at.add(0, 1.2, 0), l.add(0, 1.2, 0)) >= 1) {
                strike(level, ship, (ServerPlayer) level.getEntity(e.getKey()), way.length() < 0.05 ? new Vec3(0, 0, 1) : way);
                return;
            }
            goals.add(l);
        }
        if (goals.isEmpty()) {
            boolean pen = ship.cooler().status().onDeck() > 0;
            Vec3 meal = pen ? PEN : HATCH;
            if (at.distanceTo(meal) < 1) {
                eat(level, ship, pen);
                return;
            }
            goals.add(meal);
        }
        if (step == null || time % 10 == 0 || at.distanceTo(step) < 0.02) step = Floor.DECK.next(at, Floor.near(goals));
        if (step == null) return;
        Vec3 way = step.subtract(at);
        if (way.length() > SPEED) way = way.normalize().scale(SPEED);
        if (way.horizontalDistance() > 0.01) yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
        at = at.add(way);
        if (time % 7 == 0) FishingNet.sound(level, ship, BlockPos.containing(at), SCRAPE, 0.9f);
    }

    private void strike(ServerLevel level, ShipEntity ship, ServerPlayer player, Vec3 way) {
        yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
        rest = SATED;
        FishingNet.sound(level, ship, BlockPos.containing(at), LAUGH, 1.5f);
        ship.hurl(level, player, way);
        player.hurtServer(level, level.damageSources().generic(), 4);
        tellAll(level, ship, "A CARRANCA PEGOU " + player.getName().getString().toUpperCase(java.util.Locale.ROOT) + "!");
    }

    /** With nobody out there it eats the catch: from the pen, and when that is empty it opens the hatch and reaches down to the conveyor. */
    private void eat(ServerLevel level, ShipEntity ship, boolean pen) {
        yaw = -90;
        if (time % CHEWS != 0) return;
        if (!pen && !Doors.isHatchOpen(ship.doors().bits())) {
            ship.doors().setHatch(level, ship, true);
            return;
        }
        if (pen ? !ship.cooler().steal(level.getRandom()) : !ship.cooler().fishOut()) return;
        FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.GENERIC_EAT.value(), 1.5f);
    }

    // ---- getting rid of it ----

    /** Does this way through the ship, from a to b, meet it? */
    public static boolean isHit(@Nullable Vec3 it, Vec3 a, Vec3 b) {
        if (it == null) return false;
        Vec3 hit = new AABB(it, it.add(0, 1.85, 0)).inflate(0.36, 0, 0.36).clip(a, b).orElse(null);
        return hit != null && ShipShape.get().clear(a, hit) > 0.97;
    }

    /** @return whether that blow was for it */
    boolean struck(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || at == null) return false;
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1));
        if (!isHit(at, eye, eye.add(look.scale(Catch.REACH)))) return false;
        if (rest > SATED - 1) return true;
        FishingNet.sound(level, ship, BlockPos.containing(at), THUD, 1.5f);
        rest = Math.max(rest, DAZED);
        step = null;
        Vec3 way = look.multiply(1, 0, 1);
        if (way.length() < 0.01) return true;
        way = way.normalize().scale(SHOVE / 6);
        ShipShape shape = ShipShape.get();
        for (int i = 0; i < 6; i++) {
            for (Vec3 part : new Vec3[] {new Vec3(way.x, 0, 0), new Vec3(0, 0, way.z)}) if (!shape.overlapsBut(Floor.DECK.body(at.add(part)), Cooler.PEN)) at = at.add(part);
        }
        if (Math.abs(at.x) < ShipModel.halfWidth(at.z, ShipModel.DECK)) return true;
        Vec3 w = ship.pose().toWorld(at);
        level.playSound(null, w.x, w.y, w.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, net.minecraft.sounds.SoundSource.NEUTRAL, 1.5f, 0.8f);
        at = null;
        tellAll(level, ship, "A carranca voltou para o mar!");
        return true;
    }

    /** A click on it: at the pier somebody pays for it. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || at == null || rider.local.distanceTo(at) > Catch.REACH + 1) return;
        if (!ship.contract().isDocked()) {
            Catch.tell(player, "Pesada demais para carregar");
            return;
        }
        at = null;
        ship.contract().setMoney(ship.contract().money() + PRICE);
        level.playSound(null, player, SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        tellAll(level, ship, "CARRANCA VENDIDA! +$" + PRICE);
    }

    void save(ValueOutput out) {
        out.putBoolean("carrancaInNet", inNet);
        out.putBoolean("carranca", at != null);
        if (at == null) return;
        out.putDouble("carrancaX", at.x);
        out.putDouble("carrancaZ", at.z);
        out.putFloat("carrancaYaw", yaw);
    }

    void load(ValueInput in) {
        at = null;
        if (in.getBooleanOr("carranca", false)) {
            place(new Vec3(in.getDoubleOr("carrancaX", LANDS.x), ShipModel.DECK, in.getDoubleOr("carrancaZ", LANDS.z)));
            yaw = in.getFloatOr("carrancaYaw", 0);
        }
        inNet = in.getBooleanOr("carrancaInNet", false);
    }
}
