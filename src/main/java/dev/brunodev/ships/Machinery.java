package dev.brunodev.ships;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** Engines, electricity and water filters: they wear out, break, and need hands. Runs on the server; clients get a {@link Status}. */
public final class Machinery {
    /** Machines, by index: engines to port and starboard, electricity, four filters. */
    public static final int ENGINES = 0, ELECTRICITY = 2, FILTERS = 3, COUNT = 7, BREAKERS = 10;
    private static final int MINUTE = 1200;
    /** Below this a machine may break, more likely the lower it gets. */
    private static final float SAFE = 0.5f;
    /** How long the use of a lever lasts: the client repeats it every 5 ticks while the button is down. */
    private static final int HOLD = 10;
    private static final int THIRST = MINUTE;

    /** What clients know. Conditions and work go from 0 to 100; broken is a bit per machine, tripped a bit per breaker. */
    public record Status(byte[] condition, byte[] work, int broken, int tripped, int crew) {
        public static final Status NEW = new Status(new byte[COUNT], new byte[COUNT], 0, 0, 1);

        public boolean isBroken(int machine) {
            return (broken >> machine & 1) != 0;
        }

        public boolean powered() {
            return tripped == 0;
        }
    }

    private record Hold(BlockPos part, int until) {}

    private final float[] condition = new float[COUNT];
    private final boolean[] broken = new boolean[COUNT];
    /** Ticks of work done on each machine. */
    private final float[] work = new float[COUNT];
    private int tripped;
    /** How long the crew has been without clean water. */
    private int thirst;
    private int time;
    private final Map<Integer, Hold> holds = new HashMap<>();

    Machinery(RandomSource random) {
        // Not all the same, or everything would break at once
        for (int i = 0; i < COUNT; i++) condition[i] = 0.75f + random.nextFloat() * 0.25f;
    }

    public boolean powered() {
        return tripped == 0;
    }

    public boolean isBroken(int machine) {
        return broken[machine];
    }

    public float condition(int machine) {
        return condition[machine];
    }

    /** For tests. */
    public void setCondition(int machine, float value) {
        condition[machine] = value;
    }

    public int tripped() {
        return tripped;
    }

    /** Part of the full speed the engines can still give. */
    double power() {
        return broken[0] && broken[1] ? 0 : broken[0] || broken[1] ? 0.55 : 1;
    }

    Status status(int crew) {
        byte[] c = new byte[COUNT], w = new byte[COUNT];
        int bits = 0;
        for (int i = 0; i < COUNT; i++) {
            c[i] = (byte) Math.round(condition[i] * 100);
            w[i] = (byte) Math.min(100, work[i] * 100 / needed(i));
            if (broken[i]) bits |= 1 << i;
        }
        return new Status(c, w, bits, tripped, crew);
    }

    /** Is someone holding this part right now? */
    boolean isHeld(BlockPos part) {
        for (Hold h : holds.values()) if (h.part.equals(part) && time < h.until) return true;
        return false;
    }

    /** How many are holding this part right now? */
    int holders(BlockPos part) {
        int n = 0;
        for (Hold h : holds.values()) if (h.part.equals(part) && time < h.until) n++;
        return n;
    }

    /** Who is holding this part right now. */
    java.util.List<Integer> holding(BlockPos part) {
        return holds.entrySet().stream().filter(e -> e.getValue().part.equals(part) && time < e.getValue().until).map(Map.Entry::getKey).toList();
    }

    void hold(ServerPlayer player, BlockPos part) {
        holds.put(player.getId(), new Hold(part, time + HOLD));
    }

    /** Machine that is worked on by holding this part; -1 when it is something else. */
    public static int machine(String part) {
        if (part.startsWith("engine")) return part.charAt(6) - '0';
        if (part.startsWith("filter")) return FILTERS + part.charAt(6) - '0';
        return part.equals("transformer") ? ELECTRICITY : -1;
    }

    private int needed(int machine) {
        return machine < ELECTRICITY ? broken[machine] ? 100 : 40 : machine == ELECTRICITY ? 60 : 40;
    }

    /** Can someone with this item in hand do something for the machine? */
    public static boolean canWork(int machine, boolean broken, float condition, ItemStack hand) {
        boolean worn = condition < 0.95f;
        if (machine < ELECTRICITY) return broken || worn && hand.is(ShipsMod.OIL_CAN);
        if (machine == ELECTRICITY) return !broken && worn;
        return (broken || worn) && hand.is(ShipsMod.WATER_FILTER);
    }

