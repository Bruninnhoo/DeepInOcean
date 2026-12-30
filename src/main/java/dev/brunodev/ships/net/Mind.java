package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server -> client, once a second for everyone aboard: how sane that player still is, 0 to 100. Only their own. */
public record Mind(float sanity) implements CustomPacketPayload {
    public static final Type<Mind> TYPE = new Type<>(ShipsMod.id("mind"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Mind> CODEC = StreamCodec.ofMember((m, buf) -> buf.writeFloat(m.sanity), buf -> new Mind(buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
