package dev.brunodev.ships;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Fire aboard: from a pan that nobody watches, an engine that nobody mends, or the wrong breaker. It goes from place to place over the floor, but not through a shut door, wears down
 * what stands in it, roasts the catch, and fills the rooms with smoke, which hangs under the ceiling: whoever crouches sees and breathes. Two extinguishers put it out fast and run dry;
 * the mop does it slowly, and the sea on deck for nothing. Runs on the server; clients get a {@link Status}.
 */
public final class Fogo {
    /** What a click with an extinguisher in hand names, or with the mop on a flame. */
    public static final BlockPos IT = new BlockPos(0, -120, 0);
    public static final String HOOK = "extinguisher";
    /** Puffs in an extinguisher: some ten seconds of it. */
    public static final int PUFFS = 40;
    public static final double REACH = 6, MOP_REACH = 3.2;
    private static final double CONE = 0.88;
    private static final int MOST = 22;
    /** Rooms that fill with smoke: the six below, see Lamps, and the three floors of the house. */
    public static final int ROOMS = 9;
    /** What a flame grows per tick, and what one puff, or one stroke of the mop, takes from it. */
    private static final float GROWTH = 0.006f, PUFF = 0.3f, STROKE = 0.13f, OUT = 0.1f;
    /** Ticks between two new flames for each of those that burn well, of which no more than four count. */
    private static final float SPREAD = 300;
    /** Ticks a broken engine may smolder before it can catch fire. */
    private static final int SMOLDERS = 1500;
    /** The smoke chokes from there on, and hangs down to this height over the floor. */
    public static final float CHOKES = 0.5f;
    public static final double CLEAR = 1.4;

    /** @param at on the floor @param size 0 to 1 */
    public record Flame(Vec3 at, float size) {
        Vec3 heart() {
            return at.add(0, 0.15 + 0.35 * size, 0);
        }
    }

    /** @param smoke 0 to 100 for each room @param hooks what is left in the extinguisher on each hook, -1 for none */
    public record Status(List<Flame> flames, List<Integer> smoke, List<Integer> hooks) {
        public static final Status NONE = new Status(List.of(), java.util.Collections.nCopies(ROOMS, 0), List.of(PUFFS, PUFFS));

        public boolean burns() {
            return !flames.isEmpty();
        }

        /** 0 to 1 at this place of the ship. */
        public float smokeAt(Vec3 l) {
            int room = room(l);
            return room < 0 ? 0 : smoke.get(room) / 100f;
        }

