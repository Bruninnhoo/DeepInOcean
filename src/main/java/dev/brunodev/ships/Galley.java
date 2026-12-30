package dev.brunodev.ships;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The pan on the stove, which slides with the waves unless someone holds it, and what its contents do to people.
 * Runs on the server; clients get a {@link Status}.
 */
public final class Galley {
    public static final int CAPACITY = 4;
    /** Cooked, and burnt. */
    public static final int DONE = 100, BURNT = 200;
    /** Half a minute until it is done, and as long again until it is ruined. */
    private static final float HEAT = 1 / 6f;
    /** Middle of the flame, and how far from it the pan still gets hot. */
    private static final double FLAME_X = -3.75, FLAME_Z = -14.9, HOT = 0.4;
    /** How far the pan gets: wall, rim at the front, and both ends of the counter. */
    private static final double WALL = -3.87, RIM = -3.62, AFT = -15.4, FORE = -12.85;
    /** Sine of the slope at which the rim does not stop it anymore: 9 degrees. */
    private static final double OVER = 0.156;

    /** pan: where it stands, or lies. cook: see {@link #DONE}. */
    public record Status(Vec3 pan, int fish, int cook, boolean fallen) {
        static final Status EMPTY = new Status(new Vec3(FLAME_X, ShipModel.STOVE_TOP, FLAME_Z), 0, 0, false);

        void write(RegistryFriendlyByteBuf buf) {
            Slick.writeVec(buf, pan);
            buf.writeByte(fish);
            buf.writeVarInt(cook);
            buf.writeBoolean(fallen);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(Slick.readVec(buf), buf.readByte(), buf.readVarInt(), buf.readBoolean());
        }
    }

    private double x = FLAME_X, z = FLAME_Z, vx, vz;
    private int fish;
    private float cook;
    private boolean fallen;
    private int time;
    /** Who is sick, and ticks until it comes up again. */
    private final Map<Integer, Integer> sick = new HashMap<>();
    /** For tests: fish stay in the pan, and nobody gets sick from looking at others. */
    public boolean calm;

    public Status status() {
        return new Status(fallen ? new Vec3(-2.9, ShipModel.DECK + 0.24, z) : new Vec3(x, ShipModel.STOVE_TOP - (z > -14.45 ? 0.05 : 0), z), fish, (int) cook, fallen);
    }

    /** For tests. */
    public void setCook(float cook) {
        this.cook = cook;
    }

    /** A new click on the stove. To hold the pan the button stays down, see {@link Machinery#isHeld}. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        BlockPos stove = ShipShape.get().part("stove");
        ItemStack hand = player.getMainHandItem();
        if (fallen) {
            fallen = false;
            x = FLAME_X;
            z = FLAME_Z;
            vx = vz = 0;
            FishingNet.sound(level, ship, stove, SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6f);
        } else if (fish > 0 && cook >= DONE) {
            ItemStack plate = new ItemStack(cook >= BURNT ? ShipsMod.BURNT_STEW.get() : ShipsMod.STEW.get());
            if (--fish == 0) cook = 0;
            if (!player.getInventory().add(plate)) Catch.spawn(level, ship, plate, ship.riders().get(player.getId()).local.add(0, 1, 0), Vec3.ZERO, 0);
            FishingNet.sound(level, ship, stove, SoundEvents.ITEM_PICKUP, 0.5f);
        } else if (hand.is(ItemTags.FISHES) && fish < CAPACITY) {
            ItemStack one = hand.copyWithCount(1);
            hand.consume(1, player);
            if (!calm && Catch.isLively(one) && level.getRandom().nextFloat() < 0.35f) {
                Catch.spawn(level, ship, one, new Vec3(-3, ShipModel.STOVE_TOP + 0.5, z), new Vec3(0.12, 0.25, 0), 20);
                FishingNet.sound(level, ship, stove, SoundEvents.COD_FLOP, 1);
                Catch.tell(player, "O peixe pulou da panela! Ainda está vivo...");
                return;
            }
            cook = cook * fish / ++fish;   // cold fish in a hot pan
            FishingNet.sound(level, ship, stove, SoundEvents.LAVA_EXTINGUISH, 0.3f);
        }
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        stomachs(level, ship);
        if (fallen || fish == 0) return;   // an empty pan hangs on its hook
        move(level, ship);
        if (fallen || Math.abs(z - FLAME_Z) > HOT) return;
        float was = cook;
        cook = Math.min(BURNT + 50, cook + HEAT);
        BlockPos stove = ShipShape.get().part("stove");
        if (time % 40 == 0) FishingNet.sound(level, ship, stove, SoundEvents.CAMPFIRE_CRACKLE, 0.8f);
        // Nobody came
        if (cook >= BURNT + 50 && time % 20 == 0 && ship.fogo().pan(level, ship, new Vec3(-2.9, ShipModel.DECK, z))) {
            fish = 0;
            cook = 0;
            return;
        }
        if (was < DONE && cook >= DONE) FishingNet.sound(level, ship, stove, SoundEvents.NOTE_BLOCK_BELL.value(), 1);
        if (was < BURNT && cook >= BURNT) FishingNet.sound(level, ship, stove, SoundEvents.FIRE_EXTINGUISH, 1);
        if (cook > DONE * 1.4 && time % (cook >= BURNT ? 5 : 15) == 0) Machinery.particles(level, ship, new Vec3(x, ShipModel.STOVE_TOP + 0.6, z), false);
    }

    private void move(ServerLevel level, ShipEntity ship) {
        if (ship.machinery().isHeld(ShipShape.get().part("stove"))) {
            vx = vz = 0;
            x += Math.clamp(FLAME_X - x, -0.04, 0.04);
            z += Math.clamp(FLAME_Z - z, -0.04, 0.04);
            return;
        }
        Vec3 down = ship.tilt(1).down();
        // On the level it stays where it is; from one degree on, all that grease lets go
        if (down.horizontalDistance() < 0.0175 && Math.hypot(vx, vz) < 0.004) return;
        vx = (vx + down.x * 0.09) * 0.93;
        vz = (vz + down.z * 0.09) * 0.93;
        x = Math.max(WALL, x + vx);
        z += vz;
        if (z < AFT || z > FORE) {
            if (Math.abs(vz) > 0.03) FishingNet.sound(level, ship, ShipShape.get().part("stove"), SoundEvents.IRON_TRAPDOOR_CLOSE, 0.4f);
            z = Math.clamp(z, AFT, FORE);
            vz *= -0.3;
        }
        if (x <= RIM) return;
        x = RIM;
        vx = 0;
        if (down.x > OVER) fall(level, ship);
    }

    /** There goes dinner. */
    public void fall(ServerLevel level, ShipEntity ship) {
        fallen = true;
        fish = 0;
        cook = 0;
        ship.slick().spill(new Vec3(-2.7, ShipModel.DECK, z), 1.6, Slick.SLIME);
        FishingNet.sound(level, ship, ShipShape.get().part("stove"), SoundEvents.ANVIL_LAND, 0.7f);
    }

