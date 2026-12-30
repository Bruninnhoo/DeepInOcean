package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client: the shop, as it is now, with something the shopkeeper says. Opens the screen, or updates it. */
public record OpenShop(int keeper, String line, boolean docked, int money, int oil, int filters, int plates) implements CustomPacketPayload {
    public static final Type<OpenShop> TYPE = new Type<>(ShipsMod.id("open_shop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenShop> CODEC = StreamCodec.ofMember(OpenShop::write, OpenShop::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(keeper);
        ByteBufCodecs.STRING_UTF8.encode(buf, line);
        buf.writeBoolean(docked);
        for (int n : new int[] {money, oil, filters, plates}) buf.writeVarInt(n);
    }

    private static OpenShop read(RegistryFriendlyByteBuf buf) {
        return new OpenShop(buf.readVarInt(), ByteBufCodecs.STRING_UTF8.decode(buf), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public int stock(int kind) {
        return new int[] {oil, filters, plates}[kind];
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
