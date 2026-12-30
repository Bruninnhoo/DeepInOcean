package dev.brunodev.ships;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** It never runs out. It shines from either hand, so the other one is free to work; its light is drawn by each client, see Torches. */
public class Flashlight extends Item {
    public Flashlight(Properties properties) {
        super(properties);
    }

    /** Only from the main hand: in the other one, every click of the work at hand would switch it. The key does both. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server) toggle(server, player.getItemInHand(hand));
        return InteractionResult.CONSUME;
    }

    public static boolean isLit(ItemStack stack) {
        return stack.is(ShipsMod.FLASHLIGHT) && stack.has(ShipsMod.LIT);
    }

    public static boolean isLit(Player player) {
        return isLit(player.getMainHandItem()) || isLit(player.getOffhandItem());
    }

    /** The one in the main hand, or else in the other. */
    public static void toggle(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        ItemStack stack = player.getMainHandItem().is(ShipsMod.FLASHLIGHT) ? player.getMainHandItem() : player.getOffhandItem();
        if (stack.is(ShipsMod.FLASHLIGHT)) toggle(player, stack);
    }

    private static void toggle(ServerPlayer player, ItemStack stack) {
        boolean lit = !isLit(stack);
        if (lit) stack.set(ShipsMod.LIT, true);
        else stack.remove(ShipsMod.LIT);
        player.level().playSound(null, player.blockPosition(), (lit ? ShipSounds.FLASHLIGHT_ON : ShipSounds.FLASHLIGHT_OFF).get(), SoundSource.PLAYERS, 0.6f, 1);
    }

    /** One that is let go of goes out: only hands shine. */
    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        if (!entity.level().isClientSide() && isLit(stack)) {
            ItemStack off = stack.copy();
            off.remove(ShipsMod.LIT);
            entity.setItem(off);
        }
        return false;
    }

    /** The switch does not lower the hand. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || !from.is(to.getItem());
    }
}