    // ---- stomachs ----

    private void stomachs(ServerLevel level, ShipEntity ship) {
        sick.keySet().removeIf(id -> !ship.riders().containsKey(id) || !(level.getEntity(id) instanceof ServerPlayer p) || !p.hasEffect(MobEffects.NAUSEA));
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.hasEffect(MobEffects.NAUSEA)) continue;
            int left = sick.getOrDefault(id, 60 + level.getRandom().nextInt(60)) - 1;
            sick.put(id, left > 0 ? left : 100 + level.getRandom().nextInt(80));
            if (left <= 0) vomit(level, ship, player);
        }
    }

    /** Up it comes, over whoever is in front. */
    public void vomit(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Vec3 at = ship.riders().get(player.getId()).local, mouth = at.add(0, player.getEyeHeight() - 0.15, 0);
        Vec3 look = ship.pose().unrotate(player.getViewVector(1)), way = look.multiply(1, 0, 1);
        way = way.length() < 0.05 ? new Vec3(0, 0, 1) : way.normalize();
        FishingNet.sound(level, ship, BlockPos.containing(mouth), SoundEvents.PLAYER_BURP, 1.5f);
        FishingNet.sound(level, ship, BlockPos.containing(mouth), SoundEvents.LLAMA_SPIT, 1);
        Vec3 w = ship.pose().toWorld(mouth.add(way.scale(0.3))), out = ship.pose().rotate(way);
        for (int i = 0; i < 16; i++) {
            double spread = level.getRandom().nextGaussian() * 0.12;
            level.sendParticles(ParticleTypes.SNEEZE, w.x, w.y, w.z, 0, out.x + spread, look.y * 0.5 + 0.05 + spread / 2, out.z - spread, 0.35);
        }
        ServerPlayer victim = null;
        double near = 2.4;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (id == player.getId() || !(level.getEntity(id) instanceof ServerPlayer other)) continue;
            Vec3 l = ship.riders().get(id).local, to = l.subtract(at).multiply(1, 0, 1);
            double along = to.dot(way);
            if (along < 0 || along > near || Math.abs(l.y - at.y) > 1.2 || to.subtract(way.scale(along)).length() > 0.7 || ShipShape.get().clear(mouth, l.add(0, 1.2, 0)) < 1) continue;
            near = along;
            victim = other;
        }
        Vec3 far = at.add(0, 0.4, 0).add(way.scale(1.3));
        double free = ShipShape.get().clear(at.add(0, 0.4, 0), far);
        ship.slick().spill(at.add(way.scale(1.3 * Math.max(0, free - 0.15))), 1, Slick.VOMIT);
        if (victim == null) {
            Catch.tell(player, "Você passou mal!");
            return;
        }
        Catch.tell(player, "Foi mal...");
        victim.sendOverlayMessage(Component.empty().append(player.getDisplayName()).append(" vomitou em você!"));
        victim.setDeltaMovement(out.scale(0.3).add(0, 0.15, 0));
        victim.syncVelocity = true;
        // It is catching
        if (!calm && !victim.hasEffect(MobEffects.NAUSEA) && level.getRandom().nextFloat() < 0.35f) victim.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 240));
    }

    void save(ValueOutput out) {
        out.putInt("panFish", fish);
        out.putFloat("panCook", cook);
    }

    void load(ValueInput in) {
        fish = Math.clamp(in.getIntOr("panFish", 0), 0, CAPACITY);
        cook = in.getFloatOr("panCook", 0);
    }
}
