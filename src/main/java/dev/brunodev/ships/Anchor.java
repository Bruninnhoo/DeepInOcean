package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The anchor: let go in a moment, hauled in by hand. While it lies on the bottom the ship cannot get farther from it than the chain allows, and
 * swings around until its bow looks into the tide. In a storm it drags, and the chain may break. Runs on the server; clients get a {@link Status}.
 */
public final class Anchor {
    /** Where the chain leaves the ship, between both hawsepipes. */
    public static final Vec3 HAWSE = new Vec3(0, ShipModel.HAWSE.y(), ShipModel.HAWSE.z());
    public static final String PART = "windlass";
    /** One on each side of the bow. */
    public static final int SPARES = 2;
    /** Blocks of chain aboard, and how much more than the depth is let out. */
    private static final float MOST = 62, SLACK = 6;
    /** Blocks per tick: falling, and hauled in by each pair of hands. */
    private static final float DROP = 0.9f, HAUL = 0.08f;
    /** Speed at which the end of the chain throws people down, and at which it breaks. */
    static final double JERK = 0.12, SNAP = 0.28;
    /** How rough the sea may get until the anchor drags, and until a big wave may break the chain. */
    private static final float DRAGS = 0.75f, BREAKS = 0.65f;

    private static final SoundEvent CHAIN_PLACE = chain("place"), CHAIN_BREAK = chain("break"), CHAIN_FALL = chain("fall"), CHAIN_STEP = chain("step");

