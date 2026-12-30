package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The anchor's chain and the rope of the net lie in coils on the deck. Whoever stands in one when it runs out goes with it by the foot: over the
 * deck, over the side and down, until somebody frees the foot or it is hauled in. Runs on the server; clients get a {@link Status}.
 */
public final class Snare {
    /** What a click on somebody's caught foot names, one's own too. */
    public static final BlockPos FOOT = new BlockPos(0, -104, 0);
    public static final int CHAIN = 0, ROPE = 1;
    /** Middle of the coils on the deck; that of the chain lies on both sides. */
    public static final Vec3 CHAIN_COIL = new Vec3(1.9, ShipModel.FORE_DECK, 26), ROPE_COIL = new Vec3(-4.3, ShipModel.DECK, 5.1);
    private static final double RADIUS = 0.85;
    /** How far one can reach to free a foot. */
    public static final double REACH = 4;
    /** Blocks per tick: over the deck, and down; and how far below the hawsepipe the chain has them, at most. */
    private static final double DRAG = 0.09, SINK = 0.3, DEEP = 15;
    /** Work per tick to get to 100: by a mate, by oneself with mates aboard, and all alone. */
    private static final float MATE = 2.5f, SELF = 0.3f, ALONE = 0.7f;
    private static final int HOLD = 10, SURGE = 60;

    /** Someone caught by that kind: where they are, in ship space, how far their foot is free (0 to 100), and whether they are still on the deck. */
    public record Tied(int entity, int kind, int work, boolean aboard, Vec3 at) {}

    public record Status(List<Tied> tied) {
        public static final Status NONE = new Status(List.of());

        public @Nullable Tied of(int entity) {
            for (Tied t : tied) if (t.entity == entity) return t;
            return null;
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(tied.size());
            for (Tied t : tied) {
                buf.writeVarInt(t.entity);
                buf.writeByte(t.kind | (t.aboard ? 2 : 0));
                buf.writeByte(t.work);
                Slick.writeVec(buf, t.at);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            List<Tied> tied = new ArrayList<>();
            for (int i = buf.readByte(); i > 0; i--) {
                int entity = buf.readVarInt(), bits = buf.readByte();
                tied.add(new Tied(entity, bits & 1, buf.readByte(), (bits & 2) != 0, Slick.readVec(buf)));
            }
            return new Status(tied);
        }
    }

    private static final class Victim {
        private final int kind;
        private final List<Vec3> way;
        private Vec3 at;
        private int step, landing;
        private float work;

        Victim(int kind, Vec3 at, List<Vec3> way) {
            this.kind = kind;
            this.at = at;
            this.way = way;
        }

        boolean aboard() {
            return step < way.size();
        }
    }

    private record Help(int victim, int until) {}

    private final Map<Integer, Victim> victims = new HashMap<>();
    private final Map<Integer, Help> helpers = new HashMap<>();
    /** Ticks that each kind still jerks after a big wave. */
    private final int[] surge = new int[2];
    private int time;
    /** Length of the chain a tick ago. */
    private float before;

    public Status status() {
        return victims.isEmpty() ? Status.NONE : new Status(victims.entrySet().stream().map(e -> {
            Victim v = e.getValue();
            return new Tied(e.getKey(), v.kind, (int) Math.min(v.work, 100), v.aboard(), v.at);
        }).toList());
    }

    public boolean has(int id) {
        return victims.containsKey(id);
    }

    /** What these feet stand in: a kind, or -1. side: where the anchor in use is. */
    public static int coil(Vec3 feet, int side) {
        if (in(feet, new Vec3(side * CHAIN_COIL.x, CHAIN_COIL.y, CHAIN_COIL.z))) return CHAIN;
        return in(feet, ROPE_COIL) ? ROPE : -1;
    }

    private static boolean in(Vec3 feet, Vec3 coil) {
        return Math.abs(feet.y - coil.y) < 0.4 && feet.subtract(coil).horizontalDistance() < RADIUS;
    }

    /** Does somebody stand in that coil? */
    public static boolean isManned(ShipEntity ship, int kind, int side) {
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            if (coil(e.getValue().local, side) == kind && ship.level().getEntity(e.getKey()) instanceof net.minecraft.world.entity.player.Player) return true;
        }
        return false;
    }

    /** Where it drags people: over the rail beside its coil. */
    private static List<Vec3> way(int kind, int side) {
        if (kind == ROPE) return List.of(new Vec3(-5.3, ShipModel.DECK, 4.2), new Vec3(-6.5, ShipModel.DECK + 0.1, 3.4), new Vec3(ShipModel.BOOM_TIP.x(), ShipModel.DECK - 0.4, ShipModel.BOOM_TIP.z()));
        double x = ShipModel.halfWidth(26.4, ShipModel.FORE_DECK), up = ShipModel.FORE_DECK + 1.6;
        return List.of(new Vec3(side * (x - 0.9), ShipModel.FORE_DECK, 26.4), new Vec3(side * (x - 0.3), up, 26.6), new Vec3(side * (x + 0.6), up, 26.8), new Vec3(side * (ShipModel.HAWSE.x() + 0.6), ShipModel.HAWSE.y() - 0.6, ShipModel.HAWSE.z()));
    }

