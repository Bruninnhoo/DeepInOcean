package dev.brunodev.ships;

import dev.brunodev.ships.world.SeaGenerator;
import dev.brunodev.ships.world.SeaMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What the company wants: so much fish on the scale of the port, in time. It pays for it, has a shop with spare parts (see {@link Shopkeeper}), and throws everybody out who
 * comes back with too little. A ship without a port has no contract and never runs out of parts.
 * Runs on the server; clients see the bar at the top of the screen and get a {@link Status}.
 */
public final class Contract {
    /** Spare parts by index. */
    public static final int OIL = 0, FILTER = 1, PLATE = 2;
    public static final int[] PRICES = {10, 5, 15};
    private static final int[] SUPPLIED = {2, 4, 2};
    public static final int SHELF = 8;
    /** Kilos in the first quota, what a kilo brings, and what fits in a box. A fish weighs one. */
    public static final int FIRST = 150, PRICE = 1, BOX = 25;
    private static final int MINUTE = 1200;
    /** Two days of the game. The clock only runs with someone aboard. */
    public static final int TIME = 40 * MINUTE;
    /** Between the end of the time and the end of the job. */
    private static final int MERCY = 100, TOW = 120;

    /** What clients know: is the ship at the pier, and how many spares there are, or -1 when they never run out. */
    public record Status(boolean docked, int oil, int filters, int plates) {
        public static final Status NONE = new Status(false, -1, -1, -1);

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(docked);
            for (int n : new int[] {oil, filters, plates}) buf.writeByte(n);
        }

