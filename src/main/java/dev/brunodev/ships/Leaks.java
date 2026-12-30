package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Pipes that burst and flood the lowest rooms, and the heavy plate that closes them: two carry it there, one holds it, another hammers.
 * Runs on the server; clients get a {@link Status}.
 */
public final class Leaks {
    /** What a click on the plate names, which is no fixed part of the ship. */
    public static final BlockPos PLATE = new BlockPos(0, -100, 0);
    /** Up to the neck: nobody drowns standing. Engines give up earlier. */
    public static final float FULL = 1.6f, ENGINES_WET = 1.1f;
    /** Blocks per tick: a leak fills everything in three minutes and a half, one person at the pump is faster than that. */
    private static final float INFLOW = 0.0004f, PUMP = 0.0009f, DRAIN = 0.00015f;
    /** Ticks that nobody holds the plate against the leak. */
    private static final int SLIP = 40;
    private static final int WORK = 100;
    /** Where a fresh plate lies when someone pulls it off the stack. */
    private static final Vec3 STOCK = new Vec3(1.5, ShipModel.DECK, -21.9);

    /** What clients know. level: height of the water over the lowest floor. open and patched: a bit per leak. fitted: the leak with the plate against it, or -1. work: 0 to 100. */
    public record Status(float level, int open, int patched, int fitted, int work, @Nullable Burden plate) {
        public static final Status DRY = new Status(0, 0, 0, -1, 0, null);

        public boolean isOpen(int leak) {
            return (open >> leak & 1) != 0;
        }

        public boolean spouts(int leak) {
            return isOpen(leak) && fitted != leak;
        }

        public boolean carries(int id) {
            return plate != null && plate.isHeldBy(id);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeFloat(level);
            buf.writeByte(open);
            buf.writeByte(patched);
            buf.writeByte(fitted);
            buf.writeByte(work);
            Burden.write(buf, plate);
        }

