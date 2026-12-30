package dev.brunodev.ships.net;

import dev.brunodev.ships.Afogado;
import dev.brunodev.ships.Carga;
import dev.brunodev.ships.Carranca;
import dev.brunodev.ships.Catch;
import dev.brunodev.ships.Coisa;
import dev.brunodev.ships.Cooler;
import dev.brunodev.ships.Doors;
import dev.brunodev.ships.Fogo;
import dev.brunodev.ships.Imitador;
import dev.brunodev.ships.Intruso;
import dev.brunodev.ships.Leaks;
import dev.brunodev.ships.Lifebuoy;
import dev.brunodev.ships.Mergulhador;
import dev.brunodev.ships.Nevoeiro;
import dev.brunodev.ships.Pescador;
import dev.brunodev.ships.Rider;
import dev.brunodev.ships.Shark;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.ShipsMod;
import dev.brunodev.ships.Slick;
import dev.brunodev.ships.Snare;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Client -> server: right click on one of the ship's parts; repeated, with first false, while the button is held. */
public record ShipUse(int ship, BlockPos block, boolean first) implements CustomPacketPayload {
    public static final Type<ShipUse> TYPE = new Type<>(ShipsMod.id("use"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShipUse> CODEC =
        StreamCodec.composite(ByteBufCodecs.VAR_INT, ShipUse::ship, BlockPos.STREAM_CODEC, ShipUse::block, ByteBufCodecs.BOOL, ShipUse::first, ShipUse::new);

    public void handle(ServerPlayer player) {
        if (!(player.level().getEntity(ship) instanceof ShipEntity target)) return;
        if (block.equals(Snare.FOOT)) {   // from the water, too
            target.snare().help(target, player);
            return;
        }
        if (block.equals(Lifebuoy.PULL)) {
            target.lifebuoy().pull(player);
            return;
        }
        if (block.equals(Shark.HIT)) {
            target.shark().struck((net.minecraft.server.level.ServerLevel) target.level(), target, player);
            return;
        }
        if (block.equals(Afogado.STRUGGLE)) {
            target.haunting().drowned().struggle(target, player);
            target.haunting().cellar().struggle(target, player);
            target.haunting().imitador().struggle(target, player);
            target.haunting().pescador().struggle(target, player);
            target.haunting().mergulhador().struggle(target, player);
            return;
        }
        if (block.equals(Coisa.PULL)) {
            target.haunting().cellar().pull((net.minecraft.server.level.ServerLevel) target.level(), target, player);
            target.haunting().imitador().pull((net.minecraft.server.level.ServerLevel) target.level(), target, player);
            return;
        }
        if (block.equals(Intruso.PULL)) {
            target.intruso().pull(target, player);
            return;
        }
        Rider rider = target.riders().get(player.getId());
        // Where the plate and the fish are, only the ship knows
        if (rider != null && (block.equals(Leaks.PLATE) || block.equals(Catch.TUNA) || block.equals(Catch.HIT) || block.equals(Slick.SPOT) || block.equals(Carranca.IT) || block.equals(Intruso.IT) || block.equals(Carga.IT) || block.equals(Fogo.IT) || block.equals(Imitador.IT) || block.equals(Pescador.LINE) || block.equals(Mergulhador.HOSE) || block.equals(Nevoeiro.SHOUT) || block.equals(Lifebuoy.THROW) || Doors.index(block) >= 0 || Cooler.pile(block) >= 0 || rider.local.distanceToSqr(Vec3.atLowerCornerOf(block)) < 36)) target.use(player, block, first);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
