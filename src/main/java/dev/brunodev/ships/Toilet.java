package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The only toilet aboard. Its door jams, and then someone has to pull from outside; with a clogged water filter it flushes the wrong way.
 * Runs on the server; clients get a {@link Status}.
 */
public final class Toilet {
    /** What a click on the door names. */
    public static final BlockPos DOOR = new BlockPos(-1, 6, -23);
    private static final AABB SHUT = new AABB(-0.75, ShipModel.DECK, ShipModel.HEAD_FROM, -0.65, ShipModel.DECK + 2.05, ShipModel.HEAD_TO);
    private static final AABB OPEN = new AABB(-1.7, ShipModel.DECK, ShipModel.HEAD_TO - 0.06, -0.7, ShipModel.DECK + 2.05, ShipModel.HEAD_TO + 0.06);
    private static final int JET = 60;

    /** jammed: somebody already found out. pull: 0 to 100. */
    public record Status(boolean open, boolean jammed, int pull, boolean jet) {
        static final Status QUIET = new Status(true, false, 0, false);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte((open ? 1 : 0) | (jammed ? 2 : 0) | (jet ? 4 : 0));
            buf.writeByte(pull);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            int bits = buf.readByte();
            return new Status((bits & 1) != 0, (bits & 2) != 0, buf.readByte(), (bits & 4) != 0);
        }
    }

    private boolean open = true, stuck, tried;
    private float pull;
    private int jet, refill, time;
    /** For tests: the door only does what it is told. */
    public boolean calm;

    public Status status() {
        return new Status(open, stuck && tried, (int) Math.min(pull, 100), jet > 0);
    }

    public boolean isOpen() {
        return open;
    }

    /** Where the door is, in ship space. */
    public static AABB door(boolean open) {
        return open ? OPEN : SHUT;
    }

    /** In the little room? */
    public static boolean isInside(Vec3 l) {
        return l.x < -0.7 && l.x > -4.2 && l.z > -23.8 && l.z < ShipModel.HEAD_WALL && l.y > ShipModel.DECK - 0.2 && l.y < ShipModel.CABINS - 0.5;
    }

    private static boolean isInDoorway(ServerLevel level, ShipEntity ship) {
        AABB way = SHUT.inflate(0.3, 0, 0.1);
        return ship.riders().entrySet().stream().anyMatch(e -> way.contains(e.getValue().local.add(0, 0.1, 0)) && level.getEntity(e.getKey()) instanceof ServerPlayer);
    }

    public void close(ServerLevel level, ShipEntity ship, boolean jam) {
        if (!open) return;
        open = tried = false;
        stuck = jam;
        pull = 0;
        FishingNet.sound(level, ship, DOOR, SoundEvents.WOODEN_DOOR_CLOSE, 1);
    }

    private void swing(ServerLevel level, ShipEntity ship) {
        open = true;
        stuck = tried = false;
        pull = 0;
        FishingNet.sound(level, ship, DOOR, SoundEvents.WOODEN_DOOR_OPEN, 1);
    }

    void clickDoor(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        if (open) {
            if (isInDoorway(level, ship)) Catch.tell(player, "Tem alguém no meio da porta");
            else close(level, ship, !calm && level.getRandom().nextBoolean());
        } else if (!stuck) swing(level, ship);
        else {
            tried = true;
            FishingNet.sound(level, ship, DOOR, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6f);
        }
    }

    void use(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || !isInside(rider.local) || refill > 0) return;
        refill = 80;
        BlockPos bowl = ShipShape.get().part("toilet");
        FishingNet.sound(level, ship, bowl, SoundEvents.BUCKET_EMPTY, 1);
        if (player.removeEffect(MobEffects.NAUSEA)) {
            FishingNet.sound(level, ship, bowl, SoundEvents.PLAYER_BURP, 1);
            Catch.tell(player, "Ufa... bem melhor.");
        }
        for (int i = Machinery.FILTERS; i < Machinery.COUNT; i++) {
            if (!ship.machinery().isBroken(i)) continue;
            blast(level, ship, bowl);
            return;
        }
    }

    /** Everything comes back, and the door does not hold it. */
    private void blast(ServerLevel level, ShipEntity ship, BlockPos bowl) {
        jet = JET;
        FishingNet.sound(level, ship, bowl, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f);
        boolean burst = !open;
        if (burst) swing(level, ship);
        ShipModel.P b = ShipModel.BOWL;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player)) continue;
            Vec3 l = ship.riders().get(id).local;
            boolean outside = burst && l.x >= -0.7 && l.x < 0.7 && l.z > ShipModel.HEAD_FROM - 0.3 && l.z < ShipModel.HEAD_TO + 0.3 && Math.abs(l.y - ShipModel.DECK) < 1;
            if (!outside && !isInside(l)) continue;
            Vec3 way = outside ? new Vec3(1, 0, 0) : l.subtract(b.x(), b.y(), b.z()).multiply(1, 0, 1);
            ship.knock(level, player, way.length() < 0.05 ? new Vec3(0, 0, 1) : way);
            Catch.tell(player, outside ? "A porta voou em você!" : "A DESCARGA VOLTOU!");
        }
        ship.slick().spill(new Vec3(b.x(), ShipModel.DECK, b.z() + 0.9), 1.6, Slick.WATER);
        ship.slick().spill(new Vec3(-1.3, ShipModel.DECK, -22.2), 1.2, Slick.WATER);
        ship.slick().spill(new Vec3(0, ShipModel.DECK, -22.2), 1.1, Slick.WATER);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        if (jet > 0) jet--;
        if (refill > 0) refill--;
        if (open) {
            // It swings with the ship, and prefers to do so when somebody is in there
            if (!calm && !ship.trouble().isPeaceful() && ship.tilt(1).slope() > 3 && level.getRandom().nextInt(300) == 0 && !isInDoorway(level, ship)
                && ship.riders().entrySet().stream().anyMatch(e -> isInside(e.getValue().local) && level.getEntity(e.getKey()) instanceof ServerPlayer)) close(level, ship, level.getRandom().nextBoolean());
            return;
        }
        if (!stuck) return;
        List<ServerPlayer> outside = new java.util.ArrayList<>();
        boolean inside = false;
        for (int id : ship.machinery().holding(DOOR)) {
            Rider rider = ship.riders().get(id);
            if (rider == null || !(level.getEntity(id) instanceof ServerPlayer player)) continue;
            if (isInside(rider.local)) inside = true;
            else outside.add(player);
        }
        // Alone aboard there is nobody to call: with patience it gives way from within
        if (!outside.isEmpty()) pull += outside.size() * 2.5f;
        else if (inside && ship.crew() <= 1) pull += 0.8f;
        else pull = Math.max(0, pull - 2);
        if (pull > 0 && time % 10 == 0) FishingNet.sound(level, ship, DOOR, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.4f);
        if (pull < 100) return;
        swing(level, ship);
        // All at once, and whoever pulled lands on their back
        for (ServerPlayer player : outside) ship.knock(level, player, new Vec3(1, 0, 0));
    }
}