        /** Where most of it is. */
        public String place() {
            return Fogo.place(flames);
        }

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeByte(flames.size());
            for (Flame f : flames) {
                Slick.writeVec(buf, f.at);
                buf.writeFloat(f.size);
            }
            for (int s : smoke) buf.writeByte(s);
            for (int h : hooks) buf.writeByte(h);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            List<Flame> flames = new ArrayList<>();
            for (int i = buf.readByte(); i > 0; i--) flames.add(new Flame(Slick.readVec(buf), buf.readFloat()));
            List<Integer> smoke = new ArrayList<>(), hooks = new ArrayList<>();
            for (int i = 0; i < ROOMS; i++) smoke.add((int) buf.readByte());
            for (int i = 0; i < ShipModel.EXTINGUISHERS.size(); i++) hooks.add((int) buf.readByte());
            return new Status(flames, smoke, hooks);
        }
    }

    private final List<Flame> flames = new ArrayList<>();
    private final float[] smoke = new float[ROOMS];
    private final int[] hooks = {PUFFS, PUFFS};
    /** How long each machine has stood in it, and each engine has smoldered. */
    private final int[] heat = new int[Machinery.COUNT], smolder = new int[Machinery.ELECTRICITY];
    private final Map<Integer, Integer> puffed = new HashMap<>();
    private int time;
    private boolean told;
    /** For tests: nothing catches fire by itself. */
    public boolean calm;

    public Status status() {
        List<Integer> thick = new ArrayList<>();
        for (float s : smoke) thick.add(Math.round(s * 100));
        return new Status(List.copyOf(flames), thick, List.of(hooks[0], hooks[1]));
    }

    public List<Flame> flames() {
        return flames;
    }

    public boolean burns() {
        return !flames.isEmpty();
    }

    /** Has the alarm noticed? */
    boolean isKnown() {
        return told && burns();
    }

    public static int room(Vec3 l) {
        int below = Lamps.room(l.x, l.y, l.z);
        if (below >= 0) return below;
        if (l.y < ShipModel.DECK - 0.2 || !ShipModel.indoors(l.x, Math.max(l.y, ShipModel.DECK), l.z)) return -1;
        return l.y < ShipModel.CABINS - 0.15 ? 6 : l.y < ShipModel.BRIDGE - 0.15 ? 7 : 8;
    }

    static String place(List<Flame> flames) {
        int[] n = new int[ROOMS + 2];
        for (Flame f : flames) {
            int room = room(f.at.add(0, 0.5, 0));
            n[room < 0 ? ROOMS : room == 6 && f.at.x < -0.7 && f.at.z > -17 ? ROOMS + 1 : room]++;
        }
        int most = 0;
        for (int i = 1; i < n.length; i++) if (n[i] > n[most]) most = i;
        return switch (most) {
            case 0 -> "NA CASA DE MÁQUINAS";
            case 1 -> "NA SALA DOS FILTROS";
            case 2 -> "NO PORÃO";
            case 3 -> "NO CORREDOR DAS MÁQUINAS";
            case 4 -> "NA SALA ELÉTRICA";
            case 5 -> "NA FÁBRICA DE PEIXE";
            case 6 -> "NA CASA";
            case 7 -> "NAS CABINES";
            case 8 -> "NA PONTE";
            case ROOMS + 1 -> "NA COZINHA";
            default -> "NO CONVÉS";
        };
    }

    /** Something catches fire here, or as near to it as there is floor. @return whether it did */
    public boolean start(ServerLevel level, ShipEntity ship, Vec3 near) {
        Floor floor = Floor.of(near);
        Vec3 on = new Vec3(near.x, floor.height(), near.z), at = floor.snap(on);
        if (at == on || flames.size() >= MOST || isDrowned(ship, at)) return false;
        flames.add(new Flame(at, 0.35f));
        FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.FIRECHARGE_USE, 1);
        if (flames.size() == 1) {
            told = false;
        }
        return true;
    }

    /** A spark from the switchboard, now and then. */
    void spark(ServerLevel level, ShipEntity ship, Vec3 at) {
        if (!calm && !burns() && ship.trouble().isOn() && level.getRandom().nextFloat() < 0.25f) start(level, ship, at);
    }

    /** Dinner is lost, and that is not the worst of it. */
    boolean pan(ServerLevel level, ShipEntity ship, Vec3 at) {
        return !calm && !ship.trouble().isPeaceful() && start(level, ship, at);
    }

    private static boolean isDrowned(ShipEntity ship, Vec3 at) {
        return at.y < ShipModel.LOWER + 0.5 && ship.leaks().level() > 0.12f;
    }

    // ---- hands ----

    /** Which hook this part is; -1: another part. */
    public static int hook(@Nullable String part) {
        return part != null && part.startsWith(HOOK) ? part.charAt(HOOK.length()) - '0' : -1;
    }

    public static int left(ItemStack stack) {
        return PUFFS - stack.getDamageValue();
    }

    /** From the hook right into the hand, whatever was in that; back onto it only crouched, or the first try of it would hang it up again. */
    void take(ServerLevel level, ShipEntity ship, ServerPlayer player, int hook) {
        ItemStack hand = player.getMainHandItem();
        if (hooks[hook] < 0) {
            if (!hand.is(ShipsMod.EXTINGUISHER)) return;
            if (!player.isShiftKeyDown()) {
                use(level, ship, player);
                return;
            }
            hooks[hook] = left(hand);
            hand.shrink(1);
        } else {
            if (hand.is(ShipsMod.EXTINGUISHER)) {
                use(level, ship, player);
                return;
            }
            ItemStack it = new ItemStack(ShipsMod.EXTINGUISHER.get());
            it.setDamageValue(PUFFS - hooks[hook]);
            ItemStack before = hand.copy();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, it);
            if (!before.isEmpty()) player.getInventory().placeItemBackInInventory(before, net.minecraft.util.Prediction.SERVER_ONLY);
            hooks[hook] = -1;
        }
        FishingNet.sound(level, ship, ShipShape.get().part(HOOK + hook), SoundEvents.IRON_TRAPDOOR_OPEN, 0.6f);
    }

    /** The flame someone looks at, or -1. */
    public static int aim(List<Flame> flames, Vec3 eye, Vec3 look, double reach) {
        int best = -1;
        double least = reach;
        for (int i = 0; i < flames.size(); i++) {
            double far = flames.get(i).heart().distanceTo(eye);
            if (far >= least || !isIn(flames.get(i).heart(), eye, look, reach, CONE)) continue;
            least = far;
            best = i;
        }
        return best;
    }

    private static boolean isIn(Vec3 at, Vec3 eye, Vec3 look, double reach, double cone) {
        Vec3 way = at.subtract(eye);
        double far = way.length();
        return far < reach && way.dot(look) > far * cone && ShipShape.get().clear(eye, at) > 0.9;
    }

    /** Comes again and again while the button is down. */
    void use(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || time - puffed.getOrDefault(player.getId(), -99) < 3) return;
        puffed.put(player.getId(), time);
        ItemStack hand = player.getMainHandItem();
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1));
        if (hand.is(ShipsMod.MOP)) {
            int i = aim(flames, eye, look, MOP_REACH);
            if (i < 0) return;
            FishingNet.sound(level, ship, BlockPos.containing(flames.get(i).at), SoundEvents.FIRE_EXTINGUISH, 0.25f);
            weaken(level, ship, player, i, STROKE);
            return;
        }
        if (!hand.is(ShipsMod.EXTINGUISHER)) return;
        if (left(hand) <= 0) {
            FishingNet.sound(level, ship, BlockPos.containing(eye), SoundEvents.DISPENSER_FAIL, 0.7f);
            Catch.tell(player, "Vazio");
            return;
        }
        hand.setDamageValue(hand.getDamageValue() + 1);
        FishingNet.sound(level, ship, BlockPos.containing(eye), SoundEvents.FIRE_EXTINGUISH, 0.5f);
        RandomSource random = level.getRandom();
        Vec3 from = ship.pose().toWorld(eye.add(look.scale(0.6)).add(0, -0.35, 0)), out = ship.pose().rotate(look);
        for (int i = 0; i < 9; i++) level.sendParticles(ParticleTypes.CLOUD, from.x, from.y, from.z, 0, out.x + random.nextGaussian() * 0.12, out.y + random.nextGaussian() * 0.12, out.z + random.nextGaussian() * 0.12, 0.45);
        for (int i = flames.size() - 1; i >= 0; i--) if (isIn(flames.get(i).heart(), eye, look, REACH, CONE)) weaken(level, ship, player, i, PUFF);
        // Whoever burns is glad of it, whoever does not gets it all the same
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (id == player.getId() || !(level.getEntity(id) instanceof ServerPlayer mate) || !isIn(ship.riders().get(id).local.add(0, 1, 0), eye, look, REACH - 1, CONE)) continue;
            if (mate.isOnFire()) {
                mate.clearFire();
                Catch.tell(player, "Você apagou " + mate.getName().getString() + "!");
            }
            mate.push(out.x * 0.12, 0, out.z * 0.12);
            mate.syncVelocity = true;
        }
    }

    private void weaken(ServerLevel level, ShipEntity ship, ServerPlayer player, int i, float by) {
        Flame f = flames.get(i);
        if (f.size - by > OUT) {
            flames.set(i, new Flame(f.at, f.size - by));
            return;
        }
        douse(level, ship, i);
        if (!burns()) Haunting.tellAll(level, ship, "FOGO APAGADO!");
    }

    private void douse(ServerLevel level, ShipEntity ship, int i) {
        Flame f = flames.remove(i);
        FishingNet.sound(level, ship, BlockPos.containing(f.at), SoundEvents.FIRE_EXTINGUISH, 0.8f);
        Machinery.particles(level, ship, f.at.add(0, 0.3, 0), false);
    }

    /** The sea comes over the deck. */
    void soak(ServerLevel level, ShipEntity ship) {
        for (int i = flames.size() - 1; i >= 0; i--) if (flames.get(i).at.y >= ShipModel.DECK - 0.1 && room(flames.get(i).at.add(0, 0.5, 0)) < 0) douse(level, ship, i);
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        refill(level, ship);
        float[] fed = new float[ROOMS];
        for (Flame f : flames) {
            int room = room(f.at.add(0, 0.5, 0));
            if (room >= 0) fed[room] += f.size;
        }
        for (int i = 0; i < ROOMS; i++) smoke[i] = Math.clamp(smoke[i] + (fed[i] > 0 ? fed[i] * 0.001f - 0.0006f : -0.002f), 0, 1);
        if (ship.crew() == 0) return;   // it waits for them
        smolder(level, ship);
        if (!burns()) {
            java.util.Arrays.fill(heat, 0);
            choke(level, ship);
            return;
        }
        if (!told && (flames.size() >= 3 || flames.getFirst().size >= 1)) {
            told = true;
            FishingNet.sound(level, ship, ShipShape.HELM, SoundEvents.BELL_BLOCK, 2);
        }
        flames.replaceAll(f -> new Flame(f.at, Math.min(1, f.size + GROWTH)));
        for (int i = flames.size() - 1; i >= 0; i--) if (isDrowned(ship, flames.get(i).at)) douse(level, ship, i);
        spread(level, ship);
        if (time % 20 == 0) devour(level, ship);
        burn(level, ship);
        choke(level, ship);
    }

    /** Full ones on every hook, back at the pier. */
    private void refill(ServerLevel level, ShipEntity ship) {
        if (time % 100 != 0 || !ship.isMoored()) return;
        for (int i = 0; i < hooks.length; i++) {
            if (hooks[i] >= 0 || ship.riders().keySet().stream().noneMatch(id -> level.getEntity(id) instanceof ServerPlayer p && p.getInventory().contains(s -> s.is(ShipsMod.EXTINGUISHER)))) hooks[i] = PUFFS;
        }
    }

    /** An engine that is left broken gets hot. */
    private void smolder(ServerLevel level, ShipEntity ship) {
        for (int i = 0; i < smolder.length; i++) {
            smolder[i] = ship.machinery().isBroken(i) ? smolder[i] + 1 : 0;
            if (smolder[i] > SMOLDERS && !calm && !burns() && ship.trouble().isOn() && level.getRandom().nextInt(900) == 0 && start(level, ship, Vec3.atCenterOf(ShipShape.get().part("engine" + i)))) smolder[i] = 0;
        }
    }

    private void spread(ServerLevel level, ShipEntity ship) {
        RandomSource random = level.getRandom();
        List<Flame> strong = flames.stream().filter(f -> f.size > 0.6f).toList();
        if (strong.isEmpty() || flames.size() >= MOST || random.nextFloat() >= Math.min(strong.size(), 4) / SPREAD) return;
        Flame from = strong.get(random.nextInt(strong.size()));
        if (room(from.at.add(0, 0.5, 0)) < 0 && random.nextFloat() < 0.6f) return;   // wet iron and wind
        Floor floor = Floor.of(from.at);
        // One that burns in a corner tries more than one way
        for (int k = 0; k < 6; k++) {
            double a = random.nextDouble() * 2 * Math.PI, r = 0.8 + 0.4 * random.nextDouble();
            Vec3 at = floor.snap(from.at.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            if (at.distanceTo(from.at) > 1.5 || flames.stream().anyMatch(f -> f.at.distanceTo(at) < 0.65) || !isOpen(ship, from.at, at)) continue;
            if (ship.slick().spots().stream().anyMatch(s -> s.kind() == Slick.WATER && s.isUnder(at))) continue;
            flames.add(new Flame(at, 0.2f));
            FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.FLINTANDSTEEL_USE, 0.4f);
            return;
        }
    }

    /** Neither a wall nor a shut door between them. */
    private static boolean isOpen(ShipEntity ship, Vec3 a, Vec3 b) {
        Vec3 up = new Vec3(0, 0.5, 0);
        if (ShipShape.get().clear(a.add(up), b.add(up)) < 1) return false;
        for (int i = 0; i <= 8; i++) {
            Vec3 p = a.lerp(b, i / 8.0).add(up);
            if (Doors.shutAt(ship.doors().bits(), new AABB(p, p).inflate(0.1)) >= 0) return false;
        }
        return true;
    }

    /** Machines wear out in it and give up after half a minute; the fish in the tank is done sooner than that. */
    private void devour(ServerLevel level, ShipEntity ship) {
        for (int i = 0; i < Machinery.COUNT; i++) {
            Vec3 at = Vec3.atCenterOf(Machinery.place(i));
            boolean in = flames.stream().anyMatch(f -> f.at.subtract(at).horizontalDistance() < 2.3 && Math.abs(f.at.y - at.y) < 2);
            heat[i] = in ? heat[i] + 20 : 0;
            if (!in || ship.machinery().isBroken(i)) continue;
            ship.machinery().setCondition(i, Math.max(0, ship.machinery().condition(i) - 0.02f));
            if (heat[i] >= 600) ship.machinery().breakDown(level, ship, i);
        }
        Vec3 tank = Vec3.atCenterOf(ShipShape.CRATE);
        if (time % 100 != 0 || ship.cargo() == 0 || flames.stream().noneMatch(f -> f.at.subtract(tank).horizontalDistance() < 3.5 && Math.abs(f.at.y - tank.y) < 2)) return;
        ship.stow(-1);
    }

    private void burn(ServerLevel level, ShipEntity ship) {
        if (time % 10 != 0) return;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive()) continue;
            Vec3 l = ship.riders().get(id).local;
            if (flames.stream().noneMatch(f -> l.subtract(f.at).horizontalDistance() < 0.3 + 0.35 * f.size && l.y > f.at.y - 0.6 && l.y < f.at.y + f.size)) continue;
            player.igniteForTicks(50);
            player.hurtServer(level, level.damageSources().inFire(), 2);
        }
    }

    private void choke(ServerLevel level, ShipEntity ship) {
        if (time % 40 != 0) return;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator() || player.isShiftKeyDown()) continue;
            Vec3 eye = ship.riders().get(id).local.add(0, player.getEyeHeight(), 0);
            int room = room(eye);
            if (room < 0 || smoke[room] < CHOKES || eye.y < Floor.of(eye.add(0, -1, 0)).height() + CLEAR) continue;
            FishingNet.sound(level, ship, BlockPos.containing(eye), SoundEvents.PANDA_SNEEZE, 1);
            player.hurtServer(level, level.damageSources().generic(), smoke[room] > 0.85f ? 2 : 1);
            Catch.tell(player, "COF, COF!");
        }
    }

    /** For tests, and for /navio consertar: all out, and full extinguishers. */
    public void renew() {
        flames.clear();
        java.util.Arrays.fill(smoke, 0);
        java.util.Arrays.fill(hooks, PUFFS);
        java.util.Arrays.fill(smolder, 0);
        told = false;
    }

    void save(ValueOutput out) {
        int[] places = new int[flames.size() * 4];
        for (int i = 0; i < flames.size(); i++) {
            Flame f = flames.get(i);
            double[] v = {f.at.x, f.at.y, f.at.z, f.size};
            for (int k = 0; k < 4; k++) places[i * 4 + k] = (int) Math.round(v[k] * 100);
        }
        out.putIntArray("flames", places);
        out.putIntArray("extinguishers", hooks.clone());
    }

    void load(ValueInput in) {
        flames.clear();
        int[] places = in.getIntArray("flames").orElse(new int[0]), full = in.getIntArray("extinguishers").orElse(new int[0]);
        for (int i = 0; i + 3 < places.length && flames.size() < MOST; i += 4) flames.add(new Flame(new Vec3(places[i] / 100.0, places[i + 1] / 100.0, places[i + 2] / 100.0), places[i + 3] / 100f));
        for (int i = 0; i < hooks.length && i < full.length; i++) hooks[i] = Math.clamp(full[i], -1, PUFFS);
    }
}