    /** A new click on a part, not the repeats of a button held down. */
    void click(ServerLevel level, ShipEntity ship, ServerPlayer player, String part) {
        if (part.startsWith("breaker")) flip(level, ship, player, Integer.parseInt(part.substring(7)) - 1);
        else if (part.equals("oil")) take(level, ship, player, ShipsMod.OIL_CAN.get(), part, Contract.OIL);
        else if (part.equals("rake")) take(level, ship, player, ShipsMod.RAKE.get(), part, -1);
        else if (part.equals("mop")) take(level, ship, player, ShipsMod.MOP.get(), part, -1);
        else if (part.equals("flashlights")) take(level, ship, player, ShipsMod.FLASHLIGHT.get(), part, -1);
        else if (part.equals("cartridges")) take(level, ship, player, ShipsMod.WATER_FILTER.get(), part, Contract.FILTER);
    }

    private static void take(ServerLevel level, ShipEntity ship, ServerPlayer player, Item item, String part, int spare) {
        Contract contract = ship.contract();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack mine = player.getInventory().getItem(i);
            if (!mine.is(item)) continue;
            // One at a time; where they are counted, a second click puts it back
            if (spare < 0 || contract.quay() == null) return;
            mine.shrink(1);
            contract.put(spare);
            FishingNet.sound(level, ship, ShipShape.get().part(part), SoundEvents.ITEM_PICKUP, 0.5f);
            return;
        }
        if (spare >= 0 && !contract.take(player, spare)) return;
        if (player.getInventory().add(new ItemStack(item))) FishingNet.sound(level, ship, ShipShape.get().part(part), SoundEvents.ITEM_PICKUP, 0.5f);
        else if (spare >= 0) contract.put(spare);
    }

    private void flip(ServerLevel level, ShipEntity ship, ServerPlayer player, int breaker) {
        if (powered() || breaker < 0 || breaker >= BREAKERS) return;
        BlockPos at = ShipShape.get().part("breaker" + (breaker + 1));
        if ((tripped >> breaker & 1) == 0) {
            // The wrong one bites
            FishingNet.sound(level, ship, at, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.4f);
            particles(level, ship, Vec3.atCenterOf(at), true);
            ship.fogo().spark(level, ship, Vec3.atCenterOf(at));
            player.hurtServer(level, level.damageSources().lightningBolt(), 3);
            Rider rider = ship.riders().get(player.getId());
            Vec3 away = rider == null ? Vec3.ZERO : rider.local.subtract(Vec3.atCenterOf(at)).multiply(1, 0, 1).normalize();
            player.setDeltaMovement(ship.pose().rotate(away.scale(0.7).add(0, 0.3, 0)));
            player.syncVelocity = true;
            return;
        }
        tripped &= ~(1 << breaker);
        FishingNet.sound(level, ship, at, SoundEvents.LEVER_CLICK, 1);
        if (!powered()) return;
        broken[ELECTRICITY] = false;
        condition[ELECTRICITY] = Math.max(condition[ELECTRICITY], SAFE);
        FishingNet.sound(level, ship, at, SoundEvents.BEACON_ACTIVATE, 1);
    }

    public void breakDown(ServerLevel level, ShipEntity ship, int machine) {
        if (broken[machine]) return;
        broken[machine] = true;
        work[machine] = 0;
        if (machine != ELECTRICITY) {
            FishingNet.sound(level, ship, place(machine), SoundEvents.FIRE_EXTINGUISH, 1);
            return;
        }
        while (Integer.bitCount(tripped) < 3) tripped |= 1 << level.getRandom().nextInt(BREAKERS);
        FishingNet.sound(level, ship, place(machine), SoundEvents.BEACON_DEACTIVATE, 1);
    }

    /** A big wave shakes the switchboards; worn ones trip more easily. */
    void shake(ServerLevel level, ShipEntity ship) {
        if (level.getRandom().nextFloat() < 0.03f + 0.4f * (1 - condition[ELECTRICITY]) && ship.trouble().mayBreak(ship)) breakDown(level, ship, ELECTRICITY);
    }

    static BlockPos place(int machine) {
        return ShipShape.get().part(machine < ELECTRICITY ? "engine" + machine : machine == ELECTRICITY ? "transformer" : "filter" + (machine - FILTERS));
    }

    void tick(ServerLevel level, ShipEntity ship) {
        time++;
        holds.entrySet().removeIf(h -> time >= h.getValue().until || !ship.riders().containsKey(h.getKey()));
        boolean aboard = ship.crew() > 0;
        float rough = 1 + ship.sea() * 0.5f;
        for (int i = 0; i < COUNT; i++) {
            float minutes = i < ELECTRICITY ? 30 : i == ELECTRICITY ? 40 : 28 + (i - FILTERS) * 4;
            float use = i < ELECTRICITY ? Math.abs(ship.throttle()) / (float) ShipEntity.MAX_THROTTLE : aboard ? 1 : 0;
            if (use == 0 || broken[i] || ship.trouble().isPeaceful()) continue;
            condition[i] = Math.max(0, condition[i] - use * rough / (minutes * MINUTE));
            float risk = Math.max(0, (SAFE - condition[i]) / SAFE);
            if (level.getRandom().nextFloat() < risk * risk * 0.001f * use && ship.trouble().mayBreak(ship)) breakDown(level, ship, i);
        }
        labor(level, ship);
        symptoms(level, ship);
    }

    /** Everyone who holds a machine works on it: two finish in half the time. */
    private void labor(ServerLevel level, ShipEntity ship) {
        boolean[] attended = new boolean[COUNT];
        holds.forEach((id, hold) -> {
            String part = ShipShape.get().partName(hold.part);
            int m = part == null ? -1 : machine(part);
            if (m < 0 || !(level.getEntity(id) instanceof ServerPlayer player) || !canWork(m, broken[m], condition[m], player.getMainHandItem()) && !(m == ELECTRICITY && !broken[m] && ship.haunting().smashed() != 0)) return;
            attended[m] = true;
            work[m] += player.hasEffect(MobEffects.STRENGTH) ? 2 : 1;   // a good meal shows
            if (work[m] % 8 < 1) FishingNet.sound(level, ship, hold.part, m < FILTERS ? SoundEvents.ANVIL_USE : SoundEvents.BUCKET_EMPTY, 0.25f);
            if (m < FILTERS) ship.haunting().cellar().hears(Vec3.atCenterOf(hold.part), 18);
            if (work[m] < needed(m)) return;
            work[m] = 0;
            ItemStack hand = player.getMainHandItem();
            boolean spare = m != ELECTRICITY && hand.is(m < ELECTRICITY ? ShipsMod.OIL_CAN : ShipsMod.WATER_FILTER);
            // An engine starts again without oil, but it is still a worn engine
            condition[m] = spare || m == ELECTRICITY ? 1 : Math.max(condition[m], 0.4f);
            if (spare) hand.consume(1, player);
            broken[m] = false;
            if (m == ELECTRICITY) ship.haunting().mend();
            FishingNet.sound(level, ship, hold.part, SoundEvents.IRON_DOOR_OPEN, 1);
        });
        for (int i = 0; i < COUNT; i++) if (!attended[i]) work[i] = Math.max(0, work[i] - 1);
    }

    private void symptoms(ServerLevel level, ShipEntity ship) {
        boolean any = ship.leaks().any() || ship.cooler().isFrozen() || ship.fogo().isKnown(), dirty = false;
        for (int i = 0; i < COUNT; i++) {
            any |= broken[i];
            dirty |= broken[i] && i >= FILTERS;
            if (broken[i] && i < FILTERS && time % (i == ELECTRICITY ? 15 : 6) == 0) particles(level, ship, Vec3.atCenterOf(place(i)).add(0, 1.2, 0), i == ELECTRICITY);
        }
        if (any && time % 40 == 0) {
            // The alarm says that something is wrong, not what
            FishingNet.sound(level, ship, ShipShape.HELM, ShipSounds.ALARM.get(), 0.5f);
            FishingNet.sound(level, ship, ShipShape.get().part("desk"), ShipSounds.ALARM.get(), 0.5f);
        }
        thirst = dirty ? Math.min(THIRST + 200, thirst + 1) : Math.max(0, thirst - 8);
        if (dirty && thirst >= THIRST && time % 40 == 0) {
            ship.riders().keySet().forEach(id -> {
                if (!(level.getEntity(id) instanceof ServerPlayer player)) return;
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100));
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
            });
        }
    }

    static void particles(ServerLevel level, ShipEntity ship, Vec3 local, boolean sparks) {
        Vec3 w = ship.pose().toWorld(local);
        level.sendParticles(sparks ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.LARGE_SMOKE, w.x, w.y, w.z, sparks ? 12 : 3, 0.5, 0.4, 0.5, sparks ? 0.1 : 0.02);
    }

    /** Everything repaired, for a new crew. */
    void renew() {
        for (int i = 0; i < COUNT; i++) {
            condition[i] = 1;
            broken[i] = false;
            work[i] = 0;
        }
        tripped = thirst = 0;
    }

    void save(ValueOutput out) {
        int bits = 0;
        for (int i = 0; i < COUNT; i++) {
            out.putFloat("condition_" + i, condition[i]);
            if (broken[i]) bits |= 1 << i;
        }
        out.putInt("broken", bits);
        out.putInt("tripped", tripped);
        out.putInt("thirst", thirst);
    }

    void load(ValueInput in) {
        int bits = in.getIntOr("broken", 0);
        tripped = in.getIntOr("tripped", 0) & (1 << BREAKERS) - 1;
        thirst = in.getIntOr("thirst", 0);
        for (int i = 0; i < COUNT; i++) {
            condition[i] = in.getFloatOr("condition_" + i, condition[i]);
            broken[i] = i == ELECTRICITY ? tripped != 0 : (bits >> i & 1) != 0;
        }
    }
}
