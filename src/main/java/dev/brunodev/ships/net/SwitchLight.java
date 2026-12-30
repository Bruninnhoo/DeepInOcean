package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: the flashlight in either hand, on or off. */
public record SwitchLight() implements CustomPacketPayload {
    public static final Type<SwitchLight> TYPE = new Type<>(ShipsMod.id("switch_light"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwitchLight> CODEC = StreamCodec.unit(new SwitchLight());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
