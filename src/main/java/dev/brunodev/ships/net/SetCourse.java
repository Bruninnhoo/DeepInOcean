package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: that is where we fish; -1: back to the port. */
public record SetCourse(int ship, int region) implements CustomPacketPayload {
    public static final Type<SetCourse> TYPE = new Type<>(ShipsMod.id("set_course"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetCourse> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, SetCourse::ship, ByteBufCodecs.VAR_INT, SetCourse::region, SetCourse::new);

    public void handle(ServerPlayer player) {
        if (player.level().getEntity(ship) instanceof ShipEntity target) target.setCourse(player, region);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
