package dev.brunodev.ships;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import org.jspecify.annotations.Nullable;

/**
 * Fish that are not dead yet: they hop over the deck, out of pockets and out of an open crate, and back into the sea if they can.
 * Now and then there is a tuna among them, which slaps people and takes two to carry. A blow calms any of them for a while.
 * Runs on the server; clients get a {@link Status}.
 */
public final class Catch {
    /** What a click on the tuna names, and a blow at whatever fish is in front of someone. */
    public static final BlockPos TUNA = new BlockPos(0, -101, 0), HIT = new BlockPos(0, -102, 0);
    /** How many fish a tuna counts for. */
    public static final int WORTH = 10;
    public static final double REACH = 3.5;
    /** Ticks that a blow keeps the tuna quiet: enough to get it to the crate, without detours. */
    private static final int STUNNED = 300;
    private static final double LOW = 0.2;

    /** What clients know. lid: the crate is open. */
    public record Status(@Nullable Burden tuna, boolean stunned, boolean lid) {
        public static final Status NONE = new Status(null, false, false);

        public boolean carries(int id) {
            return tuna != null && tuna.isHeldBy(id);
        }

        public void write(RegistryFriendlyByteBuf buf) {
            Burden.write(buf, tuna);
            buf.writeBoolean(stunned);
            buf.writeBoolean(lid);
        }

