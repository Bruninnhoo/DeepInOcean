package dev.brunodev.ships;

import com.mojang.serialization.Codec;
import dev.brunodev.ships.net.Mind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * How well each of the crew still holds together, 100 to 0. The dark, being alone, what they see out there and who they see die wears it down; light, company and
 * the port bring it back. Nobody is shown a number: each client is told its own, and makes up what that player sees and hears, see client/Visions.
 */
public final class Sanity {
    public static final float FULL = 100;
    /** Below these: noises; things that are not there; nothing can be trusted, and what is there comes for this one first. */
    public static final float UNEASY = 70, SHAKEN = 45, LOST = 20;
    /** Per tick. */
    private static final float DARK = 0.014f, DIM = 0.004f, ALONE = 0.006f, WATER = 0.02f, HORROR = 0.07f, HELD = 0.12f, GAZE = 0.25f, RESTS = 0.012f, HOME = 0.1f;
    private static final float DEATH = 20, REBORN = 60;
    /** Blocks to the others, and block light, that is enough. */
    private static final double COMPANY = 9, WITNESS = 16, BRIGHT = 4;
    private static final int EVERY = 5;
    private static final Codec<Map<UUID, Float>> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.FLOAT);

    private final Map<UUID, Float> minds = new HashMap<>();
    private final Set<UUID> dead = new HashSet<>();
    private int time;

    public float of(ServerPlayer player) {
        return minds.getOrDefault(player.getUUID(), FULL);
    }

    boolean isLost(ServerPlayer player) {
        return of(player) < LOST;
    }

    public void set(ServerPlayer player, float mind) {
        minds.put(player.getUUID(), Math.clamp(mind, 0, FULL));
    }

    /** Block light from the ship's lamps there, on the server. */
    static double light(ShipEntity ship, Vec3 l) {
        if (!ship.machinery().powered() || ship.haunting().isDark() || Lamps.isSmashed(ship.haunting().smashed(), l.x, l.y + 1, l.z)) return 0;
        Lamps lamps = ShipShape.get().lamps();
        return Math.max(lamps.at(l.x, l.y + 1, l.z), lamps.beam(l.x, l.y + 1, l.z));
    }

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        if (++time % EVERY != 0) return;
        List<ServerPlayer> crew = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            int id = p.getId();
            boolean here = ship.riders().containsKey(id) || ship.lifebuoy().status().swimmer(id) != null || ship.lifebuoy().status().of(id) != null || ship.isMoored() && p.distanceTo(ship) < 100
                // The dead are no longer aboard, but there for all to see
                || !p.isAlive() && p.distanceTo(ship) < 60;
            if (here && !p.isSpectator()) crew.add(p);
        }
        for (ServerPlayer p : crew) {
            if (p.isAlive()) {
                dead.remove(p.getUUID());
                continue;
            }
            if (!dead.add(p.getUUID())) continue;
            for (ServerPlayer friend : crew) if (friend != p && friend.isAlive() && friend.distanceTo(p) < WITNESS) set(friend, of(friend) - DEATH);
            set(p, Math.max(of(p), REBORN));
        }
        for (ServerPlayer p : crew) {
            if (p.isAlive()) set(p, of(p) + EVERY * change(level, ship, p, crew, night));
            if (time % 20 == 0 && p.connection.hasChannel(Mind.TYPE)) PacketDistributor.sendToPlayer(p, new Mind(of(p)));
        }
    }

    /** What this moment does to somebody, per tick. */
    private static float change(ServerLevel level, ShipEntity ship, ServerPlayer p, List<ServerPlayer> crew, boolean night) {
        Rider rider = ship.riders().get(p.getId());
        if (!night) return HOME;
        if (rider == null) return -WATER;
        Haunting horrors = ship.haunting();
        float loss = horrors.olho().isWatchedBy(ship, p) ? GAZE : 0;
        if (horrors.drowned().holds(p.getId()) || horrors.cellar().holds(p.getId()) || horrors.imitador().holds(p.getId()) || horrors.pescador().holds(p.getId()) || horrors.mergulhador().holds(p.getId())) loss += HELD;
        else if (seesHorror(ship, p)) loss += HORROR;
        List<ServerPlayer> others = crew.stream().filter(o -> o != p && o.isAlive()).toList();
        boolean alone = others.stream().noneMatch(o -> o.distanceTo(p) < COMPANY);
        boolean bright = light(ship, rider.local) >= BRIGHT;
        if (!bright) loss += Flashlight.isLit(p) || others.stream().anyMatch(o -> o.distanceTo(p) < COMPANY && Flashlight.isLit(o)) ? DIM : DARK;
        // Whoever sails alone is used to it
        if (alone && !others.isEmpty()) loss += ALONE;
        return loss > 0 ? -loss : alone ? RESTS / 2 : RESTS;
    }

    private static boolean seesHorror(ShipEntity ship, ServerPlayer p) {
        Haunting.Status it = ship.haunting().status();
        return it.drowned().at() != null && !it.drowned().isHidden() && Haunting.sees(ship, p, it.drowned().at().add(0, 1.2, 0), 12, 0.5)
            || it.cellar().at() != null && Haunting.sees(ship, p, it.cellar().middle(), 12, 0.5)
            || it.mergulhador().isHere() && !it.mergulhador().isCalm() && Haunting.sees(ship, p, it.mergulhador().at().add(0, 1.4, 0), 12, 0.5)
            || it.huge().isSeen() && Haunting.sees(ship, p, it.huge().at(), 90, 0.5);
    }

    void save(ValueOutput out) {
        out.store("minds", CODEC, Map.copyOf(minds));
    }

    void load(ValueInput in) {
        minds.clear();
        in.read("minds", CODEC).ifPresent(minds::putAll);
    }
}
