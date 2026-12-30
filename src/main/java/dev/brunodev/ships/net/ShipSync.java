package dev.brunodev.ships.net;

import dev.brunodev.ships.Antics;
import dev.brunodev.ships.Catch;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Machinery;
import dev.brunodev.ships.ShipsMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server -> client, every tick: the ship's state and where everyone aboard is, in ship space. */
public record ShipSync(int ship, double x, double y, double z, float yaw, float speed, float turn, float waveTime, float sea, float kick, float tide, float drift,
                       int throttle, int helmsman, float line, int lineDirection, int netFish, int cargo, Machinery.Status machines, Leaks.Status pipes, Catch.Status fish, Antics antics,
                       int waveIn, List<Fall> fallen, List<Integer> caught, List<Entry> riders) implements CustomPacketPayload {
    public record Entry(int entity, Vec3 local) {}

    /** Someone who lost their footing, which way they were pushed (ship space, blocks per tick), and who rolled into them; -1: it was the wave. */
    public record Fall(int entity, float x, float z, int by) {
        /** How fast they go up: a hard push throws them far, not over the mast. */
        public double lift() {
            return Math.min(0.6, 0.7 * Math.hypot(x, z));
        }
    }

    public static final Type<ShipSync> TYPE = new Type<>(ShipsMod.id("sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShipSync> CODEC = StreamCodec.ofMember(ShipSync::write, ShipSync::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(ship);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        for (float f : new float[] {yaw, speed, turn, waveTime, sea, kick, tide, drift}) buf.writeFloat(f);
        buf.writeByte(throttle);
        buf.writeInt(helmsman);
        buf.writeFloat(line);
        buf.writeByte(lineDirection);
        buf.writeVarInt(netFish);
        buf.writeVarInt(cargo);
        buf.writeByteArray(machines.condition());
        buf.writeByteArray(machines.work());
        buf.writeVarInt(machines.broken());
        buf.writeVarInt(machines.tripped());
        buf.writeVarInt(machines.crew());
        pipes.write(buf);
        fish.write(buf);
        antics.write(buf);
        buf.writeVarInt(waveIn);
        buf.writeVarInt(fallen.size());
        for (Fall f : fallen) {
            buf.writeVarInt(f.entity);
            buf.writeFloat(f.x);
            buf.writeFloat(f.z);
            buf.writeInt(f.by);
        }
        buf.writeVarInt(caught.size());
        for (int id : caught) buf.writeVarInt(id);
        buf.writeVarInt(riders.size());
        for (Entry e : riders) {
            buf.writeVarInt(e.entity);
            buf.writeFloat((float) e.local.x);
            buf.writeFloat((float) e.local.y);
            buf.writeFloat((float) e.local.z);
        }
    }

    private static ShipSync read(RegistryFriendlyByteBuf buf) {
        int ship = buf.readVarInt();
        double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
        float yaw = buf.readFloat(), speed = buf.readFloat(), turn = buf.readFloat();
        float waveTime = buf.readFloat(), sea = buf.readFloat(), kick = buf.readFloat(), tide = buf.readFloat(), drift = buf.readFloat();
        int throttle = buf.readByte(), helmsman = buf.readInt();
        float line = buf.readFloat();
        int lineDirection = buf.readByte(), netFish = buf.readVarInt(), cargo = buf.readVarInt();
        Machinery.Status machines = new Machinery.Status(buf.readByteArray(), buf.readByteArray(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        Leaks.Status pipes = Leaks.Status.read(buf);
        Catch.Status fish = Catch.Status.read(buf);
        Antics antics = Antics.read(buf);
        int waveIn = buf.readVarInt();
        List<Fall> fallen = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) fallen.add(new Fall(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readInt()));
        List<Integer> caught = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) caught.add(buf.readVarInt());
        int n = buf.readVarInt();
        List<Entry> riders = new ArrayList<>();
        for (int i = 0; i < n; i++) riders.add(new Entry(buf.readVarInt(), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat())));
        return new ShipSync(ship, x, y, z, yaw, speed, turn, waveTime, sea, kick, tide, drift, throttle, helmsman, line, lineDirection, netFish, cargo, machines, pipes, fish, antics, waveIn, fallen, caught, riders);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