        public static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readByte());
        }
    }

    private @Nullable Quay quay;
    private int round, delivered, money;
    private int left = TIME;
    /** The clock waits until they are out of the port for the first time. */
    private boolean sailed;
    /** Blocks from the pier that count as out at sea. */
    private static final double AWAY = 60;
    private final int[] spares = SUPPLIED.clone();
    private boolean docked;
    /** Ticks until the company has towed the ship home, after everybody was thrown out; and who that was. */
    private int towed;
    private final java.util.Set<UUID> sacked = new java.util.HashSet<>();
    private int time;
    private final ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_10);

    public @Nullable Quay quay() {
        return quay;
    }

    public void sign(Quay quay) {
        this.quay = quay;
    }

    public int quota() {
        return quota(round);
    }

    static int quota(int round) {
        return (int) Math.round(FIRST * Math.pow(1.4, Math.min(round, 20)) / 10) * 10;
    }

    public int delivered() {
        return delivered;
    }

    public int money() {
        return money;
    }

    public int left() {
        return left;
    }

    public int spares(int kind) {
        return quay == null ? -1 : spares[kind];
    }

    public boolean isDocked() {
        return docked;
    }

    /** For tests and commands. */
    public void setLeft(int ticks) {
        left = ticks;
    }

    public void setMoney(int money) {
        this.money = money;
    }

    Status status() {
        return new Status(docked, spares(OIL), spares(FILTER), spares(PLATE));
    }

    // ---- spare parts ----

    /** One less on the shelf. */
    boolean take(ServerPlayer player, int kind) {
        if (quay == null) return true;
        if (spares[kind] <= 0) {
            Catch.tell(player, "Acabou!");
            return false;
        }
        spares[kind]--;
        return true;
    }

    void put(int kind) {
        spares[kind]++;
    }

    /** @return why not; null when it is on the shelf now */
    @Nullable String buy(int kind) {
        if (!docked) return "O navio tem que estar no cais. Eu não nado.";
        if (spares[kind] >= SHELF) return "Não cabe mais nada lá dentro.";
        if (money < PRICES[kind]) return "Isso custa $" + PRICES[kind] + ". Vocês têm $" + money + ". Faça a conta.";
        money -= PRICES[kind];
        spares[kind]++;
        return null;
    }

    // ---- fish ----

    static @Nullable ItemStack box(ServerPlayer player) {
        Inventory pockets = player.getInventory();
        for (int i = 0; i < pockets.getContainerSize(); i++) if (pockets.getItem(i).is(ShipsMod.FISH_BOX)) return pockets.getItem(i);
        return null;
    }

    static int weight(ItemStack box) {
        return box.getOrDefault(ShipsMod.KILOS.get(), 0);
    }

    /** So many kilos are in it now; without any it is gone. */
    static void load(ItemStack box, int kilos) {
        if (kilos <= 0) {
            box.shrink(1);
            return;
        }
        box.set(ShipsMod.KILOS.get(), kilos);
        box.set(DataComponents.ITEM_NAME, Component.literal("Caixa de peixe (" + kilos + " kg)"));
    }

    /** A box with so many kilos, if they have a hand for it. */
    public static boolean give(ServerPlayer player, int kilos) {
        return give(player, kilos, 0);
    }

    /** @param worth what each kilo brings beyond the usual price */
    static boolean give(ServerPlayer player, int kilos, float worth) {
        ItemStack box = new ItemStack(ShipsMod.FISH_BOX.get());
        load(box, kilos);
        box.set(ShipsMod.WORTH.get(), worth);
        if (player.getMainHandItem().isEmpty()) player.getInventory().setSelectedItem(box);
        else if (!player.getInventory().add(box)) {
            Catch.tell(player, "Você precisa de uma mão livre");
            return false;
        }
        return true;
    }

    /**
     * A click on the open tank by someone without loose fish: at the pier they get a box full, anywhere else it goes back.
     * @return whether anything happened
     */
    boolean unload(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        ItemStack mine = box(player);
        if (mine != null) {
            if (docked) return false;
            ship.mix(weight(mine), mine.getOrDefault(ShipsMod.WORTH.get(), 0f));
            ship.stow(weight(mine));
            mine.shrink(1);
            Catch.tell(player, "Peixe no tanque (total: " + ship.cargo() + ")");
            return true;
        }
        if (!docked || ship.cargo() == 0) return false;
        int kilos = Math.min(BOX, ship.cargo());
        if (!give(player, kilos, ship.worth())) return true;
        ship.stow(-kilos);
        level.playSound(null, player, SoundEvents.SLIME_ATTACK, SoundSource.PLAYERS, 0.8f, 1);
        Catch.tell(player, kilos + " kg nas costas");
        return true;
    }

    public void deliver(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        int kilos = 0;
        float more = 0;
        Inventory pockets = player.getInventory();
        for (int i = 0; i < pockets.getContainerSize(); i++) {
            ItemStack stack = pockets.getItem(i);
            if (!stack.is(ShipsMod.FISH_BOX) && !stack.is(ItemTags.FISHES)) continue;
            boolean box = stack.is(ShipsMod.FISH_BOX);
            int n = box ? weight(stack) : stack.getCount();
            kilos += n;
            more += n * (box ? stack.getOrDefault(ShipsMod.WORTH.get(), 0f) : ship.worth());
            pockets.setItem(i, ItemStack.EMPTY);
        }
        if (kilos == 0) {
            Catch.tell(player, "Nada para pesar");
            return;
        }
        delivered += kilos;
        int paid = kilos * PRICE + Math.round(more);
        money += paid;
        sailed = true;
        level.playSound(null, player, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 1.4f);
        level.playSound(null, player, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1, 1);
        if (delivered < quota()) {
            Catch.tell(player, "+" + kilos + " kg, +$" + paid + "  |  Faltam " + (quota() - delivered) + " kg");
            return;
        }
        // What is over counts for the next one
        int bonus = 0;
        while (delivered >= quota()) {
            delivered -= quota();
            bonus += quota() / 3;
            round++;
        }
        money += bonus;
        left = TIME;
        announce(level, ship, "§aCOTA BATIDA!", "+$" + paid + ", bônus de $" + bonus + ". A próxima: " + quota() + " kg", SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.value());
    }

    // ---- every tick ----

    /** The ropes: lying still next to the pier is enough. */
    ShipPose moor(ShipPose ship) {
        return quay == null ? ship : quay.pull(ship);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        if (quay == null || towed > 0) return;
        docked = Math.abs(ship.speed()) < 0.05 && quay.isDocked(ship.pose());
        sailed |= ship.crew() > 0 && ship.position().subtract(quay.middle()).horizontalDistance() > AWAY;
        // Once it is over nobody gets away by jumping overboard
        if (left <= 0 || ship.crew() > 0 && sailed && !ship.trouble().isPeaceful()) {
            left--;
            if (left == 10 * MINUTE || left == 2 * MINUTE) announce(level, ship, "§e" + left / MINUTE + " minutos", "Faltam " + (quota() - delivered) + " kg na balança do porto", SoundEvents.BELL_BLOCK);
            else if (left == 0) announce(level, ship, "§cPRAZO ESGOTADO", "A companhia quer uma palavrinha com vocês...", SoundEvents.RAID_HORN.value());
            else if (left <= -MERCY) fire(level, ship);
        }
        if (time++ % 20 == 0) show(level, ship);
    }

    private List<ServerPlayer> crowd(ServerLevel level, ShipEntity ship) {
        return level.players().stream().filter(p -> ship.riders().containsKey(p.getId()) || p.distanceToSqr(ship) < 80 * 80 || quay != null && p.distanceToSqr(quay.middle()) < 60 * 60).toList();
    }

    private void announce(ServerLevel level, ShipEntity ship, String title, String subtitle, SoundEvent sound) {
        for (ServerPlayer player : crowd(level, ship)) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.RECORDS, 1, 1);
        }
    }

    private void show(ServerLevel level, ShipEntity ship) {
        List<ServerPlayer> crowd = crowd(level, ship);
        for (ServerPlayer player : List.copyOf(bar.getPlayers())) if (!crowd.contains(player)) bar.removePlayer(player);
        crowd.forEach(bar::addPlayer);
        int minutes = Math.max(0, (left + MINUTE - 1) / MINUTE);
        bar.setProgress(Math.clamp((float) delivered / quota(), 0, 1));
        bar.setColor(left < 2 * MINUTE ? BossEvent.BossBarColor.RED : left < 10 * MINUTE ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        bar.setName(Component.literal("Cota " + delivered + "/" + quota() + " kg  |  " + minutes + " min  |  $" + money + "  |  " + (docked ? "Atracado" : heading(level, ship))));
        quay.refresh(level, "COTA " + (round + 1), List.of(delivered + "/" + quota() + " kg", "Prazo: " + minutes + " min", "Dinheiro: $" + money));
    }

    /** Where they are bound for, by the chart on the bridge, or that they are there. */
    private String heading(ServerLevel level, ShipEntity ship) {
        SeaMap sea = SeaGenerator.map(level);
        if (sea == null || ship.course() < 0 || ship.course() >= sea.regions().size()) return bearing(ship.pose(), "Porto", quay.middle());
        SeaMap.Region to = sea.regions().get(ship.course());
        // Where the net fills as fast as it can
        return Math.hypot(to.x() - ship.getX(), to.z() - ship.getZ()) < to.r() / 2 ? to.name() : bearing(ship.pose(), to.name(), new Vec3(to.x(), ship.getY(), to.z()));
    }

    /** How far that is, and on which side as seen from the helm. */
    private static String bearing(ShipPose ship, String name, Vec3 to) {
        Vec3 way = ship.toLocal(to);
        // Looking at the bow, -X is on the right
        double angle = Math.toDegrees(Math.atan2(-way.x, way.z));
        String[] sides = {"em frente", "à frente, à direita", "à direita", "atrás, à direita", "atrás", "atrás, à esquerda", "à esquerda", "à frente, à esquerda"};
        return name + ": " + Math.round(way.horizontalDistance()) + " m " + sides[Math.floorMod(Math.round(angle / 45), 8)];
    }

    /** Everybody goes over the side, and the company starts again with new hands. Oddly enough, the same ones. */
    private void fire(ServerLevel level, ShipEntity ship) {
        announce(level, ship, "§4DEMITIDOS!", "Pescaram " + delivered + " de " + quota() + " kg. Recomecem do zero", SoundEvents.GENERIC_EXPLODE.value());
        // Not onto the pier
        int side = ship.pose().toLocal(quay.middle()).x < 0 ? 1 : -1;
        for (int id : List.copyOf(ship.riders().keySet())) {
            if (!(level.getEntity(id) instanceof ServerPlayer player)) continue;
            Vec3 l = ship.riders().get(id).local, to = ship.pose().toWorld(new Vec3(side * 14, 18, Math.clamp(l.z, -20, 20)));
            ship.unseat(player);
            player.teleportTo(to.x, to.y, to.z);
            player.setDeltaMovement(ship.pose().rotate(new Vec3(side * 0.6, 0.5, 0)));
            player.syncVelocity = true;
        }
        for (ServerPlayer player : crowd(level, ship)) sacked.add(player.getUUID());
        // Loaded by then: the ship goes there in one step
        towed = TOW;
        level.setChunkForced(quay.berth().getX() >> 4, quay.berth().getZ() >> 4, true);
        ship.stow(-ship.cargo());
        ship.machinery().renew();
        ship.leaks().renew();
        ship.anchor().renew();
        ship.cooler().renew();
        ship.carranca().renew();
        ship.intruso().renew();
        ship.caranguejos().renew();
        ship.carga().renew();
        ship.forgetCourse();
        ship.fogo().renew();
        round = delivered = money = 0;
        left = TIME;
        System.arraycopy(SUPPLIED, 0, spares, 0, spares.length);
    }

    /** @return whether the ship is back at its berth in this very moment */
    boolean comesHome(ServerLevel level, ShipEntity ship) {
        if (towed == 0 || --towed > 0) return false;
        Vec3 land = quay.middle();
        int n = 0;
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (!sacked.contains(player.getUUID()) || player.isSpectator()) continue;
            player.setDeltaMovement(Vec3.ZERO);
            player.teleportTo(land.x - n / 5 % 3, land.y, land.z + n % 5 - 2);
            player.resetFallDistance();
            n++;
        }
        sacked.clear();
        announce(level, ship, "§fPrimeiro dia", "A companhia contratou gente nova. É a mesma", SoundEvents.BELL_BLOCK);
        level.setChunkForced(quay.berth().getX() >> 4, quay.berth().getZ() >> 4, false);
        return true;
    }

    void hide() {
        bar.removeAllPlayers();
    }

    void save(ValueOutput out, boolean plateOut) {
        if (quay == null) return;
        ValueOutput mine = out.child("contract");
        quay.save(mine);
        mine.putInt("round", round);
        mine.putInt("delivered", delivered);
        mine.putInt("money", money);
        mine.putInt("left", left);
        mine.putBoolean("sailed", sailed);
        // A plate that lies around is not saved: it goes back to the stack
        mine.putIntArray("spares", new int[] {spares[OIL], spares[FILTER], spares[PLATE] + (plateOut ? 1 : 0)});
    }

    void load(ValueInput in) {
        in.child("contract").ifPresent(mine -> {
            quay = Quay.load(mine);
            round = mine.getIntOr("round", 0);
            delivered = mine.getIntOr("delivered", 0);
            money = mine.getIntOr("money", 0);
            left = mine.getIntOr("left", TIME);
            // Older ships counted the lessons of the first day; the first three were in the port
            sailed = mine.getBooleanOr("sailed", in.getIntOr("firstDay", 0) > 2);
            mine.getIntArray("spares").filter(s -> s.length == spares.length).ifPresent(s -> System.arraycopy(s, 0, spares, 0, s.length));
        });
    }
}
