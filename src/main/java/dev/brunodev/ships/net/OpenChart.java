package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.world.SeaMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the chart on the bridge, with the fishing grounds, where the ship is, and where it is bound for (-1: the port). Opens the screen, or updates it. */
public record OpenChart(int ship, float x, float z, int course, List<Ground> grounds) implements CustomPacketPayload {
    /** What the chart says of a fishing ground, in world coordinates. */
    public record Ground(String name, String note, float x, float z, float r) {}

    public static final Type<OpenChart> TYPE = new Type<>(ShipsMod.id("open_chart"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenChart> CODEC = StreamCodec.ofMember(OpenChart::write, OpenChart::read);

    public static OpenChart of(ShipEntity ship, SeaMap sea) {
        return new OpenChart(ship.getId(), (float) ship.getX(), (float) ship.getZ(), ship.course(), sea.regions().stream().map(r -> new Ground(r.name(), r.note(), (float) r.x(), (float) r.z(), (float) r.r())).toList());
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(ship);
        buf.writeFloat(x);
        buf.writeFloat(z);
        buf.writeByte(course);
        buf.writeVarInt(grounds.size());
        for (Ground g : grounds) {
            ByteBufCodecs.STRING_UTF8.encode(buf, g.name);
            ByteBufCodecs.STRING_UTF8.encode(buf, g.note);
            for (float f : new float[] {g.x, g.z, g.r}) buf.writeFloat(f);
        }
    }

    private static OpenChart read(RegistryFriendlyByteBuf buf) {
        int ship = buf.readVarInt();
        float x = buf.readFloat(), z = buf.readFloat();
        int course = buf.readByte();
        List<Ground> grounds = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) grounds.add(new Ground(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), buf.readFloat(), buf.readFloat(), buf.readFloat()));
        return new OpenChart(ship, x, z, course, grounds);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
