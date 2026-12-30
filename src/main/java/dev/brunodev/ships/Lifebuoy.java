package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Man overboard. A lifebuoy on a rope hangs at each rail: somebody throws it, whoever swims next to it holds on, and those aboard haul them in and up
 * the side. A ship under way tears it from their hands, and the sea is cold, tires them until they sink, and carries them into the screws. Runs on the server; clients get a {@link Status}.
 */
public final class Lifebuoy {
    /** What a click means with a buoy in one's hands, and while hanging on to one. */
    public static final BlockPos THROW = new BlockPos(0, -106, 0), PULL = new BlockPos(0, -107, 0);
    public static final String PART = "buoy";
    public static final int STOWED = 0, HELD = 1, OUT = 2;
    private static final SoundEvent CREAK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.wool.step")), THUMP = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.wool.fall")),
        CHOP = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.player.attack.crit"));
    private static final double ROPE = 28, GRAB = 1.4, THROWN = 0.85;
    /** How far one can walk with it. */
    private static final double LEASH = 14;
    /** Blocks per tick for each who hauls: an empty one, one with somebody on it, up the side, and what somebody on it can do alone. */
    private static final double EMPTY = 0.14, HEAVY = 0.07, UP = 0.045, ALONE = 0.035;
    /** Height over the deck from which they are over the rail, and how fast they slip down again when nobody hauls. */
    private static final double OVER = 1.9, SLIP = 0.03;
    /** Feet of whoever holds on, below it. */
    private static final double HANGS = 1.25;
    private static final int HOLD = 10, LANDING = 6, AGAIN = 40;
    /** Ticks in the water until somebody freezes. */
    public static final int COLD = 1200;
    private static final double FAR = 150;
    /** What a swimmer's strength, 100 at first, loses each tick: treading water, swimming, and swimming as fast as they can; and with every wave that breaks over them. */
    private static final float TREADS = 0.045f, SWIMS = 0.085f, SPRINTS = 0.19f, WAVE = 7;
    /** What a buoy gives back. */
    private static final float RESTS = 0.25f;
    /** A wave that high breaks over a swimmer: ticks they are under it, and until the next one can. */
    private static final double BREAKS = 0.75;
    public static final int UNDER = 14, CALM = 110;
    /** The screws: between them, in ship space; how far they pull, and how close is too close. */
    private static final Vec3 SCREWS = new Vec3(0, 1.1, -27);
    private static final double PULLS = 7.5, CUTS = 1.5;
    public static final ResourceKey<DamageType> CUT = ResourceKey.create(Registries.DAMAGE_TYPE, ShipsMod.id("propeller"));

    /** @param at in the world, when it is out */
    public record Ring(int state, int holder, Vec3 at) {}

    /** Somebody who holds on. @param at their feet, in ship space @param grip 0 to 100 */
    public record Clinger(int entity, int ring, int grip, Vec3 at) {}

    /** Somebody in the water. @param strength 100 to 0: from then on they sink @param cold 0 to 100: from then on it does harm */
    public record Swimmer(int entity, int strength, int cold) {}

    /** @param swimmers whoever is in the water, those who hold on included */
    public record Status(List<Ring> rings, List<Clinger> clingers, List<Swimmer> swimmers) {
        public static final Status NONE = new Status(List.of(new Ring(STOWED, -1, Vec3.ZERO), new Ring(STOWED, -1, Vec3.ZERO)), List.of(), List.of());

        public @Nullable Clinger of(int entity) {
            for (Clinger c : clingers) if (c.entity == entity) return c;
            return null;
        }

        public List<Integer> lost() {
            return swimmers.stream().map(Swimmer::entity).toList();
        }

        public @Nullable Swimmer swimmer(int entity) {
            for (Swimmer s : swimmers) if (s.entity == entity) return s;
            return null;
        }

        /** Which one this player has in their hands; -1: none. */
        public int heldBy(int entity) {
            for (int i = 0; i < rings.size(); i++) if (rings.get(i).state == HELD && rings.get(i).holder == entity) return i;
            return -1;
        }

        void write(RegistryFriendlyByteBuf buf) {
            for (Ring r : rings) {
                buf.writeByte(r.state);
                if (r.state == HELD) buf.writeVarInt(r.holder);
                if (r.state != OUT) continue;
                buf.writeDouble(r.at.x);
                buf.writeDouble(r.at.y);
                buf.writeDouble(r.at.z);
            }
            buf.writeByte(clingers.size());
            for (Clinger c : clingers) {
                buf.writeVarInt(c.entity);
                buf.writeByte(c.ring);
                buf.writeByte(c.grip);
                Slick.writeVec(buf, c.at);
            }
            buf.writeByte(swimmers.size());
            for (Swimmer s : swimmers) {
                buf.writeVarInt(s.entity);
                buf.writeByte(s.strength);
                buf.writeByte(s.cold);
            }
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            List<Ring> rings = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int state = buf.readByte(), holder = state == HELD ? buf.readVarInt() : -1;
                rings.add(new Ring(state, holder, state == OUT ? new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()) : Vec3.ZERO));
            }
            List<Clinger> clingers = new ArrayList<>();
            for (int i = buf.readByte(); i > 0; i--) clingers.add(new Clinger(buf.readVarInt(), buf.readByte(), buf.readByte(), Slick.readVec(buf)));
            List<Swimmer> swimmers = new ArrayList<>();
            for (int i = buf.readByte(); i > 0; i--) swimmers.add(new Swimmer(buf.readVarInt(), buf.readByte(), buf.readByte()));
            return new Status(rings, clingers, swimmers);
        }
    }

    private static final class Buoy {
        private int state = STOWED, holder = -1;
        private Vec3 at = Vec3.ZERO, speed = Vec3.ZERO;
        /** Where it lies on the ship, in ship space. */
        private @Nullable Vec3 aboard;
        private boolean wet;
        /** How high up the side, in ship space; NaN while it is not at the side. */
        private double lift = Double.NaN;

        void stow() {
            state = STOWED;
            holder = -1;
            aboard = null;
            lift = Double.NaN;
        }
    }

    private static final class Grip {
        private final int ring;
        private float left = 100;
        private int landing;
        private Vec3 at = Vec3.ZERO;

        Grip(int ring) {
            this.ring = ring;
        }
    }

    private static final class Lost {
        private float cold, strength = 100;
        private int dry, calm;
        private @Nullable Vec3 was;
    }

    private record Pull(int ring, int until) {}

    private final Buoy[] buoys = {new Buoy(), new Buoy()};
    private final Map<Integer, Grip> grips = new TreeMap<>();
    private final Map<Integer, Lost> lost = new TreeMap<>();
    private final Map<Integer, Pull> pulls = new HashMap<>();
    /** When each was last aboard, and from when on they may hold on again. */
    private final Map<Integer, Integer> seen = new HashMap<>(), again = new HashMap<>();
    private int time;

    public Status status() {
        List<Ring> rings = new ArrayList<>();
        for (Buoy b : buoys) rings.add(new Ring(b.state, b.holder, b.state == OUT ? b.at : Vec3.ZERO));
        return new Status(rings, grips.entrySet().stream().map(e -> new Clinger(e.getKey(), e.getValue().ring, (int) e.getValue().left, e.getValue().at)).toList(), lost.entrySet().stream().map(e -> new Swimmer(e.getKey(), Mth.ceil(e.getValue().strength), Math.round(e.getValue().cold * 100 / COLD))).toList());
    }

    public boolean has(int id) {
        return grips.containsKey(id);
    }

    /** Which of them that part of the ship is; -1: none. */
    public static int rack(@Nullable String part) {
        return part != null && part.startsWith(PART) ? part.charAt(PART.length()) - '0' : -1;
    }

    /** Where it comes up the side, at the waterline. */
    static Vec3 foot(int i) {
        ShipModel.P at = ShipModel.buoyAt(i);
        return new Vec3(Math.signum(at.x()) * (ShipModel.halfWidth(at.z(), ShipModel.DECK) + 0.75), ShipModel.DRAFT, at.z());
    }

    private static Vec3 rack(int i) {
        ShipModel.P at = ShipModel.buoyAt(i);
        return new Vec3(at.x(), at.y(), at.z());
    }

    /** For tests: how cold somebody in the water is, in ticks. */
    public void chill(int id, float cold) {
        if (lost.containsKey(id)) lost.get(id).cold = cold;
    }

    /** The same for how strong they still are. */
    public void tire(int id, float strength) {
        if (lost.containsKey(id)) lost.get(id).strength = strength;
    }

    /** Something pulls at whoever holds on. */
    void tear(int id, float much) {
        if (has(id)) grips.get(id).left -= much;
    }

    /** Does a wave break over whoever swims here? */
    public static boolean breaks(Level level, Vec3 at) {
        Sea.Wave wave = Sea.at(level, at, 1);
        return wave != null && wave.rise() > BREAKS && at.y > wave.flat() + wave.rise() - 2.2;
    }

    /** Which way the screws pull at whoever is there, in blocks per tick; null when they do not. */
    public static @Nullable Vec3 suction(ShipEntity ship, Vec3 at) {
        if (Math.abs(ship.speed()) < 0.03 || ship.throttle() == 0 || !ship.isNear(at)) return null;
        Vec3 way = SCREWS.subtract(ship.pose().toLocal(at.add(0, 0.9, 0)));
        double far = way.length();
        return far > PULLS || far < 0.1 ? null : ship.pose().rotate(way.scale(0.13 * (1.2 - far / PULLS) / far));
    }

    void renew(ShipEntity ship) {
        for (int id : List.copyOf(grips.keySet())) free(ship, id);
        for (Buoy b : buoys) b.stow();
        lost.clear();
    }

    // ---- what people do ----

    /** @return whether that click was for a lifebuoy */
    boolean use(ServerLevel level, ShipEntity ship, ServerPlayer player, BlockPos block, @Nullable String part, boolean first) {
        int id = player.getId(), mine = -1, rack = rack(part);
        for (int i = 0; i < 2; i++) if (buoys[i].state == HELD && buoys[i].holder == id) mine = i;
        if (block.equals(THROW)) {
            if (first && mine >= 0) toss(level, ship, player, mine);
            return true;
        }
        if (rack < 0) return false;
        Buoy b = buoys[rack];
        if (b.state == OUT) pulls.put(id, new Pull(rack, time + HOLD));
        else if (first && b.state == STOWED && mine < 0) {
            b.state = HELD;
            b.holder = id;
            FishingNet.sound(level, ship, block, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1);
        } else if (first && mine == rack) {
            b.stow();
            FishingNet.sound(level, ship, block, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1);
        }
        return true;
    }

    /** Hand over hand along the rope. */
    public void pull(ServerPlayer player) {
        Grip grip = grips.get(player.getId());
        if (grip != null) pulls.put(player.getId(), new Pull(grip.ring, time + HOLD));
    }

    private void toss(ServerLevel level, ShipEntity ship, ServerPlayer player, int i) {
        Vec3 eye = ship.riders().get(player.getId()).local.add(0, player.getEyeHeight(), 0), look = player.getViewVector(1), from = eye.add(ship.pose().unrotate(look).scale(0.5));
        if (ShipShape.get().clear(eye, from) < 1) return;
        launch(ship, buoys[i], from, look.scale(THROWN).add(0, 0.12, 0).add(ship.velocityAt(from)));
        level.playSound(null, player, SoundEvents.FISHING_BOBBER_THROW, net.minecraft.sounds.SoundSource.PLAYERS, 1, 0.6f);
    }

    private static void launch(ShipEntity ship, Buoy b, Vec3 from, Vec3 speed) {
        b.stow();
        b.state = OUT;
        b.at = ship.pose().toWorld(from);
        b.speed = speed;
        b.wet = false;
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        pulls.values().removeIf(p -> time >= p.until);
        for (int i = 0; i < 2; i++) {
            Buoy b = buoys[i];
            if (b.state == HELD) held(level, ship, b, i);
            if (b.state == OUT) out(level, ship, b, i);
        }
        lookOut(level, ship);
        for (int id : List.copyOf(grips.keySet())) hold(level, ship, id);
    }

    private void held(ServerLevel level, ShipEntity ship, Buoy b, int i) {
        Rider rider = ship.riders().get(b.holder);
        if (rider == null || !(level.getEntity(b.holder) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) b.stow();
        else if (rider.local.distanceTo(rack(i)) > LEASH) {
            Catch.tell(player, "A corda da boia não chega até aqui");
            b.stow();
        } else if (ship.isDown(b.holder) || ship.isCaught(b.holder)) launch(ship, b, rider.local.add(0, 1, 0), new Vec3(0, 0.1, 0).add(ship.velocityAt(rider.local)));
    }

    private void out(ServerLevel level, ShipEntity ship, Buoy b, int i) {
        ShipPose pose = ship.pose();
        int hands = 0, own = 0;
        for (Map.Entry<Integer, Pull> e : pulls.entrySet()) {
            if (e.getValue().ring != i) continue;
            if (has(e.getKey())) own++;
            else if (ship.riders().containsKey(e.getKey()) && !ship.isDown(e.getKey())) hands++;
        }
        boolean heavy = grips.values().stream().anyMatch(g -> g.ring == i && g.landing == 0);
        if (hands + own > 0 && time % 12 == 0) FishingNet.sound(level, ship, BlockPos.containing(rack(i)), CREAK, 0.8f);
        if (b.aboard != null) {
            // Back over the deck
            Vec3 way = rack(i).subtract(b.aboard);
            if (hands > 0) b.aboard = b.aboard.add(way.scale(Math.min(1, 0.6 / Math.max(way.length(), 0.01))));
            b.at = pose.toWorld(b.aboard);
            if (hands > 0 && way.length() < 0.7) b.stow();
            return;
        }
        Vec3 foot = foot(i);
        if (!Double.isNaN(b.lift)) {
            b.lift += hands + own > 0 ? UP * hands * (heavy ? 1 : 3) + ALONE * own : -SLIP;
            b.at = pose.toWorld(new Vec3(foot.x, b.lift, foot.z));
            if (b.lift >= ShipModel.DECK + OVER) {
                land(level, ship, i);
                return;
            }
            double water = surface(level, b.at);
            if (Double.isNaN(water) || b.at.y > water) return;
            b.lift = Double.NaN;   // back in the sea
        }
        Vec3 before = b.at;
        if (!b.wet) {
            fly(level, ship, b);
            if (b.aboard != null) return;
        } else {
            double water = surface(level, b.at);
            if (Double.isNaN(water)) water = b.at.y;
            b.speed = b.speed.multiply(0.9, 0, 0.9);
            b.at = new Vec3(b.at.x + b.speed.x, Mth.lerp(0.5, b.at.y, water), b.at.z + b.speed.z);
        }
        Vec3 l = pose.toLocal(b.at);
        // The rope is only so long: from there on the ship tows it
        Vec3 off = l.subtract(foot).multiply(1, 0, 1);
        if (off.length() > ROPE) l = new Vec3(foot.x, l.y, foot.z).add(off.scale(ROPE / off.length()));
        if (b.wet) {
            double rate = (heavy ? HEAVY : EMPTY) * hands + ALONE * own;
            if (rate > 0) {
                // Around the bow or the stern, if it drifted to the other side
                Vec3 goal = l.x * foot.x >= 0 ? foot : new Vec3(foot.x * 0.2, foot.y, l.z > 0 ? ShipModel.BOW + 2 : ShipModel.STERN - 2);
                Vec3 way = goal.subtract(l).multiply(1, 0, 1);
                if (way.length() > 0.01) l = l.add(way.scale(Math.min(1, rate / way.length())));
            }
            double hull = ShipModel.halfWidth(l.z, ShipModel.DRAFT);
            if (hull > 0 && Math.abs(l.x) < hull + 0.55) l = new Vec3(Math.copySign(hull + 0.55, l.x), l.y, l.z);
            if (rate > 0 && l.subtract(foot).horizontalDistance() < 0.6) b.lift = l.y;
        }
        b.at = pose.toWorld(l);
        double torn = b.at.subtract(before).horizontalDistance();
        for (Grip g : grips.values()) {
            if (g.ring != i || g.landing > 0) continue;
            g.left = Math.min(100, g.left + (torn > 0.15 ? (float) -torn * 6 : ship.isShaken() ? -0.3f : 0.4f));
        }
    }

    private void fly(ServerLevel level, ShipEntity ship, Buoy b) {
        ShipPose pose = ship.pose();
        b.speed = b.speed.scale(0.99).add(0, -0.05, 0);
        Vec3 to = b.at.add(b.speed), from = pose.toLocal(b.at), l = pose.toLocal(to);
        double free = ShipShape.get().clear(from, l);
        if (free < 1) {
            Vec3 hit = from.lerp(l, Math.max(0, free - 0.05));
            double floor = ShipModel.deckAt(hit.z);
            if (Math.abs(hit.x) < ShipModel.halfWidth(hit.z, floor) - 0.1 && hit.y > floor - 0.5) {
                b.aboard = new Vec3(hit.x, b.speed.y < 0 && hit.y > floor + 0.2 && ShipShape.get().clear(hit, hit.add(0, -0.3, 0)) < 1 ? hit.y : floor + 0.12, hit.z);
                b.at = pose.toWorld(b.aboard);
                FishingNet.sound(level, ship, BlockPos.containing(b.aboard), THUMP, 1);
                return;
            }
            // Against the side: down along it
            b.speed = new Vec3(0, Math.min(b.speed.y, 0), 0);
            to = b.at.add(0, b.speed.y, 0);
        }
        BlockPos in = BlockPos.containing(to);
        if (!level.getBlockState(in).getCollisionShape(level, in).isEmpty()) {
            b.speed = Vec3.ZERO;   // on land, or on the ice
            return;
        }
        b.at = to;
        double water = surface(level, to);
        if (Double.isNaN(water) || to.y > water) return;
        b.wet = true;
        b.speed = b.speed.multiply(0.3, 0, 0.3);
        level.playSound(null, to.x, to.y, to.z, SoundEvents.FISHING_BOBBER_SPLASH, net.minecraft.sounds.SoundSource.NEUTRAL, 1.5f, 0.6f);
    }

    /** Height of the water here, waves and all; NaN when there is none close by. */
    static double surface(ServerLevel level, Vec3 at) {
        Sea.Wave wave = Sea.at(level, at, 1);
        if (wave != null) return wave.flat() + wave.rise();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Mth.floor(at.y) + 2; y > at.y - 9; y--) {
            if (level.getFluidState(pos.set(Mth.floor(at.x), y, Mth.floor(at.z))).is(FluidTags.WATER)) return y + 8 / 9.0;
        }
        return Double.NaN;
    }

    /** Over the rail. */
    private void land(ServerLevel level, ShipEntity ship, int i) {
        Vec3 deck = new Vec3(rack(i).x - Math.signum(rack(i).x) * 1.1, ShipModel.DECK, rack(i).z);
        for (Map.Entry<Integer, Grip> e : grips.entrySet()) {
            if (e.getValue().ring != i) continue;
            e.getValue().landing = LANDING;   // long enough for their own computer to notice
            e.getValue().at = deck;
            if (level.getEntity(e.getKey()) instanceof ServerPlayer player) tellAll(level, ship, player.getName().getString() + " ESTÁ A SALVO!");
        }
        buoys[i].stow();
        FishingNet.sound(level, ship, BlockPos.containing(deck), SoundEvents.PLAYER_SPLASH, 1);
    }

    private void hold(ServerLevel level, ShipEntity ship, int id) {
        Grip g = grips.get(id);
        if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || player.getAbilities().flying) {
            grips.remove(id);
            return;
        }
        if (g.landing == 0) {
            if (buoys[g.ring].state != OUT || g.left <= 0 || player.isShiftKeyDown()) {
                if (g.left <= 0) Catch.tell(player, "A boia escapou das suas mãos!");
                free(ship, id);
                return;
            }
            // Around it, when there are several
            int n = 0;
            for (Map.Entry<Integer, Grip> e : grips.entrySet()) if (e.getKey() < id && e.getValue().ring == g.ring) n++;
            double a = n * 2.1 + (foot(g.ring).x > 0 ? 0 : Math.PI);
            g.at = ship.pose().toLocal(buoys[g.ring].at).add(0.45 * Math.cos(a), -HANGS, 0.45 * Math.sin(a));
        }
        Rider rider = ship.riders().computeIfAbsent(id, k -> new Rider(g.at, player.position()));
        rider.local = g.at;
        if (g.landing > 0 && --g.landing == 0) {
            grips.remove(id);
            lost.remove(id);
        }
    }

    private void free(ShipEntity ship, int id) {
        grips.remove(id);
        again.put(id, time + AGAIN);
        if (ship.level().getEntity(id) instanceof ServerPlayer player) ship.unseat(player);
    }

    // ---- those in the water ----

    private void lookOut(ServerLevel level, ShipEntity ship) {
        for (int id : ship.riders().keySet()) if (!has(id)) seen.put(id, time);
        lost.keySet().removeIf(id -> !(level.getEntity(id) instanceof ServerPlayer));
        for (ServerPlayer player : level.players()) {
            int id = player.getId();
            Lost it = lost.get(id);
            boolean aboard = !has(id) && Ships.of(player) != null, far = player.distanceToSqr(ship) > FAR * FAR;
            if (aboard || far || !player.isAlive() || player.isSpectator() || player.getAbilities().flying || ship.contract().isDocked() && !has(id)) {
                lost.remove(id);
                continue;
            }
            if (player.isInWater() && !ship.isCaught(id)) grab(level, ship, player);
            if (it == null) {
                if (!player.isInWater() || time - seen.getOrDefault(id, -1000) > 200) continue;
                lost.put(id, it = new Lost());
                tellAll(level, ship, "HOMEM AO MAR! " + player.getName().getString().toUpperCase(java.util.Locale.ROOT) + " CAIU NA ÁGUA!");
                FishingNet.sound(level, ship, ShipShape.HELM, SoundEvents.BELL_BLOCK, 3);
            }
            it.dry = player.isInWater() ? 0 : it.dry + 1;
            if (it.dry > 60) lost.remove(id);
            else if (has(id)) it.strength = Math.min(100, it.strength + RESTS);
            else if (it.dry == 0) {
                it.cold = Math.min(COLD, it.cold + 1);
                tire(level, ship, player, it);
            }
            // The game does the rest: frost before the eyes, shivers, and in the end harm. It thaws 2 each tick
            if (it.cold > COLD / 3f) player.setTicksFrozen(Math.max(player.getTicksFrozen(), Math.round(it.cold / COLD * player.getTicksRequiredToFreeze()) + 3));
        }
    }

    /** The sea wears them down, and the screws are worse. */
    private void tire(ServerLevel level, ShipEntity ship, ServerPlayer player, Lost it) {
        if (player.getAbilities().invulnerable) return;
        Vec3 at = player.position();
        double moved = it.was == null ? 0 : at.subtract(it.was).horizontalDistance();
        it.was = at;
        // Whoever is stiff with cold tires twice as fast
        float loss = (player.isSprinting() ? SPRINTS : moved > 0.03 ? SWIMS : TREADS) * (1 + it.cold / COLD);
        if (it.calm > 0) it.calm--;
        else if (breaks(level, at)) {
            it.calm = CALM;
            loss += WAVE;
        }
        boolean strong = it.strength > 0;
        it.strength = Math.max(0, it.strength - loss);
        if (strong && it.strength == 0) tellAll(level, ship, player.getName().getString().toUpperCase(java.util.Locale.ROOT) + " ESTÁ AFUNDANDO!");
        if (suction(ship, at) == null) return;
        Vec3 l = ship.pose().toLocal(at);
        if (l.y > SCREWS.y + 1 || l.y + 1.8 < SCREWS.y - 1 || Math.abs(l.z - SCREWS.z) > 1.2 || Math.abs(l.x) > 1.6 + CUTS) return;
        if (player.hurtServer(level, new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(CUT)), 8)) {
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, at.x, at.y + 1, at.z, 10, 0.4, 0.4, 0.4, 0.1);
            level.playSound(null, player, CHOP, net.minecraft.sounds.SoundSource.PLAYERS, 2, 0.6f);
            ship.sway(0.15f);
            tellAll(level, ship, player.getName().getString().toUpperCase(java.util.Locale.ROOT) + " ESTÁ NA HÉLICE!");
        }
    }

    private void grab(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        int id = player.getId();
        if (player.isPassenger() || player.isShiftKeyDown() || time < again.getOrDefault(id, 0)) return;
        for (int i = 0; i < 2; i++) {
            Buoy b = buoys[i];
            Vec3 off = b.at.subtract(player.position());
            if (b.state != OUT || !b.wet || b.aboard != null || off.horizontalDistance() > GRAB || off.y < -0.8 || off.y > 4.5) continue;
            grips.put(id, new Grip(i));
            ship.standUp(id);
            level.playSound(null, player, SoundEvents.PLAYER_SPLASH, net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 1);
            tellAll(level, ship, player.getName().getString() + " AGARROU A BOIA!");
            return;
        }
    }

    private static void tellAll(ServerLevel level, ShipEntity ship, String text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, text);
    }
}
