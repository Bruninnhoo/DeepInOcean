package dev.brunodev.ships;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * An eye as big as a house that opens in the sea beside the ship, and looks at each of the crew. It does nothing. But whoever looks back loses their mind, and being
 * looked at is what it wants: it stays, and comes nearer. When nobody looks for a while, it closes. It keeps its place beside the ship.
 */
public final class Olho {
    /** Its radius in blocks, and its middle over the resting water once it is up. */
    public static final double SIZE = 5, HIGH = 1.4;
    private static final double DEEP = 8.5, FAR = 24, NEAR = 10, COMES = 0.02;
    private static final int OPENS = 90, BORED = 340, LONGEST = 2400, FIRST = 3600, OFTEN = 3000;

    /** @param at its middle, in ship space; null when there is none @param open 0 to 1: how far it is up, and then its lids */
    public record Status(@Nullable Vec3 at, float open) {
        public static final Status NONE = new Status(null, 0);

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(at != null);
            if (at == null) return;
            Slick.writeVec(buf, at);
            buf.writeFloat(open);
        }

        static Status read(RegistryFriendlyByteBuf buf) {
            return buf.readBoolean() ? new Status(Slick.readVec(buf), buf.readFloat()) : NONE;
        }

        public Status lerp(Status to, float t) {
            return at == null || to.at == null ? to : new Status(at.lerp(to.at, t), open + (to.open - open) * t);
        }

        /** How far its lids are apart: only once it is out of the water. */
        public float lids() {
            return Math.clamp((open - 0.55f) / 0.45f, 0, 1);
        }
    }

    private boolean here, closes;
    private double angle, far;
    private float open;
    private int stays, unseen, wait = FIRST;

    public Status status() {
        return here ? new Status(at(), open) : Status.NONE;
    }

    public boolean isHere() {
        return here;
    }

    private Vec3 at() {
        double up = Math.min(1, open / 0.6);
        // As far from the hull on every side, however long that is
        return new Vec3(Math.cos(angle) * (7 + far), ShipShape.DRAFT + HIGH - DEEP * (1 - up * up * (3 - 2 * up)), Math.sin(angle) * (31 + far));
    }

    void renew() {
        here = closes = false;
        open = 0;
    }

    /** For tests and the command, too. @param angle from port towards the bow, in radians */
    public void open(double angle) {
        here = true;
        closes = false;
        this.angle = angle;
        far = FAR;
        open = 0;
        stays = unseen = 0;
    }

    /** For tests: how far from the hull it is. */
    public double far() {
        return far;
    }

    /** Does this one look right at it? */
    public boolean isWatchedBy(ShipEntity ship, ServerPlayer player) {
        return here && status().lids() > 0.3f && !ship.isDown(player.getId()) && Haunting.sees(ship, player, at().add(0, 1.5, 0), 120, 0.94);
    }

    void tick(ServerLevel level, ShipEntity ship, boolean night) {
        if (!here) {
            if (!night || ship.haunting().calm || !ship.trouble().isOn() || ship.crew() == 0 || ship.haunting().huge().isHere() || (wait -= (int) (ship.omen() + level.getRandom().nextFloat())) > 0) return;
            wait = OFTEN + level.getRandom().nextInt(OFTEN);
            // Most of all where the helmsman has to look, ahead on either side, and near enough for the haze to let it through
            open(level.getRandom().nextInt(3) > 0 ? Math.PI / 2 + (level.getRandom().nextBoolean() ? 1 : -1) * (0.75 + 0.45 * level.getRandom().nextDouble()) : level.getRandom().nextDouble() * 2 * Math.PI);
            return;
        }
        if (!night || ship.haunting().huge().isHere() || ++stays > LONGEST || blocked(level, ship)) closes = true;
        if (closes) {
            open -= 1.5f / OPENS;
            if (open > 0) return;
            renew();
            Haunting.sound(level, ship, at().add(0, DEEP, 0), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 3);
            return;
        }
        if (open < 1) {
            open = Math.min(1, open + 1f / OPENS);
            if (stays == 1) Haunting.sound(level, ship, new Vec3(0, 6, 0), ShipSounds.GROAN.get(), 2);
            return;
        }
        boolean watched = false;
        for (ServerPlayer p : level.players()) watched |= p.isAlive() && !p.isSpectator() && ship.riders().containsKey(p.getId()) && isWatchedBy(ship, p);
        unseen = watched ? 0 : unseen + 1;
        if (watched) far = Math.max(NEAR, far - COMES);
        if (unseen > BORED) closes = true;
    }

    /** Land, ice or the quay there? */
    private boolean blocked(ServerLevel level, ShipEntity ship) {
        if (stays % 10 != 0) return false;
        Vec3 at = at();
        for (int i = 0; i < 4; i++) {
            BlockPos pos = BlockPos.containing(ship.pose().toWorld(new Vec3(at.x + (i % 2 == 0 ? SIZE : -SIZE), ShipShape.DRAFT + 1.5, at.z + (i < 2 ? SIZE : -SIZE))));
            if (level.hasChunkAt(pos) && !level.getBlockState(pos).isAir()) return true;
        }
        return false;
    }
}
