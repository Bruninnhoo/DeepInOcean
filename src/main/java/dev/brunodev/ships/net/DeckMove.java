package dev.brunodev.ships.net;

import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Client -> server, every tick aboard: my position on the deck, in ship space. {@code ship} = -1: I left. */
public record DeckMove(int ship, Vec3 local, boolean onGround) implements CustomPacketPayload {
    public static final DeckMove LEFT = new DeckMove(-1, Vec3.ZERO, false);
    public static final Type<DeckMove> TYPE = new Type<>(ShipsMod.id("deck_move"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DeckMove> CODEC = StreamCodec.composite(
        ByteBufCodecs.INT, DeckMove::ship, Vec3.STREAM_CODEC, DeckMove::local, ByteBufCodecs.BOOL, DeckMove::onGround, DeckMove::new);

    public void handle(ServerPlayer player) {
        if (!Double.isFinite(local.x) || !Double.isFinite(local.y) || !Double.isFinite(local.z)) return;
        ShipEntity current = Ships.of(player);
        if (current != null && current.getId() != ship) current.unseat(player);
        if (ship != -1 && player.level().getEntity(ship) instanceof ShipEntity target) target.seat(player, local, onGround);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