    /** A big wave jerks at it. */
    void surge(int kind) {
        surge[kind] = SURGE;
    }

    /** Whoever this is works on the caught foot closest to them; their own first. */
    public void help(ShipEntity ship, ServerPlayer player) {
        int who = has(player.getId()) ? player.getId() : -1;
        double best = REACH + 0.5;
        if (who == -1) for (Map.Entry<Integer, Victim> e : victims.entrySet()) {
            double d = ship.pose().toWorld(e.getValue().at).distanceTo(player.position());
            if (d >= best) continue;
            best = d;
            who = e.getKey();
        }
        if (who != -1 && !player.isSpectator()) helpers.put(player.getId(), new Help(who, time + HOLD));
    }

    /** It broke: everybody it had is free where they are. */
    void letGo(ShipEntity ship, int kind) {
        for (int id : List.copyOf(victims.keySet())) if (victims.get(id).kind == kind) free(ship, id);
    }

    private void free(ShipEntity ship, int id) {
        Victim v = victims.remove(id);
        ship.standUp(id);
        if (!v.aboard() && v.landing == 0 && ship.level().getEntity(id) instanceof ServerPlayer player) ship.unseat(player);
    }

    void tick(ServerLevel level, ShipEntity ship, FishingNet net) {
        time++;
        Anchor.Status anchor = ship.anchor().status();
        boolean[] runs = {ship.anchor().isFalling() || surge[CHAIN] > 0, net.isRunning() || surge[ROPE] > 0};
        // With the anchor on the bottom its weight goes on pulling at whoever it has, unless they haul it in
        boolean pulls = runs[CHAIN] || anchor.at() != null && anchor.chain() >= before;
        before = anchor.chain();
        for (int k = 0; k < 2; k++) if (surge[k] > 0) surge[k]--;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || has(id) || ship.isCaught(id) || !player.onGround()) continue;
            Vec3 at = ship.riders().get(id).local;
            int kind = coil(at, anchor.side());
            if (kind == -1 || !runs[kind]) continue;
            List<Vec3> way = way(kind, anchor.side());
            ship.trip(level, player, way.getFirst().subtract(at));
            victims.put(id, new Victim(kind, at, way));
            FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.PLAYER_HURT, 1);
            for (int other : ship.riders().keySet()) {
                if (other != id && level.getEntity(other) instanceof ServerPlayer mate) Catch.tell(mate, player.getName().getString() + (kind == CHAIN ? " PRENDEU O PÉ NA CORRENTE!" : " PRENDEU O PÉ NO CABO!"));
            }
        }
        helpers.values().removeIf(h -> time >= h.until || !has(h.victim));
        for (int id : List.copyOf(victims.keySet())) {
            Victim v = victims.get(id);
            Rider rider = ship.riders().get(id);
            if (rider == null || !(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
                victims.remove(id);
                ship.standUp(id);
                continue;
            }
            float out = v.kind == CHAIN ? anchor.chain() : net.line();
            if (v.landing > 0) {
                if (--v.landing == 0) free(ship, id);
            } else if (out <= 0.05f && !runs[v.kind]) {
                // Hauled in, and them with it; long enough for their own computer to notice
                if (!v.aboard()) v.at = v.kind == CHAIN ? new Vec3(anchor.side() * CHAIN_COIL.x, CHAIN_COIL.y, CHAIN_COIL.z - 1.2) : FishingNet.DROP.add(0, -1.1, 0);
                v.step = 0;
                v.landing = 6;
            } else if (v.aboard()) {
                if (v.kind == CHAIN ? pulls : runs[ROPE]) drag(v);
            } else {
                double y = v.kind == CHAIN ? ShipModel.HAWSE.y() - Math.min(out - 1, DEEP) : Math.max(ShipModel.HAWSE.y() - DEEP, FishingNet.position(out).y - 1.5);
                Vec3 over = v.way.getLast();
                double to = Math.min(over.y, y);
                v.at = new Vec3(over.x, v.at.y + Math.clamp(to - v.at.y, -SINK, SINK), over.z);
            }
            rider.local = v.at;
            for (Map.Entry<Integer, Help> h : helpers.entrySet()) {
                if (h.getValue().victim == id) v.work += h.getKey() != id ? MATE : ship.crew() > 1 ? SELF : ALONE;
            }
            if (v.work > 0 && time % 10 == 0) FishingNet.sound(level, ship, BlockPos.containing(v.at), SoundEvents.ARMOR_EQUIP_CHAIN.value(), 1);
            if (v.work >= 100 && v.landing == 0) {
                Catch.tell(player, "Seu pé está livre!");
                free(ship, id);
            }
        }
    }

    private static void drag(Victim v) {
        double left = DRAG;
        while (v.aboard() && left > 0) {
            Vec3 to = v.way.get(v.step), off = to.subtract(v.at);
            double d = off.length();
            if (d > left) {
                v.at = v.at.add(off.scale(left / d));
                return;
            }
            v.at = to;
            left -= d;
            v.step++;
        }
    }
}
