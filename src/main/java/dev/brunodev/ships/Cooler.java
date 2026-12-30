package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Where the fish go: out of the net into a pen on the deck, pushed from there into the hatch and onto the conveyor of the fish factory, which takes
 * them to a chute into the tank in the hold. The freezer in the factory keeps that cold. Without electricity somebody has to carry them. The freezer needs electricity and ices up, sooner with the lid of the tank open; in a warm tank the fish rot, and in the pen too.
 * Runs on the server; clients get a {@link Status}.
 */
public final class Cooler {
    public static final String BOX = "fishbox", FREEZER = "freezer";
    public static final int PILES = 3, ROOM = 40;
    /** The boards around the pen. */
    public static final String PEN = "pen";
    /** From so many fish on people wade in them. */
    private static final int DEEP = 12;
    private static final Identifier WADING = ShipsMod.id("wading");
    /** One more place that holds fish like the pen does: the conveyor, below the hatch. */
    public static final int HEAD = 3, PLACES = 4;
    private static final int BELT_ROOM = 60, BELT_STEP = 6;
    private static final SoundEvent CRACK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.glass.break"));
    private static final SoundEvent KNOCK = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.glass.hit"));
    private static final float COLD = -18, AJAR = 5, WARM = 15;
    /** Degrees per tick. */
    private static final float COOLS = 0.012f, WARMS = 0.0075f;
    /** Ticks of the crew aboard until the freezer is all ice; many times faster with the lid open. */
    private static final float ICES = 25 * 1200;
    private static final float LID = 5;
    /** Ticks of work to knock the ice off, and from how much ice on it is worth it. */
    private static final int WORK = 80;
    public static final int WORTHWHILE = 15;
    /** Ticks that fish last in a box on the deck, and then between one that rots and the next. */
    private static final int LASTS = 3 * 1200, NEXT = 160;

    /** What clients know: fish in each third of the pen, a bit for each place where they rot, degrees in the tank, ice on the freezer and work on it (0 to 100), fish on the conveyor. */
    public record Status(int first, int second, int third, int stale, int degrees, int ice, int work, int head) {
        public static final Status NEW = new Status(0, 0, 0, 0, (int) COLD, 0, 0, 0);

        public int box(int i) {
            return i == 0 ? first : i == 1 ? second : i == 2 ? third : head;
        }

        /** Fish in the pen on the deck. */
        public int onDeck() {
            return first + second + third;
        }

        public boolean isStale(int i) {
            return (stale >> i & 1) != 0;
        }

        public boolean frozen() {
            return ice >= 100;
        }

