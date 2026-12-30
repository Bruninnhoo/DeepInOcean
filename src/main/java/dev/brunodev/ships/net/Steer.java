package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: the helmsman pushed the engine lever so many notches (1 ahead, -1 back) or changed the rudder (-1 left, 1 right). */
public record Steer(int ship, int notches, int rudder) implements CustomPacketPayload {
    public static final Type<Steer> TYPE = new Type<>(ShipsMod.id("steer"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Steer> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, Steer::ship, ByteBufCodecs.INT, Steer::notches, ByteBufCodecs.INT, Steer::rudder, Steer::new);

    public void handle(ServerPlayer player) {
        if (player.level().getEntity(ship) instanceof ShipEntity target && target.helmsman() == player.getId()) target.steer(player, notches, rudder);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