    private static SoundEvent chain(String what) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain." + what));
    }

    /** chain: blocks let out, 0 when it is up. left: anchors that are not lost. at: where it lies, in the world; null when it hangs. */
    public record Status(float chain, int left, boolean taut, boolean dragging, @Nullable Vec3 at) {
        public static final Status UP = new Status(0, SPARES, false, false, null);

        public boolean holds() {
            return at != null;
        }

        /** The side of the bow it comes from: starboard first. */
        public int side() {
            return left >= SPARES ? -1 : 1;
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeFloat(chain);
            buf.writeByte(left);
            buf.writeByte((taut ? 1 : 0) | (dragging ? 2 : 0) | (at != null ? 4 : 0));
            if (at != null) {
                buf.writeDouble(at.x);
                buf.writeDouble(at.y);
                buf.writeDouble(at.z);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            float chain = buf.readFloat();
            int left = buf.readByte(), bits = buf.readByte();
            return new Status(chain, left, (bits & 1) != 0, (bits & 2) != 0, (bits & 4) == 0 ? null : new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
    }

    private float chain;
    private boolean falling;
    /** The button that let it go is still down: that is not hauling. */
    private boolean letGo;
    private int left = SPARES;
    private @Nullable Vec3 at;
    private boolean taut, dragging;
    private int time;

    public Status status() {
        return new Status(chain, left, taut, dragging, at);
    }

    public boolean holds() {
        return at != null;
    }

    /** Is the chain running out? */
    public boolean isFalling() {
        return falling;
    }

    public boolean isTaut() {
        return at != null && taut;
    }

    /** Back in its place, and as many as there should be. */
    public void renew() {
        stow();
        left = SPARES;
    }

    private void stow() {
        chain = 0;
        at = null;
        falling = taut = dragging = false;
    }

    /** A new click on the windlass: lets it go, or puts the brake on while it runs. */
    public void click(ServerLevel level, ShipEntity ship, @Nullable ServerPlayer player) {
        FishingNet.sound(level, ship, ShipShape.get().part(PART), CHAIN_PLACE, 1);
        if (falling) falling = false;
        else if (chain <= 0) {
            if (left > 0) falling = letGo = true;
            else if (player != null) Catch.tell(player, "Não sobrou nenhuma âncora");
        }
    }

    /** From the anchor to the ship, level and one block long; zero right above it. */
    private Vec3 away(ShipPose ship) {
        return at == null ? Vec3.ZERO : ship.toWorld(HAWSE).subtract(at).multiply(1, 0, 1).normalize();
    }

    /** How far the bow may get from it. */
    private double reach(double height) {
        return Math.sqrt(Math.max(0, chain * chain - height * height));
    }

    /** Pulls a ship back that got too far. */
    ShipPose hold(ShipPose ship) {
        if (at == null) {
            taut = false;
            return ship;
        }
        Vec3 bow = ship.toWorld(HAWSE), off = bow.subtract(at).multiply(1, 0, 1);
        double d = off.length(), reach = reach(bow.y - at.y);
        taut = d > reach - (taut ? 3 : 0.5) && d > 0.5;   // the waves lift the ship: that alone does not slacken it
        if (d <= reach || d < 1e-3) return ship;
        double pull = Math.min(d - reach, 0.15) / d;
        return new ShipPose(ship.x() - off.x * pull, ship.y(), ship.z() - off.z * pull, ship.yaw());
    }

    /** Part of the tide's pull that still moves the ship: once it lies behind its anchor, none. */
    double loose(ShipPose ship, float tide) {
        if (!isTaut()) return 1;
        double t = Math.toRadians(tide), along = away(ship).dot(new Vec3(Math.cos(t), 0, Math.sin(t)));
        return along <= 0 ? 1 : Math.sqrt(Math.max(0, 1 - along * along));
    }

    /** Degrees per tick that the chain turns the bow towards the anchor. */
    float turn(ShipPose ship) {
        if (!isTaut()) return 0;
        double x = at.x - ship.x(), z = at.z - ship.z();
        return (float) Math.clamp(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-x, z)) - ship.yaw()) * 0.02, -0.3, 0.3);
    }

    /** Does the ship run away from it under its own power, at this speed? */
    boolean strains(ShipPose ship, double speed) {
        double a = Math.toRadians(ship.yaw());
        return isTaut() && away(ship).dot(new Vec3(-Math.sin(a), 0, Math.cos(a))) * Math.signum(speed) > 0.2;
    }

    /** A big wave hits the ship. */
    void jolt(ServerLevel level, ShipEntity ship) {
        if (isTaut()) ship.snare().surge(Snare.CHAIN);
        if (isTaut() && level.getRandom().nextFloat() < (ship.sea() - BREAKS) * 1.2f) snap(level, ship);
    }

    /** The chain breaks: its end whips over the forecastle. */
    void snap(ServerLevel level, ShipEntity ship) {
        BlockPos part = ShipShape.get().part(PART);
        // Without a port there is nobody to bring another
        left = Math.max(ship.contract().quay() == null ? 1 : 0, left - 1);
        stow();
        ship.snare().letGo(ship, Snare.CHAIN);
        FishingNet.sound(level, ship, part, SoundEvents.ANVIL_LAND, 2);
        FishingNet.sound(level, ship, part, CHAIN_BREAK, 2);
        tell(level, ship, "A CORRENTE DA ÂNCORA ARREBENTOU!");
        for (int id : List.copyOf(ship.riders().keySet())) {
            Vec3 l = ship.riders().get(id).local;
            if (l.z > ShipModel.FORE && l.y > ShipModel.FORE_DECK - 0.5 && level.getEntity(id) instanceof ServerPlayer player) ship.knock(level, player, new Vec3(0, 0, -1));
        }
    }

    static void tell(ServerLevel level, ShipEntity ship, String text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, text);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        if (ship.contract().isDocked()) left = SPARES;
        BlockPos part = ShipShape.get().part(PART);
        int hands = ship.machinery().holders(part);
        if (hands == 0) letGo = false;
        ShipPose pose = ship.pose();
        Vec3 bow = pose.toWorld(HAWSE);
        if (falling) {
            chain = Math.min(MOST, chain + DROP);
            if (time % 3 == 0) FishingNet.sound(level, ship, part, CHAIN_FALL, 1.5f);
            Vec3 under = pose.toWorld(HAWSE.add(status().side() * ShipModel.HAWSE.x(), 0, 0));
            double ground = ground(level, under);
            if (at == null && !Double.isNaN(ground) && chain >= bow.y - ground) {
                at = new Vec3(under.x, ground, under.z);
                FishingNet.sound(level, ship, part, SoundEvents.ANVIL_LAND, 0.6f);
            }
            if (at != null && chain >= bow.y - at.y + SLACK) {
                falling = false;
                tell(level, ship, "Âncora no fundo!");
            } else if (chain >= MOST) {
                falling = false;
                tell(level, ship, at == null ? "Acabou a corrente e a âncora não achou o fundo" : "Âncora no fundo!");
            }
        } else if (chain > 0 && hands > 0 && !letGo) haul(level, ship, bow, part, hands);
        drag(level, ship, pose);
    }

    private void haul(ServerLevel level, ShipEntity ship, Vec3 bow, BlockPos part, int hands) {
        // The ship is heavier than the crew: it has to come along first
        if (at != null && bow.subtract(at).horizontalDistance() > reach(bow.y - at.y) + 1.5) return;
        chain = Math.max(0, chain - HAUL * hands);
        if (time % 8 == 0) FishingNet.sound(level, ship, part, CHAIN_STEP, 0.8f);
        if (at != null && chain <= bow.y - at.y + 0.5) {
            at = null;
            FishingNet.sound(level, ship, part, CHAIN_PLACE, 1.5f);
            tell(level, ship, "A âncora soltou do fundo!");
        }
        if (chain > 0) return;
        stow();
        FishingNet.sound(level, ship, part, SoundEvents.ANVIL_LAND, 0.5f);
        tell(level, ship, "Âncora recolhida");
    }

    /** Ploughs through the bottom when the sea, or the engine, is stronger. */
    private void drag(ServerLevel level, ShipEntity ship, ShipPose pose) {
        double pull = !isTaut() ? 0 : (ship.adrift() ? Math.max(0, ship.sea() - DRAGS) / (1 - DRAGS) * 0.03 : 0)
            + (Math.abs(ship.throttle()) >= ShipEntity.MAX_THROTTLE && strains(pose, ship.throttle()) ? 0.03 : 0);
        if (pull <= 0) {
            if (!isTaut()) dragging = false;
            else if (time % 40 == 0) dragging = false;
            return;
        }
        if (!dragging) tell(level, ship, "A ÂNCORA ESTÁ ARRASTANDO!");
        dragging = true;
        if (time % 20 == 0) FishingNet.sound(level, ship, ShipShape.get().part(PART), CHAIN_STEP, 1.5f);
        Vec3 to = at.add(away(pose).scale(pull));
        double ground = ground(level, to.add(0, 6, 0));
        at = Double.isNaN(ground) || ground > at.y + 5 ? to : new Vec3(to.x, ground, to.z);
    }

    /** Top of what lies under this point; NaN when that is too far down. */
    private static double ground(ServerLevel level, Vec3 from) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x = Mth.floor(from.x), z = Mth.floor(from.z);
        if (!level.hasChunkAt(pos.set(x, Mth.floor(from.y), z))) return Double.NaN;
        for (int y = Mth.floor(from.y); y > from.y - MOST && !level.isOutsideBuildHeight(y); y--) {
            if (!level.getBlockState(pos.set(x, y, z)).getCollisionShape(level, pos).isEmpty()) return y + 1;
        }
        return Double.NaN;
    }

    void save(ValueOutput out) {
        out.putFloat("chain", chain);
        out.putInt("anchors", left);
        if (at == null) return;
        out.putDouble("anchor_x", at.x);
        out.putDouble("anchor_y", at.y);
        out.putDouble("anchor_z", at.z);
    }

    void load(ValueInput in) {
        chain = in.getFloatOr("chain", 0);
        left = in.getIntOr("anchors", SPARES);
        double y = in.getDoubleOr("anchor_y", Double.NaN);
        at = Double.isNaN(y) ? null : new Vec3(in.getDoubleOr("anchor_x", 0), y, in.getDoubleOr("anchor_z", 0));
    }
}