        public static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(Burden.read(buf), buf.readBoolean(), buf.readBoolean());
        }
    }

    private static final Vec3 HATCH = new Vec3(0, ShipModel.HATCH_TOP, (ShipModel.HATCH_FROM + ShipModel.HATCH_TO) / 2);
    private final Carrying hands = new Carrying(LOW, SoundEvents.SLIME_ATTACK, SoundEvents.SLIME_SQUISH);
    /** The loose tuna's way through the air. */
    private Vec3 speed = Vec3.ZERO;
    private boolean lying;
    private int stunned, nextHop = 40;
    private boolean lid;
    /** Fish in the crate that are still able to jump out. */
    private float fresh;
    /** Fish on their way over the side. */
    private final Set<Integer> escaping = new HashSet<>();
    private final Map<Integer, Integer> swung = new HashMap<>();
    private int time;
    /** For tests: nothing moves by itself, and what the net brings up is dead. */
    public boolean calm;

    public Status status() {
        return new Status(hands.now, stunned > 0, lid);
    }

    public boolean carries(int id) {
        return hands.carries(id);
    }

    boolean isEscaping(Entity e) {
        return escaping.contains(e.getId());
    }

    public static boolean isLively(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(ShipsMod.LIVELY.get()));
    }

    /** @param worth see {@link ShipEntity#worth}: the better the catch, the fewer plain cod */
    static ItemStack fish(RandomSource random, boolean alive, float worth) {
        int r = random.nextInt(100), prime = Math.round(25 * Math.min(worth / FishingNet.PRIME, 1));
        Item item = r < 60 - 2 * prime ? Items.COD : r < 85 - prime ? Items.SALMON : r < 95 ? Items.TROPICAL_FISH : Items.PUFFERFISH;
        ItemStack stack = new ItemStack(item);
        if (alive) stack.set(ShipsMod.LIVELY.get(), true);
        return stack;
    }

    private static SoundEvent flop(ItemStack stack) {
        return stack.is(Items.SALMON) ? SoundEvents.SALMON_FLOP : stack.is(Items.TROPICAL_FISH) ? SoundEvents.TROPICAL_FISH_FLOP : stack.is(Items.PUFFERFISH) ? SoundEvents.PUFFER_FISH_FLOP : SoundEvents.COD_FLOP;
    }

    /** A new fish aboard, in ship space. */
    static @Nullable ItemEntity spawn(ServerLevel level, ShipEntity ship, ItemStack stack, Vec3 local, Vec3 way, int untouchable) {
        Vec3 at = ship.pose().toWorld(local), w = ship.pose().rotate(way);
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, stack, w.x, w.y, w.z);
        item.setPickUpDelay(untouchable);
        if (!level.addFreshEntity(item)) return null;
        ship.riders().put(item.getId(), new Rider(local, at));
        return item;
    }

    /** What the net holds falls on the deck. */
    public void land(ServerLevel level, ShipEntity ship, int n, boolean tuna) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < n; i++) {
            // Units, not stacks: a deck covered in fish is half the fun
            spawn(level, ship, fish(random, !calm, ship.worth()), FishingNet.DROP.add(random.nextDouble() * 1.6 - 0.8, random.nextDouble(), random.nextDouble() * 2 - 1),
                new Vec3(fling(random), 0.15, fling(random)), 0);
        }
        for (int i = 0; i < n; i += 5) ship.slick().spill(FishingNet.DROP.add(random.nextDouble() * 3 - 1, 0, random.nextDouble() * 4 - 2), 1.1, i % 2 == 0 ? Slick.SLIME : Slick.WATER);
        if (tuna) bringTuna(FishingNet.DROP);
    }

    /** Whoever bends down for a living fish may get its tail in the face instead. */
    static void onPickup(ItemEntityPickupEvent.Pre event) {
        ItemEntity item = event.getItemEntity();
        if (!(event.getPlayer() instanceof ServerPlayer player) || !isLively(item.getItem()) || item.hasPickUpDelay()) return;
        ShipEntity ship = Ships.of(player);
        if (ship != null && ship.haunting().pescador().isBait(item.getId())) {
            event.setCanPickup(TriState.FALSE);
            ship.haunting().pescador().bite(player.level(), ship, player, item);
            return;
        }
        if (ship == null || ship.fish().calm || player.getRandom().nextFloat() >= 0.3f) return;
        event.setCanPickup(TriState.FALSE);
        slap(player.level(), ship, player, item);
    }

    public static void slap(ServerLevel level, ShipEntity ship, ServerPlayer player, ItemEntity item) {
        double a = level.getRandom().nextDouble() * 2 * Math.PI;
        Vec3 way = new Vec3(Math.sin(a), 0, Math.cos(a));
        item.setPickUpDelay(20);
        item.setDeltaMovement(ship.pose().rotate(way.scale(0.13)).add(0, 0.28, 0));
        player.setDeltaMovement(ship.pose().rotate(way.scale(-0.3)).add(0, 0.12, 0));
        player.syncVelocity = true;
        level.playSound(null, player, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1, 1.6f);
        tell(player, "Você levou um tapa do peixe!");
    }

    /** Never so hard that a fish flies back out through the opening in the rail. */
    private static double fling(RandomSource random) {
        return Math.clamp(random.nextGaussian() * 0.08, -0.1, 0.1);
    }

    boolean hasTuna() {
        return hands.now != null;
    }

    public void bringTuna(Vec3 at) {
        if (hands.now != null) return;
        hands.now = new Burden(-1, -1, at, 20, 0, true);
        speed = Vec3.ZERO;
        stunned = 0;
        nextHop = 40;
    }

    /** Down the hatch with the tuna. @return whether the conveyor had room */
    private boolean sink(ServerLevel level, ShipEntity ship) {
        if (!ship.cooler().dropTuna()) return false;
        hands.remove(level);
        FishingNet.sound(level, ship, ShipShape.get().part(Cooler.BOX + Cooler.HEAD), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.6f);
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) tell(player, "ATUM NO ALÇAPÃO! +" + WORTH + " na esteira da fábrica");
        return true;
    }

    // ---- hands ----

    /** @return whether the click was about fish */
    boolean use(ServerLevel level, ShipEntity ship, ServerPlayer player, BlockPos block, boolean first) {
        if (block.equals(HIT)) {
            if (first) swing(level, ship, player);
            return true;
        }
        if (carries(player.getId())) {
            if (!first) return true;
            if (!Doors.HATCH.equals(ShipShape.get().partName(block)) || !hands.lifted(ship) || hands.now.at().distanceTo(HATCH) > 3.5) hands.drop(level, ship);
            else if (!Doors.isHatchOpen(ship.doors().bits())) tell(player, "O alçapão está fechado!");
            else if (!sink(level, ship)) tell(player, "A esteira lá embaixo está cheia!");
            return true;
        }
        if (block.equals(TUNA)) {
            if (first) hands.grab(level, ship, player);
            return true;
        }
        if (!block.equals(ShipShape.CRATE)) return false;
        if (first) crate(level, ship, player);
        return true;
    }

    /** A click opens the lid; then fish go in; without any, they come out by the box at the pier, or it closes. */
    private void crate(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        int n = 0;
        Inventory pockets = player.getInventory();
        for (int i = 0; lid && i < pockets.getContainerSize(); i++) {
            ItemStack stack = pockets.getItem(i);
            if (!stack.is(ItemTags.FISHES)) continue;
            n += stack.getCount();
            if (stack.has(ShipsMod.LIVELY.get())) fresh += stack.getCount();
            pockets.setItem(i, ItemStack.EMPTY);
        }
        if (n > 0) {
            ship.stow(n);
            FishingNet.sound(level, ship, ShipShape.CRATE, SoundEvents.SLIME_ATTACK, 0.8f);
            tell(player, "+" + n + " peixes no tanque (total: " + ship.cargo() + ")");
            return;
        }
        if (lid && ship.intruso().search(level, ship, player)) return;
        if (lid && ship.contract().unload(level, ship, player)) return;
        lid = !lid;
        FishingNet.sound(level, ship, ShipShape.CRATE, lid ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE, 0.8f);
        tell(player, "Tanque " + (lid ? "aberto: " : "fechado: ") + ship.cargo() + " peixes, " + ship.cooler().status().degrees() + " °C");
    }

    static void tell(ServerPlayer player, String text) {
        player.sendOverlayMessage(Component.literal(text));
    }

    /** A blow at the fish in front of someone. Whoever stands next to it had better watch out. */
    private void swing(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        if (rider == null || carries(player.getId()) || time - swung.getOrDefault(player.getId(), -100) < 6) return;
        swung.put(player.getId(), time);
        Vec3 eye = rider.local.add(0, player.getEyeHeight(), 0), look = ship.pose().unrotate(player.getViewVector(1));
        Vec3 hit = aim(ship, level::getEntity, hands.now, eye, eye.add(look.scale(REACH)));
        if (hit == null) return;
        for (Map.Entry<Integer, Rider> e : List.copyOf(ship.riders().entrySet())) {
            Vec3 l = e.getValue().local;
            if (e.getKey() == player.getId() || Math.abs(l.y - rider.local.y) > 1.2 || l.subtract(hit).horizontalDistance() > 1.1 || !(level.getEntity(e.getKey()) instanceof ServerPlayer mate)) continue;
            if (level.getRandom().nextFloat() >= 0.2f) continue;
            level.playSound(null, mate, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1, 0.7f);
            tell(player, "Ops! Era para acertar o peixe...");
            ship.knock(level, mate, look, player.getId());
            return;
        }
        calmDown(level, ship, hit);
        FishingNet.sound(level, ship, BlockPos.containing(hit), SoundEvents.PLAYER_ATTACK_STRONG, 0.8f);
    }

    /** Everything that lies around that point keeps quiet for a while. */
    public void calmDown(ServerLevel level, ShipEntity ship, Vec3 hit) {
        if (hands.now != null && hands.now.at().distanceTo(hit) < 1.3) stunned = STUNNED;
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            if (e.getValue().local.distanceTo(hit) > 0.8 || !(level.getEntity(e.getKey()) instanceof ItemEntity item) || !isLively(item.getItem()) || ship.haunting().pescador().isBait(item.getId())) continue;
            wake(item, false);
        }
    }

    private static void wake(ItemEntity item, boolean alive) {
        ItemStack stack = item.getItem().copy();
        stack.set(ShipsMod.LIVELY.get(), alive);
        item.setItem(stack);
    }

    /** Where a way through the ship, from a to b, first meets a fish that is still alive; null when it does not. */
    public static @Nullable Vec3 aim(ShipEntity ship, java.util.function.IntFunction<@Nullable Entity> entities, @Nullable Burden tuna, Vec3 a, Vec3 b) {
        Vec3 best = tuna == null ? null : new AABB(tuna.at(), tuna.at()).inflate(0.8, 0.4, 0.8).clip(a, b).orElse(null);
        for (Map.Entry<Integer, Rider> e : ship.riders().entrySet()) {
            if (!(entities.apply(e.getKey()) instanceof ItemEntity item) || !isLively(item.getItem())) continue;
            Vec3 at = e.getValue().local, hit = new AABB(at, at).inflate(0.35, 0.25, 0.35).clip(a, b).orElse(null);
            if (hit != null && (best == null || hit.distanceToSqr(a) < best.distanceToSqr(a))) best = hit;
        }
        return best != null && ShipShape.get().clear(a, best) > 0.97 ? best : null;
    }

    void stumble(ServerLevel level, ShipEntity ship, ServerPlayer player, Vec3 way) {
        hands.stumble(level, ship, player.getId(), way);
        for (int i = 0; i < 6 && !calm; i++) if (!slip(level, ship, player)) break;
    }

    /** A living fish jumps out of someone's pocket. */
    public boolean slip(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        Rider rider = ship.riders().get(player.getId());
        Inventory pockets = player.getInventory();
        for (int i = 0; rider != null && i < pockets.getContainerSize(); i++) {
            ItemStack stack = pockets.getItem(i);
            if (!isLively(stack)) continue;
            ItemStack one = stack.split(1);
            double a = level.getRandom().nextDouble() * 2 * Math.PI;
            spawn(level, ship, one, rider.local.add(0, 1.1, 0), new Vec3(Math.sin(a) * 0.13, 0.25, Math.cos(a) * 0.13), 25);
            level.playSound(null, player, flop(one), SoundSource.PLAYERS, 1, 1);
            return true;
        }
        return false;
    }

    // ---- every tick ----

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        RandomSource random = level.getRandom();
        flee(level, ship);
        hands.tick(level, ship);
        if (stunned > 0) stunned--;
        if (hands.now != null) tuna(level, ship, random);
        if (calm) return;
        boolean shaken = ship.isShaken();
        for (int id : List.copyOf(ship.riders().keySet())) {
            Entity e = level.getEntity(id);
            if (e instanceof ItemEntity item) flop(level, ship, item, random, shaken);
            else if (e instanceof ServerPlayer player) pockets(level, ship, player, random);
        }
        fresh = Math.max(0, Math.min(fresh, ship.cargo()) - 0.01f);
        if (lid && fresh >= 1 && random.nextFloat() < (shaken ? 0.1f : 0.012f)) {
            fresh--;
            ship.stow(-1);
            ItemStack fish = fish(random, true, ship.worth());
            spawn(level, ship, fish, new Vec3(1.2, ShipModel.LOWER + 1.3, 6.6), new Vec3(-0.1 - random.nextDouble() * 0.05, 0.2, random.nextDouble() * 0.16 - 0.08), 20);
            FishingNet.sound(level, ship, ShipShape.CRATE, flop(fish), 1);
        }
    }

    private void flop(ServerLevel level, ShipEntity ship, ItemEntity item, RandomSource random, boolean shaken) {
        ItemStack stack = item.getItem();
        if (!stack.has(ShipsMod.LIVELY.get())) return;
        if (!isLively(stack)) {
            if (random.nextInt(400) == 0) wake(item, true);
            return;
        }
        if (!item.onGround()) return;
        if (ship.haunting().pescador().isBait(item.getId())) {
            if (random.nextInt(shaken ? 12 : 25) != 0) return;
            level.playSound(null, item, flop(stack), SoundSource.NEUTRAL, 0.7f, 0.9f + random.nextFloat() * 0.3f);
            ship.haunting().pescador().flop(ship, item, random);
            return;
        }
        Vec3 l = ship.riders().get(item.getId()).local;
        if (stack.getCount() > 1) {
            // Nobody can hold a heap of living fish together
            ItemStack rest = stack.copy(), one = rest.split(1);
            item.setItem(rest);
            spawn(level, ship, one, l.add(0, 0.1, 0), new Vec3(fling(random), 0.2, fling(random)), 20);
            return;
        }
        if (random.nextInt(shaken ? 12 : 35) != 0) return;
        level.playSound(null, item, flop(stack), SoundSource.NEUTRAL, 0.7f, 0.9f + random.nextFloat() * 0.3f);
        if (random.nextInt(25) == 0) ship.slick().spill(l, 0.8, Slick.SLIME);
        if (atGate(l) && random.nextFloat() < 0.35f) {
            leave(ship, item, l);
            return;
        }
        double a = random.nextDouble() * 2 * Math.PI, far = 0.07 + random.nextDouble() * 0.06;
        item.setDeltaMovement(ship.pose().rotate(new Vec3(Math.sin(a) * far, 0.18 + random.nextDouble() * 0.08, Math.cos(a) * far)));
    }

    /** Next to the opening in the rail, where the net comes in. */
    static boolean atGate(Vec3 l) {
        return l.y > ShipModel.DECK - 0.2 && l.y < ShipModel.DECK + 1.5 && l.z > ShipModel.GATE_FROM + 0.3 && l.z < ShipModel.GATE_TO - 0.3 && l.x < 1.3 - ShipModel.halfWidth(l.z, ShipModel.DECK);
    }

    /** Not into the pen but in front of it. */
    void scatter(ServerLevel level, ShipEntity ship, int n) {
        RandomSource random = level.getRandom();
        for (int i = 0; i < n; i++) spawn(level, ship, fish(random, !calm, ship.worth()), new Vec3(random.nextDouble() * 8.6 - 4.3, ShipModel.DECK + 0.9, 4.8 + random.nextDouble() * 2.6), new Vec3(fling(random), 0.15, fling(random)), 0);
    }

    /** From now on it is on its way into the sea, from there in the world. */
    void overboard(ItemEntity item, Vec3 at, Vec3 speed) {
        escaping.add(item.getId());
        item.setNeverPickUp();
        item.setPos(at);
        item.setDeltaMovement(speed);
    }

    /** Over the side. */
    public void leave(ShipEntity ship, ItemEntity item, Vec3 l) {
        ship.riders().remove(item.getId());
        overboard(item, ship.pose().toWorld(new Vec3(-ShipModel.halfWidth(l.z, ShipModel.DECK) - 0.5, ShipModel.DECK + 0.5, l.z)), ship.velocityAt(l).add(ship.pose().rotate(new Vec3(-0.12, 0.2, 0))));
    }

    private void flee(ServerLevel level, ShipEntity ship) {
        escaping.removeIf(id -> {
            Entity e = level.getEntity(id);
            if (e == null) return true;
            if (!e.isInWater()) return false;
            level.playSound(null, e, SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.8f, 1.2f);
            e.discard();
            return true;
        });
    }

    private void pockets(ServerLevel level, ShipEntity ship, ServerPlayer player, RandomSource random) {
        int lively = 0;
        Inventory pockets = player.getInventory();
        for (int i = 0; i < pockets.getContainerSize(); i++) {
            ItemStack stack = pockets.getItem(i);
            if (isLively(stack)) lively += stack.getCount();
            else if (stack.has(ShipsMod.LIVELY.get()) && random.nextInt(400) == 0) stack.set(ShipsMod.LIVELY.get(), true);
        }
        if (lively == 0) return;
        // The more of them, the harder to hold; running does not help, going slowly does
        float chance = 0.003f * (1 + Math.min(lively, 16) / 8f) * (player.isSprinting() ? 2.5f : player.isShiftKeyDown() ? 0.3f : 1);
        if (random.nextFloat() < chance && slip(level, ship, player)) tell(player, "Um peixe escorregou da sua mão!");
    }

    // ---- the tuna ----

    private void tuna(ServerLevel level, ShipEntity ship, RandomSource random) {
        if (!hands.now.flat()) {
            speed = Vec3.ZERO;
            if (calm || stunned > 0 || random.nextInt(130) != 0) return;
            hands.drop(level, ship);
            hop(level, ship, random);
            return;
        }
        fall(level, ship);
        if (hands.now == null || calm || stunned > 0 || !lying || --nextHop > 0) return;
        hop(level, ship, random);
    }

    /** One jump, and a slap for whoever is around. */
    public void hop(ServerLevel level, ShipEntity ship, RandomSource random) {
        nextHop = 25 + random.nextInt(ship.isShaken() ? 10 : 40);
        if (hands.now.a() != -1) hands.drop(level, ship);
        Vec3 at = hands.now.at();
        double a = random.nextDouble() * 2 * Math.PI, far = 0.07 + random.nextDouble() * 0.06;
        speed = atGate(at) && random.nextFloat() < 0.4f ? new Vec3(-0.18, 0.24, 0) : new Vec3(Math.sin(a) * far, 0.24, Math.cos(a) * far);
        FishingNet.sound(level, ship, BlockPos.containing(at), SoundEvents.SALMON_FLOP, 2);
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player) || ship.isDown(id) || ship.isCaught(id)) continue;
            Vec3 l = ship.riders().get(id).local, way = l.subtract(at).multiply(1, 0, 1);
            double d = way.length();
            if (d > 1.9 || Math.abs(l.y + LOW - at.y) > 1 || ShipShape.get().clear(at.add(0, 0.5, 0), l.add(0, 0.7, 0)) < 1) continue;
            if (d < 0.05) way = new Vec3(0, 0, 1);
            FishingNet.sound(level, ship, BlockPos.containing(l), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1);
            if (d < 1.2 && random.nextFloat() < 0.6f) {
                ship.topple(level, player, way);
                tell(player, "Você levou uma rabada do atum!");
            } else {
                player.setDeltaMovement(ship.pose().rotate(way.normalize().scale(0.45)).add(0, 0.2, 0));
                player.syncVelocity = true;
            }
        }
    }

    /** The loose tuna flies, falls, slides and bumps into things. */
    private void fall(ServerLevel level, ShipEntity ship) {
        ShipShape shape = ShipShape.get();
        Vec3 at = hands.now.at();
        // Held by one end it does not slide away
        if (lying && hands.now.a() == -1) speed = speed.add(ship.tilt(1).slide().scale(0.3));
        speed = speed.add(0, -0.04, 0);
        if (speed.y < -0.6) speed = new Vec3(speed.x, -0.6, speed.z);
        double x = push(shape, at, new Vec3(speed.x, 0, 0)), z = push(shape, at.add(x, 0, 0), new Vec3(0, 0, speed.z));
        speed = new Vec3(x == speed.x ? speed.x : -speed.x * 0.4, speed.y, z == speed.z ? speed.z : -speed.z * 0.4);
        at = at.add(x, 0, z);
        Vec3 deep = at.add(0, speed.y - LOW, 0);
        double free = speed.y > 0 ? 1 : shape.clear(at, deep);
        lying = free < 1;
        if (lying) {
            at = at.lerp(deep, free).add(0, LOW, 0);
            speed = new Vec3(speed.x * 0.6, 0, speed.z * 0.6);
        } else at = at.add(0, speed.y, 0);
        hands.now = new Burden(hands.now.a(), hands.now.b(), at, hands.now.yaw() + (lying ? 0 : 9), 0, true);
        if (Doors.isHatchOpen(ship.doors().bits()) && Doors.isInShaft(at) && sink(level, ship)) return;
        if (at.y > ShipModel.DRAFT - 0.3 || ShipShape.isInside(at)) return;
        hands.remove(level);
        Vec3 w = ship.pose().toWorld(at);
        level.playSound(null, w.x, w.y, w.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.NEUTRAL, 1.5f, 1);
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) tell(player, "O atum voltou para o mar!");
    }

    /** How far it gets along x or z. */
    private static double push(ShipShape shape, Vec3 at, Vec3 way) {
        double d = way.x + way.z;
        if (Math.abs(d) < 1e-4) return d;
        Vec3 to = at.add(way);
        boolean open = shape.clear(at, to) >= 1 && (!shape.overlaps(body(to)) || shape.overlaps(body(at)));
        return open ? d : 0;
    }

    private static AABB body(Vec3 at) {
        return new AABB(at.x - 0.35, at.y - LOW + 0.05, at.z - 0.35, at.x + 0.35, at.y + LOW, at.z + 0.35);
    }

    void save(ValueOutput out) {
        out.putBoolean("lid", lid);
        out.putFloat("fresh", fresh);
        out.putBoolean("tuna", hands.now != null);
        if (hands.now == null) return;
        out.putDouble("tunaX", hands.now.at().x);
        out.putDouble("tunaY", hands.now.at().y);
        out.putDouble("tunaZ", hands.now.at().z);
    }

    void load(ValueInput in) {
        lid = in.getBooleanOr("lid", false);
        fresh = in.getFloatOr("fresh", 0);
        hands.now = null;
        if (in.getBooleanOr("tuna", false)) bringTuna(new Vec3(in.getDoubleOr("tunaX", FishingNet.DROP.x), in.getDoubleOr("tunaY", FishingNet.DROP.y), in.getDoubleOr("tunaZ", FishingNet.DROP.z)));
    }
}