        public static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(buf.readFloat(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), Burden.read(buf));
        }
    }

    private float level;
    private int open;
    private int patched;
    private int fitted = -1;
    private float work;
    private int loose;
    private final Carrying hands = new Carrying(0.06, SoundEvents.IRON_TRAPDOOR_OPEN, SoundEvents.ANVIL_LAND);
    private int time;
    /** How long the engines have been under water. */
    private int wet;
    /** For tests: nothing bursts by itself. */
    public boolean calm;

    public Status status() {
        return new Status(level, open, patched, fitted, (int) work, hands.now);
    }

    public boolean any() {
        return open != 0;
    }

    /** Part of the speed that is left to a ship with all that water in it. */
    double lightness() {
        return 1 - 0.35 * level / FULL;
    }

    public float level() {
        return level;
    }

    /** For tests. */
    public void setLevel(float level) {
        this.level = level;
    }

    public boolean carries(int id) {
        return hands.carries(id);
    }

    /** Number of the leak that this part is; -1: another part. */
    public static int leak(@Nullable String part) {
        return part != null && part.startsWith("leak") ? part.charAt(4) - '0' : -1;
    }

    public static Vec3 at(int leak) {
        ShipModel.P p = ShipModel.LEAKS.get(leak).at();
        return new Vec3(p.x(), p.y(), p.z());
    }

    /** The way the water shoots. */
    public static Vec3 out(int leak) {
        ShipModel.P p = ShipModel.LEAKS.get(leak).out();
        return new Vec3(p.x(), p.y(), p.z());
    }

    private static BlockPos part(int leak) {
        return ShipShape.get().part("leak" + leak);
    }

    public void burst(ServerLevel level, ShipEntity ship, int leak) {
        if ((open >> leak & 1) != 0) return;
        open |= 1 << leak;
        patched &= ~(1 << leak);
        FishingNet.sound(level, ship, part(leak), SoundEvents.IRON_GOLEM_DAMAGE, 1.5f);
        FishingNet.sound(level, ship, part(leak), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1);
        blast(level, ship, leak);
    }

    /** Bursts some pipe that still holds. */
    void burstAny(ServerLevel level, ShipEntity ship) {
        int n = ShipModel.LEAKS.size(), from = level.getRandom().nextInt(n);
        for (int i = 0; i < n; i++) {
            int leak = (from + i) % n;
            if ((open >> leak & 1) != 0) continue;
            burst(level, ship, leak);
            return;
        }
    }

    /** A big wave is hard on old pipes. */
    void shake(ServerLevel level, ShipEntity ship) {
        if (!calm && open == 0 && ship.crew() > 0 && level.getRandom().nextFloat() < 0.1f && ship.trouble().mayBreak(ship)) burstAny(level, ship);
    }

    /** The first gush sweeps away whoever stands before it. */
    private static void blast(ServerLevel level, ShipEntity ship, int leak) {
        Vec3 from = at(leak), out = out(leak);
        for (int id : List.copyOf(ship.riders().keySet())) {
            Vec3 way = ship.riders().get(id).local.add(0, 1, 0).subtract(from);
            double along = way.dot(out);
            if (Math.abs(way.y) < 1.2 && along > -0.3 && along < 2.2 && way.subtract(out.scale(along)).horizontalDistance() < 0.8 && level.getEntity(id) instanceof ServerPlayer player) ship.knock(level, player, out);
        }
    }

    // ---- hands ----

    /** @return whether the click was about pipes or the plate */
    boolean use(ServerLevel level, ShipEntity ship, ServerPlayer player, BlockPos block, @Nullable String name, boolean first) {
        int id = player.getId(), leak = leak(name);
        if (carries(id)) {
            // No hand is free for anything else
            if (!first) return true;
            if (leak >= 0 && (open >> leak & 1) != 0 && fitted == -1 && hands.lifted(ship) && hands.now.at().distanceTo(at(leak)) < 3) fit(level, ship, leak);
            else hands.drop(level, ship);
            return true;
        }
        if (block.equals(PLATE) || "plates".equals(name)) {
            if (first && fitted == -1) grab(level, ship, player, !block.equals(PLATE));
            return true;
        }
        return leak >= 0 || "pump".equals(name);
    }

    private void grab(ServerLevel level, ShipEntity ship, ServerPlayer player, boolean stock) {
        if (!ship.riders().containsKey(player.getId())) return;
        if (stock && hands.now == null && !ship.contract().take(player, Contract.PLATE)) return;
        if (stock && (hands.now == null || hands.now.a() == -1)) hands.now = new Burden(-1, -1, STOCK.add(0, 0.06, 0), 0, 0, true);
        hands.grab(level, ship, player);
    }

    void stumble(ServerLevel level, ShipEntity ship, int id, Vec3 way) {
        hands.stumble(level, ship, id, way);
    }

    private void fit(ServerLevel level, ShipEntity ship, int leak) {
        hands.remove(level);
        fitted = leak;
        work = 0;
        loose = -SLIP;
        FishingNet.sound(level, ship, part(leak), SoundEvents.ANVIL_LAND, 0.5f);
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        int crew = ship.crew(), limit = ship.sea() > 0.6f ? 2 : 1;
        // Every half an hour or so, up to three times as often in a storm
        if (!calm && crew > 0 && Integer.bitCount(open) < limit && level.getRandom().nextFloat() < (1 + 2 * ship.sea()) / 40000 && ship.trouble().mayBreak(ship)) burstAny(level, ship);
        hands.tick(level, ship);
        repair(level, ship, crew);
        flood(level, ship);
    }

    private void repair(ServerLevel level, ShipEntity ship, int crew) {
        if (fitted == -1) return;
        int hands = ship.machinery().holders(part(fitted));
        if (hands == 0) {
            if (++loose <= SLIP) return;
            // The water throws it back at them
            int leak = fitted;
            fitted = -1;
            Vec3 at = at(leak).add(out(leak).scale(1.4));
            this.hands.now = new Burden(-1, -1, new Vec3(at.x, ShipModel.LOWER + 0.06, at.z), 0, 0, true);
            FishingNet.sound(level, ship, part(leak), SoundEvents.ANVIL_LAND, 1);
            blast(level, ship, leak);
            return;
        }
        loose = 0;
        if (hands < 2 && crew > 1) return;   // somebody has to hammer, too
        work += crew > 1 ? Math.min(hands - 1, 2) : 0.5f;
        if (time % 8 == 0) FishingNet.sound(level, ship, part(fitted), SoundEvents.ANVIL_USE, 0.4f);
        ship.haunting().cellar().hears(at(fitted), 18);
        if (work < WORK) return;
        open &= ~(1 << fitted);
        patched |= 1 << fitted;
        FishingNet.sound(level, ship, part(fitted), SoundEvents.IRON_DOOR_CLOSE, 1);
        fitted = -1;
        work = 0;
    }

    private void flood(ServerLevel level, ShipEntity ship) {
        for (int i = 0; i < ShipModel.LEAKS.size(); i++) {
            if ((open >> i & 1) == 0) continue;
            this.level += fitted == i ? INFLOW * 0.1f : INFLOW;
            if (time % 30 == i * 7) FishingNet.sound(level, ship, part(i), SoundEvents.WATER_AMBIENT, 1.2f);
        }
        BlockPos pump = ShipShape.get().part("pump");
        int hands = ship.machinery().holders(pump);
        if (hands > 0 && this.level > 0) {
            this.level -= PUMP * Math.min(hands, 2);
            if (time % 12 == 0) FishingNet.sound(level, ship, pump, SoundEvents.BUCKET_FILL, 0.6f);
        }
        if (open == 0 && ship.machinery().powered()) this.level -= DRAIN;
        this.level = Math.clamp(this.level, 0, FULL);
        // Five seconds under water are enough for one engine, then for the other
        wet = this.level > ENGINES_WET ? wet + 1 : 0;
        if (wet > 0 && wet % 100 == 0) ship.machinery().breakDown(level, ship, wet / 100 % Machinery.ELECTRICITY);
    }

    /** Is a plate off the stack that is not on a pipe for good yet? */
    boolean hasPlateOut() {
        return hands.now != null || fitted != -1;
    }

    /** Everything tight and dry, for a new crew. */
    void renew() {
        patched |= open;
        open = 0;
        fitted = -1;
        level = work = 0;
    }

    void save(ValueOutput out) {
        out.putFloat("flood", level);
        out.putInt("leaks", open);
        out.putInt("patched", patched);
    }

    void load(ValueInput in) {
        int all = (1 << ShipModel.LEAKS.size()) - 1;
        level = Math.clamp(in.getFloatOr("flood", 0), 0, FULL);
        open = in.getIntOr("leaks", 0) & all;
        patched = in.getIntOr("patched", 0) & all & ~open;
    }
}
