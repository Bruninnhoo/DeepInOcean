package dev.brunodev.ships;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Something long and heavy, in ship space. a and b: who holds which end, -1 for nobody. at: its middle. Angles in degrees. flat: it lies on the floor. */
public record Burden(int a, int b, Vec3 at, float yaw, float pitch, boolean flat) {
    public boolean isHeldBy(int id) {
        return a == id || b == id;
    }

    public Burden lerp(Burden to, float t) {
        return flat != to.flat || at.distanceToSqr(to.at) > 9 ? to : new Burden(to.a, to.b, at.lerp(to.at, t), Mth.rotLerp(t, yaw, to.yaw), Mth.lerp(t, pitch, to.pitch), flat);
    }

    static void write(RegistryFriendlyByteBuf buf, @Nullable Burden it) {
        buf.writeBoolean(it != null);
        if (it == null) return;
        buf.writeInt(it.a);
        buf.writeInt(it.b);
        for (double d : new double[] {it.at.x, it.at.y, it.at.z, it.yaw, it.pitch}) buf.writeFloat((float) d);
        buf.writeBoolean(it.flat);
    }

    static @Nullable Burden read(RegistryFriendlyByteBuf buf) {
        return !buf.readBoolean() ? null
            : new Burden(buf.readInt(), buf.readInt(), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()), buf.readFloat(), buf.readFloat(), buf.readBoolean());
    }
}
