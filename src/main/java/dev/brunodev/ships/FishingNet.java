package dev.brunodev.ships;

import dev.brunodev.ships.world.SeaGenerator;
import dev.brunodev.ships.world.SeaMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** The net that hangs from the boom, and the winch that moves it. Runs on the server; clients get line, direction, catch and who is caught. */
public final class FishingNet {
    public static final int CAPACITY = 24;
    /** Where the net hangs with the line fully in, in ship space. */
    public static final Vec3 TOP = new Vec3(ShipModel.BOOM_TIP.x(), 9.5, ShipModel.BOOM_TIP.z());
    /** Where the catch lands. */
    public static final Vec3 DROP = new Vec3(-3.6, 7.2, 3);
    private static final float MAX_LINE = 22;
    /** Until here someone has to guide the net over the rail. */
    public static final float LAUNCH = 5;
    private static final double GRAB = 2.4;
    /** What a fish from the farthest ground brings beyond the usual price. */
    public static final float PRIME = 2;
    private static final SoundEvent WINCH_CLUNK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain.place"));
    private static final SoundEvent WINCH_TURN = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.chain.step"));

    /** How much line is out. */
    float line;
    /** 1 lowering, 0 stopped, -1 hauling in. */
    int direction;
    private boolean running;
    float fish;
    /** What each of them is worth beyond the usual price, on average. */
    private float worth;
    final Set<Integer> caught = new HashSet<>();

    public float line() {
        return line;
    }

    /** Is the rope running out? */
    boolean isRunning() {
        return running;
    }

    public int direction() {
        return direction;
    }

    public float fish() {
        return fish;
    }

    /** For tests: a loaded net, almost up. */
    public void rig(float line, float fish) {
        this.line = line;
        this.fish = fish;
        direction = -1;
    }

    public void stop() {
        direction = 0;
    }

    public static Vec3 position(float line) {
        return TOP.add(0, -line, 0);
    }

    /** The winch lever: lower or haul in while it is held. Alone aboard, a click starts it and another stops it. */
    void lever(ServerLevel level, ShipEntity ship) {
        sound(level, ship, ShipShape.WINCH, WINCH_CLUNK, 0.8f);
        if (!ship.machinery().powered()) return;
        if (direction == 0) direction = line <= 0 ? 1 : -1;
        else if (ship.crew() <= 1) direction = 0;
    }

    /** The latch at the rail: opens the net that hangs over the deck. */
    void open(ServerLevel level, ShipEntity ship) {
        sound(level, ship, ShipShape.get().part("latch"), WINCH_CLUNK, 0.8f);
        if (line <= 0) dump(level, ship);
    }

    /** The running rope takes whoever stands by the rail with it, unless they are holding on (sneaking). */
    private void sweepDeck(ServerLevel level, ShipEntity ship) {
        ship.riders().forEach((id, rider) -> {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || player.isShiftKeyDown() || ship.isCaught(id)) return;
            Vec3 l = rider.local;
            if (Snare.coil(l, 0) == Snare.ROPE) return;   // worse is to come for them
            if (l.x > -3.9 || l.z < ShipModel.GATE_FROM || l.z > ShipModel.GATE_TO || l.y < ShipShape.DECK - 0.5 || l.y > ShipShape.DECK + 2) return;
            player.setDeltaMovement(ship.pose().rotate(new Vec3(-0.9, 0.45, 0)));
            player.syncVelocity = true;
        });
    }

    void tick(ServerLevel level, ShipEntity ship) {
        Vec3 local = position(line);
        BlockPos at = BlockPos.containing(ship.pose().toWorld(local));
        boolean wet = level.getFluidState(at).is(FluidTags.WATER);
        boolean alone = ship.crew() <= 1;
        if (!ship.machinery().powered() || !alone && !ship.machinery().isHeld(ShipShape.WINCH)) direction = 0;
        // Over the rail the net needs a second pair of hands
        boolean stuck = !alone && direction == 1 && line < LAUNCH && !ship.machinery().isHeld(ShipShape.get().part("latch"));
        running = direction == 1 && !stuck;
        if (running) {
            if (line <= 0) sweepDeck(level, ship);
            line = Math.min(MAX_LINE, line + 0.16f);
            BlockPos below = BlockPos.containing(ship.pose().toWorld(local.add(0, -1, 0)));
            boolean bottom = !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
            if (line >= MAX_LINE || bottom) direction = 0;
        } else if (direction == -1) {
            line = Math.max(0, line - 0.13f);
            if (wet) grabSwimmers(level, ship, ship.pose().toWorld(local));
            if (ship.tickCount(10)) sound(level, ship, ShipShape.WINCH, WINCH_TURN, 0.5f);
        }
        // Only a net that water runs through fishes; deeper is better
        if (wet && direction != -1 && fish < CAPACITY) {
            double depth = Math.clamp((ShipShape.DRAFT - local.y) / 6, 0.0, 1.2);
            Vec3 where = ship.pose().toWorld(local);
            SeaMap sea = SeaGenerator.map(level);
            // In a sea that knows where its fish are, they are there and nowhere else
            double plenty = sea == null ? 1 : sea.density(where.x, where.z, level.getGameTime());
            float more = (float) Math.min(CAPACITY - fish, ship.flow() * depth * 0.11 * plenty * (ship.carranca().isNight(level) ? Carranca.PLENTY : 1));
            if (more > 0) worth = (worth * fish + PRIME * (ship.contract().quay() == null ? 0 : ship.far()) * more) / (fish + more);
            fish += more;
            if (sea != null) sea.take(where.x, where.z, level.getGameTime(), more);
        }
        caught.removeIf(id -> !(level.getEntity(id) instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || p.getAbilities().flying);
        if (direction == -1 && line <= 0) {
            direction = 0;
            caught.clear();   // clients drop them on the deck
            sound(level, ship, ShipShape.WINCH, WINCH_CLUNK, 1);
        }
    }

    private void grabSwimmers(ServerLevel level, ShipEntity ship, Vec3 net) {
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.getAbilities().flying || player.isPassenger() || ship.isCaught(player.getId())) continue;
            if (player.isInWater() && player.position().add(0, 0.9, 0).distanceToSqr(net) < GRAB * GRAB) {
                caught.add(player.getId());
                level.playSound(null, player, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.PLAYERS, 1, 0.7f);
            }
        }
    }

    private void dump(ServerLevel level, ShipEntity ship) {
        ship.carranca().land(level, ship);
        int n = (int) fish;
        fish = 0;
        if (n == 0) return;
        boolean tuna = n >= CAPACITY / 2 && !ship.fish().calm && !ship.fish().hasTuna() && level.getRandom().nextBoolean();
        // A few always miss the pen
        ship.mix(n, worth);
        int astray = ship.fish().calm || n < 8 ? 0 : 3 + level.getRandom().nextInt(2);
        ship.cooler().pour(level, ship, (tuna ? n - Catch.WORTH : n) - astray, tuna);
        if (astray > 0) {
            ship.fish().scatter(level, ship, astray);
            ship.haunting().pescador().land(level, ship);
        }
        ship.intruso().land(level, ship, n);
        ship.carga().land(level, ship, n);
        sound(level, ship, BlockPos.containing(DROP), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.7f);
    }

    static void sound(ServerLevel level, ShipEntity ship, BlockPos local, SoundEvent sound, float volume) {
        Vec3 w = ship.pose().toWorld(Vec3.atLowerCornerOf(local));
        level.playSound(null, w.x, w.y, w.z, sound, SoundSource.BLOCKS, volume, 0.9f + level.getRandom().nextFloat() * 0.2f);
    }
}
