package dev.brunodev.ships.client;

import dev.brunodev.ships.Lifebuoy;
import dev.brunodev.ships.ShipEntity;
import dev.brunodev.ships.Ships;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the sea does with us while we are in it: waves push us under, whoever has no strength left sinks, and the screws pull. And how much we have left. */
final class Swimming {
    private static int under, calm;

    private Swimming() {}

    /** The ship that lost us; null when we are not overboard. */
    static @Nullable ShipEntity from(LocalPlayer player) {
        for (ShipEntity ship : Ships.in(player.level())) if (ship.antics().lifebuoy().swimmer(player.getId()) != null) return ship;
        return null;
    }

    static void tick(@Nullable LocalPlayer player) {
        ShipEntity ship = player == null ? null : from(player);
        if (calm > 0) calm--;
        if (ship == null || Ships.of(player) != null || !player.isInWater() || player.getAbilities().invulnerable || player.isSpectator()) {
            under = 0;
            return;
        }
        Vec3 pull = Lifebuoy.suction(ship, player.position());
        if (pull != null) player.addDeltaMovement(pull);
        if (player.onClimbable()) return;
        int strength = ship.antics().lifebuoy().swimmer(player.getId()).strength();
        if (calm == 0 && Lifebuoy.breaks(player.level(), player.position())) {
            under = Lifebuoy.UNDER;
            calm = Lifebuoy.CALM;
            player.playSound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.8f, 0.7f);
        }
        Vec3 way = player.getDeltaMovement();
        if (under > 0) {
            under--;
            player.setDeltaMovement(way.x * 0.8, Math.min(way.y, -0.16), way.z * 0.8);
        } else if (strength <= 0) player.setDeltaMovement(way.x * 0.7, Math.min(way.y, -0.035), way.z * 0.7);
        if (strength < 25) player.setSprinting(false);
    }

    static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ShipEntity ship = player == null ? null : from(player);
        if (ship == null) return;
        Lifebuoy.Swimmer it = ship.antics().lifebuoy().swimmer(player.getId());
        int x = g.guiWidth() / 2 - 92, y = g.guiHeight() - 92;
        bar(g, x, y, "FORÇA", it.strength(), it.strength() < 25 ? 0xFFE04030 : 0xFFE8B030, it.strength() < 25);
        bar(g, x + 96, y, "FRIO", it.cold(), it.cold() > 75 ? 0xFFFFFFFF : 0xFF6FC4F0, it.cold() > 75);
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, String name, int full, int color, boolean alarm) {
        boolean blinks = alarm && System.currentTimeMillis() / 300 % 2 == 0;
        g.text(Minecraft.getInstance().font, name, x, y, blinks ? 0xFFFF5040 : 0xFFFFFFFF);
        g.fill(x, y + 10, x + 88, y + 16, 0xB0101418);
        g.fill(x + 1, y + 11, x + 1 + 86 * Math.clamp(full, 0, 100) / 100, y + 15, color);
    }
}
