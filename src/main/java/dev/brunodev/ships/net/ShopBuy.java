package dev.brunodev.ships.net;

import dev.brunodev.ships.Shopkeeper;
import dev.brunodev.ships.ShipsMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Client -> server: one of these, please. */
public record ShopBuy(int keeper, int kind) implements CustomPacketPayload {
    public static final Type<ShopBuy> TYPE = new Type<>(ShipsMod.id("shop_buy"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShopBuy> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ShopBuy::keeper, ByteBufCodecs.VAR_INT, ShopBuy::kind, ShopBuy::new);

    public void handle(ServerPlayer player) {
        if (player.level().getEntity(keeper) instanceof Shopkeeper seller) seller.sell(player, kind);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
