package dev.brunodev.ships;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * What comes in the night, one thing after the other. The night does not end here, so it is on the crew to go home: the longer and the farther they are out and the more fish they carry,
 * the sooner the next one comes, and only the port makes it forget them. Also the switch for all the lights of the ship, and the lamps that were broken.
 */
public final class Haunting {
    public static final int NOBODY = 0, DROWNED = 1, CELLAR = 2, HUGE = 3, DIVER = 4;
    public static final String SWITCH = "lights";
    /** Ticks at sea before the next one comes, without danger and with all of it; they count double with the net down. */
    private static final int LATE = 6000, SOON = 1500;
    /** Ticks at sea, and fish aboard, that would each be nearly all the danger there is. */
    private static final float LONG = 36000, MANY = 110;

    public record Status(Afogado.Status drowned, Coisa.Status cellar, Grande.Status huge, boolean dark, int smashed, Olho.Status olho, Imitador.Status imitador, Pescador.Status pescador, Mergulhador.Status mergulhador) {
        public static final Status NONE = new Status(Afogado.Status.NONE, Coisa.Status.NONE, Grande.Status.NONE, false, 0, Olho.Status.NONE, Imitador.Status.NONE, Pescador.Status.NONE, Mergulhador.Status.NONE);

        void write(RegistryFriendlyByteBuf buf) {
            drowned.write(buf);
            cellar.write(buf);
            huge.write(buf);
            buf.writeBoolean(dark);
            buf.writeByte(smashed);
            olho.write(buf);
            imitador.write(buf);
            pescador.write(buf);
            mergulhador.write(buf);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            return new Status(Afogado.Status.read(buf), Coisa.Status.read(buf), Grande.Status.read(buf), buf.readBoolean(), buf.readByte(), Olho.Status.read(buf), Imitador.Status.read(buf), Pescador.Status.read(buf), Mergulhador.Status.read(buf));
        }
    }

    private final Afogado drowned = new Afogado();
    private final Coisa cellar = new Coisa();
    private final Grande huge = new Grande();
    private final Olho olho = new Olho();
    private final Imitador imitador = new Imitador();
    private final Pescador pescador = new Pescador();
    private final Mergulhador mergulhador = new Mergulhador();
    private final Sanity sanity = new Sanity();
    private boolean dark;
    /** Rooms below without a whole lamp, see {@link Lamps#room}. */
    private int smashed;
    private int next, last, sea, warned;
    /** Grows with every tick, faster the farther out they are. */
    private float dread;
    /** How long this one waits, of what the danger says. */
    private float patience = 1;
    /** Called by a command: it does not care for daylight. */
    private boolean summoned;
    /** For tests: nothing comes by itself. */
    public boolean calm;

    public Status status() {
        return new Status(drowned.status(), cellar.status(), huge.status(), dark, smashed, olho.status(), imitador.status(), pescador.status(), mergulhador.status());
    }

    public Afogado drowned() {
        return drowned;
    }

    public Coisa cellar() {
        return cellar;
    }

    public Grande huge() {
        return huge;
    }

    /** It troubles nobody but those who look, so it comes whenever it likes. */
    public Olho olho() {
        return olho;
    }

    /** Only for those whose mind already goes, so it comes whenever it likes, too. */
    public Imitador imitador() {
        return imitador;
    }

    /** He comes when the net is opened, see FishingNet. */
    public Pescador pescador() {
        return pescador;
    }

    /** He takes his turn with the first three. */
    public Mergulhador mergulhador() {
        return mergulhador;
    }

    public Sanity sanity() {
        return sanity;
    }

    /** Are the lights switched off? */
    public boolean isDark() {
        return dark;
    }

    public boolean isActive() {
        return drowned.isHere() || cellar.isHere() || huge.isHere() || mergulhador.isHere();
    }

    /** For tests, and for a night that should not wait. */
    public void hurry() {
        dread = LATE * 2;
    }

    /** For tests: as if they had been out for so long. */
    public void stay(int ticks) {
        sea += ticks;
    }

    /** 0 to 1: how much of it hangs over the ship. */
    public float danger(ShipEntity ship) {
        return Math.min(1, 0.75f * sea / LONG + 0.75f * ship.cargo() / MANY);
    }

    /** Ticks until the next one comes. */
    public int limit(ShipEntity ship) {
        return (int) (patience * (LATE + (SOON - LATE) * danger(ship)));
    }

    public int smashed() {
        return smashed;
    }

    void smash(int room) {
        if (room >= 0) smashed |= 1 << room;
    }

    /** New lamps everywhere. */
    void mend() {
        smashed = 0;
    }

    /** Does this place below have light from its lamps? */
    static boolean isLamplit(ShipEntity ship, Vec3 l) {
        Haunting it = ship.haunting();
        int room = Lamps.room(l.x, l.y + 1, l.z);
        return room >= 0 && !it.dark && (it.smashed >> room & 1) == 0 && ship.machinery().powered();
    }

    /** Back at the pier: they lost the trail, and the lamps are whole again. */
    private void forget() {
        next = sea = warned = smashed = 0;
        dread = 0;
        cellar.starve();
        if (imitador.status().victim() == -1) imitador.renew();
    }

    public void summon(ServerLevel level, ShipEntity ship, int kind) {
        drowned.renew(ship);
        cellar.renew();
        huge.renew();
        mergulhador.renew();
        call(level, ship, kind);
        summoned = true;
    }

    private void call(ServerLevel level, ShipEntity ship, int kind) {
        summoned = false;
        last = kind;
        switch (kind) {
            case DROWNED -> drowned.come();
            case CELLAR -> cellar.come(level, ship, danger(ship));
            case DIVER -> mergulhador.come(level, ship);
            default -> huge.come(level);
        }
    }