        void write(RegistryFriendlyByteBuf buf) {
            for (int n : new int[] {first, second, third, stale, degrees, ice, work, head}) buf.writeByte(n);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte());
        }
    }

    /** When each may push again, and who wades in fish. */
    private final java.util.Map<Integer, Integer> pushed = new java.util.HashMap<>();
    private final java.util.Set<Integer> wading = new java.util.HashSet<>();
    private final int[] fish = new int[PLACES];
    /** Of those, how many can still jump out; and for how long the fish have been there. */
    private final float[] alive = new float[PLACES], age = new float[PLACES];
    private float degrees = COLD, ice, work, rot;
    private int time;

    public Status status() {
        int stale = 0;
        for (int i = 0; i < PLACES; i++) if (fish[i] > 0 && age[i] >= LASTS) stale |= 1 << i;
        return new Status(fish[0], fish[1], fish[2], stale, Math.round(degrees), (int) (ice * 100), (int) Math.min(100, work * 100 / WORK), fish[HEAD]);
    }

    /** Number of the box that goes by this name, or -1. */
    public static int box(@org.jspecify.annotations.Nullable String part) {
        return part != null && part.startsWith(BOX) ? part.charAt(BOX.length()) - '0' : -1;
    }

    public boolean isFrozen() {
        return ice >= 1;
    }

    /** All ice: it stops until somebody knocks it off. */
    public void freeze(ServerLevel level, ShipEntity ship) {
        ice = 1;
        work = 0;
        FishingNet.sound(level, ship, ShipShape.get().part(FREEZER), CRACK, 1);
    }

    /** For tests. */
    public void setDegrees(float value) {
        degrees = value;
    }

    /** For tests. */
    public void setAge(int ticks) {
        java.util.Arrays.fill(age, ticks);
    }

    /** Everything as new, and empty. */
    void renew() {
        java.util.Arrays.fill(fish, 0);
        java.util.Arrays.fill(alive, 0);
        degrees = COLD;
        ice = work = rot = 0;
    }

    /** What the net holds falls into the boxes, one after the other; what they have no room for, on the deck. */
    public void pour(ServerLevel level, ShipEntity ship, int n, boolean tuna) {
        // Most of it stays where it falls
        boolean living = !ship.fish().calm;
        int first = fill(0, (n + 1) / 2, living), second = fill(1, n * 3 / 10, living);
        n -= first + second;
        for (int i = PILES - 1; i >= 0; i--) n -= fill(i, n, living);
        ship.fish().land(level, ship, n, tuna);
    }

    public static int room(int i) {
        return i < PILES ? ROOM : BELT_ROOM;
    }

    /** Somebody takes a fish off the deck who has no business there. @return whether there was one */
    public boolean steal(RandomSource random) {
        for (int k = 0, from = random.nextInt(PILES); k < PILES; k++) {
            int i = (from + k) % PILES;
            if (fish[i] == 0) continue;
            take(i, 1);
            return true;
        }
        return false;
    }

    /** Nothing left in the pen and on the conveyor. */
    public void empty() {
        for (int i = 0; i < PLACES; i++) take(i, fish[i]);
    }

    /** One off the conveyor, through the open hatch. */
    boolean fishOut() {
        if (fish[HEAD] == 0) return false;
        take(HEAD, 1);
        return true;
    }

    /** What falls down the hatch. @return how many the conveyor had room for */
    public int catchFalling(ServerLevel level, ShipEntity ship, ItemStack stack) {
        int n = fill(HEAD, stack.getCount(), false);
        if (n > 0) FishingNet.sound(level, ship, ShipShape.get().part(BOX + HEAD), SoundEvents.SLIME_ATTACK, 0.8f);
        return n;
    }

    /** Everything that someone carries goes down the hatch: loose fish, or their box. @return whether they had any */
    boolean drop(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        ItemStack mine = Contract.box(player);
        boolean loose = player.getInventory().contains(ItemTags.FISHES);
        if (!loose && (mine == null || ship.contract().isDocked())) return false;
        int in = put(player, HEAD, mine);
        if (in > 0) FishingNet.sound(level, ship, ShipShape.get().part(BOX + HEAD), SoundEvents.SLIME_ATTACK, 0.8f);
        Catch.tell(player, in == 0 ? "A esteira está cheia" : "+" + in + " na esteira");
        return true;
    }

    /** @return whether there was room for it */
    boolean dropTuna() {
        return fill(HEAD, Catch.WORTH, false) > 0;
    }

    /** Loose fish into that place, or the box when there are none. */
    private int put(ServerPlayer player, int i, @org.jspecify.annotations.Nullable ItemStack mine) {
        Inventory pockets = player.getInventory();
        int in = 0;
        for (int s = 0; s < pockets.getContainerSize() && fish[i] < room(i); s++) {
            ItemStack stack = pockets.getItem(s);
            if (!stack.is(ItemTags.FISHES)) continue;
            int n = fill(i, stack.getCount(), stack.has(ShipsMod.LIVELY.get()));
            stack.shrink(n);
            in += n;
        }
        if (in == 0 && mine != null) {
            in = fill(i, Contract.weight(mine), false);
            Contract.load(mine, Contract.weight(mine) - in);
        }
        return in;
    }

    /** @return how many went in */
    private int fill(int i, int n, boolean living) {
        int in = Math.min(n, room(i) - fish[i]);
        if (in <= 0) return 0;
        age[i] = age[i] * fish[i] / (fish[i] + in);
        fish[i] += in;
        if (living) alive[i] += in;
        return in;
    }

    private void take(int i, int n) {
        fish[i] -= n;
        alive[i] = Math.min(alive[i], fish[i]);
        if (fish[i] == 0) age[i] = 0;
    }

    // ---- the pen ----

    /** What a click on that third of the pen names. */
    public static BlockPos pile(int i) {
        return new BlockPos(i, -111, 0);
    }

    /** The third of the pen that goes by this name, or -1. */
    public static int pile(BlockPos block) {
        return block.getY() == -111 && block.getZ() == 0 && block.getX() >= 0 && block.getX() < PILES ? block.getX() : -1;
    }

    /** The third of the pen over which this is, or -1. */
    public static int under(Vec3 l) {
        if (l.x < ShipModel.PEN_X0 || l.x > ShipModel.PEN_X1 || l.z <= ShipModel.PEN_Z0 || l.z >= ShipModel.PEN_Z1) return -1;
        return Math.min(PILES - 1, (int) ((ShipModel.PEN_Z1 - l.z) / ShipModel.PEN_PART));
    }

    /** The third of the pen someone looks into, or null. */
    public static @org.jspecify.annotations.Nullable BlockPos aim(Vec3 eye, Vec3 end) {
        double y = ShipModel.DECK + 0.1;
        if (end.y >= y || eye.y <= y) return null;
        Vec3 at = eye.lerp(end, (eye.y - y) / (eye.y - end.y));
        int i = under(at);
        return i < 0 || ShipShape.get().clear(eye, at) < 0.97 ? null : pile(i);
    }

    /** Up to the knees in fish? Whoever runs there slides. */
    boolean isDeep(Vec3 l) {
        int i = Math.abs(l.y - ShipModel.DECK) < 0.4 ? under(l) : -1;
        return i >= 0 && fish[i] >= DEEP;
    }

    /** With fish in their hands they throw them in; otherwise they push, again and again while the button is down: towards the hatch, and in. */
    void push(ServerLevel level, ShipEntity ship, ServerPlayer player, int i, boolean first) {
        Rider rider = ship.riders().get(player.getId());
        ShipModel.P middle = ShipModel.boxAt(i);
        Vec3 at = new Vec3(middle.x(), middle.y(), middle.z());
        if (rider == null || rider.local.distanceTo(at) > 6.5) return;
        if (first && put(player, i, Contract.box(player)) > 0) {
            FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.SLIME_ATTACK, 0.8f);
            return;
        }
        if (time < pushed.getOrDefault(player.getId(), 0)) return;
        pushed.put(player.getId(), time + 4);
        int to = i + 1;
        if (to == HEAD && !Doors.isHatchOpen(ship.doors().bits())) return;
        int n = Math.min(Math.min(fish[i], room(to) - fish[to]), player.getMainHandItem().is(ShipsMod.RAKE) ? 3 : 1);
        if (n <= 0) return;
        float old = age[i], lively = alive[i] * n / fish[i];
        int of = fish[i];
        take(i, n);
        alive[i] = Math.max(0, alive[i] - lively);
        fill(to, n, false);
        age[to] += old * n / fish[to];
        if (to < HEAD) alive[to] += lively;
        ship.intruso().pushed(level, ship, player, i, n, of);
        if (time % 3 == 0) FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.HONEY_BLOCK_SLIDE, 0.8f);
    }

    /** People in the pen get along the slower the more fish there are. */
    private void wade(ServerLevel level, ShipEntity ship) {
        for (net.minecraft.world.entity.player.Player player : level.players()) {
            Rider rider = ship.riders().get(player.getId());
            var speed = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            if (speed == null) continue;
            if (rider != null && isDeep(rider.local)) speed.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(WADING, -0.15 - 0.3 * fish[under(rider.local)] / ROOM, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            else if (wading.contains(player.getId())) speed.removeModifier(WADING);
            if (rider != null && isDeep(rider.local)) wading.add(player.getId());
            else wading.remove(player.getId());
        }
    }

    /** A big wave goes through the pen: some of it lies all over the deck, some is gone. @return how many it took */
    public int wash(ServerLevel level, ShipEntity ship, float sea) {
        RandomSource random = level.getRandom();
        int lost = 0;
        for (int i = 0; i < PILES; i++) {
            int n = Math.round(fish[i] * (0.08f + 0.22f * sea) * (0.6f + 0.8f * random.nextFloat()));
            take(i, n);
            lost += n;
            for (int k = Math.min(3, n / 2); k > 0; k--) {
                Catch.spawn(level, ship, Catch.fish(random, false, ship.worth()), new Vec3(-1 + random.nextDouble() * 4, ShipModel.DECK + 0.6, 4.6 + random.nextDouble() * 3), Vec3.ZERO, 10);
            }
        }
        if (lost > 0) for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, "A ONDA LEVOU " + lost + " PEIXES DO CERCADO!");
        return lost;
    }

    /** A click on the conveyor: what someone carries goes in; with nothing, they take what is there. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player, int i) {
        if (ship.intruso().snatch(level, ship, player)) return;
        BlockPos at = ShipShape.get().part(BOX + i);
        ItemStack mine = Contract.box(player);
        int in = put(player, i, mine);
        if (in > 0) {
            FishingNet.sound(level, ship, at, SoundEvents.SLIME_ATTACK, 0.8f);
            Catch.tell(player, "Esteira: +" + in + " (" + fish[i] + "/" + room(i) + ")");
        } else if (mine != null || player.getInventory().contains(ItemTags.FISHES)) Catch.tell(player, "Esteira: não cabe mais nada");
        else if (fish[i] == 0) Catch.tell(player, "Esteira: vazia");
        else {
            // Off the conveyor they come packed, and heavy
            int n = Math.min(fish[i], Contract.BOX);
            if (!Contract.give(player, n, ship.worth())) return;
            take(i, n);
            Catch.tell(player, n + " kg nas costas");
            FishingNet.sound(level, ship, at, SoundEvents.SLIME_ATTACK, 0.8f);
        }
    }

    /** With electricity it carries the fish from below the hatch to the chute into the tank. */
    public static boolean runs(Status it, boolean powered) {
        return powered && it.head > 0;
    }

    private void convey(ShipEntity ship) {
        if (time % BELT_STEP != 0 || !runs(status(), ship.machinery().powered())) return;
        take(HEAD, 1);
        ship.stow(1);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        RandomSource random = level.getRandom();
        chip(level, ship);
        convey(ship);
        wade(level, ship);
        for (int i = 0; i < PILES; i++) {
            alive[i] = Math.max(0, alive[i] - 0.01f);
            if (ship.fish().calm || alive[i] < 1 || random.nextFloat() >= (ship.isShaken() ? 0.02f : 0.0015f)) continue;
            // Much less often than off the deck, but they do not stay for ever
            alive[i]--;
            take(i, 1);
            double a = random.nextDouble() * 2 * Math.PI;
            Catch.spawn(level, ship, Catch.fish(random, true, ship.worth()), new Vec3(ShipModel.boxAt(i).x(), ShipModel.DECK + 0.9, ShipModel.boxAt(i).z()), new Vec3(Math.sin(a) * 0.12, 0.28, Math.cos(a) * 0.12), 20);
            FishingNet.sound(level, ship, BlockPos.containing(ShipModel.boxAt(i).x(), ShipModel.DECK, ShipModel.boxAt(i).z()), SoundEvents.COD_FLOP, 1);
        }
        // Nothing spoils while nobody is there to do something about it
        if (ship.crew() == 0) return;
        boolean lid = ship.fish().status().lid(), runs = ship.machinery().powered() && !isFrozen();
        float to = !runs ? WARM : lid ? AJAR : COLD;
        degrees = degrees > to ? Math.max(to, degrees - COOLS) : Math.min(to, degrees + WARMS);
        if (runs) {
            if (!ship.trouble().isPeaceful()) ice = Math.min(ship.trouble().mayBreak(ship) ? 1 : 0.99f, ice + (lid ? LID : 1) / ICES);
            if (isFrozen()) freeze(level, ship);
        }
        for (int i = 0; i < PLACES; i++) {
            if (fish[i] == 0 || ++age[i] < LASTS + NEXT) continue;
            take(i, 1);
            age[i] = fish[i] == 0 ? 0 : LASTS;
        }
        if (degrees <= 0 || ship.cargo() == 0) return;
        rot += degrees / WARM * (0.0017f + 0.00005f * ship.cargo());
        if (rot >= 1) {
            rot--;
            ship.stow(-1);
        }
        if (time % 200 != 0) return;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, "O PEIXE ESTÁ ESTRAGANDO NO TANQUE! " + Math.round(degrees) + " °C  |  " + (!ship.machinery().powered() ? "Falta energia" : isFrozen() ? "O freezer travou de gelo, na fábrica" : lid ? "Fechem a tampa" : "Já está esfriando"));
        }
    }

    /** Everyone who holds the freezer knocks ice off it. */
    private void chip(ServerLevel level, ShipEntity ship) {
        BlockPos part = ShipShape.get().part(FREEZER);
        int hands = ship.machinery().holders(part);
        if (hands == 0 || ice * 100 < WORTHWHILE) {
            work = Math.max(0, work - 1);
            return;
        }
        work += hands;
        if (time % 8 == 0) FishingNet.sound(level, ship, part, KNOCK, 1);
        if (work < WORK) return;
        work = ice = 0;
        FishingNet.sound(level, ship, part, CRACK, 1);
    }

    void save(ValueOutput out) {
        for (int i = 0; i < PLACES; i++) {
            out.putInt("fishbox" + i, fish[i]);
            out.putFloat("fishage" + i, age[i]);
        }
        out.putFloat("degrees", degrees);
        out.putFloat("ice", ice);
    }

    void load(ValueInput in) {
        for (int i = 0; i < PLACES; i++) {
            fish[i] = in.getIntOr("fishbox" + i, 0);
            age[i] = in.getFloatOr("fishage" + i, 0);
        }
        fish[HEAD] = Math.min(BELT_ROOM, fish[HEAD] + in.getIntOr("fishbox4", 0));   // there was a box at the other end once
        degrees = in.getFloatOr("degrees", COLD);
        ice = in.getFloatOr("ice", 0);
    }
}