    void flip(ServerLevel level, ShipEntity ship, ServerPlayer player) {
        dark = !dark;
        FishingNet.sound(level, ship, ShipShape.get().part(SWITCH), SoundEvents.LEVER_CLICK, 1);
    }

    void tick(ServerLevel level, ShipEntity ship) {
        boolean night = ship.carranca().isNight(level) && !ship.isMoored();
        if (!night) forget();
        else if (!calm && ship.trouble().isOn() && ship.crew() > 0) {
            sea++;
            warn(level, ship);
            if (!ship.carranca().isOut() && !isActive() && !pescador.isHere() && !ship.nevoeiro().isHere()) {   // one thing at a time
                if (next == NOBODY) {
                    do next = 1 + level.getRandom().nextInt(DIVER); while (next == last);
                    patience = 0.7f + 0.6f * level.getRandom().nextFloat();
                }
                dread += (ship.net().line > 8 ? 2 : 1) * ship.omen();
                if (dread >= limit(ship)) {
                    int kind = next;
                    next = NOBODY;
                    dread = 0;
                    call(level, ship, kind);
                }
            }
        }
        if (!isActive()) summoned = false;
        boolean stays = night || summoned;
        drowned.tick(level, ship, stays);
        cellar.tick(level, ship, stays);
        huge.tick(level, ship, stays);
        mergulhador.tick(level, ship, stays);
        olho.tick(level, ship, night);
        imitador.tick(level, ship, night);
        pescador.tick(level, ship, stays || pescador.isHere() && !ship.isMoored());
        sanity.tick(level, ship, night);
    }

    private void warn(ServerLevel level, ShipEntity ship) {
        int now = (int) (danger(ship) * 4);
        if (now <= warned) return;
        warned = now;
        for (int id : ship.riders().keySet()) if (now > 1 && now < 4 && level.getEntity(id) instanceof ServerPlayer player) sound(level, ship, ship.riders().get(player.getId()).local, ShipSounds.CALL.get(), 0.4f * now);
    }

    static void tellAll(ServerLevel level, ShipEntity ship, String text) {
        for (int id : ship.riders().keySet()) if (level.getEntity(id) instanceof ServerPlayer player) Catch.tell(player, text);
    }

    /** Whoever has this point of the ship in the beam of their flashlight; null when nobody has. */
    static @org.jspecify.annotations.Nullable ServerPlayer lighter(ServerLevel level, ShipEntity ship, Vec3 at, double range) {
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || !Flashlight.isLit(player) || ship.isDown(player.getId())) continue;
            Vec3 eye = ship.pose().toLocal(player.getEyePosition()), way = at.subtract(eye);
            double far = way.length();
            if (far > range || far > 0.5 && way.dot(ship.pose().unrotate(player.getViewVector(1))) / far < 0.93) continue;
            if (ShipShape.get().clear(eye, at) >= 0.97) return player;
        }
        return null;
    }

    /** Does anybody have that before their eyes? */
    static boolean isSeen(ServerLevel level, ShipEntity ship, Vec3 at) {
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && sees(ship, player, at, 30, 0.5)) return true;
        }
        return false;
    }

    /** @param within how near the middle of their view, as a cosine */
    static boolean sees(ShipEntity ship, ServerPlayer player, Vec3 at, double range, double within) {
        Vec3 eye = ship.pose().toLocal(player.getEyePosition()), way = at.subtract(eye);
        return way.length() < range && way.dot(ship.pose().unrotate(player.getViewVector(1))) > way.length() * within && ShipShape.get().clear(eye, at) >= 0.99;
    }

    static void sound(ServerLevel level, ShipEntity ship, Vec3 at, net.minecraft.sounds.SoundEvent sound, float volume) {
        FishingNet.sound(level, ship, BlockPos.containing(at), sound, volume);
    }

    /** Who stands on that floor and could be caught, the nearest first; but whoever has lost their mind seems much nearer. */
    static List<ServerPlayer> victims(ServerLevel level, ShipEntity ship, Floor floor, Vec3 from) {
        return ship.riders().entrySet().stream().filter(e -> floor.has(e.getValue().local) && !ship.isDown(e.getKey()) && !ship.isCaught(e.getKey()))
            .filter(e -> level.getEntity(e.getKey()) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator())
            .sorted(java.util.Comparator.comparingDouble(e -> e.getValue().local.distanceToSqr(from) * (ship.haunting().sanity().isLost((ServerPlayer) level.getEntity(e.getKey())) ? 0.3 : 1))).map(e -> (ServerPlayer) level.getEntity(e.getKey())).toList();
    }

    void save(ValueOutput out) {
        out.putBoolean("dark", dark);
        out.putInt("next", next);
        out.putInt("sea", sea);
        out.putInt("warned", warned);
        out.putInt("smashed", smashed);
        out.putFloat("patience", patience);
        out.putFloat("grown", cellar.grown());
        out.putInt("last", last);
        out.putInt("dread", (int) dread);
        sanity.save(out);
    }

    void load(ValueInput in) {
        dark = in.getBooleanOr("dark", false);
        next = in.getIntOr("next", 0);
        sea = in.getIntOr("sea", 0);
        warned = in.getIntOr("warned", 0);
        smashed = in.getIntOr("smashed", 0);
        patience = in.getFloatOr("patience", 1);
        cellar.grown(in.getFloatOr("grown", 0));
        last = in.getIntOr("last", 0);
        dread = in.getIntOr("dread", 0);
        sanity.load(in);
    }
}
